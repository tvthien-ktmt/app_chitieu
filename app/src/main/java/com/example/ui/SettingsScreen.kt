package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.ProfileState
import com.example.logic.formatMoney
import com.example.logic.parseMoney
import com.example.model.Categories
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.YearMonth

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
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    var limitDigits by rememberSaveable(state.selectedMonth.toString()) {
        mutableStateOf(state.monthlyLimit?.toString().orEmpty())
    }
    var showEditNameDialog by rememberSaveable { mutableStateOf(false) }
    var showSignOutDialog by rememberSaveable { mutableStateOf(false) }
    var editingName by rememberSaveable { mutableStateOf("") }
    var editingNameError by rememberSaveable { mutableStateOf<String?>(null) }

    val customName = (state.profileState as? ProfileState.Ready)?.name

    LaunchedEffect(state.selectedMonth, state.monthlyLimit) {
        limitDigits = state.monthlyLimit?.toString().orEmpty()
    }

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "title") {
            Text(
                text = "Cài đặt",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
            )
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
                        "Hiện tại: ${formatMoney(state.monthlyLimit)}. Để trống rồi Lưu để xóa."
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
    }

    if (showEditNameDialog) {
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Đổi tên hiển thị",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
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
                Text(
                    text = "Đăng xuất khỏi tài khoản?",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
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
