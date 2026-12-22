package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.ProfileState
import com.example.R
import com.example.model.AppTab
import com.example.model.Categories
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.flow.collectLatest

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    email: String?,
    onSignOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val stateHolder = rememberSaveableStateHolder()

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.onAppResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collectLatest { msg ->
            val result = snackbarHostState.showSnackbar(
                message = msg.text,
                actionLabel = msg.actionLabel,
                duration = if (msg.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed && msg.undoTxId != null) {
                viewModel.undoQuickTemplate(msg.undoTxId)
            }
        }
    }

    if (state.profileState == ProfileState.NeedsName) {
        ProfileSetupScreen(
            onSaveName = viewModel::saveProfileName,
            onSignOut = onSignOut,
        )
        return
    }

    val activeForm = state.formRequest
    if (activeForm != null) {
        TransactionFormScreen(
            request = activeForm,
            selectedMonth = state.selectedMonth,
            userCategories = state.userCategories,
            recentNoteTransactions = state.recentNoteTransactions,
            onClose = viewModel::closeForm,
            onSave = { txId, isEdit, type, amount, category, note, dateIso, revenue, cost ->
                viewModel.saveTransaction(
                    txId = txId,
                    isEdit = isEdit,
                    type = type,
                    amount = amount,
                    category = category,
                    note = note,
                    dateIso = dateIso,
                    revenue = revenue,
                    cost = cost,
                    closeAfterTrigger = true,
                )
            },
            onDuplicateForToday = viewModel::duplicateTransactionForToday,
            onDelete = viewModel::deleteTransaction,
        )
        return
    }

    if (state.isDebtScreenOpen) {
        DebtScreen(
            debts = state.debts,
            isLoaded = state.isDebtsLoaded,
            isWaitingForNetwork = state.isDebtsWaitingForNetwork,
            errorMessage = state.debtsError,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeDebtScreen,
            onRetry = viewModel::retryDebts,
            onCheckDebtHasTransaction = viewModel::checkDebtHasTransaction,
            onSaveDebt = viewModel::saveDebt,
            onDeleteDebt = viewModel::deleteDebt,
            onMarkPaid = viewModel::markDebtPaid,
            onUnmarkPaid = viewModel::unmarkDebtPaid,
        )
        return
    }

    if (state.isGoalsScreenOpen) {
        GoalsScreen(
            goals = state.goals,
            today = state.today,
            isLoaded = state.isGoalsLoaded,
            isWaitingForNetwork = state.isGoalsWaitingForNetwork,
            errorMessage = state.goalsError,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeGoalsScreen,
            onRetry = viewModel::retryGoals,
            onSaveGoal = viewModel::saveGoal,
            onDeposit = viewModel::depositGoal,
            onWithdraw = viewModel::withdrawGoal,
            onDeleteGoal = viewModel::deleteGoal,
        )
        return
    }

    if (state.isSearchScreenOpen) {
        SearchScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeSearchScreen,
            onSelectRange = viewModel::setSearchRange,
            onQueryChange = viewModel::updateSearchQuery,
            onFilterChange = viewModel::updateSearchFilter,
            onMinAmountChange = viewModel::updateSearchMinAmount,
            onMaxAmountChange = viewModel::updateSearchMaxAmount,
            onSaveScroll = viewModel::saveSearchScroll,
            onRetry = viewModel::retrySearch,
            onTransactionClick = viewModel::openEditForm,
        )
        return
    }

    if (state.isSummaryScreenOpen) {
        MonthlySummaryScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeSummaryScreen,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
            onRetry = viewModel::retryLoad,
            onRetryPreviousMonth = viewModel::retryPreviousMonth,
            onTransactionClick = viewModel::openEditForm,
        )
        return
    }

    if (state.isCalendarScreenOpen) {
        CalendarScreen(
            state = state,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeCalendarScreen,
            onPreviousMonth = viewModel::previousMonth,
            onNextMonth = viewModel::nextMonth,
            onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
            onTransactionClick = viewModel::openEditForm,
        )
        return
    }

    if (state.isWishlistScreenOpen) {
        WishlistScreen(
            items = state.wishlist,
            spendableBalance = state.spendableCurrentMonth,
            today = state.today,
            isLoaded = state.isWishlistLoaded,
            isWaitingForNetwork = state.isWishlistWaitingForNetwork,
            errorMessage = state.wishlistError,
            snackbarHostState = snackbarHostState,
            onClose = viewModel::closeWishlistScreen,
            onRetry = viewModel::retryWishlist,
            onSaveItem = viewModel::saveWishlistItem,
            onDeleteItem = viewModel::deleteWishlistItem,
            onMarkBought = viewModel::markWishlistBought,
        )
        return
    }

    BackHandler(enabled = state.selectedTab != AppTab.OVERVIEW) {
        viewModel.selectTab(AppTab.OVERVIEW)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = AppBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        floatingActionButton = {
            if (state.selectedTab == AppTab.OVERVIEW || state.selectedTab == AppTab.HISTORY) {
                FloatingActionButton(
                    onClick = { viewModel.openAddForm() },
                    shape = CircleShape,
                    containerColor = BrandPrimary,
                    contentColor = BrandOnPrimary,
                    elevation = FloatingActionButtonDefaults.elevation(
                        defaultElevation = 2.dp,
                        pressedElevation = 4.dp,
                    ),
                    modifier = Modifier.testTag("add_transaction_fab"),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = "Thêm giao dịch",
                    )
                }
            }
        },
        bottomBar = {
            NavigationBar(
                containerColor = CardSurface,
                tonalElevation = 0.dp,
            ) {
                AppTab.entries.forEach { tab ->
                    val selected = tab == state.selectedTab
                    val iconRes = when (tab) {
                        AppTab.OVERVIEW -> if (selected) R.drawable.ic_home_filled else R.drawable.ic_home
                        AppTab.HISTORY -> if (selected) R.drawable.ic_history_filled else R.drawable.ic_history
                        AppTab.BUSINESS -> if (selected) R.drawable.ic_business_filled else R.drawable.ic_business
                        AppTab.SETTINGS -> if (selected) R.drawable.ic_settings_filled else R.drawable.ic_settings
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            Icon(
                                painter = painterResource(iconRes),
                                contentDescription = tab.label,
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = BrandPrimary,
                            selectedTextColor = BrandPrimary,
                            indicatorColor = BrandPrimaryContainer,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary,
                        ),
                        modifier = Modifier.testTag("tab_${tab.name.lowercase()}"),
                    )
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            stateHolder.SaveableStateProvider(state.selectedTab.name) {
                when (state.selectedTab) {
                    AppTab.OVERVIEW -> OverviewScreen(
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onRetry = viewModel::retryLoad,
                        onRetryCarry = viewModel::refreshCarry,
                        onRetryPreviousMonth = viewModel::retryPreviousMonth,
                        onTransactionClick = viewModel::openEditForm,
                        onQuickLogTemplate = viewModel::quickLogTemplate,
                        onSaveTemplate = { name, type, amount, category ->
                            viewModel.saveTemplate(null, name, type, amount, category)
                        },
                        onConfirmRecurring = viewModel::confirmRecurring,
                        onSkipRecurring = viewModel::skipRecurringMonth,
                        onOpenDebtScreen = viewModel::openDebtScreen,
                        onOpenGoalsScreen = viewModel::openGoalsScreen,
                        onOpenSummaryScreen = viewModel::openSummaryScreen,
                        onOpenWishlistScreen = viewModel::openWishlistScreen,
                        onSaveEmergencyFund = viewModel::saveEmergencyFundConfig,
                        onRetryEmergencySpend = viewModel::retryEmergencySpend,
                        onRetryStreak = viewModel::retryStreak,
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onRetry = viewModel::retryLoad,
                        onTransactionClick = viewModel::openEditForm,
                        onOpenMultiSearch = viewModel::openSearchScreen,
                        onOpenCalendar = viewModel::openCalendarScreen,
                    )
                    AppTab.BUSINESS -> BusinessScreen(
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onRetry = viewModel::retryLoad,
                        onRetryFund = viewModel::refreshBusinessFund,
                        onRetry7Days = viewModel::retryBusiness7Days,
                        onToggleDate = viewModel::toggleBusinessDate,
                        onTransactionClick = viewModel::openEditForm,
                        onCapitalClick = viewModel::openEditCapitalForm,
                        onDeleteTransaction = viewModel::deleteTransaction,
                        onDeleteCapital = viewModel::deleteCapitalEntry,
                        newQuickId = viewModel::newQuickBusinessId,
                        newQuickCapitalId = viewModel::newQuickCapitalId,
                        onQuickSave = { txId, type, amount, note, dateIso, revenue, cost ->
                            viewModel.saveTransaction(
                                txId = txId,
                                isEdit = false,
                                type = type,
                                amount = amount,
                                category = Categories.BUSINESS,
                                note = note,
                                dateIso = dateIso,
                                revenue = revenue,
                                cost = cost,
                                closeAfterTrigger = false,
                            )
                        },
                        onQuickCapitalSave = { capId, type, amount, note, dateIso ->
                            viewModel.saveCapitalEntry(
                                capId = capId,
                                isEdit = false,
                                type = type,
                                amount = amount,
                                note = note,
                                dateIso = dateIso,
                                closeForm = false,
                            )
                        },
                    )
                    AppTab.SETTINGS -> SettingsScreen(
                        email = email,
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onSaveLimit = viewModel::saveMonthlyLimit,
                        onSaveProfileName = viewModel::saveProfileName,
                        onRetryProfile = viewModel::retryProfile,
                        onSaveTemplate = viewModel::saveTemplate,
                        onDeleteTemplate = viewModel::deleteTemplate,
                        onSaveRecurring = viewModel::saveRecurring,
                        onDeleteRecurring = viewModel::deleteRecurring,
                        onSaveCategoryLimits = viewModel::saveCategoryLimits,
                        onRetryCategoryLimits = viewModel::retryCategoryLimits,
                        onAddCategory = viewModel::addCustomCategory,
                        onRenameCategory = viewModel::renameCustomCategory,
                        onSetCategoryHidden = viewModel::setCategoryHidden,
                        onDismissRenameError = viewModel::dismissRenameError,
                        onSavePaydayDay = viewModel::savePaydayDay,
                        onSaveStreakCategories = viewModel::saveStreakCategories,
                        onSignOut = onSignOut,
                    )
                }
            }
        }
    }

    val capitalRequest = state.capitalFormRequest
    if (capitalRequest != null) {
        CapitalEditDialog(
            request = capitalRequest,
            currentBusinessFund = state.businessFundState.lastSummary?.currentFund,
            onDismiss = viewModel::closeCapitalForm,
            onSave = { capId, isEdit, type, amount, note, dateIso ->
                viewModel.saveCapitalEntry(
                    capId = capId,
                    isEdit = isEdit,
                    type = type,
                    amount = amount,
                    note = note,
                    dateIso = dateIso,
                    closeForm = true,
                )
            },
            onDelete = viewModel::deleteCapitalEntry,
        )
    }
}
