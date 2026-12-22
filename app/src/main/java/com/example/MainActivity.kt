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
import androidx.compose.runtime.mutableIntStateOf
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
import com.example.data.FirestoreProvider
import com.example.data.MoneyRepository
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
    var sessionCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        if (authRepository.currentUser == null) {
            authRepository.attemptSilentSignIn(context)
        }
    }

    // Once signed out, clear the Activity ViewModelStore and bump session key so re-login creates a fresh ViewModel.
    LaunchedEffect(currentUser?.uid) {
        if (currentUser == null) {
            onClearSessionStore()
            sessionCounter++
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
                    scope.launch {
                        authRepository.signOut(context)
                    }
                },
            )
        } else {
            val sessionKey = "${user.uid}_$sessionCounter"
            key(sessionKey) {
                val viewModel: MainViewModel = viewModel(
                    key = sessionKey,
                    factory = viewModelFactory {
                        initializer {
                            val app = checkNotNull(this[APPLICATION_KEY])
                            val databaseId = app.getString(R.string.firestore_database_id)
                            val db = FirestoreProvider.get(databaseId)
                            MainViewModel(
                                repository = MoneyRepository(db),
                                currentUserId = user.uid,
                            )
                        }
                    },
                )
                MainScreen(
                    viewModel = viewModel,
                    email = user.email,
                    onSignOut = {
                        // Cancel listeners before revoking auth so old listeners don't race with sign-out.
                        viewModel.shutdown()
                        scope.launch {
                            authRepository.signOut(context)
                        }
                    },
                )
            }
        }
    }
}
