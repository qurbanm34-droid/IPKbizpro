package com.example

import com.example.data.cloud.AutoConflictResolver
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.ConflictResolutionOutcome
import com.example.data.cloud.truncateUtf8
import com.example.util.LanAutoSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoConflictAndRetrySyncTest {

    @Test
    fun identicalCoreFieldsAutoMergeWithoutManualBlocking() {
        val eval = AutoConflictResolver.evaluate(
            coreFieldsMatch = true,
            localUpdatedAt = 5000L,
            cloudUpdatedAt = 5000L,
            localRevision = 1,
            cloudRevision = 3,
            isLocalPrimaryAdmin = false,
            isCloudFromMainAdmin = true,
            isCriticalFinancialDivergence = false
        )
        assertEquals(ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL, eval.outcome)
    }

    @Test
    fun clearTimestampWinnerResolvesDeterministically() {
        val localNewer = AutoConflictResolver.evaluate(
            coreFieldsMatch = false,
            localUpdatedAt = 10_000L,
            cloudUpdatedAt = 6_000L,
            localRevision = 2,
            cloudRevision = 3,
            isLocalPrimaryAdmin = false,
            isCloudFromMainAdmin = true,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.AUTO_USE_LOCAL, localNewer.outcome)

        val cloudNewer = AutoConflictResolver.evaluate(
            coreFieldsMatch = false,
            localUpdatedAt = 6_000L,
            cloudUpdatedAt = 10_000L,
            localRevision = 5,
            cloudRevision = 2,
            isLocalPrimaryAdmin = true,
            isCloudFromMainAdmin = false,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.AUTO_USE_CLOUD, cloudNewer.outcome)
    }

    @Test
    fun simultaneousEditUsesMainDeviceAuthorityAndOnlyBlocksTrueCriticalTie() {
        val mainWins = AutoConflictResolver.evaluate(
            coreFieldsMatch = false,
            localUpdatedAt = 10_500L,
            cloudUpdatedAt = 10_000L,
            localRevision = 2,
            cloudRevision = 2,
            isLocalPrimaryAdmin = true,
            isCloudFromMainAdmin = false,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.AUTO_USE_LOCAL, mainWins.outcome)

        val cloudMainWins = AutoConflictResolver.evaluate(
            coreFieldsMatch = false,
            localUpdatedAt = 10_500L,
            cloudUpdatedAt = 10_000L,
            localRevision = 2,
            cloudRevision = 2,
            isLocalPrimaryAdmin = false,
            isCloudFromMainAdmin = true,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.AUTO_USE_CLOUD, cloudMainWins.outcome)

        val trueCriticalTie = AutoConflictResolver.evaluate(
            coreFieldsMatch = false,
            localUpdatedAt = 10_000L,
            cloudUpdatedAt = 10_000L,
            localRevision = 2,
            cloudRevision = 2,
            isLocalPrimaryAdmin = false,
            isCloudFromMainAdmin = false,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW, trueCriticalTie.outcome)
    }

    @Test
    fun autoSyncPolicyBackoffAndWorkDetectionCoverFailedAndVaultErrors() {
        assertEquals(10, AutoSyncPolicy.backoffDelaySeconds(0))
        assertEquals(5, AutoSyncPolicy.backoffDelaySeconds(1))
        assertEquals(10, AutoSyncPolicy.backoffDelaySeconds(2))
        assertEquals(20, AutoSyncPolicy.backoffDelaySeconds(3))
        assertEquals(30, AutoSyncPolicy.backoffDelaySeconds(4))
        assertEquals(60, AutoSyncPolicy.backoffDelaySeconds(5))
        assertEquals(60, AutoSyncPolicy.backoffDelaySeconds(9))

        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                failedFirestoreCount = 2
            )
        )
        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasVaultSyncError = true
            )
        )
        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasCloudSyncError = true
            )
        )
        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = false,
                pendingFirestoreCount = 5,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                failedFirestoreCount = 3,
                hasVaultSyncError = true
            )
        )
    }

    @Test
    fun truncateUtf8RespectsByteLimitsForUrduText() {
        val urdu = "محمد اقبال ٹریڈرز اینڈ جنرل مرچنٹس ".repeat(15)
        val truncated = truncateUtf8(urdu, 120)
        assertTrue(truncated.toByteArray(Charsets.UTF_8).size <= 120)
        assertTrue(truncated.isNotEmpty())
        assertEquals("abc", truncateUtf8("abc", 10))
        assertEquals("", truncateUtf8("abc", 0))
    }

    @Test
    fun lanPortAndOversizedSnapshotMessageStayConsistent() {
        assertEquals(43251, LanAutoSyncManager.DEFAULT_LAN_PORT)
        val err = CloudSyncErrorClassifier.classify(IllegalStateException("Backup JSON exceeds 940KB"))
        assertFalse(err.isOfflineOrTransient)
        assertTrue(err.userFriendlyMessage.isNotBlank())
    }

    @Test
    fun offlineFallbackStatusReturnsExactMessageWhenNoInternetAndNoLanPeers() {
        val stepC = AutoSyncPolicy.resolveOfflineFallbackStatus(
            peersDiscovered = 0,
            peersSynced = 0,
            mergedRecords = 0,
            pendingCount = 7
        )
        assertEquals(AutoSyncPolicy.NO_INTERNET_NO_PEER_MESSAGE, stepC.headline)
        assertFalse(stepC.syncedViaLan)
        assertTrue(stepC.detail.contains("7"))
        assertTrue(stepC.detail.contains("Download/IPKBIZPRO"))
    }

    @Test
    fun offlineFallbackStatusReportsLanSyncWhenLocalPeerSyncedOrDiscovered() {
        val synced = AutoSyncPolicy.resolveOfflineFallbackStatus(
            peersDiscovered = 2,
            peersSynced = 2,
            mergedRecords = 5,
            pendingCount = 3
        )
        assertTrue(synced.syncedViaLan)
        assertTrue(synced.headline.contains("2 Peer(s)"))
        assertTrue(synced.headline.contains("5 updates"))
        assertTrue(synced.detail.contains("Download/IPKBIZPRO"))

        val discoveredOnly = AutoSyncPolicy.resolveOfflineFallbackStatus(
            peersDiscovered = 1,
            peersSynced = 0,
            mergedRecords = 0,
            pendingCount = 1
        )
        assertTrue(discoveredOnly.syncedViaLan)
        assertTrue(discoveredOnly.headline.contains("1 Found"))
    }

    @Test
    fun lanAutoSyncDisabledAndGoogleAuth403DiagnosticsAreClear() {
        assertFalse(LanAutoSyncManager.IS_LAN_AUTO_SYNC_ENABLED)
        val uiState = com.example.util.LanSyncUiState()
        assertFalse(uiState.isRunning)
        assertEquals(0, uiState.discoveredPeersCount)
        assertEquals("Cloud & Local Storage Sync Active", uiState.statusMessage)

        val diag = com.example.util.GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("Error 403: access_denied - app is in testing mode")
        )
        assertEquals(com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, diag.kind)
        assertTrue(diag.userMessage.isNotBlank())
    }

    @Test
    fun googleAuthHelperClassifiesPlatformCooldownAndApiErrorCodesCleanly() {
        assertTrue(
            com.example.util.GoogleAuthHelper.isPlatformOrCooldownCancellation(
                IllegalStateException("Caller has been temporarily blocked due to too many canceled sign-in prompts")
            )
        )
        assertTrue(
            com.example.util.GoogleAuthHelper.isPlatformOrCooldownCancellation(
                IllegalStateException("No credentials available on this device")
            )
        )
        assertFalse(
            com.example.util.GoogleAuthHelper.isPlatformOrCooldownCancellation(
                IllegalStateException("User clicked back")
            )
        )

        val devErr = com.example.util.GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("DEVELOPER_ERROR (status code: 10)")
        )
        assertEquals(com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, devErr.kind)

        val status12500 = com.example.util.GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("Google Sign-In failed (status code: 12500)")
        )
        assertEquals(com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, status12500.kind)

        val net7 = com.example.util.GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("Network error during Google Sign-In (status code: 7)")
        )
        assertEquals(com.example.util.GoogleAuthErrorKind.NETWORK_UNAVAILABLE, net7.kind)

        val cancelled12501 = com.example.util.GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("status 12501")
        )
        assertEquals(com.example.util.GoogleAuthErrorKind.CANCELLED, cancelled12501.kind)
    }
}

