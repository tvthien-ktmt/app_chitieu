package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.example.R
import com.example.logic.computeWithdrawOverflow
import com.example.logic.displayMoney
import com.example.logic.displaySigned
import com.example.logic.parseMoney
import com.example.model.BusinessTimelineItem
import com.example.model.CapitalEntry
import com.example.model.CapitalFormRequest
import com.example.model.CapitalType
import com.example.model.Categories
import com.example.model.TxType
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.ExpenseRedSoft
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.IncomeGreenSoft
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import com.example.ui.theme.WarningOrangeSoft

@Composable
fun BusinessTypeBadge(
    label: String,
    textColor: Color,
    containerColor: Color,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(containerColor)
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = textColor,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun BusinessTimelineRow(
    item: BusinessTimelineItem,
    onTransactionClick: (com.example.model.Transaction) -> Unit,
    onCapitalClick: (CapitalEntry) -> Unit,
    onDeleteRequest: (BusinessTimelineItem) -> Unit = {},
) {
    val hideAmounts = LocalHideAmounts.current
    val (badgeLabel, badgeTextColor, badgeBgColor, titleText, amountText, amountColor) = when (item) {
        is BusinessTimelineItem.ProfitLoss -> {
            val tx = item.tx
            val isProfit = tx.txType == TxType.LAI
            val title = tx.note.ifBlank { if (isProfit) "Lời kinh doanh" else "Lỗ kinh doanh" }
            val signedText = displaySigned(tx.signed, hideAmounts)
            val color = when {
                hideAmounts -> TextPrimary
                isProfit -> IncomeGreen
                else -> ExpenseRed
            }
            if (isProfit) {
                RowVisual("Lời", IncomeGreen, IncomeGreenSoft, title, signedText, color)
            } else {
                RowVisual("Lỗ", ExpenseRed, ExpenseRedSoft, title, signedText, color)
            }
        }
        is BusinessTimelineItem.Capital -> {
            val entry = item.entry
            val isAdd = entry.capitalType == CapitalType.VON
            val title = entry.note.ifBlank { if (isAdd) "Thêm vốn" else "Rút vốn" }
            val signedVal = if (isAdd) entry.amount else -entry.amount
            val signedText = displaySigned(signedVal, hideAmounts)
            val color = when {
                hideAmounts -> TextPrimary
                isAdd -> BrandPrimary
                else -> WarningOrange
            }
            if (isAdd) {
                RowVisual("Thêm vốn", BrandPrimary, BrandPrimaryContainer, title, signedText, color)
            } else {
                RowVisual("Rút ra", WarningOrange, WarningOrangeSoft, title, signedText, color)
            }
        }
    }

    val subNote = if (item is BusinessTimelineItem.ProfitLoss &&
        item.tx.revenue != null && item.tx.cost != null
    ) {
        if (hideAmounts) {
            "Tiền bán •••• · Tiền hàng ••••"
        } else {
            "Bán ${displayMoney(item.tx.revenue, false)} · Hàng ${displayMoney(item.tx.cost, false)}"
        }
    } else {
        null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable {
                when (item) {
                    is BusinessTimelineItem.ProfitLoss -> onTransactionClick(item.tx)
                    is BusinessTimelineItem.Capital -> onCapitalClick(item.entry)
                }
            }
            .padding(vertical = 6.dp)
            .testTag("business_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BusinessTypeBadge(
                    label = badgeLabel,
                    textColor = badgeTextColor,
                    containerColor = badgeBgColor,
                )
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
            }
            if (subNote != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = amountText,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
            color = amountColor,
            maxLines = 1,
            softWrap = false,
        )
        IconButton(
            onClick = { onDeleteRequest(item) },
            modifier = Modifier.testTag("business_delete_${item.id}"),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = "Xóa $badgeLabel",
                tint = TextSecondary,
            )
        }
    }
}

private data class RowVisual(
    val badgeLabel: String,
    val badgeTextColor: Color,
    val badgeBgColor: Color,
    val title: String,
    val amountText: String,
    val amountColor: Color,
)

