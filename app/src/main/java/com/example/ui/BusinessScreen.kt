package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BusinessFundState
import com.example.MainUiState
import com.example.R
import com.example.logic.computeWithdrawOverflow
import com.example.logic.dateToIso
import com.example.logic.defaultBusinessDateFor
import com.example.logic.displayMoney
import com.example.logic.displayOutcomeLabel
import com.example.logic.displayProfitLossPair
import com.example.logic.displaySigned
import com.example.logic.evaluateStrictRevenueCost
import com.example.logic.formatDateVn
import com.example.logic.parseMoney
import com.example.model.Business7DayPoint
import com.example.model.BusinessTimelineItem
import com.example.model.CapitalEntry
import com.example.model.CapitalType
import com.example.model.Categories
import com.example.model.StrictRevCostOutcome
import com.example.model.Transaction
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun BusinessScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onRetryFund: () -> Unit,
    onRetry7Days: () -> Unit,
    onToggleDate: (String) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    onCapitalClick: (CapitalEntry) -> Unit,
    onDeleteTransaction: (String) -> Unit = {},
    onDeleteCapital: (String) -> Unit = {},
    newQuickId: () -> String,
    newQuickCapitalId: () -> String,
    onQuickSave: (
        txId: String,
        type: TxType,
        amount: Long,
        note: String,
        dateIso: String,
        revenue: Long?,
        cost: Long?,
    ) -> Unit,
    onQuickCapitalSave: (
        capId: String,
        type: CapitalType,
        amount: Long,
        note: String,
        dateIso: String,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val hideAmounts = LocalHideAmounts.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var isQuickEntryExpanded by rememberSaveable { mutableStateOf(false) }
    // 0 = Lời (default), 1 = Lỗ, 2 = Thêm vốn, 3 = Rút ra
    var actionIndex by rememberSaveable { mutableIntStateOf(0) }
    // Optional secondary mode for Lời/Lỗ: false = Nhập thẳng (default), true = Tiền bán được − Tiền hàng
    var useRevCostMode by rememberSaveable { mutableStateOf(false) }

    var revenueDigits by rememberSaveable { mutableStateOf("") }
    var costDigits by rememberSaveable { mutableStateOf("") }
    var revCostError by rememberSaveable { mutableStateOf<String?>(null) }

    var amountDigits by rememberSaveable { mutableStateOf("") }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var dateIso by rememberSaveable {
        mutableStateOf(dateToIso(defaultBusinessDateFor(state.selectedMonth, state.today)))
    }
    var dateManuallyPicked by rememberSaveable { mutableStateOf(false) }
    var pendingDocId by rememberSaveable { mutableStateOf(newQuickId()) }
    var pendingCapitalId by rememberSaveable { mutableStateOf(newQuickCapitalId()) }
    var isSaveLocked by remember { mutableStateOf(false) }
    var selectedChartDate by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingDeleteItem by remember { mutableStateOf<BusinessTimelineItem?>(null) }
    // Expand days by default so users immediately see Lời/Lỗ/Vốn rows and their delete buttons.
    var collapsedDates by rememberSaveable { mutableStateOf(emptyList<String>()) }

    LaunchedEffect(state.selectedMonth, state.today) {
        if (!dateManuallyPicked) {
            dateIso = dateToIso(defaultBusinessDateFor(state.selectedMonth, state.today))
        }
    }

    DisposableEffect(lifecycleOwner, dateManuallyPicked, state.selectedMonth) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !dateManuallyPicked) {
                dateIso = dateToIso(defaultBusinessDateFor(state.selectedMonth, LocalDate.now()))
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val isProfitOrLossAction = actionIndex == 0 || actionIndex == 1
    val revCostOutcome = evaluateStrictRevenueCost(revenueDigits, costDigits)
    val fundSummary = state.businessFundState.lastSummary
    val currentFund = fundSummary?.currentFund
    val parsedAmount = parseMoney(amountDigits)
    val withdrawOverflow = if (actionIndex == 3) {
        computeWithdrawOverflow(currentFund, parsedAmount)
    } else {
        null
    }

    val hideMonthProfit = state.isLoadingTransactions ||
        state.transactionsError != null ||
        state.isWaitingForNetwork
    val monthBusiness = state.businessMonthSummary

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("business_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "month_selector") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MonthSelector(
                    month = state.selectedMonth,
                    onPrevious = onPreviousMonth,
                    onNext = onNextMonth,
                    onTitleClick = onJumpToCurrentMonth,
                    modifier = Modifier.weight(1f),
                )
                HideAmountsButton()
            }
        }

        if (state.hasPendingWrites || state.capitalHasPendingWrites) {
            item(key = "pending_banner") {
                PendingWritesBanner()
            }
        }

        // Hero card: all-time business fund = VON - RUT + LAI - LO
        item(key = "business_fund_hero") {
            val isFundError = state.businessFundState is BusinessFundState.Error && fundSummary == null
            val fundColor = when {
                fundSummary == null || hideAmounts -> TextPrimary
                fundSummary.currentFund < 0L -> ExpenseRed
                fundSummary.currentFund > 0L -> BrandPrimary
                else -> TextPrimary
            }
            SectionCard(modifier = Modifier.testTag("business_fund_card")) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Tiền kinh doanh đang có",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = TextSecondary,
                    )
                    if (isFundError) {
                        TextButton(
                            onClick = onRetryFund,
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Thử lại", color = BrandPrimary)
                        }
                    }
                }
                Text(
                    text = if (fundSummary == null) "—" else displayMoney(fundSummary.currentFund, hideAmounts),
                    style = MaterialTheme.typography.displaySmall,
                    color = fundColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("business_fund_amount"),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = when {
                        fundSummary == null && state.businessFundState is BusinessFundState.Error ->
                            "Chưa tải được quỹ. Kiểm tra mạng hoặc bấm Thử lại."
                        fundSummary == null -> "Đang tính toán toàn thời gian…"
                        hideAmounts -> "Tách riêng khỏi tiền cá nhân (toàn thời gian)"
                        fundSummary.currentFund < 0L ->
                            "Quỹ đang âm — tiền rút/lỗ vượt vốn + lời."
                        else -> "Vốn ${displayMoney(fundSummary.netCapital, false)} · Lời/lỗ ${displaySigned(fundSummary.netProfitLoss, false)} (tất cả)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (fundSummary != null && fundSummary.currentFund < 0L && !hideAmounts) {
                        ExpenseRed
                    } else {
                        TextSecondary
                    },
                )
            }
        }

        // Two side-by-side metric cards: total capital (all-time) & net profit/loss (selected month)
        item(key = "business_metrics_row") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SectionCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("business_total_capital_card"),
                ) {
                    Text(
                        text = "Tổng vốn đã bỏ",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (fundSummary == null) "—" else displayMoney(fundSummary.netCapital, hideAmounts),
                        style = MaterialTheme.typography.titleLarge,
                        color = when {
                            fundSummary == null || hideAmounts -> TextPrimary
                            fundSummary.netCapital < 0L -> WarningOrange
                            else -> TextPrimary
                        },
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Vốn − Rút (tất cả)",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                SectionCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("business_summary_card"),
                ) {
                    val isCurrentMonth = state.selectedMonth == YearMonth.from(state.today)
                    val profitCardLabel = if (isCurrentMonth) {
                        "Lời ròng tháng này"
                    } else {
                        "Lời ròng T${state.selectedMonth.monthValue.toString().padStart(2, '0')}/${state.selectedMonth.year}"
                    }
                    Text(
                        text = profitCardLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val netColor = when {
                        hideMonthProfit || hideAmounts -> TextPrimary
                        monthBusiness.laiRong > 0 -> IncomeGreen
                        monthBusiness.laiRong < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    Text(
                        text = if (hideMonthProfit) "—" else displaySigned(monthBusiness.laiRong, hideAmounts),
                        style = MaterialTheme.typography.titleLarge,
                        color = netColor,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.testTag("business_net_amount"),
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (hideMonthProfit) {
                            "Lời — · Lỗ —"
                        } else {
                            displayProfitLossPair(monthBusiness.loi, monthBusiness.lo, hideAmounts)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        // Quick entry card with 4 buttons: Lời (default), Lỗ, Thêm vốn, Rút ra
        item(key = "quick_entry_card") {
            if (!isQuickEntryExpanded) {
                Button(
                    onClick = { isQuickEntryExpanded = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = BrandPrimary,
                        contentColor = BrandOnPrimary,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("business_expand_quick_entry"),
                ) {
                    Text(
                        text = "+ Ghi nhanh kinh doanh",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    )
                }
            } else {
                SectionCard(modifier = Modifier.testTag("business_quick_entry_card")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Ghi nhanh",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                        TextButton(
                            onClick = { isQuickEntryExpanded = false },
                            modifier = Modifier.heightIn(min = 48.dp),
                        ) {
                            Text("Thu gọn", color = TextSecondary, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))

                    // 2x2 grid of 4 tactile action buttons
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BusinessActionButton(
                                label = "Lời",
                                selected = actionIndex == 0 && !useRevCostMode,
                                accentColor = IncomeGreen,
                                containerColor = IncomeGreenSoft,
                                onClick = {
                                    actionIndex = 0
                                    useRevCostMode = false
                                    revCostError = null
                                    amountError = null
                                },
                                modifier = Modifier.weight(1f).testTag("business_action_lai"),
                            )
                            BusinessActionButton(
                                label = "Lỗ",
                                selected = actionIndex == 1 && !useRevCostMode,
                                accentColor = ExpenseRed,
                                containerColor = ExpenseRedSoft,
                                onClick = {
                                    actionIndex = 1
                                    useRevCostMode = false
                                    revCostError = null
                                    amountError = null
                                },
                                modifier = Modifier.weight(1f).testTag("business_action_lo"),
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            BusinessActionButton(
                                label = "Thêm vốn",
                                selected = actionIndex == 2,
                                accentColor = BrandPrimary,
                                containerColor = BrandPrimaryContainer,
                                onClick = {
                                    actionIndex = 2
                                    useRevCostMode = false
                                    revCostError = null
                                    amountError = null
                                },
                                modifier = Modifier.weight(1f).testTag("business_action_von"),
                            )
                            BusinessActionButton(
                                label = "Rút ra",
                                selected = actionIndex == 3,
                                accentColor = WarningOrange,
                                containerColor = WarningOrangeSoft,
                                onClick = {
                                    actionIndex = 3
                                    useRevCostMode = false
                                    revCostError = null
                                    amountError = null
                                },
                                modifier = Modifier.weight(1f).testTag("business_action_rut"),
                            )
                        }
                    }

                    if (isProfitOrLossAction) {
                        Spacer(modifier = Modifier.height(6.dp))
                        TextButton(
                            onClick = {
                                useRevCostMode = !useRevCostMode
                                revCostError = null
                                amountError = null
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("business_toggle_rev_cost"),
                        ) {
                            Text(
                                text = if (useRevCostMode) {
                                    "← Quay lại nhập thẳng tiền lời/lỗ"
                                } else {
                                    "Tính từ Tiền bán được − Tiền hàng"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = BrandPrimary,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    if (isProfitOrLossAction && useRevCostMode) {
                        MoneyTextField(
                            digitsValue = revenueDigits,
                            onDigitsChange = {
                                revenueDigits = it
                                revCostError = null
                            },
                            label = "Tiền bán được",
                            testTag = "business_revenue_input",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        MoneyTextField(
                            digitsValue = costDigits,
                            onDigitsChange = {
                                costDigits = it
                                revCostError = null
                            },
                            label = "Tiền hàng",
                            testTag = "business_cost_input",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        when (revCostOutcome) {
                            is StrictRevCostOutcome.Profit -> Text(
                                text = displayOutcomeLabel(true, revCostOutcome.amount, hideAmounts),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (hideAmounts) TextPrimary else IncomeGreen,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            is StrictRevCostOutcome.Loss -> Text(
                                text = displayOutcomeLabel(false, revCostOutcome.amount, hideAmounts),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (hideAmounts) TextPrimary else ExpenseRed,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            StrictRevCostOutcome.BreakEven -> Text(
                                text = "Hòa vốn, không có lãi/lỗ để ghi",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = WarningOrange,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            StrictRevCostOutcome.MissingFields -> Text(
                                text = "Bắt buộc nhập đủ cả Tiền bán được và Tiền hàng.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        if (revCostError != null) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = revCostError!!,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ExpenseRed,
                            )
                        }
                    } else {
                        val amountLabel = when (actionIndex) {
                            0 -> "Số tiền lời"
                            1 -> "Số tiền lỗ"
                            2 -> "Số tiền vốn thêm"
                            else -> "Số tiền rút ra"
                        }
                        MoneyTextField(
                            digitsValue = amountDigits,
                            onDigitsChange = {
                                amountDigits = it
                                amountError = null
                            },
                            label = amountLabel,
                            errorText = amountError,
                            testTag = "business_amount_input",
                        )
                        if (withdrawOverflow != null) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = if (hideAmounts) {
                                    "Cảnh báo: rút vượt quỹ, tiền kinh doanh sẽ âm."
                                } else {
                                    "Cảnh báo: quỹ kinh doanh sẽ âm ${displayMoney(-withdrawOverflow, false)}."
                                },
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = WarningOrange,
                                modifier = Modifier.testTag("business_withdraw_warning"),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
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
                            .testTag("business_note_input"),
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val isViewingOtherMonth = state.selectedMonth != YearMonth.from(state.today)
                    val otherMonthHint = if (isViewingOtherMonth) {
                        "Đang xem tháng ${state.selectedMonth.monthValue.toString().padStart(2, '0')}/${state.selectedMonth.year} — kiểm tra lại ngày trước khi lưu."
                    } else {
                        null
                    }
                    DateSelectorField(
                        dateIso = dateIso,
                        onDateSelected = {
                            dateIso = it
                            dateManuallyPicked = true
                        },
                        helperText = otherMonthHint,
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        enabled = !isSaveLocked,
                        onClick = {
                            if (isSaveLocked) return@Button
                            when {
                                isProfitOrLossAction && useRevCostMode -> {
                                    val idToUse = pendingDocId
                                    when (revCostOutcome) {
                                        StrictRevCostOutcome.MissingFields -> {
                                            revCostError = "Bắt buộc nhập đủ cả Tiền bán được và Tiền hàng lớn hơn 0"
                                            return@Button
                                        }
                                        StrictRevCostOutcome.BreakEven -> {
                                            revCostError = "Hòa vốn, không có lãi/lỗ để ghi"
                                            return@Button
                                        }
                                        is StrictRevCostOutcome.Profit -> {
                                            isSaveLocked = true
                                            onQuickSave(
                                                idToUse,
                                                TxType.LAI,
                                                revCostOutcome.amount,
                                                note,
                                                dateIso,
                                                revCostOutcome.revenue,
                                                revCostOutcome.cost,
                                            )
                                        }
                                        is StrictRevCostOutcome.Loss -> {
                                            isSaveLocked = true
                                            onQuickSave(
                                                idToUse,
                                                TxType.LO,
                                                revCostOutcome.amount,
                                                note,
                                                dateIso,
                                                revCostOutcome.revenue,
                                                revCostOutcome.cost,
                                            )
                                        }
                                    }
                                    revenueDigits = ""
                                    costDigits = ""
                                    revCostError = null
                                    pendingDocId = newQuickId()
                                }
                                isProfitOrLossAction -> {
                                    if (parsedAmount <= 0L) {
                                        amountError = "Nhập số tiền lớn hơn 0"
                                        return@Button
                                    }
                                    isSaveLocked = true
                                    val type = if (actionIndex == 0) TxType.LAI else TxType.LO
                                    onQuickSave(pendingDocId, type, parsedAmount, note, dateIso, null, null)
                                    amountDigits = ""
                                    amountError = null
                                    pendingDocId = newQuickId()
                                }
                                else -> {
                                    if (parsedAmount <= 0L) {
                                        amountError = "Nhập số tiền lớn hơn 0"
                                        return@Button
                                    }
                                    isSaveLocked = true
                                    val capType = if (actionIndex == 2) CapitalType.VON else CapitalType.RUT
                                    onQuickCapitalSave(pendingCapitalId, capType, parsedAmount, note, dateIso)
                                    amountDigits = ""
                                    amountError = null
                                    pendingCapitalId = newQuickCapitalId()
                                }
                            }
                            note = ""
                            dateManuallyPicked = false
                            dateIso = dateToIso(defaultBusinessDateFor(state.selectedMonth, LocalDate.now()))
                            scope.launch {
                                delay(1000L)
                                isSaveLocked = false
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = BrandPrimary,
                            contentColor = BrandOnPrimary,
                            disabledContainerColor = BrandPrimary.copy(alpha = 0.5f),
                            disabledContentColor = BrandOnPrimary,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("business_save_button"),
                    ) {
                        Text(
                            text = "LƯU",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                }
            }
        }

        item(key = "chart_7_days") {
            Business7DayChartCard(
                points = state.business7DayPoints,
                isLoading = state.isLoadingBusiness7Days,
                isWaitingForNetwork = state.isBusiness7DaysWaitingForNetwork,
                errorMessage = state.business7DaysError,
                selectedDateIso = selectedChartDate,
                onSelectDate = { date ->
                    selectedChartDate = if (selectedChartDate == date) null else date
                },
                onRetry = onRetry7Days,
            )
        }

        item(key = "reminder") {
            Text(
                text = "Quỹ kinh doanh độc lập với tiền cá nhân. Thêm vốn/rút ra không tạo THU/CHI, và tiền chi cá nhân (kể cả ghi chú \"kinh doanh\") không cộng vào vốn kinh doanh.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        when {
            state.transactionsError != null || state.capitalError != null -> {
                item(key = "error") {
                    ErrorStateView(
                        message = state.transactionsError ?: state.capitalError ?: "Không tải được dữ liệu.",
                        onRetry = onRetry,
                    )
                }
            }
            state.isLoadingTransactions || state.isLoadingCapital -> {
                item(key = "loading") {
                    LoadingStateView()
                }
            }
            (state.isWaitingForNetwork || state.isCapitalWaitingForNetwork) &&
                state.businessTimelineGroups.isEmpty() -> {
                item(key = "waiting_network") {
                    ErrorStateView(
                        message = "Đang chờ kết nối mạng…",
                        onRetry = onRetry,
                    )
                }
            }
            state.businessTimelineGroups.isEmpty() -> {
                item(key = "empty") {
                    EmptyMessageCard(message = "Chưa có ghi chép lời/lỗ hoặc vốn trong tháng.")
                }
            }
            else -> {
                items(
                    items = state.businessTimelineGroups,
                    key = { group -> group.date },
                ) { group ->
                    val expanded = group.date !in collapsedDates
                    val netColor = when {
                        hideAmounts -> TextPrimary
                        group.netProfitLoss > 0 -> IncomeGreen
                        group.netProfitLoss < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    SectionCard(
                        modifier = Modifier.testTag("business_day_${group.date}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    collapsedDates = if (expanded) {
                                        collapsedDates + group.date
                                    } else {
                                        collapsedDates - group.date
                                    }
                                    onToggleDate(group.date)
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = formatDateVn(group.date),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = TextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                                val subtitle = buildString {
                                    if (group.profit > 0L || group.loss > 0L) {
                                        append(displayProfitLossPair(group.profit, group.loss, hideAmounts))
                                    }
                                    if (group.hasCapitalMovement) {
                                        if (isNotEmpty()) append(" · ")
                                        val capText = if (hideAmounts) {
                                            "Vốn ••••"
                                        } else {
                                            "Vốn ${displaySigned(group.netCapitalDelta, false)}"
                                        }
                                        append(capText)
                                    }
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            if (group.profit > 0L || group.loss > 0L) {
                                Text(
                                    text = displaySigned(group.netProfitLoss, hideAmounts),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = netColor,
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            } else {
                                Text(
                                    text = if (hideAmounts) "••••" else displaySigned(group.netCapitalDelta, false),
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                    color = when {
                                        hideAmounts -> TextPrimary
                                        group.netCapitalDelta > 0 -> BrandPrimary
                                        group.netCapitalDelta < 0 -> WarningOrange
                                        else -> TextSecondary
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                painter = painterResource(
                                    if (expanded) R.drawable.ic_chevron_up else R.drawable.ic_chevron_down
                                ),
                                contentDescription = if (expanded) "Thu gọn" else "Mở rộng",
                                tint = TextSecondary,
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                group.items.forEach { item ->
                                    HorizontalDivider(color = DividerColor)
                                    BusinessTimelineRow(
                                        item = item,
                                        onTransactionClick = onTransactionClick,
                                        onCapitalClick = onCapitalClick,
                                        onDeleteRequest = { pendingDeleteItem = it },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val targetToDelete = pendingDeleteItem
    if (targetToDelete != null) {
        val (titleText, bodyText) = when (targetToDelete) {
            is BusinessTimelineItem.ProfitLoss -> {
                val label = if (targetToDelete.tx.txType == TxType.LAI) "lời" else "lỗ"
                "Xóa khoản $label?" to "Ghi chép này sẽ bị xóa khỏi quỹ kinh doanh và lời ròng tháng. Tiền cá nhân không bị ảnh hưởng."
            }
            is BusinessTimelineItem.Capital -> {
                val label = if (targetToDelete.entry.capitalType == CapitalType.VON) "thêm vốn" else "rút vốn"
                "Xóa khoản $label?" to "Khoản $label này sẽ bị xóa khỏi quỹ kinh doanh. Tiền cá nhân không bị ảnh hưởng."
            }
        }
        AlertDialog(
            onDismissRequest = { pendingDeleteItem = null },
            containerColor = CardSurface,
            title = { Text(titleText, color = TextPrimary) },
            text = { Text(bodyText, color = TextSecondary) },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteItem = null
                        when (targetToDelete) {
                            is BusinessTimelineItem.ProfitLoss -> onDeleteTransaction(targetToDelete.tx.id)
                            is BusinessTimelineItem.Capital -> onDeleteCapital(targetToDelete.entry.id)
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("business_confirm_delete_dialog"),
                ) {
                    Text("Xóa", color = ExpenseRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteItem = null },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text("Hủy", color = TextSecondary)
                }
            },
        )
    }
}

@Composable
private fun BusinessActionButton(
    label: String,
    selected: Boolean,
    accentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) containerColor else CardSurface,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else DividerColor,
        ),
        modifier = modifier.heightIn(min = 48.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) accentColor else TextPrimary,
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

@Composable
private fun Business7DayChartCard(
    points: List<Business7DayPoint>,
    isLoading: Boolean,
    isWaitingForNetwork: Boolean,
    errorMessage: String?,
    selectedDateIso: String?,
    onSelectDate: (String) -> Unit,
    onRetry: () -> Unit,
) {
    SectionCard(modifier = Modifier.testTag("business_7day_chart_card")) {
        Text(
            text = "Lời/lỗ 7 ngày gần nhất",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        when {
            errorMessage != null || isWaitingForNetwork -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(text = "—", style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                    TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(text = "Thử lại", color = BrandPrimary)
                    }
                }
            }
            isLoading -> {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                )
            }
            points.none { it.hasData } -> {
                Text(
                    text = "Chưa có ghi chép lời/lỗ trong 7 ngày gần nhất.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
            else -> {
                val hideAmounts = LocalHideAmounts.current
                val maxAbs = points.maxOfOrNull { abs(it.net) }?.coerceAtLeast(1L) ?: 1L
                val selectedPoint = points.firstOrNull { it.dateIso == selectedDateIso }
                if (selectedPoint != null && selectedPoint.hasData) {
                    val color = when {
                        hideAmounts -> TextPrimary
                        selectedPoint.net > 0 -> IncomeGreen
                        selectedPoint.net < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    Text(
                        text = "${formatDateVn(selectedPoint.dateIso)}: ${displaySigned(selectedPoint.net, hideAmounts)}",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = color,
                        modifier = Modifier
                            .padding(bottom = 8.dp)
                            .testTag("business_7day_selected_text"),
                    )
                }

                val halfBarMaxHeight = 56.dp
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    points.forEach { point ->
                        val ratio = (abs(point.net).toFloat() / maxAbs.toFloat()).coerceIn(0f, 1f)
                        val barHeight = if (point.hasData && point.net != 0L) {
                            (halfBarMaxHeight * ratio).coerceAtLeast(6.dp)
                        } else {
                            0.dp
                        }
                        val isSelected = point.dateIso == selectedDateIso
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (isSelected) BrandPrimary.copy(alpha = 0.08f) else CardSurface
                                )
                                .clickable(enabled = point.hasData) { onSelectDate(point.dateIso) }
                                .padding(vertical = 4.dp)
                                .testTag("business_bar_${point.dateIso}"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxWidth().height(halfBarMaxHeight),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (!hideAmounts && point.hasData && point.net > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            .background(IncomeGreen),
                                    )
                                } else if (hideAmounts && point.hasData) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            .background(DividerColor),
                                    )
                                }
                            }
                            Box(
                                modifier = Modifier.fillMaxWidth().height(1.dp).background(DividerColor),
                            )
                            Box(
                                modifier = Modifier.fillMaxWidth().height(halfBarMaxHeight),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                if (!hideAmounts && point.hasData && point.net < 0L) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
                                            .background(ExpenseRed),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = point.shortLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) BrandPrimary else TextSecondary,
                                maxLines = 1,
                                softWrap = false,
                            )
                        }
                    }
                }
            }
        }
    }
}
