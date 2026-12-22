package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

enum class TxType(val code: String) {
    THU("THU"),
    CHI("CHI"),
    LAI("LAI"),
    LO("LO");

    val isPositive: Boolean
        get() = this == THU || this == LAI

    val isBusiness: Boolean
        get() = this == LAI || this == LO

    companion object {
        fun fromCode(raw: String?): TxType? = entries.firstOrNull { it.code == raw }
    }
}

@Keep
@IgnoreExtraProperties
data class Transaction(
    @DocumentId val id: String = "",
    val type: String = TxType.CHI.code,
    val amount: Long = 0L,
    val signed: Long = 0L,
    val category: String = "",
    val note: String = "",
    val date: String = "",
    val createdAt: Long = 0L,
    val revenue: Long? = null,
    val cost: Long? = null,
) {
    val txType: TxType
        get() = TxType.fromCode(type) ?: TxType.CHI
}

object Categories {
    const val BUSINESS = "Kinh doanh"

    val CHI: List<String> = listOf(
        "Ăn uống",
        "Đi lại",
        "Nhà trọ",
        "Hóa đơn",
        "Học tập",
        "Mua sắm",
        "Giải trí",
        "Sức khỏe",
        "Khác",
    )

    val THU: List<String> = listOf(
        "Tiền đầu tháng",
        "Lương",
        "Gia đình cho",
        "Thưởng",
        "Khác",
    )

    const val MAX_AMOUNT = 999_999_999_999L
    const val MAX_NOTE_LENGTH = 100
    const val MAX_CATEGORY_LENGTH = 50
    const val MAX_PROFILE_NAME_LENGTH = 40
    const val MAX_TEMPLATE_NAME_LENGTH = 30
    const val MAX_TEMPLATES = 12
    const val MAX_RECURRING_NAME_LENGTH = 30
    const val MAX_DEBT_PERSON_LENGTH = 40
}

enum class AppTab(val label: String) {
    OVERVIEW("Tổng quan"),
    HISTORY("Lịch sử"),
    BUSINESS("Kinh doanh"),
    SETTINGS("Cài đặt"),
}

enum class HistoryFilter(val label: String) {
    ALL("Tất cả"),
    THU("Thu"),
    CHI("Chi"),
    BUSINESS("Kinh doanh"),
}

data class MonthlySummary(
    val thu: Long = 0L,
    val chi: Long = 0L,
    val loi: Long = 0L,
    val lo: Long = 0L,
    val carry: Long? = null,
) {
    val laiRong: Long get() = loi - lo
    val balance: Long? get() = carry?.let { it + thu - chi + laiRong }
}

data class CategoryBreakdown(
    val category: String,
    val amount: Long,
    val ratio: Float,
)

data class DailyGroup(
    val date: String,
    val totalSigned: Long,
    val items: List<Transaction>,
)

data class DailyBusinessGroup(
    val date: String,
    val profit: Long,
    val loss: Long,
    val items: List<Transaction>,
) {
    val net: Long get() = profit - loss
}

enum class LimitTone {
    SAFE,
    WARNING,
    OVER,
}

data class LimitStatus(
    val spent: Long,
    val limit: Long,
    val rawPercent: Int,
    val progress: Float,
    val tone: LimitTone,
)

data class TransactionFormRequest(
    val txId: String,
    val isEdit: Boolean,
    val initialType: TxType,
    val initialAmount: Long = 0L,
    val initialCategory: String = "",
    val initialNote: String = "",
    val initialDate: String = "",
    val initialCreatedAt: Long = 0L,
    val initialRevenue: Long? = null,
    val initialCost: Long? = null,
)
