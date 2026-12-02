package com.example.util

import java.util.Locale

/**
 * Pure-Kotlin helpers for 4-tab Onboarding duplicate/lookup validation,
 * Backup Summary formatting (timestamp, KB/MB size, storage locations),
 * and 5-minute online invite expiry calculation.
 */
object BackupSummaryFormatter {

    fun formatSizeBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 KB"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes.toDouble() / 1024.0
        if (kb < 1024.0) {
            return String.format(Locale.US, "%.1f KB", kb)
        }
        val mb = kb / 1024.0
        return String.format(Locale.US, "%.2f MB", mb)
    }

    fun resolveStorageLocations(
        hasCloudVault: Boolean,
        hasGoogleDrive: Boolean,
        hasPublicDownloadsBackup: Boolean,
        hasPrivateAutoBackup: Boolean = true
    ): String {
        val places = mutableListOf<String>()
        if (hasCloudVault) places.add("Cloud Vault")
        if (hasGoogleDrive) places.add("Google Drive")
        if (hasPublicDownloadsBackup) places.add("Download/IPKBIZPRO")
        if (places.isEmpty() || hasPrivateAutoBackup && !hasPublicDownloadsBackup) {
            places.add("App Local Backup")
        }
        return places.joinToString(" • ")
    }

    fun latestBackupTimestamp(vararg timestamps: Long): Long {
        return timestamps.maxOrNull()?.coerceAtLeast(0L) ?: 0L
    }
}

object AccountLookupValidator {

    fun normalizePhoneKey(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return if (digits.length >= 10) digits.takeLast(10) else digits
    }

    fun normalizeEmail(rawEmail: String): String = rawEmail.trim().lowercase(Locale.US)

    fun isValidEmailFormat(rawEmail: String): Boolean {
        val clean = normalizeEmail(rawEmail)
        if (clean.isBlank() || !clean.contains("@") || !clean.contains(".")) return false
        val atIdx = clean.indexOf('@')
        val dotIdx = clean.lastIndexOf('.')
        return atIdx > 0 && dotIdx > atIdx + 1 && dotIdx < clean.length - 1 && !clean.contains(' ')
    }

    fun matchesLocalAccount(
        inputEmail: String,
        inputPhone: String,
        existingEmail: String,
        existingPhone: String
    ): Boolean {
        val inEmail = normalizeEmail(inputEmail)
        val exEmail = normalizeEmail(existingEmail)
        if (inEmail.isNotBlank() && exEmail.isNotBlank() && inEmail == exEmail) {
            return true
        }
        val inPhone = normalizePhoneKey(inputPhone)
        val exPhone = normalizePhoneKey(existingPhone)
        return inPhone.length >= 7 && exPhone.length >= 7 && inPhone == exPhone
    }
}

object InviteExpiryHelper {
    const val ONLINE_INVITE_TTL_MS: Long = 5L * 60L * 1000L

    fun computeExpiresAtMillis(nowMillis: Long = System.currentTimeMillis()): Long {
        return nowMillis + ONLINE_INVITE_TTL_MS
    }

    fun isInviteExpired(
        expiresAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (expiresAtMillis <= 0L) return false
        return nowMillis >= expiresAtMillis
    }

    fun remainingMinutesSecondsLabel(
        expiresAtMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        if (expiresAtMillis <= 0L) return "5 min TTL"
        val remainingMs = (expiresAtMillis - nowMillis).coerceAtLeast(0L)
        if (remainingMs == 0L) return "Expired"
        val totalSec = remainingMs / 1000L
        val mins = totalSec / 60L
        val secs = totalSec % 60L
        return String.format(Locale.US, "%d:%02d", mins, secs)
    }
}
