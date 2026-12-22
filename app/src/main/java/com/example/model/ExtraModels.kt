package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class QuickTemplate(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = TxType.CHI.code,
    val amount: Long = 0L,
    val category: String = "",
    val createdAt: Long = 0L,
) {
    val txType: TxType
        get() = TxType.fromCode(type)?.takeIf { it == TxType.THU || it == TxType.CHI } ?: TxType.CHI
}

@Keep
@IgnoreExtraProperties
data class RecurringItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val type: String = TxType.CHI.code,
    val amount: Long = 0L,
    val category: String = "",
    val dayOfMonth: Int = 1,
    val lastDoneMonth: String = "",
) {
    val txType: TxType
        get() = TxType.fromCode(type)?.takeIf { it == TxType.THU || it == TxType.CHI } ?: TxType.CHI
}

enum class DebtDirection(val code: String, val label: String) {
    THEY_OWE("THEY_OWE", "Người ta nợ tôi"),
    I_OWE("I_OWE", "Tôi nợ");

    companion object {
        fun fromCode(raw: String?): DebtDirection =
            entries.firstOrNull { it.code == raw } ?: THEY_OWE
    }
}

@Keep
@IgnoreExtraProperties
data class DebtItem(
    @DocumentId val id: String = "",
    val direction: String = DebtDirection.THEY_OWE.code,
    val person: String = "",
    val amount: Long = 0L,
    val note: String = "",
    val date: String = "",
    val paid: Boolean = false,
    val paidDate: String? = null,
    val createdAt: Long = 0L,
) {
    val debtDirection: DebtDirection
        get() = DebtDirection.fromCode(direction)
}

data class DailyAllowance(
    val remaining: Long,
    val daysLeft: Int,
    val perDay: Long,
)

data class Business7DayPoint(
    val dateIso: String,
    val shortLabel: String,
    val net: Long,
    val hasData: Boolean,
)

data class CategoryComparison(
    val category: String,
    val currentAmount: Long,
    val previousAmount: Long,
) {
    val diff: Long get() = currentAmount - previousAmount
    val isNew: Boolean get() = previousAmount == 0L && currentAmount > 0L
}

data class MonthComparison(
    val periodLabel: String,
    val currentTotalChi: Long,
    val previousTotalChi: Long,
    val categories: List<CategoryComparison>,
) {
    val totalDiff: Long get() = currentTotalChi - previousTotalChi
    val isTotalNew: Boolean get() = previousTotalChi == 0L && currentTotalChi > 0L
}

data class DebtSummary(
    val theyOweTotal: Long,
    val iOweTotal: Long,
)

sealed interface RevenueCostOutcome {
    data object BothZero : RevenueCostOutcome
    data object BreakEven : RevenueCostOutcome
    data class Profit(val amount: Long, val revenue: Long, val cost: Long) : RevenueCostOutcome
    data class Loss(val amount: Long, val revenue: Long, val cost: Long) : RevenueCostOutcome
}
