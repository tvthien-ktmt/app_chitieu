package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.computeRevenueCostOutcome
import com.example.logic.formatMoney
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.RevenueCostOutcome
import com.example.model.TransactionFormRequest
import com.example.model.TxType
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import kotlinx.coroutines.delay
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransactionFormScreen(
    request: TransactionFormRequest,
    selectedMonth: YearMonth,
    onClose: () -> Unit,
    onSave: (
        txId: String,
        isEdit: Boolean,
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        dateIso: String,
        revenue: Long?,
        cost: Long?,
    ) -> Unit,
    onDelete: (txId: String) -> Unit,
) {
    BackHandler(onBack = onClose)

    val isBusinessEdit = request.isEdit && request.initialType.isBusiness
    val hasInitialRevCost = request.initialRevenue != null && request.initialCost != null
    val amountFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Business mode: 0 = "Doanh thu - Vốn", 1 = "Nhập thẳng lời/lỗ"
    var bizModeIndex by rememberSaveable(request.txId) {
        mutableIntStateOf(if (hasInitialRevCost) 0 else 1)
    }
    var revenueDigits by rememberSaveable(request.txId) {
        mutableStateOf(request.initialRevenue?.toString().orEmpty())
    }
    var costDigits by rememberSaveable(request.txId) {
        mutableStateOf(request.initialCost?.toString().orEmpty())
    }
    var bizError by rememberSaveable(request.txId) {
        mutableStateOf<String?>(null)
    }

    var typeIndex by rememberSaveable(request.txId) {
        mutableIntStateOf(
            if (isBusinessEdit) {
                if (request.initialType == TxType.LAI) 0 else 1
            } else {
                if (request.initialType == TxType.THU) 1 else 0
            }
        )
    }
    var amountDigits by rememberSaveable(request.txId) {
        mutableStateOf(if (request.initialAmount > 0L) request.initialAmount.toString() else "")
    }
    var amountError by rememberSaveable(request.txId) {
        mutableStateOf<String?>(null)
    }
    var selectedCategory by rememberSaveable(request.txId) {
        mutableStateOf(
            when {
                isBusinessEdit -> Categories.BUSINESS
                request.initialCategory.isNotBlank() -> request.initialCategory
                request.initialType == TxType.THU -> Categories.THU.first()
                else -> Categories.CHI.first()
            }
        )
    }
    var note by rememberSaveable(request.txId) {
        mutableStateOf(request.initialNote)
    }
    var dateIso by rememberSaveable(request.txId) {
        mutableStateOf(request.initialDate)
    }
    var showDeleteDialog by rememberSaveable(request.txId) {
        mutableStateOf(false)
    }
    var hasSubmitted by rememberSaveable(request.txId) {
        mutableStateOf(false)
    }

    LaunchedEffect(request.txId, request.isEdit) {
        if (!request.isEdit) {
            delay(150L)
            runCatching {
                amountFocusRequester.requestFocus()
                keyboardController?.show()
            }
        }
    }

    val activeType = if (isBusinessEdit) {
        if (typeIndex == 0) TxType.LAI else TxType.LO
    } else {
        if (typeIndex == 0) TxType.CHI else TxType.THU
    }

    val categories = if (activeType == TxType.THU) Categories.THU else Categories.CHI
    val isViewingOtherMonth = !request.isEdit && selectedMonth != YearMonth.now()
    val otherMonthHint = if (isViewingOtherMonth) {
        "Đang xem tháng ${selectedMonth.monthValue.toString().padStart(2, '0')}/${selectedMonth.year} — hãy kiểm tra lại ngày."
    } else {
        null
    }

    val parsedRev = parseMoney(revenueDigits)
    val parsedCost = parseMoney(costDigits)
    val revCostOutcome = computeRevenueCostOutcome(parsedRev, parsedCost)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppBackground)
            .safeDrawingPadding()
            .imePadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier.testTag("form_back_button"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_back),
                    contentDescription = "Quay lại",
                    tint = TextPrimary,
                )
            }
            Text(
                text = if (request.isEdit) "Sửa giao dịch" else "Thêm giao dịch",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (isBusinessEdit) {
                SegmentedChoiceRow(
                    options = listOf("Doanh thu - Vốn" to BrandPrimary, "Nhập thẳng lời/lỗ" to BrandPrimary),
                    selectedIndex = bizModeIndex,
                    onSelect = {
                        bizModeIndex = it
                        bizError = null
                        amountError = null
                    },
                    testTagPrefix = "form_biz_mode",
                )

                if (bizModeIndex == 0) {
                    MoneyTextField(
                        digitsValue = revenueDigits,
                        onDigitsChange = {
                            revenueDigits = it
                            bizError = null
                        },
                        label = "Doanh thu",
                        testTag = "form_revenue_input",
                    )
                    MoneyTextField(
                        digitsValue = costDigits,
                        onDigitsChange = {
                            costDigits = it
                            bizError = null
                        },
                        label = "Vốn",
                        testTag = "form_cost_input",
                    )
                    when (revCostOutcome) {
                        is RevenueCostOutcome.Profit -> Text(
                            text = "Lời ${formatMoney(revCostOutcome.amount)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = IncomeGreen,
                        )
                        is RevenueCostOutcome.Loss -> Text(
                            text = "Lỗ ${formatMoney(revCostOutcome.amount)}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = ExpenseRed,
                        )
                        RevenueCostOutcome.BreakEven -> Text(
                            text = "Hòa vốn, không có gì để ghi",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = WarningOrange,
                        )
                        RevenueCostOutcome.BothZero -> Unit
                    }
                    if (bizError != null) {
                        Text(
                            text = bizError!!,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ExpenseRed,
                        )
                    }
                } else {
                    SegmentedChoiceRow(
                        options = listOf("Lời" to IncomeGreen, "Lỗ" to ExpenseRed),
                        selectedIndex = typeIndex,
                        onSelect = { typeIndex = it },
                        testTagPrefix = "form_type",
                    )
                    MoneyTextField(
                        digitsValue = amountDigits,
                        onDigitsChange = {
                            amountDigits = it
                            amountError = null
                        },
                        label = "Số tiền",
                        errorText = amountError,
                        testTag = "form_amount_input",
                    )
                }
            } else {
                SegmentedChoiceRow(
                    options = listOf("Chi" to ExpenseRed, "Thu" to IncomeGreen),
                    selectedIndex = typeIndex,
                    onSelect = { newIndex ->
                        typeIndex = newIndex
                        val nextCats = if (newIndex == 1) Categories.THU else Categories.CHI
                        if (selectedCategory !in nextCats) {
                            selectedCategory = nextCats.first()
                        }
                    },
                    testTagPrefix = "form_type",
                )

                MoneyTextField(
                    digitsValue = amountDigits,
                    onDigitsChange = {
                        amountDigits = it
                        amountError = null
                    },
                    label = "Số tiền",
                    errorText = amountError,
                    testTag = "form_amount_input",
                    modifier = Modifier.focusRequester(amountFocusRequester),
                )

                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "Danh mục",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        categories.forEach { cat ->
                            val selected = cat == selectedCategory
                            FilterChip(
                                selected = selected,
                                onClick = { selectedCategory = cat },
                                label = {
                                    Text(
                                        text = cat,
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
                                    .testTag("form_category_$cat"),
                            )
                        }
                    }
                }
            }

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
                    .testTag("form_note_input"),
            )

            DateSelectorField(
                dateIso = dateIso,
                onDateSelected = { dateIso = it },
                helperText = otherMonthHint,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    if (hasSubmitted) return@Button
                    if (isBusinessEdit && bizModeIndex == 0) {
                        when (revCostOutcome) {
                            RevenueCostOutcome.BothZero -> {
                                bizError = "Nhập doanh thu hoặc vốn lớn hơn 0"
                                return@Button
                            }
                            RevenueCostOutcome.BreakEven -> {
                                bizError = "Hòa vốn, không có gì để ghi"
                                return@Button
                            }
                            is RevenueCostOutcome.Profit -> {
                                hasSubmitted = true
                                onSave(
                                    request.txId,
                                    request.isEdit,
                                    TxType.LAI,
                                    revCostOutcome.amount,
                                    Categories.BUSINESS,
                                    note,
                                    dateIso,
                                    revCostOutcome.revenue,
                                    revCostOutcome.cost,
                                )
                            }
                            is RevenueCostOutcome.Loss -> {
                                hasSubmitted = true
                                onSave(
                                    request.txId,
                                    request.isEdit,
                                    TxType.LO,
                                    revCostOutcome.amount,
                                    Categories.BUSINESS,
                                    note,
                                    dateIso,
                                    revCostOutcome.revenue,
                                    revCostOutcome.cost,
                                )
                            }
                        }
                    } else {
                        val amount = parseMoney(amountDigits)
                        if (amount <= 0L) {
                            amountError = "Nhập số tiền lớn hơn 0"
                            return@Button
                        }
                        hasSubmitted = true
                        val finalCategory = if (isBusinessEdit) Categories.BUSINESS else selectedCategory
                        onSave(
                            request.txId,
                            request.isEdit,
                            activeType,
                            amount,
                            finalCategory,
                            note,
                            dateIso,
                            null,
                            null,
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = BrandPrimary,
                    contentColor = BrandOnPrimary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("form_save_button"),
            ) {
                Text(
                    text = "LƯU",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                )
            }

            if (request.isEdit) {
                OutlinedButton(
                    onClick = { showDeleteDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseRed),
                    border = BorderStroke(1.dp, ExpenseRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("form_delete_button"),
                ) {
                    Text(
                        text = "Xóa",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Xóa giao dịch này?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDelete(request.txId)
                    },
                    modifier = Modifier.testTag("confirm_delete_button"),
                ) {
                    Text(
                        text = "Xóa",
                        color = ExpenseRed,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text(
                        text = "Hủy",
                        color = TextSecondary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            },
        )
    }
}
