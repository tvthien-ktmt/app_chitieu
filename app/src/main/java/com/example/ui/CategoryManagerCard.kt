package com.example.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.logic.canModifyCategory
import com.example.logic.validateCategoryName
import com.example.model.RenameCategoryProgress
import com.example.model.TxType
import com.example.model.UserCategories
import com.example.model.UtilityLimits
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryManagerCard(
    userCategories: UserCategories,
    renameProgress: RenameCategoryProgress?,
    onAddCategory: (TxType, String) -> Unit,
    onRenameCategory: (TxType, oldName: String, newName: String) -> Unit,
    onSetHidden: (String, Boolean) -> Unit,
    onRetryRename: (TxType, oldName: String, newName: String) -> Unit,
    onDismissRenameError: () -> Unit,
) {
    var tabIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = CHI, 1 = THU
    val activeType = if (tabIndex == 1) TxType.THU else TxType.CHI
    val list = if (activeType == TxType.THU) userCategories.thu else userCategories.chi

    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    var newNameInput by rememberSaveable { mutableStateOf("") }
    var addError by rememberSaveable { mutableStateOf<String?>(null) }

    var renameTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var renameInput by rememberSaveable { mutableStateOf("") }
    var renameError by rememberSaveable { mutableStateOf<String?>(null) }

    SectionCard(modifier = Modifier.testTag("settings_categories_card")) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Danh mục",
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
            )
            TextButton(
                onClick = {
                    newNameInput = ""
                    addError = null
                    showAddDialog = true
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("add_category_button"),
            ) {
                Text(text = "+ Thêm", color = BrandPrimary, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            text = "Đổi tên sẽ cập nhật cả giao dịch cũ, mẫu, khoản cố định và hạn mức (cần mạng). Không xóa cứng, chỉ ẩn.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(modifier = Modifier.height(10.dp))
        SegmentedChoiceRow(
            options = listOf("Chi" to ExpenseRed, "Thu" to IncomeGreen),
            selectedIndex = tabIndex,
            onSelect = { tabIndex = it },
            testTagPrefix = "cat_mgr_tab",
        )

        if (renameProgress != null) {
            Spacer(modifier = Modifier.height(10.dp))
            if (renameProgress.isRunning) {
                Text(
                    text = "Đang đổi \"${renameProgress.oldName}\" → \"${renameProgress.newName}\" (${renameProgress.updatedCount}/${renameProgress.totalCount})",
                    style = MaterialTheme.typography.bodyMedium,
                    color = BrandPrimary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            } else if (renameProgress.errorMessage != null) {
                Text(
                    text = renameProgress.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = ExpenseRed,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismissRenameError, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(text = "Đóng", color = TextSecondary)
                    }
                    TextButton(
                        onClick = {
                            onRetryRename(renameProgress.type, renameProgress.oldName, renameProgress.newName)
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = "Thử lại", color = BrandPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        list.forEachIndexed { idx, cat ->
            if (idx > 0) HorizontalDivider(color = DividerColor)
            val editable = canModifyCategory(cat)
            val isHidden = cat in userCategories.hidden
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = cat,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
                        ),
                        color = if (isHidden) TextSecondary else TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!editable) {
                        Text(
                            text = "Mặc định hệ thống",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    } else if (isHidden) {
                        Text(
                            text = "Đang ẩn",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary,
                        )
                    }
                }
                if (editable) {
                    IconButton(
                        enabled = renameProgress?.isRunning != true,
                        onClick = {
                            renameTarget = cat
                            renameInput = cat
                            renameError = null
                        },
                        modifier = Modifier.testTag("cat_rename_$cat"),
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_edit),
                            contentDescription = "Đổi tên $cat",
                            tint = TextSecondary,
                        )
                    }
                    IconButton(
                        onClick = { onSetHidden(cat, !isHidden) },
                        modifier = Modifier.testTag("cat_toggle_hide_$cat"),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (isHidden) R.drawable.ic_visibility else R.drawable.ic_visibility_off
                            ),
                            contentDescription = if (isHidden) "Hiện $cat" else "Ẩn $cat",
                            tint = if (isHidden) BrandPrimary else TextSecondary,
                        )
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Thêm danh mục ${if (activeType == TxType.THU) "Thu" else "Chi"}",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                OutlinedTextField(
                    value = newNameInput,
                    onValueChange = {
                        newNameInput = it.take(UtilityLimits.MAX_CATEGORY_NAME_LEN)
                        addError = null
                    },
                    label = { Text("Tên danh mục") },
                    isError = addError != null,
                    supportingText = {
                        Text(
                            text = addError ?: "${newNameInput.trim().length}/${UtilityLimits.MAX_CATEGORY_NAME_LEN}",
                            color = if (addError != null) ExpenseRed else TextSecondary,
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
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val err = validateCategoryName(newNameInput, list)
                        if (err != null) {
                            addError = err
                        } else {
                            showAddDialog = false
                            onAddCategory(activeType, newNameInput.trim())
                        }
                    },
                    modifier = Modifier.testTag("confirm_add_category_button"),
                ) {
                    Text(text = "Thêm", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }

    val target = renameTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = CardSurface,
            title = {
                Text(
                    text = "Đổi tên \"$target\"",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Sẽ cập nhật các giao dịch, mẫu, khoản cố định và hạn mức liên quan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    OutlinedTextField(
                        value = renameInput,
                        onValueChange = {
                            renameInput = it.take(UtilityLimits.MAX_CATEGORY_NAME_LEN)
                            renameError = null
                        },
                        label = { Text("Tên mới") },
                        isError = renameError != null,
                        supportingText = {
                            Text(
                                text = renameError ?: "${renameInput.trim().length}/${UtilityLimits.MAX_CATEGORY_NAME_LEN}",
                                color = if (renameError != null) ExpenseRed else TextSecondary,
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
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val err = validateCategoryName(renameInput, list, excludingName = target)
                        if (err != null) {
                            renameError = err
                        } else {
                            val newName = renameInput.trim()
                            renameTarget = null
                            if (newName != target) {
                                onRenameCategory(activeType, target, newName)
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_rename_category_button"),
                ) {
                    Text(text = "Đổi tên", color = BrandPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text(text = "Hủy", color = TextSecondary)
                }
            },
        )
    }
}
