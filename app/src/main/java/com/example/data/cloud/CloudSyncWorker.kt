package com.example.data.cloud

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.BackupIntegrityHelper
import com.example.data.BackupManager
import com.example.data.DeviceRegistrationManager
import com.example.data.VyaparRepository
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

/**
 * Reliable Android WorkManager background sync worker.
 * Wakes automatically when network connectivity (NetworkType.CONNECTED) returns,
 * pushes pending/failed local Room records & deletion tombstones to Firestore with exponential backoff,
 * and uploads verified, integrity-wrapped versioned snapshots to Google Drive if authorized.
 */
class CloudSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val auth = DeviceRegistrationManager.getAuthInfo(applicationContext)
            val localRepo = VyaparRepository(AppDatabase.getDatabase(applicationContext).vyaparDao())

            var firestoreOk = true
            var vaultOk = true
            val currentUser = try {
                Firebase.auth.currentUser
            } catch (_: Exception) {
                null
            }
            if (currentUser != null && auth.isRegistered && auth.workspaceId.isNotBlank() && auth.canWriteData) {
                val cloudRepo = CloudSyncRepository(applicationContext, localRepo)
                localRepo.autoResolveSafeConflicts(auth.isPrimaryAdmin)
                localRepo.resetAllFailedToPending()
                firestoreOk = cloudRepo.pushPendingChanges(auth.workspaceId, currentUser.uid)
                val backupContent = localRepo.createBackupContent()
                vaultOk = cloudRepo.uploadCloudVaultBackup(
                    workspaceId = auth.workspaceId,
                    currentUid = currentUser.uid,
                    auth = auth,
                    content = backupContent,
                    forceUpload = false
                ).isSuccess
                val emailForEscrow = currentUser.email?.takeIf { it.isNotBlank() } ?: auth.registeredGmail
                if (emailForEscrow.isNotBlank()) {
                    val activeBizName = backupContent.businessProfile?.name
                        ?: backupContent.allBusinesses.firstOrNull { !it.isDeleted }?.name
                        ?: auth.businessName
                    cloudRepo.uploadEscrowRecoveryVault(
                        ownerGmail = emailForEscrow,
                        workspaceId = auth.workspaceId,
                        businessName = activeBizName,
                        content = backupContent
                    )
                }
                if (DeviceRegistrationManager.isAutoDriveSyncEnabled(applicationContext) &&
                    DeviceRegistrationManager.isDriveAuthorized(applicationContext)
                ) {
                    try {
                        val fp = GoogleDriveSyncManager.computeContentFingerprint(backupContent)
                        if (fp != DeviceRegistrationManager.getLastDriveUploadedHash(applicationContext)) {
                            val driveMgr = GoogleDriveSyncManager()
                            when (val tok = driveMgr.requestDriveAccessToken(applicationContext)) {
                                is DriveTokenResult.Success -> {
                                    val rawJson = BackupManager.generateBackupJson(backupContent)
                                    val wrappedJson = BackupIntegrityHelper.wrapWithIntegrityEnvelope(rawJson)
                                    val up = driveMgr.uploadVersionedVerifiedBackup(
                                        accessToken = tok.accessToken,
                                        auth = auth,
                                        jsonContent = wrappedJson,
                                        description = GoogleDriveSyncManager.resolveRoleDescription(auth)
                                    )
                                    up.onSuccess { fid ->
                                        DeviceRegistrationManager.setDriveAuthorized(applicationContext, true)
                                        DeviceRegistrationManager.setDriveFileId(applicationContext, fid)
                                        DeviceRegistrationManager.setLastDriveUploadedHash(applicationContext, fp)
                                        DeviceRegistrationManager.setLastDriveSync(applicationContext, System.currentTimeMillis(), null)
                                    }.onFailure { err ->
                                        when (err) {
                                            is DriveAuthExpiredException -> {
                                                driveMgr.clearCachedDriveToken(applicationContext, tok.accessToken)
                                                DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                                                DeviceRegistrationManager.setLastDriveSync(
                                                    applicationContext,
                                                    0L,
                                                    "Google Account Reconnection Required"
                                                )
                                            }
                                            is DriveApiDisabledException -> {
                                                DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                                                DeviceRegistrationManager.setLastDriveSync(
                                                    applicationContext,
                                                    0L,
                                                    err.localizedMessage ?: "Google Drive API is not enabled in Cloud Console"
                                                )
                                            }
                                            else -> {
                                                DeviceRegistrationManager.setLastDriveSync(
                                                    applicationContext,
                                                    0L,
                                                    err.localizedMessage ?: "Drive backup failed"
                                                )
                                            }
                                        }
                                    }
                                }
                                is DriveTokenResult.NeedsConsent -> {
                                    DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                                    DeviceRegistrationManager.setLastDriveSync(
                                        applicationContext,
                                        0L,
                                        "Google Drive permission required — tap Allow once"
                                    )
                                }
                                is DriveTokenResult.Error -> {
                                    if (tok.isAuthExpired) {
                                        DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                                        DeviceRegistrationManager.setLastDriveSync(
                                            applicationContext,
                                            0L,
                                            "Google Account Reconnection Required"
                                        )
                                    } else {
                                        DeviceRegistrationManager.setLastDriveSync(
                                            applicationContext,
                                            0L,
                                            tok.message
                                        )
                                    }
                                }
                            }
                        }
                    } catch (e: DriveAuthExpiredException) {
                        DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                        DeviceRegistrationManager.setLastDriveSync(
                            applicationContext,
                            0L,
                            "Google Account Reconnection Required"
                        )
                    } catch (e: DriveApiDisabledException) {
                        DeviceRegistrationManager.setDriveAuthorized(applicationContext, false)
                        DeviceRegistrationManager.setLastDriveSync(
                            applicationContext,
                            0L,
                            e.localizedMessage ?: "Google Drive API is not enabled in Cloud Console"
                        )
                    } catch (e: Exception) {
                        Log.w(TAG, "CloudSyncWorker Drive notice: ${e.message}")
                    }
                }
            }

            if (firestoreOk && vaultOk) Result.success() else Result.retry()
        } catch (e: Exception) {
            Log.w(TAG, "CloudSyncWorker failed, scheduling retry: ${e.message}")
            Result.retry()
        }
    }

    companion object {
        private const val TAG = "CloudSyncWorker"
        private const val UNIQUE_ONETIME_SYNC = "ipk_bizpro_immediate_sync"
        private const val UNIQUE_PERIODIC_SYNC = "ipk_bizpro_periodic_sync"
        private const val UNIQUE_PERIODIC_DRIVE_BACKUP = "ipk_bizpro_periodic_drive_backup"

        fun enqueueImmediateOnNetwork(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                    UNIQUE_ONETIME_SYNC,
                    ExistingWorkPolicy.REPLACE,
                    req
                )
            } catch (_: Exception) {
                // Unit test environments without initialized WorkManager can ignore cleanly
            }
        }

        fun schedulePeriodicSync(context: Context) {
            try {
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<CloudSyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_SYNC,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            } catch (_: Exception) {
                // Safe no-op in non-WorkManager test harnesses
            }
        }

        fun schedulePeriodicDriveBackup(context: Context, intervalHours: Long = 12L) {
            try {
                val safeHours = intervalHours.coerceIn(1L, 24L)
                val constraints = Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
                val req = PeriodicWorkRequestBuilder<CloudSyncWorker>(safeHours, TimeUnit.HOURS)
                    .setConstraints(constraints)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 60, TimeUnit.SECONDS)
                    .build()
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_PERIODIC_DRIVE_BACKUP,
                    ExistingPeriodicWorkPolicy.KEEP,
                    req
                )
            } catch (_: Exception) {
                // Safe no-op in non-WorkManager test harnesses
            }
        }
    }
}
