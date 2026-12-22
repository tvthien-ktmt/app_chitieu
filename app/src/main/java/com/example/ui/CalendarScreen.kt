package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.MainUiState
import com.example.R
import com.example.logic.dateToIso
import com.example.logic.displayMoney
import com.example.logic.formatCompactVnd
import com.example.logic.formatDateVn
import com.example.logic.monthLeadingBlankSlots
import com.example.logic.sortTransactionsNewestFirst
import com.example.model.CalendarDayCell
import com.example.model.Transaction
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.LocalViNhoColors
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private val WEEKDAY_HEADERS = listOf("T2", "T3", "T4", "T5", "T6", "T7", "CN")

@Composable
fun CalendarScreen(
    state: MainUiState,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onTransactionClick: (Transaction) -> Unit,
) {
    BackHandler(onBack = onClose)
    val hideAmounts = LocalHideAmounts.current
    val palette = LocalViNhoColors.current
    var selectedDateIso by rememberSaveable(state.selectedMonth.toString()) {
        mutableStateOf(dateToIso(state.today).takeIf { it.startsWith(state.selectedMonth.toString()) })
    }

    val cells = state.calendarCells
    val leadingBlanks = remember(state.selectedMonth) { monthLeadingBlankSlots(state.selectedMonth) }
    val selectedDayTransactions = remember(state.personalTransactions, selectedDateIso) {
        if (selectedDateIso == null) emptyList()
        else sortTransactionsNewestFirst(state.personalTransactions.filter { it.date == selectedDateIso })
    }
    val selectedCell = cells.firstOrNull { it.dateIso == selectedDateIso }

    // Build 7-column rows cleanly so everything fits inside 360dp width.
    val gridRows: List<List<CalendarDayCell?>> = remember(cells, leadingBlanks) {
        val flat = buildList<CalendarDayCell?> {
            repeat(leadingBlanks) { add(null) }
            addAll(cells)
            while (size % 7 != 0) add(null)
        }
        flat.chunked(7)
    }

    Scaffold(
        containerColor = AppBackground,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("calendar_screen"),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("calendar_back_button")) {
                        Icon(
                            painter = painterResource(R.drawable.ic_back),
                            contentDescription = "Quay lại",
                            tint = TextPrimary,
                        )
                    }
                    Text(
                        text = "Lịch chi tiêu",
                        style = MaterialTheme.typography.titleLarge,
                        color = TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    HideAmountsButton()
                }
            }

            item(key = "month_nav") {
                MonthSelector(
                    month = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onTitleClick = onJumpToCurrentMonth,
                )
            }

            item(key = "grid_card") {
                SectionCard {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        WEEKDAY_HEADERS.forEach { wd ->
                            Text(
                                text = wd,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    gridRows.forEach { row ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            row.forEach { cell ->
                                if (cell == null) {
                                    Box(modifier = Modifier.weight(1f).heightIn(min = 48.dp))
                                } else {
                                    val isSelected = cell.dateIso == selectedDateIso
                                    val bgColor = when {
                                        hideAmounts && cell.heatLevel > 0 -> palette.chipUnselectedBg
                                        cell.heatLevel == 4 -> palette.expenseRed.copy(alpha = if (palette.isDark) 0.55f else 0.72f)
                                        cell.heatLevel == 3 -> palette.expenseRed.copy(alpha = if (palette.isDark) 0.40f else 0.48f)
                                        cell.heatLevel == 2 -> palette.expenseRed.copy(alpha = if (palette.isDark) 0.25f else 0.26f)
                                        cell.heatLevel == 1 -> palette.expenseRedSoft
                                        else -> Color.Transparent
                                    }
                                    val dayTextColor = when {
                                        !hideAmounts && !palette.isDark && cell.heatLevel >= 3 -> Color.White
                                        !hideAmounts && palette.isDark && cell.heatLevel >= 4 -> Color.White
                                        else -> TextPrimary
                                    }
                                    val amountTextColor = when {
                                        !hideAmounts && !palette.isDark && cell.heatLevel >= 3 -> Color.White
                                        !hideAmounts && palette.isDark && cell.heatLevel >= 4 -> Color.White
                                        else -> ExpenseRed
                                    }
                                    val borderColor = when {
                                        isSelected -> BrandPrimary
                                        cell.isToday -> BrandPrimary.copy(alpha = 0.6f)
                                        else -> DividerColor.copy(alpha = 0.5f)
                                    }
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(bgColor)
                                            .border(
                                                width = if (isSelected) 2.dp else 0.5.dp,
                                                color = borderColor,
                                                shape = RoundedCornerShape(8.dp),
                                            )
                                            .clickable { selectedDateIso = cell.dateIso }
                                            .padding(horizontal = 2.dp, vertical = 4.dp)
                                            .testTag("calendar_day_${cell.dayOfMonth}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text(
                                            text = cell.dayOfMonth.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isSelected || cell.isToday) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = dayTextColor,
                                            maxLines = 1,
                                        )
                                        if (cell.totalChi > 0L) {
                                            Text(
                                                text = formatCompactVnd(cell.totalChi, hide = hideAmounts),
                                                fontSize = 10.sp,
                                                lineHeight = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (hideAmounts) TextSecondary else amountTextColor,
                                                maxLines = 1,
                                                overflow = TextOverflow.Clip,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (selectedDateIso != null) {
                item(key = "selected_day_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Ngày ${formatDateVn(selectedDateIso!!)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        if (selectedCell != null && selectedCell.totalChi > 0L) {
                            Text(
                                text = "Chi ${displayMoney(selectedCell.totalChi, hideAmounts)}",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (hideAmounts) TextSecondary else ExpenseRed,
                            )
                        }
                    }
                }

                if (selectedDayTransactions.isEmpty()) {
                    item(key = "selected_empty") {
                        EmptyMessageCard(message = "Không có giao dịch trong ngày này.")
                    }
                } else {
                    item(key = "selected_list_card") {
                        SectionCard {
                            selectedDayTransactions.forEachIndexed { idx, tx ->
                                if (idx > 0) HorizontalDivider(color = DividerColor)
                                TransactionRow(
                                    tx = tx,
                                    onClick = { onTransactionClick(tx) },
                                    showDate = false,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
