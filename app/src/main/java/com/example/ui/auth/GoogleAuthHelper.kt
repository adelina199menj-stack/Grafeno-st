package com.example.ui.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val AUTH_TAG = "Auth"
private const val AUTO_SIGN_IN_TIMEOUT_MS = 10_000L
private const val SIGN_OUT_PREP_TIMEOUT_MS = 2_000L
private const val SIGN_OUT_CLEANUP_TIMEOUT_MS = 5_000L

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        trySend(firebaseAuth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

private tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

internal fun isFirebaseConfigured(context: Context): Boolean =
    FirebaseApp.getApps(context.applicationContext).isNotEmpty()

private fun resolveDefaultWebClientId(context: Context): String? =
    runCatching {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName,
        )
        if (resId != 0) context.getString(resId) else null
    }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }

private fun mapSignInErrorMessage(context: Context, error: Throwable): String = when (error) {
    is NoCredentialException -> context.getString(R.string.auth_error_no_account)
    is GetCredentialProviderConfigurationException -> context.getString(R.string.auth_error_provider_unavailable)
    is GetCredentialUnsupportedException -> context.getString(R.string.auth_error_unsupported)
    is FirebaseAuthException -> when (error.errorCode) {
        "ERROR_NETWORK_REQUEST_FAILED" -> "Error de red al conectar con Firebase. Verifica tu conexión a internet."
        "ERROR_INVALID_CREDENTIAL" -> "La credencial de Google no es válida o expiró. Intenta nuevamente."
        "ERROR_OPERATION_NOT_ALLOWED" -> "El inicio de sesión con Google no está habilitado en este proyecto de Firebase."
        "ERROR_USER_DISABLED" -> "Esta cuenta ha sido deshabilitada."
        else -> error.localizedMessage ?: context.getString(R.string.auth_error_generic)
    }
    is GetCredentialException -> error.errorMessage?.toString()?.takeIf { it.isNotBlank() }
        ?: error.localizedMessage
        ?: context.getString(R.string.auth_error_generic)
    else -> error.localizedMessage ?: context.getString(R.string.auth_error_generic)
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope,
) {
    if (!isFirebaseConfigured(context)) {
        Log.w(AUTH_TAG, "Auto sign-in skipped: Firebase is not configured (google-services.json missing).")
        onUnauthenticated()
        return
    }
    if (Firebase.auth.currentUser != null) {
        onAuthSuccess()
        return
    }
    val activity = context.findActivity() ?: run {
        Log.w(AUTH_TAG, "Auto sign-in skipped: no valid Activity found.")
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        Log.w(AUTH_TAG, "Auto sign-in skipped: default_web_client_id is missing or blank.")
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
            val result = withTimeoutOrNull(AUTO_SIGN_IN_TIMEOUT_MS) {
                credentialManager.getCredential(activity, request)
            }
            if (result == null) {
                Log.w(AUTH_TAG, "Auto sign-in timed out after ${AUTO_SIGN_IN_TIMEOUT_MS}ms.")
                onUnauthenticated()
                return@launch
            }
            val credential = result.credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                Log.w(AUTH_TAG, "Auto sign-in returned unexpected credential type: ${credential.type}")
                onUnauthenticated()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NoCredentialException) {
            Log.d(AUTH_TAG, "Auto sign-in: no authorized credential on device.")
            onUnauthenticated()
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Auto sign-in cancelled/rejected: ${e.message}", e)
            onUnauthenticated()
        } catch (e: Exception) {
            Log.w(AUTH_TAG, "Auto sign-in failed: ${e.message}", e)
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {},
) {
    if (!isFirebaseConfigured(context)) {
        onAuthError(context.getString(R.string.auth_error_missing_client_id))
        return
    }
    val activity = context.findActivity() ?: run {
        onAuthError("No se pudo iniciar Google Sign-In sin un Activity válido.")
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onAuthError(context.getString(R.string.auth_error_missing_client_id))
        return
    }

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    scope.launch {
        try {
            val credential = credentialManager.getCredential(activity, request).credential
            if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onAuthError("Tipo de credencial inesperado: ${credential.type}")
            }
        } catch (e: GetCredentialCancellationException) {
            Log.w(AUTH_TAG, "Google Sign-In cancelled or rejected by Play Services: ${e.message}", e)
            onAuthCancelled()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(AUTH_TAG, "Google Sign-In failed: ${e.javaClass.simpleName}: ${e.message}", e)
            onAuthError(mapSignInErrorMessage(context, e))
        }
    }
}

fun signOutWithCleanup(
    credentialManager: CredentialManager,
    scope: CoroutineScope,
    beforeFirebaseSignOut: suspend () -> Unit = {},
    afterFirebaseSignOut: suspend () -> Unit = {},
    onSignOutFailure: (Throwable) -> Unit = {},
    onSignOutComplete: () -> Unit = {},
) {
    scope.launch {
        withContext(NonCancellable) {
            val prepared = runCatching {
                withTimeoutOrNull(SIGN_OUT_PREP_TIMEOUT_MS) {
                    beforeFirebaseSignOut()
                } != null
            }.getOrDefault(false)
            if (!prepared) {
                Log.w(AUTH_TAG, "Pre-sign-out state update timed out or failed")
            }

            val signOutFailure = runCatching {
                Firebase.auth.signOut()
            }.exceptionOrNull()

            if (signOutFailure != null) {
                Log.e(AUTH_TAG, "Firebase sign-out failed", signOutFailure)
                onSignOutFailure(signOutFailure)
                onSignOutComplete()
                return@withContext
            }

            onSignOutComplete()

            try {
                withTimeoutOrNull(SIGN_OUT_CLEANUP_TIMEOUT_MS) {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } ?: Log.w(AUTH_TAG, "Credential state clear timed out")
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}", e)
            }

            try {
                val cleaned = withTimeoutOrNull(SIGN_OUT_CLEANUP_TIMEOUT_MS) {
                    afterFirebaseSignOut()
                }
                if (cleaned == null) {
                    Log.w(AUTH_TAG, "Post-sign-out cleanup timed out")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "Failed post-sign-out cleanup: ${e.message}", e)
            }
        }
    }
}

/**
 * Re-authenticates the active Firebase user with Google via Credential Manager
 * so sensitive operations such as account deletion do not fail with
 * FirebaseAuthRecentLoginRequiredException.
 */
suspend fun reauthenticateWithGoogle(
    context: Context,
    credentialManager: CredentialManager,
    user: FirebaseUser,
): Result<Unit> {
    val activity = context.findActivity()
        ?: return Result.failure(IllegalStateException("No se pudo verificar la sesión sin una Activity válida."))
    val clientId = resolveDefaultWebClientId(context)
        ?: return Result.failure(IllegalStateException(context.getString(R.string.auth_error_missing_client_id)))

    val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(signInOption)
        .build()

    return try {
        val credential = credentialManager.getCredential(activity, request).credential
        if (credential is CustomCredential && credential.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(credential.data).idToken
            user.reauthenticate(GoogleAuthProvider.getCredential(token, null)).await()
            Result.success(Unit)
        } else {
            Result.failure(IllegalStateException("Tipo de credencial inesperado: ${credential.type}"))
        }
    } catch (e: GetCredentialCancellationException) {
        Log.w(AUTH_TAG, "Google re-authentication cancelled: ${e.message}", e)
        Result.failure(IllegalStateException("Verificación cancelada. No se eliminó tu cuenta."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.e(AUTH_TAG, "Google re-authentication failed: ${e.javaClass.simpleName}: ${e.message}", e)
        Result.failure(IllegalStateException(mapSignInErrorMessage(context, e)))
    }
}
