package com.example.ui

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.MainUiState
import com.example.R
import com.example.logic.computeRevenueCostOutcome
import com.example.logic.dateToIso
import com.example.logic.formatDateVn
import com.example.logic.formatMoney
import com.example.logic.formatSigned
import com.example.logic.parseMoney
import com.example.model.Business7DayPoint
import com.example.model.Categories
import com.example.model.RevenueCostOutcome
import com.example.model.Transaction
import com.example.model.TxType
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.CardSurface
import com.example.ui.theme.DividerColor
import com.example.ui.theme.ExpenseRed
import com.example.ui.theme.IncomeGreen
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WarningOrange
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

@Composable
fun BusinessScreen(
    state: MainUiState,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onJumpToCurrentMonth: () -> Unit,
    onRetry: () -> Unit,
    onRetry7Days: () -> Unit,
    onToggleDate: (String) -> Unit,
    onTransactionClick: (Transaction) -> Unit,
    newQuickId: () -> String,
    onQuickSave: (
        txId: String,
        type: TxType,
        amount: Long,
        note: String,
        dateIso: String,
        revenue: Long?,
        cost: Long?,
    ) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var isQuickEntryExpanded by rememberSaveable { mutableStateOf(false) }
    // 0 = "Doanh thu - Vốn" (default), 1 = "Nhập thẳng lời/lỗ"
    var modeIndex by rememberSaveable { mutableIntStateOf(0) }
    var revenueDigits by rememberSaveable { mutableStateOf("") }
    var costDigits by rememberSaveable { mutableStateOf("") }
    var revCostError by rememberSaveable { mutableStateOf<String?>(null) }

    var choiceIndex by rememberSaveable { mutableIntStateOf(0) } // 0 = Lời, 1 = Lỗ
    var amountDigits by rememberSaveable { mutableStateOf("") }
    var amountError by rememberSaveable { mutableStateOf<String?>(null) }
    var note by rememberSaveable { mutableStateOf("") }
    var dateIso by rememberSaveable { mutableStateOf(dateToIso(LocalDate.now())) }
    var dateManuallyPicked by rememberSaveable { mutableStateOf(false) }
    var pendingDocId by rememberSaveable { mutableStateOf(newQuickId()) }
    var isSaveLocked by remember { mutableStateOf(false) }
    var selectedChartDate by rememberSaveable { mutableStateOf<String?>(null) }

    DisposableEffect(lifecycleOwner, dateManuallyPicked) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !dateManuallyPicked) {
                dateIso = dateToIso(LocalDate.now())
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val revCostOutcome = computeRevenueCostOutcome(parseMoney(revenueDigits), parseMoney(costDigits))

    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("business_list"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "month_selector") {
            MonthSelector(
                month = state.selectedMonth,
                onPrevious = onPreviousMonth,
                onNext = onNextMonth,
                onTitleClick = onJumpToCurrentMonth,
            )
        }

        if (state.hasPendingWrites) {
            item(key = "pending_banner") {
                PendingWritesBanner()
            }
        }

        item(key = "net_profit_card") {
            val summary = state.summary
            val hideNetValue = state.isLoadingTransactions ||
                state.transactionsError != null ||
                state.isWaitingForNetwork
            val netColor = when {
                hideNetValue -> TextPrimary
                summary.laiRong > 0 -> IncomeGreen
                summary.laiRong < 0 -> ExpenseRed
                else -> TextPrimary
            }
            SectionCard(modifier = Modifier.testTag("business_summary_card")) {
                Text(
                    text = "Lãi ròng tháng",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (hideNetValue) "—" else formatSigned(summary.laiRong),
                    style = MaterialTheme.typography.displaySmall,
                    color = netColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("business_net_amount"),
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = if (hideNetValue) {
                        "Lời — · Lỗ —"
                    } else {
                        "Lời ${formatMoney(summary.loi)} · Lỗ ${formatMoney(summary.lo)}"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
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
                        text = "+ Ghi lời/lỗ",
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
                            Text(
                                text = "Thu gọn",
                                color = TextSecondary,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    SegmentedChoiceRow(
                        options = listOf(
                            "Doanh thu - Vốn" to BrandPrimary,
                            "Nhập thẳng lời/lỗ" to BrandPrimary,
                        ),
                        selectedIndex = modeIndex,
                        onSelect = {
                            modeIndex = it
                            revCostError = null
                            amountError = null
                        },
                        testTagPrefix = "business_mode",
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    if (modeIndex == 0) {
                        MoneyTextField(
                            digitsValue = revenueDigits,
                            onDigitsChange = {
                                revenueDigits = it
                                revCostError = null
                            },
                            label = "Doanh thu",
                            testTag = "business_revenue_input",
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        MoneyTextField(
                            digitsValue = costDigits,
                            onDigitsChange = {
                                costDigits = it
                                revCostError = null
                            },
                            label = "Vốn",
                            testTag = "business_cost_input",
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        when (revCostOutcome) {
                            is RevenueCostOutcome.Profit -> Text(
                                text = "Lời ${formatMoney(revCostOutcome.amount)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = IncomeGreen,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            is RevenueCostOutcome.Loss -> Text(
                                text = "Lỗ ${formatMoney(revCostOutcome.amount)}",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = ExpenseRed,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            RevenueCostOutcome.BreakEven -> Text(
                                text = "Hòa vốn, không có gì để ghi",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = WarningOrange,
                                modifier = Modifier.testTag("business_rev_cost_preview"),
                            )
                            RevenueCostOutcome.BothZero -> Unit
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
                        SegmentedChoiceRow(
                            options = listOf(
                                "Lời" to IncomeGreen,
                                "Lỗ" to ExpenseRed,
                            ),
                            selectedIndex = choiceIndex,
                            onSelect = { choiceIndex = it },
                            testTagPrefix = "business_type",
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        MoneyTextField(
                            digitsValue = amountDigits,
                            onDigitsChange = {
                                amountDigits = it
                                amountError = null
                            },
                            label = "Số tiền",
                            errorText = amountError,
                            testTag = "business_amount_input",
                        )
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
                    DateSelectorField(
                        dateIso = dateIso,
                        onDateSelected = {
                            dateIso = it
                            dateManuallyPicked = true
                        },
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Button(
                        enabled = !isSaveLocked,
                        onClick = {
                            if (isSaveLocked) return@Button
                            val idToUse = pendingDocId
                            if (modeIndex == 0) {
                                when (revCostOutcome) {
                                    RevenueCostOutcome.BothZero -> {
                                        revCostError = "Nhập doanh thu hoặc vốn lớn hơn 0"
                                        return@Button
                                    }
                                    RevenueCostOutcome.BreakEven -> {
                                        revCostError = "Hòa vốn, không có gì để ghi"
                                        return@Button
                                    }
                                    is RevenueCostOutcome.Profit -> {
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
                                    is RevenueCostOutcome.Loss -> {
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
                            } else {
                                val parsed = parseMoney(amountDigits)
                                if (parsed <= 0L) {
                                    amountError = "Nhập số tiền lớn hơn 0"
                                    return@Button
                                }
                                isSaveLocked = true
                                val type = if (choiceIndex == 0) TxType.LAI else TxType.LO
                                onQuickSave(idToUse, type, parsed, note, dateIso, null, null)
                                amountDigits = ""
                                amountError = null
                            }
                            note = ""
                            dateManuallyPicked = false
                            dateIso = dateToIso(LocalDate.now())
                            pendingDocId = newQuickId()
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

        item(key = "reminder") {
            Text(
                text = "Dùng \"Doanh thu - Vốn\" để tự tính lãi/lỗ, hoặc \"Nhập thẳng lời/lỗ\" sau khi đã trừ vốn. Đừng ghi lại ở Thu/Chi.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }

        when {
            state.transactionsError != null -> {
                item(key = "error") {
                    ErrorStateView(
                        message = state.transactionsError,
                        onRetry = onRetry,
                    )
                }
            }
            state.isLoadingTransactions -> {
                item(key = "loading") {
                    LoadingStateView()
                }
            }
            state.isWaitingForNetwork -> {
                item(key = "waiting_network") {
                    ErrorStateView(
                        message = "Đang chờ kết nối mạng…",
                        onRetry = onRetry,
                    )
                }
            }
            state.businessGroups.isEmpty() -> {
                item(key = "empty") {
                    EmptyMessageCard(message = "Chưa có ghi chép kinh doanh trong tháng.")
                }
            }
            else -> {
                items(
                    items = state.businessGroups,
                    key = { group -> group.date },
                ) { group ->
                    val expanded = state.businessExpandedDates.contains(group.date)
                    val netColor = when {
                        group.net > 0 -> IncomeGreen
                        group.net < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    SectionCard(
                        modifier = Modifier.testTag("business_day_${group.date}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { onToggleDate(group.date) },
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
                                Text(
                                    text = "Lời ${formatMoney(group.profit)} · Lỗ ${formatMoney(group.loss)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = formatSigned(group.net),
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                color = netColor,
                                maxLines = 1,
                                softWrap = false,
                            )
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
                                Spacer(modifier = Modifier.height(8.dp))
                                group.items.forEach { tx ->
                                    HorizontalDivider(color = DividerColor)
                                    TransactionRow(
                                        tx = tx,
                                        onClick = { onTransactionClick(tx) },
                                        showDate = false,
                                        verticalPaddingDp = 6,
                                        modifier = Modifier.testTag("business_tx_${tx.id}"),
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
            text = "7 ngày gần nhất",
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
        )
        Spacer(modifier = Modifier.height(10.dp))

        when {
            errorMessage != null -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
            }
            isWaitingForNetwork -> {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "—",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                    )
                    TextButton(
                        onClick = onRetry,
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(text = "Thử lại", color = BrandPrimary)
                    }
                }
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
                val maxAbs = points.maxOfOrNull { abs(it.net) }?.coerceAtLeast(1L) ?: 1L
                val selectedPoint = points.firstOrNull { it.dateIso == selectedDateIso }
                if (selectedPoint != null && selectedPoint.hasData) {
                    val color = when {
                        selectedPoint.net > 0 -> IncomeGreen
                        selectedPoint.net < 0 -> ExpenseRed
                        else -> TextPrimary
                    }
                    Text(
                        text = "${formatDateVn(selectedPoint.dateIso)}: ${formatSigned(selectedPoint.net)}",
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
                            // Upper half (profit)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(halfBarMaxHeight),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                if (point.hasData && point.net > 0L) {
                                    Box(
                                        modifier = Modifier
                                            .width(20.dp)
                                            .height(barHeight)
                                            .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                            .background(IncomeGreen),
                                    )
                                }
                            }
                            // Zero baseline
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.dp)
                                    .background(DividerColor),
                            )
                            // Lower half (loss)
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(halfBarMaxHeight),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                if (point.hasData && point.net < 0L) {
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
