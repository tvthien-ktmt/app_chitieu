package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.R
import com.example.logic.displaySigned
import com.example.logic.filterTransactions
import com.example.logic.formatDateVn
import com.example.logic.groupTransactionsByDate
import com.example.model.HistoryFilter
import com.example.model.Transaction
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onOpenMultiSearch: () -> Unit,
    onOpenCalendar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val hideAmounts = LocalHideAmounts.current
    val listState = rememberLazyListState()
    var selectedFilterName by rememberSaveable { mutableStateOf(HistoryFilter.ALL.name) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    val selectedFilter = remember(selectedFilterName) {
        HistoryFilter.entries.firstOrNull { it.name == selectedFilterName } ?: HistoryFilter.ALL
    }

    val grouped = remember(state.transactions, selectedFilter, searchQuery) {
        val filtered = filterTransactions(state.transactions, selectedFilter, searchQuery)
        groupTransactionsByDate(filtered)
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("history_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "month_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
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
                PendingWritesBanner(modifier = Modifier.padding(bottom = 12.dp))
            }
        }

        item(key = "filters_and_search") {
            SectionCard(modifier = Modifier.padding(bottom = 12.dp)) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    HistoryFilter.entries.forEach { filter ->
                        val selected = filter == selectedFilter
                        FilterChip(
                            selected = selected,
                            onClick = { selectedFilterName = filter.name },
                            label = {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPrimaryContainer,
                                selectedLabelColor = BrandPrimary,
                                containerColor = CardSurface,
                                labelColor = TextPrimary,
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selected,
                                borderColor = DividerColor,
                                selectedBorderColor = BrandPrimary,
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("history_filter_${filter.name.lowercase()}"),
                        )
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = "Tìm ghi chú hoặc danh mục...",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = "Tìm kiếm",
                            tint = TextSecondary,
                        )
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_close),
                                    contentDescription = "Xóa tìm kiếm",
                                    tint = TextSecondary,
                                )
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .testTag("history_search_input"),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = onOpenMultiSearch,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("open_multi_search_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_search),
                            contentDescription = null,
                            tint = BrandPrimary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tìm nhiều tháng",
                            color = BrandPrimary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    OutlinedButton(
                        onClick = onOpenCalendar,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("open_calendar_button"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_calendar),
                            contentDescription = null,
                            tint = BrandPrimary,
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Lịch",
                            color = BrandPrimary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            softWrap = false,
                        )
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
            grouped.isEmpty() -> {
                item(key = "empty") {
                    EmptyMessageCard(message = "Không tìm thấy giao dịch.")
                }
            }
            else -> {
                grouped.forEach { group ->
                    item(key = "header_${group.date}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = formatDateVn(group.date),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            val groupColor = when {
                                hideAmounts -> TextSecondary
                                group.totalSigned > 0 -> IncomeGreen
                                group.totalSigned < 0 -> ExpenseRed
                                else -> TextSecondary
                            }
                            Text(
                                text = displaySigned(group.totalSigned, hideAmounts),
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = groupColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }

                    // Each transaction stays its own LazyColumn item with key = tx.id,
                    // styled visually as one compact grouped card per day.
                    itemsIndexed(
                        items = group.items,
                        key = { _, tx -> tx.id },
                    ) { index, tx ->
                        val isFirst = index == 0
                        val isLast = index == group.items.lastIndex
                        val shape = RoundedCornerShape(
                            topStart = if (isFirst) 16.dp else 0.dp,
                            topEnd = if (isFirst) 16.dp else 0.dp,
                            bottomStart = if (isLast) 16.dp else 0.dp,
                            bottomEnd = if (isLast) 16.dp else 0.dp,
                        )
                        val groupBorderColor = DividerColor
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = if (isLast) 6.dp else 0.dp)
                                .clip(shape)
                                .background(CardSurface)
                                .drawWithContent {
                                    drawContent()
                                    val strokePx = 1.dp.toPx()
                                    val half = strokePx / 2f
                                    val r = minOf(16.dp.toPx(), size.width / 2f, size.height / 2f)
                                    val diameter = r * 2f
                                    when {
                                        isFirst && isLast -> {
                                            drawRoundRect(
                                                color = groupBorderColor,
                                                topLeft = Offset(half, half),
                                                size = Size(size.width - strokePx, size.height - strokePx),
                                                cornerRadius = CornerRadius(r, r),
                                                style = Stroke(width = strokePx),
                                            )
                                        }
                                        isFirst -> {
                                            val path = Path().apply {
                                                moveTo(half, size.height)
                                                lineTo(half, half + r)
                                                arcTo(
                                                    rect = Rect(half, half, half + diameter, half + diameter),
                                                    startAngleDegrees = 180f,
                                                    sweepAngleDegrees = 90f,
                                                    forceMoveTo = false,
                                                )
                                                lineTo(size.width - half - r, half)
                                                arcTo(
                                                    rect = Rect(size.width - half - diameter, half, size.width - half, half + diameter),
                                                    startAngleDegrees = 270f,
                                                    sweepAngleDegrees = 90f,
                                                    forceMoveTo = false,
                                                )
                                                lineTo(size.width - half, size.height)
                                            }
                                            drawPath(path, color = groupBorderColor, style = Stroke(width = strokePx))
                                        }
                                        isLast -> {
                                            val path = Path().apply {
                                                moveTo(half, 0f)
                                                lineTo(half, size.height - half - r)
                                                arcTo(
                                                    rect = Rect(half, size.height - half - diameter, half + diameter, size.height - half),
                                                    startAngleDegrees = 180f,
                                                    sweepAngleDegrees = -90f,
                                                    forceMoveTo = false,
                                                )
                                                lineTo(size.width - half - r, size.height - half)
                                                arcTo(
                                                    rect = Rect(size.width - half - diameter, size.height - half - diameter, size.width - half, size.height - half),
                                                    startAngleDegrees = 90f,
                                                    sweepAngleDegrees = -90f,
                                                    forceMoveTo = false,
                                                )
                                                lineTo(size.width - half, 0f)
                                            }
                                            drawPath(path, color = groupBorderColor, style = Stroke(width = strokePx))
                                        }
                                        else -> {
                                            drawLine(
                                                color = groupBorderColor,
                                                start = Offset(half, 0f),
                                                end = Offset(half, size.height),
                                                strokeWidth = strokePx,
                                            )
                                            drawLine(
                                                color = groupBorderColor,
                                                start = Offset(size.width - half, 0f),
                                                end = Offset(size.width - half, size.height),
                                                strokeWidth = strokePx,
                                            )
                                        }
                                    }
                                }
                                .testTag("history_tx_${tx.id}"),
                        ) {
                            TransactionRow(
                                tx = tx,
                                onClick = { onTransactionClick(tx) },
                                showDate = false,
                                verticalPaddingDp = 6,
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                            if (!isLast) {
                                HorizontalDivider(
                                    color = DividerColor,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
