package com.example

import androidx.compose.ui.text.AnnotatedString
import com.example.logic.VndVisualTransformation
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthlySummary
import com.example.logic.computeSigned
import com.example.logic.epochMillisToLocalDate
import com.example.logic.filterTransactions
import com.example.logic.formatDigitsWithDots
import com.example.logic.groupBusinessByDate
import com.example.logic.groupTransactionsByDate
import com.example.logic.localDateToEpochMillis
import com.example.logic.parseMoney
import com.example.model.HistoryFilter
import com.example.model.LimitTone
import com.example.model.Transaction
import com.example.model.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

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
}
