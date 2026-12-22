package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.R
import com.example.logic.VndVisualTransformation
import com.example.logic.computeSearchSummary
import com.example.logic.displayMoney
import com.example.logic.displayNegativeMoney
import com.example.logic.displaySigned
import com.example.logic.filterSearchResults
import com.example.logic.formatDateVn
import com.example.logic.groupTransactionsByDate
import com.example.logic.parseMoney
import com.example.model.HistoryFilter
import com.example.model.SearchRange
import com.example.model.Transaction
import com.example.ui.theme.AppBackground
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
fun SearchScreen(
    state: MainUiState,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onSelectRange: (SearchRange) -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (HistoryFilter) -> Unit,
    onMinAmountChange: (String) -> Unit,
    onMaxAmountChange: (String) -> Unit,
    onSaveScroll: (index: Int, offset: Int) -> Unit,
    onRetry: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current
    val amountTransform = remember { VndVisualTransformation() }

    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.searchScrollIndex,
        initialFirstVisibleItemScrollOffset = state.searchScrollOffset,
    )

    DisposableEffect(Unit) {
        onDispose {
            onSaveScroll(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
    }

    val minAmount = state.searchMinAmountDigits.takeIf { it.isNotBlank() }?.let(::parseMoney)
    val maxAmount = state.searchMaxAmountDigits.takeIf { it.isNotBlank() }?.let(::parseMoney)

    val filtered = remember(
        state.searchResults,
        state.searchQuery,
        state.searchFilter,
        minAmount,
        maxAmount,
    ) {
        filterSearchResults(
            transactions = state.searchResults.orEmpty(),
            query = state.searchQuery,
            filter = state.searchFilter,
            minAmount = minAmount,
            maxAmount = maxAmount,
        )
    }

    val summary = remember(filtered) { computeSearchSummary(filtered) }
    val grouped = remember(filtered) { groupTransactionsByDate(filtered) }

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
                    modifier = Modifier.testTag("search_back_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Quay lại",
                        tint = TextPrimary,
                    )
                }
                Text(
                    text = "Tìm tất cả các tháng",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HideAmountsButton()
            }
        },
    ) { innerPadding ->
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("multi_search_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "controls") {
                SectionCard {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SearchRange.entries.forEach { range ->
                            val selected = range == state.searchRange
                            FilterChip(
                                selected = selected,
                                onClick = { onSelectRange(range) },
                                label = {
                                    Text(
                                        text = range.label,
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
                                    .testTag("search_range_${range.name.lowercase()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedTextField(
                        value = state.searchQuery,
                        onValueChange = onQueryChange,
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
                            if (state.searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onQueryChange("") }) {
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
                            .testTag("multi_search_input"),
                    )

                    Spacer(modifier = Modifier.height(6.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        HistoryFilter.entries.forEach { filter ->
                            val selected = filter == state.searchFilter
                            FilterChip(
                                selected = selected,
                                onClick = { onFilterChange(filter) },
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
                                    .testTag("multi_search_filter_${filter.name.lowercase()}"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            value = state.searchMinAmountDigits,
                            onValueChange = { onMinAmountChange(it.filter(Char::isDigit).take(12)) },
                            label = { Text(text = "Từ (₫)", style = MaterialTheme.typography.bodyMedium) },
                            visualTransformation = amountTransform,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandPrimary,
                                unfocusedBorderColor = DividerColor,
                                focusedContainerColor = CardSurface,
                                unfocusedContainerColor = CardSurface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_min_amount_input"),
                        )
                        OutlinedTextField(
                            value = state.searchMaxAmountDigits,
                            onValueChange = { onMaxAmountChange(it.filter(Char::isDigit).take(12)) },
                            label = { Text(text = "Đến (₫)", style = MaterialTheme.typography.bodyMedium) },
                            visualTransformation = amountTransform,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = BrandPrimary,
                                unfocusedBorderColor = DividerColor,
                                focusedContainerColor = CardSurface,
                                unfocusedContainerColor = CardSurface,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("search_max_amount_input"),
                        )
                    }
                }
            }

            when {
                state.searchError != null -> {
                    item(key = "search_error") {
                        ErrorStateView(
                            message = state.searchError,
                            onRetry = onRetry,
                        )
                    }
                }
                state.isLoadingSearch || state.searchResults == null -> {
                    item(key = "search_loading") { LoadingStateView() }
                }
                else -> {
                    item(key = "search_summary") {
                        SectionCard(modifier = Modifier.testTag("multi_search_summary_card")) {
                            Text(
                                text = "${summary.count} khoản",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            SearchSummaryRow(
                                label = "Tổng thu",
                                value = displaySigned(summary.totalThu, hideAmounts),
                                color = if (!hideAmounts && summary.totalThu > 0L) IncomeGreen else TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            SearchSummaryRow(
                                label = "Tổng chi",
                                value = displayNegativeMoney(summary.totalChi, hideAmounts),
                                color = if (!hideAmounts && summary.totalChi > 0L) ExpenseRed else TextPrimary,
                            )
                        }
                    }

                    if (grouped.isEmpty()) {
                        item(key = "search_empty") {
                            EmptyMessageCard(message = "Không tìm thấy giao dịch phù hợp.")
                        }
                    } else {
                        grouped.forEach { group ->
                            item(key = "s_group_${group.date}") {
                                SectionCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = formatDateVn(group.date),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = TextSecondary,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        val groupColor = when {
                                            hideAmounts -> TextSecondary
                                            group.totalSigned > 0L -> IncomeGreen
                                            group.totalSigned < 0L -> ExpenseRed
                                            else -> TextSecondary
                                        }
                                        Text(
                                            text = displaySigned(group.totalSigned, hideAmounts),
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = groupColor,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    group.items.forEachIndexed { idx, tx ->
                                        if (idx > 0) {
                                            HorizontalDivider(color = DividerColor)
                                        }
                                        TransactionRow(
                                            tx = tx,
                                            onClick = { onTransactionClick(tx) },
                                            showDate = false,
                                            verticalPaddingDp = 6,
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
}

@Composable
private fun SearchSummaryRow(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.weight(1f),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = color,
            maxLines = 1,
            softWrap = false,
        )
    }
}
