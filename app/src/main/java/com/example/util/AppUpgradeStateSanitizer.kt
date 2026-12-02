package com.example.util

import android.content.Context
import android.content.SharedPreferences
import com.example.BuildConfig
import com.example.data.DeviceRegistrationManager
import com.example.data.cloud.AppUpdateManager

data class UpgradeSanitizeDecision(
    val isUpgrade: Boolean,
    val shouldClearStaleCaches: Boolean,
    val preservePersistentState: Boolean = true
)

object AppUpgradeSanitizerLogic {
    fun evaluateUpgrade(previousVersionCode: Int, currentVersionCode: Int): UpgradeSanitizeDecision {
        val isUpgrade = previousVersionCode in 1 until currentVersionCode
        val isVersionChanged = previousVersionCode != currentVersionCode
        return UpgradeSanitizeDecision(
            isUpgrade = isUpgrade,
            shouldClearStaleCaches = isUpgrade || (previousVersionCode == 0 && isVersionChanged),
            preservePersistentState = true
        )
    }
}

/**
 * Safely clears stale UI, update-blocker, and sync error caches whenever the APK updates
 * to a newer versionCode, while strictly preserving all Room database records, linked devices,
 * device permissions, and business profiles.
 */
object AppUpgradeStateSanitizer {
    private const val PREFS_NAME = "ipk_upgrade_sanitizer_prefs"
    private const val KEY_LAST_VERSION_CODE = "last_handled_version_code"
    private const val KEY_LAST_UPGRADE_TS = "last_upgrade_timestamp"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun sanitizeOnAppStart(context: Context): UpgradeSanitizeDecision {
        val prefs = getPrefs(context)
        val prevVersion = prefs.getInt(KEY_LAST_VERSION_CODE, 0)
        val currentVersion = BuildConfig.VERSION_CODE
        val decision = AppUpgradeSanitizerLogic.evaluateUpgrade(prevVersion, currentVersion)

        // Always clear expired force-update lock if installed APK already satisfies minRequiredVersionCode
        AppUpdateManager.getEffectivePolicy(context, currentVersion)

        if (decision.shouldClearStaleCaches) {
            clearTransientCachesOnly(context)
            prefs.edit()
                .putInt(KEY_LAST_VERSION_CODE, currentVersion)
                .putLong(KEY_LAST_UPGRADE_TS, System.currentTimeMillis())
                .apply()
        }
        return decision
    }

    /**
     * Clears only transient sync-error / snapshot-hash / stale UI caches so updated features
     * (like Link Devices) and clean sync retry states appear immediately without wiping data.
     * NEVER clears Room DB, DeviceAuthInfo, linked_devices_json, or business profiles.
     */
    fun clearTransientCachesOnly(context: Context) {
        // Clear any stale legacy Drive sync error banner
        DeviceRegistrationManager.setLastDriveSync(context, 0L, null)

        // Clear stale snapshot hash so next sync validates cleanly without deleting backup timestamps
        val syncMeta = context.getSharedPreferences("ipk_sync_meta_prefs", Context.MODE_PRIVATE)
        syncMeta.edit()
            .remove("vault_backup_hash")
            .apply()
    }

    fun getLastHandledVersionCode(context: Context): Int =
        getPrefs(context).getInt(KEY_LAST_VERSION_CODE, 0)
}
