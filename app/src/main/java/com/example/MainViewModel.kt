package com.example

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CapitalRepository
import com.example.data.ExtraRepository
import com.example.data.MoneyRepository
import com.example.data.UtilitiesRepository
import com.example.logic.buildBusiness7DayPoints
import com.example.logic.buildBusinessTimelineByDate
import com.example.logic.buildMonthCalendarCells
import com.example.logic.checkCategoryLimitWarning
import com.example.logic.computeBusinessMonthSummary
import com.example.logic.computeCategoryBreakdown
import com.example.logic.filterPersonalTransactions
import com.example.logic.computeEmergencyFundStatus
import com.example.logic.computePaydayCountdown
import com.example.logic.computeStreakStatus
import com.example.logic.resolveEmergencyFundAmount
import com.example.logic.validateCategoryName
import com.example.logic.computeDailyAllowance
import com.example.logic.computeDebtSummary
import com.example.logic.computeLimitStatus
import com.example.logic.computeMonthComparison
import com.example.logic.computeMonthlyRecap
import com.example.logic.computeMonthlySummary
import com.example.logic.computeProjectedCategorySpent
import com.example.logic.dateToIso
import com.example.logic.groupBusinessByDate
import com.example.logic.isRecurringDue
import com.example.logic.parseIsoDate
import com.example.logic.sortTransactionsNewestFirst
import com.example.logic.computeTotalSaved
import com.example.logic.computeSpendable
import com.example.logic.searchRangeStartIso
import com.example.model.AppTab
import com.example.model.Business7DayPoint
import com.example.model.BusinessFundSummary
import com.example.model.BusinessMonthSummary
import com.example.model.BusinessTimelineDay
import com.example.model.CapitalEntry
import com.example.model.CapitalFormRequest
import com.example.model.CapitalType
import com.example.model.Categories
import com.example.model.CategoryBreakdown
import com.example.model.CategoryLimitWarning
import com.example.model.CategoryLimitWarningTone
import com.example.model.DailyAllowance
import com.example.model.DailyBusinessGroup
import com.example.model.DebtDirection
import com.example.model.DebtItem
import com.example.model.DebtSummary
import com.example.model.HistoryFilter
import com.example.model.LimitStatus
import com.example.model.MonthComparison
import com.example.model.MonthlyRecap
import com.example.model.MonthlySummary
import com.example.model.CalendarDayCell
import com.example.model.EmergencyFundConfig
import com.example.model.EmergencyFundStatus
import com.example.model.PaydayCountdown
import com.example.model.QuickTemplate
import com.example.model.RecurringItem
import com.example.model.RenameCategoryProgress
import com.example.model.SavingsGoal
import com.example.model.SearchRange
import com.example.model.StreakConfig
import com.example.model.StreakStatus
import com.example.model.Transaction
import com.example.model.TransactionFormRequest
import com.example.model.TxType
import com.example.model.UserCategories
import com.example.model.WishlistItem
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

sealed interface BusinessFundState {
    val lastSummary: BusinessFundSummary?

    data class Loading(override val lastSummary: BusinessFundSummary? = null) : BusinessFundState
    data class Success(val summary: BusinessFundSummary) : BusinessFundState {
        override val lastSummary: BusinessFundSummary get() = summary
    }
    data class Error(override val lastSummary: BusinessFundSummary? = null) : BusinessFundState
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
    // Multi-month search
    val isSearchScreenOpen: Boolean = false,
    val searchRange: SearchRange = SearchRange.TWELVE_MONTHS,
    val searchResults: List<Transaction>? = null,
    val isLoadingSearch: Boolean = false,
    val searchError: String? = null,
    val searchQuery: String = "",
    val searchFilter: HistoryFilter = HistoryFilter.ALL,
    val searchMinAmountDigits: String = "",
    val searchMaxAmountDigits: String = "",
    val searchScrollIndex: Int = 0,
    val searchScrollOffset: Int = 0,
    // Savings goals
    val goals: List<SavingsGoal> = emptyList(),
    val isGoalsLoaded: Boolean = false,
    val isGoalsFromCache: Boolean = false,
    val goalsError: String? = null,
    val isGoalsScreenOpen: Boolean = false,
    // Category limits
    val categoryLimits: Map<String, Long> = emptyMap(),
    val isCategoryLimitsLoaded: Boolean = false,
    val isCategoryLimitsFromCache: Boolean = false,
    val categoryLimitsError: String? = null,
    // Monthly summary recap
    val isSummaryScreenOpen: Boolean = false,
    // #2 Custom categories
    val userCategories: UserCategories = UserCategories(),
    val isCategoriesLoaded: Boolean = false,
    val renameProgress: RenameCategoryProgress? = null,
    // #4 Note suggestions (6 months loaded once per session)
    val recentNoteTransactions: List<Transaction>? = null,
    // #5 Payday countdown
    val paydayDay: Int? = null,
    val isPaydayLoaded: Boolean = false,
    // #6 Calendar screen
    val isCalendarScreenOpen: Boolean = false,
    // #7 Wishlist
    val wishlist: List<WishlistItem> = emptyList(),
    val isWishlistLoaded: Boolean = false,
    val isWishlistFromCache: Boolean = false,
    val wishlistError: String? = null,
    val isWishlistScreenOpen: Boolean = false,
    // #8 Emergency fund
    val emergencyFundConfig: EmergencyFundConfig? = null,
    val isEmergencyFundLoaded: Boolean = false,
    val past3MonthsChi: List<Transaction>? = null,
    val isLoadingEmergencySpend: Boolean = false,
    val emergencySpendError: Boolean = false,
    // #9 Streak
    val streakConfig: StreakConfig = StreakConfig(),
    val isStreakConfigLoaded: Boolean = false,
    val streakLastExpenseDateIso: String? = null,
    val streakEarliestTxDateIso: String? = null,
    val isLoadingStreak: Boolean = false,
    val streakError: Boolean = false,
    val hasStreakData: Boolean = false,
    // Separate Business Fund (capital + all-time LAI/LO)
    val capitalEntries: List<CapitalEntry> = emptyList(),
    val isLoadingCapital: Boolean = true,
    val isCapitalFromCache: Boolean = false,
    val capitalHasPendingWrites: Boolean = false,
    val capitalError: String? = null,
    val businessFundState: BusinessFundState = BusinessFundState.Loading(),
    val capitalFormRequest: CapitalFormRequest? = null,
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

