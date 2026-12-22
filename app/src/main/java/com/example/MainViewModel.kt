package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExtraRepository
import com.example.data.MoneyRepository
import com.example.logic.buildBusiness7DayPoints
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeDailyAllowance
import com.example.logic.computeDebtSummary
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthComparison
import com.example.logic.computeMonthlySummary
import com.example.logic.dateToIso
import com.example.logic.groupBusinessByDate
import com.example.logic.isRecurringDue
import com.example.logic.parseIsoDate
import com.example.logic.sortTransactionsNewestFirst
import com.example.model.AppTab
import com.example.model.Business7DayPoint
import com.example.model.Categories
import com.example.model.CategoryBreakdown
import com.example.model.DailyAllowance
import com.example.model.DailyBusinessGroup
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.DebtSummary
import com.example.model.LimitStatus
import com.example.model.MonthComparison
import com.example.model.MonthlySummary
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.Transaction
import com.example.model.TransactionFormRequest
import com.example.model.TxType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

sealed interface CarryState {
    val lastAmount: Long?

    data class Loading(override val lastAmount: Long? = null) : CarryState
    data class Success(val amount: Long) : CarryState {
        override val lastAmount: Long get() = amount
    }
    data class Error(override val lastAmount: Long? = null) : CarryState
}

sealed interface ProfileState {
    data object Loading : ProfileState
    data object NeedsName : ProfileState
    data class Ready(val name: String) : ProfileState
    data object Error : ProfileState
}

data class UiMessage(
    val text: String,
    val actionLabel: String? = null,
    val undoTxId: String? = null,
)

data class MainUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val today: LocalDate = LocalDate.now(),
    val selectedTab: AppTab = AppTab.OVERVIEW,
    val profileState: ProfileState = ProfileState.Loading,
    val isLoadingTransactions: Boolean = true,
    val transactionsError: String? = null,
    val transactions: List<Transaction> = emptyList(),
    val hasPendingWrites: Boolean = false,
    val isFromCache: Boolean = false,
    val carryState: CarryState = CarryState.Loading(),
    val monthlyLimit: Long? = null,
    val formRequest: TransactionFormRequest? = null,
    val businessExpandedDates: Set<String> = emptySet(),
    // Prompt 3: Quick templates
    val templates: List<QuickTemplate> = emptyList(),
    val isTemplatesLoaded: Boolean = false,
    // Prompt 5: 7-day business chart
    val business7DayTransactions: List<Transaction> = emptyList(),
    val isLoadingBusiness7Days: Boolean = true,
    val isBusiness7DaysFromCache: Boolean = false,
    val business7DaysError: String? = null,
    // Prompt 6: Previous month comparison
    val previousMonthTransactions: List<Transaction>? = null,
    val isLoadingPreviousMonth: Boolean = false,
    val previousMonthError: Boolean = false,
    // Prompt 7: Recurring items
    val recurringItems: List<RecurringItem> = emptyList(),
    val isRecurringLoaded: Boolean = false,
    // Prompt 8: Debts ledger
    val debts: List<DebtItem> = emptyList(),
    val isDebtsLoaded: Boolean = false,
    val isDebtsFromCache: Boolean = false,
    val debtsError: String? = null,
    val isDebtScreenOpen: Boolean = false,
) {
    val isWaitingForNetwork: Boolean
        get() = !isLoadingTransactions &&
            transactionsError == null &&
            isFromCache &&
            transactions.isEmpty() &&
            !hasPendingWrites

    val summary: MonthlySummary
        get() = computeMonthlySummary(
            transactions = transactions,
            carry = carryState.lastAmount,
        )

    val categoryBreakdown: List<CategoryBreakdown>
        get() = computeCategoryBreakdown(transactions)

    val recentTransactions: List<Transaction>
        get() = sortTransactionsNewestFirst(transactions).take(5)

    val businessGroups: List<DailyBusinessGroup>
        get() = groupBusinessByDate(transactions)

    val limitStatus: LimitStatus?
        get() = computeLimitStatus(spent = summary.chi, limit = monthlyLimit)

    val dailyAllowance: DailyAllowance?
        get() = computeDailyAllowance(
            spent = summary.chi,
            limit = monthlyLimit,
            selectedMonth = selectedMonth,
            today = today,
        )

    val business7DayPoints: List<Business7DayPoint>
        get() = buildBusiness7DayPoints(business7DayTransactions, today = today)

    val monthComparison: MonthComparison?
        get() {
            val prev = previousMonthTransactions ?: return null
            if (isLoadingTransactions || transactionsError != null || isWaitingForNetwork) return null
            return computeMonthComparison(
                currentMonthTxs = transactions,
                previousMonthTxs = prev,
                selectedMonth = selectedMonth,
                today = today,
            )
        }

    val dueRecurringItems: List<RecurringItem>
        get() = recurringItems.filter { isRecurringDue(it, today = today) }

    val isBusiness7DaysWaitingForNetwork: Boolean
        get() = !isLoadingBusiness7Days &&
            business7DaysError == null &&
            isBusiness7DaysFromCache &&
            business7DayTransactions.isEmpty()

    val isDebtsWaitingForNetwork: Boolean
        get() = isDebtsLoaded &&
            debtsError == null &&
            isDebtsFromCache &&
            debts.isEmpty()

    val debtSummary: DebtSummary?
        get() = if (!isDebtsLoaded || debtsError != null || isDebtsWaitingForNetwork) null else computeDebtSummary(debts)
}

