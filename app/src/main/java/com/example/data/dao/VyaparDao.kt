package com.example.data.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entity.AuditLog
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.data.entity.CustomerParty
import com.example.data.entity.DeletionTombstone
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.data.entity.PurchaseReturn
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.SaleReturn
import com.example.data.entity.StaffRoleProfile
import com.example.data.entity.StockMovement
import com.example.data.entity.SyncConflict
import com.example.data.entity.SyncStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface VyaparDao {

    // Pending & Failed Sync Counters
    @Query(
        """
        SELECT (
            (SELECT COUNT(*) FROM businesses WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM items WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM customers WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM sales WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM khata_transactions WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM expenses WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM purchases WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM sale_returns WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM purchase_returns WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM stock_movements WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM cash_bank_accounts WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM cash_bank_transactions WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM audit_logs WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM diary_entries WHERE syncStatus IN ('PENDING', 'FAILED')) +
            (SELECT COUNT(*) FROM deletion_tombstones WHERE syncStatus IN ('PENDING', 'FAILED'))
        )
        """
    )
    fun observePendingSyncCount(): Flow<Int>

    @Query(
        """
        SELECT (
            (SELECT COUNT(*) FROM businesses WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM items WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM customers WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM sales WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM khata_transactions WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM expenses WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM purchases WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM sale_returns WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM purchase_returns WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM stock_movements WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM cash_bank_accounts WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM cash_bank_transactions WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM audit_logs WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM diary_entries WHERE syncStatus = 'FAILED') +
            (SELECT COUNT(*) FROM deletion_tombstones WHERE syncStatus = 'FAILED')
        )
        """
    )
    fun observeFailedSyncCount(): Flow<Int>

    // Conflict Resolution Queue
    @Query("SELECT * FROM sync_conflicts WHERE isResolved = 0 ORDER BY detectedAt DESC")
    fun observeUnresolvedConflicts(): Flow<List<SyncConflict>>

    @Query("SELECT * FROM sync_conflicts WHERE isResolved = 0")
    suspend fun getUnresolvedConflictsSync(): List<SyncConflict>

    @Query("SELECT COUNT(*) FROM sync_conflicts WHERE isResolved = 0")
    fun observeConflictCount(): Flow<Int>

    @Query("SELECT * FROM sync_conflicts WHERE id = :id LIMIT 1")
    suspend fun getConflictById(id: Long): SyncConflict?

    @Query("SELECT * FROM sync_conflicts WHERE entityType = :entityType AND syncId = :syncId AND isResolved = 0 LIMIT 1")
    suspend fun getUnresolvedConflictBySyncId(entityType: String, syncId: String): SyncConflict?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertConflict(conflict: SyncConflict): Long

    @Query("UPDATE sync_conflicts SET isResolved = 1, resolutionChoice = :choice WHERE id = :id")
    suspend fun markConflictResolved(id: Long, choice: String)

    @Query("UPDATE sync_conflicts SET isResolved = 1, resolutionChoice = :choice WHERE entityType = :entityType AND syncId = :syncId AND isResolved = 0")
    suspend fun resolveConflictsBySyncId(entityType: String, syncId: String, choice: String)

    @Query("UPDATE businesses SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedBusinessesToPending()

    @Query("UPDATE items SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedProductsToPending()

    @Query("UPDATE customers SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedPartiesToPending()

    @Query("UPDATE sales SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedSalesToPending()

    @Query("UPDATE khata_transactions SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedKhataToPending()

    @Query("UPDATE expenses SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedExpensesToPending()

    @Query("UPDATE businesses SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markBusinessSyncFailed(id: Long, error: String)

    @Query("UPDATE items SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markProductSyncFailed(id: Long, error: String)

    @Query("UPDATE customers SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markPartySyncFailed(id: Long, error: String)

    @Query("UPDATE sales SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markSaleSyncFailed(id: Long, error: String)

    @Query("UPDATE khata_transactions SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markKhataTxSyncFailed(id: Long, error: String)

    @Query("UPDATE expenses SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markExpenseSyncFailed(id: Long, error: String)

    // Businesses Management
    @Query("SELECT * FROM businesses WHERE isDeleted = 0 ORDER BY id ASC")
    fun getAllBusinesses(): Flow<List<BusinessProfile>>

    @Query("SELECT * FROM businesses WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedBusinesses(): Flow<List<BusinessProfile>>

    @Query("SELECT * FROM businesses ORDER BY id ASC")
    suspend fun getAllBusinessesSync(): List<BusinessProfile>

    @Query("SELECT * FROM businesses WHERE id = :id LIMIT 1")
    suspend fun getBusinessById(id: Long): BusinessProfile?

    @Query("SELECT * FROM businesses WHERE syncId = :syncId LIMIT 1")
    suspend fun getBusinessBySyncId(syncId: String): BusinessProfile?

    @Query("SELECT * FROM businesses WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncBusinesses(): List<BusinessProfile>

    @Query("UPDATE businesses SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markBusinessSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBusiness(business: BusinessProfile): Long

    @Update
    suspend fun updateBusiness(business: BusinessProfile)

    @Query("DELETE FROM businesses WHERE id = :id")
    suspend fun deleteBusiness(id: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllBusinesses(businesses: List<BusinessProfile>)

    @Query("DELETE FROM businesses")
    suspend fun clearAllBusinesses()

    // Settings
    @Query("SELECT * FROM business_settings WHERE id = 1 LIMIT 1")
    fun getSettings(): Flow<BusinessSettings?>

    @Query("SELECT * FROM business_settings WHERE id = 1 LIMIT 1")
    suspend fun getSettingsOnce(): BusinessSettings?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSettings(settings: BusinessSettings)

    // Products / Stock
    @Query("SELECT * FROM items WHERE isDeleted = 0 ORDER BY name ASC")
    fun getAllProducts(): Flow<List<ProductItem>>

    @Query("SELECT * FROM items WHERE businessId = :businessId AND isDeleted = 0 ORDER BY name ASC")
    fun getProductsByBusiness(businessId: Long): Flow<List<ProductItem>>

    @Query("SELECT * FROM items WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedProducts(): Flow<List<ProductItem>>

    @Query("SELECT * FROM items")
    suspend fun getAllProductsSync(): List<ProductItem>

    @Query("SELECT * FROM items WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): ProductItem?

    @Query("SELECT * FROM items WHERE syncId = :syncId LIMIT 1")
    suspend fun getProductBySyncId(syncId: String): ProductItem?

    @Query("SELECT * FROM items WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncProducts(): List<ProductItem>

    @Query("UPDATE items SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markProductSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProduct(item: ProductItem): Long

    @Update
    suspend fun updateProduct(item: ProductItem)

    @Delete
    suspend fun deleteProduct(item: ProductItem)

    @Query("DELETE FROM items WHERE id = :id")
    suspend fun hardDeleteProductById(id: Long)

    @Query("UPDATE items SET stockQuantity = :newStock, updatedAt = :timestamp, syncStatus = :syncStatus WHERE id = :id")
    suspend fun updateStock(
        id: Long,
        newStock: Int,
        timestamp: Long = System.currentTimeMillis(),
        syncStatus: String = SyncStatus.PENDING
    )

    // Customers & Suppliers
    @Query("SELECT * FROM customers WHERE isDeleted = 0 ORDER BY lastTransactionDate DESC")
    fun getAllParties(): Flow<List<CustomerParty>>

    @Query("SELECT * FROM customers WHERE businessId = :businessId AND isDeleted = 0 ORDER BY lastTransactionDate DESC")
    fun getPartiesByBusiness(businessId: Long): Flow<List<CustomerParty>>

    @Query("SELECT * FROM customers WHERE partyType = :type AND isDeleted = 0 ORDER BY currentBalance DESC, name ASC")
    fun getPartiesByType(type: String): Flow<List<CustomerParty>>

    @Query("SELECT * FROM customers WHERE businessId = :businessId AND partyType = :type AND isDeleted = 0 ORDER BY currentBalance DESC, name ASC")
    fun getPartiesByBusinessAndType(businessId: Long, type: String): Flow<List<CustomerParty>>

    @Query("SELECT * FROM customers WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedParties(): Flow<List<CustomerParty>>

    @Query("SELECT * FROM customers")
    suspend fun getAllPartiesSync(): List<CustomerParty>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getPartyById(id: Long): CustomerParty?

    @Query("SELECT * FROM customers WHERE syncId = :syncId LIMIT 1")
    suspend fun getPartyBySyncId(syncId: String): CustomerParty?

    @Query("SELECT * FROM customers WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncParties(): List<CustomerParty>

    @Query("UPDATE customers SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markPartySyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParty(party: CustomerParty): Long

    @Update
    suspend fun updateParty(party: CustomerParty)

    @Delete
    suspend fun deleteParty(party: CustomerParty)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun hardDeletePartyById(id: Long)

    @Query("UPDATE customers SET currentBalance = :newBalance, lastTransactionDate = :timestamp, updatedAt = :timestamp, syncStatus = :syncStatus WHERE id = :id")
    suspend fun updatePartyBalance(
        id: Long,
        newBalance: Double,
        timestamp: Long = System.currentTimeMillis(),
        syncStatus: String = SyncStatus.PENDING
    )

    // Sales & Billing
    @Query("SELECT * FROM sales WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllSales(): Flow<List<SaleInvoice>>

    @Query("SELECT * FROM sales WHERE businessId = :businessId AND isDeleted = 0 ORDER BY timestamp DESC")
    fun getSalesByBusiness(businessId: Long): Flow<List<SaleInvoice>>

    @Query("SELECT * FROM sales WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedSales(): Flow<List<SaleInvoice>>

    @Query("SELECT * FROM sales")
    suspend fun getAllSalesSync(): List<SaleInvoice>

    @Query("SELECT * FROM sales WHERE id = :id LIMIT 1")
    suspend fun getSaleById(id: Long): SaleInvoice?

    @Query("SELECT * FROM sales WHERE syncId = :syncId LIMIT 1")
    suspend fun getSaleBySyncId(syncId: String): SaleInvoice?

    @Query("SELECT * FROM sales WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncSales(): List<SaleInvoice>

    @Query("UPDATE sales SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markSaleSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSale(sale: SaleInvoice): Long

    @Update
    suspend fun updateSale(sale: SaleInvoice)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleItems(items: List<SaleInvoiceItem>)

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    fun getSaleItems(saleId: Long): Flow<List<SaleInvoiceItem>>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getSaleItemsSync(saleId: Long): List<SaleInvoiceItem>

    @Query("SELECT * FROM sale_items")
    fun getAllSaleItems(): Flow<List<SaleInvoiceItem>>

    @Query("DELETE FROM sales WHERE id = :saleId")
    suspend fun deleteSale(saleId: Long)

    @Query("DELETE FROM sale_items WHERE saleId = :saleId")
    suspend fun deleteSaleItems(saleId: Long)

    // Khata Ledger Transactions
    @Query("SELECT * FROM khata_transactions WHERE partyId = :partyId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun getTransactionsForParty(partyId: Long): Flow<List<KhataTransaction>>

    @Query("SELECT * FROM khata_transactions WHERE partyId = :partyId AND isDeleted = 0 ORDER BY timestamp ASC, id ASC")
    suspend fun getTransactionsForPartySync(partyId: Long): List<KhataTransaction>

    @Query("SELECT * FROM khata_transactions WHERE isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun getAllKhataTransactions(): Flow<List<KhataTransaction>>

    @Query("SELECT * FROM khata_transactions WHERE businessId = :businessId AND isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun getTransactionsByBusiness(businessId: Long): Flow<List<KhataTransaction>>

    @Query("SELECT * FROM khata_transactions WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedKhataTransactions(): Flow<List<KhataTransaction>>

    @Query("SELECT * FROM khata_transactions")
    suspend fun getAllKhataTransactionsSync(): List<KhataTransaction>

    @Query("SELECT * FROM khata_transactions WHERE id = :id LIMIT 1")
    suspend fun getKhataTransactionById(id: Long): KhataTransaction?

    @Query("SELECT * FROM khata_transactions WHERE syncId = :syncId LIMIT 1")
    suspend fun getKhataTransactionBySyncId(syncId: String): KhataTransaction?

    @Query("SELECT * FROM khata_transactions WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncKhataTransactions(): List<KhataTransaction>

    @Query("UPDATE khata_transactions SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markKhataTransactionSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKhataTransaction(tx: KhataTransaction): Long

    @Update
    suspend fun updateKhataTransaction(tx: KhataTransaction)

    @Query("DELETE FROM khata_transactions WHERE id = :id")
    suspend fun hardDeleteKhataTransactionById(id: Long)

    // Expenses
    @Query("SELECT * FROM expenses WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllExpenses(): Flow<List<BusinessExpense>>

    @Query("SELECT * FROM expenses WHERE businessId = :businessId AND isDeleted = 0 ORDER BY timestamp DESC")
    fun getExpensesByBusiness(businessId: Long): Flow<List<BusinessExpense>>

    @Query("SELECT * FROM expenses WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedExpenses(): Flow<List<BusinessExpense>>

    @Query("SELECT * FROM expenses")
    suspend fun getAllExpensesSync(): List<BusinessExpense>

    @Query("SELECT * FROM expenses WHERE id = :id LIMIT 1")
    suspend fun getExpenseById(id: Long): BusinessExpense?

    @Query("SELECT * FROM expenses WHERE syncId = :syncId LIMIT 1")
    suspend fun getExpenseBySyncId(syncId: String): BusinessExpense?

    @Query("SELECT * FROM expenses WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncExpenses(): List<BusinessExpense>

    @Query("UPDATE expenses SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markExpenseSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpense(expense: BusinessExpense): Long

    @Update
    suspend fun updateExpense(expense: BusinessExpense)

    @Delete
    suspend fun deleteExpense(expense: BusinessExpense)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun hardDeleteExpenseById(id: Long)

    // Per-business cleanup
    @Query("DELETE FROM items WHERE businessId = :businessId")
    suspend fun clearProductsByBusiness(businessId: Long)

    @Query("DELETE FROM customers WHERE businessId = :businessId")
    suspend fun clearPartiesByBusiness(businessId: Long)

    @Query("DELETE FROM sales WHERE businessId = :businessId")
    suspend fun clearSalesByBusiness(businessId: Long)

    @Query("DELETE FROM khata_transactions WHERE businessId = :businessId")
    suspend fun clearKhataTransactionsByBusiness(businessId: Long)

    @Query("DELETE FROM expenses WHERE businessId = :businessId")
    suspend fun clearExpensesByBusiness(businessId: Long)

    // Bulk operations
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllProducts(items: List<ProductItem>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllParties(parties: List<CustomerParty>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllSales(sales: List<SaleInvoice>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllKhataTransactions(txs: List<KhataTransaction>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllExpenses(expenses: List<BusinessExpense>)

    @Query("DELETE FROM items")
    suspend fun clearAllProducts()

    @Query("DELETE FROM customers")
    suspend fun clearAllParties()

    @Query("DELETE FROM sales")
    suspend fun clearAllSales()

    @Query("DELETE FROM sale_items")
    suspend fun clearAllSaleItems()

    @Query("DELETE FROM khata_transactions")
    suspend fun clearAllKhataTransactions()

    @Query("DELETE FROM expenses")
    suspend fun clearAllExpenses()

    // =========================================================================
    // ERP v5 QUERIES: SKU/BARCODE UNIQUENESS, IDEMPOTENCY, PURCHASES, RETURNS,
    // STOCK MOVEMENTS, CASH & BANK, AUDIT LOGS, STAFF ROLES
    // =========================================================================

    @Query("SELECT * FROM items WHERE businessId = :businessId AND isDeleted = 0 AND id != :excludeId AND ((:sku != '' AND LOWER(skuCode) = LOWER(:sku)) OR (:barcode != '' AND LOWER(barcode) = LOWER(:barcode))) LIMIT 1")
    suspend fun findDuplicateSkuOrBarcode(businessId: Long, sku: String, barcode: String, excludeId: Long): ProductItem?

    @Query("SELECT * FROM items WHERE businessId = :businessId AND isDeleted = 0 AND ((:sku != '' AND LOWER(skuCode) = LOWER(:sku)) OR LOWER(name) = LOWER(:name)) LIMIT 1")
    suspend fun findProductInBusinessBySkuOrName(businessId: Long, sku: String, name: String): ProductItem?

    @Query("SELECT * FROM sales WHERE idempotencyKey = :key AND :key != '' LIMIT 1")
    suspend fun getSaleByIdempotencyKey(key: String): SaleInvoice?

    // Purchases
    @Query("SELECT * FROM purchases WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllPurchases(): Flow<List<PurchaseInvoice>>

    @Query("SELECT * FROM purchases WHERE businessId = :businessId AND isDeleted = 0 ORDER BY timestamp DESC")
    fun getPurchasesByBusiness(businessId: Long): Flow<List<PurchaseInvoice>>

    @Query("SELECT * FROM purchases WHERE id = :id LIMIT 1")
    suspend fun getPurchaseById(id: Long): PurchaseInvoice?

    @Query("SELECT * FROM purchases WHERE syncId = :syncId LIMIT 1")
    suspend fun getPurchaseBySyncId(syncId: String): PurchaseInvoice?

    @Query("SELECT * FROM purchases WHERE idempotencyKey = :key AND :key != '' LIMIT 1")
    suspend fun getPurchaseByIdempotencyKey(key: String): PurchaseInvoice?

    @Query("SELECT * FROM purchases WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncPurchases(): List<PurchaseInvoice>

    @Query("UPDATE purchases SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markPurchaseSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE purchases SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markPurchaseSyncFailed(id: Long, error: String)

    @Query("UPDATE purchases SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedPurchasesToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchase(purchase: PurchaseInvoice): Long

    @Update
    suspend fun updatePurchase(purchase: PurchaseInvoice)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseItems(items: List<PurchaseInvoiceItem>)

    @Query("SELECT * FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun getPurchaseItemsSync(purchaseId: Long): List<PurchaseInvoiceItem>

    @Query("SELECT * FROM purchase_items")
    fun getAllPurchaseItems(): Flow<List<PurchaseInvoiceItem>>

    @Query("SELECT * FROM purchase_items WHERE productId = :productId AND remainingQtyForFifo > 0 ORDER BY timestamp ASC, id ASC")
    suspend fun getOpenFifoLotsForProduct(productId: Long): List<PurchaseInvoiceItem>

    @Query("UPDATE purchase_items SET remainingQtyForFifo = :remaining WHERE id = :id")
    suspend fun updatePurchaseItemFifoRemaining(id: Long, remaining: Int)

    // Sale Returns
    @Query("SELECT * FROM sale_returns WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllSaleReturns(): Flow<List<SaleReturn>>

    @Query("SELECT * FROM sale_returns WHERE originalSaleId = :saleId AND isDeleted = 0 ORDER BY timestamp DESC")
    suspend fun getSaleReturnsForSaleSync(saleId: Long): List<SaleReturn>

    @Query("SELECT * FROM sale_returns WHERE syncId = :syncId LIMIT 1")
    suspend fun getSaleReturnBySyncId(syncId: String): SaleReturn?

    @Query("SELECT * FROM sale_returns WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncSaleReturns(): List<SaleReturn>

    @Query("UPDATE sale_returns SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markSaleReturnSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE sale_returns SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markSaleReturnSyncFailed(id: Long, error: String)

    @Query("UPDATE sale_returns SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedSaleReturnsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSaleReturn(ret: SaleReturn): Long

    @Update
    suspend fun updateSaleReturn(ret: SaleReturn)

    // Purchase Returns
    @Query("SELECT * FROM purchase_returns WHERE isDeleted = 0 ORDER BY timestamp DESC")
    fun getAllPurchaseReturns(): Flow<List<PurchaseReturn>>

    @Query("SELECT * FROM purchase_returns WHERE syncId = :syncId LIMIT 1")
    suspend fun getPurchaseReturnBySyncId(syncId: String): PurchaseReturn?

    @Query("SELECT * FROM purchase_returns WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncPurchaseReturns(): List<PurchaseReturn>

    @Query("UPDATE purchase_returns SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markPurchaseReturnSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE purchase_returns SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markPurchaseReturnSyncFailed(id: Long, error: String)

    @Query("UPDATE purchase_returns SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedPurchaseReturnsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPurchaseReturn(ret: PurchaseReturn): Long

    @Update
    suspend fun updatePurchaseReturn(ret: PurchaseReturn)

    // Stock Movements
    @Query("SELECT * FROM stock_movements ORDER BY timestamp DESC, id DESC")
    fun getAllStockMovements(): Flow<List<StockMovement>>

    @Query("SELECT * FROM stock_movements WHERE productId = :productId ORDER BY timestamp DESC, id DESC")
    fun getStockMovementsForProduct(productId: Long): Flow<List<StockMovement>>

    @Query("SELECT * FROM stock_movements WHERE syncId = :syncId LIMIT 1")
    suspend fun getStockMovementBySyncId(syncId: String): StockMovement?

    @Query("SELECT * FROM stock_movements WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncStockMovements(): List<StockMovement>

    @Query("UPDATE stock_movements SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markStockMovementSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE stock_movements SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markStockMovementSyncFailed(id: Long, error: String)

    @Query("UPDATE stock_movements SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedStockMovementsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStockMovement(movement: StockMovement): Long

    @Update
    suspend fun updateStockMovement(movement: StockMovement)

    // Cash & Bank Accounts and Transactions
    @Query("SELECT * FROM cash_bank_accounts WHERE isDeleted = 0 ORDER BY isDefault DESC, id ASC")
    fun getAllCashBankAccounts(): Flow<List<CashBankAccount>>

    @Query("SELECT * FROM cash_bank_accounts WHERE businessId = :businessId AND isDeleted = 0 ORDER BY isDefault DESC, id ASC")
    suspend fun getCashBankAccountsForBusinessSync(businessId: Long): List<CashBankAccount>

    @Query("SELECT * FROM cash_bank_accounts WHERE id = :id LIMIT 1")
    suspend fun getCashBankAccountById(id: Long): CashBankAccount?

    @Query("SELECT * FROM cash_bank_accounts WHERE syncId = :syncId LIMIT 1")
    suspend fun getCashBankAccountBySyncId(syncId: String): CashBankAccount?

    @Query("SELECT * FROM cash_bank_accounts WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncCashBankAccounts(): List<CashBankAccount>

    @Query("UPDATE cash_bank_accounts SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markCashBankAccountSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE cash_bank_accounts SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markCashBankAccountSyncFailed(id: Long, error: String)

    @Query("UPDATE cash_bank_accounts SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedCashBankAccountsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashBankAccount(account: CashBankAccount): Long

    @Update
    suspend fun updateCashBankAccount(account: CashBankAccount)

    @Query("SELECT * FROM cash_bank_transactions WHERE isDeleted = 0 ORDER BY timestamp DESC, id DESC")
    fun getAllCashBankTransactions(): Flow<List<CashBankTransaction>>

    @Query("SELECT * FROM cash_bank_transactions WHERE syncId = :syncId LIMIT 1")
    suspend fun getCashBankTransactionBySyncId(syncId: String): CashBankTransaction?

    @Query("SELECT * FROM cash_bank_transactions WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncCashBankTransactions(): List<CashBankTransaction>

    @Query("UPDATE cash_bank_transactions SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markCashBankTransactionSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE cash_bank_transactions SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markCashBankTransactionSyncFailed(id: Long, error: String)

    @Query("UPDATE cash_bank_transactions SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedCashBankTransactionsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCashBankTransaction(tx: CashBankTransaction): Long

    @Update
    suspend fun updateCashBankTransaction(tx: CashBankTransaction)

    // Audit Logs
    @Query("SELECT * FROM audit_logs ORDER BY timestamp DESC, id DESC")
    fun getAllAuditLogs(): Flow<List<AuditLog>>

    @Query("SELECT * FROM audit_logs WHERE syncId = :syncId LIMIT 1")
    suspend fun getAuditLogBySyncId(syncId: String): AuditLog?

    @Query("SELECT * FROM audit_logs WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncAuditLogs(): List<AuditLog>

    @Query("UPDATE audit_logs SET syncStatus = :status, lastSyncError = '', retryCount = 0 WHERE id = :id")
    suspend fun markAuditLogSyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE audit_logs SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE id = :id")
    suspend fun markAuditLogSyncFailed(id: Long, error: String)

    @Query("UPDATE audit_logs SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedAuditLogsToPending()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAuditLog(log: AuditLog): Long

    @Update
    suspend fun updateAuditLog(log: AuditLog)

    // Staff Roles
    @Query("SELECT * FROM staff_roles ORDER BY roleName ASC")
    fun getAllStaffRoles(): Flow<List<StaffRoleProfile>>

    @Query("SELECT * FROM staff_roles ORDER BY roleName ASC")
    suspend fun getAllStaffRolesSync(): List<StaffRoleProfile>

    @Query("SELECT * FROM staff_roles WHERE roleName = :roleName LIMIT 1")
    suspend fun getStaffRoleByName(roleName: String): StaffRoleProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStaffRole(role: StaffRoleProfile)

    // Business Diary & Reminders
    @Query("SELECT * FROM diary_entries WHERE businessId = :businessId AND isDeleted = 0 ORDER BY isCompleted ASC, COALESCE(reminderTimestamp, entryTimestamp) ASC, updatedAt DESC")
    fun getDiaryEntriesByBusiness(businessId: Long): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diary_entries WHERE isDeleted = 0 ORDER BY updatedAt DESC")
    fun getAllDiaryEntries(): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diary_entries WHERE isDeleted = 1 ORDER BY deletedAt DESC")
    fun getDeletedDiaryEntries(): Flow<List<DiaryEntry>>

    @Query("SELECT * FROM diary_entries")
    suspend fun getAllDiaryEntriesSync(): List<DiaryEntry>

    @Query("SELECT * FROM diary_entries WHERE businessId = :businessId AND isDeleted = 0")
    suspend fun getDiaryEntriesByBusinessSync(businessId: Long): List<DiaryEntry>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllDiaryEntries(entries: List<DiaryEntry>)

    @Query("DELETE FROM diary_entries")
    suspend fun clearAllDiaryEntries()

    @Query("DELETE FROM diary_entries WHERE businessId = :businessId")
    suspend fun clearDiaryEntriesByBusiness(businessId: Long)

    @Query("SELECT * FROM diary_entries WHERE id = :id LIMIT 1")
    suspend fun getDiaryEntryById(id: Long): DiaryEntry?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDiaryEntry(entry: DiaryEntry): Long

    @Update
    suspend fun updateDiaryEntry(entry: DiaryEntry)

    @Query("SELECT * FROM purchases")
    suspend fun getAllPurchasesSync(): List<PurchaseInvoice>

    @Query("SELECT * FROM sale_returns")
    suspend fun getAllSaleReturnsSync(): List<SaleReturn>

    @Query("SELECT * FROM purchase_returns")
    suspend fun getAllPurchaseReturnsSync(): List<PurchaseReturn>

    @Query("SELECT * FROM stock_movements")
    suspend fun getAllStockMovementsSync(): List<StockMovement>

    @Query("SELECT * FROM cash_bank_accounts")
    suspend fun getAllCashBankAccountsSync(): List<CashBankAccount>

    @Query("SELECT * FROM cash_bank_transactions")
    suspend fun getAllCashBankTransactionsSync(): List<CashBankTransaction>

    @Query("SELECT * FROM audit_logs")
    suspend fun getAllAuditLogsSync(): List<AuditLog>

    @Query("SELECT * FROM diary_entries WHERE syncId = :syncId LIMIT 1")
    suspend fun getDiaryEntryBySyncId(syncId: String): DiaryEntry?

    @Query("SELECT * FROM diary_entries WHERE syncStatus IN ('PENDING', 'FAILED')")
    suspend fun getPendingSyncDiaryEntries(): List<DiaryEntry>

    @Query("UPDATE diary_entries SET syncStatus = :status WHERE id = :id")
    suspend fun markDiaryEntrySyncStatus(id: Long, status: String = SyncStatus.SYNCED)

    @Query("UPDATE diary_entries SET syncStatus = 'FAILED' WHERE id = :id")
    suspend fun markDiaryEntrySyncFailed(id: Long)

    @Query("UPDATE diary_entries SET syncStatus = 'PENDING' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedDiaryEntriesToPending()

    @Query("DELETE FROM diary_entries WHERE id = :id")
    suspend fun deleteDiaryEntryById(id: Long)

    // =========================================================================
    // DEDUPLICATION, NATURAL-KEY MATCHING & IDEMPOTENT BACKUP/RESTORE QUERIES
    // =========================================================================

    @Query("SELECT * FROM businesses WHERE LOWER(TRIM(name)) = LOWER(TRIM(:name)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getBusinessByName(name: String): BusinessProfile?

    @Query("SELECT * FROM items WHERE businessId = :businessId AND ((:sku != '' AND LOWER(TRIM(skuCode)) = LOWER(TRIM(:sku))) OR (:barcode != '' AND LOWER(TRIM(barcode)) = LOWER(TRIM(:barcode)))) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getProductBySkuOrBarcodeIncludingDeleted(businessId: Long, sku: String, barcode: String): ProductItem?

    @Query("SELECT * FROM items WHERE businessId = :businessId AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getProductByNameIncludingDeleted(businessId: Long, name: String): ProductItem?

    @Query("SELECT * FROM customers WHERE businessId = :businessId AND partyType = :partyType AND LOWER(TRIM(name)) = LOWER(TRIM(:name)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getPartyByNaturalKeyIncludingDeleted(businessId: Long, partyType: String, name: String): CustomerParty?

    @Query("SELECT * FROM sales WHERE businessId = :businessId AND ((:idempotencyKey != '' AND idempotencyKey = :idempotencyKey) OR (LOWER(TRIM(invoiceNumber)) = LOWER(TRIM(:invoiceNumber)) AND ABS(grandTotal - :grandTotal) < 0.01 AND ABS(timestamp - :timestamp) <= 60000)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getSaleByNaturalKeyIncludingDeleted(businessId: Long, idempotencyKey: String, invoiceNumber: String, grandTotal: Double, timestamp: Long): SaleInvoice?

    @Query("SELECT * FROM sale_items")
    suspend fun getAllSaleItemsSync(): List<SaleInvoiceItem>

    @Query("DELETE FROM sale_items WHERE saleId IN (SELECT id FROM sales WHERE businessId = :businessId)")
    suspend fun clearSaleItemsByBusiness(businessId: Long)

    @Query("UPDATE sale_items SET saleId = :newSaleId, saleSyncId = :saleSyncId WHERE saleId = :oldSaleId")
    suspend fun repointSaleItemsSaleId(oldSaleId: Long, newSaleId: Long, saleSyncId: String)

    @Query("SELECT * FROM khata_transactions WHERE businessId = :businessId AND partyId = :partyId AND transactionType = :transactionType AND ABS(amount - :amount) < 0.01 AND ABS(timestamp - :timestamp) <= 5000 AND TRIM(note) = TRIM(:note) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getKhataTxByNaturalKeyIncludingDeleted(businessId: Long, partyId: Long, transactionType: String, amount: Double, timestamp: Long, note: String): KhataTransaction?

    @Query("SELECT * FROM expenses WHERE businessId = :businessId AND LOWER(TRIM(category)) = LOWER(TRIM(:category)) AND ABS(amount - :amount) < 0.01 AND ABS(timestamp - :timestamp) <= 5000 AND TRIM(note) = TRIM(:note) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getExpenseByNaturalKeyIncludingDeleted(businessId: Long, category: String, amount: Double, timestamp: Long, note: String): BusinessExpense?

    @Query("SELECT * FROM diary_entries WHERE businessId = :businessId AND LOWER(TRIM(title)) = LOWER(TRIM(:title)) AND ABS(entryTimestamp - :entryTimestamp) <= 5000 AND TRIM(content) = TRIM(:content) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getDiaryEntryByNaturalKeyIncludingDeleted(businessId: Long, title: String, entryTimestamp: Long, content: String): DiaryEntry?

    @Query("SELECT * FROM purchases WHERE businessId = :businessId AND ((:idempotencyKey != '' AND idempotencyKey = :idempotencyKey) OR (LOWER(TRIM(invoiceNumber)) = LOWER(TRIM(:invoiceNumber)) AND ABS(grandTotal - :grandTotal) < 0.01 AND ABS(timestamp - :timestamp) <= 60000)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getPurchaseByNaturalKeyIncludingDeleted(businessId: Long, idempotencyKey: String, invoiceNumber: String, grandTotal: Double, timestamp: Long): PurchaseInvoice?

    @Query("SELECT * FROM purchase_items")
    suspend fun getAllPurchaseItemsSync(): List<PurchaseInvoiceItem>

    @Query("DELETE FROM purchase_items WHERE purchaseId = :purchaseId")
    suspend fun deletePurchaseItems(purchaseId: Long)

    @Query("UPDATE purchase_items SET purchaseId = :newPurchaseId, purchaseSyncId = :purchaseSyncId WHERE purchaseId = :oldPurchaseId")
    suspend fun repointPurchaseItemsPurchaseId(oldPurchaseId: Long, newPurchaseId: Long, purchaseSyncId: String)

    @Query("SELECT * FROM sale_returns WHERE businessId = :businessId AND LOWER(TRIM(returnNumber)) = LOWER(TRIM(:returnNumber)) AND ABS(timestamp - :timestamp) <= 60000 ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getSaleReturnByNaturalKey(businessId: Long, returnNumber: String, timestamp: Long): SaleReturn?

    @Query("SELECT * FROM purchase_returns WHERE businessId = :businessId AND LOWER(TRIM(returnNumber)) = LOWER(TRIM(:returnNumber)) AND ABS(timestamp - :timestamp) <= 60000 ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getPurchaseReturnByNaturalKey(businessId: Long, returnNumber: String, timestamp: Long): PurchaseReturn?

    @Query("SELECT * FROM stock_movements WHERE businessId = :businessId AND productId = :productId AND movementType = :movementType AND previousQty = :previousQty AND newQty = :newQty AND ABS(timestamp - :timestamp) <= 5000 ORDER BY id ASC LIMIT 1")
    suspend fun getStockMovementByNaturalKey(businessId: Long, productId: Long, movementType: String, previousQty: Int, newQty: Int, timestamp: Long): StockMovement?

    @Query("SELECT * FROM cash_bank_accounts WHERE businessId = :businessId AND accountType = :accountType AND LOWER(TRIM(accountName)) = LOWER(TRIM(:accountName)) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getCashBankAccountByNaturalKey(businessId: Long, accountType: String, accountName: String): CashBankAccount?

    @Query("SELECT * FROM cash_bank_transactions WHERE businessId = :businessId AND accountId = :accountId AND txType = :txType AND ABS(amount - :amount) < 0.01 AND ABS(timestamp - :timestamp) <= 5000 AND TRIM(note) = TRIM(:note) ORDER BY isDeleted ASC, id ASC LIMIT 1")
    suspend fun getCashBankTxByNaturalKey(businessId: Long, accountId: Long, txType: String, amount: Double, timestamp: Long, note: String): CashBankTransaction?

    @Query("DELETE FROM purchases WHERE id = :id")
    suspend fun hardDeletePurchaseById(id: Long)

    @Query("DELETE FROM sale_returns WHERE id = :id")
    suspend fun hardDeleteSaleReturnById(id: Long)

    @Query("DELETE FROM purchase_returns WHERE id = :id")
    suspend fun hardDeletePurchaseReturnById(id: Long)

    @Query("DELETE FROM stock_movements WHERE id = :id")
    suspend fun hardDeleteStockMovementById(id: Long)

    @Query("DELETE FROM cash_bank_accounts WHERE id = :id")
    suspend fun hardDeleteCashBankAccountById(id: Long)

    @Query("DELETE FROM cash_bank_transactions WHERE id = :id")
    suspend fun hardDeleteCashBankTxById(id: Long)

    @Query("DELETE FROM audit_logs WHERE id = :id")
    suspend fun hardDeleteAuditLogById(id: Long)

    // Clean up legacy seed / test accounts without touching any user-created records
    @Query("DELETE FROM customers WHERE syncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedParties(): Int

    @Query("DELETE FROM khata_transactions WHERE syncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedKhataTxs(): Int

    @Query("DELETE FROM expenses WHERE syncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedExpenses(): Int

    @Query("DELETE FROM sale_items WHERE saleSyncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedSaleItems(): Int

    @Query("DELETE FROM sales WHERE syncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedSales(): Int

    @Query("DELETE FROM items WHERE syncId LIKE 'seed_%'")
    suspend fun hardDeleteSeedProducts(): Int

    @Query(
        "DELETE FROM cash_bank_accounts " +
            "WHERE syncId LIKE 'cba_bank_%' " +
            "AND accountName = 'Main Bank Account' " +
            "AND bankName = 'Business Bank' " +
            "AND ABS(openingBalance) < 0.001 " +
            "AND ABS(currentBalance) < 0.001 " +
            "AND id NOT IN (SELECT DISTINCT accountId FROM cash_bank_transactions)"
    )
    suspend fun hardDeleteUntouchedDefaultBankAccounts(): Int

    // =========================================================================
    // DELETION TOMBSTONES & CASCADE / ORPHAN CLEANUP FOR PERMANENT DELETION
    // =========================================================================

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstone(tombstone: DeletionTombstone)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTombstones(tombstones: List<DeletionTombstone>)

    @Query("SELECT * FROM deletion_tombstones WHERE syncId = :syncId LIMIT 1")
    suspend fun getTombstoneBySyncId(syncId: String): DeletionTombstone?

    @Query("SELECT * FROM deletion_tombstones ORDER BY deletedAt DESC")
    suspend fun getAllTombstonesSync(): List<DeletionTombstone>

    @Query("SELECT * FROM deletion_tombstones ORDER BY deletedAt DESC")
    fun getAllTombstones(): Flow<List<DeletionTombstone>>

    @Query("SELECT * FROM deletion_tombstones WHERE syncStatus IN ('PENDING', 'FAILED') ORDER BY deletedAt ASC")
    suspend fun getPendingTombstones(): List<DeletionTombstone>

    @Query("UPDATE deletion_tombstones SET syncStatus = 'SYNCED', lastSyncError = '', retryCount = 0 WHERE syncId = :syncId")
    suspend fun markTombstoneSynced(syncId: String)

    @Query("UPDATE deletion_tombstones SET syncStatus = 'FAILED', lastSyncError = :error, retryCount = retryCount + 1 WHERE syncId = :syncId")
    suspend fun markTombstoneFailed(syncId: String, error: String)

    @Query("UPDATE deletion_tombstones SET syncStatus = 'PENDING', retryCount = 0, lastSyncError = '' WHERE syncStatus = 'FAILED'")
    suspend fun resetFailedTombstonesToPending()

    @Query("DELETE FROM deletion_tombstones WHERE expiresAt > 0 AND expiresAt < :now AND syncStatus = 'SYNCED'")
    suspend fun purgeExpiredSyncedTombstonesBefore(now: Long): Int

    // Child / FK / conflict cleanup for permanent deletion and deleteBusiness
    @Query("DELETE FROM purchases WHERE businessId = :businessId")
    suspend fun clearPurchasesByBusiness(businessId: Long)

    @Query("DELETE FROM purchase_items WHERE businessId = :businessId")
    suspend fun clearPurchaseItemsByBusiness(businessId: Long)

    @Query("DELETE FROM sale_returns WHERE businessId = :businessId")
    suspend fun clearSaleReturnsByBusiness(businessId: Long)

    @Query("DELETE FROM purchase_returns WHERE businessId = :businessId")
    suspend fun clearPurchaseReturnsByBusiness(businessId: Long)

    @Query("DELETE FROM stock_movements WHERE businessId = :businessId")
    suspend fun clearStockMovementsByBusiness(businessId: Long)

    @Query("DELETE FROM cash_bank_accounts WHERE businessId = :businessId")
    suspend fun clearCashBankAccountsByBusiness(businessId: Long)

    @Query("DELETE FROM cash_bank_transactions WHERE businessId = :businessId")
    suspend fun clearCashBankTransactionsByBusiness(businessId: Long)

    @Query("DELETE FROM audit_logs WHERE businessId = :businessId")
    suspend fun clearAuditLogsByBusiness(businessId: Long)

    @Query("DELETE FROM sync_conflicts WHERE syncId = :syncId")
    suspend fun deleteConflictsBySyncId(syncId: String)

    @Query("DELETE FROM sync_conflicts WHERE entityType = 'BUSINESS' AND localEntityId = :businessId")
    suspend fun clearBusinessConflicts(businessId: Long)

    @Query("UPDATE khata_transactions SET referenceInvoiceId = NULL WHERE referenceInvoiceId = :saleId")
    suspend fun detachKhataRefBySaleId(saleId: Long)

    @Query("UPDATE purchases SET supplierId = NULL WHERE supplierId = :partyId")
    suspend fun detachPurchasesBySupplierId(partyId: Long)

    @Query("UPDATE sales SET customerId = NULL WHERE customerId = :partyId")
    suspend fun detachSalesByCustomerId(partyId: Long)

    @Query("UPDATE diary_entries SET partyId = NULL WHERE partyId = :partyId")
    suspend fun detachDiaryByPartyId(partyId: Long)

    @Query("DELETE FROM businesses WHERE syncId = :syncId")
    suspend fun hardDeleteBusinessBySyncId(syncId: String)

    @Query("DELETE FROM items WHERE syncId = :syncId")
    suspend fun hardDeleteProductBySyncId(syncId: String)

    @Query("DELETE FROM customers WHERE syncId = :syncId")
    suspend fun hardDeletePartyBySyncId(syncId: String)

    @Query("DELETE FROM sale_items WHERE saleSyncId = :saleSyncId OR saleId IN (SELECT id FROM sales WHERE syncId = :saleSyncId)")
    suspend fun deleteSaleItemsBySaleSyncId(saleSyncId: String)

    @Query("DELETE FROM sales WHERE syncId = :syncId")
    suspend fun hardDeleteSaleBySyncId(syncId: String)

    @Query("DELETE FROM khata_transactions WHERE syncId = :syncId")
    suspend fun hardDeleteKhataTransactionBySyncId(syncId: String)

    @Query("DELETE FROM expenses WHERE syncId = :syncId")
    suspend fun hardDeleteExpenseBySyncId(syncId: String)

    @Query("DELETE FROM diary_entries WHERE syncId = :syncId")
    suspend fun hardDeleteDiaryEntryBySyncId(syncId: String)

    @Query("DELETE FROM purchase_items WHERE purchaseSyncId = :purchaseSyncId OR purchaseId IN (SELECT id FROM purchases WHERE syncId = :purchaseSyncId)")
    suspend fun deletePurchaseItemsByPurchaseSyncId(purchaseSyncId: String)

    @Query("DELETE FROM purchases WHERE syncId = :syncId")
    suspend fun hardDeletePurchaseBySyncId(syncId: String)

    @Query("DELETE FROM sale_returns WHERE syncId = :syncId")
    suspend fun hardDeleteSaleReturnBySyncId(syncId: String)

    @Query("DELETE FROM purchase_returns WHERE syncId = :syncId")
    suspend fun hardDeletePurchaseReturnBySyncId(syncId: String)

    @Query("SELECT * FROM items WHERE isDeleted = 1")
    suspend fun getDeletedProductsSync(): List<ProductItem>

    @Query("SELECT * FROM customers WHERE isDeleted = 1")
    suspend fun getDeletedPartiesSync(): List<CustomerParty>

    @Query("SELECT * FROM sales WHERE isDeleted = 1")
    suspend fun getDeletedSalesSync(): List<SaleInvoice>

    @Query("SELECT * FROM khata_transactions WHERE isDeleted = 1")
    suspend fun getDeletedKhataTransactionsSync(): List<KhataTransaction>

    @Query("SELECT * FROM expenses WHERE isDeleted = 1")
    suspend fun getDeletedExpensesSync(): List<BusinessExpense>

    @Query("SELECT * FROM diary_entries WHERE isDeleted = 1")
    suspend fun getDeletedDiaryEntriesSync(): List<DiaryEntry>
}
