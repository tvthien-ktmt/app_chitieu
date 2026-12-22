package com.example.logic

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val VN = Locale.forLanguageTag("vi-VN")

fun formatMoney(v: Long): String = NumberFormat.getIntegerInstance(VN).format(v) + " ₫"

fun formatSigned(v: Long): String = if (v > 0) "+" + formatMoney(v) else formatMoney(v)

fun parseMoney(s: String): Long = s.filter { it.isDigit() }.take(12).toLongOrNull() ?: 0L

fun formatDigitsWithDots(digits: String): String {
    val clean = digits.filter { it.isDigit() }.take(12)
    if (clean.isEmpty()) return ""
    val sb = StringBuilder()
    val len = clean.length
    for (i in 0 until len) {
        sb.append(clean[i])
        val remaining = len - 1 - i
        if (remaining > 0 && remaining % 3 == 0) {
            sb.append('.')
        }
    }
    return sb.toString()
}

/**
 * Displays raw digit-only strings with thousand-separator dots (e.g. 5000000 -> 5.000.000)
 * while maintaining exact cursor offsets in both directions.
 */
class VndVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val formatted = formatDigitsWithDots(raw)

        val offsetMapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                val clamped = offset.coerceIn(0, raw.length)
                if (clamped == 0) return 0
                val totalLen = raw.length
                var transformedIndex = 0
                for (i in 0 until clamped) {
                    transformedIndex++
                    val remaining = totalLen - 1 - i
                    if (remaining > 0 && remaining % 3 == 0) {
                        transformedIndex++
                    }
                }
                return transformedIndex.coerceAtMost(formatted.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                val clamped = offset.coerceIn(0, formatted.length)
                var digitCount = 0
                for (i in 0 until clamped) {
                    if (formatted[i].isDigit()) {
                        digitCount++
                    }
                }
                return digitCount.coerceIn(0, raw.length)
            }
        }

        return TransformedText(AnnotatedString(formatted), offsetMapping)
    }
}

private val ISO_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
private val VN_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
private val VN_SHORT_DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM")
private val MONTH_KEY_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM")

fun dateToIso(date: LocalDate): String = date.format(ISO_DATE_FORMATTER)

fun parseIsoDate(iso: String): LocalDate =
    runCatching { LocalDate.parse(iso, ISO_DATE_FORMATTER) }.getOrElse { LocalDate.now() }

fun formatDateVn(iso: String): String =
    runCatching { LocalDate.parse(iso, ISO_DATE_FORMATTER).format(VN_DATE_FORMATTER) }.getOrDefault(iso)

fun formatShortDateVn(iso: String): String =
    runCatching { LocalDate.parse(iso, ISO_DATE_FORMATTER).format(VN_SHORT_DATE_FORMATTER) }.getOrDefault(iso)

fun formatMonthKey(month: YearMonth): String = month.format(MONTH_KEY_FORMATTER)

fun formatMonthLabel(month: YearMonth): String =
    "Tháng ${month.monthValue.toString().padStart(2, '0')}/${month.year}"

fun monthStartIso(month: YearMonth): String = dateToIso(month.atDay(1))

fun nextMonthStartIso(month: YearMonth): String = dateToIso(month.plusMonths(1).atDay(1))

fun epochMillisToLocalDate(utcMillis: Long): LocalDate =
    Instant.ofEpochMilli(utcMillis).atZone(ZoneOffset.UTC).toLocalDate()

fun localDateToEpochMillis(date: LocalDate): Long =
    date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
