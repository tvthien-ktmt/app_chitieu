package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.CarryState
import com.example.MainUiState
import com.example.logic.formatMoney
import com.example.logic.formatSigned
import com.example.model.LimitTone
import com.example.model.Transaction
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackColor
import com.example.ui.theme.WarningOrange

@Composable
fun OverviewScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onRetry: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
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
            )
        }

        if (state.hasPendingWrites) {
            item(key = "pending_banner") {
                PendingWritesBanner()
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
            else -> {
                item(key = "balance_card") {
                    val balanceText = when {
                        state.carryState is CarryState.Loading -> "…"
                        state.summary.balance != null -> formatMoney(state.summary.balance!!)
                        else -> "—"
                    }
                    val carryText = when (val c = state.carryState) {
                        CarryState.Loading -> "Từ tháng trước: …"
                        is CarryState.Success -> "Từ tháng trước: ${formatMoney(c.amount)}"
                        CarryState.Error -> "Từ tháng trước: —"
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
                            color = TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("balance_amount"),
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = carryText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.testTag("carry_amount"),
                        )
                        if (state.carryState is CarryState.Error) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Không tải được số dư tháng trước. Kiểm tra mạng.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarningOrange,
                            )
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

                val limitStatus = state.limitStatus
                if (limitStatus != null) {
                    item(key = "limit_card") {
                        val barColor = when (limitStatus.tone) {
                            LimitTone.SAFE -> IncomeGreen
                            LimitTone.WARNING -> WarningOrange
                            LimitTone.OVER -> ExpenseRed
                        }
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
}

@Composable
private fun SummaryRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color,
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
