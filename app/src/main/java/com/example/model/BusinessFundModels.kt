package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class CapitalType(val code: String, val label: String) {
    VON("VON", "Thêm vốn"),
    RUT("RUT", "Rút ra");

    companion object {
        fun fromCode(raw: String?): CapitalType =
            entries.firstOrNull { it.code == raw } ?: VON
    }
}

@Keep
@IgnoreExtraProperties
data class CapitalEntry(
    @DocumentId val id: String = "",
    val type: String = CapitalType.VON.code,
    val amount: Long = 0L,
    val date: String = "",
    val note: String = "",
    val createdAt: Long = 0L,
) {
    val capitalType: CapitalType
        get() = CapitalType.fromCode(type)
}

/**
 * All-time business fund summary:
 * - [netCapital] = totalVon - totalRut
 * - [currentFund] = totalVon - totalRut + netProfitLoss (total LAI - total LO)
 */
data class BusinessFundSummary(
    val totalVon: Long = 0L,
    val totalRut: Long = 0L,
    val netProfitLoss: Long = 0L,
) {
    val netCapital: Long get() = totalVon - totalRut
    val currentFund: Long get() = netCapital + netProfitLoss
}

data class BusinessMonthSummary(
    val loi: Long = 0L,
    val lo: Long = 0L,
) {
    val laiRong: Long get() = loi - lo
}

sealed interface BusinessTimelineItem {
    val id: String
    val date: String
    val createdAt: Long

    data class ProfitLoss(val tx: Transaction) : BusinessTimelineItem {
        override val id: String get() = "tx_${tx.id}"
        override val date: String get() = tx.date
        override val createdAt: Long get() = tx.createdAt
    }

    data class Capital(val entry: CapitalEntry) : BusinessTimelineItem {
        override val id: String get() = "cap_${entry.id}"
        override val date: String get() = entry.date
        override val createdAt: Long get() = entry.createdAt
    }
}

data class BusinessTimelineDay(
    val date: String,
    val profit: Long,
    val loss: Long,
    val capitalAdded: Long,
    val capitalWithdrawn: Long,
    val items: List<BusinessTimelineItem>,
) {
    val netProfitLoss: Long get() = profit - loss
    val netCapitalDelta: Long get() = capitalAdded - capitalWithdrawn
    val hasCapitalMovement: Boolean get() = capitalAdded > 0L || capitalWithdrawn > 0L
}

data class CapitalFormRequest(
    val id: String,
    val isEdit: Boolean,
    val initialType: CapitalType,
    val initialAmount: Long = 0L,
    val initialNote: String = "",
    val initialDate: String = "",
)

sealed interface StrictRevCostOutcome {
    data object MissingFields : StrictRevCostOutcome
    data object BreakEven : StrictRevCostOutcome
    data class Profit(val amount: Long, val revenue: Long, val cost: Long) : StrictRevCostOutcome
    data class Loss(val amount: Long, val revenue: Long, val cost: Long) : StrictRevCostOutcome
}
