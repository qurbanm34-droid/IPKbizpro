package com.example.data.cloud

enum class ConnectivityStatus(val label: String) {
    NO_NETWORK("No Network (Wi-Fi & Mobile Data OFF)"),
    WIFI_CONNECTED("Wi-Fi Connected"),
    MOBILE_DATA("Mobile Data Connected"),
    NO_INTERNET_ON_NETWORK("Network Connected – Internet Not Working"),
    SERVER_UNREACHABLE("Internet OK – Cloud Server Temporarily Unreachable"),
    ONLINE_SYNCED("Online & Cloud Synced")
}

/**
 * Pure, testable policy for the continuous online auto-sync & retry loop across
 * Local DB queue, Cloud Firestore, Cloud Vault, Wi-Fi/LAN, and Mobile Data.
 */
object AutoSyncPolicy {
    const val RETRY_INTERVAL_SECONDS = 10

    fun backoffDelaySeconds(consecutiveFailures: Int): Int = when {
        consecutiveFailures <= 0 -> RETRY_INTERVAL_SECONDS
        consecutiveFailures == 1 -> 5
        consecutiveFailures == 2 -> 10
        consecutiveFailures == 3 -> 20
        consecutiveFailures == 4 -> 30
        else -> 60
    }

    fun hasMoreSyncWork(
        isOnline: Boolean,
        pendingFirestoreCount: Int,
        canWriteToCloud: Boolean,
        hasFirebaseUser: Boolean,
        isDriveAuthorized: Boolean = false,
        isAutoDriveSyncEnabled: Boolean = true,
        hasPendingDriveChanges: Boolean = false,
        driveNeedsConsent: Boolean = false,
        hasPendingCloudVaultChanges: Boolean = false,
        failedFirestoreCount: Int = 0,
        hasCloudSyncError: Boolean = false,
        hasVaultSyncError: Boolean = false,
        isCloudErrorRetryable: Boolean = true,
        isVaultErrorRetryable: Boolean = true
    ): Boolean {
        if (!isOnline) return false
        val needsFirestore = hasFirebaseUser && canWriteToCloud &&
            (pendingFirestoreCount > 0 || failedFirestoreCount > 0 || (hasCloudSyncError && isCloudErrorRetryable))
        val needsCloudVault = hasFirebaseUser && canWriteToCloud &&
            (hasPendingCloudVaultChanges || (hasVaultSyncError && isVaultErrorRetryable))
        val needsDirectDrive = isAutoDriveSyncEnabled && isDriveAuthorized && !driveNeedsConsent && hasPendingDriveChanges
        return needsFirestore || needsCloudVault || needsDirectDrive
    }

    data class OfflineFallbackStatus(
        val headline: String,
        val detail: String,
        val syncedViaLan: Boolean
    )

    const val NO_INTERNET_NO_PEER_MESSAGE =
        "Offline – Internet kaam nahi kar raha aur Local Wi-Fi par koi 2nd device nahi mila"

    fun resolveOfflineFallbackStatus(
        peersDiscovered: Int,
        peersSynced: Int,
        mergedRecords: Int,
        pendingCount: Int
    ): OfflineFallbackStatus {
        return when {
            peersSynced > 0 -> {
                val mergeSuffix = if (mergedRecords > 0) " ($mergedRecords updates)" else ""
                OfflineFallbackStatus(
                    headline = "Offline – Local Wi-Fi LAN Synced with $peersSynced Peer(s)$mergeSuffix",
                    detail = "Internet: Offline • Local LAN Peers: $peersDiscovered • Cloud Pending: $pendingCount (Download/IPKBIZPRO Safe)",
                    syncedViaLan = true
                )
            }
            peersDiscovered > 0 -> {
                OfflineFallbackStatus(
                    headline = "Offline – Local Wi-Fi LAN Peer Checked ($peersDiscovered Found)",
                    detail = "Internet: Offline • Local LAN Peers: $peersDiscovered • Pending: $pendingCount (Download/IPKBIZPRO Safe)",
                    syncedViaLan = true
                )
            }
            else -> {
                OfflineFallbackStatus(
                    headline = NO_INTERNET_NO_PEER_MESSAGE,
                    detail = "Internet: Offline • Local LAN Peers: 0 • Pending Local Records: $pendingCount (Download/IPKBIZPRO Backup Safe)",
                    syncedViaLan = false
                )
            }
        }
    }
}


