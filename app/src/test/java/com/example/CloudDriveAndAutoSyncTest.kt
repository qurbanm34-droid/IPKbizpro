package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.BackupContent
import com.example.data.BackupManager
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.cloud.AppUpdateEvaluator
import com.example.data.cloud.AppUpdateManager
import com.example.data.cloud.AppUpdatePolicy
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.GoogleDriveSyncManager
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.ProductItem
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CloudDriveAndAutoSyncTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DeviceRegistrationManager.clearRegistration(context)
        AppUpdateManager.clearForTesting(context)
        context.getSharedPreferences("israr_device_auth_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test
    fun `device registration persists gmail roles and resets stale drive state on gmail change`() {
        // 1. Register Main Admin with original master Gmail
        val adminAuth = DeviceRegistrationManager.registerPrimaryDevice(
            context = context,
            phone = "03001112233",
            ownerName = "Israr Ahmed",
            businessName = "Israr Traders",
            workspaceId = "ws_master_001",
            ownerUid = "uid_admin",
            registeredGmail = "master.owner@gmail.com"
        )
        assertTrue(adminAuth.isPrimaryAdmin)
        assertEquals("master.owner@gmail.com", adminAuth.registeredGmail)
        assertEquals("master.owner@gmail.com", adminAuth.originalAdminGmail)
        assertEquals("Original Master Gmail (Full Data + Restore)", adminAuth.driveRoleDescription)
        assertEquals(
            "Israr_Business_Master_Backup_ws_master_001.json",
            GoogleDriveSyncManager.resolveBackupFileName(adminAuth)
        )

        // Persist Drive file state for first Gmail
        DeviceRegistrationManager.setDriveAuthorized(context, true)
        DeviceRegistrationManager.setDriveFileId(context, "drive_file_123")
        DeviceRegistrationManager.setLastDriveUploadedHash(context, "hash_abc")
        assertEquals("drive_file_123", DeviceRegistrationManager.getDriveFileId(context))
        assertEquals("hash_abc", DeviceRegistrationManager.getLastDriveUploadedHash(context))

        // Switching Gmail must reset cached Drive file ID, hash & auth flag cleanly
        DeviceRegistrationManager.setRegisteredGmail(context, "new.owner@gmail.com")
        val updatedAdmin = DeviceRegistrationManager.getAuthInfo(context)
        assertEquals("new.owner@gmail.com", updatedAdmin.registeredGmail)
        assertEquals("new.owner@gmail.com", updatedAdmin.originalAdminGmail)
        assertEquals("", DeviceRegistrationManager.getDriveFileId(context))
        assertEquals("", DeviceRegistrationManager.getLastDriveUploadedHash(context))
        assertFalse(DeviceRegistrationManager.isDriveAuthorized(context))

        // 2. Register Linked Device (simulated fresh 2nd phone) with separate Save-Only Gmail
        DeviceRegistrationManager.clearRegistration(context)
        val linkedAuth = DeviceRegistrationManager.registerSecondaryDevice(
            context = context,
            phone = "03001112233",
            deviceName = "Counter 2",
            ownerName = "Staff Ali",
            businessName = "Israr Traders",
            workspaceId = "ws_master_001",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            registeredGmail = "counter.staff@gmail.com",
            originalAdminGmail = "master.owner@gmail.com"
        )
        assertFalse(linkedAuth.isPrimaryAdmin)
        assertEquals("counter.staff@gmail.com", linkedAuth.registeredGmail)
        assertEquals("", linkedAuth.originalAdminGmail)
        assertEquals("Linked Device Gmail (Save-Only Copy)", linkedAuth.driveRoleDescription)
        val linkedFileName = GoogleDriveSyncManager.resolveBackupFileName(linkedAuth)
        assertTrue(linkedFileName.startsWith("Israr_Linked_SaveOnly_"))
        assertTrue(linkedFileName.endsWith(".json"))
    }

    @Test
    fun `drive sync manager executes search post patch 404 fallback and master restore`() = runBlocking {
        val recordedCalls = mutableListOf<String>()
        var simulatePatch404 = false
        var uploadedBodyCaptured = ""

        val mockClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val method = req.method
                val url = req.url.toString()
                recordedCalls.add("$method $url")

                val authHeader = req.header("Authorization")
                assertEquals("Bearer fake_token_xyz", authHeader)

                req.body?.let { body ->
                    val buffer = Buffer()
                    body.writeTo(buffer)
                    uploadedBodyCaptured = buffer.readUtf8()
                }

                val jsonMedia = "application/json; charset=utf-8".toMediaType()
                val (code, respBody) = when {
                    method == "GET" && url.contains("/files?q=") && url.contains("orderBy=modifiedTime") -> {
                        200 to """{"files":[{"id":"master_999","name":"Israr_Business_Master_Backup_ws1.json"}]}"""
                    }
                    method == "GET" && url.contains("/files?q=") -> {
                        // Empty search so POST runs next
                        200 to """{"files":[]}"""
                    }
                    method == "GET" && url.contains("/files/master_999?alt=media") -> {
                        200 to """{"app":"IPK Bizpro","version":2,"products":[]}"""
                    }
                    method == "GET" && url.contains("/files/created_file_101") -> {
                        200 to """{"id":"created_file_101","name":"Israr_Business_Master_Backup_ws1.json","size":"512"}"""
                    }
                    method == "POST" && url.contains("/upload/drive/v3/files") -> {
                        200 to """{"id":"created_file_101","name":"Israr_Business_Master_Backup_ws1.json"}"""
                    }
                    method == "PATCH" && url.contains("/upload/drive/v3/files/created_file_101") -> {
                        if (simulatePatch404) {
                            404 to """{"error":{"code":404,"message":"File not found"}}"""
                        } else {
                            200 to """{"id":"created_file_101","name":"Israr_Business_Master_Backup_ws1.json"}"""
                        }
                    }
                    else -> 500 to """{"error":"unexpected request $method $url"}"""
                }

                Response.Builder()
                    .request(req)
                    .protocol(Protocol.HTTP_1_1)
                    .code(code)
                    .message("OK")
                    .body(respBody.toResponseBody(jsonMedia))
                    .build()
            }
            .build()

        val manager = GoogleDriveSyncManager(
            httpClient = mockClient,
            driveApiBaseUrl = "https://mock.drive.local/drive/v3",
            driveUploadBaseUrl = "https://mock.drive.local/upload/drive/v3"
        )

        // 1. Fresh upload: GET search -> empty -> POST create
        val firstRes = manager.uploadOrUpdateBackup(
            accessToken = "fake_token_xyz",
            fileName = "Israr_Business_Master_Backup_ws1.json",
            jsonContent = """{"app":"IPK Bizpro","test":1}""",
            existingFileId = "",
            description = "Master Backup"
        )
        assertTrue(firstRes.isSuccess)
        assertEquals("created_file_101", firstRes.getOrNull())
        assertTrue(recordedCalls[0].startsWith("GET https://mock.drive.local/drive/v3/files?q="))
        assertTrue(recordedCalls[1].startsWith("POST https://mock.drive.local/upload/drive/v3/files?uploadType=multipart"))
        assertTrue(uploadedBodyCaptured.contains("Israr_Business_Master_Backup_ws1.json"))

        // 2. Subsequent update with existingFileId -> PATCH
        recordedCalls.clear()
        val patchRes = manager.uploadOrUpdateBackup(
            accessToken = "fake_token_xyz",
            fileName = "Israr_Business_Master_Backup_ws1.json",
            jsonContent = """{"app":"IPK Bizpro","test":2}""",
            existingFileId = "created_file_101",
            description = "Master Backup"
        )
        assertTrue(patchRes.isSuccess)
        assertEquals("created_file_101", patchRes.getOrNull())
        assertEquals(2, recordedCalls.size)
        assertTrue(recordedCalls[0].startsWith("PATCH https://mock.drive.local/upload/drive/v3/files/created_file_101"))
        assertTrue(recordedCalls[1].contains("/files/created_file_101?fields="))

        // 3. PATCH 404 fallback -> automatically falls back to POST create
        recordedCalls.clear()
        simulatePatch404 = true
        val fallbackRes = manager.uploadOrUpdateBackup(
            accessToken = "fake_token_xyz",
            fileName = "Israr_Business_Master_Backup_ws1.json",
            jsonContent = """{"app":"IPK Bizpro","test":3}""",
            existingFileId = "created_file_101"
        )
        assertTrue(fallbackRes.isSuccess)
        assertTrue(recordedCalls[0].startsWith("PATCH "))
        assertTrue(recordedCalls[1].startsWith("POST "))

        // 4. Master Restore list + media download
        recordedCalls.clear()
        val dlRes = manager.findAndDownloadLatestMasterBackup("fake_token_xyz")
        assertTrue(dlRes.isSuccess)
        assertEquals("Israr_Business_Master_Backup_ws1.json", dlRes.getOrThrow().first)
        assertTrue(dlRes.getOrThrow().second.contains("IPK Bizpro"))
        assertTrue(recordedCalls[0].contains("orderBy=modifiedTime%20desc"))
        assertTrue(recordedCalls[1].endsWith("/files/master_999?alt=media"))
    }

    @Test
    fun `content fingerprint ignores dynamic timestamp but changes on record edit`() {
        val base = BackupContent(
            settings = BusinessSettings(shopName = "Israr Store"),
            products = listOf(ProductItem(id = 1L, name = "Sugar 50kg", purchasePrice = 6900.0, salePrice = 7200.0, stockQuantity = 15)),
            parties = listOf(CustomerParty(id = 1L, name = "Haji Tariq", currentBalance = 4500.0)),
            sales = emptyList(),
            saleItems = emptyList(),
            transactions = emptyList(),
            expenses = emptyList(),
            diaryEntries = listOf(DiaryEntry(id = 1L, title = "Call supplier", amount = 5000.0)),
            timestamp = 1_700_000_000_000L
        )
        val sameDataDifferentClock = base.copy(timestamp = 1_800_000_999_000L)

        val hash1 = GoogleDriveSyncManager.computeContentFingerprint(base)
        val hash2 = GoogleDriveSyncManager.computeContentFingerprint(sameDataDifferentClock)
        assertEquals(hash1, hash2)

        val modifiedDiary = base.copy(
            diaryEntries = listOf(DiaryEntry(id = 1L, title = "Call supplier ASAP", amount = 5000.0))
        )
        val hash3 = GoogleDriveSyncManager.computeContentFingerprint(modifiedDiary)
        assertNotEquals(hash1, hash3)

        val modifiedProduct = base.copy(
            products = listOf(ProductItem(id = 1L, name = "Sugar 50kg", purchasePrice = 6900.0, salePrice = 7350.0, stockQuantity = 15))
        )
        val hash4 = GoogleDriveSyncManager.computeContentFingerprint(modifiedProduct)
        assertNotEquals(hash1, hash4)
    }

    @Test
    fun `backup manager round trips diary entries and stays backward compatible when omitted`() {
        val original = BackupContent(
            settings = BusinessSettings(shopName = "Israr Store"),
            products = emptyList(),
            parties = emptyList(),
            sales = emptyList(),
            saleItems = emptyList(),
            transactions = emptyList(),
            expenses = emptyList(),
            diaryEntries = listOf(
                DiaryEntry(
                    id = 7L,
                    businessId = 1L,
                    title = "Collect Payment",
                    content = "Check cheque from Bilal",
                    category = DiaryEntry.CATEGORY_RECOVERY,
                    partyName = "Bilal Traders",
                    amount = 25000.0,
                    isReminderEnabled = true,
                    priority = DiaryEntry.PRIORITY_HIGH
                )
            )
        )

        val json = BackupManager.generateBackupJson(original)
        val parsed = BackupManager.parseBackupJson(json)
        assertEquals(1, parsed.diaryEntries.size)
        assertEquals("Collect Payment", parsed.diaryEntries[0].title)
        assertEquals("Bilal Traders", parsed.diaryEntries[0].partyName)
        assertEquals(25000.0, parsed.diaryEntries[0].amount, 0.001)
        assertTrue(parsed.diaryEntries[0].isReminderEnabled)

        // Legacy JSON without "diaryEntries" array must parse cleanly as empty list
        val legacyJson = """{"app":"IPK Bizpro","version":2,"settings":{"shopName":"Legacy"},"products":[],"parties":[],"sales":[],"saleItems":[],"transactions":[],"expenses":[]}"""
        val legacyParsed = BackupManager.parseBackupJson(legacyJson)
        assertTrue(legacyParsed.diaryEntries.isEmpty())
        assertEquals("Legacy", legacyParsed.settings.shopName)
    }

    @Test
    fun `auto sync policy enforces 10s interval stops offline avoids infinite consent loop and finishes when clean`() {
        assertEquals(10, AutoSyncPolicy.RETRY_INTERVAL_SECONDS)

        // Pending Firestore items online -> must keep running
        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 38,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                isDriveAuthorized = false,
                isAutoDriveSyncEnabled = true,
                hasPendingDriveChanges = false,
                driveNeedsConsent = false
            )
        )

        // Pending Drive upload online & authorized -> must keep running
        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = false,
                hasFirebaseUser = true,
                isDriveAuthorized = true,
                isAutoDriveSyncEnabled = true,
                hasPendingDriveChanges = true,
                driveNeedsConsent = false
            )
        )

        // Offline -> never spin loop
        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = false,
                pendingFirestoreCount = 38,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                isDriveAuthorized = true,
                isAutoDriveSyncEnabled = true,
                hasPendingDriveChanges = true,
                driveNeedsConsent = false
            )
        )

        // Pending = 0 and Drive clean -> stop loop cleanly
        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                isDriveAuthorized = true,
                isAutoDriveSyncEnabled = true,
                hasPendingDriveChanges = false,
                driveNeedsConsent = false
            )
        )

        // Needs user Drive consent & 0 Firestore pending -> do NOT loop forever
        assertFalse(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                isDriveAuthorized = true,
                isAutoDriveSyncEnabled = true,
                hasPendingDriveChanges = true,
                driveNeedsConsent = true,
                hasPendingCloudVaultChanges = false
            )
        )

        // Zero-OAuth Cloud Vault Snapshot dirty online -> MUST sync even without external Drive consent!
        assertTrue(
            AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasPendingCloudVaultChanges = true
            )
        )
    }

    @Test
    fun `force update lock blocks older version even offline and unlocks automatically after update`() {
        val oldInstalledCode = 3
        val newMinCode = 4

        // Initially no lock on clean device
        val initial = AppUpdateManager.getEffectivePolicy(context, oldInstalledCode)
        assertFalse(AppUpdateEvaluator.isUpdateRequired(oldInstalledCode, initial))

        // Cloud pushes mandatory v1.3 (Build 4) policy while device is on Build 3
        val locked = AppUpdateManager.recordRemotePolicy(
            context = context,
            installedVersionCode = oldInstalledCode,
            remotePolicy = AppUpdatePolicy(
                minRequiredVersionCode = newMinCode,
                latestVersionCode = newMinCode,
                latestVersionName = "1.3",
                forceUpdate = true,
                updateMessage = "Please update app",
                downloadUrl = "https://example.com/app.apk"
            )
        )
        assertTrue(locked.forceUpdate)
        assertTrue(AppUpdateEvaluator.isUpdateRequired(oldInstalledCode, locked))

        // Offline restart on old Build 3 MUST remain strictly locked!
        val cachedOfflineOnOldBuild = AppUpdateManager.getEffectivePolicy(context, oldInstalledCode)
        assertTrue(AppUpdateEvaluator.isUpdateRequired(oldInstalledCode, cachedOfflineOnOldBuild))

        // Trying to push a lower versionCode never unlocks or downgrades the stricter cached minimum
        val downgradedAttempt = AppUpdateManager.recordRemotePolicy(
            context = context,
            installedVersionCode = oldInstalledCode,
            remotePolicy = AppUpdatePolicy(
                minRequiredVersionCode = 2,
                latestVersionCode = 2,
                forceUpdate = false
            )
        )
        assertTrue(AppUpdateEvaluator.isUpdateRequired(oldInstalledCode, downgradedAttempt))
        assertEquals(newMinCode, downgradedAttempt.minRequiredVersionCode)

        // Once user installs Build 4 (>= minRequiredVersionCode), lock clears automatically!
        val afterUpdatingToBuild4 = AppUpdateManager.getEffectivePolicy(context, newMinCode)
        assertFalse(afterUpdatingToBuild4.forceUpdate)
        assertFalse(AppUpdateEvaluator.isUpdateRequired(newMinCode, afterUpdatingToBuild4))
    }

    @Test
    fun `free local mode preference persists across restarts without forcing google testing block`() {
        assertFalse(DeviceRegistrationManager.isFreeLocalModePreferred(context))
        DeviceRegistrationManager.setFreeLocalModePreferred(context, true)
        assertTrue(DeviceRegistrationManager.isFreeLocalModePreferred(context))

        DeviceRegistrationManager.setFreeLocalModePreferred(context, false)
        assertFalse(DeviceRegistrationManager.isFreeLocalModePreferred(context))
    }

    @Test
    fun `cloud vault compaction dynamically caps oversized UTF-8 backup JSON under limit`() {
        val longName = "ممتاز جنرل اسٹور اینڈ کراکری ہول سیل ".repeat(8)
        val biz = com.example.data.entity.BusinessProfile(
            id = 1L,
            name = "IPK Master",
            businessType = "General Store",
            syncId = "biz_1"
        )
        val manyParties = (1..250).map { idx ->
            com.example.data.entity.CustomerParty(
                id = idx.toLong(),
                businessId = 1L,
                businessSyncId = "biz_1",
                name = "Customer #$idx $longName",
                phone = "0300${idx.toString().padStart(7, '0')}",
                partyType = com.example.data.entity.CustomerParty.PARTY_TYPE_CUSTOMER,
                currentBalance = idx * 100.0,
                syncId = "pty_$idx"
            )
        }
        val manyProducts = (1..250).map { idx ->
            com.example.data.entity.ProductItem(
                id = idx.toLong(),
                businessId = 1L,
                businessSyncId = "biz_1",
                name = "Product #$idx $longName",
                skuCode = "SKU-$idx",
                purchasePrice = 100.0,
                salePrice = 130.0,
                stockQuantity = 10,
                syncId = "prd_$idx"
            )
        }
        val oversized = BackupContent(
            exportScope = "ALL_BUSINESSES",
            businessProfile = biz,
            allBusinesses = listOf(biz),
            settings = BusinessSettings(shopName = "IPK Master"),
            products = manyProducts,
            parties = manyParties,
            sales = emptyList(),
            saleItems = emptyList(),
            transactions = emptyList(),
            expenses = emptyList()
        )
        val compacted = com.example.data.cloud.CloudSyncRepository.generateCompactedVaultBackupJson(
            content = oversized,
            maxUtf8Bytes = 60_000
        )
        assertTrue(compacted.toByteArray(Charsets.UTF_8).size <= 60_000)
        assertTrue(compacted.contains("biz_1"))
    }
}
