package com.example.logic

import com.example.model.Business7DayPoint
import com.example.model.Categories
import com.example.model.CategoryComparison
import com.example.model.DailyAllowance
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.DebtSummary
import com.example.model.MonthComparison
import com.example.model.RecurringItem
import com.example.model.RevenueCostOutcome
import com.example.model.Transaction
import com.example.model.TxType
import java.time.LocalDate
import java.time.YearMonth

enum class MoneyChip(val label: String) {
    TRIPLE_ZERO("000"),
    PLUS_10K("+10k"),
    PLUS_20K("+20k"),
    PLUS_50K("+50k"),
    PLUS_100K("+100k"),
    CLEAR("Xóa"),
}

fun applyMoneyChip(currentDigits: String, chip: MoneyChip): String {
    val clean = currentDigits.filter { it.isDigit() }.take(12)
    return when (chip) {
        MoneyChip.CLEAR -> ""
        MoneyChip.TRIPLE_ZERO -> {
            if (clean.isEmpty()) return ""
            val trimmed = clean.trimStart('0')
            if (trimmed.isEmpty()) return ""
            val candidate = trimmed + "000"
            if (candidate.length > 12) clean else candidate
        }
        MoneyChip.PLUS_10K -> addMoneyDelta(clean, 10_000L)
        MoneyChip.PLUS_20K -> addMoneyDelta(clean, 20_000L)
        MoneyChip.PLUS_50K -> addMoneyDelta(clean, 50_000L)
        MoneyChip.PLUS_100K -> addMoneyDelta(clean, 100_000L)
    }
}

private fun addMoneyDelta(clean: String, delta: Long): String {
    val base = clean.toLongOrNull() ?: 0L
    val sum = base + delta
    if (sum < 0L || sum > Categories.MAX_AMOUNT) return clean
    val next = sum.toString()
    return if (next.length > 12) clean else next
}

fun computeDailyAllowance(
    spent: Long,
    limit: Long?,
    selectedMonth: YearMonth,
    today: LocalDate = LocalDate.now(),
): DailyAllowance? {
    if (limit == null || limit <= 0L) return null
    if (selectedMonth != YearMonth.from(today)) return null
    val remaining = limit - spent
    val daysLeft = (selectedMonth.lengthOfMonth() - today.dayOfMonth + 1).coerceAtLeast(1)
    val perDay = if (remaining > 0L) remaining / daysLeft else 0L
    return DailyAllowance(
        remaining = remaining,
        daysLeft = daysLeft,
        perDay = perDay,
    )
}

fun computeRevenueCostOutcome(revenue: Long, cost: Long): RevenueCostOutcome = when {
    revenue <= 0L && cost <= 0L -> RevenueCostOutcome.BothZero
    revenue == cost -> RevenueCostOutcome.BreakEven
    revenue > cost -> RevenueCostOutcome.Profit(amount = revenue - cost, revenue = revenue, cost = cost)
    else -> RevenueCostOutcome.Loss(amount = cost - revenue, revenue = revenue, cost = cost)
}

fun buildBusiness7DayPoints(
    transactions: List<Transaction>,
    today: LocalDate = LocalDate.now(),
): List<Business7DayPoint> {
    val byDate = transactions
        .filter { it.txType.isBusiness }
        .groupBy { it.date }
    return (6 downTo 0).map { offset ->
        val date = today.minusDays(offset.toLong())
        val iso = dateToIso(date)
        val items = byDate[iso].orEmpty()
        val profit = items.filter { it.txType == TxType.LAI }.sumOf { it.amount }
        val loss = items.filter { it.txType == TxType.LO }.sumOf { it.amount }
        Business7DayPoint(
            dateIso = iso,
            shortLabel = formatShortDateVn(iso),
            net = profit - loss,
            hasData = items.isNotEmpty(),
        )
    }
}

fun computeMonthComparison(
    currentMonthTxs: List<Transaction>,
    previousMonthTxs: List<Transaction>,
    selectedMonth: YearMonth,
    today: LocalDate = LocalDate.now(),
): MonthComparison {
    val prevMonth = selectedMonth.minusMonths(1)
    val isCurrentMonth = selectedMonth == YearMonth.from(today)
    val currentEndDay = if (isCurrentMonth) today.dayOfMonth else selectedMonth.lengthOfMonth()
    val prevEndDay = if (isCurrentMonth) {
        minOf(today.dayOfMonth, prevMonth.lengthOfMonth())
    } else {
        prevMonth.lengthOfMonth()
    }
    val currentEndIso = dateToIso(selectedMonth.atDay(currentEndDay))
    val prevEndIso = dateToIso(prevMonth.atDay(prevEndDay))

    val currChi = currentMonthTxs.filter { it.txType == TxType.CHI && it.date <= currentEndIso }
    val prevChi = previousMonthTxs.filter { it.txType == TxType.CHI && it.date <= prevEndIso }

    val currByCat = currChi
        .groupBy { it.category.ifBlank { "Khác" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }
    val prevByCat = prevChi
        .groupBy { it.category.ifBlank { "Khác" } }
        .mapValues { (_, list) -> list.sumOf { it.amount } }

    val categoryRows = (currByCat.keys + prevByCat.keys)
        .map { cat ->
            CategoryComparison(
                category = cat,
                currentAmount = currByCat[cat] ?: 0L,
                previousAmount = prevByCat[cat] ?: 0L,
            )
        }
        .sortedWith(
            compareByDescending<CategoryComparison> { it.currentAmount }
                .thenByDescending { it.previousAmount }
                .thenBy { it.category }
        )

    val periodLabel = if (isCurrentMonth) {
        "cùng kỳ 01-${today.dayOfMonth.toString().padStart(2, '0')}"
    } else {
        "cả tháng ${prevMonth.monthValue.toString().padStart(2, '0')}/${prevMonth.year}"
    }

    return MonthComparison(
        periodLabel = periodLabel,
        currentTotalChi = currChi.sumOf { it.amount },
        previousTotalChi = prevChi.sumOf { it.amount },
        categories = categoryRows,
    )
}

fun effectiveDueDay(dayOfMonth: Int, month: YearMonth): Int =
    dayOfMonth.coerceIn(1, month.lengthOfMonth())

fun isRecurringDue(item: RecurringItem, today: LocalDate = LocalDate.now()): Boolean {
    val currentMonth = YearMonth.from(today)
    if (item.lastDoneMonth == formatMonthKey(currentMonth)) return false
    return today.dayOfMonth >= effectiveDueDay(item.dayOfMonth, currentMonth)
}

fun recurringTxId(recurringId: String, month: YearMonth): String =
    "rec_${recurringId}_${formatMonthKey(month)}"

fun computeDebtSummary(debts: List<DebtItem>): DebtSummary {
    val unpaid = debts.filter { !it.paid }
    return DebtSummary(
        theyOweTotal = unpaid.filter { it.debtDirection == DebtDirection.THEY_OWE }.sumOf { it.amount },
        iOweTotal = unpaid.filter { it.debtDirection == DebtDirection.I_OWE }.sumOf { it.amount },
    )
}

fun debtTxId(debtId: String): String = "debt_$debtId"
