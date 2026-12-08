package com.example.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.local.HadirHebatDatabase
import com.example.data.model.UserAccount
import com.example.data.repository.HadirHebatRepository
import com.example.data.repository.LoginAuthorizationResult
import com.example.data.repository.UsernameLoginResult
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

object GoogleAuthHelper {

    private val _isVerifyingLogin = MutableStateFlow(false)
    val isVerifyingLogin: StateFlow<Boolean> = _isVerifyingLogin.asStateFlow()

    private val _authRejectionMessage = MutableStateFlow<String?>(null)
    val authRejectionMessage: StateFlow<String?> = _authRejectionMessage.asStateFlow()

    private val _localSessionAccount = MutableStateFlow<UserAccount?>(null)
    val localSessionAccount: StateFlow<UserAccount?> = _localSessionAccount.asStateFlow()

    fun clearRejectionMessage() {
        _authRejectionMessage.value = null
    }

    private suspend fun verifyRegisteredEmailOrSignOut(
        context: Context,
        credentialManager: CredentialManager
    ): LoginAuthorizationResult {
        val db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
        val result = HadirHebatRepository(db, Firebase.auth).verifyEmailAuthorizedForLogin()
        if (result is LoginAuthorizationResult.Rejected) {
            withContext(NonCancellable) {
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state on rejection: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                }
            }
        }
        return result
    }

    fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onUnauthenticated: () -> Unit,
        scope: CoroutineScope
    ) {
        if (_localSessionAccount.value != null) {
            _authRejectionMessage.value = null
            _isVerifyingLogin.value = false
            onAuthSuccess()
            return
        }
        if (Firebase.auth.currentUser != null) {
            scope.launch {
                _isVerifyingLogin.value = true
                when (val check = verifyRegisteredEmailOrSignOut(context, credentialManager)) {
                    LoginAuthorizationResult.Authorized -> {
                        _localSessionAccount.value = null
                        _authRejectionMessage.value = null
                        _isVerifyingLogin.value = false
                        onAuthSuccess()
                    }
                    is LoginAuthorizationResult.Rejected -> {
                        _authRejectionMessage.value = check.reason
                        _isVerifyingLogin.value = false
                        onUnauthenticated()
                    }
                }
            }
            return
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onUnauthenticated()
            return
        }
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        scope.launch {
            try {
                val cred = credentialManager.getCredential(context, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    _isVerifyingLogin.value = true
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    when (val check = verifyRegisteredEmailOrSignOut(context, credentialManager)) {
                        LoginAuthorizationResult.Authorized -> {
                            _localSessionAccount.value = null
                            _authRejectionMessage.value = null
                            _isVerifyingLogin.value = false
                            onAuthSuccess()
                        }
                        is LoginAuthorizationResult.Rejected -> {
                            _authRejectionMessage.value = check.reason
                            _isVerifyingLogin.value = false
                            onUnauthenticated()
                        }
                    }
                } else {
                    _isVerifyingLogin.value = false
                    onUnauthenticated()
                }
            } catch (_: Exception) {
                _isVerifyingLogin.value = false
                onUnauthenticated()
            }
        }
    }

    fun onUsernamePasswordSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        username: String,
        password: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope
    ) {
        _authRejectionMessage.value = null
        scope.launch {
            _isVerifyingLogin.value = true
            try {
                val appCtx = context.applicationContext
                val db = FirebaseFirestore.getInstance(appCtx.getString(R.string.firestore_database_id))
                val localDb = HadirHebatDatabase.getInstance(appCtx)
                val repo = HadirHebatRepository(db = db, auth = Firebase.auth, localDb = localDb)
                when (val result = repo.authenticateLocalUsernamePassword(username, password)) {
                    is UsernameLoginResult.Failed -> {
                        _isVerifyingLogin.value = false
                        _authRejectionMessage.value = result.reason
                        onAuthError(result.reason)
                    }
                    is UsernameLoginResult.Verified -> {
                        val currentCloudUser = Firebase.auth.currentUser
                        val matchedCloudUser = currentCloudUser != null &&
                            currentCloudUser.isEmailVerified &&
                            currentCloudUser.email.equals(result.account.email, ignoreCase = true)
                        if (matchedCloudUser) {
                            _localSessionAccount.value = null
                        } else {
                            if (currentCloudUser != null) {
                                withContext(NonCancellable) {
                                    runCatching { credentialManager.clearCredentialState(ClearCredentialStateRequest()) }
                                    Firebase.auth.signOut()
                                }
                            }
                            _localSessionAccount.value = result.account
                        }
                        _authRejectionMessage.value = null
                        _isVerifyingLogin.value = false
                        onAuthSuccess()
                    }
                }
            } catch (e: Exception) {
                _isVerifyingLogin.value = false
                val msg = e.localizedMessage ?: "Gagal memverifikasi username dan kata sandi."
                _authRejectionMessage.value = msg
                onAuthError(msg)
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        scope: CoroutineScope,
        onAuthCancelled: () -> Unit = {}
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Konfigurasi Google Sign-In tidak ditemukan.")
            return
        }
        _authRejectionMessage.value = null
        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            try {
                val activity = context as? Activity
                if (activity == null) {
                    onAuthError("Konteks Activity tidak tersedia untuk masuk.")
                    return@launch
                }
                val cred = credentialManager.getCredential(activity, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    _isVerifyingLogin.value = true
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    when (val check = verifyRegisteredEmailOrSignOut(context, credentialManager)) {
                        LoginAuthorizationResult.Authorized -> {
                            _localSessionAccount.value = null
                            _authRejectionMessage.value = null
                            _isVerifyingLogin.value = false
                            onAuthSuccess()
                        }
                        is LoginAuthorizationResult.Rejected -> {
                            _authRejectionMessage.value = check.reason
                            _isVerifyingLogin.value = false
                            onAuthError(check.reason)
                        }
                    }
                } else {
                    _isVerifyingLogin.value = false
                    onAuthError("Tipe kredensial tidak sesuai.")
                }
            } catch (e: GetCredentialCancellationException) {
                _isVerifyingLogin.value = false
                Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                onAuthCancelled()
            } catch (e: Exception) {
                _isVerifyingLogin.value = false
                Log.e("Auth", "Google Sign-In failed", e)
                onAuthError(e.localizedMessage ?: "Gagal masuk dengan Google.")
            }
        }
    }

    fun updateLocalSessionAccount(account: UserAccount) {
        if (_localSessionAccount.value != null) {
            _localSessionAccount.value = account
        }
    }

    fun rejectAndSignOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        reason: String
    ) {
        _authRejectionMessage.value = reason
        _isVerifyingLogin.value = false
        signOut(credentialManager, scope)
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                _localSessionAccount.value = null
                try {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w("Auth", "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