@Composable
fun CapitalEditDialog(
    request: CapitalFormRequest,
    currentBusinessFund: Long?,
    onDismiss: () -> Unit,
    onSave: (
        capId: String,
        isEdit: Boolean,
        type: CapitalType,
        amount: Long,
        note: String,
        dateIso: String,
    ) -> Unit,
    onDelete: (capId: String) -> Unit,
) {
    val hideAmounts = LocalHideAmounts.current
    var typeIndex by rememberSaveable(request.id) {
        mutableIntStateOf(if (request.initialType == CapitalType.VON) 0 else 1)
    }
    var amountDigits by rememberSaveable(request.id) {
        mutableStateOf(if (request.initialAmount > 0L) request.initialAmount.toString() else "")
    }
    var note by rememberSaveable(request.id) { mutableStateOf(request.initialNote) }
    var dateIso by rememberSaveable(request.id) { mutableStateOf(request.initialDate) }
    var amountError by rememberSaveable(request.id) { mutableStateOf<String?>(null) }
    var showDeleteConfirm by rememberSaveable(request.id) { mutableStateOf(false) }
    var hasSubmitted by remember { mutableStateOf(false) }

    val selectedType = if (typeIndex == 0) CapitalType.VON else CapitalType.RUT
    val parsedAmount = parseMoney(amountDigits)

    // Adjust current fund by reversing the original entry's contribution so the preview is exact.
    val baseFundWithoutOriginal = currentBusinessFund?.let { fund ->
        if (!request.isEdit) fund
        else when (request.initialType) {
            CapitalType.VON -> fund - request.initialAmount
            CapitalType.RUT -> fund + request.initialAmount
        }
    }
    val withdrawOverflow = if (selectedType == CapitalType.RUT) {
        computeWithdrawOverflow(baseFundWithoutOriginal, parsedAmount)
    } else {
        null
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = CardSurface,
            title = { Text("Xóa khoản vốn?", color = TextPrimary) },
            text = {
                Text(
                    "Khoản ${request.initialType.label.lowercase()} này sẽ bị xóa khỏi quỹ kinh doanh. Tiền cá nhân không bị ảnh hưởng.",
                    color = TextSecondary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete(request.id)
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("capital_confirm_delete"),
                ) {
                    Text("Xóa", color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Hủy", color = TextSecondary)
                }
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (request.isEdit) "Sửa khoản vốn" else "Ghi khoản vốn",
                color = TextPrimary,
                style = MaterialTheme.typography.titleLarge,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SegmentedChoiceRow(
                    options = listOf("Thêm vốn" to BrandPrimary, "Rút ra" to WarningOrange),
                    selectedIndex = typeIndex,
                    onSelect = { typeIndex = it },
                    testTagPrefix = "capital_edit_type",
                )
                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "capital_edit_amount",
                )
                if (withdrawOverflow != null) {
                    Text(
                        text = if (hideAmounts) {
                            "Cảnh báo: quỹ kinh doanh sẽ âm."
                        } else {
                            "Cảnh báo: quỹ kinh doanh sẽ âm ${displayMoney(-withdrawOverflow, false)}."
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                        color = WarningOrange,
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(Categories.MAX_NOTE_LENGTH) },
                    label = { Text("Ghi chú", style = MaterialTheme.typography.bodyMedium) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = BrandPrimary,
                        unfocusedBorderColor = DividerColor,
                        focusedContainerColor = CardSurface,
                        unfocusedContainerColor = CardSurface,
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("capital_edit_note"),
                )
                DateSelectorField(
                    dateIso = dateIso,
                    onDateSelected = { dateIso = it },
                )
                if (request.isEdit) {
                    TextButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .align(Alignment.Start)
                            .heightIn(min = 48.dp)
                            .testTag("capital_delete_button"),
                    ) {
                        Text("Xóa khoản vốn", color = ExpenseRed, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (hasSubmitted) return@Button
                    if (parsedAmount <= 0L) {
                        amountError = "Nhập số tiền lớn hơn 0"
                        return@Button
                    }
                    hasSubmitted = true
                    onSave(request.id, request.isEdit, selectedType, parsedAmount, note, dateIso)
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandPrimary,
                    contentColor = BrandOnPrimary,
                ),
                modifier = Modifier.heightIn(min = 48.dp).testTag("capital_edit_save"),
            ) {
                Text("Lưu", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Hủy", color = TextSecondary)
            }
        },
    )
}
