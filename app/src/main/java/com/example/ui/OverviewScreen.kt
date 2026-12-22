package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.CarryState
import com.example.MainUiState
import com.example.R
import com.example.logic.MASKED_MONEY
import com.example.logic.computeLimitStatus
import com.example.logic.displayComparisonDelta
import com.example.logic.displayMoney
import com.example.logic.displayNegativeMoney
import com.example.logic.displayPercent
import com.example.logic.displaySigned
import com.example.logic.effectiveDueDay
import com.example.logic.formatMonthsCovered
import com.example.model.Categories
import com.example.model.EmergencyFundConfig
import com.example.model.EmergencyFundMode
import com.example.model.EmergencyFundTone
import com.example.model.LimitTone
import com.example.model.PaydayTone
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.Transaction
import com.example.model.TxType
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackColor
import com.example.ui.theme.WarningOrange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.RadioButton
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OverviewScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onRetryCarry: () -> Unit,
    onRetryPreviousMonth: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onQuickLogTemplate: (QuickTemplate) -> Unit,
    onSaveTemplate: (name: String, type: TxType, amount: Long, category: String) -> Unit,
    onConfirmRecurring: (RecurringItem, Long) -> Unit,
    onSkipRecurring: (RecurringItem) -> Unit,
    onOpenDebtScreen: () -> Unit,
    onOpenGoalsScreen: () -> Unit,
    onOpenSummaryScreen: () -> Unit,
    onOpenWishlistScreen: () -> Unit,
    onSaveEmergencyFund: (EmergencyFundConfig) -> Unit,
    onRetryEmergencySpend: () -> Unit,
    onRetryStreak: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hideAmounts = LocalHideAmounts.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lockedTemplateIds = remember { mutableStateMapOf<String, Boolean>() }
    var showAddTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var showEmergencyDialog by rememberSaveable { mutableStateOf(false) }
    var confirmRecurringId by rememberSaveable { mutableStateOf<String?>(null) }
    val confirmRecurringTarget = confirmRecurringId?.let { id ->
        state.dueRecurringItems.firstOrNull { it.id == id }
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("overview_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "month_selector") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MonthSelector(
                    month = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onTitleClick = onJumpToCurrentMonth,
                    modifier = Modifier.weight(1f),
                )
                HideAmountsButton()
            }
        }

        if (state.hasPendingWrites) {
            item(key = "pending_banner") {
                PendingWritesBanner()
            }
        }

        // Prompt 3: Quick Templates Card (above balance card)
        item(key = "quick_templates_card") {
            SectionCard(modifier = Modifier.testTag("quick_templates_card")) {
                Text(
                    text = "Ghi nhanh",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.templates.take(Categories.MAX_TEMPLATES).forEach { tpl ->
                        val isLocked = lockedTemplateIds[tpl.id] == true
                        FilterChip(
                            selected = false,
                            enabled = !isLocked,
                            onClick = {
                                if (lockedTemplateIds[tpl.id] == true) return@FilterChip
                                lockedTemplateIds[tpl.id] = true
                                onQuickLogTemplate(tpl)
                                scope.launch {
                                    delay(1000L)
                                    lockedTemplateIds.remove(tpl.id)
                                }
                            },
                            label = {
                                Text(
                                    text = "${tpl.name} · ${displayMoney(tpl.amount, hideAmounts)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (!hideAmounts && tpl.txType == TxType.THU) IncomeGreen else TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CardSurface,
                                disabledContainerColor = DividerColor.copy(alpha = 0.4f),
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = !isLocked,
                                selected = false,
                                borderColor = DividerColor,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("template_chip_${tpl.id}"),
                        )
                    }
                    if (state.templates.size < Categories.MAX_TEMPLATES) {
                        FilterChip(
                            selected = false,
                            onClick = { showAddTemplateDialog = true },
                            label = {
                                Text(
                                    text = "+ Mẫu",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = BrandPrimary,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(containerColor = BrandPrimaryContainer),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = false,
                                borderColor = BrandPrimary.copy(alpha = 0.35f),
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("add_template_chip"),
                        )
                    }
                }
            }
        }

        // Prompt 7: Due Recurring Items Card
        val dueItems = state.dueRecurringItems
        if (dueItems.isNotEmpty()) {
            item(key = "due_recurring_card") {
                val currentMonth = YearMonth.from(state.today)
                SectionCard(modifier = Modifier.testTag("due_recurring_card")) {
                    Text(
                        text = "Đến hạn",
                        style = MaterialTheme.typography.titleMedium,
                        color = WarningOrange,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    dueItems.forEachIndexed { idx, rec ->
                        if (idx > 0) {
                            HorizontalDivider(
                                color = DividerColor,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                        val dueDay = effectiveDueDay(rec.dayOfMonth, currentMonth)
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = rec.name,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${displayMoney(rec.amount, hideAmounts)} · Ngày $dueDay",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextButton(
                                    onClick = { onSkipRecurring(rec) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                ) {
                                    Text(text = "Bỏ qua tháng này", color = TextSecondary)
                                }
                                TextButton(
                                    onClick = { confirmRecurringId = rec.id },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("recurring_log_${rec.id}"),
                                ) {
                                    Text(text = "Ghi", color = BrandPrimary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        when {
            state.transactionsError != null -> {
                item(key = "error") {
                    ErrorStateView(
                        message = state.transactionsError,
                        onRetry = onRetry,
                    )
                }
            }
            state.isLoadingTransactions -> {
                item(key = "loading") {
                    LoadingStateView()
                }
            }
            state.isWaitingForNetwork -> {
                item(key = "waiting_network") {
                    ErrorStateView(
                        message = "Đang chờ kết nối mạng…",
                        onRetry = onRetry,
                    )
                }
            }
            else -> {
                item(key = "balance_card") {
                    val balance = state.summary.balance
                    val balanceText = when {
                        balance != null -> displayMoney(balance, hideAmounts)
                        state.carryState is CarryState.Loading -> "…"
                        else -> "—"
                    }
                    val balanceColor = when {
                        hideAmounts -> TextPrimary
                        balance != null && balance < 0L -> ExpenseRed
                        else -> TextPrimary
                    }
                    val carryLast = state.carryState.lastAmount
                    val carryText = when (state.carryState) {
                        is CarryState.Loading -> if (carryLast != null) {
                            "Từ tháng trước: ${displayMoney(carryLast, hideAmounts)}"
                        } else {
                            "Từ tháng trước: …"
                        }
                        is CarryState.Success -> "Từ tháng trước: ${displayMoney(state.carryState.amount, hideAmounts)}"
                        is CarryState.Error -> if (carryLast != null) {
                            "Từ tháng trước: ${displayMoney(carryLast, hideAmounts)} (chưa cập nhật)"
                        } else {
                            "Từ tháng trước: —"
                        }
                    }

                    SectionCard(modifier = Modifier.testTag("balance_card")) {
                        Text(
                            text = "Số dư hiện có",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = balanceText,
                            style = MaterialTheme.typography.displaySmall,
                            color = balanceColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("balance_amount"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = carryText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.carryState is CarryState.Error && carryLast != null) {
                                WarningOrange
                            } else {
                                TextSecondary
                            },
                            modifier = Modifier.testTag("carry_amount"),
                        )
                        if (state.selectedMonth == YearMonth.from(state.today)) {
                            val spendable = state.spendableCurrentMonth
                            val spendableText = if (spendable != null) {
                                "Có thể tiêu: ${displayMoney(spendable, hideAmounts)}"
                            } else {
                                "Có thể tiêu: —"
                            }
                            val spendableColor = when {
                                hideAmounts -> TextSecondary
                                spendable != null && spendable < 0L -> ExpenseRed
                                else -> TextPrimary
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = spendableText,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = spendableColor,
                                modifier = Modifier.testTag("spendable_amount"),
                            )
                            val payday = state.paydayCountdown
                            if (payday != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                val paydayText = when (payday.tone) {
                                    PaydayTone.TODAY -> "Hôm nay lương về"
                                    PaydayTone.BROKE -> "Đã hết tiền trước kỳ lương"
                                    PaydayTone.NORMAL -> {
                                        val perDay = payday.dailyAvailable
                                        if (perDay != null) {
                                            "Còn ${payday.daysLeft} ngày tới lương · ${displayMoney(perDay, hideAmounts)}/ngày"
                                        } else {
                                            "Còn ${payday.daysLeft} ngày tới lương"
                                        }
                                    }
                                }
                                val paydayColor = when {
                                    payday.tone == PaydayTone.BROKE -> ExpenseRed
                                    payday.tone == PaydayTone.TODAY -> IncomeGreen
                                    else -> TextSecondary
                                }
                                Text(
                                    text = paydayText,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (payday.tone != PaydayTone.NORMAL) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    color = paydayColor,
                                    modifier = Modifier.testTag("payday_countdown_text"),
                                )
                            }
                        }
                        if (state.hasPendingWrites) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Số dư có thể chưa cập nhật",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarningOrange,
                            )
                        }
                        if (state.carryState is CarryState.Error) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = if (carryLast == null) {
                                        "Không tải được số dư tháng trước."
                                    } else {
                                        "Không cập nhật được số dư tháng trước."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WarningOrange,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = onRetryCarry,
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("retry_carry_button"),
                                ) {
                                    Text(
                                        text = "Thử lại",
                                        color = BrandPrimary,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "summary_card") {
                    val summary = state.summary
                    SectionCard(modifier = Modifier.testTag("summary_card")) {
                        SummaryRow(
                            label = "Thu",
                            value = displaySigned(summary.thu, hideAmounts),
                            valueColor = if (!hideAmounts && summary.thu > 0) IncomeGreen else TextPrimary,
                        )
                        HorizontalDivider(
                            color = DividerColor,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                        SummaryRow(
                            label = "Chi",
                            value = displayNegativeMoney(summary.chi, hideAmounts),
                            valueColor = if (!hideAmounts && summary.chi > 0) ExpenseRed else TextPrimary,
                        )
                    }
                }

                // Limit card + Prompt 2: Daily allowance
                val limitStatus = state.limitStatus
                if (limitStatus != null) {
                    item(key = "limit_card") {
                        val barColor = when (limitStatus.tone) {
                            LimitTone.SAFE -> IncomeGreen
                            LimitTone.WARNING -> WarningOrange
                            LimitTone.OVER -> ExpenseRed
                        }
                        val allowance = state.dailyAllowance
                        SectionCard(modifier = Modifier.testTag("limit_card")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "Hạn mức chi",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    modifier = Modifier.weight(1f),
                                )
                                if (limitStatus.tone == LimitTone.OVER) {
                                    Text(
                                        text = "Vượt hạn mức",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = ExpenseRed,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${displayMoney(limitStatus.spent, hideAmounts)} / ${displayMoney(limitStatus.limit, hideAmounts)} · ${displayPercent(limitStatus.rawPercent, hideAmounts)}",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (!hideAmounts && limitStatus.tone == LimitTone.OVER) ExpenseRed else TextSecondary,
                                modifier = Modifier.testTag("limit_summary_text"),
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(TrackColor),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (hideAmounts) 0f else limitStatus.progress)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(barColor),
                                )
                            }
                            if (allowance != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (hideAmounts) {
                                    Text(
                                        text = "Còn tiêu được $MASKED_MONEY mỗi ngày (${allowance.daysLeft} ngày)",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = TextSecondary,
                                        modifier = Modifier.testTag("daily_allowance_text"),
                                    )
                                } else if (allowance.remaining > 0L) {
                                    Text(
                                        text = "Còn tiêu được ${displayMoney(allowance.perDay, false)} mỗi ngày (${allowance.daysLeft} ngày)",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.Medium,
                                        ),
                                        color = TextPrimary,
                                        modifier = Modifier.testTag("daily_allowance_text"),
                                    )
                                } else {
                                    Text(
                                        text = "Đã hết hạn mức tháng này",
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = FontWeight.SemiBold,
                                        ),
                                        color = ExpenseRed,
                                        modifier = Modifier.testTag("daily_allowance_text"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Prompt 8: Debt Ledger Summary Card
                item(key = "debt_summary_card") {
                    val debtSummary = state.debtSummary
                    SectionCard(
                        modifier = Modifier
                            .clickable(onClick = onOpenDebtScreen)
                            .testTag("debt_summary_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Sổ nợ",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Mở sổ nợ",
                                tint = TextSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (debtSummary == null) {
                            Text(
                                text = "Người ta nợ tôi: —\nTôi nợ: —",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        } else {
                            Text(
                                text = "Người ta nợ tôi: ${displayMoney(debtSummary.theyOweTotal, hideAmounts)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (!hideAmounts && debtSummary.theyOweTotal > 0L) IncomeGreen else TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Tôi nợ: ${displayMoney(debtSummary.iOweTotal, hideAmounts)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (!hideAmounts && debtSummary.iOweTotal > 0L) ExpenseRed else TextSecondary,
                            )
                        }
                    }
                }

                // Savings Goals Summary Card
                item(key = "goals_summary_card") {
                    val totalSaved = state.totalSavedGoals
                    SectionCard(
                        modifier = Modifier
                            .clickable(onClick = onOpenGoalsScreen)
                            .testTag("goals_summary_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Tiết kiệm",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Mở mục tiêu tiết kiệm",
                                tint = TextSecondary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        if (totalSaved == null) {
                            Text(
                                text = "Đã để dành: —",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        } else {
                            Text(
                                text = "Đã để dành: ${displayMoney(totalSaved, hideAmounts)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (!hideAmounts && totalSaved > 0L) IncomeGreen else TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "${state.goals.size} mục tiêu",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                        }
                    }
                }

                // #7 Wishlist Entry Card
                item(key = "wishlist_summary_card") {
                    val pendingCount = state.wishlist.count { !it.bought }
                    SectionCard(
                        modifier = Modifier
                            .clickable(onClick = onOpenWishlistScreen)
                            .testTag("wishlist_summary_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Muốn mua",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        !state.isWishlistLoaded || state.isWishlistWaitingForNetwork -> "—"
                                        pendingCount == 0 -> "Chưa có món đang chờ"
                                        else -> "$pendingCount món đang cân nhắc"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Mở danh sách muốn mua",
                                tint = TextSecondary,
                            )
                        }
                    }
                }

                // #8 Emergency Fund Card
                item(key = "emergency_fund_card") {
                    val ef = state.emergencyFundStatus
                    val cfg = state.emergencyFundConfig
                    val efColor = when (ef.tone) {
                        EmergencyFundTone.SAFE -> IncomeGreen
                        EmergencyFundTone.WARNING -> WarningOrange
                        EmergencyFundTone.CRITICAL -> ExpenseRed
                        EmergencyFundTone.NO_DATA -> TextSecondary
                    }
                    SectionCard(
                        modifier = Modifier
                            .clickable { showEmergencyDialog = true }
                            .testTag("emergency_fund_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Quỹ dự phòng",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Text(
                                text = "Thiết lập",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = BrandPrimary,
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        when {
                            state.emergencySpendError -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Cần mạng để tính trung bình chi.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = onRetryEmergencySpend,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(text = "Thử lại", color = BrandPrimary)
                                    }
                                }
                            }
                            cfg == null -> {
                                Text(
                                    text = "Chạm để chọn mục tiêu tiết kiệm hoặc nhập số tiền dự phòng.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            else -> {
                                Text(
                                    text = "Số tiền quỹ: ${displayMoney(ef.fundAmount, hideAmounts)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                val statusLine = when {
                                    state.isLoadingEmergencySpend -> "Đang tính toán…"
                                    ef.monthsCovered == null -> "Chưa đủ dữ liệu"
                                    else -> "Đủ sống khoảng ${formatMonthsCovered(ef.monthsCovered)} tháng"
                                }
                                Text(
                                    text = statusLine,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (state.isLoadingEmergencySpend) TextSecondary else efColor,
                                    modifier = Modifier.testTag("emergency_fund_status_text"),
                                )
                            }
                        }
                    }
                }

                // #9 No-Snack Streak Card
                item(key = "streak_card") {
                    val streak = state.streakStatus
                    SectionCard(modifier = Modifier.testTag("streak_card")) {
                        Text(
                            text = "Chuỗi không tiêu lặt vặt",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        when {
                            state.streakError -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Cần mạng để kiểm tra chuỗi.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    TextButton(
                                        onClick = onRetryStreak,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(text = "Thử lại", color = BrandPrimary)
                                    }
                                }
                            }
                            streak == null -> {
                                Text(
                                    text = if (state.isLoadingStreak) "Đang kiểm tra…" else "—",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            !streak.hasAnyRecord -> {
                                Text(
                                    text = "Chưa có dữ liệu giao dịch.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            else -> {
                                Text(
                                    text = "Đã ${streak.currentDays} ngày không tiêu lặt vặt",
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (streak.currentDays > 0) IncomeGreen else TextPrimary,
                                    modifier = Modifier.testTag("streak_days_text"),
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Kỷ lục: ${streak.bestDays} ngày",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                    }
                }

                // Monthly Recap Summary Entry Card
                item(key = "monthly_summary_entry_card") {
                    SectionCard(
                        modifier = Modifier
                            .clickable(onClick = onOpenSummaryScreen)
                            .testTag("monthly_summary_entry_card"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Tổng kết",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Xem dư ra, top chi tiêu và so tháng trước",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Icon(
                                painter = painterResource(R.drawable.ic_chevron_right),
                                contentDescription = "Mở tổng kết tháng",
                                tint = TextSecondary,
                            )
                        }
                    }
                }

                if (state.transactions.isEmpty()) {
                    item(key = "empty") {
                        EmptyMessageCard(message = "Chưa có giao dịch. Bấm + để thêm.")
                    }
                } else {
                    if (state.categoryBreakdown.isNotEmpty()) {
                        item(key = "category_card") {
                            SectionCard(modifier = Modifier.testTag("category_breakdown_card")) {
                                Text(
                                    text = "Chi theo danh mục",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                state.categoryBreakdown.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                    }
                                    val catLimit = state.categoryLimits[item.category]
                                    val catStatus = computeLimitStatus(item.amount, catLimit)
                                    val barProgress = if (hideAmounts) {
                                        0f
                                    } else {
                                        catStatus?.progress ?: item.ratio
                                    }
                                    val barColor = if (catStatus != null) {
                                        when (catStatus.tone) {
                                            LimitTone.SAFE -> IncomeGreen
                                            LimitTone.WARNING -> WarningOrange
                                            LimitTone.OVER -> ExpenseRed
                                        }
                                    } else {
                                        ExpenseRed
                                    }
                                    val amountText = if (catStatus != null) {
                                        "${displayMoney(item.amount, hideAmounts)} / ${displayMoney(catStatus.limit, hideAmounts)}"
                                    } else {
                                        displayMoney(item.amount, hideAmounts)
                                    }
                                    val amountColor = when {
                                        hideAmounts -> TextPrimary
                                        catStatus?.tone == LimitTone.OVER -> ExpenseRed
                                        catStatus?.tone == LimitTone.WARNING -> WarningOrange
                                        else -> TextPrimary
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = item.category,
                                            style = MaterialTheme.typography.bodyLarge,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = amountText,
                                            style = MaterialTheme.typography.bodyMedium.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = amountColor,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(8.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(TrackColor),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth(barProgress)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(barColor),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Prompt 6: Compare with previous month (placed right below category breakdown)
                item(key = "compare_previous_month_card") {
                    val comparison = state.monthComparison
                    SectionCard(modifier = Modifier.testTag("month_comparison_card")) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "So với tháng trước",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            if (comparison != null) {
                                Text(
                                    text = comparison.periodLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        when {
                            state.previousMonthError -> {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(text = "—", color = TextSecondary, style = MaterialTheme.typography.bodyLarge)
                                    TextButton(
                                        onClick = onRetryPreviousMonth,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(text = "Thử lại", color = BrandPrimary)
                                    }
                                }
                            }
                            state.isLoadingPreviousMonth || comparison == null -> {
                                Text(
                                    text = "—",
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                            else -> {
                                ComparisonRow(
                                    label = "Tổng chi",
                                    currentAmount = comparison.currentTotalChi,
                                    previousAmount = comparison.previousTotalChi,
                                    bold = true,
                                )
                                comparison.categories.forEach { cat ->
                                    HorizontalDivider(
                                        color = DividerColor,
                                        modifier = Modifier.padding(vertical = 8.dp),
                                    )
                                    ComparisonRow(
                                        label = cat.category,
                                        currentAmount = cat.currentAmount,
                                        previousAmount = cat.previousAmount,
                                        bold = false,
                                    )
                                }
                            }
                        }
                    }
                }

                if (state.transactions.isNotEmpty()) {
                    item(key = "recent_card") {
                        SectionCard(modifier = Modifier.testTag("recent_transactions_card")) {
                            Text(
                                text = "Giao dịch gần đây",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            state.recentTransactions.forEachIndexed { index, tx ->
                                if (index > 0) {
                                    HorizontalDivider(color = DividerColor)
                                }
                                TransactionRow(
                                    tx = tx,
                                    onClick = { onTransactionClick(tx) },
                                    showDate = true,
                                    modifier = Modifier.testTag("recent_tx_${tx.id}"),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddTemplateDialog) {
        TemplateFormDialog(
            initial = null,
            onDismiss = { showAddTemplateDialog = false },
            onSave = { name, type, amount, category ->
                onSaveTemplate(name, type, amount, category)
                showAddTemplateDialog = false
            },
        )
    }

    val pendingRec = confirmRecurringTarget
    if (pendingRec != null) {
        ConfirmRecurringDialog(
            item = pendingRec,
            onDismiss = { confirmRecurringId = null },
            onConfirm = { amount ->
                onConfirmRecurring(pendingRec, amount)
                confirmRecurringId = null
            },
        )
    }

    if (showEmergencyDialog) {
        val currentCfg = state.emergencyFundConfig ?: EmergencyFundConfig()
        var mode by rememberSaveable { mutableStateOf(currentCfg.fundMode.code) }
        var selectedGoalId by rememberSaveable { mutableStateOf(currentCfg.goalId) }
        var manualDigits by rememberSaveable {
            mutableStateOf(if (currentCfg.manualAmount > 0L) currentCfg.manualAmount.toString() else "")
        }
        AlertDialog(
            onDismissRequest = { showEmergencyDialog = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Thiết lập quỹ dự phòng",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { mode = EmergencyFundMode.MANUAL.code },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = mode == EmergencyFundMode.MANUAL.code,
                            onClick = { mode = EmergencyFundMode.MANUAL.code },
                        )
                        Text(text = "Nhập số tiền thủ công", color = TextPrimary)
                    }
                    if (mode == EmergencyFundMode.MANUAL.code) {
                        MoneyTextField(
                            digitsValue = manualDigits,
                            onDigitsChange = { manualDigits = it },
                            label = "Số tiền quỹ",
                            testTag = "emergency_manual_input",
                        )
                    }
                    if (state.goals.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    mode = EmergencyFundMode.GOAL.code
                                    if (selectedGoalId.isBlank()) {
                                        selectedGoalId = state.goals.first().id
                                    }
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(
                                selected = mode == EmergencyFundMode.GOAL.code,
                                onClick = {
                                    mode = EmergencyFundMode.GOAL.code
                                    if (selectedGoalId.isBlank()) {
                                        selectedGoalId = state.goals.first().id
                                    }
                                },
                            )
                            Text(text = "Lấy từ mục tiêu tiết kiệm", color = TextPrimary)
                        }
                        if (mode == EmergencyFundMode.GOAL.code) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                state.goals.forEach { goal ->
                                    val selected = goal.id == selectedGoalId
                                    FilterChip(
                                        selected = selected,
                                        onClick = { selectedGoalId = goal.id },
                                        label = { Text(text = goal.name, maxLines = 1) },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val manualVal = com.example.logic.parseMoney(manualDigits)
                        val cfg = EmergencyFundConfig(
                            mode = mode,
                            goalId = if (mode == EmergencyFundMode.GOAL.code) selectedGoalId else "",
                            manualAmount = if (mode == EmergencyFundMode.MANUAL.code) manualVal else 0L,
                        )
                        showEmergencyDialog = false
                        onSaveEmergencyFund(cfg)
                    },
                    modifier = Modifier.testTag("emergency_save_button"),
                ) {
                    Text(text = "Lưu", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmergencyDialog = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = valueColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    currentAmount: Long,
    previousAmount: Long,
    bold: Boolean,
) {
    val hideAmounts = LocalHideAmounts.current
    val diff = currentAmount - previousAmount
    val deltaText = displayComparisonDelta(currentAmount, previousAmount, hideAmounts)
    val deltaColor = when {
        hideAmounts -> TextSecondary
        previousAmount == 0L && currentAmount > 0L -> WarningOrange
        diff > 0L -> ExpenseRed
        diff < 0L -> IncomeGreen
        else -> TextSecondary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = deltaText,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = deltaColor,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = displayMoney(currentAmount, hideAmounts),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}
