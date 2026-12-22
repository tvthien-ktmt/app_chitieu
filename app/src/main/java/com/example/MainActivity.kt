package com.example

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AuthRepository
import com.example.data.CapitalRepository
import com.example.data.ExtraRepository
import com.example.data.FirestoreProvider
import com.example.data.MoneyRepository
import com.example.data.UtilitiesRepository
import com.example.model.TxType
import com.example.reminder.ReminderManager
import com.example.ui.AuthScreen
import com.example.ui.LocalHideAmounts
import com.example.ui.LocalIsDarkTheme
import com.example.ui.LocalSetThemeMode
import com.example.ui.LocalThemeMode
import com.example.ui.LocalToggleHideAmounts
import com.example.ui.MainScreen
import com.example.ui.PrivacyPreferences
import com.example.ui.ThemeMode
import com.example.ui.ThemePreferences
import com.example.ui.UnauthorizedScreen
import com.example.ui.theme.ViNhoTheme
import com.example.widget.EXTRA_SHORTCUT_TX_TYPE
import com.example.widget.WidgetPrefs
import kotlinx.coroutines.launch

private const val ALLOWED_OWNER_EMAIL = "tvthiendutudn@gmail.com"

class MainActivity : ComponentActivity() {
    private val pendingShortcutType = mutableStateOf<TxType?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            extractShortcutIntent(intent)
        }
        val initialHidden = PrivacyPreferences.isHidden(this)
        val initialThemeMode = ThemePreferences.getMode(this)
        WidgetPrefs.updateHideAmounts(this, initialHidden)

        setContent {
            var hideAmounts by remember { mutableStateOf(initialHidden) }
            var themeMode by remember { mutableStateOf(initialThemeMode) }
            val systemDark = isSystemInDarkTheme()
            val isDark = when (themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            SideEffect {
                val barStyle = if (isDark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle,
                )
            }

            val toggleHideAmounts: () -> Unit = remember {
                {
                    val next = !hideAmounts
                    hideAmounts = next
                    PrivacyPreferences.setHidden(this@MainActivity, next)
                    WidgetPrefs.updateHideAmounts(this@MainActivity, next)
                }
            }
            val setThemeMode: (ThemeMode) -> Unit = remember {
                { next ->
                    themeMode = next
                    ThemePreferences.setMode(this@MainActivity, next)
                }
            }

            CompositionLocalProvider(
                LocalHideAmounts provides hideAmounts,
                LocalToggleHideAmounts provides toggleHideAmounts,
                LocalThemeMode provides themeMode,
                LocalSetThemeMode provides setThemeMode,
                LocalIsDarkTheme provides isDark,
            ) {
                ViNhoTheme(darkTheme = isDark) {
                    ViNhoApp(
                        pendingShortcutType = pendingShortcutType.value,
                        onShortcutConsumed = {
                            pendingShortcutType.value = null
                            intent?.removeExtra(EXTRA_SHORTCUT_TX_TYPE)
                        },
                        onClearSessionStore = { viewModelStore.clear() },
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        extractShortcutIntent(intent)
    }

    private fun extractShortcutIntent(intent: Intent?) {
        val raw = intent?.getStringExtra(EXTRA_SHORTCUT_TX_TYPE) ?: return
        val type = when (raw.uppercase()) {
            "CHI" -> TxType.CHI
            "THU" -> TxType.THU
            else -> null
        }
        if (type != null) {
            pendingShortcutType.value = type
        }
        intent.removeExtra(EXTRA_SHORTCUT_TX_TYPE)
    }
}

@Composable
private fun ViNhoApp(
    pendingShortcutType: TxType?,
    onShortcutConsumed: () -> Unit,
    onClearSessionStore: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authRepository = remember { AuthRepository() }
    val currentUser by authRepository.observeAuthState()
        .collectAsStateWithLifecycle(initialValue = authRepository.currentUser)

    LaunchedEffect(Unit) {
        if (authRepository.currentUser == null) {
            authRepository.attemptSilentSignIn(context)
        }
    }

    // Once signed out, clear the Activity ViewModelStore and widget cache so no stale data survives.
    LaunchedEffect(currentUser?.uid) {
        if (currentUser == null) {
            WidgetPrefs.clearAndRefresh(context)
            onClearSessionStore()
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(authRepository = authRepository)
    } else {
        val isAllowedOwner =
            user.email?.equals(ALLOWED_OWNER_EMAIL, ignoreCase = true) == true &&
                user.isEmailVerified

        if (!isAllowedOwner) {
            UnauthorizedScreen(
                onSignOut = {
                    ReminderManager.disableAndCancel(context)
                    WidgetPrefs.clearAndRefresh(context)
                    scope.launch {
                        authRepository.signOut(context)
                    }
                },
            )
        } else {
            LaunchedEffect(user.uid) {
                ReminderManager.rescheduleIfEnabled(context, forceTomorrow = false)
            }
            key(user.uid) {
                val viewModel: MainViewModel = viewModel(
                    key = user.uid,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirestoreProvider.get(databaseId)
                            MainViewModel(
                                repository = MoneyRepository(db),
                                extraRepository = ExtraRepository(db),
                                utilitiesRepository = UtilitiesRepository(db),
                                capitalRepository = CapitalRepository(db),
                                currentUserId = user.uid,
                                onEntryRecorded = { ReminderManager.markEntryToday(app) },
                                onWidgetTodayChiChanged = { todayChi, todayIso ->
                                    WidgetPrefs.updateTodayChi(app, todayChi, todayIso)
                                },
                            )
                        }
                    },
                )
                LaunchedEffect(pendingShortcutType) {
                    if (pendingShortcutType != null) {
                        viewModel.openAddForm(pendingShortcutType)
                        onShortcutConsumed()
                    }
                }
                MainScreen(
                    viewModel = viewModel,
                    email = user.email,
                    onSignOut = {
                        viewModel.shutdown()
                        ReminderManager.disableAndCancel(context)
                        WidgetPrefs.clearAndRefresh(context)
                        scope.launch {
                            authRepository.signOut(context)
                        }
                    },
                )
            }
        }
    }
}
