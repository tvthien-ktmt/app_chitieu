package com.example.logic

import com.example.model.GoalProgress
import com.example.model.HistoryFilter
import com.example.model.SavingsGoal
import com.example.model.SearchRange
import com.example.model.SearchSummary
import com.example.model.Transaction
import com.example.model.TxType
import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val STRICT_ISO_DATE_REGEX = Regex("^[0-9]{4}-(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$")
private val ISO_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")

/**
 * Strips Vietnamese diacritics and normalizes `đ`/`Đ` -> `d` for accent-insensitive search.
 */
fun normalizeVi(text: String): String {
    val lowered = text.lowercase()
        .replace('đ', 'd')
        .replace('Đ', 'd')
    val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
    return COMBINING_MARKS_REGEX.replace(decomposed, "")
}

fun searchRangeStartIso(range: SearchRange, today: LocalDate = LocalDate.now()): String? {
    val months = range.monthsBack ?: return null
    val startMonth = YearMonth.from(today).minusMonths((months - 1).toLong())
    return dateToIso(startMonth.atDay(1))
}

fun filterSearchResults(
    transactions: List<Transaction>,
    query: String,
    filter: HistoryFilter,
    minAmount: Long?,
    maxAmount: Long?,
): List<Transaction> {
    val normalizedQuery = normalizeVi(query.trim())
    return transactions.filter { tx ->
        if (tx.txType.isBusiness) return@filter false
        val matchesType = when (filter) {
            HistoryFilter.ALL -> true
            HistoryFilter.THU -> tx.txType == TxType.THU
            HistoryFilter.CHI -> tx.txType == TxType.CHI
        }
        val matchesQuery = if (normalizedQuery.isEmpty()) {
            true
        } else {
            normalizeVi(tx.note).contains(normalizedQuery) ||
                normalizeVi(tx.category).contains(normalizedQuery)
        }
        val matchesMin = minAmount == null || tx.amount >= minAmount
        val matchesMax = maxAmount == null || tx.amount <= maxAmount
        matchesType && matchesQuery && matchesMin && matchesMax
    }
}

fun computeSearchSummary(transactions: List<Transaction>): SearchSummary {
    var count = 0
    var thu = 0L
    var chi = 0L
    for (tx in transactions) {
        when (tx.txType) {
            TxType.THU -> {
                count++
                thu += tx.amount
            }
            TxType.CHI -> {
                count++
                chi += tx.amount
            }
            else -> Unit
        }
    }
    return SearchSummary(
        count = count,
        totalThu = thu,
        totalChi = chi,
    )
}

fun computeGoalProgress(
    goal: SavingsGoal,
    today: LocalDate = LocalDate.now(),
): GoalProgress {
    val safeTarget = goal.target.coerceAtLeast(1L)
    val safeSaved = goal.saved.coerceAtLeast(0L)
    val isCompleted = safeSaved >= safeTarget
    val ratio = (safeSaved.toDouble() / safeTarget.toDouble()).toFloat().coerceIn(0f, 1f)
    val percent = ((safeSaved.toDouble() / safeTarget.toDouble()) * 100.0).roundToInt()

    if (isCompleted || goal.deadline.isBlank() || !STRICT_ISO_DATE_REGEX.matches(goal.deadline)) {
        return GoalProgress(
            percent = percent,
            ratio = ratio,
            isCompleted = isCompleted,
            monthlyNeeded = null,
            isOverdue = false,
        )
    }

    val deadlineDate = runCatching { LocalDate.parse(goal.deadline, ISO_FORMATTER) }.getOrNull()
        ?: return GoalProgress(
            percent = percent,
            ratio = ratio,
            isCompleted = false,
            monthlyNeeded = null,
            isOverdue = false,
        )

    if (deadlineDate.isBefore(today)) {
        return GoalProgress(
            percent = percent,
            ratio = ratio,
            isCompleted = false,
            monthlyNeeded = null,
            isOverdue = true,
        )
    }

    val todayYm = YearMonth.from(today)
    val deadlineYm = YearMonth.from(deadlineDate)
    val monthsLeft = ((deadlineYm.year - todayYm.year) * 12 + (deadlineYm.monthValue - todayYm.monthValue) + 1)
        .coerceAtLeast(1)
    val remaining = (safeTarget - safeSaved).coerceAtLeast(0L)
    // Ceiling division so saving this amount each month reaches target on time.
    val monthlyNeeded = (remaining + monthsLeft - 1L) / monthsLeft

    return GoalProgress(
        percent = percent,
        ratio = ratio,
        isCompleted = false,
        monthlyNeeded = monthlyNeeded,
        isOverdue = false,
    )
}

fun computeTotalSaved(goals: List<SavingsGoal>): Long =
    goals.sumOf { it.saved.coerceAtLeast(0L) }

fun computeSpendable(balance: Long?, totalSaved: Long?): Long? =
    if (balance == null || totalSaved == null) null else balance - totalSaved
