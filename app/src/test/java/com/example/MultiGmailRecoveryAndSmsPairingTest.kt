package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.BackupContent
import com.example.data.BackupManager
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.VyaparRepository
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.util.OfflineSmsPairingCodec
import kotlinx.coroutines.test.runTest
import org.junit.After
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
class MultiGmailRecoveryAndSmsPairingTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: VyaparRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        DeviceRegistrationManager.clearRegistration(context)
        context.getSharedPreferences("israr_device_auth_prefs", Context.MODE_PRIVATE)
            .edit().clear().commit()

        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = VyaparRepository(db.vyaparDao(), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `offline sms pairing codec derives and verifies deterministic read-write and read-only otps`() {
        val mainPhone = "+92 300-1234567"
        val localFormatPhone = "03001234567"
        val reqCode = OfflineSmsPairingCodec.generateRequestCode()
        assertEquals(6, reqCode.length)

        val rwOtp = OfflineSmsPairingCodec.deriveOfflineApprovalOtp(
            mainPhone = mainPhone,
            requestCode = reqCode,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE
        )
        val roOtp = OfflineSmsPairingCodec.deriveOfflineApprovalOtp(
            mainPhone = mainPhone,
            requestCode = reqCode,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY
        )

        assertEquals(6, rwOtp.length)
        assertEquals(6, roOtp.length)
        assertNotEquals(rwOtp, roOtp)

        // Works across normalized phone formatting and lowercase/whitespace request codes
        val rwCheck = OfflineSmsPairingCodec.verifyOfflineApprovalOtp(
            mainPhone = localFormatPhone,
            requestCode = "  ${reqCode.lowercase()} ",
            enteredOtp = rwOtp
        )
        assertTrue(rwCheck.isValid)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_WRITE, rwCheck.permissionMode)

        val roCheck = OfflineSmsPairingCodec.verifyOfflineApprovalOtp(
            mainPhone = localFormatPhone,
            requestCode = reqCode,
            enteredOtp = roOtp
        )
        assertTrue(roCheck.isValid)
        assertEquals(DeviceAuthInfo.PERMISSION_READ_ONLY, roCheck.permissionMode)

        // Wrong OTP, wrong phone, or wrong request code fail verification
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp(localFormatPhone, reqCode, "000000").isValid)
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp("03009999999", reqCode, rwOtp).isValid)
        assertFalse(OfflineSmsPairingCodec.verifyOfflineApprovalOtp(localFormatPhone, "ZZZZ99", rwOtp).isValid)

        // SMS request and reply body contain essential info without leaking unrequested fields
        val reqBody = OfflineSmsPairingCodec.buildOfflineLinkRequestSmsBody(
            requestCode = reqCode,
            userName = "Bilal Staff",
            gmail = "bilal.counter@gmail.com",
            deviceModel = "Samsung SM-A546B",
            requestedDeviceName = "Counter 2"
        )
        assertTrue(reqBody.contains(reqCode))
        assertTrue(reqBody.contains("Bilal Staff"))
        assertTrue(reqBody.contains("bilal.counter@gmail.com"))
        assertTrue(reqBody.contains("Samsung SM-A546B"))

        val replyBody = OfflineSmsPairingCodec.buildOfflineApprovalReplySmsBody(
            requestCode = reqCode,
            approvalOtp = roOtp,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY
        )
        assertTrue(replyBody.contains(roOtp))
        assertTrue(replyBody.contains(reqCode))
        assertTrue(replyBody.contains("Read-Only"))
    }

    @Test
    fun `merging backups from main and multiple linked device gmails avoids doubling and preserves full provenance`() = runTest {
        val now = 1_765_000_000_000L
        val biz = BusinessProfile(
            id = 1L,
            name = "Al-Noor Mobile & Crockery",
            businessType = "Mobile Shop",
            syncId = "biz_alnoor"
        )

        val prod = ProductItem(
            id = 11L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            name = "Fast Type-C Charger",
            skuCode = "MOB-11",
            purchasePrice = 650.0,
            salePrice = 950.0,
            stockQuantity = 20,
            syncId = "prd_charger_1",
            createdByDeviceId = "dev_primary_main",
            createdByUserName = "Israr Owner",
            createdByGmail = "israr.main@gmail.com",
            createdByDeviceModel = "Samsung S24",
            updatedAt = now - 5000
        )

        val party = CustomerParty(
            id = 21L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            name = "Tariq Mehmood",
            phone = "03121234567",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            currentBalance = 950.0,
            syncId = "pty_tariq_1",
            createdByDeviceId = "dev_counter_2",
            createdByUserName = "Ali Hassan",
            createdByGmail = "ali.counter2@gmail.com",
            createdByDeviceModel = "Vivo V29",
            updatedAt = now - 4000
        )

        val sale = SaleInvoice(
            id = 31L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            invoiceNumber = "INV-201",
            customerId = 21L,
            customerSyncId = "pty_tariq_1",
            customerName = "Tariq Mehmood",
            subtotal = 950.0,
            grandTotal = 950.0,
            paidAmount = 0.0,
            dueAmount = 950.0,
            paymentStatus = SaleInvoice.STATUS_UDHARI_CREDIT,
            timestamp = now - 3000,
            syncId = "sal_201",
            createdByDeviceId = "dev_counter_2",
            createdByUserName = "Ali Hassan",
            createdByGmail = "ali.counter2@gmail.com",
            createdByDeviceModel = "Vivo V29",
            updatedAt = now - 3000
        )

        val saleItem = SaleInvoiceItem(
            id = 41L,
            saleId = 31L,
            saleSyncId = "sal_201",
            productId = 11L,
            productName = "Fast Type-C Charger",
            quantity = 1,
            purchasePrice = 650.0,
            salePrice = 950.0,
            totalPrice = 950.0
        )

        val khataTx = KhataTransaction(
            id = 51L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            partyId = 21L,
            partySyncId = "pty_tariq_1",
            partyName = "Tariq Mehmood",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
            amount = 950.0,
            balanceAfter = 950.0,
            referenceInvoiceId = 31L,
            note = "Credit sale from Counter 2",
            timestamp = now - 3000,
            syncId = "ktx_201",
            createdByDeviceId = "dev_counter_2",
            createdByUserName = "Ali Hassan",
            createdByGmail = "ali.counter2@gmail.com",
            createdByDeviceModel = "Vivo V29",
            updatedAt = now - 3000
        )

        // Device 3 added a new expense & soft-deleted an old diary entry after main device was lost
        val dev3Expense = BusinessExpense(
            id = 61L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            amount = 450.0,
            category = "Electricity",
            note = "Generator petrol",
            timestamp = now - 1000,
            syncId = "exp_dev3_1",
            createdByDeviceId = "dev_counter_3",
            createdByUserName = "Zainab Cashier",
            createdByGmail = "zainab.counter3@gmail.com",
            createdByDeviceModel = "Xiaomi Redmi Note 13",
            updatedAt = now - 1000
        )

        val dev3DeletedDiary = DiaryEntry(
            id = 71L,
            businessId = 1L,
            businessSyncId = "biz_alnoor",
            title = "Old Followup",
            content = "Settled in cash",
            amount = 500.0,
            entryTimestamp = now - 10000,
            syncId = "dry_deleted_1",
            createdByDeviceId = "dev_primary_main",
            createdByUserName = "Israr Owner",
            createdByGmail = "israr.main@gmail.com",
            createdByDeviceModel = "Samsung S24",
            isDeleted = true,
            deletedByDeviceId = "dev_counter_3",
            deletedByDeviceName = "Counter 3",
            deletedByRole = "Counter Staff",
            deletedByUserName = "Zainab Cashier",
            deletedByGmail = "zainab.counter3@gmail.com",
            deletedByDeviceModel = "Xiaomi Redmi Note 13",
            deletedAt = now - 500,
            updatedAt = now - 500
        )

        val masterBackupJson = BackupManager.generateBackupJson(
            BackupContent(
                exportScope = "ALL_BUSINESSES",
                businessProfile = biz,
                allBusinesses = listOf(biz),
                settings = BusinessSettings(shopName = "Al-Noor Mobile & Crockery"),
                products = listOf(prod),
                parties = listOf(party),
                sales = listOf(sale),
                saleItems = listOf(saleItem),
                transactions = listOf(khataTx),
                expenses = emptyList(),
                diaryEntries = listOf(dev3DeletedDiary.copy(isDeleted = false, deletedByUserName = "", deletedByGmail = "", deletedByDeviceModel = "", deletedAt = 0L, updatedAt = now - 9000)),
                timestamp = now - 4000
            )
        )

        val linkedDev2BackupJson = BackupManager.generateBackupJson(
            BackupContent(
                exportScope = "ALL_BUSINESSES",
                businessProfile = biz,
                allBusinesses = listOf(biz),
                settings = BusinessSettings(shopName = "Al-Noor Mobile & Crockery"),
                products = listOf(prod),
                parties = listOf(party),
                sales = listOf(sale),
                saleItems = listOf(saleItem),
                transactions = listOf(khataTx),
                expenses = emptyList(),
                diaryEntries = emptyList(),
                timestamp = now - 3000
            )
        )

        val linkedDev3BackupJson = BackupManager.generateBackupJson(
            BackupContent(
                exportScope = "ALL_BUSINESSES",
                businessProfile = biz,
                allBusinesses = listOf(biz),
                settings = BusinessSettings(shopName = "Al-Noor Mobile & Crockery"),
                products = listOf(prod),
                parties = listOf(party),
                sales = listOf(sale),
                saleItems = listOf(saleItem),
                transactions = listOf(khataTx),
                expenses = listOf(dev3Expense),
                diaryEntries = listOf(dev3DeletedDiary),
                timestamp = now
            )
        )

        // Simulate original user reinstalling and merging Master + Counter 2 + Counter 3 Cloud Vault backups twice
        val vaultSnapshots = listOf(masterBackupJson, linkedDev2BackupJson, linkedDev3BackupJson)
        repeat(2) {
            for (json in vaultSnapshots) {
                val parsed = BackupManager.parseBackupJson(json)
                repository.restoreFromBackup(parsed, clearExisting = false)
            }
        }

        val dao = db.vyaparDao()
        val products = dao.getAllProductsSync()
        val parties = dao.getAllPartiesSync()
        val sales = dao.getAllSalesSync()
        val khataTxs = dao.getAllKhataTransactionsSync()
        val expenses = dao.getAllExpensesSync()
        val diaries = dao.getAllDiaryEntriesSync()

        // Zero doubling across multiple multi-Gmail restores
        assertEquals(1, dao.getAllBusinessesSync().size)
        assertEquals(1, products.size)
        assertEquals(1, parties.size)
        assertEquals(1, sales.size)
        assertEquals(1, khataTxs.size)
        assertEquals(1, expenses.size)
        assertEquals(1, diaries.size)

        // Entry provenance preserved end-to-end
        assertEquals("Ali Hassan", khataTxs[0].createdByUserName)
        assertEquals("ali.counter2@gmail.com", khataTxs[0].createdByGmail)
        assertEquals("Vivo V29", khataTxs[0].createdByDeviceModel)

        assertEquals("Zainab Cashier", expenses[0].createdByUserName)
        assertEquals("zainab.counter3@gmail.com", expenses[0].createdByGmail)
        assertEquals("Xiaomi Redmi Note 13", expenses[0].createdByDeviceModel)

        // Soft-deleted diary entry preserves BOTH creator & deleter provenance
        assertTrue(diaries[0].isDeleted)
        assertEquals("Israr Owner", diaries[0].createdByUserName)
        assertEquals("israr.main@gmail.com", diaries[0].createdByGmail)
        assertEquals("Zainab Cashier", diaries[0].deletedByUserName)
        assertEquals("zainab.counter3@gmail.com", diaries[0].deletedByGmail)
        assertEquals("Xiaomi Redmi Note 13", diaries[0].deletedByDeviceModel)
    }

    @Test
    fun `privacy asymmetry hides main account gmail and phone on linked devices while exposing staff provenance to main admin`() {
        val secondaryAuth = DeviceRegistrationManager.registerSecondaryDevice(
            context = context,
            phone = "03001234567",
            deviceName = "Counter 2",
            ownerName = "Main Owner",
            businessName = "IPK Store",
            workspaceId = "ws_privacy_1",
            permissionMode = DeviceAuthInfo.PERMISSION_READ_WRITE,
            registeredGmail = "staff.c2@gmail.com",
            originalAdminGmail = "secret.admin@gmail.com",
            staffUserName = "Bilal"
        )

        assertFalse(secondaryAuth.isPrimaryAdmin)
        assertFalse(secondaryAuth.shouldExposeAdminDetails())
        // Main Admin personal phone and originalAdminGmail must NOT be exposed on linked device
        assertEquals("", secondaryAuth.registeredPhoneNumber)
        assertEquals("", secondaryAuth.originalAdminGmail)
        assertEquals("staff.c2@gmail.com", secondaryAuth.registeredGmail)

        // Secondary viewer sees Main Admin label/model, NOT Main Admin Gmail
        val adminSummaryForSecondary = DeleterAuditFormatter.formatProvenanceSummary(
            userName = "Israr Admin",
            gmail = "secret.admin@gmail.com",
            deviceModel = "Samsung S24",
            isViewerPrimaryAdmin = secondaryAuth.shouldExposeAdminDetails(),
            actorIsPrimaryAdmin = true
        )
        assertTrue(adminSummaryForSecondary.contains("Israr Admin"))
        assertFalse(adminSummaryForSecondary.contains("secret.admin@gmail.com"))

        // Primary Admin viewer sees full Name + Gmail + Mobile Model of linked staff
        val primaryAuth = DeviceAuthInfo(
            isRegistered = true,
            phoneNumber = "03001234567",
            ownerName = "Israr Admin",
            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
            permissionMode = DeviceAuthInfo.PERMISSION_ADMIN
        )
        assertTrue(primaryAuth.shouldExposeAdminDetails())
        assertEquals("03001234567", primaryAuth.registeredPhoneNumber)

        val staffSummaryForAdmin = DeleterAuditFormatter.formatProvenanceSummary(
            userName = "Bilal",
            gmail = "staff.c2@gmail.com",
            deviceModel = "Vivo V29",
            isViewerPrimaryAdmin = primaryAuth.shouldExposeAdminDetails(),
            actorIsPrimaryAdmin = false
        )
        assertTrue(staffSummaryForAdmin.contains("Bilal"))
        assertTrue(staffSummaryForAdmin.contains("staff.c2@gmail.com"))
        assertTrue(staffSummaryForAdmin.contains("Vivo V29"))
    }
}
