package com.example.data

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class BackupIntegrityException(message: String) : IllegalStateException(message)

/**
 * Provides SHA-256 checksum envelope wrapping/verification for all backups
 * and Android Keystore AES-256-GCM encryption at rest for app-private automatic backups.
 *
 * Backward compatible: legacy un-enveloped or plaintext JSON backups still decode cleanly
 * after JSON structural validation, while wrapped backups enforce strict SHA-256 integrity.
 */
object BackupIntegrityHelper {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "ipkbizpro_private_backup_aes_key"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128

    private const val ENVELOPE_KEY = "ipkBackupEnvelope"
    private const val ENCRYPTED_KEY = "ipkEncryptedBackup"

    fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun wrapWithIntegrityEnvelope(rawBackupJson: String): String {
        val trimmed = rawBackupJson.trim()
        // Avoid double-wrapping if already enveloped
        val existingObj = runCatching { JSONObject(trimmed) }.getOrNull()
        if (existingObj != null && existingObj.has(ENVELOPE_KEY)) {
            return trimmed
        }
        val checksum = sha256Hex(trimmed)
        return JSONObject().apply {
            put(ENVELOPE_KEY, 1)
            put("algorithm", "SHA-256")
            put("contentSha256", checksum)
            put("wrappedAtMillis", System.currentTimeMillis())
            put("payload", trimmed)
        }.toString(2)
    }

    fun unwrapAndVerifyBackupJson(input: String): Result<String> {
        val trimmed = input.trim()
        if (trimmed.isBlank()) {
            return Result.failure(BackupIntegrityException("Backup file is empty."))
        }
        return try {
            val maybeEncrypted = decryptPrivateBackup(trimmed)
                ?: return Result.failure(BackupIntegrityException("Unable to decrypt private backup file."))
            val root = JSONObject(maybeEncrypted)
            if (root.has(ENVELOPE_KEY)) {
                val expectedSha = root.optString("contentSha256", "").trim().lowercase()
                val payload = root.optString("payload", "")
                if (expectedSha.isBlank() || payload.isBlank()) {
                    return Result.failure(BackupIntegrityException("Backup integrity envelope is incomplete or corrupted."))
                }
                val actualSha = sha256Hex(payload).lowercase()
                if (!constantTimeEquals(expectedSha, actualSha)) {
                    return Result.failure(
                        BackupIntegrityException("Backup checksum mismatch — file may be corrupted or modified.")
                    )
                }
                val innerRoot = JSONObject(payload)
                if (!hasValidBackupStructure(innerRoot)) {
                    return Result.failure(BackupIntegrityException("Backup payload structure is invalid."))
                }
                Result.success(payload)
            } else {
                // Legacy un-enveloped JSON: validate structure strictly
                if (!hasValidBackupStructure(root)) {
                    return Result.failure(BackupIntegrityException("Backup JSON structure is missing required business fields."))
                }
                Result.success(maybeEncrypted)
            }
        } catch (e: BackupIntegrityException) {
            Result.failure(e)
        } catch (e: Exception) {
            Result.failure(BackupIntegrityException("Invalid backup format: ${e.localizedMessage ?: "Malformed JSON"}"))
        }
    }

    fun encryptPrivateBackup(plaintext: String): String {
        return try {
            val secretKey = getOrCreateAesKey() ?: return plaintext
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
            val iv = cipher.iv
            val cipherBytes = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
            JSONObject().apply {
                put(ENCRYPTED_KEY, 1)
                put("cipherAlg", AES_GCM_TRANSFORMATION)
                put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
                put("cipherText", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            }.toString()
        } catch (_: Exception) {
            // Non-Keystore JVM test harnesses or hardware keystore edge cases fall back to checksum-verified JSON
            plaintext
        }
    }

    fun decryptPrivateBackup(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isBlank()) return null
        return try {
            val obj = JSONObject(trimmed)
            if (!obj.has(ENCRYPTED_KEY)) {
                return trimmed
            }
            val iv = Base64.decode(obj.getString("iv"), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(obj.getString("cipherText"), Base64.NO_WRAP)
            val secretKey = getExistingAesKey() ?: return null
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun hasValidBackupStructure(root: JSONObject): Boolean {
        val appField = root.optString("app", "")
        val isExpectedApp = appField.equals("IPKbizpro", ignoreCase = true) ||
            appField.equals("IPK Bizpro", ignoreCase = true) ||
            root.has("settings") ||
            root.has("allBusinesses") ||
            root.has("businessProfile")
        val hasAnyCollection = root.has("products") ||
            root.has("parties") ||
            root.has("sales") ||
            root.has("transactions") ||
            root.has("expenses") ||
            root.has("allBusinesses")
        return isExpectedApp && hasAnyCollection
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var diff = 0
        for (i in a.indices) {
            diff = diff or (a[i].code xor b[i].code)
        }
        return diff == 0
    }

    private fun getExistingAesKey(): SecretKey? {
        return try {
            val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            ks.getKey(KEY_ALIAS, null) as? SecretKey
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateAesKey(): SecretKey? {
        return try {
            getExistingAesKey()?.let { return it }
            val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            keyGenerator.init(spec)
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }
}
