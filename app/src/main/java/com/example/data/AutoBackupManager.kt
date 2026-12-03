package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

sealed class AutoBackupResult {
    data class Success(val file: File, val summary: String, val timestamp: Long) : AutoBackupResult()
    data class Skipped(val reason: String) : AutoBackupResult()
    data class Error(val message: String) : AutoBackupResult()
}

object AutoBackupManager {
    private const val PREFS_NAME = "israr_auto_backup_prefs"
    private const val KEY_ENABLED = "auto_backup_enabled"
    private const val KEY_INTERVAL_HOURS = "auto_backup_interval_hours"
    private const val KEY_LAST_TIMESTAMP = "auto_backup_last_timestamp"
    private const val KEY_LAST_STATUS = "auto_backup_last_status"
    private const val KEY_LAST_FILE_NAME = "auto_backup_last_file_name"

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun isAutoBackupEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_ENABLED, true)
    }

    fun setAutoBackupEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getIntervalHours(context: Context): Int {
        // Default: 8 hours (3 times in 24 hours, exactly matching the user request)
        return getPrefs(context).getInt(KEY_INTERVAL_HOURS, 8)
    }

    fun setIntervalHours(context: Context, hours: Int) {
        getPrefs(context).edit().putInt(KEY_INTERVAL_HOURS, hours).apply()
    }

    fun getLastBackupTimestamp(context: Context): Long {
        return getPrefs(context).getLong(KEY_LAST_TIMESTAMP, 0L)
    }

    fun getLastBackupStatus(context: Context): String {
        return getPrefs(context).getString(KEY_LAST_STATUS, "Not run yet") ?: "Not run yet"
    }

    fun getLastBackupFileName(context: Context): String {
        return getPrefs(context).getString(KEY_LAST_FILE_NAME, "") ?: ""
    }

    fun getAutoBackupsDirectory(context: Context): File {
        val dir = File(context.filesDir, "auto_backups")
        if (!dir.exists()) {
            dir.mkdirs()
        }
        return dir
    }

    fun listAutoBackupFiles(context: Context): List<File> {
        val dir = getAutoBackupsDirectory(context)
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    suspend fun listAutoBackupFilesAsync(context: Context): List<File> = withContext(Dispatchers.IO) {
        listAutoBackupFiles(context)
    }

    fun writeProtectedPrivateBackup(file: File, rawBackupJson: String) {
        val verifiedJson = BackupIntegrityHelper.wrapWithIntegrityEnvelope(rawBackupJson)
        val encrypted = BackupIntegrityHelper.encryptPrivateBackup(verifiedJson)
        file.writeText(encrypted, Charsets.UTF_8)
    }

    fun readPrivateBackupJson(file: File): Result<String> {
        return try {
            if (!file.exists()) {
                Result.failure(IllegalStateException("Backup file not found: ${file.name}"))
            } else {
                val raw = file.readText(Charsets.UTF_8)
                BackupIntegrityHelper.unwrapAndVerifyBackupJson(raw)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createPreRestoreSafetyBackup(
        context: Context,
        repository: VyaparRepository
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val content = repository.createBackupContent()
            val json = BackupManager.generateBackupJson(content)
            val dir = getAutoBackupsDirectory(context)
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val file = File(dir, "pre_restore_${dateFormat.format(Date())}.json")
            writeProtectedPrivateBackup(file, json)
            // Keep at most 5 pre-restore safety backups
            val preRestoreFiles = dir.listFiles { f -> f.isFile && f.name.startsWith("pre_restore_") && f.name.endsWith(".json") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            if (preRestoreFiles.size > 5) {
                preRestoreFiles.drop(5).forEach { runCatching { it.delete() } }
            }
            Result.success(file)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun performBackupNow(
        context: Context,
        repository: VyaparRepository
    ): AutoBackupResult = withContext(Dispatchers.IO) {
        try {
            val content = repository.createBackupContent()
            val rawJson = BackupManager.generateBackupJson(content)
            val signedJson = BackupIntegrityHelper.wrapWithIntegrityEnvelope(rawJson)

            val dir = getAutoBackupsDirectory(context)
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val fileName = "auto_backup_${dateFormat.format(Date())}.json"
            val file = File(dir, fileName)
            writeProtectedPrivateBackup(file, rawJson)

            // Save a fixed "latest" encrypted & checksum-signed copy for immediate 1-tap fail-safe recovery
            val latestFile = File(context.filesDir, "latest_auto_backup.json")
            writeProtectedPrivateBackup(latestFile, rawJson)

            // Also maintain persistent SHA-256-wrapped rolling copy inside Download/IPKBIZPRO/Backup (zero storage permission via MediaStore)
            BackupManager.saveRollingAutoBackupToPublicDownloads(context, signedJson)

            // Prune old backups, keeping the most recent 12 snapshots (preserve pre_restore_* files separately)
            val allFiles = listAutoBackupFiles(context).filter { !it.name.startsWith("pre_restore_") }
            if (allFiles.size > 12) {
                allFiles.drop(12).forEach { oldFile ->
                    try { oldFile.delete() } catch (_: Exception) {}
                }
            }

            val now = System.currentTimeMillis()
            val summary = "${content.products.size} Products, ${content.parties.size} Khata Parties, ${content.sales.size} Bills, ${content.expenses.size} Expenses"

            getPrefs(context).edit()
                .putLong(KEY_LAST_TIMESTAMP, now)
                .putString(KEY_LAST_STATUS, "Success: $summary")
                .putString(KEY_LAST_FILE_NAME, fileName)
                .apply()

            AutoBackupResult.Success(file, summary, now)
        } catch (e: Exception) {
            e.printStackTrace()
            val errorMsg = e.localizedMessage ?: "Unknown backup error"
            getPrefs(context).edit()
                .putString(KEY_LAST_STATUS, "Failed: $errorMsg")
                .apply()
            AutoBackupResult.Error(errorMsg)
        }
    }

    suspend fun checkAndPerformScheduledBackup(
        context: Context,
        repository: VyaparRepository
    ): AutoBackupResult? = withContext(Dispatchers.IO) {
        if (!isAutoBackupEnabled(context)) {
            return@withContext AutoBackupResult.Skipped("Auto backup is disabled")
        }

        val lastTime = getLastBackupTimestamp(context)
        val intervalMs = getIntervalHours(context) * 3600 * 1000L
        val now = System.currentTimeMillis()

        // If never backed up, or interval has passed
        if (lastTime == 0L || (now - lastTime) >= intervalMs) {
            return@withContext performBackupNow(context, repository)
        }

        AutoBackupResult.Skipped("Scheduled interval has not elapsed yet")
    }
}
