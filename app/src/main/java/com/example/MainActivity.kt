package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.AuthScreen
import com.example.auth.GoogleAuthHelper
import com.example.data.local.HadirHebatDatabase
import com.example.data.repository.HadirHebatRepository
import com.example.reminder.G7KaihReminderScheduler
import com.example.ui.screens.MainAppScaffold
import com.example.ui.theme.HadirHebatTheme
import com.example.util.NetworkMonitor
import com.example.viewmodel.MainViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        G7KaihReminderScheduler.ensureNotificationChannel(this)
        setContent {
            HadirHebatTheme {
                AppNavigation()
            }
        }
    }
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val localAccount by GoogleAuthHelper.localSessionAccount.collectAsStateWithLifecycle()
    val isVerifyingLogin by GoogleAuthHelper.isVerifyingLogin.collectAsStateWithLifecycle()
    val user = currentUser
    if ((user == null && localAccount == null) || isVerifyingLogin) {
        AuthScreen(onAuthSuccess = {})
    } else if (user != null) {
        val uid = user.uid
        val email = user.email ?: ""
        val displayName = user.displayName ?: email
        key(uid) {
            val viewModel: MainViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val localDb = HadirHebatDatabase.getInstance(app)
                        MainViewModel(
                            repository = HadirHebatRepository(db = db, localDb = localDb),
                            currentUserId = uid,
                            currentUserEmail = email,
                            currentUserDisplayName = displayName,
                            isOnlineFlow = NetworkMonitor.observeIsOnline(app),
                            initialOnline = NetworkMonitor.isCurrentlyOnline(app),
                            appContext = app.applicationContext
                        )
                    }
                }
            )
            MainAppScaffold(viewModel = viewModel, isLocalUsernameSession = false)
        }
    } else {
        val local = localAccount!!
        val sessionKey = "local_${local.id}_${local.email.lowercase()}"
        key(sessionKey) {
            val viewModel: MainViewModel = viewModel(
                key = sessionKey,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val databaseId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(databaseId)
                        val localDb = HadirHebatDatabase.getInstance(app)
                        MainViewModel(
                            repository = HadirHebatRepository(db = db, localDb = localDb),
                            currentUserId = "local_${local.id}",
                            currentUserEmail = local.email,
                            currentUserDisplayName = local.fullName,
                            isOnlineFlow = NetworkMonitor.observeIsOnline(app),
                            initialOnline = NetworkMonitor.isCurrentlyOnline(app),
                            appContext = app.applicationContext,
                            initialLocalAccount = local
                        )
                    }
                }
            )
            MainAppScaffold(viewModel = viewModel, isLocalUsernameSession = true)
        }
    }
}