    val personalTransactions: List<Transaction>
        get() = filterPersonalTransactions(transactions)

    val recentTransactions: List<Transaction>
        get() = sortTransactionsNewestFirst(personalTransactions).take(5)

    val businessMonthSummary: BusinessMonthSummary
        get() = computeBusinessMonthSummary(transactions)

    val businessGroups: List<DailyBusinessGroup>
        get() = groupBusinessByDate(transactions)

    val businessTimelineGroups: List<BusinessTimelineDay>
        get() = buildBusinessTimelineByDate(transactions, capitalEntries)

    val isCapitalWaitingForNetwork: Boolean
        get() = !isLoadingCapital &&
            capitalError == null &&
            isCapitalFromCache &&
            capitalEntries.isEmpty() &&
            !capitalHasPendingWrites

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

    val isGoalsWaitingForNetwork: Boolean
        get() = isGoalsLoaded &&
            goalsError == null &&
            isGoalsFromCache &&
            goals.isEmpty()

    val totalSavedGoals: Long?
        get() = if (!isGoalsLoaded || goalsError != null || isGoalsWaitingForNetwork) null else computeTotalSaved(goals)

    val spendableCurrentMonth: Long?
        get() = if (selectedMonth != YearMonth.from(today)) null else computeSpendable(summary.balance, totalSavedGoals)

    val isCategoryLimitsWaitingForNetwork: Boolean
        get() = isCategoryLimitsLoaded &&
            categoryLimitsError == null &&
            isCategoryLimitsFromCache &&
            categoryLimits.isEmpty()

    val monthlyRecap: MonthlyRecap
        get() = computeMonthlyRecap(
            transactions = transactions,
            previousMonthTransactions = if (isLoadingPreviousMonth || previousMonthError) null else previousMonthTransactions,
        )

    val paydayCountdown: PaydayCountdown?
        get() = computePaydayCountdown(
            paydayDay = paydayDay,
            availableBalance = spendableCurrentMonth ?: if (selectedMonth == YearMonth.from(today)) summary.balance else null,
            today = today,
        )

    val calendarCells: List<CalendarDayCell>
        get() = buildMonthCalendarCells(
            month = selectedMonth,
            transactions = transactions,
            today = today,
        )

    val isWishlistWaitingForNetwork: Boolean
        get() = isWishlistLoaded &&
            wishlistError == null &&
            isWishlistFromCache &&
            wishlist.isEmpty()

    val emergencyFundStatus: EmergencyFundStatus
        get() {
            val cfg = emergencyFundConfig
            val goalsById = goals.associate { it.id to it.saved }
            val fundAmount = if (cfg == null) 0L else resolveEmergencyFundAmount(
                mode = cfg.fundMode,
                manualAmount = cfg.manualAmount,
                goalId = cfg.goalId,
                goalsSavedById = goalsById,
            )
            return computeEmergencyFundStatus(
                fundAmount = fundAmount,
                past3MonthsChi = past3MonthsChi,
                currentMonth = YearMonth.from(today),
            )
        }

    val streakStatus: StreakStatus?
        get() = if (!hasStreakData || streakError) null else computeStreakStatus(
            lastExpenseDateIso = streakLastExpenseDateIso,
            earliestTxDateIso = streakEarliestTxDateIso,
            previousBestDays = streakConfig.bestDays,
            today = today,
        )
}

