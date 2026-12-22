package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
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

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    email: String?,
    onSignOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    // Declared before the form early return so tab state & scroll survive opening/closing forms.
    val stateHolder = rememberSaveableStateHolder()

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshCarry()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    // While loading the profile name, don't ask "Bạn tên gì?".
    when (state.profileState) {
        ProfileState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground)
                    .safeDrawingPadding(),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = BrandPrimary)
            }
            return
        }
        ProfileState.NeedsName -> {
            ProfileSetupScreen(
                onSaveName = viewModel::saveProfileName,
                onSignOut = onSignOut,
            )
            return
        }
        ProfileState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(AppBackground)
                    .safeDrawingPadding()
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ErrorStateView(
                        message = "Không tải được thông tin cá nhân. Kiểm tra mạng.",
                        onRetry = viewModel::retryProfile,
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    TextButton(onClick = onSignOut) {
                        Text(text = "Đăng xuất", color = TextSecondary)
                    }
                }
            }
            return
        }
        is ProfileState.Ready -> Unit
    }

    val activeForm = state.formRequest
    if (activeForm != null) {
        TransactionFormScreen(
            request = activeForm,
            selectedMonth = state.selectedMonth,
            onClose = viewModel::closeForm,
            onSave = { txId, isEdit, type, amount, category, note, dateIso ->
                viewModel.saveTransaction(
                    txId = txId,
                    isEdit = isEdit,
                    type = type,
                    amount = amount,
                    category = category,
                    note = note,
                    dateIso = dateIso,
                    closeAfterTrigger = true,
                )
            },
            onDelete = viewModel::deleteTransaction,
        )
        return
    }

    // System Back on secondary tabs returns to Overview.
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
                    onClick = viewModel::openAddForm,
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
                        onTransactionClick = viewModel::openEditForm,
                    )
                    AppTab.HISTORY -> HistoryScreen(
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onRetry = viewModel::retryLoad,
                        onTransactionClick = viewModel::openEditForm,
                    )
                    AppTab.BUSINESS -> BusinessScreen(
                        state = state,
                        onPreviousMonth = viewModel::previousMonth,
                        onNextMonth = viewModel::nextMonth,
                        onJumpToCurrentMonth = viewModel::jumpToCurrentMonth,
                        onRetry = viewModel::retryLoad,
                        onToggleDate = viewModel::toggleBusinessDate,
                        onTransactionClick = viewModel::openEditForm,
                        newQuickId = viewModel::newQuickBusinessId,
                        onQuickSave = { txId, type, amount, note, dateIso ->
                            viewModel.saveTransaction(
                                txId = txId,
                                isEdit = false,
                                type = type,
                                amount = amount,
                                category = Categories.BUSINESS,
                                note = note,
                                dateIso = dateIso,
                                closeAfterTrigger = false,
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
                        onSignOut = onSignOut,
                    )
                }
            }
        }
    }
}
