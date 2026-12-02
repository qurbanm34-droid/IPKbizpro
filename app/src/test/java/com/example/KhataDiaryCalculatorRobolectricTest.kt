package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.DeviceAuthInfo
import com.example.data.ErpRepositoryHelper
import com.example.data.VyaparRepository
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.util.CustomerPdfHelper
import com.example.util.ErpConfig
import com.example.util.ExpressionCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KhataDiaryCalculatorRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var dao: com.example.data.dao.VyaparDao
    private lateinit var helper: ErpRepositoryHelper
    private lateinit var repo: VyaparRepository

    private val testAuth = DeviceAuthInfo(
        isRegistered = true,
        deviceName = "Owner Samsung S24",
        deviceId = "dev_owner_01",
        deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
        permissionMode = DeviceAuthInfo.PERMISSION_ADMIN
    )

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.vyaparDao()
        helper = ErpRepositoryHelper(dao, db)
        repo = VyaparRepository(dao, db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `expression calculator evaluates addition multiplication and qty rate pairs`() {
        assertEquals(36.0, ExpressionCalculator.evaluate("12+24")!!, 0.001)
        assertEquals(540.0, ExpressionCalculator.evaluate("36x15")!!, 0.001)
        assertEquals(540.0, ExpressionCalculator.evaluate("36×15")!!, 0.001)
        assertEquals(540.0, ExpressionCalculator.evaluate("(12+24)*15")!!, 0.001)
        assertEquals(95.0, ExpressionCalculator.evaluate("100-25/5")!!, 0.001)
        assertNull(ExpressionCalculator.evaluate("12+"))

        assertEquals(Pair(36, 15.0), ExpressionCalculator.extractQtyAndRate("36x15"))
        assertEquals(Pair(36, 15.0), ExpressionCalculator.extractQtyAndRate("36×15"))
        assertNull(ExpressionCalculator.extractQtyAndRate("12+24"))

        assertTrue(ExpressionCalculator.hasOperator("12+24"))
        assertTrue(!ExpressionCalculator.hasOperator("540"))
        assertEquals("540", ExpressionCalculator.formatCompact(540.0))
        assertEquals("12.5", ExpressionCalculator.formatCompact(12.50))
    }

    @Test
    fun `unlisted custom item sold in bill auto adds product into stock list`() = runTest {
        val bizId = dao.insertBusiness(BusinessProfile(name = "Israr General Store"))
        val custId = dao.insertParty(
            CustomerParty(
                businessId = bizId,
                name = "Kamran Bhai",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER
            )
        )

        val saleId = helper.completeSaleWithErp(
            sale = SaleInvoice(
                businessId = bizId,
                invoiceNumber = "INV-AUTO-1",
                customerId = custId,
                customerName = "Kamran Bhai",
                subtotal = 540.0,
                grandTotal = 540.0,
                paymentStatus = SaleInvoice.STATUS_UDHARI_CREDIT,
                paidAmount = 0.0,
                dueAmount = 540.0,
                idempotencyKey = "auto-stock-sale-1"
            ),
            items = listOf(
                SaleInvoiceItem(
                    saleId = 0,
                    productId = null,
                    productName = "Unlisted Soap Pack",
                    quantity = 36,
                    purchasePrice = 0.0,
                    salePrice = 15.0,
                    totalPrice = 540.0
                )
            ),
            allowNegativeStock = true,
            costingMethod = ErpConfig.COST_WEIGHTED_AVG,
            auth = testAuth
        )

        val autoProd = dao.findProductInBusinessBySkuOrName(bizId, "", "Unlisted Soap Pack")
        assertNotNull(autoProd)
        assertEquals("Auto-Added", autoProd!!.category)
        assertEquals(0, autoProd.stockQuantity)
        assertEquals(15.0, autoProd.salePrice, 0.01)

        val savedItems = dao.getSaleItemsSync(saleId)
        assertEquals(1, savedItems.size)
        assertEquals(autoProd.id, savedItems[0].productId)
    }

    @Test
    fun `opening balance on insertParty creates initial ledger entry and editing recalculates balance`() = runTest {
        val bizId = dao.insertBusiness(BusinessProfile(name = "Israr Traders"))
        val partyId = repo.insertParty(
            party = CustomerParty(
                businessId = bizId,
                name = "Haji Tariq",
                phone = "03001112233",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                currentBalance = 1200.0
            ),
            auth = testAuth,
            userId = "owner_1"
        )

        val txsInitial = dao.getTransactionsForPartySync(partyId)
        assertEquals(1, txsInitial.size)
        assertEquals(KhataTransaction.TYPE_GAVE_CREDIT, txsInitial[0].transactionType)
        assertEquals(1200.0, txsInitial[0].amount, 0.01)
        assertEquals(1200.0, txsInitial[0].balanceAfter, 0.01)

        // Add second entry: Received Payment of 500 -> balance becomes 700
        repo.recordPartyTransaction(
            partyId = partyId,
            transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
            amount = 500.0,
            note = "Cash recovery",
            timestamp = txsInitial[0].timestamp + 60_000L,
            auth = testAuth
        )
        assertEquals(700.0, dao.getPartyById(partyId)!!.currentBalance, 0.01)

        // Edit the initial entry from 1200 -> 1500 and verify chronological balances recalculate (1500 - 500 = 1000)
        val edited = repo.updateKhataTransaction(
            txId = txsInitial[0].id,
            isCreditGiven = true,
            amount = 1500.0,
            note = "Adjusted opening khata",
            timestamp = txsInitial[0].timestamp,
            auth = testAuth
        )
        assertTrue(edited)

        val txsAfter = dao.getTransactionsForPartySync(partyId).sortedBy { it.timestamp }
        assertEquals(2, txsAfter.size)
        assertEquals(1500.0, txsAfter[0].balanceAfter, 0.01)
        assertEquals(1000.0, txsAfter[1].balanceAfter, 0.01)
        assertEquals(500.0, txsAfter[1].amount, 0.01)
        assertEquals(1000.0, dao.getPartyById(partyId)!!.currentBalance, 0.01)
    }

    @Test
    fun `diary entry crud complete soft delete and restore works cleanly`() = runTest {
        val bizId = dao.insertBusiness(BusinessProfile(name = "Israr Store"))
        val reminderTime = System.currentTimeMillis() + 3_600_000L
        val diaryId = repo.insertDiaryEntry(
            entry = DiaryEntry(
                businessId = bizId,
                title = "Collect cheque from Tariq",
                content = "Ask for remaining Rs 5,000 before 5 PM",
                category = DiaryEntry.CATEGORY_RECOVERY,
                partyName = "Haji Tariq",
                amount = 5000.0,
                reminderTimestamp = reminderTime,
                isReminderEnabled = true,
                priority = DiaryEntry.PRIORITY_HIGH
            ),
            auth = testAuth,
            userId = "owner_1"
        )

        var activeList = repo.getDiaryEntriesByBusiness(bizId).first()
        assertEquals(1, activeList.size)
        assertEquals("Collect cheque from Tariq", activeList[0].title)
        assertTrue(activeList[0].isReminderEnabled)

        // Edit & mark completed
        repo.updateDiaryEntry(
            activeList[0].copy(title = "Collected cheque from Tariq", isCompleted = true, isReminderEnabled = false),
            auth = testAuth
        )
        activeList = repo.getDiaryEntriesByBusiness(bizId).first()
        assertEquals("Collected cheque from Tariq", activeList[0].title)
        assertTrue(activeList[0].isCompleted)

        // Soft delete and verify it disappears from active list then restore
        repo.softDeleteDiaryEntry(activeList[0], testAuth)
        assertEquals(0, repo.getDiaryEntriesByBusiness(bizId).first().size)
        val deletedList = dao.getDeletedDiaryEntries().first()
        assertEquals(1, deletedList.size)
        assertEquals("Main Device (Owner Samsung S24 • Owner)", deletedList[0].deletedByDeviceName)

        repo.restoreDiaryEntry(diaryId)
        assertEquals(1, repo.getDiaryEntriesByBusiness(bizId).first().size)
    }

    @Test
    fun `customer pdf helper generates valid pdf document bytes and filename`() {
        val settings = BusinessSettings(
            shopName = "Israr Business",
            ownerName = "Israr",
            phone = "03001234567",
            address = "Commercial Market"
        )
        val party = CustomerParty(
            id = 5,
            name = "Bilal Ahmed",
            phone = "03112233445",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            currentBalance = 540.0
        )
        val sale = SaleInvoice(
            id = 10,
            invoiceNumber = "KHT-1001",
            customerId = 5,
            customerName = "Bilal Ahmed",
            subtotal = 540.0,
            grandTotal = 540.0,
            paymentStatus = SaleInvoice.STATUS_UDHARI_CREDIT,
            paidAmount = 0.0,
            dueAmount = 540.0
        )
        val saleItems = mapOf(
            10L to listOf(
                SaleInvoiceItem(
                    saleId = 10,
                    productId = null,
                    productName = "Tea Pack 36x15",
                    quantity = 36,
                    purchasePrice = 12.0,
                    salePrice = 15.0,
                    totalPrice = 540.0
                )
            )
        )
        val txs = listOf(
            KhataTransaction(
                id = 1,
                partyId = 5,
                partyName = "Bilal Ahmed",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 540.0,
                balanceAfter = 540.0,
                referenceInvoiceId = 10L,
                note = "Bill KHT-1001"
            )
        )

        val fileName = CustomerPdfHelper.suggestedPdfFileName(party)
        assertTrue(fileName.startsWith("Khata_Bilal_Ahmed_"))
        assertTrue(fileName.endsWith(".pdf"))

        val bytes = CustomerPdfHelper.generateCustomerStatementPdfBytes(
            settings = settings,
            party = party,
            partySales = listOf(sale),
            saleItemsBySaleId = saleItems,
            transactions = txs
        )
        assertTrue(bytes.size > 500)
        val header = String(bytes.copyOfRange(0, 5), Charsets.US_ASCII)
        assertEquals("%PDF-", header)
    }
}
