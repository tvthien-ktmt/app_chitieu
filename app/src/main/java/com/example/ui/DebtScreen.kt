package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.dateToIso
import com.example.logic.displayMoney
import com.example.logic.formatDateVn
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.ui.theme.AppBackground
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
fun DebtScreen(
    debts: List<DebtItem>,
    isLoaded: Boolean,
    isWaitingForNetwork: Boolean,
    errorMessage: String?,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onCheckDebtHasTransaction: (String, (Boolean) -> Unit) -> Unit,
    onSaveDebt: (
        debtId: String?,
        direction: DebtDirection,
        person: String,
        amount: Long,
        note: String,
        dateIso: String,
        paid: Boolean,
        paidDate: String?,
    ) -> Unit,
    onDeleteDebt: (String, Boolean) -> Unit,
    onMarkPaid: (DebtItem, Boolean) -> Unit,
    onUnmarkPaid: (DebtItem) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current

    var tabIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = THEY_OWE, 1 = I_OWE
    var showPaidExpanded by rememberSaveable { mutableStateOf(false) }
    var editingDebtId by rememberSaveable { mutableStateOf<String?>(null) }
    var showFormDialog by rememberSaveable { mutableStateOf(false) }
    var markPaidDebtId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteDebtId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteDebtHasLinkedTx by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val editingDebt = editingDebtId?.let { id -> debts.firstOrNull { it.id == id } }
    val markPaidTarget = markPaidDebtId?.let { id -> debts.firstOrNull { it.id == id } }
    val deleteTarget = deleteDebtId?.let { id -> debts.firstOrNull { it.id == id } }

    fun requestDeleteDebt(debt: DebtItem) {
        if (debt.paid) {
            deleteDebtId = debt.id
            deleteDebtHasLinkedTx = null
            onCheckDebtHasTransaction(debt.id) { hasTx ->
                if (deleteDebtId == debt.id) {
                    deleteDebtHasLinkedTx = hasTx
                }
            }
        } else {
            deleteDebtId = debt.id
            deleteDebtHasLinkedTx = false
        }
    }

    val activeDirection = if (tabIndex == 0) DebtDirection.THEY_OWE else DebtDirection.I_OWE
    val filtered = debts.filter { it.debtDirection == activeDirection }
    val unpaid = filtered.filter { !it.paid }
    val paid = filtered.filter { it.paid }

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
                    modifier = Modifier.testTag("debt_back_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Quay lại",
                        tint = TextPrimary,
                    )
                }
                Text(
                    text = "Sổ nợ",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                HideAmountsButton()
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingDebtId = null
                    showFormDialog = true
                },
                shape = CircleShape,
                containerColor = BrandPrimary,
                contentColor = BrandOnPrimary,
                modifier = Modifier.testTag("debt_add_fab"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = "Thêm khoản nợ",
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "debt_tabs") {
                SegmentedChoiceRow(
                    options = listOf(
                        "Người ta nợ tôi" to IncomeGreen,
                        "Tôi nợ" to ExpenseRed,
                    ),
                    selectedIndex = tabIndex,
                    onSelect = { tabIndex = it },
                    testTagPrefix = "debt_tab",
                )
            }

            when {
                errorMessage != null -> {
                    item(key = "debt_error") {
                        ErrorStateView(message = errorMessage, onRetry = onRetry)
                    }
                }
                !isLoaded -> {
                    item(key = "debt_loading") { LoadingStateView() }
                }
                isWaitingForNetwork -> {
                    item(key = "debt_waiting_network") {
                        ErrorStateView(
                            message = "Đang chờ kết nối mạng…",
                            onRetry = onRetry,
                        )
                    }
                }
                else -> {
                    if (unpaid.isEmpty()) {
                        item(key = "debt_empty_unpaid") {
                            EmptyMessageCard(message = "Chưa có khoản nợ chưa trả.")
                        }
                    } else {
                        items(items = unpaid, key = { it.id }) { debt ->
                            DebtRowCard(
                                debt = debt,
                                onEdit = {
                                    editingDebtId = debt.id
                                    showFormDialog = true
                                },
                                onDelete = { requestDeleteDebt(debt) },
                                onTogglePaid = { markPaidDebtId = debt.id },
                            )
                        }
                    }

                    if (paid.isNotEmpty()) {
                        item(key = "paid_toggle") {
                            SectionCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .clickable { showPaidExpanded = !showPaidExpanded },
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "Đã trả (${paid.size})",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextSecondary,
                                    )
                                    Icon(
                                        painter = painterResource(
                                            if (showPaidExpanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down
                                        ),
                                        contentDescription = if (showPaidExpanded) "Thu gọn" else "Mở rộng",
                                        tint = TextSecondary,
                                    )
                                }
                                AnimatedVisibility(visible = showPaidExpanded) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        paid.forEach { debt ->
                                            DebtRowCard(
                                                debt = debt,
                                                onEdit = {
                                                    editingDebtId = debt.id
                                                    showFormDialog = true
                                                },
                                                onDelete = { requestDeleteDebt(debt) },
                                                onTogglePaid = { onUnmarkPaid(debt) },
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

    if (showFormDialog) {
        DebtFormDialog(
            initial = editingDebt,
            defaultDirection = activeDirection,
            onDismiss = { showFormDialog = false },
            onSave = { direction, person, amount, note, dateIso ->
                onSaveDebt(
                    editingDebt?.id,
                    direction,
                    person,
                    amount,
                    note,
                    dateIso,
                    editingDebt?.paid == true,
                    editingDebt?.paidDate,
                )
                showFormDialog = false
            },
        )
    }

    val pendingMarkPaid = markPaidTarget
    if (pendingMarkPaid != null) {
        var recordTx by rememberSaveable(pendingMarkPaid.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { markPaidDebtId = null },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Đánh dấu đã trả?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "${pendingMarkPaid.person} · ${displayMoney(pendingMarkPaid.amount, hideAmounts)}",
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = TextPrimary,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { recordTx = !recordTx },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Ghi vào thu/chi",
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f),
                        )
                        Switch(
                            checked = recordTx,
                            onCheckedChange = { recordTx = it },
                            modifier = Modifier.testTag("debt_record_tx_switch"),
                        )
                    }
                    if (recordTx) {
                        val effectText = if (pendingMarkPaid.debtDirection == DebtDirection.THEY_OWE) {
                            "Sẽ ghi thêm một khoản THU vào hôm nay."
                        } else {
                            "Sẽ ghi thêm một khoản CHI vào hôm nay."
                        }
                        Text(
                            text = effectText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onMarkPaid(pendingMarkPaid, recordTx)
                        markPaidDebtId = null
                    },
                    modifier = Modifier.testTag("debt_confirm_paid_button"),
                ) {
                    Text(text = "Xác nhận", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { markPaidDebtId = null }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }

    val pendingDelete = deleteTarget
    if (pendingDelete != null) {
        when (deleteDebtHasLinkedTx) {
            true -> AlertDialog(
                onDismissRequest = {
                    deleteDebtId = null
                    deleteDebtHasLinkedTx = null
                },
                containerColor = CardSurface,
                title = {
                    Text(
                        text = "Xóa luôn giao dịch thu/chi liên quan?",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                    )
                },
                text = {
                    Text(
                        text = "${pendingDelete.person} · ${displayMoney(pendingDelete.amount, hideAmounts)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            onDeleteDebt(pendingDelete.id, true)
                            deleteDebtId = null
                            deleteDebtHasLinkedTx = null
                        },
                        modifier = Modifier.testTag("debt_delete_both_button"),
                    ) {
                        Text(text = "Xóa cả hai", color = ExpenseRed, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = {
                            onDeleteDebt(pendingDelete.id, false)
                            deleteDebtId = null
                            deleteDebtHasLinkedTx = null
                        },
                        modifier = Modifier.testTag("debt_delete_only_button"),
                    ) {
                        Text(text = "Chỉ xóa khoản nợ", color = TextPrimary)
                    }
                },
            )
            false -> ConfirmDeleteDialog(
                title = "Xóa khoản nợ này?",
                onDismiss = {
                    deleteDebtId = null
                    deleteDebtHasLinkedTx = null
                },
                onConfirm = {
                    onDeleteDebt(pendingDelete.id, false)
                    deleteDebtId = null
                    deleteDebtHasLinkedTx = null
                },
            )
            null -> Unit
        }
    }
}

@Composable
private fun DebtRowCard(
    debt: DebtItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onTogglePaid: () -> Unit,
) {
    val hideAmounts = LocalHideAmounts.current
    val accentColor = if (debt.debtDirection == DebtDirection.THEY_OWE) IncomeGreen else ExpenseRed
    SectionCard(modifier = Modifier.testTag("debt_row_${debt.id}")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = debt.person,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val meta = buildString {
                    append(formatDateVn(debt.date))
                    if (debt.paid && !debt.paidDate.isNullOrBlank()) {
                        append(" · Đã trả ${formatDateVn(debt.paidDate)}")
                    }
                }
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                if (debt.note.isNotBlank()) {
                    Text(
                        text = debt.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = displayMoney(debt.amount, hideAmounts),
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                color = if (debt.paid) TextSecondary else if (hideAmounts) TextPrimary else accentColor,
                maxLines = 1,
                softWrap = false,
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(
                onClick = onTogglePaid,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    text = if (debt.paid) "Bỏ đánh dấu" else "Đã trả",
                    color = if (debt.paid) TextSecondary else BrandPrimary,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                )
            }
            IconButton(onClick = onEdit) {
                Icon(
                    painter = painterResource(R.drawable.ic_edit),
                    contentDescription = "Sửa",
                    tint = TextSecondary,
                )
            }
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_delete),
                    contentDescription = "Xóa",
                    tint = ExpenseRed,
                )
            }
        }
    }
}

@Composable
private fun DebtFormDialog(
    initial: DebtItem?,
    defaultDirection: DebtDirection,
    onDismiss: () -> Unit,
    onSave: (DebtDirection, String, Long, String, String) -> Unit,
) {
    var dirIndex by rememberSaveable {
        mutableIntStateOf(
            if ((initial?.debtDirection ?: defaultDirection) == DebtDirection.THEY_OWE) 0 else 1
        )
    }
    var person by rememberSaveable { mutableStateOf(initial?.person.orEmpty()) }
    var personError by rememberSaveable { mutableStateOf<String?>(null) }
    var amountDigits by rememberSaveable {
        mutableStateOf(if ((initial?.amount ?: 0L) > 0L) initial!!.amount.toString() else "")
    }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf(initial?.note.orEmpty()) }
    var dateIso by rememberSaveable { mutableStateOf(initial?.date ?: dateToIso(LocalDate.now())) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (initial == null) "Thêm khoản nợ" else "Sửa khoản nợ",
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
                    options = listOf("Họ nợ tôi" to IncomeGreen, "Tôi nợ" to ExpenseRed),
                    selectedIndex = dirIndex,
                    onSelect = { dirIndex = it },
                    testTagPrefix = "debt_form_dir",
                )
                OutlinedTextField(
                    value = person,
                    onValueChange = {
                        person = it.take(Categories.MAX_DEBT_PERSON_LENGTH)
                        personError = null
                    },
                    label = { Text(text = "Tên người") },
                    isError = personError != null,
                    supportingText = if (personError != null) {
                        { Text(text = personError!!, color = ExpenseRed) }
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
                    testTag = "debt_form_amount",
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(Categories.MAX_NOTE_LENGTH) },
                    label = { Text(text = "Ghi chú") },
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
                DateSelectorField(
                    dateIso = dateIso,
                    onDateSelected = { dateIso = it },
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = person.trim()
                    if (trimmed.isEmpty()) {
                        personError = "Vui lòng nhập tên"
                        return@TextButton
                    }
                    val parsed = parseMoney(amountDigits)
                    if (parsed <= 0L) {
                        amountError = "Nhập số tiền lớn hơn 0"
                        return@TextButton
                    }
                    val direction = if (dirIndex == 0) DebtDirection.THEY_OWE else DebtDirection.I_OWE
                    onSave(direction, trimmed, parsed, note, dateIso)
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