class MainViewModel(
    private val repository: MoneyRepository,
    private val extraRepository: ExtraRepository,
    private val currentUserId: String,
    private val onEntryRecorded: () -> Unit = {},
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<UiMessage>(extraBufferCapacity = 16)
    val messages: SharedFlow<UiMessage> = _messages.asSharedFlow()

    private var profileListenerJob: Job? = null
    private var txListenerJob: Job? = null
    private var limitListenerJob: Job? = null
    private var carryJob: Job? = null
    private var templatesListenerJob: Job? = null
    private var recurringListenerJob: Job? = null
    private var debtsListenerJob: Job? = null
    private var business7DaysListenerJob: Job? = null
    private var prevMonthJob: Job? = null

    private var carryRequestToken: Long = 0L
    private var prevMonthRequestToken: Long = 0L
    private var wasPendingWrites: Boolean = false
    private var lastObservedToday: LocalDate = LocalDate.now()

    @Volatile
    private var isShutDown: Boolean = false

    init {
        startProfileObservation()
        startTemplatesObservation()
        startRecurringObservation()
        startDebtsObservation()
        startBusiness7DaysObservation(lastObservedToday)
        startMonthObservation(_uiState.value.selectedMonth)
    }

    private fun emitText(text: String) {
        _messages.tryEmit(UiMessage(text))
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab) }
    }

    fun openDebtScreen() {
        _uiState.update { it.copy(isDebtScreenOpen = true) }
    }

    fun closeDebtScreen() {
        _uiState.update { it.copy(isDebtScreenOpen = false) }
    }

    fun previousMonth() {
        changeMonth(_uiState.value.selectedMonth.minusMonths(1))
    }

    fun nextMonth() {
        changeMonth(_uiState.value.selectedMonth.plusMonths(1))
    }

    fun jumpToCurrentMonth() {
        changeMonth(YearMonth.now())
    }

    fun changeMonth(month: YearMonth) {
        if (month == _uiState.value.selectedMonth) return
        wasPendingWrites = false
        _uiState.update {
            it.copy(
                selectedMonth = month,
                isLoadingTransactions = true,
                transactionsError = null,
                transactions = emptyList(),
                hasPendingWrites = false,
                isFromCache = false,
                carryState = CarryState.Loading(lastAmount = null),
                monthlyLimit = null,
                businessExpandedDates = emptySet(),
                previousMonthTransactions = null,
                isLoadingPreviousMonth = true,
                previousMonthError = false,
            )
        }
        startMonthObservation(month)
    }

    fun retryLoad() {
        val month = _uiState.value.selectedMonth
        val currentCarry = _uiState.value.carryState.lastAmount
        _uiState.update {
            it.copy(
                isLoadingTransactions = true,
                transactionsError = null,
                carryState = CarryState.Loading(lastAmount = currentCarry),
            )
        }
        startMonthObservation(month)
    }

    fun retryProfile() {
        _uiState.update { it.copy(profileState = ProfileState.Loading) }
        startProfileObservation()
    }

    fun retryBusiness7Days() {
        startBusiness7DaysObservation(LocalDate.now())
    }

    fun retryPreviousMonth() {
        loadPreviousMonth(_uiState.value.selectedMonth)
    }

    fun retryDebts() {
        startDebtsObservation()
    }

    fun saveProfileName(name: String) {
        val trimmed = name.trim().take(Categories.MAX_PROFILE_NAME_LENGTH)
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(profileState = ProfileState.Ready(trimmed)) }
        emitText("Đã ghi, đang chờ đồng bộ")
        repository.saveProfileName(
            userId = currentUserId,
            name = trimmed,
            onSuccess = { emitText("Đã lưu tên hiển thị") },
            onFailure = { emitText("Không lưu được tên") },
        )
    }

    fun refreshCarry() {
        if (isShutDown) return
        loadCarry(_uiState.value.selectedMonth)
    }

    fun onAppResume() {
        if (isShutDown) return
        val now = LocalDate.now()
        if (now != lastObservedToday) {
            lastObservedToday = now
            _uiState.update { it.copy(today = now) }
            startBusiness7DaysObservation(now)
            loadPreviousMonth(_uiState.value.selectedMonth)
        }
        refreshCarry()
    }

    private fun startProfileObservation() {
        if (isShutDown) return
        profileListenerJob?.cancel()
        profileListenerJob = viewModelScope.launch {
            repository.observeProfileName(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        if (state.profileState is ProfileState.Ready) state
                        else state.copy(profileState = ProfileState.Error)
                    }
                }
                .collect { snapshot ->
                    _uiState.update { state ->
                        when {
                            snapshot.name != null -> state.copy(
                                profileState = ProfileState.Ready(snapshot.name)
                            )
                            !snapshot.isFromCache -> state.copy(
                                profileState = ProfileState.NeedsName
                            )
                            else -> state
                        }
                    }
                }
        }
    }

    private fun startTemplatesObservation() {
        if (isShutDown) return
        templatesListenerJob?.cancel()
        templatesListenerJob = viewModelScope.launch {
            extraRepository.observeTemplates(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { items ->
                    _uiState.update { it.copy(templates = items, isTemplatesLoaded = true) }
                }
        }
    }

    private fun startRecurringObservation() {
        if (isShutDown) return
        recurringListenerJob?.cancel()
        recurringListenerJob = viewModelScope.launch {
            extraRepository.observeRecurring(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { items ->
                    _uiState.update { it.copy(recurringItems = items, isRecurringLoaded = true) }
                }
        }
    }

    private fun startDebtsObservation() {
        if (isShutDown) return
        debtsListenerJob?.cancel()
        _uiState.update { it.copy(debtsError = null) }
        debtsListenerJob = viewModelScope.launch {
            extraRepository.observeDebts(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(debtsError = "Không tải được sổ nợ.") }
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            debts = snapshot.debts,
                            isDebtsLoaded = true,
                            isDebtsFromCache = snapshot.isFromCache,
                            debtsError = null,
                        )
                    }
                }
        }
    }

    private fun startBusiness7DaysObservation(today: LocalDate) {
        if (isShutDown) return
        business7DaysListenerJob?.cancel()
        _uiState.update {
            it.copy(today = today, isLoadingBusiness7Days = true, business7DaysError = null)
        }
        business7DaysListenerJob = viewModelScope.launch {
            extraRepository.observeBusiness7Days(currentUserId, today)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update {
                        it.copy(
                            isLoadingBusiness7Days = false,
                            business7DaysError = "Không tải được dữ liệu 7 ngày.",
                        )
                    }
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            business7DayTransactions = snapshot.transactions,
                            isLoadingBusiness7Days = false,
                            isBusiness7DaysFromCache = snapshot.isFromCache,
                            business7DaysError = null,
                        )
                    }
                }
        }
    }

    private fun startMonthObservation(month: YearMonth) {
        if (isShutDown) return
        txListenerJob?.cancel()
        txListenerJob = viewModelScope.launch {
            repository.observeMonthTransactions(currentUserId, month)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingTransactions = false,
                            transactionsError = "Không tải được dữ liệu. Kiểm tra mạng.",
                        )
                    }
                }
                .collect { snapshot ->
                    val finishedPendingSync = wasPendingWrites && !snapshot.hasPendingWrites
                    wasPendingWrites = snapshot.hasPendingWrites
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingTransactions = false,
                            transactionsError = null,
                            transactions = snapshot.transactions,
                            hasPendingWrites = snapshot.hasPendingWrites,
                            isFromCache = snapshot.isFromCache,
                        )
                    }
                    if (finishedPendingSync) {
                        loadCarry(month)
                    }
                }
        }

        limitListenerJob?.cancel()
        limitListenerJob = viewModelScope.launch {
            repository.observeLimit(currentUserId, month)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { limit ->
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(monthlyLimit = limit)
                    }
                }
        }

        loadCarry(month)
        loadPreviousMonth(month)
    }

    private fun loadCarry(month: YearMonth) {
        if (isShutDown) return
        val token = ++carryRequestToken
        val previousForSameMonth = if (_uiState.value.selectedMonth == month) {
            _uiState.value.carryState.lastAmount
        } else {
            null
        }
        carryJob?.cancel()
        carryJob = viewModelScope.launch {
            val result = repository.fetchCarry(currentUserId, month)
            if (token != carryRequestToken || _uiState.value.selectedMonth != month) return@launch
            result.fold(
                onSuccess = { amount ->
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(carryState = CarryState.Success(amount))
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(carryState = CarryState.Error(lastAmount = previousForSameMonth))
                    }
                },
            )
        }
    }

    private fun loadPreviousMonth(month: YearMonth) {
        if (isShutDown) return
        val token = ++prevMonthRequestToken
        prevMonthJob?.cancel()
        _uiState.update {
            if (it.selectedMonth != month) it
            else it.copy(isLoadingPreviousMonth = true, previousMonthError = false)
        }
        prevMonthJob = viewModelScope.launch {
            val result = extraRepository.fetchMonthTransactionsOnce(currentUserId, month.minusMonths(1))
            if (token != prevMonthRequestToken || _uiState.value.selectedMonth != month) return@launch
            result.fold(
                onSuccess = { items ->
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            previousMonthTransactions = items,
                            isLoadingPreviousMonth = false,
                            previousMonthError = false,
                        )
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingPreviousMonth = false,
                            previousMonthError = true,
                        )
                    }
                },
            )
        }
    }

    fun openAddForm() {
        val id = repository.newTransactionId(currentUserId)
        val today = LocalDate.now()
        val selectedMonth = _uiState.value.selectedMonth
        val defaultDate = if (YearMonth.from(today) == selectedMonth) today else selectedMonth.atDay(1)
        _uiState.update {
            it.copy(
                formRequest = TransactionFormRequest(
                    txId = id,
                    isEdit = false,
                    initialType = TxType.CHI,
                    initialCategory = Categories.CHI.first(),
                    initialDate = dateToIso(defaultDate),
                    initialCreatedAt = 0L,
                )
            )
        }
    }

    fun openEditForm(tx: Transaction) {
        if (tx.id.isBlank()) return
        _uiState.update {
            it.copy(
                formRequest = TransactionFormRequest(
                    txId = tx.id,
                    isEdit = true,
                    initialType = tx.txType,
                    initialAmount = tx.amount,
                    initialCategory = tx.category,
                    initialNote = tx.note,
                    initialDate = tx.date,
                    initialCreatedAt = tx.createdAt,
                    initialRevenue = tx.revenue,
                    initialCost = tx.cost,
                )
            )
        }
    }

    fun closeForm() {
        _uiState.update { it.copy(formRequest = null) }
    }

    fun saveTransaction(
        txId: String,
        isEdit: Boolean,
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        dateIso: String,
        revenue: Long? = null,
        cost: Long? = null,
        closeAfterTrigger: Boolean = true,
    ) {
        val selectedMonth = _uiState.value.selectedMonth
        val txMonth = YearMonth.from(parseIsoDate(dateIso))
        val monthSuffix = if (txMonth != selectedMonth) {
            " vào tháng ${txMonth.monthValue.toString().padStart(2, '0')}/${txMonth.year}"
        } else {
            ""
        }
        val pendingFeedback = "Đã ghi$monthSuffix, đang chờ đồng bộ"
        val confirmedFeedback = when {
            txMonth != selectedMonth -> "Đã lưu vào tháng ${txMonth.monthValue.toString().padStart(2, '0')}/${txMonth.year}"
            isEdit -> "Đã cập nhật giao dịch"
            else -> "Đã lưu giao dịch"
        }

        if (closeAfterTrigger) {
            _uiState.update { it.copy(formRequest = null) }
        }
        emitText(pendingFeedback)
        onEntryRecorded()

        repository.saveTransaction(
            userId = currentUserId,
            txId = txId,
            isEdit = isEdit,
            type = type,
            amount = amount,
            category = category,
            note = note,
            dateIso = dateIso,
            revenue = revenue,
            cost = cost,
            onSuccess = {
                emitText(confirmedFeedback)
                refreshCarry()
                if (txMonth == selectedMonth.minusMonths(1)) {
                    loadPreviousMonth(selectedMonth)
                }
            },
            onFailure = { emitText("Không lưu được") },
        )
    }

    fun deleteTransaction(txId: String) {
        _uiState.update { it.copy(formRequest = null) }
        emitText("Đã ghi, đang chờ đồng bộ")
        repository.deleteTransaction(
            userId = currentUserId,
            txId = txId,
            onSuccess = {
                emitText("Đã xóa giao dịch")
                refreshCarry()
                loadPreviousMonth(_uiState.value.selectedMonth)
            },
            onFailure = { emitText("Không xóa được") },
        )
    }

    fun newQuickBusinessId(): String = repository.newTransactionId(currentUserId)

    // --- Quick Templates (Prompt 3) ---

    fun quickLogTemplate(template: QuickTemplate) {
        val today = LocalDate.now()
        val todayIso = dateToIso(today)
        val todayMonth = YearMonth.from(today)
        val selectedMonth = _uiState.value.selectedMonth
        val txId = repository.newTransactionId(currentUserId)
        val monthNote = if (todayMonth != selectedMonth) {
            " vào tháng ${todayMonth.monthValue.toString().padStart(2, '0')}/${todayMonth.year}"
        } else {
            ""
        }
        onEntryRecorded()
        _messages.tryEmit(
            UiMessage(
                text = "Đã ghi \"${template.name}\"$monthNote",
                actionLabel = "Hoàn tác",
                undoTxId = txId,
            )
        )
        repository.saveTransaction(
            userId = currentUserId,
            txId = txId,
            isEdit = false,
            type = template.txType,
            amount = template.amount,
            category = template.category,
            note = template.name,
            dateIso = todayIso,
            onSuccess = { refreshCarry() },
            onFailure = { emitText("Không lưu được") },
        )
    }

    fun undoQuickTemplate(txId: String) {
        repository.deleteTransaction(
            userId = currentUserId,
            txId = txId,
            onSuccess = {
                emitText("Đã hoàn tác")
                refreshCarry()
            },
            onFailure = { emitText("Không hoàn tác được") },
        )
    }

    fun saveTemplate(
        tplId: String?,
        name: String,
        type: TxType,
        amount: Long,
        category: String,
    ) {
        val isEdit = !tplId.isNullOrBlank()
        val idToUse = if (isEdit) tplId!! else extraRepository.newTemplateId(currentUserId)
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.saveTemplate(
            userId = currentUserId,
            tplId = idToUse,
            isEdit = isEdit,
            name = name,
            type = type,
            amount = amount,
            category = category,
            onSuccess = { emitText(if (isEdit) "Đã cập nhật mẫu" else "Đã lưu mẫu") },
            onFailure = { emitText("Không lưu được mẫu") },
        )
    }

    fun deleteTemplate(tplId: String) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.deleteTemplate(
            userId = currentUserId,
            tplId = tplId,
            onSuccess = { emitText("Đã xóa mẫu") },
            onFailure = { emitText("Không xóa được mẫu") },
        )
    }

    // --- Recurring Items (Prompt 7) ---

    fun saveRecurring(
        recId: String?,
        name: String,
        type: TxType,
        amount: Long,
        category: String,
        dayOfMonth: Int,
        lastDoneMonth: String,
    ) {
        val isEdit = !recId.isNullOrBlank()
        val idToUse = if (isEdit) recId!! else extraRepository.newRecurringId(currentUserId)
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.saveRecurring(
            userId = currentUserId,
            recId = idToUse,
            isEdit = isEdit,
            name = name,
            type = type,
            amount = amount,
            category = category,
            dayOfMonth = dayOfMonth,
            lastDoneMonth = lastDoneMonth,
            onSuccess = { emitText(if (isEdit) "Đã cập nhật khoản cố định" else "Đã lưu khoản cố định") },
            onFailure = { emitText("Không lưu được khoản cố định") },
        )
    }

    fun deleteRecurring(recId: String) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.deleteRecurring(
            userId = currentUserId,
            recId = recId,
            onSuccess = { emitText("Đã xóa khoản cố định") },
            onFailure = { emitText("Không xóa được khoản cố định") },
        )
    }

    fun confirmRecurring(item: RecurringItem, amount: Long) {
        val today = LocalDate.now()
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.confirmRecurring(
            userId = currentUserId,
            item = item,
            amount = amount,
            today = today,
            onSuccess = {
                onEntryRecorded()
                emitText("Đã ghi \"${item.name}\"")
                refreshCarry()
            },
            onAlreadyExists = {
                emitText("Khoản này đã được ghi trong tháng")
                refreshCarry()
            },
            onFailure = { emitText("Không ghi được khoản cố định") },
        )
    }

    fun skipRecurringMonth(item: RecurringItem) {
        val currentMonth = YearMonth.from(LocalDate.now())
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.skipRecurringMonth(
            userId = currentUserId,
            recId = item.id,
            month = currentMonth,
            onSuccess = { emitText("Đã bỏ qua tháng này") },
            onFailure = { emitText("Không cập nhật được") },
        )
    }

    // --- Debts Ledger (Prompt 8) ---

    fun checkDebtHasTransaction(debtId: String, onResult: (Boolean) -> Unit) {
        extraRepository.hasDebtTransaction(currentUserId, debtId, onResult)
    }

    fun saveDebt(
        debtId: String?,
        direction: DebtDirection,
        person: String,
        amount: Long,
        note: String,
        dateIso: String,
        paid: Boolean,
        paidDate: String?,
    ) {
        val isEdit = !debtId.isNullOrBlank()
        val idToUse = if (isEdit) debtId!! else extraRepository.newDebtId(currentUserId)
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.saveDebt(
            userId = currentUserId,
            debtId = idToUse,
            isEdit = isEdit,
            direction = direction,
            person = person,
            amount = amount,
            note = note,
            dateIso = dateIso,
            paid = paid,
            paidDate = paidDate,
            onSuccess = { updatedLinkedTx ->
                if (updatedLinkedTx) {
                    refreshCarry()
                }
                emitText(if (isEdit) "Đã cập nhật khoản nợ" else "Đã lưu khoản nợ")
            },
            onFailure = { emitText("Không lưu được khoản nợ") },
        )
    }

    fun deleteDebt(debtId: String, deleteLinkedTx: Boolean) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.deleteDebt(
            userId = currentUserId,
            debtId = debtId,
            deleteLinkedTx = deleteLinkedTx,
            onSuccess = {
                if (deleteLinkedTx) {
                    refreshCarry()
                }
                emitText("Đã xóa khoản nợ")
            },
            onFailure = { emitText("Không xóa được khoản nợ") },
        )
    }

    fun markDebtPaid(debt: DebtItem, recordTransaction: Boolean) {
        val paidDateIso = dateToIso(LocalDate.now())
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.markDebtPaid(
            userId = currentUserId,
            debt = debt,
            paidDateIso = paidDateIso,
            recordTransaction = recordTransaction,
            onSuccess = {
                if (recordTransaction) {
                    onEntryRecorded()
                    refreshCarry()
                }
                emitText("Đã đánh dấu đã trả")
            },
            onFailure = { emitText("Không cập nhật được khoản nợ") },
        )
    }

    fun unmarkDebtPaid(debt: DebtItem) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.unmarkDebtPaid(
            userId = currentUserId,
            debtId = debt.id,
            onSuccess = {
                refreshCarry()
                emitText("Đã bỏ đánh dấu đã trả")
            },
            onFailure = { emitText("Không cập nhật được khoản nợ") },
        )
    }

    // --- Monthly Limit ---

    fun saveMonthlyLimit(month: YearMonth, amount: Long?) {
        emitText("Đã ghi, đang chờ đồng bộ")
        if (amount == null || amount <= 0L) {
            repository.deleteLimit(
                userId = currentUserId,
                month = month,
                onSuccess = { emitText("Đã xóa hạn mức") },
                onFailure = { emitText("Không lưu được") },
            )
        } else {
            repository.saveLimit(
                userId = currentUserId,
                month = month,
                amount = amount,
                onSuccess = { emitText("Đã lưu hạn mức") },
                onFailure = { emitText("Không lưu được") },
            )
        }
    }

    fun toggleBusinessDate(date: String) {
        _uiState.update { state ->
            val updated = state.businessExpandedDates.toMutableSet()
            if (!updated.add(date)) {
                updated.remove(date)
            }
            state.copy(businessExpandedDates = updated)
        }
    }

    fun shutdown() {
        isShutDown = true
        cancelActiveJobs()
    }

    private fun cancelActiveJobs() {
        profileListenerJob?.cancel()
        txListenerJob?.cancel()
        limitListenerJob?.cancel()
        carryJob?.cancel()
        templatesListenerJob?.cancel()
        recurringListenerJob?.cancel()
        debtsListenerJob?.cancel()
        business7DaysListenerJob?.cancel()
        prevMonthJob?.cancel()
    }

    override fun onCleared() {
        super.onCleared()
        isShutDown = true
        cancelActiveJobs()
    }
}
