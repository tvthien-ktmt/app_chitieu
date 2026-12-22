package com.example.model

import androidx.annotation.Keep
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties

object UtilityLimits {
    const val MAX_CATEGORY_NAME_LEN = 30
    const val MAX_CATEGORIES_PER_TYPE = 50
    const val MAX_WISHLIST_NAME_LEN = 60
    const val WAIT_DAYS_THRESHOLD = 3
    const val DEFAULT_STREAK_CATEGORIES_SIZE = 2

    val LOCKED_CATEGORIES: Set<String> = setOf(
        "Khác",
        "Lương",
        "Tiền đầu tháng",
        "Kinh doanh",
    )

    val DEFAULT_STREAK_CATEGORIES: List<String> = listOf("Giải trí", "Mua sắm")
}

@Keep
@IgnoreExtraProperties
data class UserCategories(
    val thu: List<String> = Categories.THU,
    val chi: List<String> = Categories.CHI,
    val hidden: List<String> = emptyList(),
) {
    fun listFor(type: TxType): List<String> = when (type) {
        TxType.THU -> thu
        TxType.CHI -> chi
        else -> listOf(Categories.BUSINESS)
    }

    fun activeFor(type: TxType): List<String> =
        listFor(type).filterNot { it in hidden }
}

data class NoteSuggestion(
    val note: String,
    val category: String,
    val amount: Long,
    val count: Int,
    val latestDate: String,
    val latestCreatedAt: Long,
)

enum class PaydayTone {
    TODAY,
    NORMAL,
    BROKE,
}

data class PaydayCountdown(
    val daysLeft: Int,
    val dailyAvailable: Long?,
    val tone: PaydayTone,
    val nextPaydayIso: String,
)

data class CalendarDayCell(
    val dayOfMonth: Int,
    val dateIso: String,
    val totalChi: Long,
    val totalThu: Long,
    val txCount: Int,
    val heatLevel: Int, // 0 = none, 1..4 = low..high
    val isToday: Boolean,
)

@Keep
@IgnoreExtraProperties
data class WishlistItem(
    @DocumentId val id: String = "",
    val name: String = "",
    val price: Long = 0L,
    val createdAt: Long = 0L,
    val bought: Boolean = false,
)

data class WishlistItemStatus(
    val waitedDays: Long,
    val shouldThinkMore: Boolean,
    val canAfford: Boolean?,
    val shortfall: Long?,
)

enum class EmergencyFundMode(val code: String) {
    GOAL("GOAL"),
    MANUAL("MANUAL");

    companion object {
        fun fromCode(raw: String?): EmergencyFundMode =
            entries.firstOrNull { it.code == raw } ?: MANUAL
    }
}

@Keep
@IgnoreExtraProperties
data class EmergencyFundConfig(
    val mode: String = EmergencyFundMode.MANUAL.code,
    val goalId: String = "",
    val manualAmount: Long = 0L,
) {
    val fundMode: EmergencyFundMode
        get() = EmergencyFundMode.fromCode(mode)
}

enum class EmergencyFundTone {
    SAFE,
    WARNING,
    CRITICAL,
    NO_DATA,
}

data class EmergencyFundStatus(
    val fundAmount: Long,
    val avgMonthlySpend: Long?,
    val monthsCovered: Double?,
    val tone: EmergencyFundTone,
)

@Keep
@IgnoreExtraProperties
data class StreakConfig(
    val categories: List<String> = UtilityLimits.DEFAULT_STREAK_CATEGORIES,
    val bestDays: Int = 0,
)

data class StreakStatus(
    val currentDays: Int,
    val bestDays: Int,
    val lastExpenseDateIso: String?,
    val hasAnyRecord: Boolean,
)

data class RenameCategoryProgress(
    val oldName: String,
    val newName: String,
    val type: TxType,
    val isRunning: Boolean = false,
    val updatedCount: Int = 0,
    val totalCount: Int = 0,
    val errorMessage: String? = null,
)
