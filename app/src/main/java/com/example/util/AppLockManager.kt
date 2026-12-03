package com.example.util

import android.content.Context
import android.content.SharedPreferences
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import java.security.MessageDigest
import java.security.SecureRandom

data class AppLockConfig(
    val isEnabled: Boolean = false,
    val hasPin: Boolean = false,
    val biometricEnabled: Boolean = false,
    val timeoutMillis: Long = AppLockManager.TIMEOUT_IMMEDIATE_MS
) {
    val autoLockTimeoutMs: Long get() = timeoutMillis

    companion object {
        const val TIMEOUT_IMMEDIATE_MS = 0L
        const val TIMEOUT_30_SEC_MS = 30_000L
        const val TIMEOUT_1_MIN_MS = 60_000L
        const val TIMEOUT_5_MIN_MS = 300_000L
    }
}

/**
 * Offline-first App Lock security manager storing a salted SHA-256 PIN hash locally,
 * tracking background auto-lock timeouts, and integrating Android BiometricPrompt (API 28+).
 */
object AppLockManager {
    private const val PREFS_NAME = "ipk_app_lock_prefs"
    private const val KEY_ENABLED = "lock_enabled"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_TIMEOUT_MS = "auto_lock_timeout_ms"
    private const val KEY_LAST_BACKGROUND_MS = "last_background_ms"

    const val TIMEOUT_IMMEDIATE_MS = 0L
    const val TIMEOUT_30_SEC_MS = 30_000L
    const val TIMEOUT_1_MIN_MS = 60_000L
    const val TIMEOUT_5_MIN_MS = 300_000L

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hashPinWithSalt(pin: String, saltHex: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$saltHex:$pin:IPKbizproLock".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun generateSaltHex(): String {
        val bytes = ByteArray(16)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun getConfig(context: Context): AppLockConfig {
        val p = prefs(context)
        val hasPin = !p.getString(KEY_PIN_HASH, null).isNullOrBlank()
        val enabled = p.getBoolean(KEY_ENABLED, false) && hasPin
        return AppLockConfig(
            isEnabled = enabled,
            hasPin = hasPin,
            biometricEnabled = p.getBoolean(KEY_BIOMETRIC, false),
            timeoutMillis = p.getLong(KEY_TIMEOUT_MS, TIMEOUT_IMMEDIATE_MS)
        )
    }

    fun setPinAndEnable(context: Context, newPin: String, biometricEnabled: Boolean? = null): Boolean {
        if (newPin.length != 4 || newPin.any { !it.isDigit() }) return false
        val salt = generateSaltHex()
        val hash = hashPinWithSalt(newPin, salt)
        prefs(context).edit().apply {
            putString(KEY_PIN_SALT, salt)
            putString(KEY_PIN_HASH, hash)
            putBoolean(KEY_ENABLED, true)
            if (biometricEnabled != null) putBoolean(KEY_BIOMETRIC, biometricEnabled)
        }.apply()
        return true
    }

    fun disableLock(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, false)
            .apply()
    }

    fun clearPinAndDisable(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .apply()
    }

