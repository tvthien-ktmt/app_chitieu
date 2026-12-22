package com.example.logic

import com.example.model.Categories
import com.example.model.CategoryLimitWarning
import com.example.model.CategoryLimitWarningTone
import com.example.model.MonthlyRecap
import com.example.model.TopExpenseCategory
import com.example.model.Transaction
import com.example.model.TxType
import kotlin.math.roundToInt

/**
 * Checks whether saving a CHI transaction pushes the category spend into >= 80% warning or > 100% over.
 * Only triggers when the spend actually increases (or stays above threshold after a new/larger spend).
 */
fun checkCategoryLimitWarning(
    category: String,
    previousSpent: Long,
    newSpent: Long,
    limit: Long?,
): CategoryLimitWarning? {
    if (limit == null || limit <= 0L) return null
    if (newSpent <= previousSpent) return null
    return when {
        newSpent > limit -> CategoryLimitWarning(
            category = category,
            tone = CategoryLimitWarningTone.OVER,
        )
        newSpent.toDouble() / limit.toDouble() >= 0.8 -> CategoryLimitWarning(
            category = category,
            tone = CategoryLimitWarningTone.WARNING,
        )
        else -> null
    }
}

/**
 * Filters a raw category limits map to only valid CHI categories with positive amounts within MAX_AMOUNT.
 */
fun sanitizeCategoryLimits(raw: Map<String, Long>): Map<String, Long> {
    return raw.filter { (key, value) ->
        key in Categories.CHI && value in 1L..Categories.MAX_AMOUNT
    }
}

/**
 * Computes projected spent for a CHI category after saving a transaction in the same month.
 */
fun computeProjectedCategorySpent(
    monthTransactions: List<Transaction>,
    txId: String,
    isEdit: Boolean,
    newType: TxType,
    newAmount: Long,
    newCategory: String,
): Pair<Long, Long> {
    val safeCat = newCategory.ifBlank { "Khác" }
    val previousSpent = monthTransactions
        .filter { it.txType == TxType.CHI && it.category.ifBlank { "Khác" } == safeCat }
        .sumOf { it.amount }
    if (newType != TxType.CHI) return previousSpent to previousSpent

    val existingOldAmount = if (isEdit) {
        val existing = monthTransactions.firstOrNull { it.id == txId }
        if (existing != null && existing.txType == TxType.CHI && existing.category.ifBlank { "Khác" } == safeCat) {
            existing.amount
        } else {
            0L
        }
    } else {
        0L
    }
    val newSpent = (previousSpent - existingOldAmount + newAmount).coerceAtLeast(0L)
    return previousSpent to newSpent
}

/**
 * Builds the end-of-month recap using the exact same formula as Overview (`computeMonthlySummary`).
 * Safe against division by zero and null previous-month data (offline/loading).
 */
fun computeMonthlyRecap(
    transactions: List<Transaction>,
    previousMonthTransactions: List<Transaction>?,
): MonthlyRecap {
    val personalTxs = filterPersonalTransactions(transactions)
    val prevPersonalTxs = previousMonthTransactions?.let { filterPersonalTransactions(it) }

    if (personalTxs.isEmpty()) {
        val prevSummary = prevPersonalTxs?.let { computeMonthlySummary(it, carry = 0L) }
        val prevSurplus = prevSummary?.let { it.thu - it.chi }
        return MonthlyRecap(
            isEmpty = true,
            totalThu = 0L,
            totalChi = 0L,
            surplus = 0L,
            topCategories = emptyList(),
            largestExpense = null,
            recordedDaysCount = 0,
            chiDiffFromPrevious = prevSummary?.let { -it.chi },
            surplusDiffFromPrevious = prevSurplus?.let { -it },
            previousTotalChi = prevSummary?.chi,
            previousSurplus = prevSurplus,
        )
    }

    val summary = computeMonthlySummary(personalTxs, carry = 0L)
    val surplus = summary.thu - summary.chi

    val expenses = personalTxs.filter { it.txType == TxType.CHI }
    val totalChi = summary.chi
    val topCategories = if (totalChi > 0L) {
        expenses
            .groupBy { it.category.ifBlank { "Khác" } }
            .map { (cat, items) ->
                val sum = items.sumOf { it.amount }
                val ratio = (sum.toDouble() / totalChi.toDouble()).toFloat().coerceIn(0f, 1f)
                val percent = ((sum.toDouble() / totalChi.toDouble()) * 100.0).roundToInt()
                TopExpenseCategory(
                    category = cat,
                    amount = sum,
                    percent = percent,
                    ratio = ratio,
                )
            }
            .sortedWith(compareByDescending<TopExpenseCategory> { it.amount }.thenBy { it.category })
            .take(3)
    } else {
        emptyList()
    }

    val largestExpense = expenses.maxWithOrNull(
        compareBy<Transaction> { it.amount }
            .thenBy { it.date }
            .thenBy { it.createdAt }
            .thenBy { it.id }
    )

    val recordedDaysCount = personalTxs
        .map { it.date.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
        .size

    val prevSummary = prevPersonalTxs?.let { computeMonthlySummary(it, carry = 0L) }
    val prevSurplus = prevSummary?.let { it.thu - it.chi }

    return MonthlyRecap(
        isEmpty = false,
        totalThu = summary.thu,
        totalChi = summary.chi,
        surplus = surplus,
        topCategories = topCategories,
        largestExpense = largestExpense,
        recordedDaysCount = recordedDaysCount,
        chiDiffFromPrevious = prevSummary?.let { summary.chi - it.chi },
        surplusDiffFromPrevious = prevSurplus?.let { surplus - it },
        previousTotalChi = prevSummary?.chi,
        previousSurplus = prevSurplus,
    )
}

/**
 * Formats a signed delta comparison label for the Monthly Summary screen while respecting hide-amounts mode.
 */
fun displayRecapDelta(
    diff: Long?,
    hide: Boolean,
    higherIsBetter: Boolean,
): String {
    if (diff == null) return "—"
    if (hide) return MASKED_MONEY
    return when {
        diff > 0L -> "tăng ${formatMoney(diff)}"
        diff < 0L -> "giảm ${formatMoney(-diff)}"
        else -> "không đổi"
    }
}
