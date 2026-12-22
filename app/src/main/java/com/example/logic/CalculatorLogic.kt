package com.example.logic

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.example.model.Categories

sealed interface MoneyExprEval {
    data object Empty : MoneyExprEval
    data class Valid(val value: Long, val hasOperators: Boolean) : MoneyExprEval
    data class Invalid(val value: Long, val message: String) : MoneyExprEval
}

/**
 * Strips any characters other than ASCII digits, '+', and '-' (converts Unicode minus '−' to '-').
 * Keeps raw terms <= 12 digits each while editing.
 */
fun sanitizeMoneyExpression(input: String): String {
    val sb = StringBuilder()
    for (ch in input) {
        when {
            ch.isDigit() -> sb.append(ch)
            ch == '+' -> {
                if (sb.isNotEmpty()) {
                    val last = sb.last()
                    if (last == '+' || last == '-') {
                        sb.setCharAt(sb.length - 1, '+')
                    } else {
                        sb.append('+')
                    }
                }
            }
            ch == '-' || ch == '−' -> {
                if (sb.isNotEmpty()) {
                    val last = sb.last()
                    if (last == '+' || last == '-') {
                        sb.setCharAt(sb.length - 1, '-')
                    } else {
                        sb.append('-')
                    }
                }
            }
        }
    }
    return sb.toString()
}

/**
 * Evaluates a left-to-right integer expression containing '+' and '-' (or '−').
 * Incomplete trailing operators (e.g. "35000+") safely ignore the trailing operator
 * so the user sees the running total while typing.
 */
fun evaluateMoneyExpression(raw: String): MoneyExprEval {
    val expr = sanitizeMoneyExpression(raw)
    if (expr.isEmpty()) return MoneyExprEval.Empty

    var acc = 0L
    var currentOp = '+'
    var currentDigits = StringBuilder()
    var hasOperators = false
    var sawAnyDigit = false

    fun flush(): Boolean {
        if (currentDigits.isEmpty()) return true
        val termStr = currentDigits.toString()
        currentDigits = StringBuilder()
        if (termStr.trimStart('0').length > 12) {
            return false
        }
        val term = termStr.toLongOrNull() ?: return false
        sawAnyDigit = true
        acc = if (currentOp == '+') {
            try {
                Math.addExact(acc, term)
            } catch (_: ArithmeticException) {
                return false
            }
        } else {
            try {
                Math.subtractExact(acc, term)
            } catch (_: ArithmeticException) {
                return false
            }
        }
        return true
    }

    for (ch in expr) {
        if (ch == '+' || ch == '-') {
            if (!flush()) {
                return MoneyExprEval.Invalid(0L, "Số tiền vượt quá 12 chữ số")
            }
            hasOperators = true
            currentOp = ch
        } else if (ch.isDigit()) {
            currentDigits.append(ch)
        }
    }
    if (!flush()) {
        return MoneyExprEval.Invalid(0L, "Số tiền vượt quá 12 chữ số")
    }
    if (!sawAnyDigit) return MoneyExprEval.Empty
    return when {
        acc > Categories.MAX_AMOUNT -> MoneyExprEval.Invalid(acc, "Số tiền vượt quá 12 chữ số")
        acc <= 0L -> MoneyExprEval.Invalid(acc, "Số tiền phải lớn hơn 0")
        else -> MoneyExprEval.Valid(acc, hasOperators = hasOperators)
    }
}

fun hasCalcOperator(raw: String): Boolean =
    raw.any { it == '+' || it == '-' || it == '−' }

fun appendCalcOperator(raw: String, op: Char): String {
    val normalizedOp = if (op == '−') '-' else op
    val expr = sanitizeMoneyExpression(raw)
    if (expr.isEmpty()) return ""
    val last = expr.last()
    return if (last == '+' || last == '-') {
        expr.dropLast(1) + normalizedOp
    } else {
        expr + normalizedOp
    }
}

/**
 * Applies MoneyChip (`000`, `+10k`..`+100k`, `CLEAR`) ONLY to the last term of an expression
 * so `35000+20` + `000` -> `35000+20000` and `35000+20000` + `+10k` -> `35000+30000`.
 */
fun applyMoneyChipToExpression(raw: String, chip: MoneyChip): String {
    val expr = sanitizeMoneyExpression(raw)
    if (chip == MoneyChip.CLEAR) return ""
    val lastOpIdx = expr.indexOfLast { it == '+' || it == '-' }
    val prefix = if (lastOpIdx >= 0) expr.substring(0, lastOpIdx + 1) else ""
    val lastTerm = if (lastOpIdx >= 0) expr.substring(lastOpIdx + 1) else expr
    val updatedLast = applyMoneyChip(lastTerm, chip)
    return prefix + updatedLast
}

/**
 * Formats each numeric term inside a '+' / '-' expression with thousand-separator dots
 * and renders operators cleanly as ` + ` / ` − ` while mapping cursor positions accurately.
 */
fun formatExpressionWithDots(raw: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < raw.length) {
        val ch = raw[i]
        if (ch.isDigit()) {
            val start = i
            while (i < raw.length && raw[i].isDigit()) i++
            out.append(formatTermWithDots(raw.substring(start, i)))
        } else if (ch == '+' || ch == '-' || ch == '−') {
            val opDisplay = if (ch == '+') " + " else " − "
            out.append(opDisplay)
            i++
        } else {
            i++
        }
    }
    return out.toString()
}

private fun formatTermWithDots(digits: String): String {
    if (digits.isEmpty()) return ""
    val sb = StringBuilder()
    val len = digits.length
    for (i in 0 until len) {
        sb.append(digits[i])
        val remaining = len - 1 - i
        if (remaining > 0 && remaining % 3 == 0) {
            sb.append('.')
        }
    }
    return sb.toString()
}

/**
 * VisualTransformation supporting multi-term `+` / `−` expressions with thousand dots
 * and exact bidirectional cursor mapping (single-char backspace works anywhere).
 */
class VndExpressionVisualTransformation : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val origToTrans = IntArray(raw.length + 1)
        val transToOrigList = mutableListOf<Int>()
        val formatted = StringBuilder()

        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch.isDigit()) {
                val start = i
                while (i < raw.length && raw[i].isDigit()) i++
                val len = i - start
                for (k in 0 until len) {
                    val origIdx = start + k
                    origToTrans[origIdx] = formatted.length
                    formatted.append(raw[origIdx])
                    transToOrigList.add(origIdx)
                    val remaining = len - 1 - k
                    if (remaining > 0 && remaining % 3 == 0) {
                        formatted.append('.')
                        transToOrigList.add(origIdx + 1)
                    }
                }
            } else if (ch == '+' || ch == '-' || ch == '−') {
                val opChar = if (ch == '+') '+' else '−'
                origToTrans[i] = formatted.length
                formatted.append(' ')
                transToOrigList.add(i)
                formatted.append(opChar)
                transToOrigList.add(i)
                formatted.append(' ')
                transToOrigList.add(i + 1)
                i++
            } else {
                origToTrans[i] = formatted.length
                i++
            }
        }
        origToTrans[raw.length] = formatted.length
        transToOrigList.add(raw.length)

        val formattedStr = formatted.toString()
        val transToOrig = transToOrigList.toIntArray()

        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int =
                origToTrans[offset.coerceIn(0, raw.length)]

            override fun transformedToOriginal(offset: Int): Int =
                transToOrig[offset.coerceIn(0, formattedStr.length)]
        }
        return TransformedText(AnnotatedString(formattedStr), mapping)
    }
}
