package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.data.DeviceRegistrationManager
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

enum class GoogleAuthErrorKind {
    CANCELLED,
    TESTING_MODE_OR_CONFIG_BLOCK,
    NETWORK_UNAVAILABLE,
    OTHER
}

data class GoogleAuthDiagnostic(
    val kind: GoogleAuthErrorKind,
    val userMessage: String
)

sealed class GoogleInteractiveSignInResult {
    data class Success(val user: FirebaseUser) : GoogleInteractiveSignInResult()
    data class NeedsAccountPickerFallback(
        val intent: Intent,
        val credentialError: Throwable? = null
    ) : GoogleInteractiveSignInResult()
    data class Cancelled(val message: String) : GoogleInteractiveSignInResult()
    data class Failed(val error: Throwable) : GoogleInteractiveSignInResult()
}

object GoogleAuthHelper {
    private const val TAG = "GoogleAuthHelper"
    private const val INSTANT_CANCEL_THRESHOLD_MS = 600L
    private const val FIREBASE_AUTH_TIMEOUT_MS = 25_000L

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    internal fun shouldTreatLegacyResultAsCancelled(resultCode: Int, dataNull: Boolean): Boolean =
        resultCode == Activity.RESULT_CANCELED && dataNull

    internal fun isPlatformOrCooldownCancellation(t: Throwable): Boolean {
        val msg = (t.localizedMessage ?: t.message ?: "").lowercase()
        return msg.isBlank() ||
            msg.contains("temporarily blocked") ||
            msg.contains("too many canceled") ||
            msg.contains("not available") ||
            msg.contains("unsupported") ||
            msg.contains("provider") ||
            msg.contains("no credential") ||
            msg.contains("developer") ||
            msg.contains("sha") ||
            msg.contains("reauth") ||
            msg.contains("token") ||
            msg.contains("account") ||
            msg.contains("gms") ||
            msg.contains("play") ||
            msg.contains("internal") ||
            msg.contains("network") ||
            msg.contains("failed") ||
            msg.contains("unavailable") ||
            msg.contains("cannot") ||
            msg.contains("mismatch") ||
            msg.contains("timeout") ||
            msg.contains("timed out") ||
            msg.contains("interrupted") ||
            msg.contains("flow") ||
            msg.contains("session") ||
            msg.contains("16") ||
            msg.contains("28444")
    }

