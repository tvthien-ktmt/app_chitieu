package com.example.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.computeWishlistItemStatus
import com.example.logic.displayMoney
import com.example.logic.parseMoney
import com.example.model.UtilityLimits
import com.example.model.WishlistItem
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import java.time.LocalDate

@Composable
fun WishlistScreen(
    items: List<WishlistItem>,
    spendableBalance: Long?,
    today: LocalDate,
    isLoaded: Boolean,
    isWaitingForNetwork: Boolean,
    errorMessage: String?,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onSaveItem: (wishId: String?, name: String, price: Long, bought: Boolean) -> Unit,
    onDeleteItem: (String) -> Unit,
    onMarkBought: (WishlistItem, recordExpense: Boolean) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current

    var showEditor by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var draftName by rememberSaveable { mutableStateOf("") }
    var draftPriceDigits by rememberSaveable { mutableStateOf("") }
    var draftError by rememberSaveable { mutableStateOf<String?>(null) }

    var deleteTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var buyTargetId by rememberSaveable { mutableStateOf<String?>(null) }
    var recordExpenseChecked by rememberSaveable { mutableStateOf(true) }

    val deleteTarget = deleteTargetId?.let { id -> items.firstOrNull { it.id == id } }
    val buyTarget = buyTargetId?.let { id -> items.firstOrNull { it.id == id } }

    Scaffold(
        containerColor = AppBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingId = null
                    draftName = ""
                    draftPriceDigits = ""
                    draftError = null
                    showEditor = true
                },
                shape = CircleShape,
                containerColor = BrandPrimary,
                contentColor = BrandOnPrimary,
                modifier = Modifier.testTag("wishlist_add_fab"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = "Thêm món muốn mua",
                )
            }
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("wishlist_screen"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("wishlist_back_button")) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Quay lại",
                            tint = TextPrimary,
                        )
                    }
                    Text(
                        text = "Muốn mua",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    HideAmountsButton()
                }
            }

            when {
                errorMessage != null -> item(key = "err") {
                    ErrorStateView(message = errorMessage, onRetry = onRetry)
                }
                !isLoaded || isWaitingForNetwork -> item(key = "loading") {
                    EmptyMessageCard(
                        message = if (isWaitingForNetwork) "Đang chờ kết nối mạng…" else "Đang tải…",
                    )
                }
                items.isEmpty() -> item(key = "empty") {
                    EmptyMessageCard(message = "Chưa có món nào. Bấm + để ghi lại thứ bạn muốn mua và suy nghĩ thêm trước khi chốt.")
                }
                else -> {
                    items(items = items, key = { it.id }) { item ->
                        val status = remember(item, spendableBalance, today) {
                            computeWishlistItemStatus(item, spendableBalance, today)
                        }
                        SectionCard(modifier = Modifier.testTag("wishlist_item_${item.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            textDecoration = if (item.bought) TextDecoration.LineThrough else TextDecoration.None,
                                        ),
                                        color = if (item.bought) TextSecondary else TextPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = displayMoney(item.price, hideAmounts),
                                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                        color = if (item.bought) TextSecondary else TextPrimary,
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (item.bought) "Đã mua" else "Đã chờ ${status.waitedDays} ngày",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                    )
                                    if (!item.bought) {
                                        if (status.shouldThinkMore) {
                                            Text(
                                                text = "Suy nghĩ thêm nhé",
                                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                                color = WarningOrange,
                                            )
                                        }
                                        val affordText = when (status.canAfford) {
                                            null -> "Chưa tính được số dư khả dụng"
                                            true -> "Đủ tiền"
                                            false -> "Còn thiếu ${displayMoney(status.shortfall ?: 0L, hideAmounts)}"
                                        }
                                        val affordColor = when {
                                            status.canAfford == true -> IncomeGreen
                                            status.canAfford == false -> ExpenseRed
                                            else -> TextSecondary
                                        }
                                        Text(
                                            text = affordText,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = affordColor,
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                IconButton(
                                    onClick = {
                                        editingId = item.id
                                        draftName = item.name
                                        draftPriceDigits = item.price.toString()
                                        draftError = null
                                        showEditor = true
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_edit),
                                        contentDescription = "Sửa",
                                        tint = TextSecondary,
                                    )
                                }
                                IconButton(onClick = { deleteTargetId = item.id }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = "Xóa",
                                        tint = ExpenseRed,
                                    )
                                }
                                if (!item.bought) {
                                    TextButton(
                                        onClick = {
                                            recordExpenseChecked = true
                                            buyTargetId = item.id
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                    ) {
                                        Text(
                                            text = "Đã mua",
                                            color = IncomeGreen,
                                            fontWeight = FontWeight.Bold,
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

    if (showEditor) {
        val isEdit = editingId != null
        val editingBought = editingId?.let { id -> items.firstOrNull { it.id == id }?.bought } ?: false
        AlertDialog(
            onDismissRequest = { showEditor = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = if (isEdit) "Sửa món muốn mua" else "Thêm món muốn mua",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = {
                            draftName = it.take(UtilityLimits.MAX_WISHLIST_NAME_LEN)
                            draftError = null
                        },
                        label = { Text("Tên món đồ") },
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
                        digitsValue = draftPriceDigits,
                        onDigitsChange = {
                            draftPriceDigits = it
                            draftError = null
                        },
                        label = "Giá tiền",
                        testTag = "wishlist_price_input",
                    )
                    if (draftError != null) {
                        Text(text = draftError!!, color = ExpenseRed, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = draftName.trim()
                        val price = parseMoney(draftPriceDigits)
                        when {
                            name.isEmpty() -> draftError = "Vui lòng nhập tên món đồ."
                            price <= 0L -> draftError = "Vui lòng nhập giá lớn hơn 0."
                            else -> {
                                val idToSave = editingId
                                showEditor = false
                                onSaveItem(idToSave, name, price, editingBought)
                            }
                        }
                    },
                    modifier = Modifier.testTag("wishlist_save_button"),
                ) {
                    Text(text = "Lưu", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditor = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }

    if (deleteTarget != null) {
        ConfirmDeleteDialog(
            title = "Xóa \"${deleteTarget.name}\"?",
            body = "Món này sẽ bị xóa khỏi danh sách muốn mua.",
            onConfirm = {
                val id = deleteTarget.id
                deleteTargetId = null
                onDeleteItem(id)
            },
            onDismiss = { deleteTargetId = null },
        )
    }

    if (buyTarget != null) {
        AlertDialog(
            onDismissRequest = { buyTargetId = null },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Đã mua \"${buyTarget.name}\"?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Ghi khoản CHI",
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary,
                        )
                        Text(
                            text = displayMoney(buyTarget.price, hideAmounts),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    Switch(
                        checked = recordExpenseChecked,
                        onCheckedChange = { recordExpenseChecked = it },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = buyTarget
                        val shouldRecord = recordExpenseChecked
                        buyTargetId = null
                        onMarkBought(target, shouldRecord)
                    },
                    modifier = Modifier.testTag("wishlist_confirm_bought_button"),
                ) {
                    Text(text = "Xác nhận", color = IncomeGreen, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { buyTargetId = null }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }
}
