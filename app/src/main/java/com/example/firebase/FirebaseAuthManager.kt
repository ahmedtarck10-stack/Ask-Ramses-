package com.example.firebase

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

sealed interface OAuthAuthorizationOutcome {
    data class Authorized(val accessToken: String) : OAuthAuthorizationOutcome
    data class NeedsResolution(val pendingIntent: PendingIntent) : OAuthAuthorizationOutcome
    data class Failure(val error: Throwable) : OAuthAuthorizationOutcome
}

class FirebaseAuthManager(private val context: Context) {

    companion object {
        private const val TAG = "FirebaseAuthManager"
        const val SCOPE_GENERATIVE_LANGUAGE_RETRIEVER =
            "https://www.googleapis.com/auth/generative-language.retriever"

        @Volatile
        private var instance: FirebaseAuthManager? = null

        fun getInstance(context: Context): FirebaseAuthManager {
            return instance ?: synchronized(this) {
                val appCtx = context.applicationContext ?: context
                ensureFirebaseInitialized(appCtx)
                instance ?: FirebaseAuthManager(appCtx).also { instance = it }
            }
        }

        @androidx.annotation.VisibleForTesting
        internal fun resetForTesting() {
            synchronized(this) {
                instance?.detachAuthStateListener()
                instance = null
            }
        }
    }

    @Volatile
    private var listenerRegisteredAuth: FirebaseAuth? = null

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val user = firebaseAuth.currentUser
        _currentUser.value = user
        if (user == null) {
            _oauthAccessToken.value = null
        }
    }

    private fun detachAuthStateListener() {
        runCatching {
            listenerRegisteredAuth?.removeAuthStateListener(authStateListener)
        }
        listenerRegisteredAuth = null
    }

    private val auth: FirebaseAuth?
        get() = runCatching {
            if (ensureFirebaseInitialized(context)) {
                FirebaseAuth.getInstance().also { resolved ->
                    if (listenerRegisteredAuth !== resolved) {
                        runCatching { listenerRegisteredAuth?.removeAuthStateListener(authStateListener) }
                        resolved.addAuthStateListener(authStateListener)
                        listenerRegisteredAuth = resolved
                        _currentUser.value = resolved.currentUser
                    }
                }
            } else {
                null
            }
        }.onFailure {
            Log.w(TAG, "FirebaseAuth unavailable: ${it.message}")
        }.getOrNull()
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _currentUser = MutableStateFlow<FirebaseUser?>(null)
    val currentUser: StateFlow<FirebaseUser?> = _currentUser.asStateFlow()

    // Held strictly in memory (never written to SharedPreferences)
    private val _oauthAccessToken = MutableStateFlow<String?>(null)
    val oauthAccessToken: StateFlow<String?> = _oauthAccessToken.asStateFlow()

    init {
        runCatching {
            val resolved = auth
            if (resolved != null) {
                _currentUser.value = resolved.currentUser
            }
        }.onFailure { Log.w(TAG, "AuthStateListener registration deferred: ${it.message}") }
    }

    fun updateInMemoryOAuthToken(token: String?) {
        _oauthAccessToken.value = token?.trim()?.takeIf { it.isNotBlank() }
    }

    internal fun resolveWebClientId(targetContext: Context): String {
        val webClientIdResId = targetContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            targetContext.packageName
        )
        if (webClientIdResId != 0) {
            val resolved = runCatching { targetContext.getString(webClientIdResId) }
                .getOrNull()
                ?.trim()
                .orEmpty()
            if (resolved.isNotBlank()) return resolved
        }
        return ""
    }

    suspend fun signInWithGoogle(activity: Activity): Result<FirebaseUser> {
        return try {
            val playStatus = runCatching {
                GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(activity)
            }.getOrDefault(ConnectionResult.SUCCESS)
            if (playStatus != ConnectionResult.SUCCESS &&
                playStatus != ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED
            ) {
                val errStr = GoogleApiAvailability.getInstance().getErrorString(playStatus)
                throw IllegalStateException("Google Play Services unavailable ($errStr)")
            }

            val firebaseAuth = auth ?: throw IllegalStateException(
                "Firebase is not configured in this APK build (missing google-services.json)."
            )

            val webClientId = resolveWebClientId(activity)
            if (webClientId.isBlank()) {
                throw IllegalStateException(
                    "Missing Firebase Web Client ID (default_web_client_id). Verify app/google-services.json."
                )
            }

            val credentialManager = CredentialManager.create(activity)

            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId)
                .build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()

            val result = try {
                credentialManager.getCredential(activity, primaryRequest)
            } catch (cancel: GetCredentialCancellationException) {
                throw cancel
            } catch (primaryErr: GetCredentialException) {
                Log.w(
                    TAG,
                    "GetSignInWithGoogleOption failed (${primaryErr.javaClass.simpleName}: ${primaryErr.message}); trying GetGoogleIdOption fallback"
                )
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                credentialManager.getCredential(activity, fallbackRequest)
            }

            val credential = result.credential
            if (credential !is CustomCredential || credential.type != GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                throw IllegalStateException("Unexpected credential type: ${credential.type}")
            }

            val googleIdToken = GoogleIdTokenCredential.createFrom(credential.data).idToken
            val firebaseCredential = GoogleAuthProvider.getCredential(googleIdToken, null)
            val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
            val user = authResult.user ?: throw IllegalStateException("Firebase user is null after sign in")

            Result.success(user)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Sign in cancelled by user: ${e.message}", e)
            Result.failure(e)
        } catch (e: NoCredentialException) {
            Log.e(TAG, "NoCredentialException during Google sign in", e)
            Result.failure(e)
        } catch (e: Exception) {
            Log.e(TAG, "Sign in failed with exception", e)
            Result.failure(e)
        }
    }

    suspend fun authorizeGenerativeLanguageScope(activity: Activity): OAuthAuthorizationOutcome {
        return OAuthAuthorizationOutcome.Failure(
            IllegalStateException("Personal Google AI Studio API key is required so each guest uses their own 1.5M daily token quota.")
        )
    }

    suspend fun trySilentAuthorizeGenerativeLanguageScope(activity: Activity): String? = null

    fun handleAuthorizationActivityResult(
        activity: Activity,
        resultCode: Int,
        data: Intent?
    ): OAuthAuthorizationOutcome {
        return OAuthAuthorizationOutcome.Failure(
            IllegalStateException("Personal Google AI Studio API key is required.")
        )
    }

    fun clearOAuthAccessTokenAsync() {
        _oauthAccessToken.value = null
    }

    fun signOut() {
        clearOAuthAccessTokenAsync()
        runCatching { auth?.signOut() }
        ioScope.launch {
            try {
                CredentialManager.create(context)
                    .clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state", e)
            }
        }
    }
}
