package com.example.logic

import com.example.model.BusinessFundSummary
import com.example.model.BusinessMonthSummary
import com.example.model.BusinessTimelineDay
import com.example.model.BusinessTimelineItem
import com.example.model.CapitalEntry
import com.example.model.CapitalType
import com.example.model.StrictRevCostOutcome
import com.example.model.Transaction
import com.example.model.TxType
import java.time.LocalDate
import java.time.YearMonth

/**
 * Returns today when viewing the current month, or the 1st day of [selectedMonth]
 * when browsing a past or future month so entries land in the month the user expects.
 */
fun defaultBusinessDateFor(selectedMonth: YearMonth, today: LocalDate): LocalDate =
    if (YearMonth.from(today) == selectedMonth) today else selectedMonth.atDay(1)

/**
 * Strictly keeps only personal transactions (THU and CHI).
 * Business entries (LAI, LO) are excluded from every personal calculation and view.
 */
fun filterPersonalTransactions(transactions: List<Transaction>): List<Transaction> =
    transactions.filter { it.txType == TxType.THU || it.txType == TxType.CHI }

fun computeBusinessMonthSummary(transactions: List<Transaction>): BusinessMonthSummary {
    var loi = 0L
    var lo = 0L
    for (tx in transactions) {
        when (tx.txType) {
            TxType.LAI -> loi += tx.amount
            TxType.LO -> lo += tx.amount
            else -> Unit
        }
    }
    return BusinessMonthSummary(loi = loi, lo = lo)
}

/**
 * Pure all-time business fund calculation:
 * `currentFund = Σ VON - Σ RUT + Σ LAI - Σ LO`
 */
fun computeBusinessFundSummary(
    capitalEntries: List<CapitalEntry>,
    transactions: List<Transaction>,
): BusinessFundSummary {
    var totalVon = 0L
    var totalRut = 0L
    for (entry in capitalEntries) {
        when (entry.capitalType) {
            CapitalType.VON -> totalVon += entry.amount
            CapitalType.RUT -> totalRut += entry.amount
        }
    }
    var netProfitLoss = 0L
    for (tx in transactions) {
        when (tx.txType) {
            TxType.LAI -> netProfitLoss += tx.amount
            TxType.LO -> netProfitLoss -= tx.amount
            else -> Unit
        }
    }
    return BusinessFundSummary(
        totalVon = totalVon,
        totalRut = totalRut,
        netProfitLoss = netProfitLoss,
    )
}

/**
 * Strict optional "Tiền bán được − Tiền hàng" calculator:
 * requires BOTH fields to be filled and > 0 so leaving cost empty never records fake profit.
 */
fun evaluateStrictRevenueCost(
    revenueDigits: String,
    costDigits: String,
): StrictRevCostOutcome {
    val revenue = parseMoney(revenueDigits)
    val cost = parseMoney(costDigits)
    if (revenue <= 0L || cost <= 0L) return StrictRevCostOutcome.MissingFields
    return when {
        revenue == cost -> StrictRevCostOutcome.BreakEven
        revenue > cost -> StrictRevCostOutcome.Profit(
            amount = revenue - cost,
            revenue = revenue,
            cost = cost,
        )
        else -> StrictRevCostOutcome.Loss(
            amount = cost - revenue,
            revenue = revenue,
            cost = cost,
        )
    }
}

/**
 * Returns the projected negative fund balance when withdrawing more than [currentFund],
 * or null if the withdrawal stays >= 0 (or fund is still unknown/loading).
 */
fun computeWithdrawOverflow(
    currentFund: Long?,
    withdrawAmount: Long,
): Long? {
    if (currentFund == null || withdrawAmount <= 0L) return null
    val projected = currentFund - withdrawAmount
    return if (projected < 0L) projected else null
}

/**
 * Combines business profit/loss transactions (LAI/LO) and capital entries (VON/RUT)
 * into a single daily timeline sorted newest first.
 * Capital movements NEVER count toward daily profit/loss totals.
 */
fun buildBusinessTimelineByDate(
    transactions: List<Transaction>,
    capitalEntries: List<CapitalEntry>,
): List<BusinessTimelineDay> {
    val items = buildList<BusinessTimelineItem> {
        transactions.filter { it.txType.isBusiness }.forEach { tx ->
            add(BusinessTimelineItem.ProfitLoss(tx))
        }
        capitalEntries.forEach { entry ->
            add(BusinessTimelineItem.Capital(entry))
        }
    }
    if (items.isEmpty()) return emptyList()

    val sorted = items.sortedWith(
        compareByDescending<BusinessTimelineItem> { it.date }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id }
    )
    return sorted
        .groupBy { it.date }
        .entries
        .sortedByDescending { it.key }
        .map { (date, dayItems) ->
            var profit = 0L
            var loss = 0L
            var von = 0L
            var rut = 0L
            for (item in dayItems) {
                when (item) {
                    is BusinessTimelineItem.ProfitLoss -> when (item.tx.txType) {
                        TxType.LAI -> profit += item.tx.amount
                        TxType.LO -> loss += item.tx.amount
                        else -> Unit
                    }
                    is BusinessTimelineItem.Capital -> when (item.entry.capitalType) {
                        CapitalType.VON -> von += item.entry.amount
                        CapitalType.RUT -> rut += item.entry.amount
                    }
                }
            }
            BusinessTimelineDay(
                date = date,
                profit = profit,
                loss = loss,
                capitalAdded = von,
                capitalWithdrawn = rut,
                items = dayItems,
            )
        }
}
