package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MoneyRepository
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthlySummary
import com.example.logic.dateToIso
import com.example.logic.groupBusinessByDate
import com.example.logic.parseIsoDate
import com.example.logic.sortTransactionsNewestFirst
import com.example.model.AppTab
import com.example.model.Categories
import com.example.model.CategoryBreakdown
import com.example.model.DailyBusinessGroup
import com.example.model.LimitStatus
import com.example.model.MonthlySummary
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

data class MainUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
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
}

class MainViewModel(
    private val repository: MoneyRepository,
    private val currentUserId: String,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var profileListenerJob: Job? = null
    private var txListenerJob: Job? = null
    private var limitListenerJob: Job? = null
    private var carryJob: Job? = null
    private var carryRequestToken: Long = 0L
    private var wasPendingWrites: Boolean = false

    init {
        startProfileObservation()
        startMonthObservation(_uiState.value.selectedMonth)
    }

    fun selectTab(tab: AppTab) {
        _uiState.update { it.copy(selectedTab = tab) }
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

    fun saveProfileName(name: String) {
        val trimmed = name.trim().take(Categories.MAX_PROFILE_NAME_LENGTH)
        if (trimmed.isEmpty()) return
        // Optimistically update UI so user proceeds smoothly even on flaky connections.
        _uiState.update { it.copy(profileState = ProfileState.Ready(trimmed)) }
        _messages.tryEmit("Đã lưu tên hiển thị")
        repository.saveProfileName(
            userId = currentUserId,
            name = trimmed,
            onSuccess = {},
            onFailure = { _messages.tryEmit("Không lưu được tên") },
        )
    }

    fun refreshCarry() {
        loadCarry(_uiState.value.selectedMonth)
    }

    private fun startProfileObservation() {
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
                .collect { name ->
                    _uiState.update { state ->
                        state.copy(
                            profileState = if (name != null) {
                                ProfileState.Ready(name)
                            } else {
                                ProfileState.NeedsName
                            }
                        )
                    }
                }
        }
    }

    private fun startMonthObservation(month: YearMonth) {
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
                    // Recalculate carry automatically once offline pending writes finish syncing.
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
    }

    private fun loadCarry(month: YearMonth) {
        val token = ++carryRequestToken
        val previousForSameMonth = if (_uiState.value.selectedMonth == month) {
            _uiState.value.carryState.lastAmount
        } else {
            null
        }
        carryJob?.cancel()
        carryJob = viewModelScope.launch {
            val result = repository.fetchCarry(currentUserId, month)
            // Ignore late results from an older month or superseded refresh.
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

    fun openAddForm() {
        val id = repository.newTransactionId(currentUserId)
        val today = LocalDate.now()
        val selectedMonth = _uiState.value.selectedMonth
        val defaultDate = if (YearMonth.from(today) == selectedMonth) {
            today
        } else {
            selectedMonth.atDay(1)
        }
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
        closeAfterTrigger: Boolean = true,
    ) {
        val selectedMonth = _uiState.value.selectedMonth
        val txMonth = YearMonth.from(parseIsoDate(dateIso))
        val feedback = if (txMonth != selectedMonth) {
            "Đã ghi vào tháng ${txMonth.monthValue.toString().padStart(2, '0')}/${txMonth.year}"
        } else if (isEdit) {
            "Đã cập nhật giao dịch"
        } else {
            "Đã lưu giao dịch"
        }

        if (closeAfterTrigger) {
            _uiState.update { it.copy(formRequest = null) }
        }
        _messages.tryEmit(feedback)

        repository.saveTransaction(
            userId = currentUserId,
            txId = txId,
            isEdit = isEdit,
            type = type,
            amount = amount,
            category = category,
            note = note,
            dateIso = dateIso,
            onSuccess = { refreshCarry() },
            onFailure = { _messages.tryEmit("Không lưu được") },
        )
    }

    fun deleteTransaction(txId: String) {
        _uiState.update { it.copy(formRequest = null) }
        _messages.tryEmit("Đã xóa giao dịch")
        repository.deleteTransaction(
            userId = currentUserId,
            txId = txId,
            onSuccess = { refreshCarry() },
            onFailure = { _messages.tryEmit("Không xóa được") },
        )
    }

    fun newQuickBusinessId(): String = repository.newTransactionId(currentUserId)

    fun saveMonthlyLimit(month: YearMonth, amount: Long?) {
        _messages.tryEmit("Đã ghi, đang đồng bộ")
        if (amount == null || amount <= 0L) {
            repository.deleteLimit(
                userId = currentUserId,
                month = month,
                onSuccess = {},
                onFailure = { _messages.tryEmit("Không lưu được") },
            )
        } else {
            repository.saveLimit(
                userId = currentUserId,
                month = month,
                amount = amount,
                onSuccess = {},
                onFailure = { _messages.tryEmit("Không lưu được") },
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

    override fun onCleared() {
        super.onCleared()
        profileListenerJob?.cancel()
        txListenerJob?.cancel()
        limitListenerJob?.cancel()
        carryJob?.cancel()
    }
}
