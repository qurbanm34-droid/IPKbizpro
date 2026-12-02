package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppDatabase
import com.example.data.DeviceAuthInfo
import com.example.data.ErpRepositoryHelper
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.StockMovement
import com.example.util.ErpConfig
import com.example.util.MoneyMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ErpSystemRobolectricTest {

    private lateinit var db: AppDatabase
    private lateinit var helper: ErpRepositoryHelper
    private val testAuth = DeviceAuthInfo(
        isRegistered = true,
        deviceName = "Test Owner Device",
        deviceId = "dev_test_01",
        deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
        permissionMode = DeviceAuthInfo.PERMISSION_ADMIN
    )

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        helper = ErpRepositoryHelper(db.vyaparDao(), db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `fifo costing and purchase to sale lifecycle computes exact cogs and balances`() = runTest {
        val dao = db.vyaparDao()
        val bizId = dao.insertBusiness(BusinessProfile(name = "Israr Mart"))
        val supId = dao.insertParty(
            CustomerParty(
                businessId = bizId,
                name = "Al-Noor Wholesale",
                partyType = CustomerParty.PARTY_TYPE_SUPPLIER
            )
        )
        val prodId = dao.insertProduct(
            ProductItem(
                businessId = bizId,
                name = "Sugar 1kg",
                purchasePrice = 100.0,
                salePrice = 160.0,
                stockQuantity = 0,
                unit = "kg"
            )
        )
        dao.insertCashBankAccount(CashBankAccount(businessId = bizId, accountName = "Main Bank Account", accountType = CashBankAccount.TYPE_BANK))
        val (cashAcc, bankAcc) = helper.ensureDefaultCashBankAccounts(bizId, testAuth, "u1")
        // Seed opening cash = 10000
        helper.recordCashBankManualTx(bizId, cashAcc.id, isDeposit = true, amount = 10000.0, note = "Opening Cash", auth = testAuth)

        // Batch 1: Buy 5 kg @ 100 via Cash (total 500)
        helper.recordPurchaseInvoice(
            purchase = PurchaseInvoice(
                businessId = bizId,
                invoiceNumber = "PUR-001",
                supplierId = supId,
                supplierName = "Al-Noor Wholesale",
                subtotal = 500.0,
                grandTotal = 500.0,
                paymentStatus = PurchaseInvoice.STATUS_PAID_CASH,
                paidAmount = 500.0,
                dueAmount = 0.0,
                paymentMethod = "Cash"
            ),
            items = listOf(PurchaseInvoiceItem(purchaseId = 0, productId = prodId, productName = "Sugar 1kg", quantity = 5, purchasePrice = 100.0, totalPrice = 500.0)),
            auth = testAuth
        )

        // Batch 2: Buy 5 kg @ 140 via Credit (total 700, unpaid supplier payable)
        helper.recordPurchaseInvoice(
            purchase = PurchaseInvoice(
                businessId = bizId,
                invoiceNumber = "PUR-002",
                supplierId = supId,
                supplierName = "Al-Noor Wholesale",
                subtotal = 700.0,
                grandTotal = 700.0,
                paymentStatus = PurchaseInvoice.STATUS_CREDIT,
                paidAmount = 0.0,
                dueAmount = 700.0,
                paymentMethod = "Cash"
            ),
            items = listOf(PurchaseInvoiceItem(purchaseId = 0, productId = prodId, productName = "Sugar 1kg", quantity = 5, purchasePrice = 140.0, totalPrice = 700.0)),
            auth = testAuth
        )

        val custId = dao.insertParty(
            CustomerParty(
                businessId = bizId,
                name = "Bilal Traders",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER
            )
        )

        // Sell 7 kg @ 160 = 1120 via Partial Payment (600 paid, 520 udhar) using FIFO costing:
        // FIFO COGS = (5 * 100 + 2 * 140) / 7 = 780 / 7 = 111.43 per kg
        val saleId = helper.completeSaleWithErp(
            sale = SaleInvoice(
                businessId = bizId,
                invoiceNumber = "INV-001",
                customerId = custId,
                customerName = "Bilal Traders",
                subtotal = 1120.0,
                grandTotal = 1120.0,
                paymentStatus = SaleInvoice.STATUS_PARTIAL,
                paidAmount = 600.0,
                dueAmount = 520.0,
                idempotencyKey = "idem-sale-001"
            ),
            items = listOf(
                SaleInvoiceItem(
                    saleId = 0,
                    productId = prodId,
                    productName = "Sugar 1kg",
                    quantity = 7,
                    salePrice = 160.0,
                    purchasePrice = 120.0,
                    totalPrice = 1120.0
                )
            ),
            allowNegativeStock = false,
            costingMethod = ErpConfig.COST_FIFO,
            auth = testAuth
        )

        // Duplicate idempotency submission should return same ID without deducting twice
        val dupSaleId = helper.completeSaleWithErp(
            sale = SaleInvoice(
                businessId = bizId,
                invoiceNumber = "INV-001",
                customerId = custId,
                customerName = "Bilal Traders",
                subtotal = 1120.0,
                grandTotal = 1120.0,
                paymentStatus = SaleInvoice.STATUS_PARTIAL,
                paidAmount = 600.0,
                dueAmount = 520.0,
                idempotencyKey = "idem-sale-001"
            ),
            items = listOf(
                SaleInvoiceItem(
                    saleId = 0,
                    productId = prodId,
                    productName = "Sugar 1kg",
                    quantity = 7,
                    salePrice = 160.0,
                    purchasePrice = 120.0,
                    totalPrice = 1120.0
                )
            ),
            allowNegativeStock = false,
            costingMethod = ErpConfig.COST_FIFO,
            auth = testAuth
        )
        assertEquals(saleId, dupSaleId)

        val updatedProduct = dao.getProductById(prodId)!!
        assertEquals(3, updatedProduct.stockQuantity) // 5 + 5 - 7 = 3

        val saleItems = dao.getSaleItemsSync(saleId)
        assertEquals(1, saleItems.size)
        assertEquals(111.43, saleItems[0].purchasePrice, 0.05)

        val cust = dao.getPartyById(custId)!!
        assertEquals(520.0, cust.currentBalance, 0.01)

        val sup = dao.getPartyById(supId)!!
        assertEquals(700.0, sup.currentBalance, 0.01)

        // Cash account: 10000 - 500 + 600 = 10100
        val freshCash = dao.getCashBankAccountById(cashAcc.id)!!
        assertEquals(10100.0, freshCash.currentBalance, 0.01)
        assertEquals(0.0, dao.getCashBankAccountById(bankAcc.id)!!.currentBalance, 0.01)

        // Now test Sale Return: restores 7 kg -> 10 kg, clears 520 customer udhar, refunds 600 cash -> 9500
        helper.processSaleReturnErp(saleId, refundMode = "Cash", reason = "Damaged seal", auth = testAuth)
        assertEquals(10, dao.getProductById(prodId)!!.stockQuantity)
        assertEquals(0.0, dao.getPartyById(custId)!!.currentBalance, 0.01)
        assertEquals(9500.0, dao.getCashBankAccountById(cashAcc.id)!!.currentBalance, 0.01)

        // Double sale return should throw
        var threw = false
        try {
            helper.processSaleReturnErp(saleId, refundMode = "Cash", reason = "Retry", auth = testAuth)
        } catch (_: IllegalStateException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test
    fun `negative stock guard throws when disabled and allows when enabled`() = runTest {
        val dao = db.vyaparDao()
        val bizId = dao.insertBusiness(BusinessProfile(name = "Guard Store"))
        val prodId = dao.insertProduct(ProductItem(businessId = bizId, name = "Tea Pack", purchasePrice = 200.0, salePrice = 250.0, stockQuantity = 2))

        var blocked = false
        try {
            helper.completeSaleWithErp(
                sale = SaleInvoice(businessId = bizId, invoiceNumber = "INV-NEG-1", subtotal = 1250.0, grandTotal = 1250.0, paidAmount = 1250.0),
                items = listOf(SaleInvoiceItem(saleId = 0, productId = prodId, productName = "Tea Pack", quantity = 5, salePrice = 250.0, purchasePrice = 200.0, totalPrice = 1250.0)),
                allowNegativeStock = false,
                costingMethod = ErpConfig.COST_WEIGHTED_AVG,
                auth = testAuth
            )
        } catch (_: IllegalStateException) {
            blocked = true
        }
        assertTrue(blocked)
        assertEquals(2, dao.getProductById(prodId)!!.stockQuantity)

        helper.completeSaleWithErp(
            sale = SaleInvoice(businessId = bizId, invoiceNumber = "INV-NEG-2", subtotal = 1250.0, grandTotal = 1250.0, paidAmount = 1250.0),
            items = listOf(SaleInvoiceItem(saleId = 0, productId = prodId, productName = "Tea Pack", quantity = 5, salePrice = 250.0, purchasePrice = 200.0, totalPrice = 1250.0)),
            allowNegativeStock = true,
            costingMethod = ErpConfig.COST_WEIGHTED_AVG,
            auth = testAuth
        )
        assertEquals(-3, dao.getProductById(prodId)!!.stockQuantity)
    }

    @Test
    fun `inter business stock transfer and multi business isolation`() = runTest {
        val dao = db.vyaparDao()
        val bizA = dao.insertBusiness(BusinessProfile(name = "Main Shop"))
        val bizB = dao.insertBusiness(BusinessProfile(name = "Branch Store"))
        val prodA = dao.insertProduct(ProductItem(businessId = bizA, name = "Cooking Oil 5L", skuCode = "OIL-5L", purchasePrice = 2400.0, salePrice = 2750.0, stockQuantity = 20))

        helper.transferStockBetweenBusinesses(
            sourceProductId = prodA,
            targetBusinessId = bizB,
            qty = 6,
            note = "Branch replenishment",
            auth = testAuth
        )

        assertEquals(14, dao.getProductById(prodA)!!.stockQuantity)
        val prodB = dao.findProductInBusinessBySkuOrName(bizB, "OIL-5L", "Cooking Oil 5L")
        assertNotNull(prodB)
        assertEquals(6, prodB!!.stockQuantity)
        assertEquals(bizB, prodB.businessId)

        val movementsA = dao.getAllStockMovements().first().filter { it.businessId == bizA }
        val movementsB = dao.getAllStockMovements().first().filter { it.businessId == bizB }
        assertTrue(movementsA.any { it.movementType == StockMovement.TYPE_TRANSFER_OUT && it.deductedQty == 6 })
        assertTrue(movementsB.any { it.movementType == StockMovement.TYPE_TRANSFER_IN && it.addedQty == 6 })
    }

    @Test
    fun `internal bank transfer and expense edit reconcile cash bank balances`() = runTest {
        val dao = db.vyaparDao()
        val bizId = dao.insertBusiness(BusinessProfile(name = "Finance Shop"))
        dao.insertCashBankAccount(CashBankAccount(businessId = bizId, accountName = "Main Bank Account", accountType = CashBankAccount.TYPE_BANK))
        val (cashAcc, bankAcc) = helper.ensureDefaultCashBankAccounts(bizId, testAuth)
        helper.recordCashBankManualTx(bizId, cashAcc.id, isDeposit = true, amount = 5000.0, note = "Float", auth = testAuth)

        helper.transferCashBetweenAccounts(bizId, cashAcc.id, bankAcc.id, 2000.0, "Bank deposit", auth = testAuth)
        assertEquals(3000.0, dao.getCashBankAccountById(cashAcc.id)!!.currentBalance, 0.01)
        assertEquals(2000.0, dao.getCashBankAccountById(bankAcc.id)!!.currentBalance, 0.01)

        val txs = dao.getAllCashBankTransactions().first().filter { it.businessId == bizId }
        assertEquals(2, txs.count { it.isInternalTransfer })

        // Expense paid via Bank, then edited from 500 -> 800 via Cash
        val expId = helper.insertExpenseWithCashBank(
            BusinessExpense(businessId = bizId, category = "Utilities", amount = 500.0, paymentMethod = "Bank", note = "Internet bill"),
            auth = testAuth
        )
        assertEquals(1500.0, dao.getCashBankAccountById(bankAcc.id)!!.currentBalance, 0.01)

        val inserted = dao.getExpenseById(expId)!!
        helper.updateExpenseWithCashBank(inserted.copy(amount = 800.0, paymentMethod = "Cash"), auth = testAuth)
        assertEquals(2000.0, dao.getCashBankAccountById(bankAcc.id)!!.currentBalance, 0.01)
        assertEquals(2200.0, dao.getCashBankAccountById(cashAcc.id)!!.currentBalance, 0.01)

        assertEquals(123.46, MoneyMath.round2(123.456), 0.001)
    }
}
