package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.data.DeviceAuthInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.Locale

data class OfflineApprovalVerification(
    val isValid: Boolean,
    val permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
)

sealed class OfflineVerificationOutcome {
    data class Success(val permissionMode: String) : OfflineVerificationOutcome()
    data class Invalid(val attemptsRemaining: Int) : OfflineVerificationOutcome()
    data class Cooldown(val remainingSeconds: Int) : OfflineVerificationOutcome()
    data object Expired : OfflineVerificationOutcome()
    data object AlreadyUsed : OfflineVerificationOutcome()
}

data class PersistentOfflineRequestState(
    val requestCode: String,
    val mainPhone: String,
    val deviceName: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long
)

/**
 * Deterministic cryptographic codec for 100% offline SIM SMS device pairing.
 * Allows a 2nd device to send a Request Code to the Main Account's SIM number
 * via its own Messages app, and allows the Main Admin (also offline) to generate
 * the matching 6-digit Approval OTP that automatically encodes Read-Write vs Read-Only access.
 *
 * Security invariants:
 * - Online OTP, Offline Request Code, and Offline Approval OTP are strictly separated and never interchangeable.
 * - Request Codes are persisted across screen recompositions/restarts until used or expired (30 min TTL).
 * - Consumed Approval OTPs / Request Codes are tracked locally to prevent replay attacks.
 * - Wrong OTP guesses are rate-limited (max 5 attempts -> 60-second cooldown).
 */
object OfflineSmsPairingCodec {
    private const val SALT = "IPKBIZPRO_OFFLINE_LINK_V1"
    private const val CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private const val PREFS_NAME = "ipkbizpro_offline_pairing_prefs"
    private const val KEY_REQ_CODE = "req_code"
    private const val KEY_REQ_PHONE = "req_main_phone"
    private const val KEY_REQ_DEVICE = "req_device_name"
    private const val KEY_REQ_CREATED_AT = "req_created_at"
    private const val KEY_REQ_EXPIRES_AT = "req_expires_at"
    private const val KEY_CONSUMED_CODES = "consumed_offline_codes"
    private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
    private const val KEY_COOLDOWN_UNTIL = "cooldown_until"

    const val OFFLINE_REQUEST_TTL_MS = 30 * 60 * 1000L
    const val MAX_FAILED_ATTEMPTS = 5
    const val COOLDOWN_DURATION_MS = 60 * 1000L

    fun generateRequestCode(): String {
        return (1..6).map { CODE_ALPHABET.random() }.joinToString("")
    }

    fun normalizePhoneDigits(phone: String): String {
        val digits = phone.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    fun normalizeRequestCode(code: String): String {
        return code.trim().uppercase(Locale.US).replace("[^A-Z0-9]".toRegex(), "")
    }

    fun getOrCreatePersistentRequestCode(
        context: Context,
        mainPhone: String,
        deviceName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PersistentOfflineRequestState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cleanPhone = normalizePhoneDigits(mainPhone)
        val cleanDev = deviceName.trim().ifBlank { "Counter Phone" }
        val existingCode = prefs.getString(KEY_REQ_CODE, "")?.trim().orEmpty()
        val existingPhone = prefs.getString(KEY_REQ_PHONE, "")?.trim().orEmpty()
        val existingCreated = prefs.getLong(KEY_REQ_CREATED_AT, 0L)
        val existingExpires = prefs.getLong(KEY_REQ_EXPIRES_AT, 0L)
        val consumed = prefs.getStringSet(KEY_CONSUMED_CODES, emptySet()) ?: emptySet()

        if (existingCode.length == 6 &&
            existingPhone == cleanPhone &&
            existingExpires > nowMillis &&
            existingCode !in consumed
        ) {
            return PersistentOfflineRequestState(
                requestCode = existingCode,
                mainPhone = cleanPhone,
                deviceName = cleanDev,
                createdAtMillis = existingCreated,
                expiresAtMillis = existingExpires
            )
        }

        var fresh = generateRequestCode()
        var guard = 0
        while (fresh in consumed && guard < 10) {
            fresh = generateRequestCode()
            guard++
        }
        val expiresAt = nowMillis + OFFLINE_REQUEST_TTL_MS
        prefs.edit()
            .putString(KEY_REQ_CODE, fresh)
            .putString(KEY_REQ_PHONE, cleanPhone)
            .putString(KEY_REQ_DEVICE, cleanDev)
            .putLong(KEY_REQ_CREATED_AT, nowMillis)
            .putLong(KEY_REQ_EXPIRES_AT, expiresAt)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_COOLDOWN_UNTIL, 0L)
            .apply()

        return PersistentOfflineRequestState(
            requestCode = fresh,
            mainPhone = cleanPhone,
            deviceName = cleanDev,
            createdAtMillis = nowMillis,
            expiresAtMillis = expiresAt
        )
    }

