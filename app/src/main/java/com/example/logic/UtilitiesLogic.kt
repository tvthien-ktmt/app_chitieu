package com.example.logic

import com.example.model.CalendarDayCell
import com.example.model.Categories
import com.example.model.EmergencyFundMode
import com.example.model.EmergencyFundStatus
import com.example.model.EmergencyFundTone
import com.example.model.NoteSuggestion
import com.example.model.PaydayCountdown
import com.example.model.PaydayTone
import com.example.model.StreakStatus
import com.example.model.Transaction
import com.example.model.TxType
import com.example.model.UtilityLimits
import com.example.model.WishlistItem
import com.example.model.WishlistItemStatus
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

// --- #2 Custom Categories ---

fun canModifyCategory(name: String): Boolean =
    name.trim() !in UtilityLimits.LOCKED_CATEGORIES

fun validateCategoryName(
    rawName: String,
    existingList: List<String>,
    excludingName: String? = null,
): String? {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) return "Vui lòng nhập tên danh mục."
    if (trimmed.length > UtilityLimits.MAX_CATEGORY_NAME_LEN) {
        return "Tên danh mục tối đa ${UtilityLimits.MAX_CATEGORY_NAME_LEN} ký tự."
    }
    if (excludingName == null && existingList.size >= UtilityLimits.MAX_CATEGORIES_PER_TYPE) {
        return "Tối đa ${UtilityLimits.MAX_CATEGORIES_PER_TYPE} danh mục."
    }
    val normNew = normalizeVi(trimmed)
    if (excludingName == null && normNew == normalizeVi(Categories.BUSINESS)) {
        return "Tên \"Kinh doanh\" dành riêng cho quỹ kinh doanh."
    }
    val dup = existingList.any { existing ->
        if (excludingName != null && existing.equals(excludingName, ignoreCase = false)) {
            false
        } else {
            existing.equals(trimmed, ignoreCase = true) || normalizeVi(existing) == normNew
        }
    }
    if (dup) return "Danh mục này đã tồn tại."
    return null
}

// --- #4 Note Suggestions ---

/**
 * Builds deduplicated note suggestions from 6-month transactions matching [type].
 * Deduplicates by `(normalized note, category)`, keeps latest amount,
 * filters by diacritic- & case-insensitive substring [query], sorts by frequency desc then recency desc.
 */
fun computeNoteSuggestions(
    transactions: List<Transaction>,
    type: TxType,
    query: String,
    maxCount: Int = 4,
): List<NoteSuggestion> {
    if (type.isBusiness) return emptyList()
    val normQuery = normalizeVi(query.trim())
    if (normQuery.isEmpty()) return emptyList()

    val matching = transactions.filter { tx ->
        tx.txType == type && tx.note.isNotBlank() && tx.amount > 0L
    }
    if (matching.isEmpty()) return emptyList()

    val grouped = matching.groupBy { tx ->
        normalizeVi(tx.note.trim()) to tx.category.trim().ifEmpty { "Khác" }
    }

    return grouped.values
        .map { items ->
            val latest = items.maxWithOrNull(
                compareBy<Transaction> { it.date }.thenBy { it.createdAt }.thenBy { it.id }
            ) ?: items.first()
            NoteSuggestion(
                note = latest.note.trim(),
                category = latest.category.trim().ifEmpty { "Khác" },
                amount = latest.amount,
                count = items.size,
                latestDate = latest.date,
                latestCreatedAt = latest.createdAt,
            )
        }
        .filter { normalizeVi(it.note).contains(normQuery) }
        .sortedWith(
            compareByDescending<NoteSuggestion> { it.count }
                .thenByDescending { it.latestDate }
                .thenByDescending { it.latestCreatedAt }
        )
        .take(maxCount)
}

// --- #5 Payday Countdown ---

/**
 * Computes days until next payday. Short months clamp [paydayDay] (e.g. 31 in Feb -> 28/29).
 * If [today] equals the clamped payday for this month -> `daysLeft = 0`, `tone = TODAY`.
 */
