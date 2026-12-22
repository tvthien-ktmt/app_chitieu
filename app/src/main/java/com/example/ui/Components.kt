package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.MoneyChip
import com.example.logic.MoneyExprEval
import com.example.logic.VndExpressionVisualTransformation
import com.example.logic.VndVisualTransformation
import com.example.logic.appendCalcOperator
import com.example.logic.applyMoneyChip
import com.example.logic.applyMoneyChipToExpression
import com.example.logic.dateToIso
import com.example.logic.displayMoney
import com.example.logic.displaySigned
import com.example.logic.epochMillisToLocalDate
import com.example.logic.evaluateMoneyExpression
import com.example.logic.formatDateVn
import com.example.logic.formatMonthLabel
import com.example.logic.formatShortDateVn
import com.example.logic.hasCalcOperator
import com.example.logic.localDateToEpochMillis
import com.example.logic.parseIsoDate
import com.example.logic.sanitizeMoneyExpression
import com.example.model.Transaction
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.WarningOrangeSoft
import java.time.YearMonth

@Composable
fun HideAmountsButton(modifier: Modifier = Modifier) {
    val hidden = LocalHideAmounts.current
    val toggle = LocalToggleHideAmounts.current
    IconButton(
        onClick = toggle,
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("toggle_hide_amounts_button"),
    ) {
        Icon(
            painter = painterResource(
                if (hidden) R.drawable.ic_visibility_off else R.drawable.ic_visibility
            ),
            contentDescription = if (hidden) "Hiện số tiền" else "Ẩn số tiền",
            tint = TextPrimary,
        )
    }
}

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = DividerColor,
                    shape = RoundedCornerShape(16.dp),
                )
                .padding(16.dp),
            content = content,
        )
    }
}

@Composable
fun MonthSelector(
    month: YearMonth,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onTitleClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CardSurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, DividerColor, RoundedCornerShape(16.dp))
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = onPrevious,
                modifier = Modifier.testTag("month_prev_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_left),
                    contentDescription = "Tháng trước",
                    tint = TextPrimary,
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onTitleClick)
                    .testTag("month_label"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = formatMonthLabel(month),
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onNext,
                modifier = Modifier.testTag("month_next_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "Tháng sau",
                    tint = TextPrimary,
                )
            }
        }
    }
}

