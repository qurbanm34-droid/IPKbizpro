package com.example

import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.SyncConflictResolutionPolicy
import com.example.data.entity.SyncStatus
import com.example.util.AppUpgradeSanitizerLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class UpgradePreservationAndLinkedSyncTest {

    @Test
    fun upgradeSanitizerDetectsUpgradeAndPreservesPersistentData() {
        val upgrade = AppUpgradeSanitizerLogic.evaluateUpgrade(previousVersionCode = 5, currentVersionCode = 6)
        assertTrue(upgrade.isUpgrade)
        assertTrue(upgrade.shouldClearStaleCaches)
        assertTrue(upgrade.preservePersistentState)

        val sameVersion = AppUpgradeSanitizerLogic.evaluateUpgrade(previousVersionCode = 6, currentVersionCode = 6)
        assertFalse(sameVersion.isUpgrade)
        assertFalse(sameVersion.shouldClearStaleCaches)
        assertTrue(sameVersion.preservePersistentState)

        val firstTracked = AppUpgradeSanitizerLogic.evaluateUpgrade(previousVersionCode = 0, currentVersionCode = 6)
        assertFalse(firstTracked.isUpgrade)
        assertTrue(firstTracked.shouldClearStaleCaches)
        assertTrue(firstTracked.preservePersistentState)
    }

    @Test
    fun newerLocalRecordNeverOverwrittenByOlderCloudOrBackupRecord() {
        // Case A: Even already-SYNCED local record with newer updatedAt must win over stale cloud/backup snapshot
        assertTrue(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.SYNCED,
                localUpdatedAt = 2000L,
                localRevision = 1,
                incomingUpdatedAt = 1500L,
                incomingRevision = 4
            )
        )

        // Case B: Equal timestamp with strictly higher local revision wins
        assertTrue(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.SYNCED,
                localUpdatedAt = 2000L,
                localRevision = 3,
                incomingUpdatedAt = 2000L,
                incomingRevision = 2
            )
        )

        // Case C: Pending local mutation at equal timestamp & revision wins
        assertTrue(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.PENDING,
                localUpdatedAt = 2000L,
                localRevision = 2,
                incomingUpdatedAt = 2000L,
                incomingRevision = 2
            )
        )

        // Case D: Newer incoming cloud record wins when local was already synced at an older version
        assertFalse(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.SYNCED,
                localUpdatedAt = 1500L,
                localRevision = 2,
                incomingUpdatedAt = 2000L,
                incomingRevision = 2
            )
        )

        // Case E: Untouched secondary placeholder business is seamlessly replaced on initial link
        assertFalse(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.PENDING,
                localUpdatedAt = 5000L,
                localRevision = 1,
                incomingUpdatedAt = 1000L,
                incomingRevision = 1,
                isUntouchedPlaceholder = true
            )
        )
    }

    @Test
    fun syncErrorClassifierDistinguishesOfflineMembershipAndReadOnlyStates() {
        val ioErr = IOException("Unable to resolve host firestore.googleapis.com")
        assertTrue(CloudSyncErrorClassifier.isRetryableException(ioErr))
        val offlineClassified = CloudSyncErrorClassifier.classify(ioErr)
        assertTrue(offlineClassified.isOfflineOrTransient)
        assertFalse(offlineClassified.isMembershipMissing)
        assertTrue(offlineClassified.userFriendlyMessage.isNotBlank())

        val permErrMissingMember = IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")
        val memberClassified = CloudSyncErrorClassifier.classify(
            t = permErrMissingMember,
            isMemberInWorkspace = false,
            isReadOnly = false
        )
        assertFalse(memberClassified.isOfflineOrTransient)
        assertTrue(memberClassified.isMembershipMissing)
        assertTrue(memberClassified.userFriendlyMessage.contains("QR"))

        val readOnlyClassified = CloudSyncErrorClassifier.classify(
            t = permErrMissingMember,
            isMemberInWorkspace = true,
            isReadOnly = true
        )
        assertFalse(readOnlyClassified.isMembershipMissing)
        assertTrue(readOnlyClassified.userFriendlyMessage.contains("Read-Only"))

        val capClassified = CloudSyncErrorClassifier.classify(
            IllegalStateException("Backup JSON exceeds 900KB snapshot cap")
        )
        assertFalse(capClassified.isOfflineOrTransient)
        assertEquals(
            "بیک اپ سنیپ شاٹ حد سے بڑا ہے، مگر تمام ریکارڈز کلاؤڈ ٹیبلز اور فون فولڈر میں محفوظ ہیں۔",
            capClassified.userFriendlyMessage
        )
    }
}