fun computePaydayCountdown(
    paydayDay: Int?,
    availableBalance: Long?,
    today: LocalDate = LocalDate.now(),
): PaydayCountdown? {
    if (paydayDay == null || paydayDay !in 1..31) return null
    val thisMonth = YearMonth.from(today)
    val clampedThisMonth = paydayDay.coerceAtMost(thisMonth.lengthOfMonth())
    val paydayThisMonth = thisMonth.atDay(clampedThisMonth)

    if (today == paydayThisMonth) {
        return PaydayCountdown(
            daysLeft = 0,
            dailyAvailable = availableBalance?.takeIf { it > 0L },
            tone = PaydayTone.TODAY,
            nextPaydayIso = dateToIso(paydayThisMonth),
        )
    }

    val nextPayday = if (today.isBefore(paydayThisMonth)) {
        paydayThisMonth
    } else {
        val nextMonth = thisMonth.plusMonths(1)
        nextMonth.atDay(paydayDay.coerceAtMost(nextMonth.lengthOfMonth()))
    }
    val daysLeft = ChronoUnit.DAYS.between(today, nextPayday).toInt().coerceAtLeast(1)

    return when {
        availableBalance == null -> PaydayCountdown(
            daysLeft = daysLeft,
            dailyAvailable = null,
            tone = PaydayTone.NORMAL,
            nextPaydayIso = dateToIso(nextPayday),
        )
        availableBalance <= 0L -> PaydayCountdown(
            daysLeft = daysLeft,
            dailyAvailable = 0L,
            tone = PaydayTone.BROKE,
            nextPaydayIso = dateToIso(nextPayday),
        )
        else -> PaydayCountdown(
            daysLeft = daysLeft,
            dailyAvailable = availableBalance / daysLeft,
            tone = PaydayTone.NORMAL,
            nextPaydayIso = dateToIso(nextPayday),
        )
    }
}

// --- #6 Expense Calendar ---

/**
 * Returns leading empty slots (0 = Monday, 6 = Sunday) before the 1st of [month].
 */
fun monthLeadingBlankSlots(month: YearMonth): Int =
    month.atDay(1).dayOfWeek.value - 1

fun buildMonthCalendarCells(
    month: YearMonth,
    transactions: List<Transaction>,
    today: LocalDate = LocalDate.now(),
): List<CalendarDayCell> {
    val byDate = transactions.groupBy { it.date }
    val daysInMonth = month.lengthOfMonth()
    val dailyChi = (1..daysInMonth).map { day ->
        val iso = dateToIso(month.atDay(day))
        byDate[iso].orEmpty().filter { it.txType == TxType.CHI }.sumOf { it.amount }
    }
    val maxChi = dailyChi.maxOrNull() ?: 0L

    return (1..daysInMonth).map { day ->
        val date = month.atDay(day)
        val iso = dateToIso(date)
        val items = filterPersonalTransactions(byDate[iso].orEmpty())
        val chi = dailyChi[day - 1]
        val thu = items.filter { it.txType == TxType.THU }.sumOf { it.amount }
        val heat = when {
            chi <= 0L || maxChi <= 0L -> 0
            else -> {
                val ratio = chi.toDouble() / maxChi.toDouble()
                when {
                    ratio >= 0.75 -> 4
                    ratio >= 0.50 -> 3
                    ratio >= 0.25 -> 2
                    else -> 1
                }
            }
        }
        CalendarDayCell(
            dayOfMonth = day,
            dateIso = iso,
            totalChi = chi,
            totalThu = thu,
            txCount = items.size,
            heatLevel = heat,
            isToday = date == today,
        )
    }
}

fun formatCompactVnd(amount: Long, hide: Boolean = false): String {
    if (hide) return "••••"
    if (amount <= 0L) return ""
    val a = abs(amount)
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
        decimalSeparator = ','
        groupingSeparator = '.'
    }
    val df1 = DecimalFormat("0.#", symbols)
    return when {
        a >= 1_000_000_000L -> "${df1.format(a / 1_000_000_000.0)}t"
        a >= 1_000_000L -> "${df1.format(a / 1_000_000.0)}tr"
        a >= 1_000L -> "${df1.format(a / 1_000.0)}k"
        else -> "${a}đ"
    }
}

// --- #7 Wishlist ---

fun computeWishlistItemStatus(
    item: WishlistItem,
    spendableBalance: Long?,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): WishlistItemStatus {
    val createdDate = if (item.createdAt > 0L) {
        Instant.ofEpochMilli(item.createdAt).atZone(zoneId).toLocalDate()
    } else {
        today
    }
    val waitedDays = ChronoUnit.DAYS.between(createdDate, today).coerceAtLeast(0L)
    val shouldThinkMore = !item.bought && waitedDays < UtilityLimits.WAIT_DAYS_THRESHOLD
    val canAfford = spendableBalance?.let { it >= item.price }
    val shortfall = spendableBalance?.let { (item.price - it).coerceAtLeast(0L) }
    return WishlistItemStatus(
        waitedDays = waitedDays,
        shouldThinkMore = shouldThinkMore,
        canAfford = canAfford,
        shortfall = shortfall,
    )
}