@Composable
fun PendingWritesBanner(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(WarningOrangeSoft)
            .border(1.dp, WarningOrange.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .testTag("pending_writes_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_sync),
            contentDescription = null,
            tint = WarningOrange,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = "Đang chờ đồng bộ, đừng đóng app",
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = WarningOrange,
            modifier = Modifier.weight(1f),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MoneyTextField(
    digitsValue: String,
    onDigitsChange: (String) -> Unit,
    label: String,
    errorText: String? = null,
    testTag: String = "money_input",
    allowCalculator: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val hideAmounts = LocalHideAmounts.current
    val singleTransformation = remember { VndVisualTransformation() }
    val exprTransformation = remember { VndExpressionVisualTransformation() }
    val transformation = if (allowCalculator) exprTransformation else singleTransformation

    var fieldValue by remember {
        mutableStateOf(
            TextFieldValue(text = digitsValue, selection = TextRange(digitsValue.length))
        )
    }
    if (fieldValue.text != digitsValue) {
        fieldValue = TextFieldValue(text = digitsValue, selection = TextRange(digitsValue.length))
    }

    val evalResult = remember(digitsValue, allowCalculator) {
        if (allowCalculator) evaluateMoneyExpression(digitsValue) else MoneyExprEval.Empty
    }
    val calcPreviewText = when (evalResult) {
        is MoneyExprEval.Valid -> if (evalResult.hasOperators) {
            "= ${displayMoney(evalResult.value, hideAmounts)}"
        } else null
        else -> null
    }
    val calcErrorText = if (allowCalculator && evalResult is MoneyExprEval.Invalid && hasCalcOperator(digitsValue)) {
        evalResult.message
    } else null
    val effectiveError = errorText ?: calcErrorText

    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = fieldValue,
            onValueChange = { incoming ->
                if (allowCalculator) {
                    val filtered = sanitizeMoneyExpression(incoming.text)
                    val cursorRaw = incoming.selection.end.coerceIn(0, incoming.text.length)
                    val beforeRaw = sanitizeMoneyExpression(incoming.text.take(cursorRaw))
                    val nextCursor = beforeRaw.length.coerceIn(0, filtered.length)
                    fieldValue = TextFieldValue(text = filtered, selection = TextRange(nextCursor))
                    onDigitsChange(filtered)
                } else {
                    val filtered = incoming.text.filter { it.isDigit() }.take(12)
                    val nextCursor = incoming.selection.end
                        .coerceIn(0, incoming.text.length)
                        .let { end -> incoming.text.take(end).count { it.isDigit() }.coerceAtMost(filtered.length) }
                    fieldValue = TextFieldValue(text = filtered, selection = TextRange(nextCursor))
                    onDigitsChange(filtered)
                }
            },
            label = { Text(text = label, style = MaterialTheme.typography.bodyMedium) },
            placeholder = { Text(text = "0", color = TextSecondary) },
            suffix = {
                Text(
                    text = "₫",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextSecondary,
                )
            },
            textStyle = MaterialTheme.typography.titleLarge.copy(
                fontWeight = FontWeight.Bold,
                color = TextPrimary,
            ),
            visualTransformation = transformation,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            isError = effectiveError != null,
            supportingText = when {
                effectiveError != null -> {
                    { Text(text = effectiveError, color = ExpenseRed, style = MaterialTheme.typography.bodyMedium) }
                }
                calcPreviewText != null -> {
                    {
                        Text(
                            text = calcPreviewText,
                            color = BrandPrimary,
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.testTag("${testTag}_calc_preview"),
                        )
                    }
                }
                else -> null
            },
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = BrandPrimary,
                unfocusedBorderColor = DividerColor,
                focusedContainerColor = CardSurface,
                unfocusedContainerColor = CardSurface,
                errorBorderColor = ExpenseRed,
            ),
            modifier = modifier
                .fillMaxWidth()
                .testTag(testTag),
        )

        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            if (allowCalculator) {
                listOf('+' to "add", '−' to "sub").forEach { (opChar, tagSuffix) ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            val updated = appendCalcOperator(digitsValue, opChar)
                            fieldValue = TextFieldValue(text = updated, selection = TextRange(updated.length))
                            onDigitsChange(updated)
                        },
                        label = {
                            Text(
                                text = opChar.toString(),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = BrandPrimary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = BrandPrimaryContainer,
                            labelColor = BrandPrimary,
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = false,
                            borderColor = BrandPrimary.copy(alpha = 0.4f),
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("${testTag}_op_$tagSuffix"),
                    )
                }
            }
            MoneyChip.entries.forEach { chip ->
                val isClear = chip == MoneyChip.CLEAR
                FilterChip(
                    selected = false,
                    onClick = {
                        val updated = if (allowCalculator) {
                            applyMoneyChipToExpression(digitsValue, chip)
                        } else {
                            applyMoneyChip(digitsValue, chip)
                        }
                        fieldValue = TextFieldValue(text = updated, selection = TextRange(updated.length))
                        onDigitsChange(updated)
                    },
                    label = {
                        Text(
                            text = chip.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                            color = if (isClear) ExpenseRed else TextPrimary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = CardSurface,
                        labelColor = if (isClear) ExpenseRed else TextPrimary,
                    ),
                    border = FilterChipDefaults.filterChipBorder(
                        enabled = true,
                        selected = false,
                        borderColor = if (isClear) ExpenseRed.copy(alpha = 0.5f) else DividerColor,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("${testTag}_chip_${chip.name.lowercase()}"),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelectorField(
    dateIso: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Ngày",
    helperText: String? = null,
) {
    var showPicker by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(CardSurface)
                .border(1.dp, DividerColor, RoundedCornerShape(12.dp))
                .clickable { showPicker = true }
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .testTag("date_picker_field"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = formatDateVn(dateIso),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                color = TextPrimary,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                painter = painterResource(R.drawable.ic_calendar),
                contentDescription = "Chọn ngày",
                tint = BrandPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        if (helperText != null) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodyMedium,
                color = WarningOrange,
            )
        }
    }

    if (showPicker) {
        val currentLocalDate = remember(dateIso) { parseIsoDate(dateIso) }
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = localDateToEpochMillis(currentLocalDate),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = pickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            onDateSelected(dateToIso(epochMillisToLocalDate(selectedMillis)))
                        }
                        showPicker = false
                    },
                    modifier = Modifier.testTag("date_picker_confirm"),
                ) {
                    Text(text = "Chọn", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        ) {
            DatePicker(state = pickerState)
        }
    }
}

@Composable
fun SegmentedChoiceRow(
    options: List<Pair<String, Color>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, (label, accentColor) ->
            val selected = index == selectedIndex
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_$index"),
                shape = RoundedCornerShape(12.dp),
                color = if (selected) accentColor.copy(alpha = 0.12f) else CardSurface,
                onClick = { onSelect(index) },
            ) {
                Box(
                    modifier = Modifier
                        .border(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accentColor else DividerColor,
                            shape = RoundedCornerShape(12.dp),
                        )
                        .padding(vertical = 12.dp, horizontal = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        color = if (selected) accentColor else TextPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun TransactionRow(
    tx: Transaction,
    onClick: (() -> Unit)? = null,
    showDate: Boolean = true,
    verticalPaddingDp: Int = 8,
    modifier: Modifier = Modifier,
) {
    val hideAmounts = LocalHideAmounts.current
    val amountColor = if (hideAmounts) TextPrimary else if (tx.txType.isPositive) IncomeGreen else ExpenseRed
    val clickMod = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    } else Modifier

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(clickMod)
            .heightIn(min = 52.dp)
            .padding(vertical = verticalPaddingDp.dp, horizontal = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tx.category.ifBlank { "Khác" },
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (tx.note.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tx.note,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = displaySigned(tx.signed, hideAmounts),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                color = amountColor,
                maxLines = 1,
                softWrap = false,
            )
            if (showDate) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = formatShortDateVn(tx.date),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
fun LoadingStateView(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(color = BrandPrimary)
    }
}

@Composable
fun ErrorStateView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyLarge,
                color = TextPrimary,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(containerColor = BrandPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("retry_button"),
            ) {
                Text(text = "Thử lại", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun EmptyMessageCard(
    message: String,
    modifier: Modifier = Modifier,
) {
    SectionCard(modifier = modifier) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 20.dp),
        )
    }
}