    fun rotateRequestCode(
        context: Context,
        mainPhone: String,
        deviceName: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PersistentOfflineRequestState {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val existing = prefs.getString(KEY_REQ_CODE, "").orEmpty()
        if (existing.isNotBlank()) {
            markCodeConsumed(context, existing)
        }
        prefs.edit().remove(KEY_REQ_CODE).remove(KEY_REQ_EXPIRES_AT).apply()
        return getOrCreatePersistentRequestCode(context, mainPhone, deviceName, nowMillis)
    }

    fun markCodeConsumed(context: Context, tokenKey: String) {
        val clean = tokenKey.trim().uppercase(Locale.US)
        if (clean.isBlank()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val current = (prefs.getStringSet(KEY_CONSUMED_CODES, emptySet()) ?: emptySet()).toMutableList()
        if (clean !in current) {
            current.add(clean)
        }
        val bounded = current.takeLast(60).toSet()
        prefs.edit().putStringSet(KEY_CONSUMED_CODES, bounded).apply()
    }

    fun isCodeConsumed(context: Context, tokenKey: String): Boolean {
        val clean = tokenKey.trim().uppercase(Locale.US)
        if (clean.isBlank()) return false
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val set = prefs.getStringSet(KEY_CONSUMED_CODES, emptySet()) ?: emptySet()
        return clean in set
    }

    fun deriveOfflineApprovalOtp(
        mainPhone: String,
        requestCode: String,
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ): String {
        val cleanPhone = normalizePhoneDigits(mainPhone)
        val cleanCode = normalizeRequestCode(requestCode)
        val cleanPerm = when (permissionMode) {
            DeviceAuthInfo.PERMISSION_READ_ONLY -> DeviceAuthInfo.PERMISSION_READ_ONLY
            else -> DeviceAuthInfo.PERMISSION_READ_WRITE
        }
        val payload = "$SALT|$cleanPhone|$cleanCode|$cleanPerm"
        val digest = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
        val rawInt = ((digest[0].toInt() and 0x7F) shl 24) or
            ((digest[1].toInt() and 0xFF) shl 16) or
            ((digest[2].toInt() and 0xFF) shl 8) or
            (digest[3].toInt() and 0xFF)
        val sixDigit = 100000 + (rawInt % 900000)
        return sixDigit.toString()
    }

    fun verifyOfflineApprovalOtp(
        mainPhone: String,
        requestCode: String,
        enteredOtp: String
    ): OfflineApprovalVerification {
        val cleanPhone = normalizePhoneDigits(mainPhone)
        val cleanCode = normalizeRequestCode(requestCode)
        val cleanOtp = enteredOtp.trim()
        if (cleanPhone.length < 7 || cleanCode.length < 4 || cleanOtp.length != 6) {
            return OfflineApprovalVerification(isValid = false)
        }
        // Offline Approval OTP must strictly be numeric 6 digits and never equal the Request Code itself
        if (!cleanOtp.all { it.isDigit() } || cleanOtp.equals(cleanCode, ignoreCase = true)) {
            return OfflineApprovalVerification(isValid = false)
        }
        val rwOtp = deriveOfflineApprovalOtp(cleanPhone, cleanCode, DeviceAuthInfo.PERMISSION_READ_WRITE)
        if (cleanOtp == rwOtp) {
            return OfflineApprovalVerification(
                isValid = true,
                permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE
            )
        }
        val roOtp = deriveOfflineApprovalOtp(cleanPhone, cleanCode, DeviceAuthInfo.PERMISSION_READ_ONLY)
        if (cleanOtp == roOtp) {
            return OfflineApprovalVerification(
                isValid = true,
                permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY
            )
        }
        return OfflineApprovalVerification(isValid = false)
    }

    fun verifyOfflineApprovalWithGuard(
        context: Context,
        mainPhone: String,
        requestCode: String,
        enteredOtp: String,
        nowMillis: Long = System.currentTimeMillis()
    ): OfflineVerificationOutcome {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cooldownUntil = prefs.getLong(KEY_COOLDOWN_UNTIL, 0L)
        if (cooldownUntil > nowMillis) {
            val sec = ((cooldownUntil - nowMillis + 999L) / 1000L).toInt().coerceAtLeast(1)
            return OfflineVerificationOutcome.Cooldown(sec)
        }

        val cleanCode = normalizeRequestCode(requestCode)
        val cleanPhone = normalizePhoneDigits(mainPhone)
        val cleanOtp = enteredOtp.trim()
        val replayKey = "APPR_${cleanPhone}_${cleanCode}_$cleanOtp"
        if (isCodeConsumed(context, cleanCode) || isCodeConsumed(context, replayKey)) {
            return OfflineVerificationOutcome.AlreadyUsed
        }

        val storedCode = prefs.getString(KEY_REQ_CODE, "").orEmpty()
        val storedExpiry = prefs.getLong(KEY_REQ_EXPIRES_AT, 0L)
        if (storedCode == cleanCode && storedExpiry > 0L && nowMillis > storedExpiry) {
            return OfflineVerificationOutcome.Expired
        }

        val verification = verifyOfflineApprovalOtp(mainPhone, cleanCode, cleanOtp)
        if (verification.isValid) {
            markCodeConsumed(context, cleanCode)
            markCodeConsumed(context, replayKey)
            prefs.edit()
                .remove(KEY_REQ_CODE)
                .remove(KEY_REQ_EXPIRES_AT)
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_COOLDOWN_UNTIL, 0L)
                .apply()
            return OfflineVerificationOutcome.Success(verification.permissionMode)
        }

        val fails = prefs.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
        return if (fails >= MAX_FAILED_ATTEMPTS) {
            val until = nowMillis + COOLDOWN_DURATION_MS
            prefs.edit()
                .putInt(KEY_FAILED_ATTEMPTS, 0)
                .putLong(KEY_COOLDOWN_UNTIL, until)
                .apply()
            OfflineVerificationOutcome.Cooldown((COOLDOWN_DURATION_MS / 1000L).toInt())
        } else {
            prefs.edit().putInt(KEY_FAILED_ATTEMPTS, fails).apply()
            OfflineVerificationOutcome.Invalid(attemptsRemaining = MAX_FAILED_ATTEMPTS - fails)
        }
    }

    fun buildOfflineLinkRequestSmsBody(
        requestCode: String,
        userName: String,
        gmail: String,
        deviceModel: String,
        requestedDeviceName: String = ""
    ): String {
        val cleanCode = normalizeRequestCode(requestCode)
        val label = userName.trim().ifBlank { requestedDeviceName.trim() }.ifBlank { "Staff User" }
        val emailPart = gmail.trim().ifBlank { "Not set" }
        val modelPart = deviceModel.trim().ifBlank { "Android Mobile" }
        return buildString {
            appendLine("IPKbizpro Offline Link Request")
            appendLine("Request Code: $cleanCode")
            appendLine("User: $label")
            appendLine("Gmail: $emailPart")
            appendLine("Model: $modelPart")
            append("ایڈمن اس Request Code کو IPKbizpro > Multi Devices میں درج کر کے Approval OTP بھیجیں۔")
        }
    }

    fun buildOfflineApprovalReplySmsBody(
        requestCode: String,
        approvalOtp: String,
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ): String {
        val cleanCode = normalizeRequestCode(requestCode)
        val roleText = if (permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only" else "Full Access (Read/Write)"
        return "IPKbizpro Approval OTP: $approvalOtp\nRequest Code: $cleanCode\nAccess: $roleText\nاپنی ایپ میں یہ OTP درج کر کے ڈیوائس لنک مکمل کریں۔"
    }
}

/**
 * Service to generate, launch user's default Messages app via Intent.ACTION_SENDTO,
 * and verify OTP codes for IPKbizpro without requesting dangerous SEND_SMS permissions.
 */
object SmsOtpService {

    private const val TAG = "SmsOtpService"

    private data class OtpRecord(
        val code: String,
        val generatedAt: Long,
        val expiresAt: Long
    )

    private val activeOtps = mutableMapOf<String, OtpRecord>()

    fun createOtp(phoneNumber: String): String {
        val cleanPhone = cleanPhoneNumber(phoneNumber)
        val code = (100000..999999).random().toString()
        val now = System.currentTimeMillis()
        activeOtps[cleanPhone] = OtpRecord(
            code = code,
            generatedAt = now,
            expiresAt = now + (5 * 60 * 1000L)
        )
        return code
    }

    fun verifyOtp(phoneNumber: String, enteredOtp: String): Boolean {
        val cleanPhone = cleanPhoneNumber(phoneNumber)
        val record = activeOtps[cleanPhone] ?: return false

        if (System.currentTimeMillis() > record.expiresAt) {
            activeOtps.remove(cleanPhone)
            return false
        }

        val isValid = (record.code == enteredOtp.trim())
        if (isValid) {
            activeOtps.remove(cleanPhone)
        }
        return isValid
    }

    suspend fun dispatchOtpToSim(
        context: Context,
        phoneNumber: String,
        otpCode: String
    ): Result<String> = withContext(Dispatchers.Main) {
        val cleanPhone = cleanPhoneNumber(phoneNumber)
        val messageBody = "IPKbizpro تصدیقی کوڈ: $otpCode ہے۔ برائے مہربانی یہ کوڈ کسی سے شیئر نہ کریں۔ (IPKbizpro OTP: $otpCode. Valid for 5 minutes.)"
        val launched = openSmsMessengerWithBody(context, cleanPhone, messageBody)
        if (launched) {
            Result.success("SMS میسج ایپ کھل گئی ہے۔ Send دبا کر $cleanPhone پر کوڈ بھیجیں۔")
        } else {
            Result.success("کوڈ تیار ہے: $otpCode — یا اگر SMS نہ ملے تو نیچے Gmail سے verify کریں۔")
        }
    }

    /**
     * Opens user's default SMS app pre-filled with the recipient and OTP message.
     */
    fun openSmsMessenger(context: Context, phoneNumber: String, otpCode: String): Boolean {
        val cleanPhone = cleanPhoneNumber(phoneNumber)
        val message = "IPKbizpro تصدیقی کوڈ: $otpCode ہے۔ یہ کوڈ کسی کو نہ بتائیں۔ (IPKbizpro verification code: $otpCode)"
        return openSmsMessengerWithBody(context, cleanPhone, message)
    }

    /**
     * Opens the device's default Messages app pre-filled with an arbitrary recipient and body.
     * Used for Customer Khata Reminders and 2nd-Device Offline SMS Link Requests.
     */
    fun openSmsMessengerWithBody(context: Context, phoneNumber: String, messageBody: String): Boolean {
        val cleanPhone = cleanPhoneNumber(phoneNumber)
        return try {
            val intent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("smsto:${Uri.encode(cleanPhone)}")
                putExtra("sms_body", messageBody)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Unable to launch SMS app: ${e.message}")
            try {
                val fallback = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, messageBody)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(Intent.createChooser(fallback, "SMS / Message بھیجیں").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
                true
            } catch (ex: Exception) {
                Log.e(TAG, "Fallback message share failed: ${ex.message}")
                false
            }
        }
    }

    fun cleanPhoneNumber(phone: String): String {
        return phone.replace("[^0-9+]".toRegex(), "").trim()
    }
}

