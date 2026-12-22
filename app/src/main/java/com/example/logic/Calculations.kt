package com.example.logic

import com.example.model.CategoryBreakdown
import com.example.model.DailyBusinessGroup
import com.example.model.DailyGroup
import com.example.model.HistoryFilter
import com.example.model.LimitStatus
import com.example.model.LimitTone
import com.example.model.MonthlySummary
import com.example.model.Transaction
import com.example.model.TxType
import kotlin.math.roundToInt

fun computeSigned(type: TxType, amount: Long): Long =
    if (type.isPositive) amount else -amount

fun sortTransactionsNewestFirst(transactions: List<Transaction>): List<Transaction> =
    transactions.sortedWith(
        compareByDescending<Transaction> { it.date }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id }
    )

fun computeMonthlySummary(
    transactions: List<Transaction>,
    carry: Long?,
): MonthlySummary {
    var thu = 0L
    var chi = 0L
    var loi = 0L
    var lo = 0L
    for (tx in transactions) {
        when (tx.txType) {
            TxType.THU -> thu += tx.amount
            TxType.CHI -> chi += tx.amount
            TxType.LAI -> loi += tx.amount
            TxType.LO -> lo += tx.amount
        }
    }
    return MonthlySummary(
        thu = thu,
        chi = chi,
        loi = loi,
        lo = lo,
        carry = carry,
    )
}

fun computeCategoryBreakdown(transactions: List<Transaction>): List<CategoryBreakdown> {
    val expenses = transactions.filter { it.txType == TxType.CHI }
    val totalChi = expenses.sumOf { it.amount }
    if (totalChi <= 0L) return emptyList()
    return expenses
        .groupBy { it.category.ifBlank { "Khác" } }
        .map { (cat, list) ->
            val sum = list.sumOf { it.amount }
            CategoryBreakdown(
                category = cat,
                amount = sum,
                ratio = (sum.toFloat() / totalChi.toFloat()).coerceIn(0f, 1f),
            )
        }
        .sortedByDescending { it.amount }
}

fun filterTransactions(
    transactions: List<Transaction>,
    filter: HistoryFilter,
    query: String,
): List<Transaction> {
    val trimmed = query.trim().lowercase()
    return transactions.filter { tx ->
        val matchesFilter = when (filter) {
            HistoryFilter.ALL -> true
            HistoryFilter.THU -> tx.txType == TxType.THU
            HistoryFilter.CHI -> tx.txType == TxType.CHI
            HistoryFilter.BUSINESS -> tx.txType.isBusiness
        }
        val matchesQuery = if (trimmed.isEmpty()) {
            true
        } else {
            tx.note.lowercase().contains(trimmed) || tx.category.lowercase().contains(trimmed)
        }
        matchesFilter && matchesQuery
    }
}

fun groupTransactionsByDate(transactions: List<Transaction>): List<DailyGroup> {
    return sortTransactionsNewestFirst(transactions)
        .groupBy { it.date }
        .entries
        .sortedByDescending { it.key }
        .map { (date, items) ->
            DailyGroup(
                date = date,
                totalSigned = items.sumOf { it.signed },
                items = items,
            )
        }
}

fun groupBusinessByDate(transactions: List<Transaction>): List<DailyBusinessGroup> {
    return sortTransactionsNewestFirst(transactions.filter { it.txType.isBusiness })
        .groupBy { it.date }
        .entries
        .sortedByDescending { it.key }
        .map { (date, items) ->
            DailyBusinessGroup(
                date = date,
                profit = items.filter { it.txType == TxType.LAI }.sumOf { it.amount },
                loss = items.filter { it.txType == TxType.LO }.sumOf { it.amount },
                items = items,
            )
        }
}

fun computeLimitStatus(spent: Long, limit: Long?): LimitStatus? {
    if (limit == null || limit <= 0L) return null
    val rawRatio = spent.toDouble() / limit.toDouble()
    val rawPercent = (rawRatio * 100.0).roundToInt()
    val tone = when {
        spent > limit -> LimitTone.OVER
        rawRatio >= 0.8 -> LimitTone.WARNING
        else -> LimitTone.SAFE
    }
    return LimitStatus(
        spent = spent,
        limit = limit,
        rawPercent = rawPercent,
        progress = rawRatio.toFloat().coerceIn(0f, 1f),
        tone = tone,
    )
}
