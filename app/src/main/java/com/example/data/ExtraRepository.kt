package com.example.data

import com.example.logic.computeSigned
import com.example.logic.dateToIso
import com.example.logic.debtTxId
import com.example.logic.formatMonthKey
import com.example.logic.monthStartIso
import com.example.logic.nextMonthStartIso
import com.example.logic.recurringTxId
import com.example.logic.sanitizeCategoryLimitsWithCustom
import com.example.model.Categories
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.SavingsGoal
import com.example.model.Transaction
import com.example.model.TxType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.YearMonth

data class Business7DaysSnapshot(
    val transactions: List<Transaction>,
    val isFromCache: Boolean,
)

data class DebtsSnapshot(
    val debts: List<DebtItem>,
    val isFromCache: Boolean,
)

data class GoalsSnapshot(
    val goals: List<SavingsGoal>,
    val isFromCache: Boolean,
)

data class CategoryLimitsSnapshot(
    val limits: Map<String, Long>,
    val isFromCache: Boolean,
)

class ExtraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun userDoc(userId: String) = db.collection("users").document(userId)
    private fun txCol(userId: String) = userDoc(userId).collection("transactions")
    private fun templatesCol(userId: String) = userDoc(userId).collection("templates")
    private fun recurringCol(userId: String) = userDoc(userId).collection("recurring")
    private fun debtsCol(userId: String) = userDoc(userId).collection("debts")
    private fun goalsCol(userId: String) = userDoc(userId).collection("goals")
    private fun categoryLimitsDoc(userId: String) = userDoc(userId).collection("settings").document("categoryLimits")

    fun newTemplateId(userId: String): String = templatesCol(userId).document().id
    fun newRecurringId(userId: String): String = recurringCol(userId).document().id
    fun newDebtId(userId: String): String = debtsCol(userId).document().id
    fun newGoalId(userId: String): String = goalsCol(userId).document().id

    // --- Quick Templates (Prompt 3) ---

    fun observeTemplates(userId: String): Flow<List<QuickTemplate>> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/templates"
        val listener = templatesCol(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(QuickTemplate::class.java) }.getOrNull()
                    }.sortedWith(compareBy<QuickTemplate> { it.createdAt }.thenBy { it.name })
                    trySend(items)
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveTemplate(
        userId: String,
        tplId: String,
        isEdit: Boolean,
        name: String,
        type: TxType,
        amount: Long,
        category: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val safeName = name.trim().take(Categories.MAX_TEMPLATE_NAME_LENGTH)
        val safeType = if (type == TxType.THU) TxType.THU else TxType.CHI
        val safeCat = category.trim().take(Categories.MAX_CATEGORY_LENGTH).ifEmpty { "Khác" }
        if (userId.isBlank() || auth.currentUser?.uid != userId || tplId.isBlank() ||
            safeName.isEmpty() || amount !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val path = "users/$userId/templates/$tplId"
        val ref = templatesCol(userId).document(tplId)
        val task = if (isEdit) {
            ref.update(
                mapOf(
                    "name" to safeName,
                    "type" to safeType.code,
                    "amount" to amount,
                    "category" to safeCat,
                )
            )
        } else {
            ref.set(
                mapOf(
                    "name" to safeName,
                    "type" to safeType.code,
                    "amount" to amount,
                    "category" to safeCat,
                    "createdAt" to System.currentTimeMillis(),
                )
            )
        }
        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
                onFailure()
            }
    }

    fun deleteTemplate(
        userId: String,
        tplId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || tplId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/templates/$tplId"
        templatesCol(userId).document(tplId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, path)
                onFailure()
            }
    }

    // --- Business 7 Days (Prompt 5) ---

    fun observeBusiness7Days(userId: String, today: LocalDate): Flow<Business7DaysSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val startIso = dateToIso(today.minusDays(6))
        val endIso = dateToIso(today)
        val path = "users/$userId/transactions"
        val listener = txCol(userId)
            .whereGreaterThanOrEqualTo("date", startIso)
            .whereLessThanOrEqualTo("date", endIso)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(Transaction::class.java) }.getOrNull()
                    }.filter { it.txType.isBusiness }
                    trySend(
                        Business7DaysSnapshot(
                            transactions = items,
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }
        awaitClose { listener.remove() }
    }

    // --- Previous Month One-Shot Comparison (Prompt 6) ---

    suspend fun fetchMonthTransactionsOnce(userId: String, month: YearMonth): Result<List<Transaction>> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val path = "users/$userId/transactions"
        return try {
            val snap = txCol(userId)
                .whereGreaterThanOrEqualTo("date", monthStartIso(month))
                .whereLessThan("date", nextMonthStartIso(month))
                .get(Source.SERVER)
                .await()
            val items = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(Transaction::class.java) }.getOrNull()
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            Result.failure(e)
        }
    }

    // --- Multi-month One-Shot Search ---

    suspend fun searchTransactionsOnce(
        userId: String,
        startDateIso: String?,
    ): Result<List<Transaction>> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val path = "users/$userId/transactions"
        return try {
            val query = if (startDateIso != null) {
                txCol(userId).whereGreaterThanOrEqualTo("date", startDateIso)
            } else {
                txCol(userId)
            }
            val snap = query.get(Source.SERVER).await()
            val items = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(Transaction::class.java) }.getOrNull()
            }
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            Result.failure(e)
        }
    }

    // --- Recurring Items (Prompt 7) ---

    fun observeRecurring(userId: String): Flow<List<RecurringItem>> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/recurring"
        val listener = recurringCol(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(RecurringItem::class.java) }.getOrNull()
                    }.sortedWith(compareBy<RecurringItem> { it.dayOfMonth }.thenBy { it.name })
                    trySend(items)
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveRecurring(
        userId: String,
        recId: String,
        isEdit: Boolean,
        name: String,
        type: TxType,
        amount: Long,
        category: String,
        dayOfMonth: Int,
        lastDoneMonth: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val safeName = name.trim().take(Categories.MAX_RECURRING_NAME_LENGTH)
        val safeType = if (type == TxType.THU) TxType.THU else TxType.CHI
        val safeCat = category.trim().take(Categories.MAX_CATEGORY_LENGTH).ifEmpty { "Khác" }
        val safeDay = dayOfMonth.coerceIn(1, 31)
        if (userId.isBlank() || auth.currentUser?.uid != userId || recId.isBlank() ||
            safeName.isEmpty() || amount !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val path = "users/$userId/recurring/$recId"
        val ref = recurringCol(userId).document(recId)
        val payload = mapOf(
            "name" to safeName,
            "type" to safeType.code,
            "amount" to amount,
            "category" to safeCat,
            "dayOfMonth" to safeDay,
            "lastDoneMonth" to lastDoneMonth,
        )
        val task = if (isEdit) ref.update(payload) else ref.set(payload)
        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
                onFailure()
            }
    }

    fun deleteRecurring(
        userId: String,
        recId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || recId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/recurring/$recId"
        recurringCol(userId).document(recId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, path)
                onFailure()
            }
    }

    fun skipRecurringMonth(
        userId: String,
        recId: String,
        month: YearMonth,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || recId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/recurring/$recId"
        recurringCol(userId).document(recId)
            .update("lastDoneMonth", formatMonthKey(month))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.UPDATE, path)
                onFailure()
            }
    }

    fun confirmRecurring(
        userId: String,
        item: RecurringItem,
        amount: Long,
        today: LocalDate,
        onSuccess: () -> Unit,
        onAlreadyExists: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || item.id.isBlank() ||
            amount !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val month = YearMonth.from(today)
        val monthKey = formatMonthKey(month)
        val txDocId = recurringTxId(item.id, month)
        val txRef = txCol(userId).document(txDocId)
        val recRef = recurringCol(userId).document(item.id)
        val path = "users/$userId/transactions/$txDocId"

        txRef.get(Source.SERVER)
            .addOnSuccessListener { existing ->
                if (existing.exists()) {
                    recRef.update("lastDoneMonth", monthKey)
                        .addOnSuccessListener { onAlreadyExists() }
                        .addOnFailureListener { e ->
                            handleFirestoreError(e, OperationType.UPDATE, "users/$userId/recurring/${item.id}")
                            onFailure()
                        }
                } else {
                    val safeType = item.txType
                    val batch = db.batch()
                    batch.set(
                        txRef,
                        mapOf(
                            "type" to safeType.code,
                            "amount" to amount,
                            "signed" to computeSigned(safeType, amount),
                            "category" to item.category.ifBlank { "Khác" },
                            "note" to item.name.take(Categories.MAX_NOTE_LENGTH),
                            "date" to dateToIso(today),
                            "createdAt" to System.currentTimeMillis(),
                        ),
                    )
                    batch.update(recRef, "lastDoneMonth", monthKey)
                    batch.commit()
                        .addOnSuccessListener { onSuccess() }
                        .addOnFailureListener { e ->
                            handleFirestoreError(e, OperationType.WRITE, path)
                            onFailure()
                        }
                }
            }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.GET, path)
                onFailure()
            }
    }

    // --- Debts Ledger (Prompt 8) ---

    fun observeDebts(userId: String): Flow<DebtsSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/debts"
        val listener = debtsCol(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(DebtItem::class.java) }.getOrNull()
                    }.sortedWith(compareByDescending<DebtItem> { it.date }.thenByDescending { it.createdAt })
                    trySend(
                        DebtsSnapshot(
                            debts = items,
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }
        awaitClose { listener.remove() }
    }

    fun hasDebtTransaction(
        userId: String,
        debtId: String,
        onResult: (Boolean) -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || debtId.isBlank()) {
            onResult(false)
            return
        }
        txCol(userId).document(debtTxId(debtId))
            .get(Source.SERVER)
            .addOnSuccessListener { snapshot -> onResult(snapshot.exists()) }
            .addOnFailureListener { onResult(false) }
    }

    fun saveDebt(
        userId: String,
        debtId: String,
        isEdit: Boolean,
        direction: DebtDirection,
        person: String,
        amount: Long,
        note: String,
        dateIso: String,
        paid: Boolean,
        paidDate: String?,
        onSuccess: (updatedLinkedTx: Boolean) -> Unit,
        onFailure: () -> Unit,
    ) {
        val safePerson = person.trim().take(Categories.MAX_DEBT_PERSON_LENGTH)
        val safeNote = note.trim().take(Categories.MAX_NOTE_LENGTH)
        if (userId.isBlank() || auth.currentUser?.uid != userId || debtId.isBlank() ||
            safePerson.isEmpty() || amount !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val path = "users/$userId/debts/$debtId"
        val ref = debtsCol(userId).document(debtId)
        if (isEdit && paid) {
            val payload = mutableMapOf<String, Any>(
                "direction" to direction.code,
                "person" to safePerson,
                "amount" to amount,
                "note" to safeNote,
                "date" to dateIso,
                "paid" to true,
            )
            if (!paidDate.isNullOrBlank()) {
                payload["paidDate"] = paidDate
            } else {
                payload["paidDate"] = FieldValue.delete()
            }
            val txRef = txCol(userId).document(debtTxId(debtId))
            txRef.get(Source.SERVER)
                .addOnSuccessListener { existing ->
                    val hasLinkedTx = existing.exists()
                    val batch = db.batch()
                    batch.update(ref, payload)
                    if (hasLinkedTx) {
                        val txType = if (direction == DebtDirection.THEY_OWE) TxType.THU else TxType.CHI
                        val notePrefix = if (direction == DebtDirection.THEY_OWE) "Thu nợ: " else "Trả nợ: "
                        val safeTxNote = (notePrefix + safePerson).take(Categories.MAX_NOTE_LENGTH)
                        batch.update(
                            txRef,
                            mapOf(
                                "type" to txType.code,
                                "amount" to amount,
                                "signed" to computeSigned(txType, amount),
                                "note" to safeTxNote,
                            ),
                        )
                    }
                    batch.commit()
                        .addOnSuccessListener { onSuccess(hasLinkedTx) }
                        .addOnFailureListener { e ->
                            handleFirestoreError(e, OperationType.WRITE, path)
                            onFailure()
                        }
                }
                .addOnFailureListener { e ->
                    handleFirestoreError(e, OperationType.GET, "users/$userId/transactions/${debtTxId(debtId)}")
                    onFailure()
                }
            return
        }

        val task = if (isEdit) {
            val payload = mutableMapOf<String, Any>(
                "direction" to direction.code,
                "person" to safePerson,
                "amount" to amount,
                "note" to safeNote,
                "date" to dateIso,
                "paid" to paid,
            )
            if (paid && !paidDate.isNullOrBlank()) {
                payload["paidDate"] = paidDate
            } else {
                payload["paidDate"] = FieldValue.delete()
            }
            ref.update(payload)
        } else {
            val payload = mutableMapOf<String, Any>(
                "direction" to direction.code,
                "person" to safePerson,
                "amount" to amount,
                "note" to safeNote,
                "date" to dateIso,
                "paid" to false,
                "createdAt" to System.currentTimeMillis(),
            )
            ref.set(payload)
        }
        task
            .addOnSuccessListener { onSuccess(false) }
            .addOnFailureListener { e ->
                handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
                onFailure()
            }
    }

    fun deleteDebt(
        userId: String,
        debtId: String,
        deleteLinkedTx: Boolean,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || debtId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/debts/$debtId"
        val debtRef = debtsCol(userId).document(debtId)
        val task = if (deleteLinkedTx) {
            val batch = db.batch()
            batch.delete(debtRef)
            batch.delete(txCol(userId).document(debtTxId(debtId)))
            batch.commit()
        } else {
            debtRef.delete()
        }
        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, path)
                onFailure()
            }
    }

    fun markDebtPaid(
        userId: String,
        debt: DebtItem,
        paidDateIso: String,
        recordTransaction: Boolean,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || debt.id.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/debts/${debt.id}"
        val batch = db.batch()
        batch.update(
            debtsCol(userId).document(debt.id),
            mapOf("paid" to true, "paidDate" to paidDateIso),
        )
        if (recordTransaction) {
            val txType = if (debt.debtDirection == DebtDirection.THEY_OWE) TxType.THU else TxType.CHI
            val notePrefix = if (debt.debtDirection == DebtDirection.THEY_OWE) "Thu nợ: " else "Trả nợ: "
            val safeNote = (notePrefix + debt.person).take(Categories.MAX_NOTE_LENGTH)
            batch.set(
                txCol(userId).document(debtTxId(debt.id)),
                mapOf(
                    "type" to txType.code,
                    "amount" to debt.amount,
                    "signed" to computeSigned(txType, debt.amount),
                    "category" to "Khác",
                    "note" to safeNote,
                    "date" to paidDateIso,
                    "createdAt" to System.currentTimeMillis(),
                ),
            )
        }
        batch.commit()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    fun unmarkDebtPaid(
        userId: String,
        debtId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || debtId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/debts/$debtId"
        val batch = db.batch()
        batch.update(
            debtsCol(userId).document(debtId),
            mapOf("paid" to false, "paidDate" to FieldValue.delete()),
        )
        batch.delete(txCol(userId).document(debtTxId(debtId)))
        batch.commit()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    // --- Savings Goals ---

    fun observeGoals(userId: String): Flow<GoalsSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/goals"
        val listener = goalsCol(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.LIST, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val items = snapshot.documents.mapNotNull { doc ->
                        runCatching { doc.toObject(SavingsGoal::class.java) }.getOrNull()
                    }.sortedWith(compareBy<SavingsGoal> { it.createdAt }.thenBy { it.name })
                    trySend(
                        GoalsSnapshot(
                            goals = items,
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveGoal(
        userId: String,
        goalId: String,
        isEdit: Boolean,
        name: String,
        target: Long,
        deadline: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val safeName = name.trim().take(Categories.MAX_GOAL_NAME_LENGTH)
        val safeDeadline = deadline.trim()
        if (userId.isBlank() || auth.currentUser?.uid != userId || goalId.isBlank() ||
            safeName.isEmpty() || target !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val path = "users/$userId/goals/$goalId"
        val ref = goalsCol(userId).document(goalId)
        val task = if (isEdit) {
            ref.update(
                mapOf(
                    "name" to safeName,
                    "target" to target,
                    "deadline" to safeDeadline,
                )
            )
        } else {
            ref.set(
                mapOf(
                    "name" to safeName,
                    "target" to target,
                    "saved" to 0L,
                    "deadline" to safeDeadline,
                    "createdAt" to System.currentTimeMillis(),
                )
            )
        }
        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, if (isEdit) OperationType.UPDATE else OperationType.CREATE, path)
                onFailure()
            }
    }

    fun adjustGoalSaved(
        userId: String,
        goalId: String,
        delta: Long,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || goalId.isBlank() || delta == 0L) {
            onFailure()
            return
        }
        val path = "users/$userId/goals/$goalId"
        goalsCol(userId).document(goalId)
            .update("saved", FieldValue.increment(delta))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.UPDATE, path)
                onFailure()
            }
    }

    fun deleteGoal(
        userId: String,
        goalId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || goalId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/goals/$goalId"
        goalsCol(userId).document(goalId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, path)
                onFailure()
            }
    }

    // --- Category Limits (users/{uid}/settings/categoryLimits) ---

    fun observeCategoryLimits(userId: String): Flow<CategoryLimitsSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/categoryLimits"
        val listener = categoryLimitsDoc(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val rawMap = if (snapshot.exists()) {
                        snapshot.get("limits") as? Map<*, *>
                    } else {
                        null
                    }
                    val parsed = buildMap<String, Long> {
                        rawMap?.forEach { (k, v) ->
                            val key = k as? String ?: return@forEach
                            val amount = (v as? Number)?.toLong() ?: return@forEach
                            if (key.isNotBlank() && key.length <= Categories.MAX_CATEGORY_LENGTH && amount in 1L..Categories.MAX_AMOUNT) {
                                put(key, amount)
                            }
                        }
                    }
                    trySend(
                        CategoryLimitsSnapshot(
                            limits = parsed,
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveCategoryLimits(
        userId: String,
        limits: Map<String, Long>,
        allowedChi: Set<String> = Categories.CHI.toSet(),
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val safeLimits = sanitizeCategoryLimitsWithCustom(limits, allowedChi)
        val path = "users/$userId/settings/categoryLimits"
        categoryLimitsDoc(userId)
            .set(mapOf("limits" to safeLimits))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }
}

