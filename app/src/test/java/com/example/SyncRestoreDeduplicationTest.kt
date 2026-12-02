package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.BackupContent
import com.example.data.BackupManager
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
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SyncRestoreDeduplicationTest {

    private lateinit var db: AppDatabase
    private lateinit var repository: VyaparRepository

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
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
    fun `repeated restoreFromBackup does not double entries preserves exact balances and keeps same-name distinct-phone customers`() = runTest {
        val dao = db.vyaparDao()
        val now = 1_760_000_000_000L

        // Pre-insert an unrelated local business to shift auto-generated IDs on restore
        dao.insertBusiness(
            BusinessProfile(
                name = "Local Pre-Existing Store",
                syncId = "biz_local_offset"
            )
        )

        val backupBiz = BusinessProfile(
            id = 10L,
            name = "IPK Master Crockery",
            businessType = "Crockery / Bartan",
            syncId = "biz_master_crk"
        )
        val prod1 = ProductItem(
            id = 21L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            name = "Dinner Set 32-Pcs",
            skuCode = "CRK-10-1",
            barcode = "8964101001",
            purchasePrice = 3800.0,
            salePrice = 4600.0,
            stockQuantity = 12,
            syncId = "prd_crk_1"
        )
        // Two distinct customers with identical name "Usman Ali" but different phone numbers!
        val custPhoneA = CustomerParty(
            id = 31L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            name = "Usman Ali",
            phone = "03001111111",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            currentBalance = 1500.0,
            syncId = "pty_usman_a"
        )
        val custPhoneB = CustomerParty(
            id = 32L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            name = "Usman Ali",
            phone = "03212222222",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            currentBalance = 900.0,
            syncId = "pty_usman_b"
        )
        val sale1 = SaleInvoice(
            id = 41L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            invoiceNumber = "INV-1001",
            customerId = 31L,
            customerSyncId = "pty_usman_a",
            customerName = "Usman Ali",
            subtotal = 4600.0,
            grandTotal = 4600.0,
            paidAmount = 3100.0,
            dueAmount = 1500.0,
            paymentStatus = SaleInvoice.STATUS_PARTIAL,
            timestamp = now,
            idempotencyKey = "idem-inv-1001",
            syncId = "sal_inv_1001"
        )
        val saleItem1 = SaleInvoiceItem(
            id = 51L,
            saleId = 41L,
            saleSyncId = "sal_inv_1001",
            productId = 21L,
            productName = "Dinner Set 32-Pcs",
            quantity = 1,
            purchasePrice = 3800.0,
            salePrice = 4600.0,
            totalPrice = 4600.0
        )
        val tx1 = KhataTransaction(
            id = 61L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            partyId = 31L,
            partySyncId = "pty_usman_a",
            partyName = "Usman Ali",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
            amount = 1500.0,
            balanceAfter = 1500.0,
            referenceInvoiceId = 41L,
            note = "Credit balance on INV-1001",
            timestamp = now,
            syncId = "ktx_1001"
        )
        val exp1 = BusinessExpense(
            id = 71L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            amount = 750.0,
            category = "Transport",
            note = "Rickshaw delivery",
            timestamp = now,
            syncId = "exp_1001"
        )
        val diary1 = DiaryEntry(
            id = 81L,
            businessId = 10L,
            businessSyncId = "biz_master_crk",
            title = "Wasooli from Usman Ali",
            content = "Follow up on Friday",
            partyId = 31L,
            partyName = "Usman Ali",
            amount = 1500.0,
            entryTimestamp = now,
            syncId = "dry_1001"
        )

        val backupContent = BackupContent(
            exportScope = "SINGLE_BUSINESS",
            businessProfile = backupBiz,
            allBusinesses = listOf(backupBiz),
            settings = BusinessSettings(shopName = "IPK Master Crockery"),
            products = listOf(prod1),
            parties = listOf(custPhoneA, custPhoneB),
            sales = listOf(sale1),
            saleItems = listOf(saleItem1),
            transactions = listOf(tx1),
            expenses = listOf(exp1),
            diaryEntries = listOf(diary1),
            timestamp = now
        )

        // Round-trip through JSON once to mirror cloud/file restore behavior
        val parsedBackup = BackupManager.parseBackupJson(BackupManager.generateBackupJson(backupContent))

        // Restore 3 consecutive times with clearExisting = false (merge / multi-restore guard)
        repeat(3) {
            repository.restoreFromBackup(parsedBackup, clearExisting = false)
        }

        val allBusinesses = dao.getAllBusinessesSync()
        assertEquals(2, allBusinesses.size) // Local offset + restored master business (no tripling)

        val restoredBiz = dao.getBusinessBySyncId("biz_master_crk")
        assertNotNull(restoredBiz)
        val targetBizId = restoredBiz!!.id

        val products = dao.getAllProductsSync().filter { it.businessId == targetBizId }
        assertEquals(1, products.size)
        assertEquals(12, products[0].stockQuantity)

        val parties = dao.getAllPartiesSync().filter { it.businessId == targetBizId }
        assertEquals(2, parties.size) // Same name + different phones MUST remain 2 separate parties
        val partyA = parties.first { it.syncId == "pty_usman_a" }
        val partyB = parties.first { it.syncId == "pty_usman_b" }
        assertEquals(1500.0, partyA.currentBalance, 0.01)
        assertEquals(900.0, partyB.currentBalance, 0.01)

        val sales = dao.getAllSalesSync().filter { it.businessId == targetBizId }
        assertEquals(1, sales.size)
        assertEquals(partyA.id, sales[0].customerId) // Foreign key remapped to new local party ID

        val saleItems = dao.getSaleItemsSync(sales[0].id)
        assertEquals(1, saleItems.size)
        assertEquals(products[0].id, saleItems[0].productId)

        val khataTxs = dao.getAllKhataTransactionsSync().filter { it.businessId == targetBizId }
        assertEquals(1, khataTxs.size)
        assertEquals(partyA.id, khataTxs[0].partyId)
        assertEquals(sales[0].id, khataTxs[0].referenceInvoiceId)

        val expenses = dao.getAllExpensesSync().filter { it.businessId == targetBizId }
        assertEquals(1, expenses.size)

        val diaryEntries = dao.getAllDiaryEntriesSync().filter { it.businessId == targetBizId }
        assertEquals(1, diaryEntries.size)
        assertEquals(partyA.id, diaryEntries[0].partyId)
    }
}
