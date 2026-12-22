package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainUiState
import com.example.logic.formatMoney
import com.example.logic.parseMoney
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.YearMonth

@Composable
fun SettingsScreen(
    displayName: String?,
    email: String?,
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSaveLimit: (YearMonth, Long?) -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var limitDigits by rememberSaveable(state.selectedMonth.toString()) {
        mutableStateOf(state.monthlyLimit?.toString().orEmpty())
    }

    LaunchedEffect(state.selectedMonth, state.monthlyLimit) {
        limitDigits = state.monthlyLimit?.toString().orEmpty()
    }

    LazyColumn(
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
                Column {
                    Text(
                        text = displayName?.takeIf { it.isNotBlank() } ?: "Người dùng Google",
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
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ExpenseRed),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ExpenseRed),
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
}
