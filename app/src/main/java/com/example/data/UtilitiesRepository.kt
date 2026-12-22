package com.example.data

import com.example.logic.computeSigned
import com.example.logic.dateToIso
import com.example.logic.monthStartIso
import com.example.logic.nextMonthStartIso
import com.example.logic.sanitizeCategoryLimitsWithCustom
import com.example.model.Categories
import com.example.model.EmergencyFundConfig
import com.example.model.EmergencyFundMode
import com.example.model.StreakConfig
import com.example.model.Transaction
import com.example.model.TxType
import com.example.model.UserCategories
import com.example.model.UtilityLimits
import com.example.model.WishlistItem
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.YearMonth

data class UserCategoriesSnapshot(
    val categories: UserCategories,
    val isFromCache: Boolean,
)

data class PaydaySnapshot(
    val day: Int?,
    val isFromCache: Boolean,
)

data class WishlistSnapshot(
    val items: List<WishlistItem>,
    val isFromCache: Boolean,
)

data class EmergencyFundSnapshot(
    val config: EmergencyFundConfig?,
    val isFromCache: Boolean,
)

data class StreakConfigSnapshot(
    val config: StreakConfig,
    val isFromCache: Boolean,
)

data class StreakQueryResult(
    val lastExpenseDateIso: String?,
    val earliestTxDateIso: String?,
)

class UtilitiesRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    private fun userDoc(userId: String) = db.collection("users").document(userId)
    private fun settingsDoc(userId: String, docId: String) =
        userDoc(userId).collection("settings").document(docId)
    private fun txCol(userId: String) = userDoc(userId).collection("transactions")
    private fun templatesCol(userId: String) = userDoc(userId).collection("templates")
    private fun recurringCol(userId: String) = userDoc(userId).collection("recurring")
    private fun wishlistCol(userId: String) = userDoc(userId).collection("wishlist")

    fun newWishlistId(userId: String): String = wishlistCol(userId).document().id

    // --- #2 Custom Categories ---

    fun observeCategories(userId: String): Flow<UserCategoriesSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/categories"
        val listener = settingsDoc(userId, "categories")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val cats = if (snapshot.exists()) {
                        val rawThu = (snapshot.get("thu") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.distinct()
                            ?.take(UtilityLimits.MAX_CATEGORIES_PER_TYPE)
                            ?: Categories.THU
                        val rawChi = (snapshot.get("chi") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.distinct()
                            ?.take(UtilityLimits.MAX_CATEGORIES_PER_TYPE)
                            ?: Categories.CHI
                        val rawHidden = (snapshot.get("hidden") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.filter { it !in UtilityLimits.LOCKED_CATEGORIES }
                            ?.distinct()
                            ?: emptyList()
                        val mergedThu = (rawThu + listOf("Tiền đầu tháng", "Lương", "Khác")).distinct()
                        val mergedChi = (rawChi + listOf("Khác")).distinct()
                        UserCategories(
                            thu = mergedThu,
                            chi = mergedChi,
                            hidden = rawHidden,
                        )
                    } else {
                        UserCategories()
                    }
                    trySend(UserCategoriesSnapshot(cats, isFromCache = snapshot.metadata.isFromCache))
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveCategories(
        userId: String,
        categories: UserCategories,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val safeThu = (categories.thu.map { it.trim() }.filter { it.isNotEmpty() } +
            listOf("Tiền đầu tháng", "Lương", "Khác"))
            .distinct()
            .take(UtilityLimits.MAX_CATEGORIES_PER_TYPE)
        val safeChi = (categories.chi.map { it.trim() }.filter { it.isNotEmpty() } + listOf("Khác"))
            .distinct()
            .take(UtilityLimits.MAX_CATEGORIES_PER_TYPE)
        val safeHidden = categories.hidden
            .filter { it !in UtilityLimits.LOCKED_CATEGORIES }
            .distinct()
        val path = "users/$userId/settings/categories"
        settingsDoc(userId, "categories")
            .set(
                mapOf(
                    "thu" to safeThu,
                    "chi" to safeChi,
                    "hidden" to safeHidden,
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    /**
     * Renames a category across settings/categories, categoryLimits (if CHI),
     * transactions, templates, and recurring of the same type in WriteBatch chunks <= 450 ops.
     * Requires server connectivity so we never silently miss documents.
     */
    suspend fun renameCategoryBatch(
        userId: String,
        type: TxType,
        oldName: String,
        newName: String,
        currentCategories: UserCategories,
        currentCategoryLimits: Map<String, Long>,
        onProgress: (done: Int, total: Int) -> Unit,
    ): Result<Int> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        return try {
            val updatedThu = if (type == TxType.THU) {
                currentCategories.thu.map { if (it == oldName) newName else it }
            } else {
                currentCategories.thu
            }
            val updatedChi = if (type == TxType.CHI) {
                currentCategories.chi.map { if (it == oldName) newName else it }
            } else {
                currentCategories.chi
            }
            val updatedHidden = currentCategories.hidden.map { if (it == oldName) newName else it }

            // Fetch all affected documents from SERVER first.
            val txSnap = txCol(userId)
                .whereEqualTo("type", type.code)
                .whereEqualTo("category", oldName)
                .get(Source.SERVER)
                .await()
            val tplSnap = templatesCol(userId)
                .whereEqualTo("type", type.code)
                .whereEqualTo("category", oldName)
                .get(Source.SERVER)
                .await()
            val recSnap = recurringCol(userId)
                .whereEqualTo("type", type.code)
                .whereEqualTo("category", oldName)
                .get(Source.SERVER)
                .await()

            val updates = mutableListOf<Pair<DocumentReference, Map<String, Any>>>()
            txSnap.documents.forEach { doc ->
                updates.add(doc.reference to mapOf("category" to newName))
            }
            tplSnap.documents.forEach { doc ->
                updates.add(doc.reference to mapOf("category" to newName))
            }
            recSnap.documents.forEach { doc ->
                updates.add(doc.reference to mapOf("category" to newName))
            }

            // First batch updates settings/categories (+ categoryLimits if CHI & key present)
            // so Firestore rules `allowedChiKeys` immediately accepts the new key.
            val firstBatch = db.batch()
            firstBatch.set(
                settingsDoc(userId, "categories"),
                mapOf(
                    "thu" to updatedThu,
                    "chi" to updatedChi,
                    "hidden" to updatedHidden,
                ),
            )
            if (type == TxType.CHI && currentCategoryLimits.containsKey(oldName)) {
                val renamedLimits = currentCategoryLimits.entries.associate { (k, v) ->
                    (if (k == oldName) newName else k) to v
                }
                firstBatch.set(
                    settingsDoc(userId, "categoryLimits"),
                    mapOf("limits" to sanitizeCategoryLimitsWithCustom(renamedLimits, updatedChi.toSet())),
                )
            }
            val firstChunk = updates.take(400)
            firstChunk.forEach { (ref, payload) -> firstBatch.update(ref, payload) }
            val total = updates.size
            firstBatch.commit().await()
            var done = firstChunk.size
            onProgress(done, total)

            // Remaining batches (<= 450 ops each, safely below Firestore's 500-op limit).
            var index = firstChunk.size
            while (index < updates.size) {
                val chunk = updates.subList(index, minOf(index + 450, updates.size))
                val batch = db.batch()
                chunk.forEach { (ref, payload) -> batch.update(ref, payload) }
                batch.commit().await()
                done += chunk.size
                index += chunk.size
                onProgress(done, total)
            }
            Result.success(done)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.WRITE, "users/$userId/settings/categories")
            }
            Result.failure(e)
        }
    }

    // --- #4 Note Suggestions (6 months one-shot from server) ---

    suspend fun fetchRecentTransactionsForSuggestions(
        userId: String,
        today: LocalDate,
    ): Result<List<Transaction>> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val startIso = dateToIso(today.minusMonths(6))
        val path = "users/$userId/transactions"
        return try {
            val snap = txCol(userId)
                .whereGreaterThanOrEqualTo("date", startIso)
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

    // --- #5 Payday ---

    fun observePayday(userId: String): Flow<PaydaySnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/payday"
        val listener = settingsDoc(userId, "payday")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val day = if (snapshot.exists()) {
                        snapshot.getLong("day")?.toInt()?.takeIf { it in 1..31 }
                    } else {
                        null
                    }
                    trySend(PaydaySnapshot(day = day, isFromCache = snapshot.metadata.isFromCache))
                }
            }
        awaitClose { listener.remove() }
    }

    fun savePayday(
        userId: String,
        day: Int?,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val path = "users/$userId/settings/payday"
        val ref = settingsDoc(userId, "payday")
        val task = if (day == null) {
            ref.delete()
        } else {
            ref.set(mapOf("day" to day.coerceIn(1, 31)))
        }
        task
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, if (day == null) OperationType.DELETE else OperationType.WRITE, path)
                onFailure()
            }
    }

    // --- #7 Wishlist ---

    fun observeWishlist(userId: String): Flow<WishlistSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/wishlist"
        val listener = wishlistCol(userId)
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
                        runCatching { doc.toObject(WishlistItem::class.java) }.getOrNull()
                    }.sortedWith(compareBy<WishlistItem> { it.bought }.thenByDescending { it.createdAt })
                    trySend(WishlistSnapshot(items = items, isFromCache = snapshot.metadata.isFromCache))
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveWishlistItem(
        userId: String,
        wishId: String,
        isEdit: Boolean,
        name: String,
        price: Long,
        bought: Boolean,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        val safeName = name.trim().take(UtilityLimits.MAX_WISHLIST_NAME_LEN)
        if (userId.isBlank() || auth.currentUser?.uid != userId || wishId.isBlank() ||
            safeName.isEmpty() || price !in 1..Categories.MAX_AMOUNT
        ) {
            onFailure()
            return
        }
        val path = "users/$userId/wishlist/$wishId"
        val ref = wishlistCol(userId).document(wishId)
        val task = if (isEdit) {
            ref.update(
                mapOf(
                    "name" to safeName,
                    "price" to price,
                    "bought" to bought,
                )
            )
        } else {
            ref.set(
                mapOf(
                    "name" to safeName,
                    "price" to price,
                    "createdAt" to System.currentTimeMillis(),
                    "bought" to false,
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

    fun deleteWishlistItem(
        userId: String,
        wishId: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || wishId.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/wishlist/$wishId"
        wishlistCol(userId).document(wishId)
            .delete()
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.DELETE, path)
                onFailure()
            }
    }

    fun markWishlistBought(
        userId: String,
        item: WishlistItem,
        recordExpense: Boolean,
        category: String,
        todayIso: String,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId || item.id.isBlank()) {
            onFailure()
            return
        }
        val path = "users/$userId/wishlist/${item.id}"
        val batch = db.batch()
        batch.update(wishlistCol(userId).document(item.id), mapOf("bought" to true))
        if (recordExpense && item.price in 1..Categories.MAX_AMOUNT) {
            val txId = "wish_${item.id}"
            val safeCategory = category.trim().take(Categories.MAX_CATEGORY_LENGTH).ifEmpty { "Mua sắm" }
            val safeNote = item.name.trim().take(Categories.MAX_NOTE_LENGTH)
            batch.set(
                txCol(userId).document(txId),
                mapOf(
                    "type" to TxType.CHI.code,
                    "amount" to item.price,
                    "signed" to computeSigned(TxType.CHI, item.price),
                    "category" to safeCategory,
                    "note" to safeNote,
                    "date" to todayIso,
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

    // --- #8 Emergency Fund ---

    fun observeEmergencyFund(userId: String): Flow<EmergencyFundSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/emergencyFund"
        val listener = settingsDoc(userId, "emergencyFund")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val cfg = if (snapshot.exists()) {
                        EmergencyFundConfig(
                            mode = EmergencyFundMode.fromCode(snapshot.getString("mode")).code,
                            goalId = snapshot.getString("goalId") ?: "",
                            manualAmount = (snapshot.getLong("manualAmount") ?: 0L).coerceAtLeast(0L),
                        )
                    } else {
                        null
                    }
                    trySend(EmergencyFundSnapshot(config = cfg, isFromCache = snapshot.metadata.isFromCache))
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveEmergencyFund(
        userId: String,
        config: EmergencyFundConfig,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val path = "users/$userId/settings/emergencyFund"
        settingsDoc(userId, "emergencyFund")
            .set(
                mapOf(
                    "mode" to config.fundMode.code,
                    "goalId" to config.goalId.take(128),
                    "manualAmount" to config.manualAmount.coerceIn(0L, Categories.MAX_AMOUNT),
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    suspend fun fetchLast3CompleteMonthsChi(
        userId: String,
        currentMonth: YearMonth,
    ): Result<List<Transaction>> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val startIso = monthStartIso(currentMonth.minusMonths(3))
        val endIso = monthStartIso(currentMonth)
        val path = "users/$userId/transactions"
        return try {
            val snap = txCol(userId)
                .whereGreaterThanOrEqualTo("date", startIso)
                .whereLessThan("date", endIso)
                .get(Source.SERVER)
                .await()
            val items = snap.documents.mapNotNull { doc ->
                runCatching { doc.toObject(Transaction::class.java) }.getOrNull()
            }.filter { it.txType == TxType.CHI }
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

    // --- #9 Streak ---

    fun observeStreakConfig(userId: String): Flow<StreakConfigSnapshot> = callbackFlow {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            close(IllegalStateException("Chưa đăng nhập."))
            return@callbackFlow
        }
        val path = "users/$userId/settings/streak"
        val listener = settingsDoc(userId, "streak")
            .addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
                if (error != null) {
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(error, OperationType.GET, path)
                    }
                    close(error)
                    return@addSnapshotListener
                }
                if (snapshot != null) {
                    val cfg = if (snapshot.exists()) {
                        val cats = (snapshot.get("categories") as? List<*>)
                            ?.filterIsInstance<String>()
                            ?.map { it.trim() }
                            ?.filter { it.isNotEmpty() }
                            ?.distinct()
                            ?.take(UtilityLimits.MAX_CATEGORIES_PER_TYPE)
                            ?: UtilityLimits.DEFAULT_STREAK_CATEGORIES
                        val best = (snapshot.getLong("bestDays") ?: 0L).toInt().coerceAtLeast(0)
                        StreakConfig(categories = cats, bestDays = best)
                    } else {
                        StreakConfig()
                    }
                    trySend(StreakConfigSnapshot(config = cfg, isFromCache = snapshot.metadata.isFromCache))
                }
            }
        awaitClose { listener.remove() }
    }

    fun saveStreakConfig(
        userId: String,
        config: StreakConfig,
        onSuccess: () -> Unit,
        onFailure: () -> Unit,
    ) {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            onFailure()
            return
        }
        val path = "users/$userId/settings/streak"
        settingsDoc(userId, "streak")
            .set(
                mapOf(
                    "categories" to config.categories.distinct().take(UtilityLimits.MAX_CATEGORIES_PER_TYPE),
                    "bestDays" to config.bestDays.coerceIn(0, 100_000),
                )
            )
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { e ->
                handleFirestoreError(e, OperationType.WRITE, path)
                onFailure()
            }
    }

    suspend fun fetchStreakDates(
        userId: String,
        categories: List<String>,
    ): Result<StreakQueryResult> {
        if (userId.isBlank() || auth.currentUser?.uid != userId) {
            return Result.failure(IllegalStateException("Chưa đăng nhập."))
        }
        val path = "users/$userId/transactions"
        return try {
            val cleanCats = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            var latestDate: String? = null
            if (cleanCats.isNotEmpty()) {
                val catSet = cleanCats.toSet()
                // Chunk in groups of 10 to respect Firestore whereIn limits even with custom lists.
                try {
                    for (chunk in cleanCats.chunked(10)) {
                        val snap = txCol(userId)
                            .whereEqualTo("type", TxType.CHI.code)
                            .whereIn("category", chunk)
                            .orderBy("date", Query.Direction.DESCENDING)
                            .limit(1)
                            .get(Source.SERVER)
                            .await()
                        val dateStr = snap.documents.firstOrNull()?.getString("date")
                        if (dateStr != null && (latestDate == null || dateStr > latestDate)) {
                            latestDate = dateStr
                        }
                    }
                } catch (e: FirebaseFirestoreException) {
                    if (e.code == FirebaseFirestoreException.Code.FAILED_PRECONDITION) {
                        val snap = txCol(userId)
                            .whereEqualTo("type", TxType.CHI.code)
                            .get(Source.SERVER)
                            .await()
                        latestDate = snap.documents
                            .asSequence()
                            .filter { it.getString("category")?.trim() in catSet }
                            .mapNotNull { it.getString("date") }
                            .maxOrNull()
                    } else {
                        throw e
                    }
                }
            }
            val earliestDate = if (latestDate == null) {
                val snap = txCol(userId)
                    .orderBy("date", Query.Direction.ASCENDING)
                    .limit(1)
                    .get(Source.SERVER)
                    .await()
                snap.documents.firstOrNull()?.getString("date")
            } else {
                null
            }
            Result.success(
                StreakQueryResult(
                    lastExpenseDateIso = latestDate,
                    earliestTxDateIso = earliestDate,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (auth.currentUser?.uid == userId) {
                handleFirestoreError(e, OperationType.LIST, path)
            }
            Result.failure(e)
        }
    }
}
