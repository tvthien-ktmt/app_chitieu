package com.example.data

import com.example.logic.monthStartIso
import com.example.logic.nextMonthStartIso
import com.example.model.BusinessFundSummary
import com.example.model.CapitalEntry
import com.example.model.CapitalType
import com.example.model.Categories
import com.example.model.TxType
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.AggregateField
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.YearMonth

data class MonthCapitalSnapshot(
    val entries: List<CapitalEntry>,
    val hasPendingWrites: Boolean,
    val isFromCache: Boolean,
)

class CapitalRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun capitalCol(userId: String) =
        db.collection("users").document(userId).collection("capital")

    private fun transactionsCol(userId: String) =
        db.collection("users").document(userId).collection("transactions")

    fun newCapitalId(userId: String): String =
        capitalCol(userId).document().id

    fun observeMonthCapital(
        userId: String,
        month: YearMonth,
    ): Flow<MonthCapitalSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val startIso = monthStartIso(month)
        val endIso = nextMonthStartIso(month)
        val path = "users/$userId/capital"

        val listener = capitalCol(userId)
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
                        runCatching { doc.toObject(CapitalEntry::class.java) }.getOrNull()
                    }
                    trySend(
                        MonthCapitalSnapshot(
                            entries = items,
                            hasPendingWrites = snapshot.metadata.hasPendingWrites(),
                            isFromCache = snapshot.metadata.isFromCache,
                        )
                    )
                }
            }

        awaitClose { listener.remove() }
    }

    /**
     * Fetches all-time business fund totals directly from the server:
     * `currentFund = sum(VON) - sum(RUT) + sum(LAI) - sum(LO)`.
     * Never includes personal `THU`/`CHI` transactions (even if category/note mentions business).
     *
     * Fast path uses server-side aggregate queries. If Firestore returns `FAILED_PRECONDITION`
     * (composite index not deployed yet), falls back automatically to built-in single-field
     * equality queries summed in Kotlin so the fund never gets stuck at `—`.
     */
    suspend fun fetchBusinessFundSummary(userId: String): Result<BusinessFundSummary> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        return try {
            val summary = try {
                fetchBusinessFundViaAggregate(userId)
            } catch (e: FirebaseFirestoreException) {
                if (e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                    fetchBusinessFundViaSingleFieldFallback(userId)
                } else {
                    throw e
                }
            }
            Result.success(summary)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, "users/$userId/capital")
            }
            Result.failure(e)
        }
    }

    private suspend fun fetchBusinessFundViaAggregate(userId: String): BusinessFundSummary =
        coroutineScope {
            val vonDeferred = async {
                capitalCol(userId)
                    .whereEqualTo("type", CapitalType.VON.code)
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER)
                    .await()
            }
            val rutDeferred = async {
                capitalCol(userId)
                    .whereEqualTo("type", CapitalType.RUT.code)
                    .aggregate(AggregateField.sum("amount"))
                    .get(AggregateSource.SERVER)
                    .await()
            }
            val profitLossDeferred = async {
                transactionsCol(userId)
                    .whereIn("type", listOf(TxType.LAI.code, TxType.LO.code))
                    .aggregate(AggregateField.sum("signed"))
                    .get(AggregateSource.SERVER)
                    .await()
            }
            val vonRaw = vonDeferred.await().get(AggregateField.sum("amount"))
            val rutRaw = rutDeferred.await().get(AggregateField.sum("amount"))
            val plRaw = profitLossDeferred.await().get(AggregateField.sum("signed"))
            BusinessFundSummary(
                totalVon = (vonRaw as? Number)?.toLong() ?: 0L,
                totalRut = (rutRaw as? Number)?.toLong() ?: 0L,
                netProfitLoss = (plRaw as? Number)?.toLong() ?: 0L,
            )
        }

    private suspend fun fetchBusinessFundViaSingleFieldFallback(userId: String): BusinessFundSummary =
        coroutineScope {
            val vonDeferred = async {
                capitalCol(userId)
                    .whereEqualTo("type", CapitalType.VON.code)
                    .get(Source.SERVER)
                    .await()
            }
            val rutDeferred = async {
                capitalCol(userId)
                    .whereEqualTo("type", CapitalType.RUT.code)
                    .get(Source.SERVER)
                    .await()
            }
            val laiDeferred = async {
                transactionsCol(userId)
                    .whereEqualTo("type", TxType.LAI.code)
                    .get(Source.SERVER)
                    .await()
            }
            val loDeferred = async {
                transactionsCol(userId)
                    .whereEqualTo("type", TxType.LO.code)
                    .get(Source.SERVER)
                    .await()
            }
            val totalVon = vonDeferred.await().documents.sumOf { doc ->
                (doc.get("amount") as? Number)?.toLong() ?: 0L
            }
            val totalRut = rutDeferred.await().documents.sumOf { doc ->
                (doc.get("amount") as? Number)?.toLong() ?: 0L
            }
            val totalLai = laiDeferred.await().documents.sumOf { doc ->
                (doc.get("amount") as? Number)?.toLong() ?: 0L
            }
            val totalLo = loDeferred.await().documents.sumOf { doc ->
                (doc.get("amount") as? Number)?.toLong() ?: 0L
            }
            BusinessFundSummary(
                totalVon = totalVon,
                totalRut = totalRut,
                netProfitLoss = totalLai - totalLo,
            )
        }

    /**
     * Non-blocking create/update of a capital entry (`VON` or `RUT`).
     * Never touches personal `THU`/`CHI` transactions.
     */
    fun saveCapitalEntry(
        userId: String,
        capId: String,
        isEdit: Boolean,
        type: CapitalType,
        amount: Long,
        note: String,
        dateIso: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || capId.isBlank()) {
            onFailure()
            return
        }
        if (amount !in 1..Categories.MAX_AMOUNT) {
            onFailure()
            return
        }
        val safeNote = note.trim().take(Categories.MAX_NOTE_LENGTH)
        val docPath = "users/$userId/capital/$capId"
        val docRef = capitalCol(userId).document(capId)

        val task = if (isEdit) {
            docRef.update(
                mapOf(
                    "type" to type.code,
                    "amount" to amount,
                    "date" to dateIso,
                    "note" to safeNote,
                )
            )
        } else {
            docRef.set(
                mapOf(
                    "type" to type.code,
                    "amount" to amount,
                    "date" to dateIso,
                    "note" to safeNote,
                    "createdAt" to System.currentTimeMillis(),
                )
            )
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

    fun deleteCapitalEntry(
        userId: String,
        capId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || capId.isBlank()) {
            onFailure()
            return
        }
        val docPath = "users/$userId/capital/$capId"
        capitalCol(userId)
            .document(capId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, docPath)
                onFailure()
            }
    }
}
