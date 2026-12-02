package com.example.data.cloud

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class AppUpdatePolicy(
    val minRequiredVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.3",
    val forceUpdate: Boolean = false,
    val updateMessage: String = "",
    val downloadUrl: String = "",
    val updatedAtMillis: Long = 0L
)

object AppUpdateEvaluator {
    fun isUpdateRequired(installedVersionCode: Int, policy: AppUpdatePolicy): Boolean {
        return policy.forceUpdate && policy.minRequiredVersionCode > installedVersionCode
    }

    fun mergeMoreRestrictive(existing: AppUpdatePolicy, incoming: AppUpdatePolicy): AppUpdatePolicy {
        return if (incoming.minRequiredVersionCode >= existing.minRequiredVersionCode) {
            incoming
        } else {
            existing
        }
    }
}

/**
 * Persists the highest mandatory version policy received from cloud so an outdated APK
 * cannot bypass a force-update lock by turning off internet / airplane mode.
 * Once the user installs a build whose versionCode >= minRequiredVersionCode, the lock clears automatically.
 */
object AppUpdateManager {
    private const val PREFS_NAME = "israr_app_update_prefs"
    private const val KEY_MIN_VERSION_CODE = "min_required_version_code"
    private const val KEY_LATEST_VERSION_CODE = "latest_version_code"
    private const val KEY_LATEST_VERSION_NAME = "latest_version_name"
    private const val KEY_FORCE_UPDATE = "force_update"
    private const val KEY_UPDATE_MESSAGE = "update_message"
    private const val KEY_DOWNLOAD_URL = "download_url"
    private const val KEY_UPDATED_AT = "updated_at_millis"

    private fun getPrefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCachedPolicy(context: Context): AppUpdatePolicy {
        val prefs = getPrefs(context)
        return AppUpdatePolicy(
            minRequiredVersionCode = prefs.getInt(KEY_MIN_VERSION_CODE, 1),
            latestVersionCode = prefs.getInt(KEY_LATEST_VERSION_CODE, 1),
            latestVersionName = prefs.getString(KEY_LATEST_VERSION_NAME, "1.3") ?: "1.3",
            forceUpdate = prefs.getBoolean(KEY_FORCE_UPDATE, false),
            updateMessage = prefs.getString(KEY_UPDATE_MESSAGE, "") ?: "",
            downloadUrl = prefs.getString(KEY_DOWNLOAD_URL, "") ?: "",
            updatedAtMillis = prefs.getLong(KEY_UPDATED_AT, 0L)
        )
    }

    fun getEffectivePolicy(context: Context, installedVersionCode: Int): AppUpdatePolicy {
        val cached = getCachedPolicy(context)
        if (cached.forceUpdate && installedVersionCode >= cached.minRequiredVersionCode) {
            clearLock(context)
            return AppUpdatePolicy(
                minRequiredVersionCode = installedVersionCode,
                latestVersionCode = maxOf(installedVersionCode, cached.latestVersionCode),
                latestVersionName = cached.latestVersionName,
                forceUpdate = false,
                updateMessage = cached.updateMessage,
                downloadUrl = cached.downloadUrl,
                updatedAtMillis = cached.updatedAtMillis
            )
        }
        return cached
    }

    fun recordRemotePolicy(
        context: Context,
        installedVersionCode: Int,
        remotePolicy: AppUpdatePolicy
    ): AppUpdatePolicy {
        val current = getEffectivePolicy(context, installedVersionCode)
        val effectiveMin = maxOf(current.minRequiredVersionCode, remotePolicy.minRequiredVersionCode)
        val shouldLock = (remotePolicy.forceUpdate && remotePolicy.minRequiredVersionCode > installedVersionCode) ||
            (current.forceUpdate && current.minRequiredVersionCode > installedVersionCode)

        val merged = AppUpdatePolicy(
            minRequiredVersionCode = effectiveMin,
            latestVersionCode = maxOf(current.latestVersionCode, remotePolicy.latestVersionCode, effectiveMin),
            latestVersionName = remotePolicy.latestVersionName.ifBlank { current.latestVersionName },
            forceUpdate = shouldLock,
            updateMessage = remotePolicy.updateMessage.ifBlank { current.updateMessage },
            downloadUrl = remotePolicy.downloadUrl.ifBlank { current.downloadUrl },
            updatedAtMillis = maxOf(current.updatedAtMillis, remotePolicy.updatedAtMillis, System.currentTimeMillis())
        )

        savePolicy(context, merged)
        return merged
    }

    private fun savePolicy(context: Context, policy: AppUpdatePolicy) {
        getPrefs(context).edit()
            .putInt(KEY_MIN_VERSION_CODE, policy.minRequiredVersionCode)
            .putInt(KEY_LATEST_VERSION_CODE, policy.latestVersionCode)
            .putString(KEY_LATEST_VERSION_NAME, policy.latestVersionName)
            .putBoolean(KEY_FORCE_UPDATE, policy.forceUpdate)
            .putString(KEY_UPDATE_MESSAGE, policy.updateMessage)
            .putString(KEY_DOWNLOAD_URL, policy.downloadUrl)
            .putLong(KEY_UPDATED_AT, policy.updatedAtMillis)
            .apply()
    }

    fun clearLock(context: Context) {
        getPrefs(context).edit().putBoolean(KEY_FORCE_UPDATE, false).apply()
    }

    fun clearForTesting(context: Context) {
        getPrefs(context).edit().clear().apply()
    }
}