    fun diagnoseAuthError(t: Throwable): GoogleAuthDiagnostic {
        val raw = (t.localizedMessage ?: t.message ?: "").trim()
        val lower = raw.lowercase()
        return when {
            lower.contains("403") ||
                lower.contains("access_denied") ||
                lower.contains("testing") ||
                lower.contains("unverified") ||
                lower.contains("verification process") ||
                lower.contains("approved testers") ||
                lower.contains("developer_error") ||
                lower.contains("28444") ||
                lower.contains("sha") ||
                lower.contains("status code: 10") ||
                lower.contains("status: 10") ||
                lower.contains("status code: 12500") ||
                lower.contains("12500") -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK,
                    userMessage = "Google OAuth Testing Mode / 403 Block: " +
                        "Open Google Cloud Console (project gen-lang-client-0449223607) -> OAuth consent screen -> Click 'PUBLISH APP' (In Production) to allow all Gmails, OR sign in below using Email & Password."
                )
            }
            t is TimeoutCancellationException ||
                lower.contains("network") ||
                lower.contains("timeout") ||
                lower.contains("timed out") ||
                lower.contains("unavailable") ||
                lower.contains("unable to resolve host") ||
                lower.contains("status code: 7") -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.NETWORK_UNAVAILABLE,
                    userMessage = "Internet connection issue during Google Sign-In. Check Wi-Fi or Mobile Data and tap Retry or Account Picker."
                )
            }
            t is GetCredentialCancellationException ||
                lower.contains("cancel") ||
                lower.contains("dismiss") ||
                lower.contains("12501") -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.CANCELLED,
                    userMessage = "Google Sign-In was cancelled or did not complete. Tap Google Account Picker (متبادل لاگ ان) or Retry to sign in."
                )
            }
            lower.contains("operation_not_allowed") ||
                lower.contains("given sign-in provider is disabled") -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.OTHER,
                    userMessage = "Email/Password Sign-In is not enabled in Firebase Console yet. Enable Authentication -> Sign-in method -> Email/Password in Firebase Console."
                )
            }
            lower.contains("user_disabled") ||
                lower.contains("disabled by an administrator") -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.OTHER,
                    userMessage = "This Google/Firebase account is disabled. Please switch to another Gmail account."
                )
            }
            else -> {
                GoogleAuthDiagnostic(
                    kind = GoogleAuthErrorKind.OTHER,
                    userMessage = raw.ifBlank { "Google Sign-In failed. Please use Google Account Picker or retry." }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    fun buildLegacyGoogleSignInIntent(context: Context): Intent? {
        val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
            .getOrDefault("")
            .trim()
        if (webClientId.isBlank()) return null
        val uiContext = context.findActivity() ?: context
        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestIdToken(webClientId)
            .requestEmail()
            .build()
        return GoogleSignIn.getClient(uiContext, gso).signInIntent
    }

    @Suppress("DEPRECATION")
    suspend fun clearGoogleSignInClients(context: Context) {
        runCatching {
            CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest())
        }
        runCatching {
            val webClientId = context.getString(R.string.default_web_client_id)
            if (webClientId.isNotBlank()) {
                val uiContext = context.findActivity() ?: context
                val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(webClientId)
                    .requestEmail()
                    .build()
                withTimeoutOrNull(5_000L) {
                    GoogleSignIn.getClient(uiContext, gso).signOut().await()
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    suspend fun handleLegacyGoogleSignInResult(
        context: Context,
        data: Intent?,
        resultCode: Int = Activity.RESULT_OK
    ): Result<FirebaseUser> {
        return try {
            if (shouldTreatLegacyResultAsCancelled(resultCode, data == null)) {
                return Result.failure(GetCredentialCancellationException("Google Account selection was dismissed."))
            }
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            val idToken = account.idToken
            if (idToken.isNullOrBlank()) {
                return Result.failure(
                    IllegalStateException("Google Account Picker returned no ID token. Verify default_web_client_id and SHA-1 in Firebase Console.")
                )
            }
            val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
            val authResult = withTimeoutOrNull(FIREBASE_AUTH_TIMEOUT_MS) {
                Firebase.auth.signInWithCredential(firebaseCredential).await()
            } ?: return Result.failure(
                IllegalStateException("Network timeout while signing in with Google. Check internet and tap Retry.")
            )
            val signedUser = authResult.user
                ?: return Result.failure(IllegalStateException("Firebase sign-in returned no user."))
            val gmail = signedUser.email ?: account.email ?: ""
            if (gmail.isNotBlank()) {
                DeviceRegistrationManager.setRegisteredGmail(context, gmail)
            }
            Result.success(signedUser)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Network timeout while signing in with Google. Check internet and tap Retry.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiException) {
            val mapped = when (e.statusCode) {
                GoogleSignInStatusCodes.SIGN_IN_CANCELLED, 12501 ->
                    GetCredentialCancellationException("Google Account selection was cancelled.")
                GoogleSignInStatusCodes.DEVELOPER_ERROR, 10 ->
                    IllegalStateException("DEVELOPER_ERROR (status code: 10) SHA-1/package mismatch for ${context.packageName}.")
                GoogleSignInStatusCodes.SIGN_IN_FAILED, 12500 ->
                    IllegalStateException("Google Sign-In failed (status code: 12500). Check OAuth consent screen Publishing status (In Production) and Play Services.")
                GoogleSignInStatusCodes.NETWORK_ERROR, 7 ->
                    IllegalStateException("Network error during Google Sign-In (status code: 7).")
                else -> e
            }
            Log.e(TAG, "Google Account Picker fallback failed with status=${e.statusCode}", e)
            Result.failure(mapped)
        } catch (e: Exception) {
            Log.e(TAG, "Google Account Picker fallback failed", e)
            Result.failure(e)
        }
    }

    suspend fun startGoogleSignInWithFallback(
        context: Context,
        clearExistingSession: Boolean = false
    ): GoogleInteractiveSignInResult {
        val uiContext = context.findActivity() ?: context
        if (clearExistingSession) {
            clearGoogleSignInClients(uiContext)
            DeviceRegistrationManager.setDriveAuthorized(context, false)
            DeviceRegistrationManager.setLastDriveSync(context, 0L, null)
        }

        val webClientId = runCatching { context.getString(R.string.default_web_client_id) }
            .getOrDefault("")
            .trim()
        if (webClientId.isBlank()) {
            return GoogleInteractiveSignInResult.Failed(
                IllegalStateException("Google Web Client ID is missing in configuration.")
            )
        }

        val credentialManager = CredentialManager.create(uiContext)
        var credentialError: Throwable? = null

        // 1. Primary: Jetpack Credential Manager Sign in with Google
        val primaryStartMs = SystemClock.elapsedRealtime()
        try {
            val signInWithGoogleOption = GetSignInWithGoogleOption.Builder(webClientId).build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(signInWithGoogleOption)
                .build()
            val response = credentialManager.getCredential(uiContext, primaryRequest)
            return handleCredentialResponse(context, response).fold(
                onSuccess = { GoogleInteractiveSignInResult.Success(it) },
                onFailure = { GoogleInteractiveSignInResult.Failed(it) }
            )
        } catch (e: TimeoutCancellationException) {
            Log.w(TAG, "Primary GetSignInWithGoogleOption timed out: ${e.message}", e)
            credentialError = e
        } catch (e: CancellationException) {
            if (e !is GetCredentialCancellationException) throw e
            val elapsed = SystemClock.elapsedRealtime() - primaryStartMs
            // Fall through to classic Google Account Picker if Play Services aborted post-selection or rapidly;
            // only treat as clean user dismiss if Credential Manager genuinely was dismissed without switching accounts.
            if (!clearExistingSession && !isPlatformOrCooldownCancellation(e) && elapsed >= INSTANT_CANCEL_THRESHOLD_MS) {
                Log.w(TAG, "Primary Credential Manager cancelled after ${elapsed}ms; falling back to Account Picker.", e)
            } else {
                Log.w(TAG, "Primary Credential Manager cancelled rapidly (${elapsed}ms): ${e.message}", e)
            }
            credentialError = e
        } catch (e: Exception) {
            Log.w(TAG, "Primary GetSignInWithGoogleOption failed: ${e.message}", e)
            credentialError = e
        }

        // 2. Secondary: Credential Manager Google ID option (skip when switching account directly into full picker)
        if (!clearExistingSession && credentialError !is GetCredentialCancellationException) {
            val secondaryStartMs = SystemClock.elapsedRealtime()
            try {
                val googleIdOption = GetGoogleIdOption.Builder()
                    .setFilterByAuthorizedAccounts(false)
                    .setServerClientId(webClientId)
                    .setAutoSelectEnabled(false)
                    .build()
                val fallbackRequest = GetCredentialRequest.Builder()
                    .addCredentialOption(googleIdOption)
                    .build()
                val fallbackResponse = credentialManager.getCredential(uiContext, fallbackRequest)
                return handleCredentialResponse(context, fallbackResponse).fold(
                    onSuccess = { GoogleInteractiveSignInResult.Success(it) },
                    onFailure = { GoogleInteractiveSignInResult.Failed(it) }
                )
            } catch (e: TimeoutCancellationException) {
                credentialError = credentialError ?: e
            } catch (e: CancellationException) {
                if (e !is GetCredentialCancellationException) throw e
                val elapsed = SystemClock.elapsedRealtime() - secondaryStartMs
                Log.w(TAG, "Secondary GetGoogleIdOption cancelled (${elapsed}ms): ${e.message}", e)
                credentialError = credentialError ?: e
            } catch (e: Exception) {
                Log.w(TAG, "Secondary GetGoogleIdOption failed: ${e.message}", e)
                credentialError = credentialError ?: e
            }
        }

        // 3. Tertiary Fallback: Classic Play Services Google Account Picker Intent (reliable across all OEMs/Android versions)
        val primaryMsg = (credentialError?.localizedMessage ?: credentialError?.message ?: "").lowercase()
        val isExplicitOAuthTestingBlock = primaryMsg.contains("403") ||
            primaryMsg.contains("access_denied") ||
            primaryMsg.contains("verification process") ||
            primaryMsg.contains("approved testers")
        if (isExplicitOAuthTestingBlock && credentialError != null) {
            return GoogleInteractiveSignInResult.Failed(credentialError)
        }
        val legacyIntent = buildLegacyGoogleSignInIntent(uiContext)
        return if (legacyIntent != null) {
            GoogleInteractiveSignInResult.NeedsAccountPickerFallback(
                intent = legacyIntent,
                credentialError = credentialError
            )
        } else {
            GoogleInteractiveSignInResult.Failed(
                credentialError ?: IllegalStateException("Google Sign-In could not start on this device.")
            )
        }
    }

    suspend fun signInWithGoogleCredentialManager(context: Context): Result<FirebaseUser> {
        return when (val res = startGoogleSignInWithFallback(context, clearExistingSession = false)) {
            is GoogleInteractiveSignInResult.Success -> Result.success(res.user)
            is GoogleInteractiveSignInResult.Cancelled ->
                Result.failure(GetCredentialCancellationException(res.message))
            is GoogleInteractiveSignInResult.NeedsAccountPickerFallback ->
                Result.failure(
                    res.credentialError ?: IllegalStateException("Use Google Account Picker to complete sign-in.")
                )
            is GoogleInteractiveSignInResult.Failed -> Result.failure(res.error)
        }
    }

    /**
     * Cleanly resets Credential Manager & Firebase token cache before launching fresh interactive
     * Google Sign-In, preserving ALL local Room business data, settings, Pattern Lock, and linked devices.
     */
    suspend fun reconnectGoogleAccount(context: Context): Result<FirebaseUser> {
        clearGoogleSignInClients(context)
        DeviceRegistrationManager.setDriveAuthorized(context, false)
        DeviceRegistrationManager.setLastDriveSync(context, 0L, null)
        return signInWithGoogleCredentialManager(context)
    }

    suspend fun trySilentGoogleSignIn(context: Context): FirebaseUser? {
        val current = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (current != null) {
            current.email?.let { DeviceRegistrationManager.setRegisteredGmail(context, it) }
            return current
        }
        return try {
            val webClientId = context.getString(R.string.default_web_client_id)
            if (webClientId.isBlank()) return null
            val uiContext = context.findActivity() ?: context
            val credentialManager = CredentialManager.create(uiContext)
            val googleIdOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .setAutoSelectEnabled(true)
                .build()
            val request = GetCredentialRequest.Builder()
                .addCredentialOption(googleIdOption)
                .build()
            val response = withTimeoutOrNull(10_000L) {
                credentialManager.getCredential(uiContext, request)
            } ?: return null
            handleCredentialResponse(context, response).getOrNull()
        } catch (_: Exception) {
            null
        }
    }

    suspend fun handleCredentialResponse(
        context: Context,
        response: GetCredentialResponse
    ): Result<FirebaseUser> {
        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            return try {
                val googleIdTokenCredential = GoogleIdTokenCredential.createFrom(credential.data)
                val firebaseCredential = GoogleAuthProvider.getCredential(googleIdTokenCredential.idToken, null)
                val authResult = withTimeoutOrNull(FIREBASE_AUTH_TIMEOUT_MS) {
                    Firebase.auth.signInWithCredential(firebaseCredential).await()
                } ?: return Result.failure(
                    IllegalStateException("Network timeout while signing in with Google. Check internet and tap Retry.")
                )
                val signedUser = authResult.user
                    ?: return Result.failure(IllegalStateException("Firebase sign-in returned no user."))
                val gmail = signedUser.email ?: googleIdTokenCredential.id
                if (gmail.isNotBlank()) {
                    DeviceRegistrationManager.setRegisteredGmail(context, gmail)
                }
                Result.success(signedUser)
            } catch (e: TimeoutCancellationException) {
                Result.failure(IllegalStateException("Network timeout while signing in with Google. Check internet and tap Retry.", e))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "handleCredentialResponse failed", e)
                Result.failure(e)
            }
        }
        return Result.failure(IllegalStateException("Unsupported credential type returned."))
    }

    suspend fun signUpWithEmailPassword(
        context: Context,
        email: String,
        password: String
    ): Result<FirebaseUser> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.length < 6) {
            return Result.failure(IllegalArgumentException("Valid email and password (minimum 6 characters) are required."))
        }
        return try {
            val authResult = withTimeoutOrNull(FIREBASE_AUTH_TIMEOUT_MS) {
                Firebase.auth.createUserWithEmailAndPassword(cleanEmail, password).await()
            } ?: return Result.failure(IllegalStateException("Network timeout while creating account. Check internet and retry."))
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Account creation returned no user."))
            runCatching { user.sendEmailVerification() }
            DeviceRegistrationManager.setRegisteredGmail(context, user.email ?: cleanEmail)
            Result.success(user)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Network timeout while creating account. Check internet and retry.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "signUpWithEmailPassword failed", e)
            Result.failure(e)
        }
    }

    suspend fun signInWithEmailPassword(
        context: Context,
        email: String,
        password: String
    ): Result<FirebaseUser> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank() || password.isBlank()) {
            return Result.failure(IllegalArgumentException("Email and password are required."))
        }
        return try {
            val authResult = withTimeoutOrNull(FIREBASE_AUTH_TIMEOUT_MS) {
                Firebase.auth.signInWithEmailAndPassword(cleanEmail, password).await()
            } ?: return Result.failure(IllegalStateException("Network timeout while signing in. Check internet and retry."))
            val user = authResult.user
                ?: return Result.failure(IllegalStateException("Email sign-in returned no user."))
            DeviceRegistrationManager.setRegisteredGmail(context, user.email ?: cleanEmail)
            Result.success(user)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Network timeout while signing in. Check internet and retry.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "signInWithEmailPassword failed", e)
            Result.failure(e)
        }
    }

    suspend fun sendPasswordReset(email: String): Result<Unit> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter your email address first."))
        }
        return try {
            withTimeoutOrNull(FIREBASE_AUTH_TIMEOUT_MS) {
                Firebase.auth.sendPasswordResetEmail(cleanEmail).await()
                Unit
            } ?: return Result.failure(IllegalStateException("Network timeout while sending reset email. Check internet and retry."))
            Result.success(Unit)
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Network timeout while sending reset email. Check internet and retry.", e))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
