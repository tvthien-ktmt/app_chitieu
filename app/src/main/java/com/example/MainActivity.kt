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
import com.example.data.FirestoreProvider
import com.example.data.MoneyRepository
import com.example.ui.AuthScreen
import com.example.ui.MainScreen
import com.example.ui.theme.ViNhoTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            ViNhoTheme {
                ViNhoApp()
            }
        }
    }
}

@Composable
private fun ViNhoApp() {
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

    val user = currentUser
    if (user == null) {
        AuthScreen(authRepository = authRepository)
    } else {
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
                            currentUserId = user.uid,
                        )
                    }
                },
            )
            MainScreen(
                viewModel = viewModel,
                displayName = user.displayName,
                email = user.email,
                onSignOut = {
                    scope.launch {
                        authRepository.signOut(context)
                    }
                },
            )
        }
    }
}
