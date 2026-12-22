package com.example

import androidx.compose.ui.text.AnnotatedString
import com.example.logic.MASKED_MONEY
import com.example.logic.MASKED_PERCENT
import com.example.logic.MoneyChip
import com.example.logic.VndVisualTransformation
import com.example.logic.applyMoneyChip
import com.example.logic.buildBusiness7DayPoints
import com.example.logic.checkCategoryLimitWarning
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeDailyAllowance
import com.example.logic.computeDebtSummary
import com.example.logic.computeGoalProgress
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthComparison
import com.example.logic.computeMonthlyRecap
import com.example.logic.computeMonthlySummary
import com.example.logic.computeProjectedCategorySpent
import com.example.logic.computeRevenueCostOutcome
import com.example.logic.computeSearchSummary
import com.example.logic.computeSigned
import com.example.logic.computeSpendable
import com.example.logic.computeTotalSaved
import com.example.logic.displayComparisonDelta
import com.example.logic.displayMoney
import com.example.logic.displayNegativeMoney
import com.example.logic.displayOutcomeLabel
import com.example.logic.displayPercent
import com.example.logic.displayProfitLossPair
import com.example.logic.displayRecapDelta
import com.example.logic.displaySigned
import com.example.logic.effectiveDueDay
import com.example.logic.epochMillisToLocalDate
import com.example.logic.filterSearchResults
import com.example.logic.filterTransactions
import com.example.logic.formatDigitsWithDots
import com.example.logic.formatMoney
import com.example.logic.formatSigned
import com.example.logic.groupBusinessByDate
import com.example.logic.groupTransactionsByDate
import com.example.logic.isRecurringDue
import com.example.logic.localDateToEpochMillis
import com.example.logic.normalizeVi
import com.example.logic.parseMoney
import com.example.logic.sanitizeCategoryLimits
import com.example.logic.searchRangeStartIso
import com.example.model.CategoryLimitWarningTone
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.HistoryFilter
import com.example.model.LimitTone
import com.example.model.RecurringItem
import com.example.model.RevenueCostOutcome
import com.example.model.SavingsGoal
import com.example.model.SearchRange
import com.example.model.Transaction
import com.example.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.logic.MoneyExprEval
import com.example.logic.VndExpressionVisualTransformation
import com.example.logic.appendCalcOperator
import com.example.logic.applyMoneyChipToExpression
import com.example.logic.buildMonthCalendarCells
import com.example.logic.canModifyCategory
import com.example.logic.computeEmergencyFundStatus
import com.example.logic.computeNoteSuggestions
import com.example.logic.computePaydayCountdown
import com.example.logic.computeStreakStatus
import com.example.logic.computeWishlistItemStatus
import com.example.logic.evaluateMoneyExpression
import com.example.logic.formatCompactVnd
import com.example.logic.formatExpressionWithDots
import com.example.logic.formatMonthsCovered
import com.example.logic.hasCalcOperator
import com.example.logic.monthLeadingBlankSlots
import com.example.logic.resolveEmergencyFundAmount
import com.example.logic.sanitizeCategoryLimitsWithCustom
import com.example.logic.sanitizeMoneyExpression
import com.example.logic.validateCategoryName
import com.example.logic.buildBusinessTimelineByDate
import com.example.logic.computeBusinessFundSummary
import com.example.logic.computeBusinessMonthSummary
import com.example.logic.computeWithdrawOverflow
import com.example.logic.defaultBusinessDateFor
import com.example.logic.evaluateStrictRevenueCost
import com.example.logic.filterPersonalTransactions
import com.example.model.CapitalEntry
import com.example.model.CapitalType
import com.example.model.EmergencyFundMode
import com.example.model.EmergencyFundTone
import com.example.model.PaydayTone
import com.example.model.StrictRevCostOutcome
import com.example.model.WishlistItem
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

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
        assertEquals(4_845_000L, summary.balance)
    }

    @Test
    fun januarySummaryWithCarryMatchesPromptSpec() {
        val janTxs = listOf(
            tx("6", TxType.CHI, 95_000L, "Ăn uống", date = "2027-01-02"),
        )
        val summary = computeMonthlySummary(janTxs, carry = 4_845_000L)
        assertEquals(0L, summary.thu)
        assertEquals(95_000L, summary.chi)
        assertEquals(4_750_000L, summary.balance)
    }

    @Test
    fun emptyTransactionsAreAllZero() {
        val summary = computeMonthlySummary(emptyList(), carry = 0L)
        assertEquals(0L, summary.thu)
        assertEquals(0L, summary.chi)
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

        assertEquals(
            listOf("1", "2", "3"),
            filterTransactions(txs, HistoryFilter.ALL, "").map { it.id },
        )
        assertEquals(1, filterTransactions(txs, HistoryFilter.ALL, "phở").size)

        val grouped = groupTransactionsByDate(txs)
        assertEquals("2026-12-22", grouped[0].date)
        assertEquals(-35_000L, grouped[0].totalSigned)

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

    @Test
    fun displayHelpersMaskAllNumbersSignsAndLabels() {
        assertEquals(formatMoney(150_000L), displayMoney(150_000L, hide = false))
        assertEquals(MASKED_MONEY, displayMoney(150_000L, hide = true))

        assertEquals(formatSigned(200_000L), displaySigned(200_000L, hide = false))
        assertEquals(MASKED_MONEY, displaySigned(200_000L, hide = true))
        assertEquals(MASKED_MONEY, displaySigned(-200_000L, hide = true))

        assertEquals("-${formatMoney(50_000L)}", displayNegativeMoney(50_000L, hide = false))
        assertEquals(formatMoney(0L), displayNegativeMoney(0L, hide = false))
        assertEquals(MASKED_MONEY, displayNegativeMoney(50_000L, hide = true))

        assertEquals("75%", displayPercent(75, hide = false))
        assertEquals(MASKED_PERCENT, displayPercent(75, hide = true))

        assertEquals(
            "Lời ${formatMoney(300_000L)} · Lỗ ${formatMoney(50_000L)}",
            displayProfitLossPair(300_000L, 50_000L, hide = false),
        )
        assertEquals(MASKED_MONEY, displayProfitLossPair(300_000L, 50_000L, hide = true))

        assertEquals("Lời ${formatMoney(120_000L)}", displayOutcomeLabel(true, 120_000L, hide = false))
        assertEquals("Lỗ ${formatMoney(80_000L)}", displayOutcomeLabel(false, 80_000L, hide = false))
        assertEquals(MASKED_MONEY, displayOutcomeLabel(true, 120_000L, hide = true))
        assertEquals(MASKED_MONEY, displayOutcomeLabel(false, 80_000L, hide = true))

        assertEquals("mới", displayComparisonDelta(100_000L, 0L, hide = false))
        assertEquals("tăng ${formatMoney(50_000L)}", displayComparisonDelta(150_000L, 100_000L, hide = false))
        assertEquals("giảm ${formatMoney(40_000L)}", displayComparisonDelta(60_000L, 100_000L, hide = false))
        assertEquals("không đổi", displayComparisonDelta(100_000L, 100_000L, hide = false))
        assertEquals(MASKED_MONEY, displayComparisonDelta(150_000L, 100_000L, hide = true))
    }

    @Test
    fun normalizeViAndSearchRangeStartIso() {
        assertEquals("an uong", normalizeVi("Ăn uống"))
        assertEquals("di lai", normalizeVi("Đi lại"))
        assertEquals("sua xe dak lak", normalizeVi("Sửa xe Đắk Lắk"))

        val today = LocalDate.of(2026, 12, 22)
        assertEquals("2026-10-01", searchRangeStartIso(SearchRange.THREE_MONTHS, today))
        assertEquals("2026-01-01", searchRangeStartIso(SearchRange.TWELVE_MONTHS, today))
        assertNull(searchRangeStartIso(SearchRange.ALL, today))
    }

    @Test
    fun filterSearchResultsAndSummary() {
        val txs = listOf(
            tx("1", TxType.THU, 5_000_000L, "Lương", "Lương tháng 12", "2026-12-01"),
            tx("2", TxType.CHI, 35_000L, "Ăn uống", "Phở bò sáng", "2026-12-05"),
            tx("3", TxType.CHI, 120_000L, "Đi lại", "Đổ xăng Đắk Lắk", "2026-12-06"),
            tx("4", TxType.LAI, 300_000L, note = "Bán áo", date = "2026-12-07"),
            tx("5", TxType.LO, 50_000L, note = "Hao hụt", date = "2026-12-08"),
        )

        // Diacritic & đ/Đ insensitive query
        assertEquals(listOf("3"), filterSearchResults(txs, "dak lak", HistoryFilter.ALL, null, null).map { it.id })
        assertEquals(listOf("2"), filterSearchResults(txs, "an uong", HistoryFilter.ALL, null, null).map { it.id })
        assertEquals(listOf("3"), filterSearchResults(txs, "di lai", HistoryFilter.CHI, null, null).map { it.id })

        // Personal only: LAI/LO excluded from search results and summary
        assertEquals(
            listOf("1", "2", "3"),
            filterSearchResults(txs, "", HistoryFilter.ALL, null, null).map { it.id },
        )

        // Amount bounds (still personal only)
        assertEquals(
            listOf("3"),
            filterSearchResults(txs, "", HistoryFilter.ALL, 50_000L, 300_000L).map { it.id },
        )

        val summary = computeSearchSummary(txs)
        assertEquals(3, summary.count)
        assertEquals(5_000_000L, summary.totalThu)
        assertEquals(155_000L, summary.totalChi)
    }

    @Test
    fun savingsGoalProgressAndSpendable() {
        val today = LocalDate.of(2026, 12, 22)

        // Deadline in Feb 2027 -> Dec 2026, Jan 2027, Feb 2027 = 3 months inclusive
        // Remaining = 1_000_000 -> ceil(1_000_000 / 3) = 333_334
        val active = SavingsGoal(
            id = "g1",
            name = "Mua xe",
            target = 3_000_000L,
            saved = 2_000_000L,
            deadline = "2027-02-28",
        )
        val activeProgress = computeGoalProgress(active, today)
        assertFalse(activeProgress.isCompleted)
        assertFalse(activeProgress.isOverdue)
        assertEquals(67, activeProgress.percent)
        assertEquals(333_334L, activeProgress.monthlyNeeded)

        // Past deadline
        val overdue = active.copy(deadline = "2026-12-21")
        val overdueProgress = computeGoalProgress(overdue, today)
        assertTrue(overdueProgress.isOverdue)
        assertNull(overdueProgress.monthlyNeeded)

        // Completed even if deadline passed
        val done = overdue.copy(saved = 3_500_000L)
        val doneProgress = computeGoalProgress(done, today)
        assertTrue(doneProgress.isCompleted)
        assertFalse(doneProgress.isOverdue)
        assertNull(doneProgress.monthlyNeeded)
        assertEquals(1f, doneProgress.ratio)

        // No deadline
        val noDeadline = active.copy(deadline = "")
        val noDeadlineProgress = computeGoalProgress(noDeadline, today)
        assertFalse(noDeadlineProgress.isOverdue)
        assertNull(noDeadlineProgress.monthlyNeeded)

        // Total saved & spendable
        val total = computeTotalSaved(listOf(active, SavingsGoal(id = "g2", saved = 500_000L, target = 1_000_000L)))
        assertEquals(2_500_000L, total)
        assertEquals(1_500_000L, computeSpendable(4_000_000L, total))
        assertEquals(-500_000L, computeSpendable(2_000_000L, total))
        assertNull(computeSpendable(null, total))
        assertNull(computeSpendable(4_000_000L, null))
    }

    @Test
    fun categoryLimitsSanitizeWarningAndProjectedSpent() {
        val raw = mapOf(
            "Ăn uống" to 100_000L,
            "Đi lại" to 0L,
            "Mua sắm" to -5_000L,
            "Lương" to 5_000_000L,
            "Kinh doanh" to 1_000_000L,
            "Khác" to 1_000_000_000_000L,
        )
        assertEquals(mapOf("Ăn uống" to 100_000L), sanitizeCategoryLimits(raw))

        // Thresholds: <80% -> null, 80-100% -> WARNING, >100% -> OVER
        assertNull(checkCategoryLimitWarning("Ăn uống", 0L, 79_000L, 100_000L))
        assertEquals(
            CategoryLimitWarningTone.WARNING,
            checkCategoryLimitWarning("Ăn uống", 0L, 80_000L, 100_000L)?.tone,
        )
        assertEquals(
            CategoryLimitWarningTone.WARNING,
            checkCategoryLimitWarning("Ăn uống", 0L, 85_000L, 100_000L)?.tone,
        )
        assertEquals(
            CategoryLimitWarningTone.WARNING,
            checkCategoryLimitWarning("Ăn uống", 85_000L, 100_000L, 100_000L)?.tone,
        )
        assertEquals(
            CategoryLimitWarningTone.OVER,
            checkCategoryLimitWarning("Ăn uống", 85_000L, 115_000L, 100_000L)?.tone,
        )
        // Decreasing spend or missing limit never warns
        assertNull(checkCategoryLimitWarning("Ăn uống", 120_000L, 90_000L, 100_000L))
        assertNull(checkCategoryLimitWarning("Ăn uống", 0L, 200_000L, null))

        // Projected spent on add & edit (matches example: Ăn uống 100k limit, 85k then +30k = 115k)
        val existing = listOf(tx("t1", TxType.CHI, 85_000L, "Ăn uống", "Cơm", "2026-12-10"))
        val (prevAdd, nextAdd) = computeProjectedCategorySpent(
            existing, "t2", isEdit = false, newType = TxType.CHI, newAmount = 30_000L, newCategory = "Ăn uống"
        )
        assertEquals(85_000L, prevAdd)
        assertEquals(115_000L, nextAdd)

        val (prevEdit, nextEdit) = computeProjectedCategorySpent(
            existing, "t1", isEdit = true, newType = TxType.CHI, newAmount = 90_000L, newCategory = "Ăn uống"
        )
        assertEquals(85_000L, prevEdit)
        assertEquals(90_000L, nextEdit)
    }

    @Test
    fun monthlyRecapMatchesSummaryAndHandlesEmptyAndZeroChi() {
        val decTxs = listOf(
            tx("1", TxType.THU, 5_000_000L, "Lương", date = "2026-12-01"),
            tx("2", TxType.CHI, 500_000L, "Ăn uống", "Ăn nhóm", date = "2026-12-02"),
            tx("3", TxType.CHI, 300_000L, "Đi lại", "Xăng", date = "2026-12-02"),
            tx("4", TxType.CHI, 150_000L, "Mua sắm", "Áo", date = "2026-12-03"),
            tx("5", TxType.CHI, 50_000L, "Khác", "Lặt vặt", date = "2026-12-04"),
            tx("6", TxType.LAI, 400_000L, date = "2026-12-05"),
            tx("7", TxType.LO, 100_000L, date = "2026-12-05"),
        )
        val novTxs = listOf(
            tx("n1", TxType.THU, 4_000_000L, "Lương", date = "2026-11-01"),
            tx("n2", TxType.CHI, 1_200_000L, "Ăn uống", date = "2026-11-02"),
        )
        val summary = computeMonthlySummary(decTxs, carry = 0L)
        val recap = computeMonthlyRecap(decTxs, novTxs)

        assertFalse(recap.isEmpty)
        assertEquals(summary.thu, recap.totalThu)
        assertEquals(summary.chi, recap.totalChi)
        assertEquals(summary.thu - summary.chi, recap.surplus)
        assertEquals(4_000_000L, recap.surplus)
        assertEquals(4, recap.recordedDaysCount) // day 5 only had LAI/LO

        // Top 3 categories
        assertEquals(3, recap.topCategories.size)
        assertEquals("Ăn uống", recap.topCategories[0].category)
        assertEquals(50, recap.topCategories[0].percent)
        assertEquals("Đi lại", recap.topCategories[1].category)
        assertEquals(30, recap.topCategories[1].percent)
        assertEquals("Mua sắm", recap.topCategories[2].category)
        assertEquals(15, recap.topCategories[2].percent)

        assertEquals("2", recap.largestExpense?.id)
        assertEquals(-200_000L, recap.chiDiffFromPrevious)
        assertEquals(1_200_000L, recap.surplusDiffFromPrevious)

        // Business-only month is empty for personal recap
        val lossOnly = listOf(tx("l1", TxType.LO, 200_000L, date = "2026-12-01"))
        val lossRecap = computeMonthlyRecap(lossOnly, previousMonthTransactions = null)
        assertTrue(lossRecap.isEmpty)
        assertEquals(0L, lossRecap.surplus)
        assertTrue(lossRecap.topCategories.isEmpty())
        assertNull(lossRecap.largestExpense)
        assertNull(lossRecap.chiDiffFromPrevious)
        assertNull(lossRecap.surplusDiffFromPrevious)

        // Empty month
        val emptyRecap = computeMonthlyRecap(emptyList(), previousMonthTransactions = novTxs)
        assertTrue(emptyRecap.isEmpty)
        assertEquals(0, emptyRecap.recordedDaysCount)
        assertTrue(emptyRecap.topCategories.isEmpty())
        assertNull(emptyRecap.largestExpense)

        // Recap delta formatting & hide mode
        assertEquals("—", displayRecapDelta(null, hide = false, higherIsBetter = true))
        assertEquals(MASKED_MONEY, displayRecapDelta(100_000L, hide = true, higherIsBetter = true))
        assertEquals("tăng ${formatMoney(100_000L)}", displayRecapDelta(100_000L, hide = false, higherIsBetter = true))
        assertEquals("giảm ${formatMoney(100_000L)}", displayRecapDelta(-100_000L, hide = false, higherIsBetter = false))
        assertEquals("không đổi", displayRecapDelta(0L, hide = false, higherIsBetter = false))
    }

    @Test
    fun calculatorExpressionEvaluatesAndValidatesCorrectly() {
        assertEquals(MoneyExprEval.Empty, evaluateMoneyExpression(""))
        assertEquals(MoneyExprEval.Empty, evaluateMoneyExpression("+-"))

        val sum = evaluateMoneyExpression("35000+20000+15000")
        assertEquals(MoneyExprEval.Valid(70_000L, hasOperators = true), sum)

        val diff = evaluateMoneyExpression("100000−35000+5000")
        assertEquals(MoneyExprEval.Valid(70_000L, hasOperators = true), diff)

        // Trailing operator evaluates running total cleanly while typing
        assertEquals(MoneyExprEval.Valid(35_000L, hasOperators = true), evaluateMoneyExpression("35000+"))
        assertEquals(MoneyExprEval.Valid(35_000L, hasOperators = false), evaluateMoneyExpression("35000"))

        // Invalid: <= 0 or > 12 digits
        assertTrue(evaluateMoneyExpression("10000-10000") is MoneyExprEval.Invalid)
        assertTrue(evaluateMoneyExpression("10000-20000") is MoneyExprEval.Invalid)
        assertTrue(evaluateMoneyExpression("999999999999+1") is MoneyExprEval.Invalid)
        assertTrue(evaluateMoneyExpression("1234567890123") is MoneyExprEval.Invalid)

        // Operator sanitization and helpers
        assertEquals("35000-20000", sanitizeMoneyExpression("35.000+−20,000"))
        assertTrue(hasCalcOperator("35000+20000"))
        assertFalse(hasCalcOperator("35000"))
        assertEquals("35000-", appendCalcOperator("35000+", '−'))
        assertEquals("", appendCalcOperator("", '+'))
    }

    @Test
    fun calculatorChipsAndVisualTransformation() {
        assertEquals("35000+20000", applyMoneyChipToExpression("35000+20", MoneyChip.TRIPLE_ZERO))
        assertEquals("35000+30000", applyMoneyChipToExpression("35000+20000", MoneyChip.PLUS_10K))
        assertEquals("35000+50000", applyMoneyChipToExpression("35000+", MoneyChip.PLUS_50K))
        assertEquals("", applyMoneyChipToExpression("35000+20000", MoneyChip.CLEAR))

        assertEquals("35.000 + 20.000 − 5.000", formatExpressionWithDots("35000+20000-5000"))

        val vt = VndExpressionVisualTransformation()
        val raw = "35000+20000"
        val transformed = vt.filter(AnnotatedString(raw))
        assertEquals("35.000 + 20.000", transformed.text.text)

        for (i in 0..raw.length) {
            val tOffset = transformed.offsetMapping.originalToTransformed(i)
            val back = transformed.offsetMapping.transformedToOriginal(tOffset)
            assertEquals("Expression round-trip failed for offset $i", i, back)
        }
    }

    @Test
    fun customCategoryValidationAndSanitization() {
        assertFalse(canModifyCategory("Khác"))
        assertFalse(canModifyCategory("Kinh doanh"))
        assertTrue(canModifyCategory("Cà phê"))

        val existing = listOf("Ăn uống", "Đi lại", "Khác")
        assertTrue(validateCategoryName("", existing) != null)
        assertTrue(validateCategoryName("an uong", existing) != null) // diacritic duplicate
        assertTrue(validateCategoryName("A".repeat(31), existing) != null)
        assertNull(validateCategoryName("Cà phê", existing))
        assertTrue(validateCategoryName("Kinh doanh", existing) != null)
        assertTrue(validateCategoryName("kinh doanh", existing) != null)
        // Renaming same category without changing case/diacritic is allowed
        assertNull(validateCategoryName("Ăn uống", existing, excludingName = "Ăn uống"))

        val limits = sanitizeCategoryLimitsWithCustom(
            raw = mapOf("Cà phê" to 200_000L, "Lạ" to 100_000L, "Ăn uống" to 0L),
            allowedChi = setOf("Ăn uống", "Cà phê", "Khác"),
        )
        assertEquals(mapOf("Cà phê" to 200_000L), limits)
    }

    @Test
    fun noteSuggestionsDeduplicateSortAndMatchDiacritics() {
        val list = listOf(
            tx("1", TxType.CHI, 25_000L, "Ăn uống", "Cà phê sữa", "2026-12-01").copy(createdAt = 100),
            tx("2", TxType.CHI, 30_000L, "Ăn uống", "Cà phê sữa", "2026-12-10").copy(createdAt = 200),
            tx("3", TxType.CHI, 45_000L, "Ăn uống", "Cà phê muối", "2026-12-15").copy(createdAt = 300),
            tx("4", TxType.THU, 100_000L, "Lương", "Cà phê hoàn tiền", "2026-12-16").copy(createdAt = 400),
            tx("5", TxType.LAI, 50_000L, "Kinh doanh", "Cà phê bán", "2026-12-16").copy(createdAt = 500),
        )
        val suggestions = computeNoteSuggestions(list, TxType.CHI, "ca phe")
        assertEquals(2, suggestions.size)
        // Highest frequency first, latest amount kept
        assertEquals("Cà phê sữa", suggestions[0].note)
        assertEquals(30_000L, suggestions[0].amount)
        assertEquals(2, suggestions[0].count)
        assertEquals("Cà phê muối", suggestions[1].note)
        assertEquals(45_000L, suggestions[1].amount)

        assertTrue(computeNoteSuggestions(list, TxType.LAI, "ca phe").isEmpty())
        assertTrue(computeNoteSuggestions(list, TxType.CHI, "   ").isEmpty())
    }

    @Test
    fun paydayCountdownNormalTodayBrokeAndFebClamp() {
        val normal = computePaydayCountdown(
            paydayDay = 25,
            availableBalance = 1_000_000L,
            today = LocalDate.of(2026, 12, 20),
        )!!
        assertEquals(5, normal.daysLeft)
        assertEquals(200_000L, normal.dailyAvailable)
        assertEquals(PaydayTone.NORMAL, normal.tone)

        val today = computePaydayCountdown(
            paydayDay = 25,
            availableBalance = 500_000L,
            today = LocalDate.of(2026, 12, 25),
        )!!
        assertEquals(0, today.daysLeft)
        assertEquals(PaydayTone.TODAY, today.tone)

        val broke = computePaydayCountdown(
            paydayDay = 25,
            availableBalance = -50_000L,
            today = LocalDate.of(2026, 12, 20),
        )!!
        assertEquals(PaydayTone.BROKE, broke.tone)
        assertEquals(0L, broke.dailyAvailable)

        // Day 31 clamped to Feb 28 in non-leap year 2026
        val febNonLeap = computePaydayCountdown(
            paydayDay = 31,
            availableBalance = 2_800_000L,
            today = LocalDate.of(2026, 1, 31),
        )!!
        assertEquals("2026-01-31", febNonLeap.nextPaydayIso)
        assertEquals(PaydayTone.TODAY, febNonLeap.tone)

        val nextFeb = computePaydayCountdown(
            paydayDay = 31,
            availableBalance = 2_800_000L,
            today = LocalDate.of(2026, 2, 1),
        )!!
        assertEquals("2026-02-28", nextFeb.nextPaydayIso)
        assertEquals(27, nextFeb.daysLeft)
    }

    @Test
    fun calendarCellsAndCompactVndFormatting() {
        // Dec 2026 starts on Tuesday -> 1 blank slot (Mon)
        assertEquals(1, monthLeadingBlankSlots(YearMonth.of(2026, 12)))
        val txs = listOf(
            tx("1", TxType.CHI, 100_000L, "Ăn uống", date = "2026-12-01"),
            tx("2", TxType.CHI, 400_000L, "Mua sắm", date = "2026-12-02"),
            tx("3", TxType.THU, 500_000L, "Lương", date = "2026-12-02"),
        )
        val cells = buildMonthCalendarCells(
            month = YearMonth.of(2026, 12),
            transactions = txs,
            today = LocalDate.of(2026, 12, 2),
        )
        assertEquals(31, cells.size)
        assertEquals(2, cells[0].heatLevel) // 100k / 400k = 0.25 -> level 2
        assertEquals(4, cells[1].heatLevel)
        assertEquals(2, cells[1].txCount)
        assertTrue(cells[1].isToday)
        assertEquals(0, cells[2].heatLevel)

        assertEquals("••••", formatCompactVnd(150_000L, hide = true))
        assertEquals("", formatCompactVnd(0L, hide = false))
        assertEquals("35k", formatCompactVnd(35_000L))
        assertEquals("1,5tr", formatCompactVnd(1_500_000L))
        assertEquals("2t", formatCompactVnd(2_000_000_000L))
    }

    @Test
    fun wishlistStatusWaitDaysAndAffordability() {
        val zone = ZoneId.of("UTC")
        val today = LocalDate.of(2026, 12, 22)
        val freshCreated = LocalDate.of(2026, 12, 21).atStartOfDay(zone).toInstant().toEpochMilli()
        val oldCreated = LocalDate.of(2026, 12, 18).atStartOfDay(zone).toInstant().toEpochMilli()

        val fresh = WishlistItem(id = "w1", name = "Tai nghe", price = 1_000_000L, createdAt = freshCreated)
        val freshStatus = computeWishlistItemStatus(fresh, spendableBalance = 600_000L, today = today, zoneId = zone)
        assertEquals(1L, freshStatus.waitedDays)
        assertTrue(freshStatus.shouldThinkMore)
        assertEquals(false, freshStatus.canAfford)
        assertEquals(400_000L, freshStatus.shortfall)

        val ready = fresh.copy(createdAt = oldCreated)
        val readyStatus = computeWishlistItemStatus(ready, spendableBalance = 1_500_000L, today = today, zoneId = zone)
        assertEquals(4L, readyStatus.waitedDays)
        assertFalse(readyStatus.shouldThinkMore)
        assertEquals(true, readyStatus.canAfford)
        assertEquals(0L, readyStatus.shortfall)
    }

    @Test
    fun emergencyFundIgnoresEmptyMonthsAndAssignsTones() {
        val currentMonth = YearMonth.of(2026, 12)
        // Only Sep & Nov have CHI (Oct empty) -> average over 2 months = (2tr + 4tr) / 2 = 3tr
        val chiTxs = listOf(
            tx("1", TxType.CHI, 2_000_000L, date = "2026-09-10"),
            tx("2", TxType.CHI, 4_000_000L, date = "2026-11-15"),
            tx("3", TxType.CHI, 9_000_000L, date = "2026-12-01"), // ignored (current month)
        )
        val critical = computeEmergencyFundStatus(2_000_000L, chiTxs, currentMonth)
        assertEquals(3_000_000L, critical.avgMonthlySpend)
        assertEquals(EmergencyFundTone.CRITICAL, critical.tone)

        val warning = computeEmergencyFundStatus(6_000_000L, chiTxs, currentMonth)
        assertEquals(EmergencyFundTone.WARNING, warning.tone)
        assertEquals("2,0", formatMonthsCovered(warning.monthsCovered!!))

        val safe = computeEmergencyFundStatus(12_000_000L, chiTxs, currentMonth)
        assertEquals(EmergencyFundTone.SAFE, safe.tone)

        val empty = computeEmergencyFundStatus(5_000_000L, emptyList(), currentMonth)
        assertEquals(EmergencyFundTone.NO_DATA, empty.tone)
        assertNull(empty.monthsCovered)

        assertEquals(
            1_500_000L,
            resolveEmergencyFundAmount(EmergencyFundMode.GOAL, 9_999_999L, "g1", mapOf("g1" to 1_500_000L)),
        )
        assertEquals(
            5_000_000L,
            resolveEmergencyFundAmount(EmergencyFundMode.MANUAL, 5_000_000L, "g1", mapOf("g1" to 1_500_000L)),
        )
    }

    @Test
    fun streakStatusTracksDaysBestAndEmptyHistory() {
        val today = LocalDate.of(2026, 12, 22)
        val withExpense = computeStreakStatus(
            lastExpenseDateIso = "2026-12-17",
            earliestTxDateIso = "2026-11-01",
            previousBestDays = 3,
            today = today,
        )
        assertTrue(withExpense.hasAnyRecord)
        assertEquals(5, withExpense.currentDays)
        assertEquals(5, withExpense.bestDays)

        val neverSpent = computeStreakStatus(
            lastExpenseDateIso = null,
            earliestTxDateIso = "2026-12-12",
            previousBestDays = 20,
            today = today,
        )
        assertEquals(10, neverSpent.currentDays)
        assertEquals(20, neverSpent.bestDays)

        val noRecords = computeStreakStatus(
            lastExpenseDateIso = null,
            earliestTxDateIso = null,
            previousBestDays = 0,
            today = today,
        )
        assertFalse(noRecords.hasAnyRecord)
        assertEquals(0, noRecords.currentDays)
    }

    @Test
    fun businessFundSeparationMatchesSpec() {
        val personalBaseline = listOf(
            tx("p1", TxType.THU, 5_000_000L, "Lương", date = "2026-12-01"),
            tx("p2", TxType.CHI, 200_000L, "Ăn uống", date = "2026-12-02"),
        )
        val basePersonalSummary = computeMonthlySummary(personalBaseline, carry = 0L)

        // Add capital 500k + profit 100k -> fund 600k, month profit 100k
        val capital500k = CapitalEntry(
            id = "c1",
            type = CapitalType.VON.code,
            amount = 500_000L,
            date = "2026-12-03",
            note = "Vốn ban đầu",
            createdAt = 1000L,
        )
        val profitTx = tx("b1", TxType.LAI, 100_000L, date = "2026-12-03")
        val afterProfit = computeBusinessFundSummary(
            capitalEntries = listOf(capital500k),
            transactions = personalBaseline + profitTx,
        )
        assertEquals(500_000L, afterProfit.netCapital)
        assertEquals(100_000L, afterProfit.netProfitLoss)
        assertEquals(600_000L, afterProfit.currentFund)
        assertEquals(100_000L, computeBusinessMonthSummary(listOf(profitTx)).laiRong)

        // Add loss 30k -> fund 570k, month net profit 70k
        val lossTx = tx("b2", TxType.LO, 30_000L, date = "2026-12-04")
        val afterLoss = computeBusinessFundSummary(
            capitalEntries = listOf(capital500k),
            transactions = personalBaseline + profitTx + lossTx,
        )
        assertEquals(570_000L, afterLoss.currentFund)
        assertEquals(70_000L, computeBusinessMonthSummary(listOf(profitTx, lossTx)).laiRong)

        // Personal balance is completely unchanged by business transactions
        val combinedSummary = computeMonthlySummary(personalBaseline + profitTx + lossTx, carry = 0L)
        assertEquals(basePersonalSummary.thu, combinedSummary.thu)
        assertEquals(basePersonalSummary.chi, combinedSummary.chi)
        assertEquals(basePersonalSummary.balance, combinedSummary.balance)
        assertEquals(2, filterPersonalTransactions(personalBaseline + profitTx + lossTx).size)
    }

    @Test
    fun strictRevenueCostRequiresBothFields() {
        assertEquals(StrictRevCostOutcome.MissingFields, evaluateStrictRevenueCost("", ""))
        assertEquals(StrictRevCostOutcome.MissingFields, evaluateStrictRevenueCost("600000", ""))
        assertEquals(StrictRevCostOutcome.MissingFields, evaluateStrictRevenueCost("0", "400000"))
        assertEquals(StrictRevCostOutcome.BreakEven, evaluateStrictRevenueCost("500000", "500000"))
        assertEquals(
            StrictRevCostOutcome.Profit(amount = 200_000L, revenue = 600_000L, cost = 400_000L),
            evaluateStrictRevenueCost("600000", "400000"),
        )
        assertEquals(
            StrictRevCostOutcome.Loss(amount = 200_000L, revenue = 300_000L, cost = 500_000L),
            evaluateStrictRevenueCost("300000", "500000"),
        )
    }

    @Test
    fun withdrawOverflowWarnsWhenNegative() {
        assertEquals(-30_000L, computeWithdrawOverflow(570_000L, 600_000L))
        assertNull(computeWithdrawOverflow(570_000L, 570_000L))
        assertNull(computeWithdrawOverflow(570_000L, 100_000L))
        assertNull(computeWithdrawOverflow(null, 100_000L))
    }

    @Test
    fun businessTimelineGroupsMixCapitalAndProfitLossWithoutMixingTotals() {
        val txs = listOf(
            tx("l1", TxType.LAI, 100_000L, note = "Bán hàng", date = "2026-12-22").copy(createdAt = 2000L),
            tx("l2", TxType.LO, 30_000L, note = "Hao hụt", date = "2026-12-22").copy(createdAt = 3000L),
            tx("p1", TxType.CHI, 50_000L, "Ăn uống", date = "2026-12-22").copy(createdAt = 4000L), // ignored
        )
        val caps = listOf(
            CapitalEntry(
                id = "c1",
                type = CapitalType.VON.code,
                amount = 500_000L,
                date = "2026-12-22",
                note = "Vốn ban đầu",
                createdAt = 1000L,
            ),
        )
        val days = buildBusinessTimelineByDate(txs, caps)
        assertEquals(1, days.size)
        val day = days.single()
        assertEquals("2026-12-22", day.date)
        assertEquals(70_000L, day.netProfitLoss)
        assertEquals(500_000L, day.capitalAdded)
        assertEquals(0L, day.capitalWithdrawn)
        assertTrue(day.hasCapitalMovement)
        assertEquals(listOf("tx_l2", "tx_l1", "cap_c1"), day.items.map { it.id })
    }

    @Test
    fun crossYearCapitalAndPersonalChiBusinessNoteIsolation() {
        val dec22 = LocalDate.of(2026, 12, 22)
        assertEquals(dec22, defaultBusinessDateFor(YearMonth.of(2026, 12), dec22))
        assertEquals(LocalDate.of(2027, 1, 1), defaultBusinessDateFor(YearMonth.of(2027, 1), dec22))

        val decCapital = listOf(
            CapitalEntry(
                id = "c_dec",
                type = CapitalType.VON.code,
                amount = 500_000L,
                date = "2026-12-22",
                note = "Nạp vốn đầu kỳ",
                createdAt = 1000L,
            ),
        )
        // Personal CHI mentioning "kinh doanh" in note MUST NOT touch business capital/fund/profit
        val decPersonalChi = listOf(
            tx("chi_biz", TxType.CHI, 200_000L, category = "Khác", note = "mua đồ kinh doanh", date = "2026-12-25"),
        )
        val janBusinessTxs = listOf(
            tx("jan_lai", TxType.LAI, 100_000L, date = "2027-01-01"),
            tx("jan_lo", TxType.LO, 30_000L, date = "2027-01-01"),
        )

        val allTxs = decPersonalChi + janBusinessTxs
        val fund = computeBusinessFundSummary(decCapital, allTxs)
        assertEquals(500_000L, fund.netCapital)
        assertEquals(70_000L, fund.netProfitLoss)
        assertEquals(570_000L, fund.currentFund)

        // Dec month profit/loss is 0; Jan month profit/loss is +70k (Lời 100k, Lỗ 30k)
        val decBizMonth = computeBusinessMonthSummary(decPersonalChi)
        assertEquals(0L, decBizMonth.laiRong)
        val janBizMonth = computeBusinessMonthSummary(janBusinessTxs)
        assertEquals(100_000L, janBizMonth.loi)
        assertEquals(30_000L, janBizMonth.lo)
        assertEquals(70_000L, janBizMonth.laiRong)

        // Personal balance reflects ONLY personal CHI (-200k), unaffected by capital or LAI/LO
        val personalSummary = computeMonthlySummary(allTxs, carry = 0L)
        assertEquals(0L, personalSummary.thu)
        assertEquals(200_000L, personalSummary.chi)
        assertEquals(-200_000L, personalSummary.balance)
    }
}
