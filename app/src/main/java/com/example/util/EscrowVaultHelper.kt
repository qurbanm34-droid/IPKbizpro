package com.example.util

import java.security.MessageDigest
import java.util.Locale

/**
 * Deterministic Escrow Vault key helper for Firestore `/recovery_vault/{vaultKey}`.
 * No third-party or developer Gmail addresses or passwords are ever hardcoded or exposed.
 */
object EscrowVaultHelper {

    fun normalizeGmail(rawEmail: String): String =
        rawEmail.trim().lowercase(Locale.US)

    fun isValidGmail(rawEmail: String): Boolean {
        val norm = normalizeGmail(rawEmail)
        return norm.contains("@") && norm.substringAfter("@").contains(".") && norm.length >= 6
    }

    fun deriveVaultKey(gmail: String): String {
        val norm = normalizeGmail(gmail)
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("ipk_vault_v1:$norm".toByteArray(Charsets.UTF_8))
        return "vlt_" + digest.joinToString("") { "%02x".format(it) }.take(32)
    }

    fun maskEmail(email: String): String = maskEmailForDisplay(email)

    fun maskEmailForDisplay(email: String): String {
        val norm = normalizeGmail(email)
        val atIdx = norm.indexOf('@')
        if (atIdx <= 1) return norm
        val local = norm.substring(0, atIdx)
        val domain = norm.substring(atIdx)
        val visible = local.take(2)
        return "$visible***$domain"
    }
}
