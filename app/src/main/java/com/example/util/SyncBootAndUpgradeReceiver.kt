package com.example.util

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.DeviceRegistrationManager
import com.example.data.cloud.CloudSyncWorker

/**
 * Re-schedules periodic and network-triggered sync + Google Drive backup after device reboot
 * or app update without clearing any user preferences, sessions, or local records.
 */
class SyncBootAndUpgradeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED || action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            try {
                val auth = DeviceRegistrationManager.getAuthInfo(context)
                if (auth.isRegistered && auth.workspaceId.isNotBlank()) {
                    CloudSyncWorker.schedulePeriodicSync(context)
                    CloudSyncWorker.enqueueImmediateOnNetwork(context)
                    if (DeviceRegistrationManager.isAutoDriveSyncEnabled(context)) {
                        CloudSyncWorker.schedulePeriodicDriveBackup(context)
                    }
                }
            } catch (e: Exception) {
                Log.w("SyncBootReceiver", "Reschedule skipped: ${e.message}")
            }
        }
    }
}
