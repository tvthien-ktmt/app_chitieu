package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.MoneyRepository
import com.example.logic.computeCategoryBreakdown
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthlySummary
import com.example.logic.dateToIso
import com.example.logic.groupBusinessByDate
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
    data object Loading : CarryState
    data class Success(val amount: Long) : CarryState
    data object Error : CarryState
}

data class MainUiState(
    val selectedMonth: YearMonth = YearMonth.now(),
    val selectedTab: AppTab = AppTab.OVERVIEW,
    val isLoadingTransactions: Boolean = true,
    val transactionsError: String? = null,
    val transactions: List<Transaction> = emptyList(),
    val hasPendingWrites: Boolean = false,
    val carryState: CarryState = CarryState.Loading,
    val monthlyLimit: Long? = null,
    val formRequest: TransactionFormRequest? = null,
    val businessExpandedDates: Set<String> = emptySet(),
) {
    val summary: MonthlySummary
        get() = computeMonthlySummary(
            transactions = transactions,
            carry = (carryState as? CarryState.Success)?.amount,
        )

    val categoryBreakdown: List<CategoryBreakdown>
        get() = computeCategoryBreakdown(transactions)

    val recentTransactions: List<Transaction>
        get() = transactions
            .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.id })
            .take(5)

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

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private var txListenerJob: Job? = null
    private var limitListenerJob: Job? = null
    private var carryJob: Job? = null
    private var carryRequestToken: Long = 0L

    init {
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

    fun changeMonth(month: YearMonth) {
        if (month == _uiState.value.selectedMonth) return
        _uiState.update {
            it.copy(
                selectedMonth = month,
                isLoadingTransactions = true,
                transactionsError = null,
                transactions = emptyList(),
                hasPendingWrites = false,
                carryState = CarryState.Loading,
                monthlyLimit = null,
                businessExpandedDates = emptySet(),
            )
        }
        startMonthObservation(month)
    }

    fun retryLoad() {
        val month = _uiState.value.selectedMonth
        _uiState.update {
            it.copy(
                isLoadingTransactions = true,
                transactionsError = null,
                carryState = CarryState.Loading,
            )
        }
        startMonthObservation(month)
    }

    fun refreshCarry() {
        loadCarry(_uiState.value.selectedMonth)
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
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingTransactions = false,
                            transactionsError = null,
                            transactions = snapshot.transactions,
                            hasPendingWrites = snapshot.hasPendingWrites,
                        )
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
        carryJob?.cancel()
        carryJob = viewModelScope.launch {
            val result = repository.fetchCarry(currentUserId, month)
            // Drop late results from an older month or superseded refresh.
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
                        else state.copy(carryState = CarryState.Error)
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
                )
            )
        }
    }

    fun closeForm() {
        _uiState.update { it.copy(formRequest = null) }
    }

    fun saveTransaction(
        txId: String,
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        dateIso: String,
        closeAfterTrigger: Boolean = true,
    ) {
        if (closeAfterTrigger) {
            _uiState.update { it.copy(formRequest = null) }
        }
        repository.saveTransaction(
            userId = currentUserId,
            txId = txId,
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
        repository.deleteTransaction(
            userId = currentUserId,
            txId = txId,
            onSuccess = { refreshCarry() },
            onFailure = { _messages.tryEmit("Không xóa được") },
        )
    }

    fun newQuickBusinessId(): String = repository.newTransactionId(currentUserId)

    fun saveMonthlyLimit(month: YearMonth, amount: Long?) {
        if (amount == null || amount <= 0L) {
            repository.deleteLimit(
                userId = currentUserId,
                month = month,
                onSuccess = { _messages.tryEmit("Đã xóa hạn mức chi") },
                onFailure = { _messages.tryEmit("Không lưu được") },
            )
        } else {
            repository.saveLimit(
                userId = currentUserId,
                month = month,
                amount = amount,
                onSuccess = { _messages.tryEmit("Đã lưu hạn mức chi") },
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
        txListenerJob?.cancel()
        limitListenerJob?.cancel()
        carryJob?.cancel()
    }
}
