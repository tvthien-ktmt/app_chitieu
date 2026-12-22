package com.example.data

import com.example.logic.computeSigned
import com.example.logic.formatMonthKey
import com.example.logic.monthStartIso
import com.example.logic.nextMonthStartIso
import com.example.model.Categories
import com.example.model.Transaction
import com.example.model.TxType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.YearMonth

data class MonthTransactionsSnapshot(
    val transactions: List<Transaction>,
    val hasPendingWrites: Boolean,
    val isFromCache: Boolean,
)

data class ProfileSnapshot(
    val name: String?,
    val isFromCache: Boolean,
)

object FirestoreProvider {
    @Volatile
    private var configuredDatabaseId: String? = null

    @Volatile
    private var instance: FirebaseFirestore? = null

    fun get(databaseId: String): FirebaseFirestore {
        val cached = instance
        if (cached != null && configuredDatabaseId == databaseId) {
            return currentOrThrow(cached)
        }
        return synchronized(this) {
            val existing = instance
            if (existing != null && configuredDatabaseId == databaseId) {
                existing
            } else {
                val db = FirebaseFirestore.getInstance(databaseId)
                try {
                    val settings = FirebaseFirestoreSettings.Builder()
                        .setLocalCacheSettings(MemoryCacheSettings.newBuilder().build())
                        .build()
                    db.firestoreSettings = settings
                } catch (_: IllegalStateException) {
                    // Settings were already locked before first use on this instance.
                }
                configuredDatabaseId = databaseId
                instance = db
                db
            }
        }
    }

    private fun currentOrThrow(cached: FirebaseFirestore): FirebaseFirestore = cached
}

class MoneyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun transactionsCol(userId: String) =
        db.collection("users").document(userId).collection("transactions")

    private fun limitsCol(userId: String) =
        db.collection("users").document(userId).collection("limits")

    private fun profileDoc(userId: String) =
        db.collection("users").document(userId).collection("settings").document("profile")

    fun newTransactionId(userId: String): String =
        transactionsCol(userId).document().id

    fun observeProfileName(userId: String): Flow<ProfileSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/profile"
        val listener = profileDoc(userId)
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val name = if (snapshot.exists()) {
                        snapshot.getString("name")?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    trySend(
                        ProfileSnapshot(
                            name = name,
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveProfileName(
        userId: String,
        name: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val trimmed = name.trim().take(Categories.MAX_PROFILE_NAME_LENGTH)
        if (userId.isBlank() || auth.currentUser?.uid != userId || trimmed.isEmpty()) {
            onFailure()
            return
        }
        val path = "users/$userId/settings/profile"
        profileDoc(userId)
            .set(mapOf("name" to trimmed))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    fun observeMonthTransactions(
        userId: String,
        month: YearMonth,
    ): Flow<MonthTransactionsSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val startIso = monthStartIso(month)
        val endIso = nextMonthStartIso(month)
        val path = "users/$userId/transactions"

        val listener = transactionsCol(userId)
            .whereGreaterThanOrEqualTo("date", startIso)
            .whereLessThan("date", endIso)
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
                    }
                    trySend(
                        MonthTransactionsSnapshot(
                            transactions = items,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }

        awaitClose { listener.remove() }
    }

    suspend fun fetchCarry(userId: String, month: YearMonth): Result<Long> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val startIso = monthStartIso(month)
        val path = "users/$userId/transactions"
        return try {
            val value = try {
                val aggregateSnapshot = transactionsCol(userId)
                    .whereIn("type", listOf(TxType.THU.code, TxType.CHI.code))
                    .whereLessThan("date", startIso)
                    .aggregate(AggregateField.sum("signed"))
                    .get(AggregateSource.SERVER)
                    .await()
                val raw = aggregateSnapshot.get(AggregateField.sum("signed"))
                (raw as? Number)?.toLong() ?: 0L
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    val snap = transactionsCol(userId)
                        .whereLessThan("date", startIso)
                        .get(Source.SERVER)
                        .await()
                    snap.documents.sumOf { doc ->
                        val type = doc.getString("type")
                        if (type == TxType.THU.code || type == TxType.CHI.code) {
                            (doc.get("signed") as? Number)?.toLong() ?: 0L
                        } else {
                            0L
                        }
                    }
                } else {
                    throw e
                }
            }
            Result.success(value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            Result.failure(e)
        }
    }

    fun observeLimit(userId: String, month: YearMonth): Flow<Long?> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val monthKey = formatMonthKey(month)
        val path = "users/$userId/limits/$monthKey"
        val listener = limitsCol(userId)
            .document(monthKey)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                val amount = if (snapshot != null && snapshot.exists()) {
                    snapshot.getLong("amount")?.takeIf { it > 0L }
                } else {
                    null
                }
                trySend(amount)
            }

        awaitClose { listener.remove() }
    }

    /**
     * Non-blocking create/update so the form closes immediately even on poor network.
     * On create: writes createdAt = currentTimeMillis.
     * On edit: updates ONLY mutable fields so createdAt stays untouched (and legacy docs without createdAt work cleanly).
     */
    fun saveTransaction(
        userId: String,
        txId: String,
        isEdit: Boolean,
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        dateIso: String,
        revenue: Long? = null,
        cost: Long? = null,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || txId.isBlank()) {
            onFailure()
            return
        }
        if (amount !in 1..Categories.MAX_AMOUNT) {
            onFailure()
            return
        }
        val safeCategory = if (type.isBusiness) {
            Categories.BUSINESS
        } else {
            category.trim().take(Categories.MAX_CATEGORY_LENGTH).ifEmpty { "Khác" }
        }
        val safeNote = note.trim().take(Categories.MAX_NOTE_LENGTH)
        val signed = computeSigned(type, amount)

        val docPath = "users/$userId/transactions/$txId"
        val docRef = transactionsCol(userId).document(txId)

        val hasRevCost = type.isBusiness && revenue != null && cost != null
        val task = if (isEdit) {
            val payload = mutableMapOf<String, Any>(
                "type" to type.code,
                "amount" to amount,
                "signed" to signed,
                "category" to safeCategory,
                "note" to safeNote,
                "date" to dateIso,
            )
            if (hasRevCost) {
                payload["revenue"] = revenue!!
                payload["cost"] = cost!!
            } else if (type.isBusiness) {
                payload["revenue"] = FieldValue.delete()
                payload["cost"] = FieldValue.delete()
            }
            docRef.update(payload)
        } else {
            val payload = mutableMapOf<String, Any>(
                "type" to type.code,
                "amount" to amount,
                "signed" to signed,
                "category" to safeCategory,
                "note" to safeNote,
                "date" to dateIso,
                "createdAt" to System.currentTimeMillis(),
            )
            if (hasRevCost) {
                payload["revenue"] = revenue!!
                payload["cost"] = cost!!
            }
            docRef.set(payload)
        }

        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(
                    e,
                    if (isEdit) OperationType.UPDATE else OperationType.CREATE,
                    docPath,
                )
                onFailure()
            }
    }

    fun deleteTransaction(
        userId: String,
        txId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || txId.isBlank()) {
            onFailure()
            return
        }
        val docPath = "users/$userId/transactions/$txId"
        transactionsCol(userId)
            .document(txId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, docPath)
                onFailure()
            }
    }

    fun saveLimit(
        userId: String,
        month: YearMonth,
        amount: Long,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        if (amount !in 1..Categories.MAX_AMOUNT) {
            onFailure()
            return
        }
        val monthKey = formatMonthKey(month)
        val docPath = "users/$userId/limits/$monthKey"
        limitsCol(userId)
            .document(monthKey)
            .set(mapOf("amount" to amount))
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, docPath)
                onFailure()
            }
    }

    fun deleteLimit(
        userId: String,
        month: YearMonth,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val monthKey = formatMonthKey(month)
        val docPath = "users/$userId/limits/$monthKey"
        limitsCol(userId)
            .document(monthKey)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, docPath)
                onFailure()
            }
    }
}
