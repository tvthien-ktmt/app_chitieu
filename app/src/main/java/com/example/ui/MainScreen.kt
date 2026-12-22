package com.example.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storefront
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.model.AppTab
import com.example.model.Categories
import com.example.ui.theme.AppBackground
import com.example.ui.theme.BrandOnPrimary
import com.example.ui.theme.BrandPrimary
import com.example.ui.theme.BrandPrimaryContainer
import com.example.ui.theme.CardSurface
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun MainScreen(
    viewModel: MainViewModel,
    displayName: String?,
    email: String?,
    onSignOut: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current

    // Recalculate carry when app resumes to foreground.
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

    val activeForm = state.formRequest
    if (activeForm != null) {
        TransactionFormScreen(
            request = activeForm,
            onClose = viewModel::closeForm,
            onSave = { txId, type, amount, category, note, dateIso ->
                viewModel.saveTransaction(
                    txId = txId,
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
                        imageVector = Icons.Filled.Add,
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
                    val icon = when (tab) {
                        AppTab.OVERVIEW -> if (selected) Icons.Filled.Home else Icons.Outlined.Home
                        AppTab.HISTORY -> if (selected) Icons.Filled.History else Icons.Outlined.History
                        AppTab.BUSINESS -> if (selected) Icons.Filled.Storefront else Icons.Outlined.Storefront
                        AppTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        icon = {
                            Icon(
                                imageVector = icon,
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
            when (state.selectedTab) {
                AppTab.OVERVIEW -> OverviewScreen(
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onRetry = viewModel::retryLoad,
                    onTransactionClick = viewModel::openEditForm,
                )
                AppTab.HISTORY -> HistoryScreen(
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onRetry = viewModel::retryLoad,
                    onTransactionClick = viewModel::openEditForm,
                )
                AppTab.BUSINESS -> BusinessScreen(
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onRetry = viewModel::retryLoad,
                    onToggleDate = viewModel::toggleBusinessDate,
                    onTransactionClick = viewModel::openEditForm,
                    newQuickId = viewModel::newQuickBusinessId,
                    onQuickSave = { txId, type, amount, note, dateIso ->
                        viewModel.saveTransaction(
                            txId = txId,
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
                    displayName = displayName,
                    email = email,
                    state = state,
                    onPreviousMonth = viewModel::previousMonth,
                    onNextMonth = viewModel::nextMonth,
                    onSaveLimit = viewModel::saveMonthlyLimit,
                    onSignOut = onSignOut,
                )
            }
        }
    }
}
