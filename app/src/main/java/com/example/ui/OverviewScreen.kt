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
import com.example.logic.effectiveDueDay
import com.example.logic.formatMoney
import com.example.logic.formatSigned
import com.example.model.Categories
import com.example.model.LimitTone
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
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lockedTemplateIds = remember { mutableStateMapOf<String, Boolean>() }
    var showAddTemplateDialog by rememberSaveable { mutableStateOf(false) }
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
            MonthSelector(
                month = state.selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onTitleClick = onJumpToCurrentMonth,
            )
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
                                    text = "${tpl.name} · ${formatMoney(tpl.amount)}",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = if (tpl.txType == TxType.THU) IncomeGreen else TextPrimary,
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
                                text = "${formatMoney(rec.amount)} · Ngày $dueDay",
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
                        balance != null -> formatMoney(balance)
                        state.carryState is CarryState.Loading -> "…"
                        else -> "—"
                    }
                    val balanceColor = when {
                        balance != null && balance < 0L -> ExpenseRed
                        else -> TextPrimary
                    }
                    val carryLast = state.carryState.lastAmount
                    val carryText = when (state.carryState) {
                        is CarryState.Loading -> if (carryLast != null) {
                            "Từ tháng trước: ${formatMoney(carryLast)}"
                        } else {
                            "Từ tháng trước: …"
                        }
                        is CarryState.Success -> "Từ tháng trước: ${formatMoney(state.carryState.amount)}"
                        is CarryState.Error -> if (carryLast != null) {
                            "Từ tháng trước: ${formatMoney(carryLast)} (chưa cập nhật)"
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
                            value = formatSigned(summary.thu),
                            valueColor = if (summary.thu > 0) IncomeGreen else TextPrimary,
                        )
                        HorizontalDivider(
                            color = DividerColor,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                        SummaryRow(
                            label = "Chi",
                            value = if (summary.chi > 0) "-" + formatMoney(summary.chi) else formatMoney(0),
                            valueColor = if (summary.chi > 0) ExpenseRed else TextPrimary,
                        )
                        HorizontalDivider(
                            color = DividerColor,
                            modifier = Modifier.padding(vertical = 10.dp),
                        )
                        val bizColor = when {
                            summary.laiRong > 0 -> IncomeGreen
                            summary.laiRong < 0 -> ExpenseRed
                            else -> TextPrimary
                        }
                        SummaryRow(
                            label = "Lãi ròng kinh doanh",
                            value = formatSigned(summary.laiRong),
                            valueColor = bizColor,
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
                                text = "${formatMoney(limitStatus.spent)} / ${formatMoney(limitStatus.limit)} · ${limitStatus.rawPercent}%",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.Medium,
                                ),
                                color = if (limitStatus.tone == LimitTone.OVER) ExpenseRed else TextSecondary,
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
                                        .fillMaxWidth(limitStatus.progress)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(barColor),
                                )
                            }
                            if (allowance != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                if (allowance.remaining > 0L) {
                                    Text(
                                        text = "Còn tiêu được ${formatMoney(allowance.perDay)} mỗi ngày (${allowance.daysLeft} ngày)",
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
                                text = "Người ta nợ tôi: ${formatMoney(debtSummary.theyOweTotal)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (debtSummary.theyOweTotal > 0L) IncomeGreen else TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Tôi nợ: ${formatMoney(debtSummary.iOweTotal)}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (debtSummary.iOweTotal > 0L) ExpenseRed else TextSecondary,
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
                                            text = formatMoney(item.amount),
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                fontWeight = FontWeight.SemiBold,
                                            ),
                                            color = TextPrimary,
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
                                                .fillMaxWidth(item.ratio)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(ExpenseRed),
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
    val diff = currentAmount - previousAmount
    val (deltaText, deltaColor) = when {
        previousAmount == 0L && currentAmount > 0L -> "mới" to WarningOrange
        diff > 0L -> "tăng ${formatMoney(diff)}" to ExpenseRed
        diff < 0L -> "giảm ${formatMoney(-diff)}" to IncomeGreen
        else -> "không đổi" to TextSecondary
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
            text = formatMoney(currentAmount),
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary,
            maxLines = 1,
            softWrap = false,
        )
    }
}
