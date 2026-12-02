package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.LinkedDeviceInfo
import com.example.data.ai.FirebaseAiBusinessService
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.ConnectivityStatus
import com.example.data.cloud.DriveAuthExpiredException
import com.example.data.cloud.DriveTokenResult
import com.example.data.cloud.FirestoreInviteRestHelper
import com.example.data.cloud.GoogleDriveSyncManager
import com.example.util.ErpConfigManager
import com.example.util.GoogleAuthErrorKind
import com.example.util.GoogleAuthHelper
import com.example.util.LanAutoSyncManager
import com.example.util.LanSyncUiState
import com.example.util.OfflineSmsPairingCodec
import com.example.util.OfflineVerificationOutcome
import com.example.util.PdfLedgerImportHelper
import com.example.util.QrCodeGenerator
import com.example.util.WifiPairingManager
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ProductionUpdateVerificationTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DeviceRegistrationManager.clearRegistration(context)
        context.getSharedPreferences("ipkbizpro_offline_pairing_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
        context.getSharedPreferences("israr_erp_config_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun qrCodeGeneratorSupportsLargeMultiBlockLanPayloadsUpTo367Bytes() {
        val invite = WifiPairingManager.MainLanInvite(
            ip = "192.168.100.42",
            port = 43251,
            pin = "739204",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            workspaceId = "ws_al_noor_traders_lahore_0123456789",
            businessName = "Al Noor Wholesale Traders",
            ownerName = "Israr Khan",
            ownerPhone = "+923001234567",
            cloudInviteToken = "tok_9f8e7d6c5b4a3210fedcba98",
            businessSyncId = "biz_sync_9876543210abcdef",
            senderDeviceId = "dev_primary_abcdef123456"
        )
        val payload = WifiPairingManager.buildMainBarcodePayload(invite)
        assertTrue(payload.length in 140..367)

        val bitmap = QrCodeGenerator.generateQrBitmap(payload, sizePx = 560)
        assertNotNull("Expected V1..V12 QR bitmap to render cleanly for large LAN invite payload", bitmap)
        assertEquals(bitmap!!.width, bitmap.height)
        assertTrue(bitmap.width in 300..560)

        // Boundary 360-byte payload (Version 12 ECC-L)
        val longPayload = "IPKLAN|192.168.1.10:43251|482910|RW|" + "A".repeat(300)
        val largeBitmap = QrCodeGenerator.generateQrBitmap(longPayload, sizePx = 420)
        assertNotNull(largeBitmap)
        assertEquals(largeBitmap!!.width, largeBitmap.height)

        // Exceeding V12 ECC-L byte capacity returns null gracefully without throwing
        val tooLongBitmap = QrCodeGenerator.generateQrBitmap("X".repeat(420), sizePx = 420)
        assertNull(tooLongBitmap)
    }

    @Test
    fun primaryAdminCannotSelfOverwriteIntoSecondaryDeviceOfOwnWorkspace() {
        val admin = DeviceRegistrationManager.registerPrimaryDevice(
            context = context,
            phone = "03001234567",
            ownerName = "Israr Owner",
            businessName = "IPK Store",
            workspaceId = "ws_own_999"
        )
        assertTrue(admin.isPrimaryAdmin)

        val attemptedSelfLink = DeviceRegistrationManager.registerSecondaryDevice(
            context = context,
            phone = "03001234567",
            deviceName = "Counter 2",
            ownerName = "Israr Owner",
            businessName = "IPK Store",
            workspaceId = "ws_own_999"
        )
        assertTrue(attemptedSelfLink.isPrimaryAdmin)
        assertEquals("ws_own_999", attemptedSelfLink.workspaceId)
    }

    @Test
    fun wifiPairingManagerPreservesSenderDeviceIdAcrossMainAndNewDevicePayloads() {
        val mainInvite = WifiPairingManager.MainLanInvite(
            ip = "192.168.43.1",
            port = 43251,
            pin = "514920",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY,
            workspaceId = "ws_test_1",
            businessName = "Test Biz",
            ownerName = "Admin",
            ownerPhone = "03001112233",
            cloudInviteToken = "tok_abc123",
            businessSyncId = "biz_sync_1",
            senderDeviceId = "dev_primary_owner_99"
        )
        val mainRaw = WifiPairingManager.buildMainBarcodePayload(mainInvite)
        val parsedMain = WifiPairingManager.parseMainBarcodePayload(mainRaw)
        assertNotNull(parsedMain)
        assertEquals("dev_primary_owner_99", parsedMain!!.senderDeviceId)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_ONLY, parsedMain.permissionMode)

        val newDevRaw = WifiPairingManager.buildNewDeviceBarcodePayload(
            ip = "192.168.43.25",
            port = 51234,
            pin = "883412",
            deviceName = "Counter 2",
            senderDeviceId = "dev_counter_second_22"
        )
        val parsedNewDev = WifiPairingManager.parseNewDeviceBarcodePayload(newDevRaw)
        assertNotNull(parsedNewDev)
        assertEquals("dev_counter_second_22", parsedNewDev!!.senderDeviceId)
        assertEquals("Counter 2", parsedNewDev.deviceName)
    }

    @Test
    fun offlinePairingBlocksBackdoorPersistsRequestCodeGuardsReplayAndEnforcesCooldown() {
        val phone = "03001234567"
        val now = 1_770_000_000_000L

        val firstState = OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(
            context = context,
            mainPhone = phone,
            deviceName = "Counter 2",
            nowMillis = now
        )
        // Calling again within TTL returns exact same persisted code (does not regenerate)
        val secondState = OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(
            context = context,
            mainPhone = "+923001234567",
            deviceName = "Counter 2",
            nowMillis = now + 10_000L
        )
        assertEquals(firstState.requestCode, secondState.requestCode)

        // Legacy backdoor "684291" and request-code reuse are strictly rejected
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp(phone, firstState.requestCode, "684291").isValid)
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp(phone, firstState.requestCode, firstState.requestCode).isValid)
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp(phone, firstState.requestCode, "ABCDEF").isValid)

        // Explicit rotation replaces the code and marks the old one consumed
        val rotated = OfflineSmsPairingCodec.rotateRequestCode(
            context = context,
            mainPhone = phone,
            deviceName = "Counter 2",
            nowMillis = now + 20_000L
        )
        assertNotEquals(firstState.requestCode, rotated.requestCode)
        assertEquals(
            OfflineVerificationOutcome.AlreadyUsed,
            OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
                context = context,
                mainPhone = phone,
                requestCode = firstState.requestCode,
                enteredOtp = OfflineSmsPairingCodec.deriveOfflineApprovalOtp(phone, firstState.requestCode),
                nowMillis = now + 21_000L
            )
        )

        // 5 consecutive invalid attempts trigger 60s cooldown
        for (attempt in 1..4) {
            val res = OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
                context = context,
                mainPhone = phone,
                requestCode = rotated.requestCode,
                enteredOtp = "00000$attempt",
                nowMillis = now + 30_000L + attempt
            )
            assertEquals(OfflineVerificationOutcome.Invalid(5 - attempt), res)
        }
        val fifth = OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
            context = context,
            mainPhone = phone,
            requestCode = rotated.requestCode,
            enteredOtp = "000005",
            nowMillis = now + 30_010L
        )
        assertEquals(OfflineVerificationOutcome.Cooldown(60), fifth)

        // After cooldown expires, valid approval succeeds ONCE and replay is blocked
        val validOtp = OfflineSmsPairingCodec.deriveOfflineApprovalOtp(
            mainPhone = phone,
            requestCode = rotated.requestCode,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY
        )
        val afterCooldown = now + 30_010L + 61_000L
        val success = OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
            context = context,
            mainPhone = phone,
            requestCode = rotated.requestCode,
            enteredOtp = validOtp,
            nowMillis = afterCooldown
        )
        assertEquals(OfflineVerificationOutcome.Success(DeviceAuthInfo.PERMISSION_READ_ONLY), success)

        val replay = OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
            context = context,
            mainPhone = phone,
            requestCode = rotated.requestCode,
            enteredOtp = validOtp,
            nowMillis = afterCooldown + 1_000L
        )
        assertEquals(OfflineVerificationOutcome.AlreadyUsed, replay)
    }

    @Test
    fun nonRetryableSyncErrorsPreventInfiniteRetryLoopsAndClassifyOAuthTestingMode() {
        assertTrue(CloudSyncErrorClassifier.isNonRetryableErrorMessage("403 access_denied: OAuth app in testing mode"))
        assertTrue(CloudSyncErrorClassifier.isNonRetryableErrorMessage("Self-pairing blocked"))
        assertTrue(CloudSyncErrorClassifier.isNonRetryableErrorMessage("Read-Only access cannot write"))
        assertFalse(CloudSyncErrorClassifier.isNonRetryableErrorMessage("Temporary network timeout"))

        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                failedFirestoreCount = 0,
                hasCloudSyncError = true,
                isCloudErrorRetryable = false
            )
        )
        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasVaultSyncError = true,
                isVaultErrorRetryable = false
            )
        )

        val authErr = CloudSyncErrorClassifier.classify(DriveAuthExpiredException("OAuth consent 403 access_denied"))
        assertTrue(authErr.isAuthExpiredOrRevoked)
        assertFalse(authErr.isOfflineOrTransient)

        val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException("Error 403: access_denied testing app"))
        assertEquals(GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, diag.kind)
        assertTrue(ConnectivityStatus.NO_INTERNET_ON_NETWORK.label.contains("Internet Not Working"))
    }

    @Test
    fun erpConfigAiTogglePersistsAndPdfLedgerParserPreservesExactEntryDateTime() {
        val initial = ErpConfigManager.getConfig(context)
        assertTrue(initial.aiPdfPhotoEntryEnabled)

        ErpConfigManager.saveConfig(context, initial.copy(aiPdfPhotoEntryEnabled = false))
        assertFalse(ErpConfigManager.getConfig(context).aiPdfPhotoEntryEnabled)

        val sampleJson = """
            {
              "partyName": "Bismillah Hardware Store",
              "partyType": "SUPPLIER",
              "phoneNumber": "03017778899",
              "address": "Brandreth Road Lahore",
              "openingBalance": 0,
              "entries": [
                {
                  "dateText": "14/03/2025",
                  "timeText": "04:15 PM",
                  "type": "GAVE",
                  "amount": 12500.0,
                  "note": "Cement 10 bags",
                  "billNumber": "INV-881"
                },
                {
                  "dateText": "2025-03-19",
                  "timeText": "09:30",
                  "type": "RECEIVED",
                  "amount": 5000.0,
                  "note": "Cash paid",
                  "billNumber": ""
                }
              ]
            }
        """.trimIndent()

        val parsed = FirebaseAiBusinessService.parseAiPdfPartyLedgerJson(sampleJson)
        assertEquals("Bismillah Hardware Store", parsed.partyName)
        assertEquals("SUPPLIER", parsed.partyType)
        assertEquals(2, parsed.entries.size)

        val e1 = parsed.entries[0]
        assertEquals("GAVE", e1.type)
        assertEquals(12500.0, e1.amount, 0.01)
        val cal1 = Calendar.getInstance().apply { timeInMillis = e1.timestampMillis }
        assertEquals(2025, cal1.get(Calendar.YEAR))
        assertEquals(Calendar.MARCH, cal1.get(Calendar.MONTH))
        assertEquals(14, cal1.get(Calendar.DAY_OF_MONTH))
        assertEquals(16, cal1.get(Calendar.HOUR_OF_DAY))
        assertEquals(15, cal1.get(Calendar.MINUTE))

        val e2 = parsed.entries[1]
        assertEquals("RECEIVED", e2.type)
        assertEquals("19/03/2025", PdfLedgerImportHelper.formatDate(e2.timestampMillis))
        assertEquals("09:30 AM", PdfLedgerImportHelper.formatTime(e2.timestampMillis))
    }

    @Test
    fun devicePermissionDelegationGatesPermanentDeleteAndTracksOfflineVerification() {
        val secondaryRw = DeviceRegistrationManager.registerSecondaryDevice(
            context = context,
            phone = "03001234567",
            deviceName = "Counter 2",
            ownerName = "Main Owner",
            businessName = "IPK Store",
            workspaceId = "ws_perm_1",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            pendingCloudVerification = false
        )
        assertFalse(secondaryRw.canPermanentDeleteItems)

        DeviceRegistrationManager.updateCurrentDeviceRestorePermission(context, true)
        DeviceRegistrationManager.updateCurrentDevicePermanentDeletePermission(context, true)
        DeviceRegistrationManager.setPendingCloudVerification(context, true)
        val granted = DeviceRegistrationManager.getAuthInfo(context)
        assertTrue(granted.canRecoverDeleted)
        assertTrue(granted.canPermanentDeleteItems)
        assertTrue(granted.pendingCloudVerification)

        // Switching to Read-Only must automatically revoke permanent-delete & restore permissions
        DeviceRegistrationManager.updateCurrentDevicePermission(context, DeviceAuthInfo.PERMISSION_READ_ONLY)
        val downgraded = DeviceRegistrationManager.getAuthInfo(context)
        assertFalse(downgraded.canPermanentDeleteItems)
        assertFalse(downgraded.canRecoverDeleted)
    }

    @Test
    fun firestoreInviteRestHelperParsesMultiUseAndSingleUseInviteDocumentsCleanly() {
        val multiUseFields = JSONObject(
            """
            {
              "workspaceId": {"stringValue": "ws_abc123456"},
              "adminUid": {"stringValue": "uid_admin_01"},
              "businessName": {"stringValue": "Al Madina Traders"},
              "businessSyncId": {"stringValue": "biz_main_99"},
              "grantedPermission": {"stringValue": "READ_WRITE"},
              "mode": {"stringValue": "OTP"},
              "used": {"booleanValue": false},
              "maxUses": {"integerValue": "50"},
              "useCount": {"integerValue": "3"},
              "expiresAtMillis": {"integerValue": "1890000000000"}
            }
            """.trimIndent()
        )
        val parsedMulti = FirestoreInviteRestHelper.parseQrInviteFields(multiUseFields)
        assertEquals("ws_abc123456", parsedMulti.workspaceId)
        assertEquals("uid_admin_01", parsedMulti.adminUid)
        assertEquals("Al Madina Traders", parsedMulti.businessName)
        assertEquals("biz_main_99", parsedMulti.businessSyncId)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_WRITE, parsedMulti.grantedPermission)
        assertEquals("OTP", parsedMulti.mode)
        assertFalse(parsedMulti.used)
        assertTrue(parsedMulti.hasMultiUse)
        assertEquals(50, parsedMulti.maxUses)
        assertEquals(3, parsedMulti.useCount)
        assertEquals(1890000000000L, parsedMulti.expiresAtMillis)

        val singleUseFields = JSONObject(
            """
            {
              "workspaceId": {"stringValue": "ws_legacy"},
              "adminUid": {"stringValue": "uid_owner"},
              "businessName": {"stringValue": ""},
              "grantedPermission": {"stringValue": "READ_ONLY"},
              "mode": {"stringValue": "QR"},
              "used": {"booleanValue": true},
              "expiresAtMillis": {"integerValue": "1780000000000"}
            }
            """.trimIndent()
        )
        val parsedSingle = FirestoreInviteRestHelper.parseQrInviteFields(singleUseFields)
        assertEquals("ws_legacy", parsedSingle.workspaceId)
        assertEquals("Business", parsedSingle.businessName)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_ONLY, parsedSingle.grantedPermission)
        assertTrue(parsedSingle.used)
        assertFalse(parsedSingle.hasMultiUse)
        assertEquals(1, parsedSingle.maxUses)
        assertEquals(0, parsedSingle.useCount)

        val permErr = CloudSyncErrorClassifier.classify(
            IllegalStateException("PERMISSION_DENIED: Missing or insufficient permissions")
        )
        assertFalse(permErr.isOfflineOrTransient)
        val timeoutErr = CloudSyncErrorClassifier.classify(
            java.net.SocketTimeoutException("Network request timed out after 5500ms")
        )
        assertTrue(timeoutErr.isOfflineOrTransient)
    }

    @Test
    fun driveTokenExceptionClassificationHandlesOAuth403AndConsentCancellationGracefully() {
        val driveMgr = GoogleDriveSyncManager()

        val testing403 = driveMgr.classifyDriveTokenException(
            IllegalStateException("Error 403: access_denied - app is in testing mode")
        )
        assertFalse(testing403.isAuthExpired)
        assertTrue(testing403.message.contains("403") || testing403.message.contains("Testing Mode"))

        val expired401 = driveMgr.classifyDriveTokenException(
            IllegalStateException("401 invalid_grant token revoked")
        )
        assertTrue(expired401.isAuthExpired)

        val cancelled = driveMgr.extractTokenFromActivityResult(context, null)
        assertTrue(cancelled is DriveTokenResult.Error)
        val cancelledErr = cancelled as DriveTokenResult.Error
        assertFalse(cancelledErr.isAuthExpired)
        assertTrue(cancelledErr.message.contains("cancelled", ignoreCase = true))
    }

    @Test
    fun pairingRequestPreservesRequesterDeviceIdAndCleanupRemovesDuplicateSelfEntries() {
        val admin = DeviceRegistrationManager.registerPrimaryDevice(
            context = context,
            phone = "03001234567",
            ownerName = "Owner",
            businessName = "IPK Biz",
            workspaceId = "ws_cleanup_1"
        )

        val pending = DeviceRegistrationManager.createPairingRequest(
            context = context,
            requestingDeviceName = "Counter Phone",
            phone = "03009998877"
        )
        val reloaded = DeviceRegistrationManager.getPendingPairingRequest(context)
        assertNotNull(reloaded)
        assertEquals(admin.deviceId, pending.requesterDeviceId)
        assertEquals(admin.deviceId, reloaded!!.requesterDeviceId)

        // Inject duplicate self entry alongside a real secondary counter device
        DeviceRegistrationManager.addLinkedDevice(
            context,
            LinkedDeviceInfo(
                deviceId = admin.deviceId,
                deviceName = "Owner Phone",
                deviceRole = "Main Admin",
                phoneNumber = "03001234567",
                linkedAt = 1000L,
                lastActive = 1000L,
                isCurrentDevice = true
            )
        )
        DeviceRegistrationManager.addLinkedDevice(
            context,
            LinkedDeviceInfo(
                deviceId = "dev_counter_valid_01",
                deviceName = "Counter 2",
                deviceRole = "Cashier",
                phoneNumber = "03007776655",
                linkedAt = 2000L,
                lastActive = 2000L,
                isCurrentDevice = false
            )
        )

        val cleaned = DeviceRegistrationManager.cleanupDuplicateSelfDevices(context)
        assertEquals(1, cleaned.count { it.deviceId == admin.deviceId })
        assertTrue(cleaned.any { it.deviceId == "dev_counter_valid_01" })
    }

    @Test
    fun localLanAutoSyncIsDisabledAndAuthDiagnosticsExplain403ConfigCleanly() {
        assertFalse(LanAutoSyncManager.IS_LAN_AUTO_SYNC_ENABLED)
        val defaultState = LanSyncUiState()
        assertFalse(defaultState.isRunning)
        assertEquals(0, defaultState.discoveredPeersCount)
        assertEquals("Cloud & Local Storage Sync Active", defaultState.statusMessage)

        val diag403 = GoogleAuthHelper.diagnoseAuthError(
            IllegalStateException("Error 403: access_denied - app is in testing mode")
        )
        assertEquals(GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK, diag403.kind)
        assertTrue(diag403.userMessage.isNotBlank())
    }
}
