package com.example

import androidx.compose.ui.text.AnnotatedString
import com.example.logic.MoneyChip
import com.example.logic.VndVisualTransformation
import com.example.logic.applyMoneyChip
import com.example.logic.buildBusiness7DayPoints
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeDailyAllowance
import com.example.logic.computeDebtSummary
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthComparison
import com.example.logic.computeMonthlySummary
import com.example.logic.computeRevenueCostOutcome
import com.example.logic.computeSigned
import com.example.logic.effectiveDueDay
import com.example.logic.epochMillisToLocalDate
import com.example.logic.filterTransactions
import com.example.logic.formatDigitsWithDots
import com.example.logic.groupBusinessByDate
import com.example.logic.groupTransactionsByDate
import com.example.logic.isRecurringDue
import com.example.logic.localDateToEpochMillis
import com.example.logic.parseMoney
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.HistoryFilter
import com.example.model.LimitTone
import com.example.model.RecurringItem
import com.example.model.RevenueCostOutcome
import com.example.model.Transaction
import com.example.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class ViNhoLogicTest {

    private fun tx(
        id: String,
        type: TxType,
        amount: Long,
        category: String = if (type.isBusiness) "Kinh doanh" else "Khác",
        note: String = "",
        date: String = "2026-12-22",
    ) = Transaction(
        id = id,
        type = type.code,
        amount = amount,
        signed = computeSigned(type, amount),
        category = category,
        note = note,
        date = date,
    )

    @Test
    fun decemberSummaryMatchesPromptSpec() {
        val decTxs = listOf(
            tx("1", TxType.THU, 5_000_000L, "Lương", date = "2026-12-01"),
            tx("2", TxType.CHI, 35_000L, "Ăn uống", date = "2026-12-02"),
            tx("3", TxType.CHI, 120_000L, "Mua sắm", date = "2026-12-03"),
            tx("4", TxType.LAI, 300_000L, date = "2026-12-04"),
            tx("5", TxType.LO, 50_000L, date = "2026-12-05"),
        )
        val summary = computeMonthlySummary(decTxs, carry = 0L)
        assertEquals(5_000_000L, summary.thu)
        assertEquals(155_000L, summary.chi)
        assertEquals(300_000L, summary.loi)
        assertEquals(50_000L, summary.lo)
        assertEquals(250_000L, summary.laiRong)
        assertEquals(5_095_000L, summary.balance)
    }

    @Test
    fun januarySummaryWithCarryMatchesPromptSpec() {
        val janTxs = listOf(
            tx("6", TxType.CHI, 95_000L, "Ăn uống", date = "2027-01-02"),
        )
        val summary = computeMonthlySummary(janTxs, carry = 5_095_000L)
        assertEquals(0L, summary.thu)
        assertEquals(95_000L, summary.chi)
        assertEquals(0L, summary.laiRong)
        assertEquals(5_000_000L, summary.balance)
    }

    @Test
    fun emptyTransactionsAreAllZero() {
        val summary = computeMonthlySummary(emptyList(), carry = 0L)
        assertEquals(0L, summary.thu)
        assertEquals(0L, summary.chi)
        assertEquals(0L, summary.loi)
        assertEquals(0L, summary.lo)
        assertEquals(0L, summary.laiRong)
        assertEquals(0L, summary.balance)
    }

    @Test
    fun nullCarryKeepsBalanceNull() {
        val summary = computeMonthlySummary(listOf(tx("1", TxType.THU, 100_000L)), carry = null)
        assertNull(summary.balance)
    }

    @Test
    fun parseMoneyAndFormattingDots() {
        assertEquals(5_000_000L, parseMoney("5.000.000"))
        assertEquals(0L, parseMoney(""))
        assertEquals(123_456_789_012L, parseMoney("12345678901299"))
        assertEquals("5.000.000", formatDigitsWithDots("5000000"))
        assertEquals("35.000", formatDigitsWithDots("35000"))
        assertEquals("999", formatDigitsWithDots("999"))
        assertEquals("", formatDigitsWithDots(""))
    }

    @Test
    fun vndVisualTransformationOffsetMappingIsConsistent() {
        val vt = VndVisualTransformation()
        val raw = "5000000"
        val transformed = vt.filter(AnnotatedString(raw))
        assertEquals("5.000.000", transformed.text.text)

        for (i in 0..raw.length) {
            val tOffset = transformed.offsetMapping.originalToTransformed(i)
            val back = transformed.offsetMapping.transformedToOriginal(tOffset)
            assertEquals("Round-trip failed for offset $i", i, back)
        }
    }

    @Test
    fun utcDateRoundTrip() {
        val date = LocalDate.of(2026, 12, 22)
        val millis = localDateToEpochMillis(date)
        assertEquals(date, epochMillisToLocalDate(millis))
    }

    @Test
    fun limitStatusThresholdsAndCap() {
        assertNull(computeLimitStatus(100_000L, null))
        assertNull(computeLimitStatus(100_000L, 0L))

        val safe = computeLimitStatus(155_000L, 3_000_000L)!!
        assertEquals(LimitTone.SAFE, safe.tone)
        assertEquals(5, safe.rawPercent)
        assertTrue(safe.progress in 0f..0.1f)

        val warn = computeLimitStatus(2_400_000L, 3_000_000L)!!
        assertEquals(LimitTone.WARNING, warn.tone)
        assertEquals(80, warn.rawPercent)

        val exact = computeLimitStatus(3_000_000L, 3_000_000L)!!
        assertEquals(LimitTone.WARNING, exact.tone)
        assertEquals(100, exact.rawPercent)

        val over = computeLimitStatus(155_000L, 100_000L)!!
        assertEquals(LimitTone.OVER, over.tone)
        assertEquals(155, over.rawPercent)
        assertEquals(1f, over.progress)
    }

    @Test
    fun categoryFilterAndGrouping() {
        val txs = listOf(
            tx("1", TxType.CHI, 120_000L, "Mua sắm", "Áo thun", "2026-12-20"),
            tx("2", TxType.CHI, 35_000L, "Ăn uống", "Phở sáng", "2026-12-22"),
            tx("3", TxType.THU, 5_000_000L, "Lương", "Tháng 12", "2026-12-01"),
            tx("4", TxType.LAI, 300_000L, note = "Bán hàng", date = "2026-12-22"),
            tx("5", TxType.LO, 50_000L, note = "Hao hụt", date = "2026-12-22"),
        )
        val breakdown = computeCategoryBreakdown(txs)
        assertEquals(2, breakdown.size)
        assertEquals("Mua sắm", breakdown[0].category)
        assertEquals("Ăn uống", breakdown[1].category)

        assertEquals(2, filterTransactions(txs, HistoryFilter.BUSINESS, "").size)
        assertEquals(1, filterTransactions(txs, HistoryFilter.ALL, "phở").size)

        val grouped = groupTransactionsByDate(txs)
        assertEquals("2026-12-22", grouped[0].date)
        assertEquals(215_000L, grouped[0].totalSigned)

        val bizGroups = groupBusinessByDate(txs)
        assertEquals(1, bizGroups.size)
        assertEquals(250_000L, bizGroups[0].net)
    }

    @Test
    fun sameDaySortingUsesCreatedAtDescendingAndLegacyZeroLast() {
        val legacy = tx("zzz", TxType.CHI, 10_000L, "Khác", "Cũ", "2026-12-22").copy(createdAt = 0L)
        val earlier = tx("bbb", TxType.CHI, 20_000L, "Ăn uống", "Sáng", "2026-12-22").copy(createdAt = 1000L)
        val later = tx("aaa", TxType.CHI, 30_000L, "Ăn uống", "Trưa", "2026-12-22").copy(createdAt = 2000L)

        val grouped = groupTransactionsByDate(listOf(legacy, earlier, later))
        assertEquals(listOf("aaa", "bbb", "zzz"), grouped.single().items.map { it.id })
    }

    @Test
    fun applyMoneyChipRulesAndCaps() {
        assertEquals("35000", applyMoneyChip("35", MoneyChip.TRIPLE_ZERO))
        assertEquals("", applyMoneyChip("", MoneyChip.TRIPLE_ZERO))
        assertEquals("", applyMoneyChip("0", MoneyChip.TRIPLE_ZERO))
        assertEquals("50000", applyMoneyChip("", MoneyChip.PLUS_50K))
        assertEquals("85000", applyMoneyChip("35000", MoneyChip.PLUS_50K))
        assertEquals("10000", applyMoneyChip("", MoneyChip.PLUS_10K))
        assertEquals("20000", applyMoneyChip("", MoneyChip.PLUS_20K))
        assertEquals("100000", applyMoneyChip("", MoneyChip.PLUS_100K))
        assertEquals("", applyMoneyChip("35000", MoneyChip.CLEAR))
        // 12-digit cap
        assertEquals("999999999999", applyMoneyChip("999999999999", MoneyChip.PLUS_10K))
        assertEquals("1234567890", applyMoneyChip("1234567890", MoneyChip.TRIPLE_ZERO))
        assertEquals("123456789000", applyMoneyChip("123456789", MoneyChip.TRIPLE_ZERO))
    }

    @Test
    fun dailyAllowanceEdgeCases() {
        // Dec 22 -> 10 days left (22..31)
        val dec = computeDailyAllowance(
            spent = 155_000L,
            limit = 3_000_000L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 22),
        )!!
        assertEquals(2_845_000L, dec.remaining)
        assertEquals(10, dec.daysLeft)
        assertEquals(284_500L, dec.perDay)

        // Last day of month -> 1 day left
        val lastDay = computeDailyAllowance(
            spent = 2_000_000L,
            limit = 3_000_000L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 31),
        )!!
        assertEquals(1, lastDay.daysLeft)
        assertEquals(1_000_000L, lastDay.perDay)

        // Feb non-leap (28 days)
        val febNonLeap = computeDailyAllowance(
            spent = 0L,
            limit = 2_800_000L,
            selectedMonth = YearMonth.of(2026, 2),
            today = LocalDate.of(2026, 2, 1),
        )!!
        assertEquals(28, febNonLeap.daysLeft)
        assertEquals(100_000L, febNonLeap.perDay)

        // Feb leap (29 days)
        val febLeap = computeDailyAllowance(
            spent = 0L,
            limit = 2_900_000L,
            selectedMonth = YearMonth.of(2024, 2),
            today = LocalDate.of(2024, 2, 1),
        )!!
        assertEquals(29, febLeap.daysLeft)
        assertEquals(100_000L, febLeap.perDay)

        // Over / exhausted limit
        val over = computeDailyAllowance(
            spent = 3_100_000L,
            limit = 3_000_000L,
            selectedMonth = YearMonth.of(2026, 12),
            today = LocalDate.of(2026, 12, 22),
        )!!
        assertEquals(-100_000L, over.remaining)
        assertEquals(0L, over.perDay)

        // Non-current month or null limit -> null
        assertNull(
            computeDailyAllowance(0L, 3_000_000L, YearMonth.of(2026, 11), LocalDate.of(2026, 12, 22))
        )
        assertNull(
            computeDailyAllowance(0L, null, YearMonth.of(2026, 12), LocalDate.of(2026, 12, 22))
        )
    }

    @Test
    fun revenueCostOutcomes() {
        assertEquals(RevenueCostOutcome.BothZero, computeRevenueCostOutcome(0L, 0L))
        assertEquals(RevenueCostOutcome.BreakEven, computeRevenueCostOutcome(500_000L, 500_000L))
        assertEquals(
            RevenueCostOutcome.Profit(amount = 300_000L, revenue = 1_000_000L, cost = 700_000L),
            computeRevenueCostOutcome(1_000_000L, 700_000L),
        )
        assertEquals(
            RevenueCostOutcome.Loss(amount = 200_000L, revenue = 500_000L, cost = 700_000L),
            computeRevenueCostOutcome(500_000L, 700_000L),
        )
    }

    @Test
    fun business7DayPointsCrossMonthAndEmptyDays() {
        val today = LocalDate.of(2026, 12, 2)
        val txs = listOf(
            tx("1", TxType.LAI, 300_000L, date = "2026-11-26"),
            tx("2", TxType.LO, 100_000L, date = "2026-11-26"),
            tx("3", TxType.LO, 50_000L, date = "2026-12-01"),
            tx("4", TxType.CHI, 999_000L, "Ăn uống", date = "2026-12-02"), // ignored
        )
        val points = buildBusiness7DayPoints(txs, today = today)
        assertEquals(7, points.size)
        assertEquals("2026-11-26", points[0].dateIso)
        assertEquals("26/11", points[0].shortLabel)
        assertTrue(points[0].hasData)
        assertEquals(200_000L, points[0].net)

        assertFalse(points[1].hasData)
        assertEquals(0L, points[1].net)

        assertEquals("2026-12-01", points[5].dateIso)
        assertTrue(points[5].hasData)
        assertEquals(-50_000L, points[5].net)

        assertEquals("2026-12-02", points[6].dateIso)
        assertFalse(points[6].hasData)
    }

    @Test
    fun monthComparisonClampsCurrentMonthAndHandlesZeroPrev() {
        // Current month: March 31 vs Feb (28 days in 2026)
        val marchTxs = listOf(
            tx("1", TxType.CHI, 200_000L, "Ăn uống", date = "2026-03-10"),
            tx("2", TxType.CHI, 100_000L, "Đi lại", date = "2026-03-31"),
        )
        val febTxs = listOf(
            tx("3", TxType.CHI, 150_000L, "Ăn uống", date = "2026-02-28"),
        )
        val currComp = computeMonthComparison(
            currentMonthTxs = marchTxs,
            previousMonthTxs = febTxs,
            selectedMonth = YearMonth.of(2026, 3),
            today = LocalDate.of(2026, 3, 31),
        )
        assertEquals("cùng kỳ 01-31", currComp.periodLabel)
        assertEquals(300_000L, currComp.currentTotalChi)
        assertEquals(150_000L, currComp.previousTotalChi)
        val travel = currComp.categories.first { it.category == "Đi lại" }
        assertTrue(travel.isNew)
        assertEquals(100_000L, travel.diff)
        val food = currComp.categories.first { it.category == "Ăn uống" }
        assertFalse(food.isNew)
        assertEquals(50_000L, food.diff)

        // Past month: full month vs full previous month
        val pastComp = computeMonthComparison(
            currentMonthTxs = febTxs,
            previousMonthTxs = emptyList(),
            selectedMonth = YearMonth.of(2026, 2),
            today = LocalDate.of(2026, 3, 31),
        )
        assertEquals("cả tháng 01/2026", pastComp.periodLabel)
        assertTrue(pastComp.isTotalNew)
        assertEquals(150_000L, pastComp.currentTotalChi)
        assertEquals(0L, pastComp.previousTotalChi)
    }

    @Test
    fun recurringDueAndEffectiveDayClamp() {
        assertEquals(28, effectiveDueDay(31, YearMonth.of(2026, 2)))
        assertEquals(29, effectiveDueDay(31, YearMonth.of(2024, 2)))

        val rent = RecurringItem(id = "r1", name = "Tiền nhà", amount = 3_000_000L, dayOfMonth = 31)
        assertFalse(isRecurringDue(rent, LocalDate.of(2026, 2, 27)))
        assertTrue(isRecurringDue(rent, LocalDate.of(2026, 2, 28)))
        assertFalse(isRecurringDue(rent.copy(lastDoneMonth = "2026-02"), LocalDate.of(2026, 2, 28)))
        assertTrue(isRecurringDue(rent.copy(lastDoneMonth = "2026-01"), LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun debtSummaryExcludesPaidDebts() {
        val debts = listOf(
            DebtItem(id = "1", direction = DebtDirection.THEY_OWE.code, amount = 500_000L, paid = false),
            DebtItem(id = "2", direction = DebtDirection.THEY_OWE.code, amount = 200_000L, paid = true),
            DebtItem(id = "3", direction = DebtDirection.I_OWE.code, amount = 300_000L, paid = false),
            DebtItem(id = "4", direction = DebtDirection.I_OWE.code, amount = 100_000L, paid = true),
        )
        val summary = computeDebtSummary(debts)
        assertEquals(500_000L, summary.theyOweTotal)
        assertEquals(300_000L, summary.iOweTotal)
    }
}