    fun verifyPin(context: Context, candidatePin: String): Boolean {
        if (candidatePin.length != 4 || candidatePin.any { !it.isDigit() }) return false
        val p = prefs(context)
        val storedHash = p.getString(KEY_PIN_HASH, null) ?: return false
        val salt = p.getString(KEY_PIN_SALT, null) ?: return false
        val computed = hashPinWithSalt(candidatePin, salt)
        return constantTimeEquals(storedHash, computed)
    }

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_BIOMETRIC, enabled).apply()
    }

    fun setAutoLockTimeoutMillis(context: Context, timeoutMillis: Long) {
        prefs(context).edit().putLong(KEY_TIMEOUT_MS, timeoutMillis.coerceAtLeast(0L)).apply()
    }

    fun recordBackgroundedAt(context: Context, timestampMillis: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_BACKGROUND_MS, timestampMillis).apply()
    }

    fun shouldLockOnLaunch(context: Context): Boolean = getConfig(context).isEnabled

    fun shouldLockOnResume(context: Context, nowMillis: Long = System.currentTimeMillis()): Boolean {
        val cfg = getConfig(context)
        if (!cfg.isEnabled) return false
        val lastBg = prefs(context).getLong(KEY_LAST_BACKGROUND_MS, 0L)
        if (lastBg <= 0L) return false
        return shouldLockForElapsed(lastBg, nowMillis, cfg.timeoutMillis)
    }

    const val EXTERNAL_AUTH_SUPPRESSION_WINDOW_MS = 120_000L

    fun shouldSuppressRelockForExternalAuth(
        externalAuthStartedAtMs: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (externalAuthStartedAtMs <= 0L) return false
        val elapsed = nowMillis - externalAuthStartedAtMs
        return elapsed in 0L..EXTERNAL_AUTH_SUPPRESSION_WINDOW_MS
    }

    fun shouldLockForElapsed(backgroundedAtMillis: Long, resumedAtMillis: Long, timeoutMillis: Long): Boolean {
        if (backgroundedAtMillis <= 0L) return false
        val elapsed = (resumedAtMillis - backgroundedAtMillis).coerceAtLeast(0L)
        return elapsed >= timeoutMillis.coerceAtLeast(0L)
    }

    fun formatTimeoutLabel(timeoutMillis: Long): String = when (timeoutMillis) {
        TIMEOUT_IMMEDIATE_MS -> "Immediately"
        TIMEOUT_30_SEC_MS -> "30 Seconds"
        TIMEOUT_1_MIN_MS -> "1 Minute"
        TIMEOUT_5_MIN_MS -> "5 Minutes"
        else -> "${timeoutMillis / 1000L}s"
    }

    fun canUseBiometric(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val bm = context.getSystemService(BiometricManager::class.java) ?: return false
            val res = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK)
            } else {
                @Suppress("DEPRECATION")
                bm.canAuthenticate()
            }
            res == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            false
        }
    }

    fun authenticateWithBiometric(
        context: Context,
        title: String = "Unlock IPKbizpro",
        subtitle: String = "Verify your fingerprint or face to open your ledger",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biometric prompt requires Android 9+")
            return
        }
        try {
            val executor = ContextCompat.getMainExecutor(context)
            val cancellationSignal = CancellationSignal()
            val prompt = BiometricPrompt.Builder(context)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Use PIN", executor) { _, _ -> }
                .build()

            prompt.authenticate(
                cancellationSignal,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        if (errorCode != BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.BIOMETRIC_ERROR_CANCELED
                        ) {
                            onError(errString?.toString() ?: "Biometric authentication failed")
                        }
                    }

                    override fun onAuthenticationFailed() {
                        onError("Fingerprint not recognized. Try again or enter PIN.")
                    }
                }
            )
        } catch (e: Exception) {
            onError(e.localizedMessage ?: "Biometric unavailable")
        }
    }

    fun shouldRequireLockOnLaunch(context: Context): Boolean = shouldLockOnLaunch(context)

    fun recordUnlocked(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_BACKGROUND_MS, 0L).apply()
    }

    fun setPin(context: Context, newPin: String): Boolean = setPinAndEnable(context, newPin)

    fun setAutoLockTimeout(context: Context, timeoutMs: Long) = setAutoLockTimeoutMillis(context, timeoutMs)

    fun recordBackgroundTimestamp(context: Context) = recordBackgroundedAt(context)

    fun shouldRelockOnResume(context: Context): Boolean = shouldLockOnResume(context)

    fun canAuthenticateBiometric(context: Context): Boolean = canUseBiometric(context)

    fun promptBiometricUnlock(
        activity: Context,
        title: String = "Unlock IPKbizpro",
        subtitle: String = "Verify your fingerprint or face to open your ledger",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        authenticateWithBiometric(
            context = activity,
            title = title,
            subtitle = subtitle,
            onSuccess = onSuccess,
            onError = onError
        )
    }
}
