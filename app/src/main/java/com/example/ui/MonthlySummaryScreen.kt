package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.R
import com.example.logic.displayMoney
import com.example.logic.displayNegativeMoney
import com.example.logic.displayPercent
import com.example.logic.displayRecapDelta
import com.example.logic.displaySigned
import com.example.logic.formatDateVn
import com.example.model.Transaction
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackColor

@Composable
fun MonthlySummaryScreen(
    state: MainUiState,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onRetryPreviousMonth: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current
    val recap = state.monthlyRecap

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .safeDrawingPadding(),
        containerColor = AppBackground,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("summary_back_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Quay lại",
                        tint = TextPrimary,
                    )
                }
                Text(
                    text = "Tổng kết",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                HideAmountsButton()
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("monthly_summary_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "summary_month_selector") {
                MonthSelector(
                    month = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onTitleClick = onJumpToCurrentMonth,
                )
            }

            when {
                state.transactionsError != null -> {
                    item(key = "summary_error") {
                        ErrorStateView(message = state.transactionsError, onRetry = onRetry)
                    }
                }
                state.isLoadingTransactions -> {
                    item(key = "summary_loading") { LoadingStateView() }
                }
                state.isWaitingForNetwork -> {
                    item(key = "summary_waiting_network") {
                        ErrorStateView(
                            message = "Đang chờ kết nối mạng…",
                            onRetry = onRetry,
                        )
                    }
                }
                recap.isEmpty -> {
                    item(key = "summary_empty") {
                        EmptyMessageCard(message = "Chưa có dữ liệu")
                    }
                }
                else -> {
                    // Hero surplus card
                    item(key = "summary_surplus_card") {
                        val surplusColor = when {
                            hideAmounts -> TextPrimary
                            recap.surplus < 0L -> ExpenseRed
                            recap.surplus > 0L -> IncomeGreen
                            else -> TextPrimary
                        }
                        val surplusDiff = recap.surplusDiffFromPrevious
                        val surplusDeltaColor = when {
                            hideAmounts || surplusDiff == null -> TextSecondary
                            surplusDiff > 0L -> IncomeGreen
                            surplusDiff < 0L -> ExpenseRed
                            else -> TextSecondary
                        }
                        SectionCard(modifier = Modifier.testTag("summary_surplus_card")) {
                            Text(
                                text = "Dư ra trong tháng",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = displaySigned(recap.surplus, hideAmounts),
                                style = MaterialTheme.typography.displaySmall,
                                color = surplusColor,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.testTag("summary_surplus_amount"),
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Thu − Chi (chỉ tiền cá nhân)",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "So tháng trước: ${displayRecapDelta(surplusDiff, hideAmounts, higherIsBetter = true)}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    color = surplusDeltaColor,
                                    modifier = Modifier.weight(1f),
                                )
                                if (state.previousMonthError) {
                                    TextButton(
                                        onClick = onRetryPreviousMonth,
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(text = "Thử lại", color = BrandPrimary)
                                    }
                                }
                            }
                        }
                    }

                    // Breakdown totals card
                    item(key = "summary_totals_card") {
                        val chiDiff = recap.chiDiffFromPrevious
                        val chiDeltaColor = when {
                            hideAmounts || chiDiff == null -> TextSecondary
                            chiDiff > 0L -> ExpenseRed
                            chiDiff < 0L -> IncomeGreen
                            else -> TextSecondary
                        }
                        SectionCard(modifier = Modifier.testTag("summary_totals_card")) {
                            RecapMetricRow(
                                label = "Tổng thu",
                                value = displaySigned(recap.totalThu, hideAmounts),
                                valueColor = if (!hideAmounts && recap.totalThu > 0L) IncomeGreen else TextPrimary,
                            )
                            HorizontalDivider(
                                color = DividerColor,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                            Column(modifier = Modifier.fillMaxWidth()) {
                                RecapMetricRow(
                                    label = "Tổng chi",
                                    value = displayNegativeMoney(recap.totalChi, hideAmounts),
                                    valueColor = if (!hideAmounts && recap.totalChi > 0L) ExpenseRed else TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "So tháng trước: ${displayRecapDelta(chiDiff, hideAmounts, higherIsBetter = false)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = chiDeltaColor,
                                )
                            }
                            HorizontalDivider(
                                color = DividerColor,
                                modifier = Modifier.padding(vertical = 10.dp),
                            )
                            RecapMetricRow(
                                label = "Số ngày có ghi chép",
                                value = "${recap.recordedDaysCount} ngày",
                                valueColor = TextPrimary,
                            )
                        }
                    }

                    // Top 3 expense categories
                    if (recap.topCategories.isNotEmpty()) {
                        item(key = "summary_top_categories_card") {
                            SectionCard(modifier = Modifier.testTag("summary_top_categories_card")) {
                                Text(
                                    text = "3 danh mục chi nhiều nhất",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                recap.topCategories.forEachIndexed { index, item ->
                                    if (index > 0) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "${index + 1}. ${item.category}",
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "${displayMoney(item.amount, hideAmounts)} · ${displayPercent(item.percent, hideAmounts)}",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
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
                                                .fillMaxWidth(if (hideAmounts) 0f else item.ratio)
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(ExpenseRed),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Largest single expense
                    val largest = recap.largestExpense
                    if (largest != null) {
                        item(key = "summary_largest_expense_card") {
                            SectionCard(
                                modifier = Modifier
                                    .clickable { onTransactionClick(largest) }
                                    .testTag("summary_largest_expense_card"),
                            ) {
                                Text(
                                    text = "Khoản chi lớn nhất",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = largest.note.ifBlank { largest.category.ifBlank { "Khác" } },
                                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${largest.category.ifBlank { "Khác" }} · ${formatDateVn(largest.date)}",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = displayMoney(largest.amount, hideAmounts),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (hideAmounts) TextPrimary else ExpenseRed,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecapMetricRow(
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
