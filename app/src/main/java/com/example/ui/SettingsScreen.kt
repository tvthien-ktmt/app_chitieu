package com.example.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.MainUiState
import com.example.ProfileState
import com.example.R
import com.example.logic.VndVisualTransformation
import com.example.logic.displayMoney
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.TxType
import com.example.reminder.ReminderManager
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.YearMonth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    email: String?,
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onSaveLimit: (YearMonth, Long?) -> Unit,
    onSaveProfileName: (String) -> Unit,
    onRetryProfile: () -> Unit,
    onSaveTemplate: (tplId: String?, name: String, type: TxType, amount: Long, category: String) -> Unit,
    onDeleteTemplate: (String) -> Unit,
    onSaveRecurring: (
        recId: String?,
        name: String,
        type: TxType,
        amount: Long,
        category: String,
        dayOfMonth: Int,
        lastDoneMonth: String,
    ) -> Unit,
    onDeleteRecurring: (String) -> Unit,
    onSaveCategoryLimits: (Map<String, Long>) -> Unit,
    onRetryCategoryLimits: () -> Unit,
    onAddCategory: (TxType, String) -> Unit,
    onRenameCategory: (TxType, String, String) -> Unit,
    onSetCategoryHidden: (String, Boolean) -> Unit,
    onDismissRenameError: () -> Unit,
    onSavePaydayDay: (Int?) -> Unit,
    onSaveStreakCategories: (List<String>) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val hideAmounts = LocalHideAmounts.current
    val themeMode = LocalThemeMode.current
    val setThemeMode = LocalSetThemeMode.current
    val listState = rememberLazyListState()
    var limitDigits by rememberSaveable(state.selectedMonth.toString(), state.monthlyLimit) {
        mutableStateOf(state.monthlyLimit?.toString().orEmpty())
    }
    val amountTransform = remember { VndVisualTransformation() }
    var showEditNameDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var editingName by rememberSaveable { mutableStateOf("") }
    var editingNameError by rememberSaveable { mutableStateOf<String?>(null) }

    // Template dialogs
    var showTemplateDialog by rememberSaveable { mutableStateOf(false) }
    var editingTemplate by remember { mutableStateOf<QuickTemplate?>(null) }
    var deleteTemplateTarget by remember { mutableStateOf<QuickTemplate?>(null) }

    // Recurring dialogs
    var showRecurringDialog by rememberSaveable { mutableStateOf(false) }
    var editingRecurring by remember { mutableStateOf<RecurringItem?>(null) }
    var deleteRecurringTarget by remember { mutableStateOf<RecurringItem?>(null) }

    // Reminder state (Prompt 9)
    val initialReminder = remember { ReminderManager.readSettings(context) }
    var reminderEnabled by remember { mutableStateOf(initialReminder.enabled) }
    var reminderHour by remember { mutableIntStateOf(initialReminder.hour) }
    var reminderMinute by remember { mutableIntStateOf(initialReminder.minute) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var notificationDeniedNote by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            notificationDeniedNote = false
            reminderEnabled = true
            ReminderManager.setEnabled(context, true, reminderHour, reminderMinute)
        } else {
            notificationDeniedNote = true
            reminderEnabled = false
            ReminderManager.setEnabled(context, false, reminderHour, reminderMinute)
        }
    }

    val customName = (state.profileState as? ProfileState.Ready)?.name

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Cài đặt",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
                HideAmountsButton()
            }
        }

        item(key = "account_card") {
            SectionCard {
                Text(
                    text = "Tài khoản",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when (state.profileState) {
                                is ProfileState.Ready -> state.profileState.name
                                ProfileState.Loading -> "Đang tải…"
                                ProfileState.NeedsName,
                                ProfileState.Error -> "Chưa đặt tên"
                            },
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = TextPrimary,
                            modifier = Modifier.testTag("settings_user_name"),
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = email.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.testTag("settings_user_email"),
                        )
                    }
                    TextButton(
                        onClick = {
                            editingName = customName.orEmpty()
                            editingNameError = null
                            showEditNameDialog = true
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("settings_edit_name_button"),
                    ) {
                        Text(
                            text = "Sửa tên",
                            color = BrandPrimary,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                }
                if (state.profileState == ProfileState.Error) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Không tải được tên hiển thị.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(
                            onClick = onRetryProfile,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_retry_profile_button"),
                        ) {
                            Text(
                                text = "Thử lại",
                                color = BrandPrimary,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { showSignOutDialog = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseRed),
                    border = BorderStroke(1.dp, ExpenseRed),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("sign_out_button"),
                ) {
                    Text(
                        text = "Đăng xuất",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    )
                }
            }
        }

        // #10 Theme Mode Card
        item(key = "theme_card") {
            SectionCard(modifier = Modifier.testTag("settings_theme_card")) {
                Text(
                    text = "Giao diện",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                val modes = ThemeMode.entries
                val selectedIdx = modes.indexOf(themeMode).coerceAtLeast(0)
                SegmentedChoiceRow(
                    options = modes.map { it.label to BrandPrimary },
                    selectedIndex = selectedIdx,
                    onSelect = { idx -> setThemeMode(modes[idx]) },
                    testTagPrefix = "theme_mode",
                )
            }
        }

        // #5 Payday Countdown Setting
        item(key = "payday_card") {
            var paydayInput by rememberSaveable(state.paydayDay) {
                mutableStateOf(state.paydayDay?.toString().orEmpty())
            }
            var paydayError by rememberSaveable { mutableStateOf<String?>(null) }
            SectionCard(modifier = Modifier.testTag("settings_payday_card")) {
                Text(
                    text = "Ngày nhận lương",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Nhập ngày từ 1–31 (để trống để tắt đếm ngược trên Tổng quan). Tháng ngắn tự lùi về ngày cuối tháng.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = paydayInput,
                    onValueChange = { incoming ->
                        paydayInput = incoming.filter { it.isDigit() }.take(2)
                        paydayError = null
                    },
                    label = { Text("Ngày (1–31)") },
                    placeholder = { Text("Tắt", color = TextSecondary) },
                    isError = paydayError != null,
                    supportingText = if (paydayError != null) {
                        { Text(paydayError!!, color = ExpenseRed) }
                    } else null,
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
                        .fillMaxWidth()
                        .testTag("payday_day_input"),
                )
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        val trimmed = paydayInput.trim()
                        if (trimmed.isEmpty()) {
                            onSavePaydayDay(null)
                        } else {
                            val d = trimmed.toIntOrNull()
                            if (d == null || d !in 1..31) {
                                paydayError = "Nhập số từ 1 đến 31."
                            } else {
                                onSavePaydayDay(d)
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = BrandOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("payday_save_button"),
                ) {
                    Text(text = "Lưu ngày nhận lương", fontWeight = FontWeight.Bold)
                }
            }
        }

        // #2 Custom Category Manager
        item(key = "categories_card") {
            CategoryManagerCard(
                userCategories = state.userCategories,
                renameProgress = state.renameProgress,
                onAddCategory = onAddCategory,
                onRenameCategory = onRenameCategory,
                onSetHidden = onSetCategoryHidden,
                onRetryRename = onRenameCategory,
                onDismissRenameError = onDismissRenameError,
            )
        }

        // #9 Streak Categories Setting
        item(key = "streak_settings_card") {
            var selectedStreakCats by remember(state.streakConfig.categories) {
                mutableStateOf(state.streakConfig.categories.toSet())
            }
            SectionCard(modifier = Modifier.testTag("settings_streak_card")) {
                Text(
                    text = "Danh mục chi tiêu lặt vặt",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Chọn các danh mục để tính chuỗi ngày không tiêu lặt vặt trên Tổng quan.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    state.userCategories.activeFor(TxType.CHI).forEach { cat ->
                        val selected = cat in selectedStreakCats
                        FilterChip(
                            selected = selected,
                            onClick = {
                                selectedStreakCats = if (selected) {
                                    selectedStreakCats - cat
                                } else {
                                    selectedStreakCats + cat
                                }
                            },
                            label = { Text(text = cat, maxLines = 1) },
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
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = { onSaveStreakCategories(selectedStreakCats.toList()) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = BrandOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("streak_save_button"),
                ) {
                    Text(text = "Lưu danh mục lặt vặt", fontWeight = FontWeight.Bold)
                }
            }
        }

        // Prompt 9: Daily Reminder
        item(key = "reminder_card") {
            val formattedTime = "${reminderHour.toString().padStart(2, '0')}:${reminderMinute.toString().padStart(2, '0')}"
            SectionCard(modifier = Modifier.testTag("settings_reminder_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Nhắc tôi ghi chép",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { checked ->
                            if (checked) {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val hasPerm = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.POST_NOTIFICATIONS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasPerm) {
                                        notificationDeniedNote = false
                                        reminderEnabled = true
                                        ReminderManager.setEnabled(context, true, reminderHour, reminderMinute)
                                    } else {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                } else {
                                    notificationDeniedNote = false
                                    reminderEnabled = true
                                    ReminderManager.setEnabled(context, true, reminderHour, reminderMinute)
                                }
                            } else {
                                reminderEnabled = false
                                ReminderManager.setEnabled(context, false, reminderHour, reminderMinute)
                            }
                        },
                        modifier = Modifier.testTag("reminder_switch"),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { showTimePicker = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Giờ nhắc mỗi tối",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextPrimary,
                    )
                    Text(
                        text = formattedTime,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                        color = BrandPrimary,
                        modifier = Modifier.testTag("reminder_time_text"),
                    )
                }
                if (notificationDeniedNote) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Chưa có quyền thông báo nên chưa thể bật nhắc nhở.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ExpenseRed,
                    )
                }
            }
        }

        // Prompt 3: Quick Templates Management
        item(key = "templates_card") {
            SectionCard(modifier = Modifier.testTag("settings_templates_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Mẫu ghi nhanh",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    if (state.templates.size < Categories.MAX_TEMPLATES) {
                        TextButton(
                            onClick = {
                                editingTemplate = null
                                showTemplateDialog = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text(text = "+ Thêm", color = BrandPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(
                    text = "Xóa mẫu không xóa giao dịch đã ghi. Tối đa ${Categories.MAX_TEMPLATES} mẫu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                if (state.templates.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    state.templates.forEachIndexed { idx, tpl ->
                        if (idx > 0) HorizontalDivider(color = DividerColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tpl.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${displayMoney(tpl.amount, hideAmounts)} · ${tpl.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingTemplate = tpl
                                    showTemplateDialog = true
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit),
                                    contentDescription = "Sửa mẫu",
                                    tint = TextSecondary,
                                )
                            }
                            IconButton(onClick = { deleteTemplateTarget = tpl }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete),
                                    contentDescription = "Xóa mẫu",
                                    tint = ExpenseRed,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Prompt 7: Recurring Items Management
        item(key = "recurring_card") {
            SectionCard(modifier = Modifier.testTag("settings_recurring_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Khoản cố định",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    TextButton(
                        onClick = {
                            editingRecurring = null
                            showRecurringDialog = true
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = "+ Thêm", color = BrandPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                if (state.recurringItems.isEmpty()) {
                    Text(
                        text = "Chưa có khoản cố định hằng tháng.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                } else {
                    state.recurringItems.forEachIndexed { idx, rec ->
                        if (idx > 0) HorizontalDivider(color = DividerColor)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.name,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${displayMoney(rec.amount, hideAmounts)} · Ngày ${rec.dayOfMonth} · ${rec.category}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingRecurring = rec
                                    showRecurringDialog = true
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_edit),
                                    contentDescription = "Sửa khoản cố định",
                                    tint = TextSecondary,
                                )
                            }
                            IconButton(onClick = { deleteRecurringTarget = rec }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete),
                                    contentDescription = "Xóa khoản cố định",
                                    tint = ExpenseRed,
                                )
                            }
                        }
                    }
                }
            }
        }

        item(key = "limit_card") {
            SectionCard {
                Text(
                    text = "Hạn mức chi",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(10.dp))
                MonthSelector(
                    month = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onTitleClick = onJumpToCurrentMonth,
                )
                Spacer(modifier = Modifier.height(12.dp))
                MoneyTextField(
                    digitsValue = limitDigits,
                    onDigitsChange = { limitDigits = it },
                    label = "Hạn mức chi",
                    testTag = "limit_amount_input",
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (state.monthlyLimit != null) {
                        "Hiện tại: ${displayMoney(state.monthlyLimit, hideAmounts)}. Để trống rồi Lưu để xóa."
                    } else {
                        "Chưa đặt hạn mức. Để trống rồi Lưu để xóa."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(14.dp))
                Button(
                    onClick = {
                        val parsed = parseMoney(limitDigits)
                        onSaveLimit(state.selectedMonth, if (parsed > 0L) parsed else null)
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = BrandOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("limit_save_button"),
                ) {
                    Text(
                        text = "Lưu",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        item(key = "category_limits_card") {
            SectionCard(modifier = Modifier.testTag("settings_category_limits_card")) {
                Text(
                    text = "Hạn mức theo danh mục",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Áp dụng cho mọi tháng (chỉ danh mục Chi). Để trống là không giới hạn.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(12.dp))
                when {
                    state.categoryLimitsError != null -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = state.categoryLimitsError,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ExpenseRed,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onRetryCategoryLimits,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = "Thử lại", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    !state.isCategoryLimitsLoaded -> {
                        Text(
                            text = "Đang tải…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    state.isCategoryLimitsWaitingForNetwork -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = "Đang chờ kết nối mạng…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                onClick = onRetryCategoryLimits,
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(text = "Thử lại", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    else -> {
                        val chiCategories = state.userCategories.chi
                        val draftValues = chiCategories.associateWith { cat ->
                            key(cat) {
                                rememberSaveable(cat, state.categoryLimits[cat]) {
                                    mutableStateOf(state.categoryLimits[cat]?.toString().orEmpty())
                                }
                            }
                        }
                        chiCategories.forEachIndexed { idx, cat ->
                            if (idx > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            val draftState = draftValues.getValue(cat)
                            OutlinedTextField(
                                value = draftState.value,
                                onValueChange = { incoming ->
                                    draftState.value = incoming.filter { it.isDigit() }.take(12)
                                },
                                label = { Text(text = cat, style = MaterialTheme.typography.bodyMedium) },
                                placeholder = { Text(text = "Không giới hạn", color = TextSecondary) },
                                suffix = {
                                    Text(
                                        text = "₫",
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextSecondary,
                                    )
                                },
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
                                    .fillMaxWidth()
                                    .testTag("cat_limit_input_$cat"),
                            )
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Button(
                            onClick = {
                                val nextLimits = buildMap<String, Long> {
                                    chiCategories.forEach { cat ->
                                        val parsed = parseMoney(draftValues.getValue(cat).value)
                                        if (parsed > 0L) {
                                            put(cat, parsed)
                                        }
                                    }
                                }
                                onSaveCategoryLimits(nextLimits)
                            },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = BrandPrimary,
                                contentColor = BrandOnPrimary,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("category_limits_save_button"),
                        ) {
                            Text(
                                text = "Lưu hạn mức danh mục",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = CardSurface,
            title = {
                Text(text = "Đổi tên hiển thị", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            },
            text = {
                OutlinedTextField(
                    value = editingName,
                    onValueChange = {
                        editingName = it.take(Categories.MAX_PROFILE_NAME_LENGTH)
                        editingNameError = null
                    },
                    label = { Text(text = "Tên hiển thị", style = MaterialTheme.typography.bodyMedium) },
                    isError = editingNameError != null,
                    supportingText = {
                        if (editingNameError != null) {
                            Text(text = editingNameError!!, color = ExpenseRed)
                        } else {
                            Text(
                                text = "${editingName.trim().length}/${Categories.MAX_PROFILE_NAME_LENGTH}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                            )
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
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val trimmed = editingName.trim()
                        if (trimmed.isEmpty()) {
                            editingNameError = "Vui lòng nhập tên"
                            return@TextButton
                        }
                        onSaveProfileName(trimmed)
                        showEditNameDialog = false
                    },
                ) {
                    Text(text = "Lưu", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            containerColor = CardSurface,
            title = {
                Text(text = "Đăng xuất khỏi tài khoản?", style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out_button"),
                ) {
                    Text(
                        text = "Đăng xuất",
                        color = ExpenseRed,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }

    if (showTemplateDialog) {
        TemplateFormDialog(
            initial = editingTemplate,
            onDismiss = { showTemplateDialog = false },
            onSave = { name, type, amount, category ->
                onSaveTemplate(editingTemplate?.id, name, type, amount, category)
                showTemplateDialog = false
            },
        )
    }

    val pendingDeleteTpl = deleteTemplateTarget
    if (pendingDeleteTpl != null) {
        ConfirmDeleteDialog(
            title = "Xóa mẫu \"${pendingDeleteTpl.name}\"?",
            body = "Xóa mẫu không xóa các giao dịch đã ghi.",
            onDismiss = { deleteTemplateTarget = null },
            onConfirm = {
                onDeleteTemplate(pendingDeleteTpl.id)
                deleteTemplateTarget = null
            },
        )
    }

    if (showRecurringDialog) {
        RecurringFormDialog(
            initial = editingRecurring,
            onDismiss = { showRecurringDialog = false },
            onSave = { name, type, amount, category, day ->
                onSaveRecurring(
                    editingRecurring?.id,
                    name,
                    type,
                    amount,
                    category,
                    day,
                    editingRecurring?.lastDoneMonth.orEmpty(),
                )
                showRecurringDialog = false
            },
        )
    }

    val pendingDeleteRec = deleteRecurringTarget
    if (pendingDeleteRec != null) {
        ConfirmDeleteDialog(
            title = "Xóa khoản \"${pendingDeleteRec.name}\"?",
            onDismiss = { deleteRecurringTarget = null },
            onConfirm = {
                onDeleteRecurring(pendingDeleteRec.id)
                deleteRecurringTarget = null
            },
        )
    }

    if (showTimePicker) {
        ReminderTimePickerDialog(
            initialHour = reminderHour,
            initialMinute = reminderMinute,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                reminderHour = h
                reminderMinute = m
                ReminderManager.updateTime(context, h, m)
                showTimePicker = false
            },
        )
    }
}
