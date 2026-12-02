package com.example

import com.example.util.AccountLookupValidator
import com.example.util.BackupSummaryFormatter
import com.example.util.GoogleAuthErrorKind
import com.example.util.GoogleAuthHelper
import com.example.util.InviteExpiryHelper
import com.example.util.LanAutoSyncManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite for v1.6.0 (versionCode 16) production updates:
 * - BackupSummaryFormatter byte sizing (0 B, B, KB, MB), storage locations, latest timestamp
 * - AccountLookupValidator email & Pakistani phone normalization + duplicate detection
 * - InviteExpiryHelper 5-minute TTL (300,000 ms), expiration check, countdown formatting
 * - GoogleAuthHelper diagnostics for OAuth Testing Mode / verification blocks & disabled providers
 * - Verification that legacy Local LAN Auto-Sync remains disabled
 */
class MasterV159VerificationTest {

    @Test
    fun backupSummaryFormatter_formatsBytesKilobytesAndMegabytes() {
        assertEquals("0 KB", BackupSummaryFormatter.formatSizeBytes(0L))
        assertEquals("0 KB", BackupSummaryFormatter.formatSizeBytes(-10L))
        assertEquals("512 B", BackupSummaryFormatter.formatSizeBytes(512L))
        assertEquals("1.0 KB", BackupSummaryFormatter.formatSizeBytes(1024L))
        assertEquals("15.5 KB", BackupSummaryFormatter.formatSizeBytes((15.5 * 1024).toLong()))
        assertEquals("1.50 MB", BackupSummaryFormatter.formatSizeBytes((1.5 * 1024 * 1024).toLong()))
    }

    @Test
    fun backupSummaryFormatter_resolvesStorageLocationsAndLatestTimestamp() {
        val fullLocations = BackupSummaryFormatter.resolveStorageLocations(
            hasCloudVault = true,
            hasGoogleDrive = true,
            hasPublicDownloadsBackup = true
        )
        assertTrue(fullLocations.contains("Cloud Vault"))
        assertTrue(fullLocations.contains("Google Drive"))
        assertTrue(fullLocations.contains("Download/IPKBIZPRO"))

        val offlineOnly = BackupSummaryFormatter.resolveStorageLocations(
            hasCloudVault = false,
            hasGoogleDrive = false,
            hasPublicDownloadsBackup = false
        )
        assertEquals("App Local Backup", offlineOnly)

        val latest = BackupSummaryFormatter.latestBackupTimestamp(1000L, 5000L, 2500L, 0L)
        assertEquals(5000L, latest)
        assertEquals(0L, BackupSummaryFormatter.latestBackupTimestamp(-5L, 0L))
    }

    @Test
    fun accountLookupValidator_detectsDuplicateEmailAndPhoneAcrossFormats() {
        assertTrue(AccountLookupValidator.isValidEmailFormat("Owner@Business.com"))
        assertFalse(AccountLookupValidator.isValidEmailFormat("invalid-email"))
        assertFalse(AccountLookupValidator.isValidEmailFormat("bad email@test.com"))

        assertEquals("3001234567", AccountLookupValidator.normalizePhoneKey("0300-1234567"))
        assertEquals("3001234567", AccountLookupValidator.normalizePhoneKey("+92 300 1234567"))

        assertTrue(
            AccountLookupValidator.matchesLocalAccount(
                inputEmail = "  USER@Gmail.com ",
                inputPhone = "",
                existingEmail = "user@gmail.com",
                existingPhone = "03009999999"
            )
        )
        assertTrue(
            AccountLookupValidator.matchesLocalAccount(
                inputEmail = "new@gmail.com",
                inputPhone = "+92 300 1234567",
                existingEmail = "old@gmail.com",
                existingPhone = "03001234567"
            )
        )
        assertFalse(
            AccountLookupValidator.matchesLocalAccount(
                inputEmail = "fresh@gmail.com",
                inputPhone = "03111111111",
                existingEmail = "existing@gmail.com",
                existingPhone = "03001234567"
            )
        )
    }

    @Test
    fun inviteExpiryHelper_enforcesFiveMinuteTtlAndCountdown() {
        assertEquals(300_000L, InviteExpiryHelper.ONLINE_INVITE_TTL_MS)
        val start = 1_700_000_000_000L
        val exp = InviteExpiryHelper.computeExpiresAtMillis(start)
        assertEquals(start + 300_000L, exp)

        assertFalse(InviteExpiryHelper.isInviteExpired(exp, start + 299_000L))
        assertTrue(InviteExpiryHelper.isInviteExpired(exp, start + 300_000L))
        assertTrue(InviteExpiryHelper.isInviteExpired(exp, start + 400_000L))

        assertEquals("4:59", InviteExpiryHelper.remainingMinutesSecondsLabel(exp, start + 1000L))
        assertEquals("0:05", InviteExpiryHelper.remainingMinutesSecondsLabel(exp, exp - 5000L))
        assertEquals("Expired", InviteExpiryHelper.remainingMinutesSecondsLabel(exp, exp))
    }

    @Test
    fun googleAuthHelper_classifiesVerificationBlockAndDisabledEmailProvider() {
        val verificationDiag = GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("Access blocked: app has not completed the Google verification process. only accessed by developer-approved testers.")
        )
        assertEquals(GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, verificationDiag.kind)
        assertTrue(verificationDiag.userMessage.contains("PUBLISH APP"))

        val providerDiag = GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("ERROR_OPERATION_NOT_ALLOWED: The given sign-in provider is disabled")
        )
        assertEquals(GoogleAuthErrorKind.OTHER, providerDiag.kind)
        assertTrue(providerDiag.userMessage.contains("Email/Password"))
    }

    @Test
    fun lanAutoSync_remainsDisabledForStability() {
        assertFalse(LanAutoSyncManager.IS_LAN_AUTO_SYNC_ENABLED)
    }
}
