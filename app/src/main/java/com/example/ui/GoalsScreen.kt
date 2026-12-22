package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.computeGoalProgress
import com.example.logic.dateToIso
import com.example.logic.displayMoney
import com.example.logic.displayPercent
import com.example.logic.formatDateVn
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.SavingsGoal
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackColor
import java.time.LocalDate

@Composable
fun GoalsScreen(
    goals: List<SavingsGoal>,
    today: LocalDate,
    isLoaded: Boolean,
    isWaitingForNetwork: Boolean,
    errorMessage: String?,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onSaveGoal: (goalId: String?, name: String, target: Long, deadline: String) -> Unit,
    onDeposit: (SavingsGoal, Long) -> Unit,
    onWithdraw: (SavingsGoal, Long) -> Unit,
    onDeleteGoal: (String) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current

    var showFormDialog by rememberSaveable { mutableStateOf(false) }
    var editingGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    var deleteGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    var adjustGoalId by rememberSaveable { mutableStateOf<String?>(null) }
    var adjustIsDeposit by rememberSaveable { mutableStateOf(true) }

    val editingGoal = editingGoalId?.let { id -> goals.firstOrNull { it.id == id } }
    val deleteTarget = deleteGoalId?.let { id -> goals.firstOrNull { it.id == id } }
    val adjustTarget = adjustGoalId?.let { id -> goals.firstOrNull { it.id == id } }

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
                    modifier = Modifier.testTag("goals_back_button"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = "Quay lại",
                        tint = TextPrimary,
                    )
                }
                Text(
                    text = "Tiết kiệm",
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
                    editingGoalId = null
                    showFormDialog = true
                },
                shape = CircleShape,
                containerColor = BrandPrimary,
                contentColor = BrandOnPrimary,
                modifier = Modifier.testTag("goals_add_fab"),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_add),
                    contentDescription = "Thêm mục tiêu tiết kiệm",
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
            when {
                errorMessage != null -> {
                    item(key = "goals_error") {
                        ErrorStateView(message = errorMessage, onRetry = onRetry)
                    }
                }
                !isLoaded -> {
                    item(key = "goals_loading") { LoadingStateView() }
                }
                isWaitingForNetwork -> {
                    item(key = "goals_waiting_network") {
                        ErrorStateView(
                            message = "Đang chờ kết nối mạng…",
                            onRetry = onRetry,
                        )
                    }
                }
                goals.isEmpty() -> {
                    item(key = "goals_empty") {
                        EmptyMessageCard(message = "Chưa có mục tiêu tiết kiệm. Bấm + để thêm.")
                    }
                }
                else -> {
                    items(items = goals, key = { it.id }) { goal ->
                        val progress = computeGoalProgress(goal, today = today)
                        val barColor = if (progress.isCompleted) IncomeGreen else BrandPrimary
                        SectionCard(modifier = Modifier.testTag("goal_card_${goal.id}")) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = goal.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = displayPercent(progress.percent, hideAmounts),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (!hideAmounts && progress.isCompleted) IncomeGreen else BrandPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "${displayMoney(goal.saved, hideAmounts)} / ${displayMoney(goal.target, hideAmounts)}",
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                color = TextPrimary,
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(TrackColor),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(if (hideAmounts) 0f else progress.ratio)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(barColor),
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            when {
                                progress.isCompleted -> {
                                    Text(
                                        text = "Hoàn thành",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = IncomeGreen,
                                    )
                                }
                                progress.isOverdue -> {
                                    Text(
                                        text = "Đã quá hạn (${formatDateVn(goal.deadline)})",
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = ExpenseRed,
                                    )
                                }
                                progress.monthlyNeeded != null -> {
                                    Text(
                                        text = "Hạn ${formatDateVn(goal.deadline)} · mỗi tháng cần để thêm ${displayMoney(progress.monthlyNeeded, hideAmounts)}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary,
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(
                                        onClick = {
                                            adjustGoalId = goal.id
                                            adjustIsDeposit = true
                                        },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("goal_deposit_${goal.id}"),
                                    ) {
                                        Text(text = "Bỏ thêm", color = IncomeGreen, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            adjustGoalId = goal.id
                                            adjustIsDeposit = false
                                        },
                                        enabled = goal.saved > 0L,
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("goal_withdraw_${goal.id}"),
                                    ) {
                                        Text(
                                            text = "Rút ra",
                                            color = if (goal.saved > 0L) ExpenseRed else TextSecondary,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                }
                                Row {
                                    IconButton(
                                        onClick = {
                                            editingGoalId = goal.id
                                            showFormDialog = true
                                        },
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_edit),
                                            contentDescription = "Sửa mục tiêu",
                                            tint = TextSecondary,
                                        )
                                    }
                                    IconButton(onClick = { deleteGoalId = goal.id }) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_delete),
                                            contentDescription = "Xóa mục tiêu",
                                            tint = ExpenseRed,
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

    if (showFormDialog) {
        GoalFormDialog(
            initial = editingGoal,
            onDismiss = { showFormDialog = false },
            onSave = { name, target, deadline ->
                onSaveGoal(editingGoal?.id, name, target, deadline)
                showFormDialog = false
            },
        )
    }

    val pendingAdjust = adjustTarget
    if (pendingAdjust != null) {
        GoalAdjustDialog(
            goal = pendingAdjust,
            isDeposit = adjustIsDeposit,
            hideAmounts = hideAmounts,
            onDismiss = { adjustGoalId = null },
            onConfirm = { amount ->
                if (adjustIsDeposit) onDeposit(pendingAdjust, amount) else onWithdraw(pendingAdjust, amount)
                adjustGoalId = null
            },
        )
    }

    val pendingDelete = deleteTarget
    if (pendingDelete != null) {
        ConfirmDeleteDialog(
            title = "Xóa mục tiêu \"${pendingDelete.name}\"?",
            body = "Xóa mục tiêu không ảnh hưởng đến số dư.",
            onDismiss = { deleteGoalId = null },
            onConfirm = {
                onDeleteGoal(pendingDelete.id)
                deleteGoalId = null
            },
        )
    }
}

@Composable
private fun GoalFormDialog(
    initial: SavingsGoal?,
    onDismiss: () -> Unit,
    onSave: (name: String, target: Long, deadline: String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial?.name.orEmpty()) }
    var nameError by rememberSaveable { mutableStateOf<String?>(null) }
    var targetDigits by rememberSaveable {
        mutableStateOf(if ((initial?.target ?: 0L) > 0L) initial!!.target.toString() else "")
    }
    var targetError by rememberSaveable { mutableStateOf<String?>(null) }
    var deadlineIso by rememberSaveable { mutableStateOf(initial?.deadline.orEmpty()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (initial == null) "Thêm mục tiêu tiết kiệm" else "Sửa mục tiêu tiết kiệm",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it.take(Categories.MAX_GOAL_NAME_LENGTH)
                        nameError = null
                    },
                    label = { Text(text = "Tên mục tiêu") },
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
                    digitsValue = targetDigits,
                    onDigitsChange = {
                        targetDigits = it
                        targetError = null
                    },
                    label = "Cần đạt",
                    errorText = targetError,
                    testTag = "goal_form_target",
                )
                if (deadlineIso.isNotBlank()) {
                    DateSelectorField(
                        dateIso = deadlineIso,
                        onDateSelected = { deadlineIso = it },
                        label = "Hạn mục tiêu",
                    )
                    TextButton(
                        onClick = { deadlineIso = "" },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = "Bỏ hạn mục tiêu", color = TextSecondary)
                    }
                } else {
                    TextButton(
                        onClick = { deadlineIso = dateToIso(LocalDate.now().plusMonths(3)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = "+ Đặt hạn mục tiêu (tùy chọn)", color = BrandPrimary)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Vui lòng nhập tên mục tiêu"
                        return@TextButton
                    }
                    val parsed = parseMoney(targetDigits)
                    if (parsed !in 1..Categories.MAX_AMOUNT) {
                        targetError = "Nhập số tiền lớn hơn 0"
                        return@TextButton
                    }
                    onSave(trimmed, parsed, deadlineIso)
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
private fun GoalAdjustDialog(
    goal: SavingsGoal,
    isDeposit: Boolean,
    hideAmounts: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit,
) {
    var amountDigits by rememberSaveable(goal.id, isDeposit) { mutableStateOf("") }
    var amountError by rememberSaveable(goal.id, isDeposit) { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardSurface,
        title = {
            Text(
                text = if (isDeposit) "Bỏ thêm vào \"${goal.name}\"" else "Rút khỏi \"${goal.name}\"",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Hiện có: ${displayMoney(goal.saved, hideAmounts)}",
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
                    testTag = "goal_adjust_amount",
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val parsed = parseMoney(amountDigits)
                    when {
                        parsed <= 0L -> amountError = "Nhập số tiền lớn hơn 0"
                        !isDeposit && parsed > goal.saved -> amountError = "Không thể rút quá số đã có"
                        isDeposit && goal.saved + parsed > Categories.MAX_AMOUNT -> amountError = "Vượt mức tối đa cho phép"
                        else -> onConfirm(parsed)
                    }
                },
                modifier = Modifier.testTag("goal_adjust_confirm"),
            ) {
                Text(
                    text = if (isDeposit) "Bỏ thêm" else "Rút ra",
                    color = if (isDeposit) IncomeGreen else ExpenseRed,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Hủy", color = TextSecondary)
            }
        },
    )
}
