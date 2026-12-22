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
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.MemoryCacheSettings
import com.google.firebase.firestore.MetadataChanges
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.YearMonth

data class MonthTransactionsSnapshot(
    val transactions: List<Transaction>,
    val hasPendingWrites: Boolean,
)

object FirestoreProvider {
    @Volatile
    private var configuredDatabaseId: String? = null

    @Volatile
    private var instance: FirebaseFirestore? = null

    fun get(databaseId: String): FirebaseFirestore {
        val cached = instance
        if (cached != null && configuredDatabaseId == databaseId) {
            return cached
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
}

class MoneyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun transactionsCol(userId: String) =
        db.collection("users").document(userId).collection("transactions")

    private fun limitsCol(userId: String) =
        db.collection("users").document(userId).collection("limits")

    fun newTransactionId(userId: String): String =
        transactionsCol(userId).document().id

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
            val aggregateSnapshot = transactionsCol(userId)
                .whereLessThan("date", startIso)
                .aggregate(AggregateField.sum("signed"))
                .get(AggregateSource.SERVER)
                .await()
            val raw = aggregateSnapshot.get(AggregateField.sum("signed"))
            val value = (raw as? Number)?.toLong() ?: 0L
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
     * Non-blocking write so the form closes immediately even on poor network.
     */
    fun saveTransaction(
        userId: String,
        txId: String,
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        dateIso: String,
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

        val payload = mapOf(
            "type" to type.code,
            "amount" to amount,
            "signed" to signed,
            "category" to safeCategory,
            "note" to safeNote,
            "date" to dateIso,
        )
        val docPath = "users/$userId/transactions/$txId"
        transactionsCol(userId)
            .document(txId)
            .set(payload)
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, docPath)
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
