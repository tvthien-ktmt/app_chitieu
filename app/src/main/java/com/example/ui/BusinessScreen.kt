package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.logic.dateToIso
import com.example.logic.formatDateVn
import com.example.logic.formatMoney
import com.example.logic.formatSigned
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.Transaction
import com.example.model.TxType
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.LocalDate

@Composable
fun BusinessScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onRetry: () -> Unit,
    onToggleDate: (String) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    newQuickId: () -> String,
    onQuickSave: (txId: String, type: TxType, amount: Long, note: String, dateIso: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var choiceIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Lời, 1 = Lỗ
    var amountDigits by rememberSaveable { mutableStateOf("") }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var dateIso by rememberSaveable { mutableStateOf(dateToIso(LocalDate.now())) }
    var pendingDocId by rememberSaveable { mutableStateOf(newQuickId()) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("business_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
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

        item(key = "net_profit_card") {
            val summary = state.summary
            val netColor = when {
                summary.laiRong > 0 -> IncomeGreen
                summary.laiRong < 0 -> ExpenseRed
                else -> TextPrimary
            }
            SectionCard(modifier = Modifier.testTag("business_summary_card")) {
                Text(
                    text = "Lãi ròng tháng",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (state.isLoadingTransactions) "…" else formatSigned(summary.laiRong),
                    style = MaterialTheme.typography.displaySmall,
                    color = netColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("business_net_amount"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (state.isLoadingTransactions) {
                        "Lời … · Lỗ …"
                    } else {
                        "Lời ${formatMoney(summary.loi)} · Lỗ ${formatMoney(summary.lo)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }

        item(key = "quick_entry_card") {
            SectionCard(modifier = Modifier.testTag("business_quick_entry_card")) {
                Text(
                    text = "Ghi nhanh",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                SegmentedChoiceRow(
                    options = listOf(
                        "Lời" to IncomeGreen,
                        "Lỗ" to ExpenseRed,
                    ),
                    selectedIndex = choiceIndex,
                    onSelect = { choiceIndex = it },
                    testTagPrefix = "business_type",
                )
                Spacer(modifier = Modifier.height(12.dp))
                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "business_amount_input",
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(Categories.MAX_NOTE_LENGTH) },
                    label = { Text(text = "Ghi chú", style = MaterialTheme.typography.bodyMedium) },
                    supportingText = {
                        Text(
                            text = "${note.length}/${Categories.MAX_NOTE_LENGTH}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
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
                        .testTag("business_note_input"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                DateSelectorField(
                    dateIso = dateIso,
                    onDateSelected = { dateIso = it },
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        val parsed = parseMoney(amountDigits)
                        if (parsed <= 0L) {
                            amountError = "Nhập số tiền lớn hơn 0"
                            return@Button
                        }
                        val type = if (choiceIndex == 0) TxType.LAI else TxType.LO
                        val idToUse = pendingDocId
                        onQuickSave(idToUse, type, parsed, note, dateIso)
                        // Reset fields immediately and allocate a fresh doc ID for the next entry.
                        amountDigits = ""
                        amountError = null
                        note = ""
                        pendingDocId = newQuickId()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = BrandOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("business_save_button"),
                ) {
                    Text(
                        text = "LƯU",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        item(key = "reminder") {
            Text(
                text = "Nhập tiền lời/lỗ sau khi đã trừ vốn. Đừng ghi lại ở Thu/Chi.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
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
            state.businessGroups.isEmpty() -> {
                item(key = "empty") {
                    EmptyMessageCard(message = "Chưa có ghi chép kinh doanh trong tháng.")
                }
            }
            else -> {
                items(
                    items = state.businessGroups,
                    key = { group -> group.date },
                ) { group ->
                    val expanded = state.businessExpandedDates.contains(group.date)
                    val netColor = when {
                        group.net > 0 -> IncomeGreen
                        group.net < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    SectionCard(
                        modifier = Modifier.testTag("business_day_${group.date}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onToggleDate(group.date) },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatDateVn(group.date),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                Text(
                                    text = "Lời ${formatMoney(group.profit)} · Lỗ ${formatMoney(group.loss)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatSigned(group.net),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = netColor,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown,
                                contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                                tint = TextSecondary,
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                group.items.forEachIndexed { idx, tx ->
                                    HorizontalDivider(color = DividerColor)
                                    TransactionRow(
                                        tx = tx,
                                        onClick = { onTransactionClick(tx) },
                                        showDate = false,
                                        modifier = Modifier.testTag("business_tx_${tx.id}"),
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