class MainViewModel(
    private val repository: MoneyRepository,
    private val extraRepository: ExtraRepository,
    private val utilitiesRepository: UtilitiesRepository,
    private val capitalRepository: CapitalRepository,
    private val currentUserId: String,
    private val onEntryRecorded: () -> Unit = {},
    private val onWidgetTodayChiChanged: (todayChi: Long?, todayIso: String) -> Unit = { _, _ -> },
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
    private var goalsListenerJob: Job? = null
    private var searchJob: Job? = null
    private var categoryLimitsListenerJob: Job? = null
    private var categoriesListenerJob: Job? = null
    private var paydayListenerJob: Job? = null
    private var wishlistListenerJob: Job? = null
    private var emergencyFundListenerJob: Job? = null
    private var streakConfigListenerJob: Job? = null
    private var noteSuggestionsJob: Job? = null
    private var emergencySpendJob: Job? = null
    private var streakQueryJob: Job? = null
    private var renameJob: Job? = null
    private var capitalListenerJob: Job? = null
    private var businessFundJob: Job? = null

    private var carryRequestToken: Long = 0L
    private var businessFundRequestToken: Long = 0L
    private var prevMonthRequestToken: Long = 0L
    private var searchRequestToken: Long = 0L
    private var streakQueryToken: Long = 0L
    private var wasPendingWrites: Boolean = false
    private var wasCapitalPendingWrites: Boolean = false
    private var lastObservedToday: LocalDate = LocalDate.now()
    private var suggestionsFetchAttempted: Boolean = false
    private var lastLoadedEmergencyMonth: YearMonth? = null
    private var lastQueriedStreakCategories: List<String>? = null

    @Volatile
    private var isShutDown: Boolean = false

    init {
        startProfileObservation()
        startTemplatesObservation()
        startRecurringObservation()
        startDebtsObservation()
        startGoalsObservation()
        startCategoryLimitsObservation()
        startCategoriesObservation()
        startPaydayObservation()
        startWishlistObservation()
        startEmergencyFundObservation()
        startStreakConfigObservation()
        startBusiness7DaysObservation(lastObservedToday)
        startMonthObservation(_uiState.value.selectedMonth)
        loadEmergencySpendIfNeeded(YearMonth.from(lastObservedToday))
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

    fun openSummaryScreen() {
        _uiState.update { it.copy(isSummaryScreenOpen = true) }
    }

    fun closeSummaryScreen() {
        _uiState.update { it.copy(isSummaryScreenOpen = false) }
    }

    fun openCalendarScreen() {
        _uiState.update { it.copy(isCalendarScreenOpen = true) }
    }

    fun closeCalendarScreen() {
        _uiState.update { it.copy(isCalendarScreenOpen = false) }
    }

    fun openWishlistScreen() {
        _uiState.update { it.copy(isWishlistScreenOpen = true) }
    }

    fun closeWishlistScreen() {
        _uiState.update { it.copy(isWishlistScreenOpen = false) }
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
        wasCapitalPendingWrites = false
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
                capitalEntries = emptyList(),
                isLoadingCapital = true,
                isCapitalFromCache = false,
                capitalHasPendingWrites = false,
                capitalError = null,
            )
        }
        startMonthObservation(month)
    }

    fun retryLoad() {
        val month = _uiState.value.selectedMonth
        val currentCarry = _uiState.value.carryState.lastAmount
        val currentFund = _uiState.value.businessFundState.lastSummary
        _uiState.update {
            it.copy(
                isLoadingTransactions = true,
                transactionsError = null,
                carryState = CarryState.Loading(lastAmount = currentCarry),
                isLoadingCapital = true,
                capitalError = null,
                businessFundState = BusinessFundState.Loading(lastSummary = currentFund),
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

    // --- Multi-month Search ---

    fun openSearchScreen() {
        _uiState.update { it.copy(isSearchScreenOpen = true) }
        if (_uiState.value.searchResults == null && !_uiState.value.isLoadingSearch) {
            loadSearch(_uiState.value.searchRange)
        }
    }

    fun closeSearchScreen() {
        _uiState.update { it.copy(isSearchScreenOpen = false) }
    }

    fun setSearchRange(range: SearchRange) {
        if (range == _uiState.value.searchRange && _uiState.value.searchResults != null) return
        _uiState.update { it.copy(searchRange = range, searchScrollIndex = 0, searchScrollOffset = 0) }
        loadSearch(range)
    }

    fun retrySearch() {
        loadSearch(_uiState.value.searchRange)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateSearchFilter(filter: HistoryFilter) {
        _uiState.update { it.copy(searchFilter = filter) }
    }

    fun updateSearchMinAmount(digits: String) {
        _uiState.update { it.copy(searchMinAmountDigits = digits) }
    }

    fun updateSearchMaxAmount(digits: String) {
        _uiState.update { it.copy(searchMaxAmountDigits = digits) }
    }

    fun saveSearchScroll(index: Int, offset: Int) {
        _uiState.update { it.copy(searchScrollIndex = index, searchScrollOffset = offset) }
    }

    private fun loadSearch(range: SearchRange) {
        if (isShutDown) return
        val token = ++searchRequestToken
        searchJob?.cancel()
        _uiState.update { it.copy(isLoadingSearch = true, searchError = null) }
        searchJob = viewModelScope.launch {
            val startIso = searchRangeStartIso(range, LocalDate.now())
            val result = extraRepository.searchTransactionsOnce(currentUserId, startIso)
            if (token != searchRequestToken) return@launch
            result.fold(
                onSuccess = { items ->
                    _uiState.update {
                        it.copy(
                            searchResults = items,
                            isLoadingSearch = false,
                            searchError = null,
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isLoadingSearch = false,
                            searchError = "Cần có mạng để tìm",
                        )
                    }
                },
            )
        }
    }

    // --- Savings Goals ---

    fun openGoalsScreen() {
        _uiState.update { it.copy(isGoalsScreenOpen = true) }
    }

    fun closeGoalsScreen() {
        _uiState.update { it.copy(isGoalsScreenOpen = false) }
    }

    fun retryGoals() {
        startGoalsObservation()
    }

    private fun startGoalsObservation() {
        if (isShutDown) return
        goalsListenerJob?.cancel()
        _uiState.update { it.copy(goalsError = null) }
        goalsListenerJob = viewModelScope.launch {
            extraRepository.observeGoals(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(goalsError = "Không tải được mục tiêu tiết kiệm.") }
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            goals = snapshot.goals,
                            isGoalsLoaded = true,
                            isGoalsFromCache = snapshot.isFromCache,
                            goalsError = null,
                        )
                    }
                }
        }
    }

    fun saveGoal(
        goalId: String?,
        name: String,
        target: Long,
        deadline: String,
    ) {
        val isEdit = !goalId.isNullOrBlank()
        val idToUse = if (isEdit) goalId!! else extraRepository.newGoalId(currentUserId)
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.saveGoal(
            userId = currentUserId,
            goalId = idToUse,
            isEdit = isEdit,
            name = name,
            target = target,
            deadline = deadline,
            onSuccess = { emitText(if (isEdit) "Đã cập nhật mục tiêu" else "Đã lưu mục tiêu") },
            onFailure = { emitText("Không lưu được mục tiêu") },
        )
    }

    fun depositGoal(goal: SavingsGoal, amount: Long) {
        if (amount <= 0L) return
        if (goal.saved + amount > Categories.MAX_AMOUNT) {
            emitText("Vượt số tiền tối đa cho phép")
            return
        }
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.adjustGoalSaved(
            userId = currentUserId,
            goalId = goal.id,
            delta = amount,
            onSuccess = { emitText("Đã bỏ thêm vào mục tiêu") },
            onFailure = { emitText("Không cập nhật được mục tiêu") },
        )
    }

    fun withdrawGoal(goal: SavingsGoal, amount: Long) {
        if (amount <= 0L) return
        if (amount > goal.saved) {
            emitText("Không thể rút quá số đã để dành")
            return
        }
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.adjustGoalSaved(
            userId = currentUserId,
            goalId = goal.id,
            delta = -amount,
            onSuccess = { emitText("Đã rút khỏi mục tiêu") },
            onFailure = { emitText("Không rút được khỏi mục tiêu") },
        )
    }

    fun deleteGoal(goalId: String) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.deleteGoal(
            userId = currentUserId,
            goalId = goalId,
            onSuccess = { emitText("Đã xóa mục tiêu") },
            onFailure = { emitText("Không xóa được mục tiêu") },
        )
    }

    // --- Category Limits ---

    fun retryCategoryLimits() {
        startCategoryLimitsObservation()
    }

    private fun startCategoryLimitsObservation() {
        if (isShutDown) return
        categoryLimitsListenerJob?.cancel()
        _uiState.update { it.copy(categoryLimitsError = null) }
        categoryLimitsListenerJob = viewModelScope.launch {
            extraRepository.observeCategoryLimits(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(categoryLimitsError = "Không tải được hạn mức danh mục.") }
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            categoryLimits = snapshot.limits,
                            isCategoryLimitsLoaded = true,
                            isCategoryLimitsFromCache = snapshot.isFromCache,
                            categoryLimitsError = null,
                        )
                    }
                }
        }
    }

    fun saveCategoryLimits(limits: Map<String, Long>) {
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.saveCategoryLimits(
            userId = currentUserId,
            limits = limits,
            allowedChi = _uiState.value.userCategories.chi.toSet(),
            onSuccess = { emitText("Đã lưu hạn mức danh mục") },
            onFailure = { emitText("Không lưu được hạn mức danh mục") },
        )
    }

    // --- #2 Custom Categories ---

    private fun startCategoriesObservation() {
        if (isShutDown) return
        categoriesListenerJob?.cancel()
        categoriesListenerJob = viewModelScope.launch {
            utilitiesRepository.observeCategories(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            userCategories = snapshot.categories,
                            isCategoriesLoaded = true,
                        )
                    }
                }
        }
    }

    fun addCustomCategory(type: TxType, rawName: String) {
        val current = _uiState.value.userCategories
        val list = if (type == TxType.THU) current.thu else current.chi
        val err = validateCategoryName(rawName, list)
        if (err != null) {
            emitText(err)
            return
        }
        val name = rawName.trim()
        val updated = if (type == TxType.THU) {
            current.copy(thu = current.thu + name)
        } else {
            current.copy(chi = current.chi + name)
        }
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.saveCategories(
            userId = currentUserId,
            categories = updated,
            onSuccess = { emitText("Đã thêm danh mục \"$name\"") },
            onFailure = { emitText("Không lưu được danh mục") },
        )
    }

    fun setCategoryHidden(name: String, hidden: Boolean) {
        if (name in com.example.model.UtilityLimits.LOCKED_CATEGORIES) {
            emitText("Không thể ẩn danh mục mặc định này")
            return
        }
        val current = _uiState.value.userCategories
        val nextHidden = if (hidden) {
            (current.hidden + name).distinct()
        } else {
            current.hidden.filterNot { it == name }
        }
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.saveCategories(
            userId = currentUserId,
            categories = current.copy(hidden = nextHidden),
            onSuccess = { emitText(if (hidden) "Đã ẩn danh mục" else "Đã hiện lại danh mục") },
            onFailure = { emitText("Không cập nhật được danh mục") },
        )
    }

    fun renameCustomCategory(type: TxType, oldName: String, rawNewName: String) {
        if (_uiState.value.renameProgress?.isRunning == true) return
        val current = _uiState.value.userCategories
        val list = if (type == TxType.THU) current.thu else current.chi
        val err = validateCategoryName(rawNewName, list, excludingName = oldName)
        if (err != null) {
            emitText(err)
            return
        }
        val newName = rawNewName.trim()
        if (newName == oldName) return
        renameJob?.cancel()
        _uiState.update {
            it.copy(
                renameProgress = RenameCategoryProgress(
                    oldName = oldName,
                    newName = newName,
                    type = type,
                    isRunning = true,
                )
            )
        }
        renameJob = viewModelScope.launch {
            val result = utilitiesRepository.renameCategoryBatch(
                userId = currentUserId,
                type = type,
                oldName = oldName,
                newName = newName,
                currentCategories = current,
                currentCategoryLimits = _uiState.value.categoryLimits,
                onProgress = { done, total ->
                    _uiState.update { state ->
                        state.copy(
                            renameProgress = state.renameProgress?.copy(
                                updatedCount = done,
                                totalCount = total,
                            )
                        )
                    }
                },
            )
            result.fold(
                onSuccess = { count ->
                    _uiState.update { it.copy(renameProgress = null) }
                    emitText("Đã đổi \"$oldName\" → \"$newName\" ($count bản ghi)")
                    if (_uiState.value.searchResults != null) {
                        loadSearch(_uiState.value.searchRange)
                    }
                },
                onFailure = {
                    _uiState.update { state ->
                        state.copy(
                            renameProgress = state.renameProgress?.copy(
                                isRunning = false,
                                errorMessage = "Cần có mạng để đổi tên hàng loạt. Hãy thử lại.",
                            )
                        )
                    }
                },
            )
        }
    }

    fun dismissRenameError() {
        _uiState.update { it.copy(renameProgress = null) }
    }

    // --- #4 Note Suggestions ---

    fun ensureNoteSuggestionsLoaded() {
        if (isShutDown || suggestionsFetchAttempted || _uiState.value.recentNoteTransactions != null) return
        suggestionsFetchAttempted = true
        noteSuggestionsJob?.cancel()
        noteSuggestionsJob = viewModelScope.launch {
            val result = utilitiesRepository.fetchRecentTransactionsForSuggestions(currentUserId, LocalDate.now())
            result.onSuccess { items ->
                _uiState.update { it.copy(recentNoteTransactions = items) }
            }
        }
    }

    // --- #5 Payday Countdown ---

    private fun startPaydayObservation() {
        if (isShutDown) return
        paydayListenerJob?.cancel()
        paydayListenerJob = viewModelScope.launch {
            utilitiesRepository.observePayday(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            paydayDay = snapshot.day,
                            isPaydayLoaded = true,
                        )
                    }
                }
        }
    }

    fun savePaydayDay(day: Int?) {
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.savePayday(
            userId = currentUserId,
            day = day,
            onSuccess = { emitText(if (day == null) "Đã tắt đếm ngược lương" else "Đã lưu ngày nhận lương") },
            onFailure = { emitText("Không lưu được ngày nhận lương") },
        )
    }

    // --- #7 Wishlist ---

    fun retryWishlist() {
        startWishlistObservation()
    }

    private fun startWishlistObservation() {
        if (isShutDown) return
        wishlistListenerJob?.cancel()
        _uiState.update { it.copy(wishlistError = null) }
        wishlistListenerJob = viewModelScope.launch {
            utilitiesRepository.observeWishlist(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(wishlistError = "Không tải được danh sách muốn mua.") }
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            wishlist = snapshot.items,
                            isWishlistLoaded = true,
                            isWishlistFromCache = snapshot.isFromCache,
                            wishlistError = null,
                        )
                    }
                }
        }
    }

    fun saveWishlistItem(wishId: String?, name: String, price: Long, bought: Boolean = false) {
        val isEdit = !wishId.isNullOrBlank()
        val idToUse = if (isEdit) wishId!! else utilitiesRepository.newWishlistId(currentUserId)
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.saveWishlistItem(
            userId = currentUserId,
            wishId = idToUse,
            isEdit = isEdit,
            name = name,
            price = price,
            bought = bought,
            onSuccess = { emitText(if (isEdit) "Đã cập nhật món muốn mua" else "Đã thêm vào muốn mua") },
            onFailure = { emitText("Không lưu được") },
        )
    }

    fun deleteWishlistItem(wishId: String) {
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.deleteWishlistItem(
            userId = currentUserId,
            wishId = wishId,
            onSuccess = { emitText("Đã xóa khỏi muốn mua") },
            onFailure = { emitText("Không xóa được") },
        )
    }

    fun markWishlistBought(item: WishlistItem, recordExpense: Boolean) {
        val todayIso = dateToIso(LocalDate.now())
        val chiCats = _uiState.value.userCategories.chi
        val category = if ("Mua sắm" in chiCats) "Mua sắm" else "Khác"
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.markWishlistBought(
            userId = currentUserId,
            item = item,
            recordExpense = recordExpense,
            category = category,
            todayIso = todayIso,
            onSuccess = {
                if (recordExpense) {
                    onEntryRecorded()
                    refreshCarry()
                }
                emitText(if (recordExpense) "Đã đánh dấu đã mua và ghi khoản chi" else "Đã đánh dấu đã mua")
            },
            onFailure = { emitText("Không cập nhật được") },
        )
    }

    // --- #8 Emergency Fund ---

    private fun startEmergencyFundObservation() {
        if (isShutDown) return
        emergencyFundListenerJob?.cancel()
        emergencyFundListenerJob = viewModelScope.launch {
            utilitiesRepository.observeEmergencyFund(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { snapshot ->
                    _uiState.update {
                        it.copy(
                            emergencyFundConfig = snapshot.config,
                            isEmergencyFundLoaded = true,
                        )
                    }
                }
        }
    }

    fun saveEmergencyFundConfig(config: EmergencyFundConfig) {
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.saveEmergencyFund(
            userId = currentUserId,
            config = config,
            onSuccess = { emitText("Đã lưu cấu hình quỹ dự phòng") },
            onFailure = { emitText("Không lưu được quỹ dự phòng") },
        )
    }

    fun retryEmergencySpend() {
        lastLoadedEmergencyMonth = null
        loadEmergencySpendIfNeeded(YearMonth.from(LocalDate.now()))
    }

    private fun loadEmergencySpendIfNeeded(currentMonth: YearMonth) {
        if (isShutDown || lastLoadedEmergencyMonth == currentMonth) return
        lastLoadedEmergencyMonth = currentMonth
        emergencySpendJob?.cancel()
        _uiState.update { it.copy(isLoadingEmergencySpend = true, emergencySpendError = false) }
        emergencySpendJob = viewModelScope.launch {
            val result = utilitiesRepository.fetchLast3CompleteMonthsChi(currentUserId, currentMonth)
            result.fold(
                onSuccess = { items ->
                    _uiState.update {
                        it.copy(
                            past3MonthsChi = items,
                            isLoadingEmergencySpend = false,
                            emergencySpendError = false,
                        )
                    }
                },
                onFailure = {
                    lastLoadedEmergencyMonth = null
                    _uiState.update {
                        it.copy(
                            isLoadingEmergencySpend = false,
                            emergencySpendError = true,
                        )
                    }
                },
            )
        }
    }

    // --- #9 Streak ---

    private fun startStreakConfigObservation() {
        if (isShutDown) return
        streakConfigListenerJob?.cancel()
        streakConfigListenerJob = viewModelScope.launch {
            utilitiesRepository.observeStreakConfig(currentUserId)
                .catch { error ->
                    if (error is CancellationException) throw error
                }
                .collect { snapshot ->
                    val cfg = snapshot.config
                    _uiState.update {
                        it.copy(
                            streakConfig = cfg,
                            isStreakConfigLoaded = true,
                        )
                    }
                    if (cfg.categories != lastQueriedStreakCategories) {
                        lastQueriedStreakCategories = cfg.categories
                        refreshStreakQuery(cfg.categories)
                    }
                }
        }
    }

    fun saveStreakCategories(categories: List<String>) {
        val clean = categories.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        val updated = _uiState.value.streakConfig.copy(categories = clean)
        emitText("Đã ghi, đang chờ đồng bộ")
        utilitiesRepository.saveStreakConfig(
            userId = currentUserId,
            config = updated,
            onSuccess = {
                emitText("Đã lưu danh mục lặt vặt")
                lastQueriedStreakCategories = clean
                refreshStreakQuery(clean)
            },
            onFailure = { emitText("Không lưu được") },
        )
    }

    fun retryStreak() {
        refreshStreakQuery(_uiState.value.streakConfig.categories)
    }

    private fun refreshStreakQuery(categories: List<String>) {
        if (isShutDown) return
        val token = ++streakQueryToken
        streakQueryJob?.cancel()
        _uiState.update { it.copy(isLoadingStreak = true, streakError = false) }
        streakQueryJob = viewModelScope.launch {
            val result = utilitiesRepository.fetchStreakDates(currentUserId, categories)
            if (token != streakQueryToken) return@launch
            result.fold(
                onSuccess = { q ->
                    val currentCfg = _uiState.value.streakConfig
                    val computed = computeStreakStatus(
                        lastExpenseDateIso = q.lastExpenseDateIso,
                        earliestTxDateIso = q.earliestTxDateIso,
                        previousBestDays = currentCfg.bestDays,
                        today = LocalDate.now(),
                    )
                    _uiState.update {
                        it.copy(
                            streakLastExpenseDateIso = q.lastExpenseDateIso,
                            streakEarliestTxDateIso = q.earliestTxDateIso,
                            isLoadingStreak = false,
                            streakError = false,
                            hasStreakData = true,
                            streakConfig = if (computed.bestDays > currentCfg.bestDays) {
                                currentCfg.copy(bestDays = computed.bestDays)
                            } else {
                                currentCfg
                            },
                        )
                    }
                    if (computed.hasAnyRecord && computed.bestDays > currentCfg.bestDays) {
                        utilitiesRepository.saveStreakConfig(
                            userId = currentUserId,
                            config = currentCfg.copy(bestDays = computed.bestDays),
                            onSuccess = {},
                            onFailure = {},
                        )
                    }
                },
                onFailure = {
                    _uiState.update {
                        it.copy(
                            isLoadingStreak = false,
                            streakError = true,
                        )
                    }
                },
            )
        }
    }

    private fun pushWidgetTodayChi(state: MainUiState) {
        val today = state.today
        val todayIso = dateToIso(today)
        if (state.selectedMonth != YearMonth.from(today)) return
        if (state.isLoadingTransactions || state.transactionsError != null || state.isWaitingForNetwork) {
            onWidgetTodayChiChanged(null, todayIso)
            return
        }
        val todayChi = state.transactions
            .filter { it.txType == TxType.CHI && it.date == todayIso }
            .sumOf { it.amount }
        onWidgetTodayChiChanged(todayChi, todayIso)
    }

    private fun categoryWarningText(warning: CategoryLimitWarning?): String? = when (warning?.tone) {
        CategoryLimitWarningTone.OVER -> "Cảnh báo: ${warning.category} đã vượt hạn mức"
        CategoryLimitWarningTone.WARNING -> "Cảnh báo: ${warning.category} đã chạm ngưỡng 80% hạn mức"
        null -> null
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

    fun refreshBusinessFund() {
        if (isShutDown) return
        loadBusinessFund()
    }

    fun onAppResume() {
        if (isShutDown) return
        val now = LocalDate.now()
        if (now != lastObservedToday) {
            lastObservedToday = now
            _uiState.update { it.copy(today = now) }
            startBusiness7DaysObservation(now)
            loadPreviousMonth(_uiState.value.selectedMonth)
            loadEmergencySpendIfNeeded(YearMonth.from(now))
            refreshStreakQuery(_uiState.value.streakConfig.categories)
        }
        refreshCarry()
        refreshBusinessFund()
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
                        loadBusinessFund()
                    }
                    pushWidgetTodayChi(_uiState.value)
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

        capitalListenerJob?.cancel()
        capitalListenerJob = viewModelScope.launch {
            capitalRepository.observeMonthCapital(currentUserId, month)
                .catch { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingCapital = false,
                            capitalError = "Không tải được dữ liệu vốn. Kiểm tra mạng.",
                        )
                    }
                }
                .collect { snapshot ->
                    val finishedCapitalSync = wasCapitalPendingWrites && !snapshot.hasPendingWrites
                    wasCapitalPendingWrites = snapshot.hasPendingWrites
                    _uiState.update { state ->
                        if (state.selectedMonth != month) state
                        else state.copy(
                            isLoadingCapital = false,
                            capitalError = null,
                            capitalEntries = snapshot.entries,
                            capitalHasPendingWrites = snapshot.hasPendingWrites,
                            isCapitalFromCache = snapshot.isFromCache,
                        )
                    }
                    if (finishedCapitalSync) {
                        loadBusinessFund()
                    }
                }
        }

        loadCarry(month)
        loadPreviousMonth(month)
        loadBusinessFund()
    }

    private fun loadBusinessFund() {
        if (isShutDown) return
        val token = ++businessFundRequestToken
        val previous = _uiState.value.businessFundState.lastSummary
        businessFundJob?.cancel()
        businessFundJob = viewModelScope.launch {
            val result = capitalRepository.fetchBusinessFundSummary(currentUserId)
            if (token != businessFundRequestToken) return@launch
            result.fold(
                onSuccess = { summary ->
                    _uiState.update { it.copy(businessFundState = BusinessFundState.Success(summary)) }
                },
                onFailure = {
                    _uiState.update { it.copy(businessFundState = BusinessFundState.Error(lastSummary = previous)) }
                },
            )
        }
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

    fun openAddForm(initialType: TxType = TxType.CHI) {
        ensureNoteSuggestionsLoaded()
        val id = repository.newTransactionId(currentUserId)
        val today = LocalDate.now()
        val selectedMonth = _uiState.value.selectedMonth
        val defaultDate = if (YearMonth.from(today) == selectedMonth) today else selectedMonth.atDay(1)
        val activeCats = _uiState.value.userCategories.activeFor(initialType)
        val defaultCat = when {
            initialType.isBusiness -> Categories.BUSINESS
            activeCats.isNotEmpty() -> activeCats.first()
            else -> "Khác"
        }
        _uiState.update {
            it.copy(
                formRequest = TransactionFormRequest(
                    txId = id,
                    isEdit = false,
                    initialType = initialType,
                    initialCategory = defaultCat,
                    initialDate = dateToIso(defaultDate),
                    initialCreatedAt = 0L,
                )
            )
        }
    }

    /**
     * #1: Duplicates an existing transaction into a brand-new record dated today,
     * leaving the original unchanged. Supports undo via Snackbar.
     */
    fun duplicateTransactionForToday(
        type: TxType,
        amount: Long,
        category: String,
        note: String,
        revenue: Long?,
        cost: Long?,
    ) {
        val today = LocalDate.now()
        val todayIso = dateToIso(today)
        val newTxId = repository.newTransactionId(currentUserId)
        val selectedMonth = _uiState.value.selectedMonth
        val todayMonth = YearMonth.from(today)
        val monthNote = if (todayMonth != selectedMonth) {
            " vào tháng ${todayMonth.monthValue.toString().padStart(2, '0')}/${todayMonth.year}"
        } else {
            ""
        }
        _uiState.update { it.copy(formRequest = null) }
        onEntryRecorded()
        _messages.tryEmit(
            UiMessage(
                text = "Đã ghi lại cho hôm nay$monthNote",
                actionLabel = "Hoàn tác",
                undoTxId = newTxId,
            )
        )
        repository.saveTransaction(
            userId = currentUserId,
            txId = newTxId,
            isEdit = false,
            type = type,
            amount = amount,
            category = category,
            note = note,
            dateIso = todayIso,
            revenue = revenue,
            cost = cost,
            onSuccess = {
                if (type.isBusiness) {
                    refreshBusinessFund()
                } else {
                    refreshCarry()
                }
                if (type == TxType.CHI && category in _uiState.value.streakConfig.categories) {
                    refreshStreakQuery(_uiState.value.streakConfig.categories)
                }
            },
            onFailure = { emitText("Không lưu được bản sao") },
        )
    }

    fun openEditForm(tx: Transaction) {
        if (tx.id.isBlank()) return
        ensureNoteSuggestionsLoaded()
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

        val currentState = _uiState.value
        val warning = if (txMonth == selectedMonth && type == TxType.CHI) {
            val safeCat = category.ifBlank { "Khác" }
            val (prevSpent, newSpent) = computeProjectedCategorySpent(
                monthTransactions = currentState.transactions,
                txId = txId,
                isEdit = isEdit,
                newType = type,
                newAmount = amount,
                newCategory = safeCat,
            )
            checkCategoryLimitWarning(
                category = safeCat,
                previousSpent = prevSpent,
                newSpent = newSpent,
                limit = currentState.categoryLimits[safeCat],
            )
        } else {
            null
        }
        val warningSuffix = categoryWarningText(warning)?.let { " · $it" }.orEmpty()

        if (closeAfterTrigger) {
            _uiState.update { it.copy(formRequest = null) }
        }
        emitText(pendingFeedback + warningSuffix)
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
                emitText(confirmedFeedback + warningSuffix)
                if (type.isBusiness) {
                    refreshBusinessFund()
                } else {
                    refreshCarry()
                }
                if (!type.isBusiness && txMonth == selectedMonth.minusMonths(1)) {
                    loadPreviousMonth(selectedMonth)
                }
                if (!type.isBusiness && (_uiState.value.isSearchScreenOpen || _uiState.value.searchResults != null)) {
                    loadSearch(_uiState.value.searchRange)
                }
                val streakCats = _uiState.value.streakConfig.categories
                if (!type.isBusiness && streakCats.isNotEmpty() && (isEdit || (type == TxType.CHI && category in streakCats))) {
                    refreshStreakQuery(streakCats)
                }
                if (type == TxType.CHI && txMonth < YearMonth.from(LocalDate.now())) {
                    lastLoadedEmergencyMonth = null
                    loadEmergencySpendIfNeeded(YearMonth.from(LocalDate.now()))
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
                refreshBusinessFund()
                loadPreviousMonth(_uiState.value.selectedMonth)
                if (_uiState.value.isSearchScreenOpen || _uiState.value.searchResults != null) {
                    loadSearch(_uiState.value.searchRange)
                }
                val streakCats = _uiState.value.streakConfig.categories
                if (streakCats.isNotEmpty()) {
                    refreshStreakQuery(streakCats)
                }
            },
            onFailure = { emitText("Không xóa được") },
        )
    }

    fun newQuickBusinessId(): String = repository.newTransactionId(currentUserId)

    fun newQuickCapitalId(): String = capitalRepository.newCapitalId(currentUserId)

    fun openEditCapitalForm(entry: CapitalEntry) {
        if (entry.id.isBlank()) return
        _uiState.update {
            it.copy(
                capitalFormRequest = CapitalFormRequest(
                    id = entry.id,
                    isEdit = true,
                    initialType = entry.capitalType,
                    initialAmount = entry.amount,
                    initialNote = entry.note,
                    initialDate = entry.date,
                )
            )
        }
    }

    fun closeCapitalForm() {
        _uiState.update { it.copy(capitalFormRequest = null) }
    }

    fun saveCapitalEntry(
        capId: String,
        isEdit: Boolean,
        type: CapitalType,
        amount: Long,
        note: String,
        dateIso: String,
        closeForm: Boolean = false,
    ) {
        val selectedMonth = _uiState.value.selectedMonth
        val capMonth = YearMonth.from(parseIsoDate(dateIso))
        val monthSuffix = if (capMonth != selectedMonth) {
            " vào tháng ${capMonth.monthValue.toString().padStart(2, '0')}/${capMonth.year}"
        } else {
            ""
        }
        val label = if (type == CapitalType.VON) "thêm vốn" else "rút vốn"
        val pendingText = "Đã ghi $label$monthSuffix, đang chờ đồng bộ"
        val confirmedText = if (isEdit) "Đã cập nhật khoản vốn" else "Đã lưu $label$monthSuffix"

        if (closeForm) {
            _uiState.update { it.copy(capitalFormRequest = null) }
        }
        emitText(pendingText)
        capitalRepository.saveCapitalEntry(
            userId = currentUserId,
            capId = capId,
            isEdit = isEdit,
            type = type,
            amount = amount,
            note = note,
            dateIso = dateIso,
            onSuccess = {
                emitText(confirmedText)
                refreshBusinessFund()
            },
            onFailure = { emitText("Không lưu được khoản vốn") },
        )
    }

    fun deleteCapitalEntry(capId: String) {
        _uiState.update { it.copy(capitalFormRequest = null) }
        emitText("Đã ghi, đang chờ đồng bộ")
        capitalRepository.deleteCapitalEntry(
            userId = currentUserId,
            capId = capId,
            onSuccess = {
                emitText("Đã xóa khoản vốn")
                refreshBusinessFund()
            },
            onFailure = { emitText("Không xóa được khoản vốn") },
        )
    }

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
        val currentState = _uiState.value
        val warning = if (todayMonth == selectedMonth && template.txType == TxType.CHI) {
            val safeCat = template.category.ifBlank { "Khác" }
            val (prevSpent, newSpent) = computeProjectedCategorySpent(
                monthTransactions = currentState.transactions,
                txId = txId,
                isEdit = false,
                newType = template.txType,
                newAmount = template.amount,
                newCategory = safeCat,
            )
            checkCategoryLimitWarning(
                category = safeCat,
                previousSpent = prevSpent,
                newSpent = newSpent,
                limit = currentState.categoryLimits[safeCat],
            )
        } else {
            null
        }
        val warningSuffix = categoryWarningText(warning)?.let { " · $it" }.orEmpty()
        onEntryRecorded()
        _messages.tryEmit(
            UiMessage(
                text = "Đã ghi \"${template.name}\"$monthNote$warningSuffix",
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
        val currentState = _uiState.value
        val warning = if (YearMonth.from(today) == currentState.selectedMonth && item.txType == TxType.CHI) {
            val safeCat = item.category.ifBlank { "Khác" }
            val (prevSpent, newSpent) = computeProjectedCategorySpent(
                monthTransactions = currentState.transactions,
                txId = "rec_preview",
                isEdit = false,
                newType = item.txType,
                newAmount = amount,
                newCategory = safeCat,
            )
            checkCategoryLimitWarning(
                category = safeCat,
                previousSpent = prevSpent,
                newSpent = newSpent,
                limit = currentState.categoryLimits[safeCat],
            )
        } else {
            null
        }
        val warningSuffix = categoryWarningText(warning)?.let { " · $it" }.orEmpty()
        emitText("Đã ghi, đang chờ đồng bộ")
        extraRepository.confirmRecurring(
            userId = currentUserId,
            item = item,
            amount = amount,
            today = today,
            onSuccess = {
                onEntryRecorded()
                emitText("Đã ghi \"${item.name}\"$warningSuffix")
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
        goalsListenerJob?.cancel()
        searchJob?.cancel()
        categoryLimitsListenerJob?.cancel()
        categoriesListenerJob?.cancel()
        paydayListenerJob?.cancel()
        wishlistListenerJob?.cancel()
        emergencyFundListenerJob?.cancel()
        streakConfigListenerJob?.cancel()
        noteSuggestionsJob?.cancel()
        emergencySpendJob?.cancel()
        streakQueryJob?.cancel()
        renameJob?.cancel()
        business7DaysListenerJob?.cancel()
        prevMonthJob?.cancel()
        capitalListenerJob?.cancel()
        businessFundJob?.cancel()
    }

    override fun onCleared() {
        super.onCleared()
        isShutDown = true
        cancelActiveJobs()
    }
}
