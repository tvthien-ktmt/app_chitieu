package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.AuthRepository
import com.example.data.ExtraRepository
import com.example.data.FirestoreProvider
import com.example.data.MoneyRepository
import com.example.reminder.ReminderManager
import com.example.ui.AuthScreen
import com.example.ui.MainScreen
import com.example.ui.UnauthorizedScreen
import com.example.ui.theme.ViNhoTheme
import kotlinx.coroutines.launch

private const val ALLOWED_OWNER_EMAIL = "tvthiendutudn@gmail.com"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            ViNhoTheme {
                ViNhoApp(onClearSessionStore = { viewModelStore.clear() })
            }
        }
    }
}

@Composable
private fun ViNhoApp(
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

    // Once signed out, clear the Activity ViewModelStore so no stale ViewModel/listener survives.
    LaunchedEffect(currentUser?.uid) {
        if (currentUser == null) {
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
                                currentUserId = user.uid,
                                onEntryRecorded = { ReminderManager.markEntryToday(app) },
                            )
                        }
                    },
                )
                MainScreen(
                    viewModel = viewModel,
                    email = user.email,
                    onSignOut = {
                        viewModel.shutdown()
                        ReminderManager.disableAndCancel(context)
                        scope.launch {
                            authRepository.signOut(context)
                        }
                    },
                )
            }
        }
    }
}
