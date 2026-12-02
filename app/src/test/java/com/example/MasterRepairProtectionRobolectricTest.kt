package com.example

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.AutoBackupManager
import com.example.data.BackupContent
import com.example.data.BackupIntegrityException
import com.example.data.BackupIntegrityHelper
import com.example.data.BackupManager
import com.example.data.DeviceAuthInfo
import com.example.data.TrashEntry
import com.example.data.TrashItemType
import com.example.data.VyaparRepository
import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.DriveAuthExpiredException
import com.example.data.cloud.GoogleDriveSyncManager
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.DeletionTombstone
import com.example.data.entity.DiaryEntry
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.theme.AppThemeConfig
import com.example.ui.theme.ThemePreferencesManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MasterRepairProtectionRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repo: VyaparRepository

    private val adminAuth = DeviceAuthInfo(
        isRegistered = true,
        deviceName = "Owner Samsung S24",
        deviceId = "dev_primary_01",
        deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
        permissionMode = DeviceAuthInfo.PERMISSION_ADMIN,
        ownerName = "Israr"
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = VyaparRepository(db.vyaparDao(), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `recycle bin permanent delete emits tombstone cleans children and blocks cloud backup and lan resurrection`() = runTest {
        val dao = db.vyaparDao()
        val bizId = dao.insertBusiness(BusinessProfile(name = "Israr Mart", syncId = "biz_main"))
        val partyId = dao.insertParty(
            CustomerParty(
                businessId = bizId,
                businessSyncId = "biz_main",
                syncId = "pty_dead",
                name = "Deleted Party",
                phone = "03001112223",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                isDeleted = true
            )
        )
        val prodId = dao.insertProduct(
            ProductItem(
                businessId = bizId,
                businessSyncId = "biz_main",
                syncId = "prd_dead",
                name = "Deleted Sugar",
                purchasePrice = 120.0,
                salePrice = 160.0,
                stockQuantity = 10,
                isDeleted = true
            )
        )
        val saleId = dao.insertSale(
            SaleInvoice(
                businessId = bizId,
                businessSyncId = "biz_main",
                syncId = "sal_dead",
                invoiceNumber = "INV-DEAD-1",
                customerId = partyId,
                customerName = "Deleted Party",
                subtotal = 320.0,
                grandTotal = 320.0,
                paidAmount = 320.0,
                isDeleted = true
            )
        )
        dao.insertSaleItems(
            listOf(
                SaleInvoiceItem(
                    saleId = saleId,
                    saleSyncId = "sal_dead",
                    productId = prodId,
                    productName = "Deleted Sugar",
                    quantity = 2,
                    purchasePrice = 120.0,
                    salePrice = 160.0,
                    totalPrice = 320.0
                )
            )
        )
        val diaryId = dao.insertDiaryEntry(
            DiaryEntry(
                businessId = bizId,
                businessSyncId = "biz_main",
                syncId = "dry_dead",
                title = "Old Note",
                isDeleted = true
            )
        )
        val expId = dao.insertExpense(
            BusinessExpense(
                businessId = bizId,
                businessSyncId = "biz_main",
                syncId = "exp_dead",
                category = "Rent",
                amount = 1000.0,
                isDeleted = true
            )
        )

        // 1. Direct purgeParty and purgeSale emit tombstones & remove children
        repo.purgeParty(partyId, auth = adminAuth, userId = "uid_admin")
        repo.purgeSale(saleId, auth = adminAuth, userId = "uid_admin")

        assertNull(dao.getPartyBySyncId("pty_dead"))
        assertNull(dao.getSaleBySyncId("sal_dead"))
        assertTrue(dao.getSaleItemsSync(saleId).isEmpty())
        assertEquals(DeletionTombstone.TYPE_PARTY, dao.getTombstoneBySyncId("pty_dead")?.entityType)
        assertEquals(DeletionTombstone.TYPE_SALE, dao.getTombstoneBySyncId("sal_dead")?.entityType)

        // 2. Batch purge handles Product & Diary cleanly
        val batchCount = repo.purgeTrashEntriesBatch(
            entries = listOf(
                TrashEntry(TrashItemType.PRODUCT, prodId, "prd_dead", "Deleted Sugar", "", "Rs 160", "Main", "Owner", 1L),
                TrashEntry(TrashItemType.DIARY, diaryId, "dry_dead", "Old Note", "", "Note", "Main", "Owner", 1L)
            ),
            auth = adminAuth,
            userId = "uid_admin"
        )
        assertEquals(2, batchCount)
        assertNull(dao.getProductBySyncId("prd_dead"))
        assertNull(dao.getDiaryEntryById(diaryId))
        assertNotNull(dao.getTombstoneBySyncId("prd_dead"))
        assertNotNull(dao.getTombstoneBySyncId("dry_dead"))

        // 3. emptyRecycleBin purges remaining deleted items (expense) and writes audit log
        val emptied = repo.emptyRecycleBin(auth = adminAuth, userId = "uid_admin")
        assertEquals(1, emptied)
        assertNull(dao.getExpenseById(expId))
        assertNotNull(dao.getTombstoneBySyncId("exp_dead"))
        assertTrue(dao.getAllAuditLogsSync().any { it.action == "EMPTY_RECYCLE_BIN" })

        // 4. Anti-resurrection guard blocks cloud upserts for tombstoned records
        repo.upsertPartyFromCloud(
            CustomerParty(
                businessSyncId = "biz_main",
                syncId = "pty_dead",
                name = "Deleted Party",
                phone = "03001112223"
            )
        )
        repo.upsertSaleFromCloud(
            SaleInvoice(
                businessSyncId = "biz_main",
                syncId = "sal_dead",
                invoiceNumber = "INV-DEAD-1",
                subtotal = 320.0,
                grandTotal = 320.0,
                paidAmount = 320.0
            ),
            cloudItems = emptyList()
        )
        assertNull(dao.getPartyBySyncId("pty_dead"))
        assertNull(dao.getSaleBySyncId("sal_dead"))

        // 5. Anti-resurrection guard blocks JSON backup restore & LAN delta merge
        val staleBackup = BackupContent(
            allBusinesses = listOf(BusinessProfile(id = 1, syncId = "biz_main", name = "Israr Mart")),
            settings = BusinessSettings(),
            products = emptyList(),
            parties = listOf(CustomerParty(id = 9, businessId = 1, businessSyncId = "biz_main", syncId = "pty_dead", name = "Deleted Party")),
            sales = listOf(SaleInvoice(id = 9, businessId = 1, businessSyncId = "biz_main", syncId = "sal_dead", invoiceNumber = "INV-DEAD-1", subtotal = 320.0, grandTotal = 320.0, paidAmount = 320.0)),
            saleItems = emptyList(),
            transactions = emptyList(),
            expenses = emptyList()
        )
        repo.restoreFromBackup(staleBackup, clearExisting = false)
        assertNull(dao.getPartyBySyncId("pty_dead"))
        assertNull(dao.getSaleBySyncId("sal_dead"))

        repo.mergeLanDeltaBackup(staleBackup, authorizedBusinessSyncIds = setOf("biz_main"))
        assertNull(dao.getPartyBySyncId("pty_dead"))
        assertNull(dao.getSaleBySyncId("sal_dead"))
    }

    @Test
    fun `room migration 9 to 10 preserves existing rows and creates deletion tombstones table`() {
        val dbFile = File(context.cacheDir, "migration_9_10_test_${System.currentTimeMillis()}.db")
        if (dbFile.exists()) dbFile.delete()

        val factory = FrameworkSQLiteOpenHelperFactory()
        val helper = factory.create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(object : SupportSQLiteOpenHelper.Callback(9) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL("CREATE TABLE IF NOT EXISTS businesses (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL)")
                        db.execSQL("CREATE TABLE IF NOT EXISTS customers (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, businessId INTEGER NOT NULL, name TEXT NOT NULL, currentBalance REAL NOT NULL)")
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        sqliteDb.execSQL("INSERT INTO businesses (name) VALUES ('Preserved Shop')")
        sqliteDb.execSQL("INSERT INTO customers (businessId, name, currentBalance) VALUES (1, 'Haji Akbar', 4500.0)")

        // Execute actual production MIGRATION_9_10
        AppDatabase.MIGRATION_9_10.migrate(sqliteDb)

        // Verify deletion_tombstones exists and supports inserts matching Entity columns
        sqliteDb.execSQL(
            """
            INSERT INTO deletion_tombstones
            (syncId, entityType, businessSyncId, deletedByDeviceId, deletedByUserId, deletedByName, deletedAt, updatedAt, expiresAt, syncStatus, lastSyncError, retryCount)
            VALUES ('tmb_1', 'PARTY', 'biz_1', 'dev_primary', 'u1', 'Owner', 1000, 1000, 0, 'PENDING', '', 0)
            """.trimIndent()
        )

        sqliteDb.query("SELECT COUNT(*) FROM customers WHERE name = 'Haji Akbar' AND currentBalance = 4500.0").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
        }
        sqliteDb.query("SELECT entityType, deletedByName FROM deletion_tombstones WHERE syncId = 'tmb_1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("PARTY", c.getString(0))
            assertEquals("Owner", c.getString(1))
        }

        helper.close()
        dbFile.delete()
    }

    @Test
    fun `backup integrity envelope detects tampering and private protection round trips cleanly`() {
        val sampleContent = BackupContent(
            allBusinesses = listOf(BusinessProfile(id = 1, syncId = "biz_1", name = "Integrity Mart")),
            settings = BusinessSettings(),
            products = listOf(ProductItem(id = 1, businessId = 1, businessSyncId = "biz_1", syncId = "prd_1", name = "Flour 10kg", purchasePrice = 1200.0, salePrice = 1400.0, stockQuantity = 5)),
            parties = emptyList(),
            sales = emptyList(),
            saleItems = emptyList(),
            transactions = emptyList(),
            expenses = emptyList()
        )
        val rawJson = BackupManager.generateBackupJson(sampleContent)
        val wrapped = BackupIntegrityHelper.wrapWithIntegrityEnvelope(rawJson)

        val verified = BackupIntegrityHelper.unwrapAndVerifyBackupJson(wrapped)
        assertTrue(verified.isSuccess)
        val parsed = BackupManager.parseBackupJson(wrapped)
        assertEquals("Integrity Mart", parsed.allBusinesses.first().name)
        assertEquals(1, parsed.products.size)

        // Tamper payload character -> SHA-256 verification MUST fail with BackupIntegrityException
        val tamperedObj = JSONObject(wrapped).apply {
            val origPayload = getString("payload")
            put("payload", origPayload.replace("Flour 10kg", "Flour 99kg"))
        }
        val failedVerify = BackupIntegrityHelper.unwrapAndVerifyBackupJson(tamperedObj.toString())
        assertTrue(failedVerify.isFailure)
        assertTrue(failedVerify.exceptionOrNull() is BackupIntegrityException)

        // Encrypted private backup round-trip via AutoBackupManager helper
        val privateFile = File(context.cacheDir, "private_roundtrip_test.json")
        AutoBackupManager.writeProtectedPrivateBackup(privateFile, rawJson)
        val readBack = AutoBackupManager.readPrivateBackupJson(privateFile)
        assertTrue(readBack.isSuccess)
        assertTrue(readBack.getOrThrow().contains("Integrity Mart"))
        privateFile.delete()
    }

    @Test
    fun `pre restore safety backup saves separately and preserves rolling backups`() = runTest {
        val dir = AutoBackupManager.getAutoBackupsDirectory(context)
        dir.listFiles()?.forEach { it.delete() }

        val rollingFile = File(dir, "auto_backup_20260101_000000.json")
        rollingFile.writeText("{\"rolling\":true}")

        val dao = db.vyaparDao()
        dao.insertBusiness(BusinessProfile(syncId = "biz_safety", name = "Safety Store"))

        repeat(6) { idx ->
            val res = AutoBackupManager.createPreRestoreSafetyBackup(context, repo)
            assertTrue(res.isSuccess)
            // Ensure distinct filenames / timestamps across loop iterations
            res.getOrNull()?.setLastModified(System.currentTimeMillis() + idx * 1000L)
            if (idx > 0) {
                val dest = File(dir, "pre_restore_20260101_00000$idx.json")
                res.getOrNull()?.renameTo(dest)
            }
        }

        val preFiles = dir.listFiles { f -> f.name.startsWith("pre_restore_") }.orEmpty()
        assertTrue(preFiles.size <= 5)
        assertTrue(rollingFile.exists())
        dir.listFiles()?.forEach { it.delete() }
    }

    @Test
    fun `google drive versioned upload verifies size prunes only after verify and detects 401 expiry`() = runTest {
        val auth = adminAuth.copy(workspaceId = "ws_drive_test")

        // Case 1: Uploaded metadata returns size = 0 -> MUST fail verification and MUST NOT delete old files
        val deleteAttemptsOnFail = AtomicInteger(0)
        val zeroSizeClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    req.method == "POST" && url.contains("/upload/drive/v3/files") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"id":"drv_new_zero","name":"Israr_Business_Master_Backup_ws_drive_test_1.json"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                    req.method == "GET" && url.contains("/files/drv_new_zero") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"id":"drv_new_zero","name":"Israr_Business_Master_Backup_ws_drive_test_1.json","size":"0"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                    req.method == "DELETE" -> {
                        deleteAttemptsOnFail.incrementAndGet()
                        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(204).message("No Content").body("".toResponseBody()).build()
                    }
                    else -> Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK").body("""{"files":[]}""".toResponseBody("application/json".toMediaType())).build()
                }
            }
            .build()

        val zeroMgr = GoogleDriveSyncManager(httpClient = zeroSizeClient)
        val zeroRes = zeroMgr.uploadVersionedVerifiedBackup(
            accessToken = "tok_123",
            auth = auth,
            jsonContent = """{"app":"IPKbizpro"}""",
            retainCount = 5
        )
        assertTrue(zeroRes.isFailure)
        assertEquals(0, deleteAttemptsOnFail.get())

        // Case 2: Valid upload with size > 0 verifies and prunes 6th oldest backup, keeps newest 5
        val deletedIds = mutableListOf<String>()
        val validClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val req = chain.request()
                val url = req.url.toString()
                when {
                    req.method == "POST" && url.contains("/upload/drive/v3/files") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"id":"drv_f1","name":"Israr_Business_Master_Backup_ws_drive_test_new.json"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                    req.method == "GET" && url.contains("/files/drv_f1") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body("""{"id":"drv_f1","name":"Israr_Business_Master_Backup_ws_drive_test_new.json","size":"2048"}""".toResponseBody("application/json".toMediaType()))
                        .build()
                    req.method == "GET" && url.contains("q=") -> Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(
                            """{"files":[
                                {"id":"drv_f1","name":"b1"},
                                {"id":"drv_f2","name":"b2"},
                                {"id":"drv_f3","name":"b3"},
                                {"id":"drv_f4","name":"b4"},
                                {"id":"drv_f5","name":"b5"},
                                {"id":"drv_old_6","name":"b6"}
                            ]}""".toResponseBody("application/json".toMediaType())
                        )
                        .build()
                    req.method == "DELETE" -> {
                        deletedIds.add(url.substringAfterLast("/"))
                        Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(204).message("No Content").body("".toResponseBody()).build()
                    }
                    else -> Response.Builder().request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found").body("".toResponseBody()).build()
                }
            }
            .build()

        val validMgr = GoogleDriveSyncManager(httpClient = validClient)
        val okRes = validMgr.uploadVersionedVerifiedBackup(
            accessToken = "tok_123",
            auth = auth,
            jsonContent = """{"app":"IPKbizpro"}""",
            retainCount = 5
        )
        assertTrue(okRes.isSuccess)
        assertEquals("drv_f1", okRes.getOrNull())
        assertEquals(listOf("drv_old_6"), deletedIds)

        // Case 3: HTTP 401 raises DriveAuthExpiredException
        val expiredClient = OkHttpClient.Builder()
            .addInterceptor { chain ->
                Response.Builder()
                    .request(chain.request()).protocol(Protocol.HTTP_1_1).code(401).message("Unauthorized")
                    .body("""{"error":"invalid_token"}""".toResponseBody("application/json".toMediaType()))
                    .build()
            }
            .build()
        val expiredRes = GoogleDriveSyncManager(httpClient = expiredClient)
            .uploadVersionedVerifiedBackup("expired_tok", auth, """{"app":"IPKbizpro"}""")
        assertTrue(expiredRes.isFailure)
        assertTrue(expiredRes.exceptionOrNull() is DriveAuthExpiredException)
    }

    @Test
    fun `error classifier distinguishes auth expiry from transient retryable errors`() {
        val driveExpired = DriveAuthExpiredException("HTTP 401")
        assertFalse(CloudSyncErrorClassifier.isRetryableException(driveExpired))
        val c1 = CloudSyncErrorClassifier.classify(driveExpired)
        assertTrue(c1.isAuthExpiredOrRevoked)
        assertFalse(c1.isOfflineOrTransient)

        val firestoreUnauth = FirebaseFirestoreException(
            "Request had invalid authentication credentials",
            FirebaseFirestoreException.Code.UNAUTHENTICATED
        )
        assertFalse(CloudSyncErrorClassifier.isRetryableException(firestoreUnauth))
        val c2 = CloudSyncErrorClassifier.classify(firestoreUnauth)
        assertTrue(c2.isAuthExpiredOrRevoked)
        assertFalse(c2.isOfflineOrTransient)
    }

    @Test
    fun `theme preferences manager preserves dark mode preset font and density settings`() {
        val custom = AppThemeConfig(
            preset = "ROYAL_PURPLE",
            customPrimaryColor = 0xFF7C3AEDL,
            darkThemeMode = "DARK",
            fontStyle = "MONO_LEDGER",
            fontScale = 1.15f,
            displayDensity = "LARGE"
        )
        ThemePreferencesManager.saveThemeConfig(context, custom)
        val loaded = ThemePreferencesManager.getThemeConfig(context)
        assertEquals("ROYAL_PURPLE", loaded.preset)
        assertEquals("DARK", loaded.darkThemeMode)
        assertEquals("MONO_LEDGER", loaded.fontStyle)
        assertEquals(1.15f, loaded.fontScale, 0.001f)
        assertEquals("LARGE", loaded.displayDensity)
    }
}
