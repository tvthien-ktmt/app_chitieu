package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.TxType
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun ConfirmDeleteDialog(
    title: String,
    body: String? = null,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(text = title, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        },
        text = if (body != null) {
            { Text(text = body, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) }
        } else null,
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(text = "Xóa", color = ExpenseRed, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TemplateFormDialog(
    initial: QuickTemplate?,
    onDismiss: () -> Unit,
    onSave: (name: String, type: TxType, amount: Long, category: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var nameError by rememberSaveable { mutableStateOf<String?>(null) }
    var typeIndex by rememberSaveable {
        mutableIntStateOf(if (initial?.txType == TxType.THU) 1 else 0)
    }
    var amountDigits by rememberSaveable {
        mutableStateOf(if ((initial?.amount ?: 0L) > 0L) initial!!.amount.toString() else "")
    }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    val activeType = if (typeIndex == 1) TxType.THU else TxType.CHI
    val categories = if (activeType == TxType.THU) Categories.THU else Categories.CHI
    var selectedCategory by rememberSaveable {
        mutableStateOf(initial?.category?.takeIf { it.isNotBlank() } ?: categories.first())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (initial == null) "Thêm mẫu ghi nhanh" else "Sửa mẫu ghi nhanh",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoiceRow(
                    options = listOf("Chi" to ExpenseRed, "Thu" to IncomeGreen),
                    selectedIndex = typeIndex,
                    onSelect = { idx ->
                        typeIndex = idx
                        val next = if (idx == 1) Categories.THU else Categories.CHI
                        if (selectedCategory !in next) selectedCategory = next.first()
                    },
                    testTagPrefix = "tpl_type",
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(Categories.MAX_TEMPLATE_NAME_LENGTH)
                        nameError = null
                    },
                    label = { Text(text = "Tên mẫu") },
                    isError = nameError != null,
                    supportingText = {
                        if (nameError != null) Text(text = nameError!!, color = ExpenseRed)
                        else Text(text = "${name.trim().length}/${Categories.MAX_TEMPLATE_NAME_LENGTH}", color = TextSecondary)
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "tpl_amount_input",
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    categories.forEach { cat ->
                        val selected = cat == selectedCategory
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = { Text(text = cat, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPrimaryContainer,
                                selectedLabelColor = BrandPrimary,
                                containerColor = CardSurface,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Vui lòng nhập tên mẫu"
                        return@TextButton
                    }
                    val parsed = parseMoney(amountDigits)
                    if (parsed <= 0L) {
                        amountError = "Nhập số tiền lớn hơn 0"
                        return@TextButton
                    }
                    onSave(trimmed, activeType, parsed, selectedCategory)
                },
            ) {
                Text(text = "Lưu", color = BrandPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecurringFormDialog(
    initial: RecurringItem?,
    onDismiss: () -> Unit,
    onSave: (name: String, type: TxType, amount: Long, category: String, dayOfMonth: Int) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var nameError by rememberSaveable { mutableStateOf<String?>(null) }
    var typeIndex by rememberSaveable {
        mutableIntStateOf(if (initial?.txType == TxType.THU) 1 else 0)
    }
    var amountDigits by rememberSaveable {
        mutableStateOf(if ((initial?.amount ?: 0L) > 0L) initial!!.amount.toString() else "")
    }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var dayText by rememberSaveable { mutableStateOf((initial?.dayOfMonth ?: 1).toString()) }
    var dayError by rememberSaveable { mutableStateOf<String?>(null) }
    val activeType = if (typeIndex == 1) TxType.THU else TxType.CHI
    val categories = if (activeType == TxType.THU) Categories.THU else Categories.CHI
    var selectedCategory by rememberSaveable {
        mutableStateOf(initial?.category?.takeIf { it.isNotBlank() } ?: categories.first())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (initial == null) "Thêm khoản cố định" else "Sửa khoản cố định",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoiceRow(
                    options = listOf("Chi" to ExpenseRed, "Thu" to IncomeGreen),
                    selectedIndex = typeIndex,
                    onSelect = { idx ->
                        typeIndex = idx
                        val next = if (idx == 1) Categories.THU else Categories.CHI
                        if (selectedCategory !in next) selectedCategory = next.first()
                    },
                    testTagPrefix = "rec_type",
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(Categories.MAX_RECURRING_NAME_LENGTH)
                        nameError = null
                    },
                    label = { Text(text = "Tên khoản") },
                    isError = nameError != null,
                    supportingText = if (nameError != null) {
                        { Text(text = nameError!!, color = ExpenseRed) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "rec_amount_input",
                )
                OutlinedTextField(
                    value = dayText,
                    onValueChange = {
                        dayText = it.filter { ch -> ch.isDigit() }.take(2)
                        dayError = null
                    },
                    label = { Text(text = "Ngày hằng tháng (1–31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = dayError != null,
                    supportingText = if (dayError != null) {
                        { Text(text = dayError!!, color = ExpenseRed) }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    categories.forEach { cat ->
                        val selected = cat == selectedCategory
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = { Text(text = cat, maxLines = 1, softWrap = false) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = BrandPrimaryContainer,
                                selectedLabelColor = BrandPrimary,
                                containerColor = CardSurface,
                            ),
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Vui lòng nhập tên"
                        return@TextButton
                    }
                    val parsed = parseMoney(amountDigits)
                    if (parsed <= 0L) {
                        amountError = "Nhập số tiền lớn hơn 0"
                        return@TextButton
                    }
                    val day = dayText.toIntOrNull()
                    if (day == null || day !in 1..31) {
                        dayError = "Chọn ngày từ 1 đến 31"
                        return@TextButton
                    }
                    onSave(trimmed, activeType, parsed, selectedCategory, day)
                },
            ) {
                Text(text = "Lưu", color = BrandPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}

@Composable
fun ConfirmRecurringDialog(
    item: RecurringItem,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var amountDigits by rememberSaveable(item.id) { mutableStateOf(item.amount.toString()) }
    var amountError by rememberSaveable(item.id) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(text = "Ghi \"${item.name}\"", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Bạn có thể chỉnh số tiền trước khi ghi vào hôm nay.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "confirm_rec_amount_input",
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = parseMoney(amountDigits)
                    if (parsed <= 0L) {
                        amountError = "Nhập số tiền lớn hơn 0"
                        return@TextButton
                    }
                    onConfirm(parsed)
                },
            ) {
                Text(text = "Ghi", color = BrandPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReminderTimePickerDialog(
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit,
) {
    val state = rememberTimePickerState(
        initialHour = initialHour.coerceIn(0, 23),
        initialMinute = initialMinute.coerceIn(0, 59),
        is24Hour = true,
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(text = "Chọn giờ nhắc", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        },
        text = {
            TimePicker(state = state)
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text(text = "Chọn", color = BrandPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}