// --- #8 Emergency Fund ---

/**
 * Computes average monthly CHI over the last 3 complete months before [currentMonth].
 * Divides ONLY by the number of complete months that actually have CHI data.
 */
fun computeEmergencyFundStatus(
    fundAmount: Long,
    past3MonthsChi: List<Transaction>?,
    currentMonth: YearMonth,
): EmergencyFundStatus {
    val safeFund = fundAmount.coerceAtLeast(0L)
    if (past3MonthsChi == null) {
        return EmergencyFundStatus(
            fundAmount = safeFund,
            avgMonthlySpend = null,
            monthsCovered = null,
            tone = EmergencyFundTone.NO_DATA,
        )
    }
    val validMonths = setOf(
        formatMonthKey(currentMonth.minusMonths(1)),
        formatMonthKey(currentMonth.minusMonths(2)),
        formatMonthKey(currentMonth.minusMonths(3)),
    )
    val monthTotals = past3MonthsChi
        .filter { it.txType == TxType.CHI && it.date.length >= 7 && it.date.substring(0, 7) in validMonths }
        .groupBy { it.date.substring(0, 7) }
        .mapValues { (_, items) -> items.sumOf { it.amount } }
        .filterValues { it > 0L }

    if (monthTotals.isEmpty()) {
        return EmergencyFundStatus(
            fundAmount = safeFund,
            avgMonthlySpend = null,
            monthsCovered = null,
            tone = EmergencyFundTone.NO_DATA,
        )
    }

    val totalSpend = monthTotals.values.sum()
    val avgMonthly = totalSpend / monthTotals.size
    if (avgMonthly <= 0L) {
        return EmergencyFundStatus(
            fundAmount = safeFund,
            avgMonthlySpend = null,
            monthsCovered = null,
            tone = EmergencyFundTone.NO_DATA,
        )
    }

    val months = safeFund.toDouble() / avgMonthly.toDouble()
    val tone = when {
        months < 1.0 -> EmergencyFundTone.CRITICAL
        months < 3.0 -> EmergencyFundTone.WARNING
        else -> EmergencyFundTone.SAFE
    }
    return EmergencyFundStatus(
        fundAmount = safeFund,
        avgMonthlySpend = avgMonthly,
        monthsCovered = months,
        tone = tone,
    )
}

fun formatMonthsCovered(months: Double): String {
    val symbols = DecimalFormatSymbols(Locale.forLanguageTag("vi-VN")).apply {
        decimalSeparator = ','
    }
    return DecimalFormat("0.0", symbols).format(months)
}

fun resolveEmergencyFundAmount(
    mode: EmergencyFundMode,
    manualAmount: Long,
    goalId: String,
    goalsSavedById: Map<String, Long>,
): Long = when (mode) {
    EmergencyFundMode.GOAL -> goalsSavedById[goalId] ?: 0L
    EmergencyFundMode.MANUAL -> manualAmount.coerceAtLeast(0L)
}

// --- #9 Streak ---

fun computeStreakStatus(
    lastExpenseDateIso: String?,
    earliestTxDateIso: String?,
    previousBestDays: Int,
    today: LocalDate = LocalDate.now(),
): StreakStatus {
    val referenceIso = lastExpenseDateIso ?: earliestTxDateIso
        ?: return StreakStatus(
            currentDays = 0,
            bestDays = previousBestDays.coerceAtLeast(0),
            lastExpenseDateIso = null,
            hasAnyRecord = false,
        )

    val refDate = parseIsoDate(referenceIso)
    val days = ChronoUnit.DAYS.between(refDate, today).toInt().coerceAtLeast(0)
    val best = maxOf(previousBestDays.coerceAtLeast(0), days)
    return StreakStatus(
        currentDays = days,
        bestDays = best,
        lastExpenseDateIso = lastExpenseDateIso,
        hasAnyRecord = true,
    )
}

/**
 * Formats safe category limit sanitization when custom CHI categories are enabled.
 */
fun sanitizeCategoryLimitsWithCustom(
    raw: Map<String, Long>,
    allowedChi: Set<String>,
): Map<String, Long> {
    val allowSet = if (allowedChi.isEmpty()) Categories.CHI.toSet() else allowedChi
    return raw.filter { (key, value) ->
        key in allowSet && value in 1L..Categories.MAX_AMOUNT
    }
}
