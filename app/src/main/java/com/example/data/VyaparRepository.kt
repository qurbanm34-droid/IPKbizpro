package com.example.data

import androidx.room.withTransaction
import com.example.data.cloud.AutoConflictResolver
import com.example.data.cloud.CloudConflictCodec
import com.example.data.cloud.ConflictResolutionOutcome
import com.example.data.cloud.SyncConflictResolutionPolicy
import com.example.data.dao.VyaparDao
import kotlin.math.abs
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
import com.example.util.ErpConfig
import com.example.util.MoneyMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

object SeedDataSanitizer {
    fun isLegacySeedSyncId(syncId: String?): Boolean {
        val clean = syncId?.trim().orEmpty()
        return clean.startsWith("seed_", ignoreCase = true)
    }

    fun isUntouchedPlaceholderBank(account: CashBankAccount): Boolean {
        return account.syncId.startsWith("cba_bank_", ignoreCase = true) &&
            account.accountType == CashBankAccount.TYPE_BANK &&
            account.accountName.trim().equals("Main Bank Account", ignoreCase = true) &&
            account.bankName.trim().equals("Business Bank", ignoreCase = true) &&
            abs(account.openingBalance) < 0.001 &&
            abs(account.currentBalance) < 0.001
    }

    fun filterBackupContent(content: BackupContent): BackupContent {
        val cleanSales = content.sales.filterNot { isLegacySeedSyncId(it.syncId) }
        val cleanSaleIds = cleanSales.map { it.id }.toSet()
        return content.copy(
            products = content.products.filterNot { isLegacySeedSyncId(it.syncId) },
            parties = content.parties.filterNot { isLegacySeedSyncId(it.syncId) },
            sales = cleanSales,
            saleItems = content.saleItems.filterNot {
                isLegacySeedSyncId(it.saleSyncId) || (it.saleSyncId.isBlank() && it.saleId !in cleanSaleIds)
            },
            transactions = content.transactions.filterNot { isLegacySeedSyncId(it.syncId) },
            expenses = content.expenses.filterNot { isLegacySeedSyncId(it.syncId) },
            cashBankAccounts = content.cashBankAccounts.filterNot { isUntouchedPlaceholderBank(it) }
        )
    }
}

enum class TrashItemType(val label: String) {
    PARTY("Customer / Supplier"),
    KHATA_TX("Khata Entry"),
    SALE("Sale Invoice"),
    PRODUCT("Product / Stock"),
    EXPENSE("Expense"),
    BUSINESS("Business"),
    DIARY("Diary Note")
}

data class TrashEntry(
    val type: TrashItemType,
    val localId: Long,
    val syncId: String,
    val title: String,
    val subtitle: String,
    val amountDisplay: String,
    val deletedByDeviceName: String,
    val deletedByRole: String,
    val deletedAt: Long,
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val isDeletedByPrimaryAdmin: Boolean = false
)

class VyaparRepository(
    private val dao: VyaparDao,
    private val db: AppDatabase? = null
) {

    val erpHelper = ErpRepositoryHelper(dao, db)
    private val cloudUpsertMutex = Mutex()

    private suspend fun <T> runAtomic(block: suspend () -> T): T {
        return if (db != null) {
            db.withTransaction { block() }
        } else {
            block()
        }
    }

    private suspend fun emitDeletionTombstone(
        syncId: String,
        entityType: String,
        businessId: Long,
        businessSyncId: String,
        auth: DeviceAuthInfo?,
        userId: String,
        summaryLabel: String = ""
    ) {
        if (syncId.isBlank()) return
        val now = System.currentTimeMillis()
        dao.insertTombstone(
            DeletionTombstone(
                syncId = syncId,
                entityType = entityType,
                businessSyncId = businessSyncId.ifBlank { resolveBusinessSyncId(businessId) },
                deletedByDeviceId = auth?.deviceId.orEmpty(),
                deletedByUserId = userId,
                deletedByName = DeleterAuditFormatter.resolveUserLabel(auth),
                deletedAt = now,
                updatedAt = now,
                expiresAt = 0L,
                syncStatus = SyncStatus.PENDING
            )
        )
        dao.deleteConflictsBySyncId(syncId)
        erpHelper.recordAudit(
            businessId = businessId,
            action = "PERMANENT_DELETE",
            recordType = entityType,
            previousValue = summaryLabel.ifBlank { syncId },
            newValue = "PERMANENTLY_DELETED (tombstone=$syncId)",
            auth = auth,
            actorRole = auth?.roleDisplayLabel ?: ErpConfig.ROLE_OWNER,
            userId = userId
        )
    }

    private fun resolveCreatorUserName(auth: DeviceAuthInfo?): String =
        if (auth != null) DeleterAuditFormatter.resolveUserNameOnly(auth) else ""

    private fun resolveCreatorGmail(auth: DeviceAuthInfo?): String =
        if (auth != null) DeleterAuditFormatter.resolveGmail(auth) else ""

    private fun resolveCreatorModel(auth: DeviceAuthInfo?): String =
        if (auth != null) DeleterAuditFormatter.resolveDeviceModel(auth) else ""

    val pendingSyncCount: Flow<Int> = dao.observePendingSyncCount()
    val failedSyncCount: Flow<Int> = dao.observeFailedSyncCount()
    val unresolvedConflicts: Flow<List<SyncConflict>> = dao.observeUnresolvedConflicts()
    val conflictCount: Flow<Int> = dao.observeConflictCount()

    // ERP v5 Flows
    val allPurchases: Flow<List<PurchaseInvoice>> = dao.getAllPurchases()
    val allPurchaseItems: Flow<List<PurchaseInvoiceItem>> = dao.getAllPurchaseItems()
    val allSaleReturns: Flow<List<SaleReturn>> = dao.getAllSaleReturns()
    val allPurchaseReturns: Flow<List<PurchaseReturn>> = dao.getAllPurchaseReturns()
    val allStockMovements: Flow<List<StockMovement>> = dao.getAllStockMovements()
    val allCashBankAccounts: Flow<List<CashBankAccount>> = dao.getAllCashBankAccounts()
    val allCashBankTransactions: Flow<List<CashBankTransaction>> = dao.getAllCashBankTransactions()
    val allAuditLogs: Flow<List<AuditLog>> = dao.getAllAuditLogs()
    val allStaffRoles: Flow<List<StaffRoleProfile>> = dao.getAllStaffRoles()

    suspend fun saveStaffRole(role: StaffRoleProfile) = dao.insertStaffRole(role)
    suspend fun insertCashBankAccount(acc: CashBankAccount): Long {
        val now = System.currentTimeMillis()
        val bSync = acc.businessSyncId.ifBlank { resolveBusinessSyncId(acc.businessId) }
        return dao.insertCashBankAccount(
            acc.copy(
                businessSyncId = bSync,
                createdAt = now,
                updatedAt = now,
                syncStatus = SyncStatus.PENDING
            )
        )
    }
    suspend fun getAllBusinessesSnapshot(): List<BusinessProfile> = dao.getAllBusinessesSync()
    suspend fun getPurchaseItemsSync(purchaseId: Long) = dao.getPurchaseItemsSync(purchaseId)

    // =========================================================================
    // STARTUP MIGRATION BACKFILL & DEDUPLICATION SAFETY
    // =========================================================================
    suspend fun backfillMissingSyncIds() = cloudUpsertMutex.withLock {
        backfillMissingSyncIdsInternal()
    }

    suspend fun deduplicateLocalRecordsIfNeeded(): Int = cloudUpsertMutex.withLock {
        deduplicateLocalRecordsInternal()
    }

    private suspend fun backfillMissingSyncIdsInternal() {
        deduplicateLocalRecordsInternal()
        val now = System.currentTimeMillis()
        val businesses = dao.getAllBusinessesSync()
        val bizSyncMap = mutableMapOf<Long, String>()

        for (biz in businesses) {
            val sId = biz.syncId.ifBlank { "biz_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            bizSyncMap[biz.id] = sId
            if (biz.syncId.isBlank() || biz.updatedAt == 0L) {
                dao.updateBusiness(
                    biz.copy(
                        syncId = sId,
                        updatedAt = if (biz.updatedAt == 0L) biz.createdAt.takeIf { it > 0L } ?: now else biz.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val products = dao.getAllProductsSync()
        val productSyncMap = mutableMapOf<Long, String>()
        for (p in products) {
            val sId = p.syncId.ifBlank { "prd_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (p.businessSyncId.isBlank() || p.businessSyncId == "biz_default") {
                bizSyncMap[p.businessId] ?: p.businessSyncId
            } else {
                p.businessSyncId
            }
            productSyncMap[p.id] = sId
            if (p.syncId.isBlank() || (bSync.isNotBlank() && bSync != p.businessSyncId)) {
                dao.updateProduct(
                    p.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val parties = dao.getAllPartiesSync()
        val partySyncMap = mutableMapOf<Long, String>()
        for (party in parties) {
            val sId = party.syncId.ifBlank { "pty_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (party.businessSyncId.isBlank() || party.businessSyncId == "biz_default") {
                bizSyncMap[party.businessId] ?: party.businessSyncId
            } else {
                party.businessSyncId
            }
            partySyncMap[party.id] = sId
            if (party.syncId.isBlank() || party.updatedAt == 0L || (bSync.isNotBlank() && bSync != party.businessSyncId)) {
                dao.updateParty(
                    party.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (party.updatedAt == 0L) party.lastTransactionDate.takeIf { it > 0L } ?: now else party.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val sales = dao.getAllSalesSync()
        val saleSyncMap = mutableMapOf<Long, String>()
        for (sale in sales) {
            val sId = sale.syncId.ifBlank { "sal_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (sale.businessSyncId.isBlank() || sale.businessSyncId == "biz_default") {
                bizSyncMap[sale.businessId] ?: sale.businessSyncId
            } else {
                sale.businessSyncId
            }
            val cSync = if (sale.customerId != null && sale.customerSyncId.isBlank()) partySyncMap[sale.customerId] ?: "" else sale.customerSyncId
            saleSyncMap[sale.id] = sId
            if (sale.syncId.isBlank() || sale.updatedAt == 0L || (bSync.isNotBlank() && bSync != sale.businessSyncId) || cSync != sale.customerSyncId) {
                dao.updateSale(
                    sale.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        customerSyncId = cSync,
                        updatedAt = if (sale.updatedAt == 0L) sale.timestamp else sale.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val txs = dao.getAllKhataTransactionsSync()
        for (tx in txs) {
            val sId = tx.syncId.ifBlank { "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (tx.businessSyncId.isBlank() || tx.businessSyncId == "biz_default") {
                bizSyncMap[tx.businessId] ?: tx.businessSyncId
            } else {
                tx.businessSyncId
            }
            val pSync = tx.partySyncId.ifBlank { partySyncMap[tx.partyId] ?: "" }
            if (tx.syncId.isBlank() || tx.updatedAt == 0L || (bSync.isNotBlank() && bSync != tx.businessSyncId) || (pSync.isNotBlank() && tx.partySyncId.isBlank())) {
                dao.updateKhataTransaction(
                    tx.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        partySyncId = pSync,
                        updatedAt = if (tx.updatedAt == 0L) tx.timestamp else tx.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val expenses = dao.getAllExpensesSync()
        for (exp in expenses) {
            val sId = exp.syncId.ifBlank { "exp_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (exp.businessSyncId.isBlank() || exp.businessSyncId == "biz_default") {
                bizSyncMap[exp.businessId] ?: exp.businessSyncId
            } else {
                exp.businessSyncId
            }
            if (exp.syncId.isBlank() || exp.updatedAt == 0L || (bSync.isNotBlank() && bSync != exp.businessSyncId)) {
                dao.updateExpense(
                    exp.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (exp.updatedAt == 0L) exp.timestamp else exp.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val purchases = dao.getAllPurchasesSync()
        for (pur in purchases) {
            val sId = pur.syncId.ifBlank { "pur_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (pur.businessSyncId.isBlank() || pur.businessSyncId == "biz_default") {
                bizSyncMap[pur.businessId] ?: pur.businessSyncId
            } else {
                pur.businessSyncId
            }
            val supSync = if (pur.supplierId != null && pur.supplierSyncId.isBlank()) partySyncMap[pur.supplierId] ?: "" else pur.supplierSyncId
            if (pur.syncId.isBlank() || pur.updatedAt == 0L || (bSync.isNotBlank() && bSync != pur.businessSyncId) || supSync != pur.supplierSyncId) {
                dao.updatePurchase(
                    pur.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        supplierSyncId = supSync,
                        updatedAt = if (pur.updatedAt == 0L) pur.timestamp else pur.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val saleReturns = dao.getAllSaleReturnsSync()
        for (ret in saleReturns) {
            val sId = ret.syncId.ifBlank { "srt_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (ret.businessSyncId.isBlank() || ret.businessSyncId == "biz_default") {
                bizSyncMap[ret.businessId] ?: ret.businessSyncId
            } else {
                ret.businessSyncId
            }
            if (ret.syncId.isBlank() || ret.updatedAt == 0L || (bSync.isNotBlank() && bSync != ret.businessSyncId)) {
                dao.updateSaleReturn(
                    ret.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (ret.updatedAt == 0L) ret.timestamp else ret.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val purchaseReturns = dao.getAllPurchaseReturnsSync()
        for (ret in purchaseReturns) {
            val sId = ret.syncId.ifBlank { "prt_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (ret.businessSyncId.isBlank() || ret.businessSyncId == "biz_default") {
                bizSyncMap[ret.businessId] ?: ret.businessSyncId
            } else {
                ret.businessSyncId
            }
            if (ret.syncId.isBlank() || ret.updatedAt == 0L || (bSync.isNotBlank() && bSync != ret.businessSyncId)) {
                dao.updatePurchaseReturn(
                    ret.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (ret.updatedAt == 0L) ret.timestamp else ret.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val movements = dao.getAllStockMovementsSync()
        for (mv in movements) {
            val sId = mv.syncId.ifBlank { "smv_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (mv.businessSyncId.isBlank() || mv.businessSyncId == "biz_default") {
                bizSyncMap[mv.businessId] ?: mv.businessSyncId
            } else {
                mv.businessSyncId
            }
            val pSync = mv.productSyncId.ifBlank { productSyncMap[mv.productId] ?: "" }
            if (mv.syncId.isBlank() || mv.timestamp == 0L || (bSync.isNotBlank() && bSync != mv.businessSyncId) || (pSync.isNotBlank() && mv.productSyncId.isBlank())) {
                dao.updateStockMovement(
                    mv.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        productSyncId = pSync,
                        timestamp = if (mv.timestamp == 0L) now else mv.timestamp,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val cashAccounts = dao.getAllCashBankAccountsSync()
        val accountSyncMap = mutableMapOf<Long, String>()
        for (acc in cashAccounts) {
            val sId = acc.syncId.ifBlank { "acc_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (acc.businessSyncId.isBlank() || acc.businessSyncId == "biz_default") {
                bizSyncMap[acc.businessId] ?: acc.businessSyncId
            } else {
                acc.businessSyncId
            }
            accountSyncMap[acc.id] = sId
            if (acc.syncId.isBlank() || acc.updatedAt == 0L || (bSync.isNotBlank() && bSync != acc.businessSyncId)) {
                dao.updateCashBankAccount(
                    acc.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (acc.updatedAt == 0L) acc.createdAt.takeIf { it > 0L } ?: now else acc.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val cashTxs = dao.getAllCashBankTransactionsSync()
        for (ctx in cashTxs) {
            val sId = ctx.syncId.ifBlank { "cbtx_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (ctx.businessSyncId.isBlank() || ctx.businessSyncId == "biz_default") {
                bizSyncMap[ctx.businessId] ?: ctx.businessSyncId
            } else {
                ctx.businessSyncId
            }
            val aSync = ctx.accountSyncId.ifBlank { accountSyncMap[ctx.accountId] ?: "" }
            if (ctx.syncId.isBlank() || ctx.timestamp == 0L || (bSync.isNotBlank() && bSync != ctx.businessSyncId) || (aSync.isNotBlank() && ctx.accountSyncId.isBlank())) {
                dao.updateCashBankTransaction(
                    ctx.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        accountSyncId = aSync,
                        timestamp = if (ctx.timestamp == 0L) now else ctx.timestamp,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val auditLogs = dao.getAllAuditLogsSync()
        for (log in auditLogs) {
            val sId = log.syncId.ifBlank { "aud_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (log.businessSyncId.isBlank() || log.businessSyncId == "biz_default") {
                bizSyncMap[log.businessId] ?: log.businessSyncId
            } else {
                log.businessSyncId
            }
            if (log.syncId.isBlank() || log.timestamp == 0L || (bSync.isNotBlank() && bSync != log.businessSyncId)) {
                dao.updateAuditLog(
                    log.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        timestamp = if (log.timestamp == 0L) now else log.timestamp,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val diaryEntries = dao.getAllDiaryEntriesSync()
        for (dry in diaryEntries) {
            val sId = dry.syncId.ifBlank { "dry_" + UUID.randomUUID().toString().replace("-", "").take(16) }
            val bSync = if (dry.businessSyncId.isBlank() || dry.businessSyncId == "biz_default") {
                bizSyncMap[dry.businessId] ?: dry.businessSyncId
            } else {
                dry.businessSyncId
            }
            if (dry.syncId.isBlank() || dry.updatedAt == 0L || (bSync.isNotBlank() && bSync != dry.businessSyncId)) {
                dao.updateDiaryEntry(
                    dry.copy(
                        syncId = sId,
                        businessSyncId = bSync,
                        updatedAt = if (dry.updatedAt == 0L) dry.entryTimestamp.takeIf { it > 0L } ?: now else dry.updatedAt,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }
    }

    // =========================================================================
    // MULTI-BUSINESS MANAGEMENT
    // =========================================================================
    val allBusinesses: Flow<List<BusinessProfile>> = dao.getAllBusinesses()
    suspend fun getBusinessById(id: Long) = dao.getBusinessById(id)

    suspend fun insertBusiness(
        business: BusinessProfile,
        auth: DeviceAuthInfo? = null,
        userId: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val prepared = business.copy(
            syncId = business.syncId.ifBlank { "biz_" + UUID.randomUUID().toString().replace("-", "").take(16) },
            createdAt = if (business.createdAt > 0L) business.createdAt else now,
            updatedAt = now,
            revision = business.revision.coerceAtLeast(1),
            createdByDeviceId = business.createdByDeviceId.ifBlank { auth?.deviceId ?: "" },
            createdByUserId = business.createdByUserId.ifBlank { userId },
            createdByUserName = business.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
            createdByGmail = business.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
            createdByDeviceModel = business.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
            lastSyncError = "",
            retryCount = 0,
            syncStatus = SyncStatus.PENDING
        )
        return dao.insertBusiness(prepared)
    }

    suspend fun updateBusiness(business: BusinessProfile, auth: DeviceAuthInfo? = null, userId: String = "") {
        dao.updateBusiness(
            business.copy(
                updatedAt = System.currentTimeMillis(),
                revision = business.revision + 1,
                createdByDeviceId = auth?.deviceId?.takeIf { it.isNotBlank() } ?: business.createdByDeviceId,
                createdByUserId = userId.takeIf { it.isNotBlank() } ?: business.createdByUserId,
                createdByUserName = business.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
                createdByGmail = business.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
                createdByDeviceModel = business.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun softDeleteBusiness(id: Long, auth: DeviceAuthInfo?, userId: String = "", activeStaffRole: String = "Owner") {
        val biz = dao.getBusinessById(id) ?: return
        val now = System.currentTimeMillis()
        dao.updateBusiness(
            biz.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = biz.revision + 1,
                createdByUserId = userId.takeIf { it.isNotBlank() } ?: biz.createdByUserId,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreBusiness(id: Long) {
        val biz = dao.getBusinessById(id) ?: return
        dao.updateBusiness(
            biz.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = System.currentTimeMillis(),
                revision = biz.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun deleteBusiness(
        id: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getBusinessById(id)
            val prods = dao.getAllProductsSync().filter { it.businessId == id }
            val parties = dao.getAllPartiesSync().filter { it.businessId == id }
            val sales = dao.getAllSalesSync().filter { it.businessId == id }
            val khata = dao.getAllKhataTransactionsSync().filter { it.businessId == id }
            val exps = dao.getAllExpensesSync().filter { it.businessId == id }
            val diary = dao.getAllDiaryEntriesSync().filter { it.businessId == id }
            val purs = dao.getAllPurchasesSync().filter { it.businessId == id }
            val saleReturns = dao.getAllSaleReturnsSync().filter { it.businessId == id }
            val purReturns = dao.getAllPurchaseReturnsSync().filter { it.businessId == id }

            dao.clearSaleItemsByBusiness(id)
            dao.clearSalesByBusiness(id)
            dao.clearKhataTransactionsByBusiness(id)
            dao.clearExpensesByBusiness(id)
            dao.clearDiaryEntriesByBusiness(id)
            dao.clearPartiesByBusiness(id)
            dao.clearProductsByBusiness(id)
            dao.clearPurchaseItemsByBusiness(id)
            dao.clearPurchasesByBusiness(id)
            dao.clearSaleReturnsByBusiness(id)
            dao.clearPurchaseReturnsByBusiness(id)
            dao.clearStockMovementsByBusiness(id)
            dao.clearCashBankTransactionsByBusiness(id)
            dao.clearCashBankAccountsByBusiness(id)
            dao.clearAuditLogsByBusiness(id)
            dao.clearBusinessConflicts(id)
            dao.deleteBusiness(id)

            if (emitTombstone && existing != null && existing.syncId.isNotBlank()) {
                val now = System.currentTimeMillis()
                val actorName = DeleterAuditFormatter.resolveUserLabel(auth)
                val childTombstones = mutableListOf<DeletionTombstone>()
                childTombstones += DeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_BUSINESS,
                    businessSyncId = existing.syncId,
                    deletedByDeviceId = auth?.deviceId.orEmpty(),
                    deletedByUserId = userId,
                    deletedByName = actorName,
                    deletedAt = now,
                    updatedAt = now
                )
                prods.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_PRODUCT, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                parties.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_PARTY, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                sales.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_SALE, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                khata.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_KHATA, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                exps.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_EXPENSE, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                diary.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_DIARY, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                purs.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_PURCHASE, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                saleReturns.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_SALE_RETURN, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                purReturns.filter { it.syncId.isNotBlank() }.forEach {
                    childTombstones += DeletionTombstone(it.syncId, DeletionTombstone.TYPE_PURCHASE_RETURN, existing.syncId, auth?.deviceId.orEmpty(), userId, actorName, now, now)
                }
                dao.insertTombstones(childTombstones)
                erpHelper.recordAudit(
                    businessId = id,
                    action = "PERMANENT_DELETE_BUSINESS",
                    recordType = DeletionTombstone.TYPE_BUSINESS,
                    recordId = id,
                    previousValue = existing.name,
                    newValue = "PERMANENTLY_DELETED (${childTombstones.size} tombstones)",
                    auth = auth,
                    actorRole = auth?.roleDisplayLabel ?: ErpConfig.ROLE_OWNER,
                    userId = userId
                )
            }
        }
    }

    suspend fun ensureDefaultBusiness(): BusinessProfile {
        val existing = dao.getAllBusinessesSync().filter { !it.isDeleted }
        if (existing.isNotEmpty()) {
            return existing.first()
        }
        val defaultProfile = BusinessProfile(
            name = "IPKbizpro",
            ownerName = "Israr",
            phone = "+92 300 1234567",
            address = "Main Bazar, Shop #12, Commercial Market",
            businessType = "Retail / General Store",
            currencySymbol = "Rs",
            isTaxEnabled = false,
            taxRatePercent = 5.0,
            invoiceFooter = "Thank you for shopping with us! No refund without bill."
        )
        val id = insertBusiness(defaultProfile)
        return defaultProfile.copy(id = id)
    }

    private suspend fun resolveBusinessSyncId(businessId: Long): String {
        return dao.getBusinessById(businessId)?.syncId ?: "biz_default"
    }

    // Per-business data flows
    fun getProductsByBusiness(businessId: Long): Flow<List<ProductItem>> = dao.getProductsByBusiness(businessId)
    suspend fun getProductsIncludingDeletedForBusiness(businessId: Long): List<ProductItem> =
        dao.getAllProductsSync().filter { it.businessId == businessId }
    fun getPartiesByBusiness(businessId: Long): Flow<List<CustomerParty>> = dao.getPartiesByBusiness(businessId)
    fun getPartiesByBusinessAndType(businessId: Long, type: String): Flow<List<CustomerParty>> = dao.getPartiesByBusinessAndType(businessId, type)
    fun getSalesByBusiness(businessId: Long): Flow<List<SaleInvoice>> = dao.getSalesByBusiness(businessId)
    fun getTransactionsByBusiness(businessId: Long): Flow<List<KhataTransaction>> = dao.getTransactionsByBusiness(businessId)
    fun getExpensesByBusiness(businessId: Long): Flow<List<BusinessExpense>> = dao.getExpensesByBusiness(businessId)

    // Settings
    val settings: Flow<BusinessSettings?> = dao.getSettings()
    suspend fun saveSettings(settings: BusinessSettings) = dao.saveSettings(settings)

    // =========================================================================
    // PRODUCTS / STOCK
    // =========================================================================
    val allProducts: Flow<List<ProductItem>> = dao.getAllProducts()
    suspend fun getProductById(id: Long) = dao.getProductById(id)

    suspend fun insertProduct(item: ProductItem, auth: DeviceAuthInfo? = null, userId: String = ""): Long {
        val now = System.currentTimeMillis()
        val bSync = item.businessSyncId.ifBlank { resolveBusinessSyncId(item.businessId) }
        val prepared = item.copy(
            syncId = item.syncId.ifBlank { "prd_" + UUID.randomUUID().toString().replace("-", "").take(16) },
            businessSyncId = bSync,
            createdByDeviceId = item.createdByDeviceId.ifBlank { auth?.deviceId ?: "" },
            createdByDeviceName = if (auth != null) auth.deviceName else item.createdByDeviceName,
            createdByRole = if (auth != null) auth.roleDisplayLabel else item.createdByRole,
            createdByUserId = item.createdByUserId.ifBlank { userId },
            createdByUserName = item.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
            createdByGmail = item.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
            createdByDeviceModel = item.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
            createdAt = if (item.createdAt > 0L) item.createdAt else now,
            updatedAt = now,
            revision = item.revision.coerceAtLeast(1),
            lastSyncError = "",
            retryCount = 0,
            syncStatus = SyncStatus.PENDING
        )
        return dao.insertProduct(prepared)
    }

    suspend fun updateProduct(item: ProductItem, auth: DeviceAuthInfo? = null, userId: String = "") {
        val bSync = item.businessSyncId.ifBlank { resolveBusinessSyncId(item.businessId) }
        dao.updateProduct(
            item.copy(
                businessSyncId = bSync,
                updatedAt = System.currentTimeMillis(),
                revision = item.revision + 1,
                createdByDeviceId = auth?.deviceId?.takeIf { it.isNotBlank() } ?: item.createdByDeviceId,
                createdByDeviceName = auth?.deviceName?.takeIf { it.isNotBlank() } ?: item.createdByDeviceName,
                createdByUserId = userId.takeIf { it.isNotBlank() } ?: item.createdByUserId,
                createdByUserName = item.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
                createdByGmail = item.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
                createdByDeviceModel = item.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun softDeleteProduct(item: ProductItem, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val now = System.currentTimeMillis()
        dao.updateProduct(
            item.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = item.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreProduct(id: Long) {
        val prod = dao.getProductById(id) ?: return
        dao.updateProduct(
            prod.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = System.currentTimeMillis(),
                revision = prod.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeProduct(
        id: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getProductById(id) ?: return@runAtomic
            dao.hardDeleteProductById(id)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_PRODUCT,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = existing.name
                )
            }
        }
    }
    suspend fun deleteProduct(item: ProductItem) = purgeProduct(item.id)

    suspend fun adjustStock(productId: Long, quantityDiff: Int) {
        val prod = dao.getProductById(productId) ?: return
        val newStock = (prod.stockQuantity + quantityDiff).coerceAtLeast(0)
        dao.updateStock(productId, newStock, System.currentTimeMillis(), SyncStatus.PENDING)
    }

    // =========================================================================
    // PARTIES (CUSTOMERS & SUPPLIERS)
    // =========================================================================
    val allParties: Flow<List<CustomerParty>> = dao.getAllParties()
    fun getPartiesByType(type: String): Flow<List<CustomerParty>> = dao.getPartiesByType(type)
    suspend fun getPartyById(id: Long) = dao.getPartyById(id)

    suspend fun insertParty(party: CustomerParty, auth: DeviceAuthInfo? = null, userId: String = ""): Long {
        val now = System.currentTimeMillis()
        val bSync = party.businessSyncId.ifBlank { resolveBusinessSyncId(party.businessId) }
        val cleanBalance = MoneyMath.round2(party.currentBalance)
        val cUserName = party.createdByUserName.ifBlank { resolveCreatorUserName(auth) }
        val cGmail = party.createdByGmail.ifBlank { resolveCreatorGmail(auth) }
        val cModel = party.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) }
        val prepared = party.copy(
            currentBalance = cleanBalance,
            syncId = party.syncId.ifBlank { "pty_" + UUID.randomUUID().toString().replace("-", "").take(16) },
            businessSyncId = bSync,
            createdByDeviceId = party.createdByDeviceId.ifBlank { auth?.deviceId ?: "" },
            createdByDeviceName = if (auth != null) auth.deviceName else party.createdByDeviceName,
            createdByRole = if (auth != null) auth.roleDisplayLabel else party.createdByRole,
            createdByUserId = party.createdByUserId.ifBlank { userId },
            createdByUserName = cUserName,
            createdByGmail = cGmail,
            createdByDeviceModel = cModel,
            createdAt = if (party.createdAt > 0L) party.createdAt else now,
            updatedAt = now,
            revision = party.revision.coerceAtLeast(1),
            lastSyncError = "",
            retryCount = 0,
            syncStatus = SyncStatus.PENDING
        )
        val partyId = dao.insertParty(prepared)
        if (!prepared.isDeleted && kotlin.math.abs(cleanBalance) > 0.009) {
            val deviceName = auth?.deviceName?.ifBlank { "Main Admin" } ?: "Main Admin"
            val deviceRole = auth?.roleDisplayLabel ?: "Main Admin"
            val txType = if (cleanBalance > 0) {
                KhataTransaction.TYPE_GAVE_CREDIT
            } else {
                KhataTransaction.TYPE_RECEIVED_PAYMENT
            }
            dao.insertKhataTransaction(
                KhataTransaction(
                    businessId = prepared.businessId,
                    partyId = partyId,
                    partyName = prepared.name,
                    partyType = prepared.partyType,
                    transactionType = txType,
                    amount = kotlin.math.abs(cleanBalance),
                    balanceAfter = cleanBalance,
                    note = "Opening Balance (ابتدائی کھاتہ)",
                    timestamp = now,
                    createdAt = now,
                    syncId = "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16),
                    businessSyncId = bSync,
                    partySyncId = prepared.syncId,
                    syncStatus = SyncStatus.PENDING,
                    updatedAt = now,
                    revision = 1,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = deviceName,
                    createdByRole = deviceRole,
                    createdByUserId = userId,
                    createdByUserName = cUserName,
                    createdByGmail = cGmail,
                    createdByDeviceModel = cModel,
                    collectedByLabel = deviceName
                )
            )
        }
        return partyId
    }

    suspend fun updateParty(party: CustomerParty, auth: DeviceAuthInfo? = null, userId: String = "") {
        val bSync = party.businessSyncId.ifBlank { resolveBusinessSyncId(party.businessId) }
        dao.updateParty(
            party.copy(
                businessSyncId = bSync,
                updatedAt = System.currentTimeMillis(),
                revision = party.revision + 1,
                createdByDeviceId = auth?.deviceId?.takeIf { it.isNotBlank() } ?: party.createdByDeviceId,
                createdByUserId = userId.takeIf { it.isNotBlank() } ?: party.createdByUserId,
                createdByUserName = party.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
                createdByGmail = party.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
                createdByDeviceModel = party.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun softDeleteParty(party: CustomerParty, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val now = System.currentTimeMillis()
        dao.updateParty(
            party.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = party.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreParty(id: Long) {
        val party = dao.getPartyById(id) ?: return
        dao.updateParty(
            party.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = System.currentTimeMillis(),
                revision = party.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeParty(
        id: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getPartyById(id) ?: return@runAtomic
            dao.detachPurchasesBySupplierId(id)
            dao.detachSalesByCustomerId(id)
            dao.detachDiaryByPartyId(id)
            dao.hardDeletePartyById(id)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_PARTY,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = "${existing.partyType}: ${existing.name}"
                )
            }
        }
    }
    suspend fun deleteParty(party: CustomerParty) = purgeParty(party.id)

    suspend fun softDeletePartiesBatch(
        parties: List<CustomerParty>,
        auth: DeviceAuthInfo?,
        activeStaffRole: String = "Owner"
    ): Int {
        var count = 0
        for (party in parties) {
            if (!party.isDeleted) {
                softDeleteParty(party, auth, activeStaffRole)
                count++
            }
        }
        return count
    }

    suspend fun softDeleteKhataTransactionsBatch(
        txIds: List<Long>,
        auth: DeviceAuthInfo?,
        activeStaffRole: String = "Owner"
    ): Int {
        var count = 0
        for (txId in txIds.distinct()) {
            val existing = dao.getKhataTransactionById(txId)
            if (existing != null && !existing.isDeleted) {
                softDeleteKhataTransaction(txId, auth, activeStaffRole)
                count++
            }
        }
        return count
    }

    suspend fun restoreTrashEntriesBatch(entries: List<TrashEntry>): Int {
        var count = 0
        for (entry in entries) {
            when (entry.type) {
                TrashItemType.PARTY -> restoreParty(entry.localId)
                TrashItemType.KHATA_TX -> restoreKhataTransaction(entry.localId)
                TrashItemType.SALE -> restoreSale(entry.localId)
                TrashItemType.PRODUCT -> restoreProduct(entry.localId)
                TrashItemType.EXPENSE -> restoreExpense(entry.localId)
                TrashItemType.BUSINESS -> restoreBusiness(entry.localId)
                TrashItemType.DIARY -> restoreDiaryEntry(entry.localId)
            }
            count++
        }
        return count
    }

    suspend fun purgeTrashEntriesBatch(
        entries: List<TrashEntry>,
        auth: DeviceAuthInfo? = null,
        userId: String = ""
    ): Int {
        var count = 0
        runAtomic {
            for (entry in entries) {
                when (entry.type) {
                    TrashItemType.PARTY -> purgeParty(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.KHATA_TX -> purgeKhataTransaction(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.SALE -> purgeSale(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.PRODUCT -> purgeProduct(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.EXPENSE -> purgeExpense(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.BUSINESS -> deleteBusiness(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                    TrashItemType.DIARY -> purgeDiaryEntry(entry.localId, auth = auth, userId = userId, emitTombstone = true)
                }
                count++
            }
        }
        return count
    }

    suspend fun emptyRecycleBin(
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        actorRole: String = ErpConfig.ROLE_OWNER
    ): Int {
        var purgedCount = 0
        runAtomic {
            val delSales = dao.getDeletedSalesSync()
            val delKhata = dao.getDeletedKhataTransactionsSync()
            val delParties = dao.getDeletedPartiesSync()
            val delProducts = dao.getDeletedProductsSync()
            val delExpenses = dao.getDeletedExpensesSync()
            val delDiary = dao.getDeletedDiaryEntriesSync()
            val delBusinesses = dao.getAllBusinessesSync().filter { it.isDeleted }

            delSales.forEach { s -> purgeSale(s.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delKhata.forEach { t -> purgeKhataTransaction(t.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delParties.forEach { p -> purgeParty(p.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delProducts.forEach { p -> purgeProduct(p.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delExpenses.forEach { e -> purgeExpense(e.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delDiary.forEach { d -> purgeDiaryEntry(d.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }
            delBusinesses.forEach { b -> deleteBusiness(b.id, auth = auth, userId = userId, emitTombstone = true); purgedCount++ }

            if (purgedCount > 0) {
                val activeBizId = dao.getAllBusinessesSync().firstOrNull { !it.isDeleted }?.id ?: 1L
                erpHelper.recordAudit(
                    businessId = activeBizId,
                    action = "EMPTY_RECYCLE_BIN",
                    recordType = "TRASH",
                    previousValue = "$purgedCount trash items",
                    newValue = "PERMANENTLY_EMPTIED",
                    auth = auth,
                    actorRole = actorRole,
                    userId = userId
                )
            }
        }
        return purgedCount
    }

    /**
     * Permanently removes leftover hardcoded demo/test users, test transactions, and untouched placeholder
     * "Main Bank Account" rows on every app update while strictly keeping all real user records untouched.
     */
    suspend fun cleanupLegacySeedTestData() {
        dao.hardDeleteSeedSaleItems()
        dao.hardDeleteSeedSales()
        dao.hardDeleteSeedKhataTxs()
        dao.hardDeleteSeedExpenses()
        dao.hardDeleteSeedParties()
        dao.hardDeleteSeedProducts()
        dao.hardDeleteUntouchedDefaultBankAccounts()
    }

    // =========================================================================
    // KHATA TRANSACTIONS (DIGIKHATA STYLE AUDIT & ACCOUNTABILITY)
    // =========================================================================
    fun getTransactionsForParty(partyId: Long): Flow<List<KhataTransaction>> =
        dao.getTransactionsForParty(partyId)

    val allTransactions: Flow<List<KhataTransaction>> = dao.getAllKhataTransactions()

    suspend fun recordPartyTransaction(
        partyId: Long,
        transactionType: String,
        amount: Double,
        note: String,
        timestamp: Long = System.currentTimeMillis(),
        attachmentUri: String = "",
        voiceNoteUri: String = "",
        auth: DeviceAuthInfo? = null,
        collectedBy: String = "",
        userId: String = ""
    ) {
        val party = dao.getPartyById(partyId) ?: return
        val newBalance = if (transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
            party.currentBalance + amount
        } else {
            party.currentBalance - amount
        }

        val now = System.currentTimeMillis()
        val bSync = party.businessSyncId.ifBlank { resolveBusinessSyncId(party.businessId) }
        val deviceName = auth?.deviceName?.ifBlank { "Main Admin" } ?: "Main Admin"
        val deviceRole = auth?.roleDisplayLabel ?: "Main Admin"
        val collector = collectedBy.ifBlank {
            if (auth?.isPrimaryAdmin == true) "${auth.ownerName.ifBlank { "Owner" }} (Main Admin)" else deviceName
        }

        dao.updatePartyBalance(partyId, newBalance, now, SyncStatus.PENDING)
        dao.insertKhataTransaction(
            KhataTransaction(
                businessId = party.businessId,
                partyId = partyId,
                partyName = party.name,
                partyType = party.partyType,
                transactionType = transactionType,
                amount = amount,
                balanceAfter = newBalance,
                note = note,
                timestamp = timestamp,
                createdAt = now,
                syncId = "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16),
                businessSyncId = bSync,
                partySyncId = party.syncId,
                syncStatus = SyncStatus.PENDING,
                updatedAt = now,
                revision = 1,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = deviceName,
                createdByRole = deviceRole,
                createdByUserId = userId,
                createdByUserName = resolveCreatorUserName(auth),
                createdByGmail = resolveCreatorGmail(auth),
                createdByDeviceModel = resolveCreatorModel(auth),
                collectedByLabel = collector,
                attachmentUri = attachmentUri,
                voiceNoteUri = voiceNoteUri
            )
        )
    }

    suspend fun softDeleteKhataTransaction(txId: Long, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val tx = dao.getKhataTransactionById(txId) ?: return
        if (tx.isDeleted) return

        // Reverse transaction balance impact on party
        val party = dao.getPartyById(tx.partyId)
        val now = System.currentTimeMillis()
        if (party != null) {
            val reversedBalance = if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                party.currentBalance - tx.amount
            } else {
                party.currentBalance + tx.amount
            }
            dao.updatePartyBalance(party.id, reversedBalance, now, SyncStatus.PENDING)
        }

        dao.updateKhataTransaction(
            tx.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = tx.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreKhataTransaction(txId: Long) {
        val tx = dao.getKhataTransactionById(txId) ?: return
        if (!tx.isDeleted) return

        val party = dao.getPartyById(tx.partyId)
        val now = System.currentTimeMillis()
        if (party != null) {
            val restoredBalance = if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                party.currentBalance + tx.amount
            } else {
                party.currentBalance - tx.amount
            }
            dao.updatePartyBalance(party.id, restoredBalance, now, SyncStatus.PENDING)
        }

        dao.updateKhataTransaction(
            tx.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = now,
                revision = tx.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeKhataTransaction(
        txId: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getKhataTransactionById(txId) ?: return@runAtomic
            if (!existing.isDeleted) {
                val party = dao.getPartyById(existing.partyId)
                if (party != null) {
                    val reversedBalance = if (existing.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                        party.currentBalance - existing.amount
                    } else {
                        party.currentBalance + existing.amount
                    }
                    dao.updatePartyBalance(party.id, reversedBalance, System.currentTimeMillis(), SyncStatus.PENDING)
                }
            }
            dao.hardDeleteKhataTransactionById(txId)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_KHATA,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = "${existing.partyName} (${existing.amount})"
                )
            }
        }
    }

    suspend fun updateKhataTransaction(
        txId: Long,
        isCreditGiven: Boolean,
        amount: Double,
        note: String,
        timestamp: Long,
        attachmentUri: String? = null,
        voiceNoteUri: String? = null,
        auth: DeviceAuthInfo? = null,
        actorRole: String = "Owner",
        userId: String = ""
    ): Boolean = erpHelper.updateKhataTransactionErp(
        txId = txId,
        isCreditGiven = isCreditGiven,
        amount = amount,
        note = note,
        timestamp = timestamp,
        attachmentUri = attachmentUri,
        voiceNoteUri = voiceNoteUri,
        auth = auth,
        actorRole = actorRole,
        userId = userId
    )

    // =========================================================================
    // SALES & BILLING
    // =========================================================================
    val allSales: Flow<List<SaleInvoice>> = dao.getAllSales()
    val allSaleItems: Flow<List<SaleInvoiceItem>> = dao.getAllSaleItems()
    fun getSaleItems(saleId: Long): Flow<List<SaleInvoiceItem>> = dao.getSaleItems(saleId)

    suspend fun completeSale(
        sale: SaleInvoice,
        items: List<SaleInvoiceItem>,
        auth: DeviceAuthInfo? = null,
        userId: String = ""
    ): Long {
        val now = System.currentTimeMillis()
        val bSync = sale.businessSyncId.ifBlank { resolveBusinessSyncId(sale.businessId) }
        val customer = if (sale.customerId != null) dao.getPartyById(sale.customerId) else null
        val saleSyncId = sale.syncId.ifBlank { "sal_" + UUID.randomUUID().toString().replace("-", "").take(16) }

        val preparedSale = sale.copy(
            syncId = saleSyncId,
            businessSyncId = bSync,
            customerSyncId = customer?.syncId ?: sale.customerSyncId,
            syncStatus = SyncStatus.PENDING,
            createdAt = if (sale.createdAt > 0L) sale.createdAt else now,
            updatedAt = now,
            revision = sale.revision.coerceAtLeast(1),
            createdByDeviceId = auth?.deviceId ?: sale.createdByDeviceId,
            createdByDeviceName = auth?.deviceName ?: sale.createdByDeviceName,
            createdByRole = auth?.roleDisplayLabel ?: sale.createdByRole,
            createdByUserId = userId.ifBlank { sale.createdByUserId },
            createdByUserName = sale.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
            createdByGmail = sale.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
            createdByDeviceModel = sale.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
            lastSyncError = "",
            retryCount = 0
        )
        val saleId = dao.insertSale(preparedSale)
        val itemsWithSaleId = items.map { it.copy(saleId = saleId, saleSyncId = saleSyncId) }
        dao.insertSaleItems(itemsWithSaleId)

        // Deduct inventory stock for each item sold
        for (item in items) {
            if (item.productId != null) {
                val prod = dao.getProductById(item.productId)
                if (prod != null) {
                    val newStock = (prod.stockQuantity - item.quantity).coerceAtLeast(0)
                    dao.updateStock(item.productId, newStock, now, SyncStatus.PENDING)
                }
            }
        }

        // Update Customer Khata if Udhari / Partial
        if (sale.dueAmount > 0 && customer != null) {
            val newBal = customer.currentBalance + sale.dueAmount
            dao.updatePartyBalance(customer.id, newBal, now, SyncStatus.PENDING)
            val deviceName = auth?.deviceName ?: "Main Admin"
            dao.insertKhataTransaction(
                KhataTransaction(
                    businessId = sale.businessId,
                    partyId = customer.id,
                    partyName = customer.name,
                    partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                    transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                    amount = sale.dueAmount,
                    balanceAfter = newBal,
                    referenceInvoiceId = saleId,
                    note = "Bill #${sale.invoiceNumber} Credit (Total: ${sale.grandTotal}, Paid: ${sale.paidAmount})",
                    syncId = "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16),
                    businessSyncId = bSync,
                    partySyncId = customer.syncId,
                    syncStatus = SyncStatus.PENDING,
                    createdAt = now,
                    updatedAt = now,
                    revision = 1,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = deviceName,
                    createdByRole = auth?.roleDisplayLabel ?: "Main Admin",
                    createdByUserId = userId,
                    createdByUserName = resolveCreatorUserName(auth),
                    createdByGmail = resolveCreatorGmail(auth),
                    createdByDeviceModel = resolveCreatorModel(auth),
                    collectedByLabel = deviceName
                )
            )
        }

        return saleId
    }

    suspend fun processSaleReturn(
        saleId: Long,
        items: List<SaleInvoiceItem>,
        auth: DeviceAuthInfo? = null,
        userId: String = ""
    ) {
        val sale = dao.getSaleById(saleId) ?: return
        val now = System.currentTimeMillis()

        // 1. Restock items
        for (item in items) {
            if (item.productId != null) {
                adjustStock(item.productId, item.quantity)
            }
        }

        // 2. Adjust customer khata if credit was owed
        if (sale.dueAmount > 0 && sale.customerId != null) {
            val customer = dao.getPartyById(sale.customerId)
            if (customer != null) {
                val newBal = (customer.currentBalance - sale.dueAmount).coerceAtLeast(0.0)
                dao.updatePartyBalance(customer.id, newBal, now, SyncStatus.PENDING)
                val deviceName = auth?.deviceName ?: "Main Admin"
                dao.insertKhataTransaction(
                    KhataTransaction(
                        businessId = sale.businessId,
                        partyId = customer.id,
                        partyName = customer.name,
                        partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                        transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
                        amount = sale.dueAmount,
                        balanceAfter = newBal,
                        referenceInvoiceId = saleId,
                        note = "Sale Return for #${sale.invoiceNumber}",
                        syncId = "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16),
                        businessSyncId = sale.businessSyncId.ifBlank { resolveBusinessSyncId(sale.businessId) },
                        partySyncId = customer.syncId,
                        syncStatus = SyncStatus.PENDING,
                        createdAt = now,
                        updatedAt = now,
                        revision = 1,
                        createdByDeviceId = auth?.deviceId ?: "",
                        createdByDeviceName = deviceName,
                        createdByRole = auth?.roleDisplayLabel ?: "Main Admin",
                        createdByUserId = userId,
                        createdByUserName = resolveCreatorUserName(auth),
                        createdByGmail = resolveCreatorGmail(auth),
                        createdByDeviceModel = resolveCreatorModel(auth),
                        collectedByLabel = deviceName
                    )
                )
            }
        }

        // 3. Soft delete sale record so Main Admin can review/recover from Trash
        dao.updateSale(
            sale.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, "Owner"),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, "Owner"),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, "Owner"),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = sale.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun softDeleteSale(saleId: Long, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val sale = dao.getSaleById(saleId) ?: return
        if (sale.isDeleted) return
        val items = dao.getSaleItemsSync(saleId)
        val now = System.currentTimeMillis()
        for (item in items) {
            if (item.productId != null) {
                adjustStock(item.productId, item.quantity)
            }
        }
        if (sale.dueAmount > 0 && sale.customerId != null && dao.getSaleReturnsForSaleSync(saleId).isEmpty()) {
            val customer = dao.getPartyById(sale.customerId)
            if (customer != null) {
                val newBal = (customer.currentBalance - sale.dueAmount).coerceAtLeast(0.0)
                dao.updatePartyBalance(customer.id, newBal, now, SyncStatus.PENDING)
            }
        }
        dao.updateSale(
            sale.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = sale.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreSale(saleId: Long) {
        val sale = dao.getSaleById(saleId) ?: return
        if (!sale.isDeleted) return
        val items = dao.getSaleItemsSync(saleId)
        val now = System.currentTimeMillis()
        for (item in items) {
            if (item.productId != null) {
                adjustStock(item.productId, -item.quantity)
            }
        }
        if (sale.dueAmount > 0 && sale.customerId != null && dao.getSaleReturnsForSaleSync(saleId).isEmpty()) {
            val customer = dao.getPartyById(sale.customerId)
            if (customer != null) {
                val restoredBal = customer.currentBalance + sale.dueAmount
                dao.updatePartyBalance(customer.id, restoredBal, now, SyncStatus.PENDING)
            }
        }
        dao.updateSale(
            sale.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = now,
                revision = sale.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeSale(
        saleId: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getSaleById(saleId) ?: return@runAtomic
            dao.detachKhataRefBySaleId(saleId)
            dao.deleteSaleItems(saleId)
            dao.deleteSale(saleId)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_SALE,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = "Invoice #${existing.invoiceNumber}"
                )
            }
        }
    }

    // =========================================================================
    // EXPENSES
    // =========================================================================
    val allExpenses: Flow<List<BusinessExpense>> = dao.getAllExpenses()

    suspend fun insertExpense(expense: BusinessExpense, auth: DeviceAuthInfo? = null, userId: String = ""): Long {
        val now = System.currentTimeMillis()
        val bSync = expense.businessSyncId.ifBlank { resolveBusinessSyncId(expense.businessId) }
        val prepared = expense.copy(
            syncId = expense.syncId.ifBlank { "exp_" + UUID.randomUUID().toString().replace("-", "").take(16) },
            businessSyncId = bSync,
            syncStatus = SyncStatus.PENDING,
            createdAt = if (expense.createdAt > 0L) expense.createdAt else now,
            updatedAt = now,
            revision = expense.revision.coerceAtLeast(1),
            createdByDeviceId = auth?.deviceId ?: expense.createdByDeviceId,
            createdByDeviceName = auth?.deviceName ?: expense.createdByDeviceName,
            createdByRole = auth?.roleDisplayLabel ?: expense.createdByRole,
            createdByUserId = userId.ifBlank { expense.createdByUserId },
            createdByUserName = expense.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
            createdByGmail = expense.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
            createdByDeviceModel = expense.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) },
            lastSyncError = "",
            retryCount = 0
        )
        return dao.insertExpense(prepared)
    }

    suspend fun softDeleteExpense(expense: BusinessExpense, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val now = System.currentTimeMillis()
        dao.updateExpense(
            expense.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = expense.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreExpense(id: Long) {
        val expense = dao.getExpenseById(id) ?: return
        dao.updateExpense(
            expense.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = System.currentTimeMillis(),
                revision = expense.revision + 1,
                lastSyncError = "",
                retryCount = 0,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeExpense(
        id: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getExpenseById(id) ?: return@runAtomic
            dao.hardDeleteExpenseById(id)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_EXPENSE,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = "${existing.category} (${existing.amount})"
                )
            }
        }
    }
    suspend fun deleteExpense(expense: BusinessExpense) = purgeExpense(expense.id)

    // =========================================================================
    // BUSINESS DIARY & REMINDERS
    // =========================================================================
    fun getDiaryEntriesByBusiness(businessId: Long): Flow<List<DiaryEntry>> =
        dao.getDiaryEntriesByBusiness(businessId)

    suspend fun insertDiaryEntry(entry: DiaryEntry, auth: DeviceAuthInfo? = null, userId: String = ""): Long {
        val now = System.currentTimeMillis()
        val bSync = entry.businessSyncId.ifBlank { resolveBusinessSyncId(entry.businessId) }
        val prepared = entry.copy(
            syncId = entry.syncId.ifBlank { "dry_" + UUID.randomUUID().toString().replace("-", "").take(16) },
            businessSyncId = bSync,
            createdAt = if (entry.createdAt > 0L) entry.createdAt else now,
            updatedAt = now,
            revision = entry.revision.coerceAtLeast(1),
            syncStatus = SyncStatus.PENDING,
            createdByDeviceId = auth?.deviceId ?: entry.createdByDeviceId,
            createdByDeviceName = auth?.deviceName ?: entry.createdByDeviceName,
            createdByRole = auth?.roleDisplayLabel ?: entry.createdByRole,
            createdByUserId = userId.ifBlank { entry.createdByUserId },
            createdByUserName = entry.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
            createdByGmail = entry.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
            createdByDeviceModel = entry.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) }
        )
        return dao.insertDiaryEntry(prepared)
    }

    suspend fun updateDiaryEntry(entry: DiaryEntry, auth: DeviceAuthInfo? = null, userId: String = "") {
        dao.updateDiaryEntry(
            entry.copy(
                updatedAt = System.currentTimeMillis(),
                revision = entry.revision + 1,
                syncStatus = SyncStatus.PENDING,
                createdByUserId = userId.takeIf { it.isNotBlank() } ?: entry.createdByUserId,
                createdByUserName = entry.createdByUserName.ifBlank { resolveCreatorUserName(auth) },
                createdByGmail = entry.createdByGmail.ifBlank { resolveCreatorGmail(auth) },
                createdByDeviceModel = entry.createdByDeviceModel.ifBlank { resolveCreatorModel(auth) }
            )
        )
    }

    suspend fun softDeleteDiaryEntry(entry: DiaryEntry, auth: DeviceAuthInfo?, activeStaffRole: String = "Owner") {
        val now = System.currentTimeMillis()
        dao.updateDiaryEntry(
            entry.copy(
                isDeleted = true,
                deletedByDeviceId = auth?.deviceId ?: "",
                deletedByDeviceName = DeleterAuditFormatter.resolveUserLabel(auth, activeStaffRole),
                deletedByRole = DeleterAuditFormatter.resolveRoleLabel(auth, activeStaffRole),
                deletedByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, activeStaffRole),
                deletedByGmail = DeleterAuditFormatter.resolveGmail(auth),
                deletedByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth),
                deletedAt = now,
                updatedAt = now,
                revision = entry.revision + 1,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun restoreDiaryEntry(id: Long) {
        val entry = dao.getDiaryEntryById(id) ?: return
        dao.updateDiaryEntry(
            entry.copy(
                isDeleted = false,
                deletedByDeviceId = "",
                deletedByDeviceName = "",
                deletedByRole = "",
                deletedByUserName = "",
                deletedByGmail = "",
                deletedByDeviceModel = "",
                deletedAt = 0L,
                updatedAt = System.currentTimeMillis(),
                revision = entry.revision + 1,
                syncStatus = SyncStatus.PENDING
            )
        )
    }

    suspend fun purgeDiaryEntry(
        id: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = "",
        emitTombstone: Boolean = true
    ) {
        runAtomic {
            val existing = dao.getDiaryEntryById(id) ?: return@runAtomic
            dao.deleteDiaryEntryById(id)
            dao.deleteConflictsBySyncId(existing.syncId)
            if (emitTombstone) {
                emitDeletionTombstone(
                    syncId = existing.syncId,
                    entityType = DeletionTombstone.TYPE_DIARY,
                    businessId = existing.businessId,
                    businessSyncId = existing.businessSyncId,
                    auth = auth,
                    userId = userId,
                    summaryLabel = existing.title
                )
            }
        }
    }

    private fun isPrimaryActor(deviceId: String, role: String): Boolean {
        return deviceId.startsWith("dev_primary", ignoreCase = true) ||
            role.contains("Main Device", ignoreCase = true) ||
            role.contains("Main Admin", ignoreCase = true) ||
            role.contains("Owner", ignoreCase = true)
    }

    // =========================================================================
    // UNIFIED RECYCLE BIN / TRASH FLOW FOR MAIN ADMIN
    // =========================================================================
    fun observeAllTrashItems(currencySymbol: String = "Rs"): Flow<List<TrashEntry>> {
        return combine(
            dao.getDeletedParties(),
            dao.getDeletedKhataTransactions(),
            dao.getDeletedSales(),
            dao.getDeletedProducts(),
            dao.getDeletedExpenses(),
            dao.getDeletedBusinesses(),
            dao.getDeletedDiaryEntries()
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            val delParties = arr[0] as List<CustomerParty>
            @Suppress("UNCHECKED_CAST")
            val delTxs = arr[1] as List<KhataTransaction>
            @Suppress("UNCHECKED_CAST")
            val delSales = arr[2] as List<SaleInvoice>
            @Suppress("UNCHECKED_CAST")
            val delProducts = arr[3] as List<ProductItem>
            @Suppress("UNCHECKED_CAST")
            val delExpenses = arr[4] as List<BusinessExpense>
            @Suppress("UNCHECKED_CAST")
            val delBusinesses = arr[5] as List<BusinessProfile>
            @Suppress("UNCHECKED_CAST")
            val delDiary = arr[6] as List<DiaryEntry>

            val list = mutableListOf<TrashEntry>()
            delParties.forEach { p ->
                val isPrim = isPrimaryActor(p.deletedByDeviceId, p.deletedByRole.ifBlank { p.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.PARTY,
                        localId = p.id,
                        syncId = p.syncId,
                        title = p.name,
                        subtitle = "${p.partyType} • ${p.phone.ifBlank { "No phone" }}",
                        amountDisplay = "$currencySymbol ${p.currentBalance.toLong()}",
                        deletedByDeviceName = p.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = p.deletedByRole,
                        deletedAt = p.deletedAt,
                        deletedByUserName = p.deletedByUserName,
                        deletedByGmail = p.deletedByGmail,
                        deletedByDeviceModel = p.deletedByDeviceModel,
                        createdByUserName = p.createdByUserName,
                        createdByGmail = p.createdByGmail,
                        createdByDeviceModel = p.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delTxs.forEach { t ->
                val kind = if (t.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) "Credit Given" else "Payment Received"
                val isPrim = isPrimaryActor(t.deletedByDeviceId, t.deletedByRole.ifBlank { t.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.KHATA_TX,
                        localId = t.id,
                        syncId = t.syncId,
                        title = "${t.partyName} ($kind)",
                        subtitle = t.note.ifBlank { "Collector: ${t.collectedByLabel.ifBlank { t.createdByDeviceName }}" },
                        amountDisplay = "$currencySymbol ${t.amount.toLong()}",
                        deletedByDeviceName = t.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = t.deletedByRole,
                        deletedAt = t.deletedAt,
                        deletedByUserName = t.deletedByUserName,
                        deletedByGmail = t.deletedByGmail,
                        deletedByDeviceModel = t.deletedByDeviceModel,
                        createdByUserName = t.createdByUserName,
                        createdByGmail = t.createdByGmail,
                        createdByDeviceModel = t.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delSales.forEach { s ->
                val isPrim = isPrimaryActor(s.deletedByDeviceId, s.deletedByRole.ifBlank { s.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.SALE,
                        localId = s.id,
                        syncId = s.syncId,
                        title = "Invoice #${s.invoiceNumber}",
                        subtitle = "${s.customerName} • ${s.paymentStatus}",
                        amountDisplay = "$currencySymbol ${s.grandTotal.toLong()}",
                        deletedByDeviceName = s.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = s.deletedByRole,
                        deletedAt = s.deletedAt,
                        deletedByUserName = s.deletedByUserName,
                        deletedByGmail = s.deletedByGmail,
                        deletedByDeviceModel = s.deletedByDeviceModel,
                        createdByUserName = s.createdByUserName,
                        createdByGmail = s.createdByGmail,
                        createdByDeviceModel = s.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delProducts.forEach { p ->
                val isPrim = isPrimaryActor(p.deletedByDeviceId, p.deletedByRole.ifBlank { p.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.PRODUCT,
                        localId = p.id,
                        syncId = p.syncId,
                        title = p.name,
                        subtitle = "${p.category} • Stock: ${p.stockQuantity} ${p.unit}",
                        amountDisplay = "$currencySymbol ${p.salePrice.toLong()}",
                        deletedByDeviceName = p.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = p.deletedByRole,
                        deletedAt = p.deletedAt,
                        deletedByUserName = p.deletedByUserName,
                        deletedByGmail = p.deletedByGmail,
                        deletedByDeviceModel = p.deletedByDeviceModel,
                        createdByUserName = p.createdByUserName,
                        createdByGmail = p.createdByGmail,
                        createdByDeviceModel = p.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delExpenses.forEach { e ->
                val isPrim = isPrimaryActor(e.deletedByDeviceId, e.deletedByRole.ifBlank { e.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.EXPENSE,
                        localId = e.id,
                        syncId = e.syncId,
                        title = e.category,
                        subtitle = e.note.ifBlank { "Shop Expense" },
                        amountDisplay = "$currencySymbol ${e.amount.toLong()}",
                        deletedByDeviceName = e.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = e.deletedByRole,
                        deletedAt = e.deletedAt,
                        deletedByUserName = e.deletedByUserName,
                        deletedByGmail = e.deletedByGmail,
                        deletedByDeviceModel = e.deletedByDeviceModel,
                        createdByUserName = e.createdByUserName,
                        createdByGmail = e.createdByGmail,
                        createdByDeviceModel = e.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delBusinesses.forEach { b ->
                val isPrim = isPrimaryActor(b.deletedByDeviceId, b.deletedByRole.ifBlank { "Main Device" })
                list.add(
                    TrashEntry(
                        type = TrashItemType.BUSINESS,
                        localId = b.id,
                        syncId = b.syncId,
                        title = b.name,
                        subtitle = b.businessType,
                        amountDisplay = b.currencySymbol,
                        deletedByDeviceName = b.deletedByDeviceName.ifBlank { "Main Device" },
                        deletedByRole = b.deletedByRole.ifBlank { "Main Device" },
                        deletedAt = b.deletedAt,
                        deletedByUserName = b.deletedByUserName,
                        deletedByGmail = b.deletedByGmail,
                        deletedByDeviceModel = b.deletedByDeviceModel,
                        createdByUserName = b.createdByUserName,
                        createdByGmail = b.createdByGmail,
                        createdByDeviceModel = b.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            delDiary.forEach { d ->
                val isPrim = isPrimaryActor(d.deletedByDeviceId, d.deletedByRole.ifBlank { d.deletedByDeviceName })
                list.add(
                    TrashEntry(
                        type = TrashItemType.DIARY,
                        localId = d.id,
                        syncId = d.syncId,
                        title = d.title,
                        subtitle = "${d.category}${if (d.partyName.isNotBlank()) " • ${d.partyName}" else ""}",
                        amountDisplay = if (d.amount > 0) "$currencySymbol ${d.amount.toLong()}" else d.category,
                        deletedByDeviceName = d.deletedByDeviceName.ifBlank { if (isPrim) "Main Device" else "Linked Device" },
                        deletedByRole = d.deletedByRole.ifBlank {
                            if (d.deletedByDeviceName.contains("(")) {
                                d.deletedByDeviceName.substringAfter("(").substringBefore(")").ifBlank { "User" }
                            } else {
                                "User"
                            }
                        },
                        deletedAt = d.deletedAt,
                        deletedByUserName = d.deletedByUserName,
                        deletedByGmail = d.deletedByGmail,
                        deletedByDeviceModel = d.deletedByDeviceModel,
                        createdByUserName = d.createdByUserName,
                        createdByGmail = d.createdByGmail,
                        createdByDeviceModel = d.createdByDeviceModel,
                        isDeletedByPrimaryAdmin = isPrim
                    )
                )
            }
            list.sortedByDescending { it.deletedAt }
        }
    }

    // =========================================================================
    // CLOUD SYNC HELPERS (PUSH PENDING, RETRY, & TWO-WAY CONFLICT DETECTION)
    // =========================================================================
    suspend fun getPendingSyncBusinesses() = dao.getPendingSyncBusinesses()
    suspend fun getPendingSyncProducts() = dao.getPendingSyncProducts()
    suspend fun getPendingSyncParties() = dao.getPendingSyncParties()
    suspend fun getPendingSyncSales() = dao.getPendingSyncSales()
    suspend fun getPendingSyncKhataTransactions() = dao.getPendingSyncKhataTransactions()
    suspend fun getPendingSyncExpenses() = dao.getPendingSyncExpenses()
    suspend fun getPendingSyncPurchases() = dao.getPendingSyncPurchases()
    suspend fun getPendingSyncSaleReturns() = dao.getPendingSyncSaleReturns()
    suspend fun getPendingSyncPurchaseReturns() = dao.getPendingSyncPurchaseReturns()
    suspend fun getPendingSyncStockMovements() = dao.getPendingSyncStockMovements()
    suspend fun getPendingSyncCashBankAccounts() = dao.getPendingSyncCashBankAccounts()
    suspend fun getPendingSyncCashBankTransactions() = dao.getPendingSyncCashBankTransactions()
    suspend fun getPendingSyncAuditLogs() = dao.getPendingSyncAuditLogs()
    suspend fun getPendingSyncDiaryEntries() = dao.getPendingSyncDiaryEntries()
    suspend fun getSaleItemsSync(saleId: Long) = dao.getSaleItemsSync(saleId)

    suspend fun markBusinessSynced(id: Long) = dao.markBusinessSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markProductSynced(id: Long) = dao.markProductSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markPartySynced(id: Long) = dao.markPartySyncStatus(id, SyncStatus.SYNCED)
    suspend fun markSaleSynced(id: Long) = dao.markSaleSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markKhataTxSynced(id: Long) = dao.markKhataTransactionSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markExpenseSynced(id: Long) = dao.markExpenseSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markPurchaseSynced(id: Long) = dao.markPurchaseSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markSaleReturnSynced(id: Long) = dao.markSaleReturnSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markPurchaseReturnSynced(id: Long) = dao.markPurchaseReturnSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markStockMovementSynced(id: Long) = dao.markStockMovementSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markCashBankAccountSynced(id: Long) = dao.markCashBankAccountSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markCashBankTransactionSynced(id: Long) = dao.markCashBankTransactionSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markAuditLogSynced(id: Long) = dao.markAuditLogSyncStatus(id, SyncStatus.SYNCED)
    suspend fun markDiaryEntrySynced(id: Long) = dao.markDiaryEntrySyncStatus(id, SyncStatus.SYNCED)

    suspend fun markBusinessFailed(id: Long, err: String) = dao.markBusinessSyncFailed(id, err.take(240))
    suspend fun markProductFailed(id: Long, err: String) = dao.markProductSyncFailed(id, err.take(240))
    suspend fun markPartyFailed(id: Long, err: String) = dao.markPartySyncFailed(id, err.take(240))
    suspend fun markSaleFailed(id: Long, err: String) = dao.markSaleSyncFailed(id, err.take(240))
    suspend fun markKhataTxFailed(id: Long, err: String) = dao.markKhataTxSyncFailed(id, err.take(240))
    suspend fun markExpenseFailed(id: Long, err: String) = dao.markExpenseSyncFailed(id, err.take(240))
    suspend fun markPurchaseFailed(id: Long, err: String) = dao.markPurchaseSyncFailed(id, err.take(240))
    suspend fun markSaleReturnFailed(id: Long, err: String) = dao.markSaleReturnSyncFailed(id, err.take(240))
    suspend fun markPurchaseReturnFailed(id: Long, err: String) = dao.markPurchaseReturnSyncFailed(id, err.take(240))
    suspend fun markStockMovementFailed(id: Long, err: String) = dao.markStockMovementSyncFailed(id, err.take(240))
    suspend fun markCashBankAccountFailed(id: Long, err: String) = dao.markCashBankAccountSyncFailed(id, err.take(240))
    suspend fun markCashBankTransactionFailed(id: Long, err: String) = dao.markCashBankTransactionSyncFailed(id, err.take(240))
    suspend fun markAuditLogFailed(id: Long, err: String) = dao.markAuditLogSyncFailed(id, err.take(240))
    suspend fun markDiaryEntryFailed(id: Long) = dao.markDiaryEntrySyncFailed(id)

    suspend fun getAllTombstonesSync() = dao.getAllTombstonesSync()
    suspend fun getPendingSyncTombstones() = dao.getPendingTombstones()
    suspend fun markTombstoneSynced(syncId: String) = dao.markTombstoneSynced(syncId)
    suspend fun markTombstoneFailed(syncId: String, err: String) = dao.markTombstoneFailed(syncId, err.take(240))

    suspend fun applyRemoteTombstones(tombstones: List<DeletionTombstone>) = cloudUpsertMutex.withLock {
        if (tombstones.isEmpty()) return@withLock
        runAtomic {
            tombstones.forEach { applyRemoteTombstoneInternal(it) }
        }
    }

    suspend fun applyRemoteTombstone(tombstone: DeletionTombstone) = cloudUpsertMutex.withLock {
        runAtomic {
            applyRemoteTombstoneInternal(tombstone)
        }
    }

    private suspend fun applyRemoteTombstoneInternal(tombstone: DeletionTombstone) {
        if (tombstone.syncId.isBlank()) return
        dao.insertTombstone(
            tombstone.copy(
                syncStatus = SyncStatus.SYNCED,
                lastSyncError = "",
                retryCount = 0
            )
        )
        dao.deleteConflictsBySyncId(tombstone.syncId)
        when (tombstone.entityType) {
            DeletionTombstone.TYPE_BUSINESS -> {
                val biz = dao.getBusinessBySyncId(tombstone.syncId)
                if (biz != null) {
                    deleteBusiness(biz.id, emitTombstone = false)
                } else {
                    dao.hardDeleteBusinessBySyncId(tombstone.syncId)
                }
            }
            DeletionTombstone.TYPE_PRODUCT -> dao.hardDeleteProductBySyncId(tombstone.syncId)
            DeletionTombstone.TYPE_PARTY -> {
                dao.getPartyBySyncId(tombstone.syncId)?.let { p ->
                    dao.detachPurchasesBySupplierId(p.id)
                    dao.detachSalesByCustomerId(p.id)
                    dao.detachDiaryByPartyId(p.id)
                }
                dao.hardDeletePartyBySyncId(tombstone.syncId)
            }
            DeletionTombstone.TYPE_KHATA -> dao.hardDeleteKhataTransactionBySyncId(tombstone.syncId)
            DeletionTombstone.TYPE_SALE -> {
                dao.getSaleBySyncId(tombstone.syncId)?.let { s -> dao.detachKhataRefBySaleId(s.id) }
                dao.deleteSaleItemsBySaleSyncId(tombstone.syncId)
                dao.hardDeleteSaleBySyncId(tombstone.syncId)
            }
            DeletionTombstone.TYPE_EXPENSE -> dao.hardDeleteExpenseBySyncId(tombstone.syncId)
            DeletionTombstone.TYPE_DIARY -> dao.hardDeleteDiaryEntryBySyncId(tombstone.syncId)
            DeletionTombstone.TYPE_PURCHASE -> {
                dao.deletePurchaseItemsByPurchaseSyncId(tombstone.syncId)
                dao.hardDeletePurchaseBySyncId(tombstone.syncId)
            }
            DeletionTombstone.TYPE_SALE_RETURN -> dao.hardDeleteSaleReturnBySyncId(tombstone.syncId)
            DeletionTombstone.TYPE_PURCHASE_RETURN -> dao.hardDeletePurchaseReturnBySyncId(tombstone.syncId)
        }
    }

    private suspend fun isTombstoned(syncId: String, businessSyncId: String = ""): Boolean {
        if (syncId.isNotBlank() && dao.getTombstoneBySyncId(syncId) != null) return true
        if (businessSyncId.isNotBlank() && dao.getTombstoneBySyncId(businessSyncId) != null) return true
        return false
    }

    suspend fun resetAllFailedToPending() {
        dao.resetFailedBusinessesToPending()
        dao.resetFailedProductsToPending()
        dao.resetFailedPartiesToPending()
        dao.resetFailedSalesToPending()
        dao.resetFailedKhataToPending()
        dao.resetFailedExpensesToPending()
        dao.resetFailedPurchasesToPending()
        dao.resetFailedSaleReturnsToPending()
        dao.resetFailedPurchaseReturnsToPending()
        dao.resetFailedStockMovementsToPending()
        dao.resetFailedCashBankAccountsToPending()
        dao.resetFailedCashBankTransactionsToPending()
        dao.resetFailedAuditLogsToPending()
        dao.resetFailedDiaryEntriesToPending()
        dao.resetFailedTombstonesToPending()
    }

    private suspend fun recordOrUpdateConflict(
        entityType: String,
        localEntityId: Long,
        syncId: String,
        recordLabel: String,
        localSummary: String,
        cloudSummary: String,
        cloudPayloadJson: String,
        localUpdatedAt: Long,
        cloudUpdatedAt: Long,
        localRevision: Int,
        cloudRevision: Int,
        cloudUpdatedByDevice: String
    ) {
        val existing = dao.getUnresolvedConflictBySyncId(entityType, syncId)
        val conflict = SyncConflict(
            id = existing?.id ?: 0L,
            entityType = entityType,
            localEntityId = localEntityId,
            syncId = syncId,
            recordLabel = recordLabel,
            localSummary = localSummary,
            cloudSummary = cloudSummary,
            cloudPayloadJson = cloudPayloadJson,
            localUpdatedAt = localUpdatedAt,
            cloudUpdatedAt = cloudUpdatedAt,
            localRevision = localRevision,
            cloudRevision = cloudRevision,
            cloudUpdatedByDevice = cloudUpdatedByDevice.ifBlank { "Remote Device" }
        )
        dao.insertConflict(conflict)
    }

    private suspend fun resolveCloudTargetBusinessId(businessSyncId: String): Long {
        if (businessSyncId.isNotBlank()) {
            dao.getBusinessBySyncId(businessSyncId)?.let { return it.id }
        }
        val all = dao.getAllBusinessesSync()
        return (all.firstOrNull { !it.isDeleted } ?: all.firstOrNull())?.id ?: 1L
    }

    private suspend fun migrateBusinessSyncIdReferences(businessId: Long, canonicalBizSyncId: String) {
        if (canonicalBizSyncId.isBlank()) return
        dao.getAllProductsSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateProduct(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllPartiesSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateParty(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllSalesSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateSale(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllKhataTransactionsSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateKhataTransaction(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllExpensesSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateExpense(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllDiaryEntriesSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateDiaryEntry(it.copy(businessSyncId = canonicalBizSyncId))
        }
        dao.getAllCashBankAccountsSync().filter { it.businessId == businessId && it.businessSyncId != canonicalBizSyncId }.forEach {
            dao.updateCashBankAccount(it.copy(businessSyncId = canonicalBizSyncId))
        }
    }

    private fun mergeBusinessProvenance(cloud: BusinessProfile, local: BusinessProfile): BusinessProfile = cloud.copy(
        createdByDeviceId = cloud.createdByDeviceId.ifBlank { local.createdByDeviceId },
        createdByUserId = cloud.createdByUserId.ifBlank { local.createdByUserId },
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByDeviceId = cloud.deletedByDeviceId.ifBlank { if (cloud.isDeleted) local.deletedByDeviceId else "" },
        deletedByDeviceName = cloud.deletedByDeviceName.ifBlank { if (cloud.isDeleted) local.deletedByDeviceName else "" },
        deletedByRole = cloud.deletedByRole.ifBlank { if (cloud.isDeleted) local.deletedByRole else "" },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergeProductProvenance(cloud: ProductItem, local: ProductItem): ProductItem = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergePartyProvenance(cloud: CustomerParty, local: CustomerParty): CustomerParty = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergeKhataProvenance(cloud: KhataTransaction, local: KhataTransaction): KhataTransaction = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergeSaleProvenance(cloud: SaleInvoice, local: SaleInvoice): SaleInvoice = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergeExpenseProvenance(cloud: BusinessExpense, local: BusinessExpense): BusinessExpense = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    private fun mergeDiaryProvenance(cloud: DiaryEntry, local: DiaryEntry): DiaryEntry = cloud.copy(
        createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
        createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
        createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
        deletedByDeviceId = cloud.deletedByDeviceId.ifBlank { if (cloud.isDeleted) local.deletedByDeviceId else "" },
        deletedByRole = cloud.deletedByRole.ifBlank { if (cloud.isDeleted) local.deletedByRole else "" },
        deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
        deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
        deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" }
    )

    suspend fun stampOwnBusinessesWithDeviceId(
        ownDeviceId: String,
        excludedSyncIds: Set<String> = emptySet()
    ) = cloudUpsertMutex.withLock {
        val cleanOwnId = ownDeviceId.trim()
        if (cleanOwnId.isBlank()) return@withLock
        val allBiz = dao.getAllBusinessesSync().filter { !it.isDeleted }
        allBiz.forEach { biz ->
            if (biz.createdByDeviceId.isBlank() && biz.syncId !in excludedSyncIds) {
                dao.updateBusiness(
                    biz.copy(
                        createdByDeviceId = cleanOwnId,
                        updatedAt = System.currentTimeMillis(),
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }
    }

    /**
     * Prevents secondary devices from keeping/pushing an orphaned auto-created default "IPKbizpro"
     * profile and starter seed rows when linking to Main Device's single shared workspace.
     */
    suspend fun prepareSecondaryDeviceForSharedWorkspace(mainBusinessName: String = "") = cloudUpsertMutex.withLock {
        val allBiz = dao.getAllBusinessesSync().filter { !it.isDeleted }
        val untouchedPlaceholderBizIds = mutableSetOf<Long>()
        if (allBiz.size == 1) {
            val sole = allBiz.first()
            if (sole.createdByDeviceId.isBlank()) {
                untouchedPlaceholderBizIds.add(sole.id)
                val targetName = mainBusinessName.trim().ifBlank { sole.name }
                dao.updateBusiness(
                    sole.copy(
                        name = targetName,
                        syncStatus = SyncStatus.SYNCED
                    )
                )
            }
        }
        // Mark pre-link auto-seeded starter items/accounts/audit logs as SYNCED so 2nd device never pushes
        // empty starter catalog/system audit rows to Main Admin or fails initial link sync on them.
        if (untouchedPlaceholderBizIds.isNotEmpty()) {
            dao.getAllProductsSync()
                .filter { it.businessId in untouchedPlaceholderBizIds && it.createdByDeviceId.isBlank() && it.syncStatus != SyncStatus.SYNCED }
                .forEach { dao.markProductSyncStatus(it.id, SyncStatus.SYNCED) }
            dao.getAllCashBankAccountsSync()
                .filter { it.businessId in untouchedPlaceholderBizIds && it.createdByDeviceId.isBlank() && it.syncStatus != SyncStatus.SYNCED }
                .forEach { dao.markCashBankAccountSyncStatus(it.id, SyncStatus.SYNCED) }
            dao.getAllAuditLogsSync()
                .filter { it.businessId in untouchedPlaceholderBizIds && it.deviceId.isBlank() && it.syncStatus != SyncStatus.SYNCED }
                .forEach { dao.markAuditLogSyncStatus(it.id, SyncStatus.SYNCED) }
        }
        val settingsNow = dao.getSettings().first()
        if (settingsNow != null && mainBusinessName.isNotBlank()) {
            dao.saveSettings(settingsNow.copy(shopName = mainBusinessName.trim()))
        }
    }

    suspend fun upsertBusinessFromCloud(
        cloud: BusinessProfile,
        currentDeviceId: String = "",
        isSecondaryDevice: Boolean = false,
        isLocalPrimaryAdmin: Boolean = !isSecondaryDevice,
        protectedOwnDeviceId: String = ""
    ) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId)) return@withLock
        // Case 3 Protection: Main Account NEVER displays or imports a 2nd device's own private business profiles
        if (!isSecondaryDevice && cloud.createdByDeviceId.startsWith("dev_counter") &&
            cloud.createdByDeviceId != currentDeviceId
        ) {
            return@withLock
        }
        val bySync = dao.getBusinessBySyncId(cloud.syncId)
        val byNameCandidate = if (bySync == null) dao.getBusinessByName(cloud.name) else null
        val protectOwnSameName = protectedOwnDeviceId.isNotBlank() &&
            byNameCandidate != null &&
            byNameCandidate.createdByDeviceId.trim() == protectedOwnDeviceId.trim() &&
            cloud.createdByDeviceId.trim() != protectedOwnDeviceId.trim()
        val byName = bySync ?: byNameCandidate?.takeUnless { protectOwnSameName }
        val adoptedPlaceholder = if (byName == null && isSecondaryDevice && protectedOwnDeviceId.isBlank()) {
            val candidates = dao.getAllBusinessesSync().filter {
                !it.isDeleted && (
                    it.createdByDeviceId.isBlank() ||
                        (cloud.createdByDeviceId.isNotBlank() && it.createdByDeviceId == cloud.createdByDeviceId)
                    )
            }
            if (candidates.size == 1) candidates.first() else candidates.firstOrNull { it.createdByDeviceId.isBlank() }
        } else null
        val local = byName ?: adoptedPlaceholder
        if (local != null) {
            if (bySync == null && local.syncId != cloud.syncId) {
                migrateBusinessSyncIdReferences(local.id, cloud.syncId)
            }
            // If this local row was merely an untouched default placeholder being replaced by Main Device's profile,
            // adopt Main Device's cloud business seamlessly with zero conflict.
            val isUntouchedPlaceholder = isSecondaryDevice && protectedOwnDeviceId.isBlank() && local.createdByDeviceId.isBlank()
            if (!isUntouchedPlaceholder && (
                    local.syncStatus == SyncStatus.CONFLICT ||
                    ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                        cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
                    )
            ) {
                val coreFieldsMatch = local.name.trim() == cloud.name.trim() &&
                    local.phone.trim() == cloud.phone.trim() &&
                    local.address.trim() == cloud.address.trim() &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateBusiness(mergeBusinessProvenance(cloud, local).copy(id = local.id, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_BUSINESS, local.syncId, "AUTO_MERGED_IDENTICAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateBusiness(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_BUSINESS, local.syncId, "AUTO_KEPT_LOCAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateBusiness(mergeBusinessProvenance(cloud, local).copy(id = local.id, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_BUSINESS, local.syncId, "AUTO_APPLIED_CLOUD")
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markBusinessSyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_BUSINESS,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Business: ${local.name}",
                            localSummary = "${local.name} (${local.phone})",
                            cloudSummary = "${cloud.name} (${cloud.phone})",
                            cloudPayloadJson = CloudConflictCodec.encodeBusiness(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceId
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision,
                    isUntouchedPlaceholder = isUntouchedPlaceholder
                )
            ) {
                reconcileSyncRelationshipsInternal()
                return@withLock
            }
            dao.updateBusiness(mergeBusinessProvenance(cloud, local).copy(id = local.id, syncStatus = SyncStatus.SYNCED))
            dao.resolveConflictsBySyncId(SyncConflict.TYPE_BUSINESS, local.syncId, "AUTO_SYNCED")
        } else {
            dao.insertBusiness(cloud.copy(id = 0, syncStatus = SyncStatus.SYNCED))
        }
        reconcileSyncRelationshipsInternal()
    }

    suspend fun upsertProductFromCloud(
        cloud: ProductItem,
        currentDeviceId: String = "",
        isLocalPrimaryAdmin: Boolean = false
    ) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isLegacySeedSyncId(cloud.syncId)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val bySync = dao.getProductBySyncId(cloud.syncId)
        val local = bySync
            ?: (if (cloud.skuCode.isNotBlank() || cloud.barcode.isNotBlank()) {
                dao.getProductBySkuOrBarcodeIncludingDeleted(targetBizId, cloud.skuCode, cloud.barcode)
            } else null)
            ?: dao.getProductByNameIncludingDeleted(targetBizId, cloud.name)
        if (local != null) {
            if (local.syncStatus == SyncStatus.CONFLICT ||
                ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                    cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
            ) {
                val coreFieldsMatch = local.name.trim() == cloud.name.trim() &&
                    abs(local.salePrice - cloud.salePrice) < 0.01 &&
                    abs(local.purchasePrice - cloud.purchasePrice) < 0.01 &&
                    local.stockQuantity == cloud.stockQuantity &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = local.stockQuantity != cloud.stockQuantity ||
                        abs(local.salePrice - cloud.salePrice) >= 0.01 ||
                        local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateProduct(mergeProductProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PRODUCT, local.syncId, "AUTO_MERGED_IDENTICAL")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateProduct(local.copy(businessId = targetBizId, revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PRODUCT, local.syncId, "AUTO_KEPT_LOCAL")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateProduct(mergeProductProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PRODUCT, local.syncId, "AUTO_APPLIED_CLOUD")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markProductSyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_PRODUCT,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Product: ${local.name}",
                            localSummary = "Qty: ${local.stockQuantity} ${local.unit}, Price: ${local.salePrice.toLong()}",
                            cloudSummary = "Qty: ${cloud.stockQuantity} ${cloud.unit}, Price: ${cloud.salePrice.toLong()}",
                            cloudPayloadJson = CloudConflictCodec.encodeProduct(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceName
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateProduct(local.copy(syncId = cloud.syncId, businessId = targetBizId))
                }
                reconcileSyncRelationshipsInternal()
                return@withLock
            }
            dao.updateProduct(mergeProductProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
            dao.resolveConflictsBySyncId(SyncConflict.TYPE_PRODUCT, local.syncId, "AUTO_SYNCED")
        } else {
            dao.insertProduct(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
        reconcileSyncRelationshipsInternal()
    }

    suspend fun upsertPartyFromCloud(
        cloud: CustomerParty,
        currentDeviceId: String = "",
        isLocalPrimaryAdmin: Boolean = false
    ) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isLegacySeedSyncId(cloud.syncId)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val bySync = dao.getPartyBySyncId(cloud.syncId)
        val cloudDigits = cloud.phone.filter { it.isDigit() }
        val local = bySync
            ?: dao.getPartyByNaturalKeyIncludingDeleted(targetBizId, cloud.partyType, cloud.name)
                ?.takeIf { matched ->
                    val matchedDigits = matched.phone.filter { it.isDigit() }
                    cloudDigits == matchedDigits ||
                        (cloudDigits.isNotEmpty() && matchedDigits.isNotEmpty() && cloudDigits == matchedDigits)
                }
        if (local != null) {
            if (bySync == null && local.syncId != cloud.syncId) {
                dao.getAllKhataTransactionsSync().filter { it.partyId == local.id && it.partySyncId != cloud.syncId }.forEach {
                    dao.updateKhataTransaction(it.copy(partySyncId = cloud.syncId))
                }
            }
            if (local.syncStatus == SyncStatus.CONFLICT ||
                ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                    cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
            ) {
                val coreFieldsMatch = local.name.trim() == cloud.name.trim() &&
                    local.phone.trim() == cloud.phone.trim() &&
                    abs(local.currentBalance - cloud.currentBalance) < 0.01 &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = abs(local.currentBalance - cloud.currentBalance) >= 0.01 ||
                        local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateParty(mergePartyProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PARTY, local.syncId, "AUTO_MERGED_IDENTICAL")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateParty(local.copy(businessId = targetBizId, revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PARTY, local.syncId, "AUTO_KEPT_LOCAL")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateParty(mergePartyProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_PARTY, local.syncId, "AUTO_APPLIED_CLOUD")
                        reconcileSyncRelationshipsInternal()
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markPartySyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_PARTY,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Party: ${local.name}",
                            localSummary = "${local.name} • Balance: ${local.currentBalance.toLong()}",
                            cloudSummary = "${cloud.name} • Balance: ${cloud.currentBalance.toLong()}",
                            cloudPayloadJson = CloudConflictCodec.encodeParty(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceName
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateParty(local.copy(syncId = cloud.syncId, businessId = targetBizId))
                }
                reconcileSyncRelationshipsInternal()
                return@withLock
            }
            dao.updateParty(mergePartyProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
            dao.resolveConflictsBySyncId(SyncConflict.TYPE_PARTY, local.syncId, "AUTO_SYNCED")
        } else {
            dao.insertParty(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
        reconcileSyncRelationshipsInternal()
    }

    suspend fun upsertKhataTxFromCloud(
        cloud: KhataTransaction,
        currentDeviceId: String = "",
        isLocalPrimaryAdmin: Boolean = false
    ) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isLegacySeedSyncId(cloud.syncId)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val localParty = (if (cloud.partySyncId.isNotBlank()) dao.getPartyBySyncId(cloud.partySyncId) else null)
            ?: (if (cloud.partyName.isNotBlank()) dao.getPartyByNaturalKeyIncludingDeleted(targetBizId, cloud.partyType, cloud.partyName) else null)
        val targetPartyId = localParty?.id ?: cloud.partyId
        val bySync = dao.getKhataTransactionBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getKhataTxByNaturalKeyIncludingDeleted(
                targetBizId, targetPartyId, cloud.transactionType, cloud.amount, cloud.timestamp, cloud.note
            )
        if (local != null) {
            if (local.syncStatus == SyncStatus.CONFLICT ||
                ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                    cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
            ) {
                val coreFieldsMatch = abs(local.amount - cloud.amount) < 0.01 &&
                    local.transactionType == cloud.transactionType &&
                    local.note.trim() == cloud.note.trim() &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = abs(local.amount - cloud.amount) >= 0.01 ||
                        local.transactionType != cloud.transactionType ||
                        local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateKhataTransaction(mergeKhataProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, partyId = targetPartyId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_KHATA, local.syncId, "AUTO_MERGED_IDENTICAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateKhataTransaction(local.copy(businessId = targetBizId, partyId = targetPartyId, revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_KHATA, local.syncId, "AUTO_KEPT_LOCAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateKhataTransaction(mergeKhataProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, partyId = targetPartyId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_KHATA, local.syncId, "AUTO_APPLIED_CLOUD")
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markKhataTransactionSyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_KHATA,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Khata: ${local.partyName}",
                            localSummary = "${local.transactionType} ${local.amount.toLong()} (${local.note})",
                            cloudSummary = "${cloud.transactionType} ${cloud.amount.toLong()} (${cloud.note})",
                            cloudPayloadJson = CloudConflictCodec.encodeKhataTx(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceName
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateKhataTransaction(local.copy(syncId = cloud.syncId, businessId = targetBizId, partyId = targetPartyId))
                }
                return@withLock
            }
            dao.updateKhataTransaction(
                mergeKhataProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, partyId = targetPartyId, syncStatus = SyncStatus.SYNCED)
            )
            dao.resolveConflictsBySyncId(SyncConflict.TYPE_KHATA, local.syncId, "AUTO_SYNCED")
        } else {
            dao.insertKhataTransaction(
                cloud.copy(id = 0, businessId = targetBizId, partyId = targetPartyId, syncStatus = SyncStatus.SYNCED)
            )
        }
    }

    suspend fun upsertSaleFromCloud(
        cloud: SaleInvoice,
        cloudItems: List<SaleInvoiceItem>,
        currentDeviceId: String = "",
        isLocalPrimaryAdmin: Boolean = false
    ) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isLegacySeedSyncId(cloud.syncId)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val localParty = if (cloud.customerSyncId.isNotBlank()) dao.getPartyBySyncId(cloud.customerSyncId) else null
        val bySync = dao.getSaleBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getSaleByNaturalKeyIncludingDeleted(targetBizId, cloud.idempotencyKey, cloud.invoiceNumber, cloud.grandTotal, cloud.timestamp)
        if (local != null) {
            if (local.syncStatus == SyncStatus.CONFLICT ||
                ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                    cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
            ) {
                val coreFieldsMatch = abs(local.grandTotal - cloud.grandTotal) < 0.01 &&
                    abs(local.paidAmount - cloud.paidAmount) < 0.01 &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = abs(local.grandTotal - cloud.grandTotal) >= 0.01 ||
                        abs(local.paidAmount - cloud.paidAmount) >= 0.01 ||
                        local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateSale(mergeSaleProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, customerId = localParty?.id, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_SALE, local.syncId, "AUTO_MERGED_IDENTICAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateSale(local.copy(businessId = targetBizId, customerId = localParty?.id ?: local.customerId, revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_SALE, local.syncId, "AUTO_KEPT_LOCAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateSale(mergeSaleProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, customerId = localParty?.id, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_SALE, local.syncId, "AUTO_APPLIED_CLOUD")
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markSaleSyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_SALE,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Bill #${local.invoiceNumber}",
                            localSummary = "${local.customerName} • Total ${local.grandTotal.toLong()}",
                            cloudSummary = "${cloud.customerName} • Total ${cloud.grandTotal.toLong()}",
                            cloudPayloadJson = CloudConflictCodec.encodeSale(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceName
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateSale(local.copy(syncId = cloud.syncId, businessId = targetBizId))
                    dao.repointSaleItemsSaleId(local.id, local.id, cloud.syncId)
                }
                return@withLock
            }
            dao.updateSale(
                mergeSaleProvenance(cloud, local).copy(
                    id = local.id,
                    businessId = targetBizId,
                    customerId = localParty?.id,
                    syncStatus = SyncStatus.SYNCED
                )
            )
            dao.resolveConflictsBySyncId(SyncConflict.TYPE_SALE, local.syncId, "AUTO_SYNCED")
            if (cloudItems.isNotEmpty() && dao.getSaleItemsSync(local.id).isEmpty()) {
                dao.insertSaleItems(cloudItems.map { it.copy(id = 0, saleId = local.id, saleSyncId = cloud.syncId) })
            }
        } else {
            val insertedSaleId = dao.insertSale(
                cloud.copy(
                    id = 0,
                    businessId = targetBizId,
                    customerId = localParty?.id,
                    syncStatus = SyncStatus.SYNCED
                )
            )
            if (cloudItems.isNotEmpty()) {
                dao.insertSaleItems(cloudItems.map { it.copy(id = 0, saleId = insertedSaleId, saleSyncId = cloud.syncId) })
            }
        }
    }

    suspend fun upsertExpenseFromCloud(
        cloud: BusinessExpense,
        currentDeviceId: String = "",
        isLocalPrimaryAdmin: Boolean = false
    ) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isLegacySeedSyncId(cloud.syncId)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val bySync = dao.getExpenseBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getExpenseByNaturalKeyIncludingDeleted(targetBizId, cloud.category, cloud.amount, cloud.timestamp, cloud.note)
        if (local != null) {
            if (local.syncStatus == SyncStatus.CONFLICT ||
                ((local.syncStatus == SyncStatus.PENDING || local.syncStatus == SyncStatus.FAILED) &&
                    cloud.createdByDeviceId.isNotBlank() && cloud.createdByDeviceId != currentDeviceId)
            ) {
                val coreFieldsMatch = abs(local.amount - cloud.amount) < 0.01 &&
                    local.category.trim() == cloud.category.trim() &&
                    local.note.trim() == cloud.note.trim() &&
                    local.isDeleted == cloud.isDeleted
                val isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() &&
                    !cloud.createdByDeviceId.startsWith("dev_counter")
                val eval = AutoConflictResolver.evaluate(
                    coreFieldsMatch = coreFieldsMatch,
                    localUpdatedAt = local.updatedAt,
                    cloudUpdatedAt = cloud.updatedAt,
                    localRevision = local.revision,
                    cloudRevision = cloud.revision,
                    isLocalPrimaryAdmin = isLocalPrimaryAdmin,
                    isCloudFromMainAdmin = isCloudFromMainAdmin,
                    isCriticalFinancialDivergence = abs(local.amount - cloud.amount) >= 0.01 ||
                        local.isDeleted != cloud.isDeleted
                )
                when (eval.outcome) {
                    ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL -> {
                        dao.updateExpense(mergeExpenseProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_EXPENSE, local.syncId, "AUTO_MERGED_IDENTICAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                        val nextRev = maxOf(local.revision, cloud.revision) + 1
                        dao.updateExpense(local.copy(businessId = targetBizId, revision = nextRev, syncStatus = SyncStatus.PENDING))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_EXPENSE, local.syncId, "AUTO_KEPT_LOCAL")
                        return@withLock
                    }
                    ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                        dao.updateExpense(mergeExpenseProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
                        dao.resolveConflictsBySyncId(SyncConflict.TYPE_EXPENSE, local.syncId, "AUTO_APPLIED_CLOUD")
                        return@withLock
                    }
                    ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> {
                        if (local.syncStatus != SyncStatus.CONFLICT) {
                            dao.markExpenseSyncStatus(local.id, SyncStatus.CONFLICT)
                        }
                        recordOrUpdateConflict(
                            entityType = SyncConflict.TYPE_EXPENSE,
                            localEntityId = local.id,
                            syncId = local.syncId,
                            recordLabel = "Expense: ${local.category}",
                            localSummary = "${local.category} • ${local.amount.toLong()} (${local.note})",
                            cloudSummary = "${cloud.category} • ${cloud.amount.toLong()} (${cloud.note})",
                            cloudPayloadJson = CloudConflictCodec.encodeExpense(cloud),
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            cloudUpdatedByDevice = cloud.createdByDeviceName
                        )
                        return@withLock
                    }
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateExpense(local.copy(syncId = cloud.syncId, businessId = targetBizId))
                }
                return@withLock
            }
            dao.updateExpense(mergeExpenseProvenance(cloud, local).copy(id = local.id, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        } else {
            dao.insertExpense(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
    }

    suspend fun upsertPurchaseFromCloud(cloud: PurchaseInvoice, cloudItems: List<PurchaseInvoiceItem>) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val localSup = if (cloud.supplierSyncId.isNotBlank()) dao.getPartyBySyncId(cloud.supplierSyncId) else null
        val bySync = dao.getPurchaseBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getPurchaseByNaturalKeyIncludingDeleted(targetBizId, cloud.idempotencyKey, cloud.invoiceNumber, cloud.grandTotal, cloud.timestamp)
        if (local != null) {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) return@withLock
            dao.updatePurchase(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    supplierId = localSup?.id ?: local.supplierId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    deletedByUserName = cloud.deletedByUserName.ifBlank { if (cloud.isDeleted) local.deletedByUserName else "" },
                    deletedByGmail = cloud.deletedByGmail.ifBlank { if (cloud.isDeleted) local.deletedByGmail else "" },
                    deletedByDeviceModel = cloud.deletedByDeviceModel.ifBlank { if (cloud.isDeleted) local.deletedByDeviceModel else "" },
                    syncStatus = SyncStatus.SYNCED
                )
            )
            if (cloudItems.isNotEmpty() && dao.getPurchaseItemsSync(local.id).isEmpty()) {
                dao.insertPurchaseItems(cloudItems.map { it.copy(id = 0, purchaseId = local.id, purchaseSyncId = cloud.syncId, businessId = targetBizId) })
            }
        } else {
            val purId = dao.insertPurchase(cloud.copy(id = 0, businessId = targetBizId, supplierId = localSup?.id, syncStatus = SyncStatus.SYNCED))
            if (cloudItems.isNotEmpty()) {
                dao.insertPurchaseItems(cloudItems.map { it.copy(id = 0, purchaseId = purId, purchaseSyncId = cloud.syncId, businessId = targetBizId) })
            }
        }
    }

    suspend fun upsertSaleReturnFromCloud(cloud: SaleReturn) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val local = dao.getSaleReturnBySyncId(cloud.syncId)
            ?: dao.getSaleReturnByNaturalKey(targetBizId, cloud.returnNumber, cloud.timestamp)
        if (local != null) {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) return@withLock
            dao.updateSaleReturn(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        } else {
            dao.insertSaleReturn(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
    }

    suspend fun upsertPurchaseReturnFromCloud(cloud: PurchaseReturn) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val local = dao.getPurchaseReturnBySyncId(cloud.syncId)
            ?: dao.getPurchaseReturnByNaturalKey(targetBizId, cloud.returnNumber, cloud.timestamp)
        if (local != null) {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) return@withLock
            dao.updatePurchaseReturn(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        } else {
            dao.insertPurchaseReturn(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
    }

    suspend fun upsertStockMovementFromCloud(cloud: StockMovement) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val localProdId = dao.getProductBySyncId(cloud.productSyncId)?.id ?: cloud.productId
        val local = dao.getStockMovementBySyncId(cloud.syncId)
            ?: dao.getStockMovementByNaturalKey(targetBizId, localProdId, cloud.movementType, cloud.previousQty, cloud.newQty, cloud.timestamp)
        if (local == null) {
            dao.insertStockMovement(cloud.copy(id = 0, businessId = targetBizId, productId = localProdId, syncStatus = SyncStatus.SYNCED))
        } else {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) return@withLock
            dao.updateStockMovement(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    productId = localProdId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }

    suspend fun upsertCashBankAccountFromCloud(cloud: CashBankAccount) = cloudUpsertMutex.withLock {
        if (SeedDataSanitizer.isUntouchedPlaceholderBank(cloud)) return@withLock
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val bySync = dao.getCashBankAccountBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getCashBankAccountByNaturalKey(targetBizId, cloud.accountType, cloud.accountName)
        if (local != null) {
            if (bySync == null && local.syncId != cloud.syncId) {
                dao.getAllCashBankTransactionsSync().filter { it.accountId == local.id && it.accountSyncId != cloud.syncId }.forEach {
                    dao.updateCashBankTransaction(it.copy(accountSyncId = cloud.syncId))
                }
            }
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                reconcileSyncRelationshipsInternal()
                return@withLock
            }
            dao.updateCashBankAccount(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        } else {
            dao.insertCashBankAccount(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        }
        reconcileSyncRelationshipsInternal()
    }

    suspend fun upsertCashBankTransactionFromCloud(cloud: CashBankTransaction) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val targetAccId = dao.getCashBankAccountBySyncId(cloud.accountSyncId)?.id ?: cloud.accountId
        val local = dao.getCashBankTransactionBySyncId(cloud.syncId)
            ?: dao.getCashBankTxByNaturalKey(targetBizId, targetAccId, cloud.txType, cloud.amount, cloud.timestamp, cloud.note)
        if (local == null) {
            dao.insertCashBankTransaction(cloud.copy(id = 0, businessId = targetBizId, accountId = targetAccId, syncStatus = SyncStatus.SYNCED))
        } else {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) return@withLock
            dao.updateCashBankTransaction(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    accountId = targetAccId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }

    suspend fun upsertAuditLogFromCloud(cloud: AuditLog) = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val local = dao.getAuditLogBySyncId(cloud.syncId)
        if (local == null) {
            dao.insertAuditLog(cloud.copy(id = 0, businessId = targetBizId, syncStatus = SyncStatus.SYNCED))
        } else {
            if (cloud.updatedAt > 0L && local.updatedAt >= cloud.updatedAt) return@withLock
            dao.updateAuditLog(
                cloud.copy(
                    id = local.id,
                    businessId = targetBizId,
                    createdByUserName = cloud.createdByUserName.ifBlank { local.createdByUserName },
                    createdByGmail = cloud.createdByGmail.ifBlank { local.createdByGmail },
                    createdByDeviceModel = cloud.createdByDeviceModel.ifBlank { local.createdByDeviceModel },
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }

    suspend fun upsertDiaryEntryFromCloud(cloud: DiaryEntry, currentDeviceId: String = "") = cloudUpsertMutex.withLock {
        if (isTombstoned(cloud.syncId, cloud.businessSyncId)) return@withLock
        val targetBizId = resolveCloudTargetBusinessId(cloud.businessSyncId)
        val bySync = dao.getDiaryEntryBySyncId(cloud.syncId)
        val local = bySync
            ?: dao.getDiaryEntryByNaturalKeyIncludingDeleted(targetBizId, cloud.title, cloud.entryTimestamp, cloud.content)
        if (local != null) {
            if (SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = local.syncStatus,
                    localUpdatedAt = local.updatedAt,
                    localRevision = local.revision,
                    incomingUpdatedAt = cloud.updatedAt,
                    incomingRevision = cloud.revision
                )
            ) {
                if (bySync == null && local.syncId != cloud.syncId) {
                    dao.updateDiaryEntry(local.copy(syncId = cloud.syncId, businessId = targetBizId))
                }
                return@withLock
            }
            dao.updateDiaryEntry(
                mergeDiaryProvenance(cloud, local).copy(
                    id = local.id,
                    businessId = targetBizId,
                    syncStatus = SyncStatus.SYNCED
                )
            )
        } else {
            dao.insertDiaryEntry(
                cloud.copy(
                    id = 0,
                    businessId = targetBizId,
                    syncStatus = SyncStatus.SYNCED
                )
            )
        }
    }

    suspend fun resolveConflictKeepLocal(conflictId: Long) {
        val conflict = dao.getConflictById(conflictId) ?: return
        val nextRev = maxOf(conflict.localRevision, conflict.cloudRevision) + 1
        val now = System.currentTimeMillis()
        when (conflict.entityType) {
            SyncConflict.TYPE_BUSINESS -> {
                dao.getBusinessById(conflict.localEntityId)?.let { b ->
                    dao.updateBusiness(b.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
            SyncConflict.TYPE_PRODUCT -> {
                dao.getProductById(conflict.localEntityId)?.let { p ->
                    dao.updateProduct(p.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
            SyncConflict.TYPE_PARTY -> {
                dao.getPartyById(conflict.localEntityId)?.let { p ->
                    dao.updateParty(p.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
            SyncConflict.TYPE_KHATA -> {
                dao.getKhataTransactionById(conflict.localEntityId)?.let { k ->
                    dao.updateKhataTransaction(k.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
            SyncConflict.TYPE_SALE -> {
                dao.getSaleById(conflict.localEntityId)?.let { s ->
                    dao.updateSale(s.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
            SyncConflict.TYPE_EXPENSE -> {
                dao.getExpenseById(conflict.localEntityId)?.let { e ->
                    dao.updateExpense(e.copy(revision = nextRev, updatedAt = now, syncStatus = SyncStatus.PENDING))
                }
            }
        }
        dao.markConflictResolved(conflictId, "KEEP_LOCAL")
    }

    suspend fun resolveConflictUseCloud(conflictId: Long) {
        val conflict = dao.getConflictById(conflictId) ?: return
        when (conflict.entityType) {
            SyncConflict.TYPE_BUSINESS -> {
                val decoded = CloudConflictCodec.decodeBusiness(conflict.cloudPayloadJson, conflict.localEntityId)
                dao.updateBusiness(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
            SyncConflict.TYPE_PRODUCT -> {
                val existing = dao.getProductById(conflict.localEntityId)
                val targetBizId = existing?.businessId ?: dao.getBusinessBySyncId(
                    CloudConflictCodec.decodeProduct(conflict.cloudPayloadJson, conflict.localEntityId, 1L).businessSyncId
                )?.id ?: 1L
                val decoded = CloudConflictCodec.decodeProduct(conflict.cloudPayloadJson, conflict.localEntityId, targetBizId)
                dao.updateProduct(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
            SyncConflict.TYPE_PARTY -> {
                val existing = dao.getPartyById(conflict.localEntityId)
                val targetBizId = existing?.businessId ?: 1L
                val decoded = CloudConflictCodec.decodeParty(conflict.cloudPayloadJson, conflict.localEntityId, targetBizId)
                dao.updateParty(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
            SyncConflict.TYPE_KHATA -> {
                val existing = dao.getKhataTransactionById(conflict.localEntityId)
                val targetBizId = existing?.businessId ?: 1L
                val targetPartyId = existing?.partyId ?: 0L
                val decoded = CloudConflictCodec.decodeKhataTx(conflict.cloudPayloadJson, conflict.localEntityId, targetBizId, targetPartyId)
                dao.updateKhataTransaction(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
            SyncConflict.TYPE_SALE -> {
                val existing = dao.getSaleById(conflict.localEntityId)
                val targetBizId = existing?.businessId ?: 1L
                val decoded = CloudConflictCodec.decodeSale(conflict.cloudPayloadJson, conflict.localEntityId, targetBizId, existing?.customerId)
                dao.updateSale(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
            SyncConflict.TYPE_EXPENSE -> {
                val existing = dao.getExpenseById(conflict.localEntityId)
                val targetBizId = existing?.businessId ?: 1L
                val decoded = CloudConflictCodec.decodeExpense(conflict.cloudPayloadJson, conflict.localEntityId, targetBizId)
                dao.updateExpense(decoded.copy(syncStatus = SyncStatus.SYNCED))
            }
        }
        dao.markConflictResolved(conflictId, "USE_CLOUD")
    }

    /**
     * Sweeps any persisted unresolved sync conflicts (including identical-value or deterministic timestamp/Main-Device
     * winners from earlier sync cycles) and auto-resolves them cleanly without blocking the sync queue.
     */
    suspend fun autoResolveSafeConflicts(isPrimaryAdmin: Boolean = false) = cloudUpsertMutex.withLock {
        val unresolved = dao.getUnresolvedConflictsSync()
        if (unresolved.isEmpty()) return@withLock
        for (conflict in unresolved) {
            try {
                when (conflict.entityType) {
                    SyncConflict.TYPE_BUSINESS -> {
                        val local = dao.getBusinessById(conflict.localEntityId)
                            ?: dao.getBusinessBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeBusiness(conflict.cloudPayloadJson, local.id)
                        val match = local.name.trim() == cloud.name.trim() &&
                            local.phone.trim() == cloud.phone.trim() &&
                            local.address.trim() == cloud.address.trim() &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateBusiness(mergeBusinessProvenance(cloud, local).copy(id = local.id, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateBusiness(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    SyncConflict.TYPE_PRODUCT -> {
                        val local = dao.getProductById(conflict.localEntityId)
                            ?: dao.getProductBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeProduct(conflict.cloudPayloadJson, local.id, local.businessId)
                        val match = local.name.trim() == cloud.name.trim() &&
                            abs(local.salePrice - cloud.salePrice) < 0.01 &&
                            abs(local.purchasePrice - cloud.purchasePrice) < 0.01 &&
                            local.stockQuantity == cloud.stockQuantity &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = local.stockQuantity != cloud.stockQuantity ||
                                abs(local.salePrice - cloud.salePrice) >= 0.01 ||
                                local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateProduct(mergeProductProvenance(cloud, local).copy(id = local.id, businessId = local.businessId, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateProduct(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    SyncConflict.TYPE_PARTY -> {
                        val local = dao.getPartyById(conflict.localEntityId)
                            ?: dao.getPartyBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeParty(conflict.cloudPayloadJson, local.id, local.businessId)
                        val match = local.name.trim() == cloud.name.trim() &&
                            local.phone.trim() == cloud.phone.trim() &&
                            abs(local.currentBalance - cloud.currentBalance) < 0.01 &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = abs(local.currentBalance - cloud.currentBalance) >= 0.01 ||
                                local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateParty(mergePartyProvenance(cloud, local).copy(id = local.id, businessId = local.businessId, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateParty(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    SyncConflict.TYPE_KHATA -> {
                        val local = dao.getKhataTransactionById(conflict.localEntityId)
                            ?: dao.getKhataTransactionBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeKhataTx(conflict.cloudPayloadJson, local.id, local.businessId, local.partyId)
                        val match = abs(local.amount - cloud.amount) < 0.01 &&
                            local.transactionType == cloud.transactionType &&
                            local.note.trim() == cloud.note.trim() &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = abs(local.amount - cloud.amount) >= 0.01 ||
                                local.transactionType != cloud.transactionType ||
                                local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateKhataTransaction(mergeKhataProvenance(cloud, local).copy(id = local.id, businessId = local.businessId, partyId = local.partyId, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateKhataTransaction(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    SyncConflict.TYPE_SALE -> {
                        val local = dao.getSaleById(conflict.localEntityId)
                            ?: dao.getSaleBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeSale(conflict.cloudPayloadJson, local.id, local.businessId, local.customerId)
                        val match = abs(local.grandTotal - cloud.grandTotal) < 0.01 &&
                            abs(local.paidAmount - cloud.paidAmount) < 0.01 &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = abs(local.grandTotal - cloud.grandTotal) >= 0.01 ||
                                abs(local.paidAmount - cloud.paidAmount) >= 0.01 ||
                                local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateSale(mergeSaleProvenance(cloud, local).copy(id = local.id, businessId = local.businessId, customerId = local.customerId, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateSale(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    SyncConflict.TYPE_EXPENSE -> {
                        val local = dao.getExpenseById(conflict.localEntityId)
                            ?: dao.getExpenseBySyncId(conflict.syncId)
                        if (local == null) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEANED_ORPHAN")
                            continue
                        }
                        if (local.syncStatus == SyncStatus.SYNCED) {
                            dao.markConflictResolved(conflict.id, "AUTO_CLEARED_SYNCED")
                            continue
                        }
                        val cloud = CloudConflictCodec.decodeExpense(conflict.cloudPayloadJson, local.id, local.businessId)
                        val match = abs(local.amount - cloud.amount) < 0.01 &&
                            local.category.trim() == cloud.category.trim() &&
                            local.note.trim() == cloud.note.trim() &&
                            local.isDeleted == cloud.isDeleted
                        val eval = AutoConflictResolver.evaluate(
                            coreFieldsMatch = match,
                            localUpdatedAt = local.updatedAt,
                            cloudUpdatedAt = cloud.updatedAt,
                            localRevision = local.revision,
                            cloudRevision = cloud.revision,
                            isLocalPrimaryAdmin = isPrimaryAdmin,
                            isCloudFromMainAdmin = cloud.createdByDeviceId.isNotBlank() && !cloud.createdByDeviceId.startsWith("dev_counter"),
                            isCriticalFinancialDivergence = abs(local.amount - cloud.amount) >= 0.01 ||
                                local.isDeleted != cloud.isDeleted
                        )
                        when (eval.outcome) {
                            ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL,
                            ConflictResolutionOutcome.AUTO_USE_CLOUD -> {
                                dao.updateExpense(mergeExpenseProvenance(cloud, local).copy(id = local.id, businessId = local.businessId, syncStatus = SyncStatus.SYNCED))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.AUTO_USE_LOCAL -> {
                                val nextRev = maxOf(local.revision, cloud.revision) + 1
                                dao.updateExpense(local.copy(revision = nextRev, syncStatus = SyncStatus.PENDING))
                                dao.markConflictResolved(conflict.id, eval.outcome.name)
                            }
                            ConflictResolutionOutcome.NEEDS_MANUAL_REVIEW -> Unit
                        }
                    }
                    else -> dao.markConflictResolved(conflict.id, "AUTO_CLEARED_UNKNOWN")
                }
            } catch (_: Exception) {
                // Never crash startup or sync on malformed legacy conflict payload; clear if local is already SYNCED
            }
        }
    }

    // =========================================================================
    // DEMO SEEDING & OFFLINE BACKUP/RESTORE
    // =========================================================================
    suspend fun seedInitialDataIfEmpty(forceDemoReset: Boolean = false) {
        if (!forceDemoReset && (
                dao.getAllProductsSync().isNotEmpty() ||
                dao.getAllPartiesSync().isNotEmpty() ||
                dao.getAllKhataTransactionsSync().isNotEmpty() ||
                dao.getAllSalesSync().isNotEmpty()
            )
        ) {
            return
        }
        erpHelper.ensureDefaultStaffRoles()
        val defBiz = ensureDefaultBusiness()
        val bId = defBiz.id
        val bSync = defBiz.syncId
        erpHelper.ensureDefaultCashBankAccounts(bId)

        dao.saveSettings(
            BusinessSettings(
                id = 1,
                shopName = defBiz.name,
                ownerName = defBiz.ownerName,
                phone = defBiz.phone,
                address = defBiz.address,
                currencySymbol = defBiz.currencySymbol,
                isTaxEnabled = false,
                taxRatePercent = 0.0,
                invoiceFooter = "Thank you for shopping with us! IPK Bizpro Computerized Bill."
            )
        )

        val sampleProducts = listOf(
            ProductItem(syncId = "seed_prd_1", businessId = bId, businessSyncId = bSync, name = "Dalda Cooking Oil 1L", category = "Groceries", barcode = "8964001001", purchasePrice = 480.0, salePrice = 540.0, stockQuantity = 35, lowStockAlert = 8, unit = "ltr"),
            ProductItem(syncId = "seed_prd_2", businessId = bId, businessSyncId = bSync, name = "Basmati Super Rice 5kg", category = "Groceries", barcode = "8964001002", purchasePrice = 1350.0, salePrice = 1600.0, stockQuantity = 20, lowStockAlert = 5, unit = "pack"),
            ProductItem(syncId = "seed_prd_3", businessId = bId, businessSyncId = bSync, name = "Fine Wheat Flour (Atta) 10kg", category = "Groceries", barcode = "8964001003", purchasePrice = 1100.0, salePrice = 1250.0, stockQuantity = 15, lowStockAlert = 4, unit = "pack"),
            ProductItem(syncId = "seed_prd_4", businessId = bId, businessSyncId = bSync, name = "White Sugar (Cheeni) 1kg", category = "Groceries", barcode = "8964001004", purchasePrice = 130.0, salePrice = 150.0, stockQuantity = 60, lowStockAlert = 10, unit = "kg"),
            ProductItem(syncId = "seed_prd_5", businessId = bId, businessSyncId = bSync, name = "Tapal Danedar Tea 400g", category = "Beverages", barcode = "8964001005", purchasePrice = 520.0, salePrice = 590.0, stockQuantity = 25, lowStockAlert = 6, unit = "pack"),
            ProductItem(syncId = "seed_prd_6", businessId = bId, businessSyncId = bSync, name = "Nestle MilkPak 1L", category = "Dairy", barcode = "8964001006", purchasePrice = 250.0, salePrice = 280.0, stockQuantity = 40, lowStockAlert = 10, unit = "pack"),
            ProductItem(syncId = "seed_prd_7", businessId = bId, businessSyncId = bSync, name = "Olper's Full Cream Milk 1L", category = "Dairy", barcode = "8964001007", purchasePrice = 255.0, salePrice = 285.0, stockQuantity = 3, lowStockAlert = 5, unit = "pack"),
            ProductItem(syncId = "seed_prd_8", businessId = bId, businessSyncId = bSync, name = "Lipton Yellow Label 200g", category = "Beverages", barcode = "8964001008", purchasePrice = 310.0, salePrice = 360.0, stockQuantity = 18, lowStockAlert = 5, unit = "pack"),
            ProductItem(syncId = "seed_prd_9", businessId = bId, businessSyncId = bSync, name = "Surf Excel 1kg Detergent", category = "Household", barcode = "8964001009", purchasePrice = 490.0, salePrice = 570.0, stockQuantity = 12, lowStockAlert = 5, unit = "pack"),
            ProductItem(syncId = "seed_prd_10", businessId = bId, businessSyncId = bSync, name = "Lifebuoy Total Soap 115g", category = "Personal Care", barcode = "8964001010", purchasePrice = 95.0, salePrice = 120.0, stockQuantity = 45, lowStockAlert = 10, unit = "pcs"),
            ProductItem(syncId = "seed_prd_11", businessId = bId, businessSyncId = bSync, name = "Colgate Total Toothpaste 140g", category = "Personal Care", barcode = "8964001011", purchasePrice = 210.0, salePrice = 260.0, stockQuantity = 2, lowStockAlert = 4, unit = "pcs"),
            ProductItem(syncId = "seed_prd_12", businessId = bId, businessSyncId = bSync, name = "Pepsi 1.5L Bottle", category = "Beverages", barcode = "8964001012", purchasePrice = 145.0, salePrice = 170.0, stockQuantity = 28, lowStockAlert = 6, unit = "bottle")
        )

        for (item in sampleProducts) {
            if (dao.getProductBySyncId(item.syncId) == null) {
                dao.insertProduct(item)
            }
        }

        val c1 = CustomerParty(syncId = "seed_party_cust_1", businessId = bId, businessSyncId = bSync, name = "Rashid Mahmood", phone = "+92 312 3456789", address = "House 14, Street 3", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 3450.0)
        val c2 = CustomerParty(syncId = "seed_party_cust_2", businessId = bId, businessSyncId = bSync, name = "Kamran Siddiqui", phone = "+92 333 4567890", address = "Flat 2B, Gulberg", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 1200.0)
        val c3 = CustomerParty(syncId = "seed_party_cust_3", businessId = bId, businessSyncId = bSync, name = "Bilal Ahmed", phone = "+92 345 5678901", address = "Main Bazar", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 0.0)
        val c1Id = dao.getPartyBySyncId(c1.syncId)?.id ?: dao.insertParty(c1)
        val c2Id = dao.getPartyBySyncId(c2.syncId)?.id ?: dao.insertParty(c2)
        if (dao.getPartyBySyncId(c3.syncId) == null) dao.insertParty(c3)

        if (dao.getPartyBySyncId("seed_party_sup_1") == null) {
            dao.insertParty(CustomerParty(syncId = "seed_party_sup_1", businessId = bId, businessSyncId = bSync, name = "Al-Rahim Wholesale Traders", phone = "+92 301 2233445", address = "Wholesale Market, Gunj Gate", partyType = CustomerParty.PARTY_TYPE_SUPPLIER, currentBalance = 18500.0))
        }
        if (dao.getPartyBySyncId("seed_party_sup_2") == null) {
            dao.insertParty(CustomerParty(syncId = "seed_party_sup_2", businessId = bId, businessSyncId = bSync, name = "Punjab Beverage Dist.", phone = "+92 321 8899001", address = "Industrial Area Plot 7", partyType = CustomerParty.PARTY_TYPE_SUPPLIER, currentBalance = 6200.0))
        }

        if (dao.getKhataTransactionBySyncId("seed_ktx_1") == null) {
            dao.insertKhataTransaction(KhataTransaction(syncId = "seed_ktx_1", businessId = bId, businessSyncId = bSync, partyId = c1Id, partySyncId = c1.syncId, partyName = "Rashid Mahmood", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, transactionType = KhataTransaction.TYPE_GAVE_CREDIT, amount = 3450.0, balanceAfter = 3450.0, note = "Monthly groceries on credit", collectedByLabel = "Main Admin"))
        }
        if (dao.getKhataTransactionBySyncId("seed_ktx_2") == null) {
            dao.insertKhataTransaction(KhataTransaction(syncId = "seed_ktx_2", businessId = bId, businessSyncId = bSync, partyId = c2Id, partySyncId = c2.syncId, partyName = "Kamran Siddiqui", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, transactionType = KhataTransaction.TYPE_GAVE_CREDIT, amount = 2200.0, balanceAfter = 2200.0, note = "Cooking oil & tea", collectedByLabel = "Main Admin"))
        }
        if (dao.getKhataTransactionBySyncId("seed_ktx_3") == null) {
            dao.insertKhataTransaction(KhataTransaction(syncId = "seed_ktx_3", businessId = bId, businessSyncId = bSync, partyId = c2Id, partySyncId = c2.syncId, partyName = "Kamran Siddiqui", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT, amount = 1000.0, balanceAfter = 1200.0, note = "Cash payment received", collectedByLabel = "Main Admin"))
        }

        if (dao.getExpenseBySyncId("seed_exp_1") == null) {
            dao.insertExpense(BusinessExpense(syncId = "seed_exp_1", businessId = bId, businessSyncId = bSync, amount = 12000.0, category = "Shop Rent", note = "Shop rent for current month", timestamp = System.currentTimeMillis() - 86400000L * 4))
        }
        if (dao.getExpenseBySyncId("seed_exp_2") == null) {
            dao.insertExpense(BusinessExpense(syncId = "seed_exp_2", businessId = bId, businessSyncId = bSync, amount = 3450.0, category = "Electricity Bill", note = "WAPDA / K-Electric shop bill", timestamp = System.currentTimeMillis() - 86400000L * 2))
        }
        if (dao.getExpenseBySyncId("seed_exp_3") == null) {
            dao.insertExpense(BusinessExpense(syncId = "seed_exp_3", businessId = bId, businessSyncId = bSync, amount = 850.0, category = "Tea & Refreshment", note = "Customer & staff daily tea", timestamp = System.currentTimeMillis() - 3600000L * 5))
        }
        if (dao.getExpenseBySyncId("seed_exp_4") == null) {
            dao.insertExpense(BusinessExpense(syncId = "seed_exp_4", businessId = bId, businessSyncId = bSync, amount = 1200.0, category = "Packaging & Bags", note = "Purchased shopping polythene bags", timestamp = System.currentTimeMillis() - 3600000L * 2))
        }

        if (dao.getSaleBySyncId("seed_sale_1") == null) {
            val dateFormat = SimpleDateFormat("yyyyMMdd", Locale.getDefault())
            val invNumber = "INV-${dateFormat.format(Date())}-001"
            val sale = SaleInvoice(
                syncId = "seed_sale_1",
                businessId = bId,
                businessSyncId = bSync,
                invoiceNumber = invNumber,
                customerName = "Walk-in Customer",
                subtotal = 1970.0,
                discountAmount = 50.0,
                taxAmount = 0.0,
                grandTotal = 1920.0,
                paymentStatus = SaleInvoice.STATUS_PAID_CASH,
                paidAmount = 1920.0,
                dueAmount = 0.0,
                timestamp = System.currentTimeMillis() - 3600000L * 3,
                note = "Counter sale",
                idempotencyKey = "seed_sale_1"
            )
            val sId = dao.insertSale(sale)
            dao.insertSaleItems(
                listOf(
                    SaleInvoiceItem(saleId = sId, productId = 1, productName = "Dalda Cooking Oil 1L", quantity = 2, purchasePrice = 480.0, salePrice = 540.0, totalPrice = 1080.0, saleSyncId = sale.syncId),
                    SaleInvoiceItem(saleId = sId, productId = 5, productName = "Tapal Danedar Tea 400g", quantity = 1, purchasePrice = 520.0, salePrice = 590.0, totalPrice = 590.0, saleSyncId = sale.syncId),
                    SaleInvoiceItem(saleId = sId, productId = 6, productName = "Nestle MilkPak 1L", quantity = 1, purchasePrice = 250.0, salePrice = 280.0, totalPrice = 280.0, saleSyncId = sale.syncId)
                )
            )
        }
    }

    suspend fun ensureBarcodesForProducts() {
        val prods = dao.getAllProducts().first()
        for ((idx, p) in prods.withIndex()) {
            if (p.barcode.isBlank()) {
                val code = "89640010" + String.format("%02d", (idx + 1) % 100)
                dao.updateProduct(p.copy(barcode = code))
            }
        }
    }

    // Offline Backup & Multi-Device Sync JSON Export (includes Recycle Bin + ERP tables)
    suspend fun createSingleBusinessBackupContent(businessId: Long): BackupContent {
        val biz = dao.getBusinessById(businessId) ?: ensureDefaultBusiness()
        val s = BusinessSettings(
            id = 1,
            shopName = biz.name,
            ownerName = biz.ownerName,
            phone = biz.phone,
            address = biz.address,
            currencySymbol = biz.currencySymbol,
            isTaxEnabled = biz.isTaxEnabled,
            taxRatePercent = biz.taxRatePercent,
            invoiceFooter = biz.invoiceFooter
        )
        val prodList = dao.getAllProductsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val partyList = dao.getAllPartiesSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val saleList = dao.getAllSalesSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val saleIdSet = saleList.map { it.id }.toSet()
        val saleItemList = dao.getAllSaleItemsSync().filter { it.saleId in saleIdSet }.sortedBy { it.id }
        val txList = dao.getAllKhataTransactionsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val expList = dao.getAllExpensesSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val diaryList = dao.getAllDiaryEntriesSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val purchaseList = dao.getAllPurchasesSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val purIdSet = purchaseList.map { it.id }.toSet()
        val purchaseItemList = dao.getAllPurchaseItemsSync().filter { it.purchaseId in purIdSet }.sortedBy { it.id }
        val saleReturnList = dao.getAllSaleReturnsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val purReturnList = dao.getAllPurchaseReturnsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val movList = dao.getAllStockMovementsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val accList = dao.getAllCashBankAccountsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val cbtList = dao.getAllCashBankTransactionsSync().filter { it.businessId == biz.id }.sortedBy { it.syncId }
        val tombstones = dao.getAllTombstonesSync().filter { it.businessSyncId == biz.syncId || it.syncId == biz.syncId }.sortedBy { it.syncId }

        return BackupContent(
            exportScope = "SINGLE_BUSINESS",
            businessProfile = biz,
            allBusinesses = listOf(biz),
            settings = s,
            products = prodList,
            parties = partyList,
            sales = saleList,
            saleItems = saleItemList,
            transactions = txList,
            expenses = expList,
            diaryEntries = diaryList,
            purchases = purchaseList,
            purchaseItems = purchaseItemList,
            saleReturns = saleReturnList,
            purchaseReturns = purReturnList,
            stockMovements = movList,
            cashBankAccounts = accList,
            cashBankTransactions = cbtList,
            deletionTombstones = tombstones
        )
    }

    suspend fun createBackupContent(): BackupContent {
        val allBiz = dao.getAllBusinessesSync()
        val bizList = if (allBiz.any { !it.isDeleted }) allBiz.sortedBy { it.syncId } else listOf(ensureDefaultBusiness())
        val s = settings.first() ?: BusinessSettings()
        val prodList = dao.getAllProductsSync().sortedBy { it.syncId }
        val partyList = dao.getAllPartiesSync().sortedBy { it.syncId }
        val saleList = dao.getAllSalesSync().sortedBy { it.syncId }
        val saleItemList = dao.getAllSaleItemsSync().sortedBy { it.id }
        val txList = dao.getAllKhataTransactionsSync().sortedBy { it.syncId }
        val expList = dao.getAllExpensesSync().sortedBy { it.syncId }
        val diaryList = dao.getAllDiaryEntriesSync().sortedBy { it.syncId }
        val purchaseList = dao.getAllPurchasesSync().sortedBy { it.syncId }
        val purchaseItemList = dao.getAllPurchaseItemsSync().sortedBy { it.id }
        val saleReturnList = dao.getAllSaleReturnsSync().sortedBy { it.syncId }
        val purReturnList = dao.getAllPurchaseReturnsSync().sortedBy { it.syncId }
        val movList = dao.getAllStockMovementsSync().sortedBy { it.syncId }
        val accList = dao.getAllCashBankAccountsSync().sortedBy { it.syncId }
        val cbtList = dao.getAllCashBankTransactionsSync().sortedBy { it.syncId }
        val tombstones = dao.getAllTombstonesSync().sortedBy { it.syncId }

        return BackupContent(
            exportScope = "ALL_BUSINESSES",
            businessProfile = bizList.firstOrNull { !it.isDeleted } ?: bizList.firstOrNull(),
            allBusinesses = bizList,
            settings = s,
            products = prodList,
            parties = partyList,
            sales = saleList,
            saleItems = saleItemList,
            transactions = txList,
            expenses = expList,
            diaryEntries = diaryList,
            purchases = purchaseList,
            purchaseItems = purchaseItemList,
            saleReturns = saleReturnList,
            purchaseReturns = purReturnList,
            stockMovements = movList,
            cashBankAccounts = accList,
            cashBankTransactions = cbtList,
            deletionTombstones = tombstones
        )
    }

    suspend fun createScopedBackupContent(businessSyncIds: Set<String>): BackupContent {
        if (businessSyncIds.isEmpty()) return createBackupContent()
        val allBiz = dao.getAllBusinessesSync().filter { it.syncId in businessSyncIds }.sortedBy { it.syncId }
        val bizIds = allBiz.map { it.id }.toSet()
        val firstBiz = allBiz.firstOrNull { !it.isDeleted } ?: allBiz.firstOrNull()
        val s = if (firstBiz != null) {
            BusinessSettings(
                id = 1,
                shopName = firstBiz.name,
                ownerName = firstBiz.ownerName,
                phone = firstBiz.phone,
                address = firstBiz.address,
                currencySymbol = firstBiz.currencySymbol,
                isTaxEnabled = firstBiz.isTaxEnabled,
                taxRatePercent = firstBiz.taxRatePercent,
                invoiceFooter = firstBiz.invoiceFooter
            )
        } else {
            settings.first() ?: BusinessSettings()
        }
        val prodList = dao.getAllProductsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val partyList = dao.getAllPartiesSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val saleList = dao.getAllSalesSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val saleIdSet = saleList.map { it.id }.toSet()
        val saleItemList = dao.getAllSaleItemsSync().filter { it.saleId in saleIdSet }.sortedBy { it.id }
        val txList = dao.getAllKhataTransactionsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val expList = dao.getAllExpensesSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val diaryList = dao.getAllDiaryEntriesSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val purList = dao.getAllPurchasesSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val purIdSet = purList.map { it.id }.toSet()
        val purItemList = dao.getAllPurchaseItemsSync().filter { it.purchaseId in purIdSet }.sortedBy { it.id }
        val srList = dao.getAllSaleReturnsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val prList = dao.getAllPurchaseReturnsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val mvList = dao.getAllStockMovementsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val accList = dao.getAllCashBankAccountsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val cbtList = dao.getAllCashBankTransactionsSync().filter { it.businessSyncId in businessSyncIds || it.businessId in bizIds }.sortedBy { it.syncId }
        val tombstones = dao.getAllTombstonesSync().filter { it.businessSyncId in businessSyncIds || it.syncId in businessSyncIds }.sortedBy { it.syncId }

        return BackupContent(
            exportScope = if (allBiz.size == 1) "SINGLE_BUSINESS" else "ALL_BUSINESSES",
            businessProfile = firstBiz,
            allBusinesses = allBiz,
            settings = s,
            products = prodList,
            parties = partyList,
            sales = saleList,
            saleItems = saleItemList,
            transactions = txList,
            expenses = expList,
            diaryEntries = diaryList,
            purchases = purList,
            purchaseItems = purItemList,
            saleReturns = srList,
            purchaseReturns = prList,
            stockMovements = mvList,
            cashBankAccounts = accList,
            cashBankTransactions = cbtList,
            deletionTombstones = tombstones
        )
    }

    suspend fun getLanSyncDigestMap(authorizedBusinessSyncIds: Set<String>): Map<String, String> {
        if (authorizedBusinessSyncIds.isEmpty()) return emptyMap()
        val prods = dao.getAllProductsSync()
        val parties = dao.getAllPartiesSync()
        val sales = dao.getAllSalesSync()
        val txs = dao.getAllKhataTransactionsSync()
        val exps = dao.getAllExpensesSync()
        val diary = dao.getAllDiaryEntriesSync()
        val purs = dao.getAllPurchasesSync()
        val cbt = dao.getAllCashBankTransactionsSync()
        val bizs = dao.getAllBusinessesSync()
        val tombstones = dao.getAllTombstonesSync()

        return authorizedBusinessSyncIds.associateWith { bSync ->
            var count = 0
            var maxTs = 0L
            var revSum = 0L
            fun acc(updatedAt: Long, revision: Int, isDeleted: Boolean) {
                count++
                if (updatedAt > maxTs) maxTs = updatedAt
                revSum += revision + (if (isDeleted) 1000L else 0L)
            }
            bizs.filter { it.syncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            prods.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            parties.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            sales.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            txs.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            exps.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            diary.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            purs.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            cbt.filter { it.businessSyncId == bSync }.forEach { acc(it.updatedAt, it.revision, it.isDeleted) }
            val tombForBiz = tombstones.filter { it.businessSyncId == bSync || it.syncId == bSync }
            tombForBiz.forEach { acc(it.deletedAt, 9999, true) }
            "$count|$maxTs|$revSum|${tombForBiz.size}"
        }
    }

    /**
     * Merges peer LAN delta strictly scoped to authorized shared businesses,
     * preserving newer local edits and keeping offline cloud syncStatus as PENDING.
     */
    suspend fun mergeLanDeltaBackup(
        content: BackupContent,
        authorizedBusinessSyncIds: Set<String>
    ): Int = cloudUpsertMutex.withLock {
        if (authorizedBusinessSyncIds.isEmpty()) return@withLock 0
        val scopedBizs = content.allBusinesses.filter { it.syncId in authorizedBusinessSyncIds }
        val scopedPrimary = content.businessProfile?.takeIf { it.syncId in authorizedBusinessSyncIds }
            ?: scopedBizs.firstOrNull()
        val scopedTombstones = content.deletionTombstones.filter {
            it.businessSyncId in authorizedBusinessSyncIds || it.syncId in authorizedBusinessSyncIds
        }
        if (scopedBizs.isEmpty() && scopedPrimary == null && scopedTombstones.isEmpty()) return@withLock 0

        val filteredSales = content.sales.filter { it.businessSyncId in authorizedBusinessSyncIds }
        val allowedSaleIds = filteredSales.map { it.id }.toSet()
        val allowedSaleSyncs = filteredSales.map { it.syncId }.toSet()
        val filteredPurchases = content.purchases.filter { it.businessSyncId in authorizedBusinessSyncIds }
        val allowedPurIds = filteredPurchases.map { it.id }.toSet()
        val allowedPurSyncs = filteredPurchases.map { it.syncId }.toSet()

        val scopedContent = content.copy(
            exportScope = if (scopedBizs.size <= 1) "SINGLE_BUSINESS" else "ALL_BUSINESSES",
            businessProfile = scopedPrimary,
            allBusinesses = scopedBizs,
            products = content.products.filter { it.businessSyncId in authorizedBusinessSyncIds },
            parties = content.parties.filter { it.businessSyncId in authorizedBusinessSyncIds },
            sales = filteredSales,
            saleItems = content.saleItems.filter { it.saleSyncId in allowedSaleSyncs || it.saleId in allowedSaleIds },
            transactions = content.transactions.filter { it.businessSyncId in authorizedBusinessSyncIds },
            expenses = content.expenses.filter { it.businessSyncId in authorizedBusinessSyncIds },
            diaryEntries = content.diaryEntries.filter { it.businessSyncId in authorizedBusinessSyncIds },
            purchases = filteredPurchases,
            purchaseItems = content.purchaseItems.filter { it.purchaseSyncId in allowedPurSyncs || it.purchaseId in allowedPurIds },
            saleReturns = content.saleReturns.filter { it.businessSyncId in authorizedBusinessSyncIds },
            purchaseReturns = content.purchaseReturns.filter { it.businessSyncId in authorizedBusinessSyncIds },
            stockMovements = content.stockMovements.filter { it.businessSyncId in authorizedBusinessSyncIds },
            cashBankAccounts = content.cashBankAccounts.filter { it.businessSyncId in authorizedBusinessSyncIds },
            cashBankTransactions = content.cashBankTransactions.filter { it.businessSyncId in authorizedBusinessSyncIds },
            deletionTombstones = scopedTombstones
        )

        val beforeCount = scopedContent.products.size + scopedContent.parties.size +
            scopedContent.sales.size + scopedContent.transactions.size + scopedContent.expenses.size +
            scopedContent.deletionTombstones.size
        restoreFromBackupInternal(scopedContent, clearExisting = false)
        beforeCount
    }

    suspend fun restoreFromBackup(
        content: BackupContent,
        clearExisting: Boolean = true,
        protectedOwnDeviceId: String = ""
    ) = cloudUpsertMutex.withLock {
        val sanitized = SeedDataSanitizer.filterBackupContent(content)
        restoreFromBackupInternal(sanitized, clearExisting, protectedOwnDeviceId)
    }

    private class RestoreMappingContext(
        val now: Long,
        val prevBizBySync: Map<String, BusinessProfile>,
        val prevProdBySync: Map<String, ProductItem>,
        val prevPartyBySync: Map<String, CustomerParty>,
        val prevSaleBySync: Map<String, SaleInvoice>,
        val prevTxBySync: Map<String, KhataTransaction>,
        val prevExpBySync: Map<String, BusinessExpense>,
        val prevDiaryBySync: Map<String, DiaryEntry>,
        val prevPurBySync: Map<String, PurchaseInvoice>,
        val prevSrBySync: Map<String, SaleReturn>,
        val prevPrBySync: Map<String, PurchaseReturn>,
        val prevSmBySync: Map<String, StockMovement>,
        val prevAccBySync: Map<String, CashBankAccount>,
        val prevCbtBySync: Map<String, CashBankTransaction>
    ) {
        val bizIdByOldId = mutableMapOf<Long, Long>()
        val bizIdBySyncId = mutableMapOf<String, Long>()
        val bizSyncByNewId = mutableMapOf<Long, String>()

        val accIdByOldId = mutableMapOf<Long, Long>()
        val accIdBySyncId = mutableMapOf<String, Long>()
        val accSyncByNewId = mutableMapOf<Long, String>()

        val prodIdByOldId = mutableMapOf<Long, Long>()
        val prodIdBySyncId = mutableMapOf<String, Long>()
        val prodSyncByNewId = mutableMapOf<Long, String>()

        val partyIdByOldId = mutableMapOf<Long, Long>()
        val partyIdBySyncId = mutableMapOf<String, Long>()
        val partySyncByNewId = mutableMapOf<Long, String>()

        val saleIdByOldId = mutableMapOf<Long, Long>()
        val saleIdBySyncId = mutableMapOf<String, Long>()
        val saleSyncByNewId = mutableMapOf<Long, String>()

        val purIdByOldId = mutableMapOf<Long, Long>()
        val purIdBySyncId = mutableMapOf<String, Long>()
        val purSyncByNewId = mutableMapOf<Long, String>()

        val fallbackBizId: Long
            get() = bizSyncByNewId.keys.firstOrNull() ?: 1L

        fun resolveTargetBiz(oldBizId: Long, bizSyncId: String): Pair<Long, String> {
            val id = bizIdBySyncId[bizSyncId]
                ?: bizIdByOldId[oldBizId]
                ?: fallbackBizId
            val sId = bizSyncByNewId[id] ?: bizSyncId.ifBlank { "biz_default" }
            return id to sId
        }
    }

    private suspend fun restoreFromBackupInternal(
        content: BackupContent,
        clearExisting: Boolean,
        protectedOwnDeviceId: String = ""
    ) {
        if (content.deletionTombstones.isNotEmpty()) {
            runAtomic {
                content.deletionTombstones.forEach { applyRemoteTombstoneInternal(it) }
            }
        }
        val tombstonedIds = dao.getAllTombstonesSync().map { it.syncId }.toSet()
        val filteredContent = if (tombstonedIds.isEmpty()) {
            content
        } else {
            val allowedSales = content.sales.filter {
                it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds
            }
            val allowedSaleIds = allowedSales.map { it.id }.toSet()
            val allowedSaleSyncs = allowedSales.map { it.syncId }.toSet()
            val allowedPurchases = content.purchases.filter {
                it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds
            }
            val allowedPurIds = allowedPurchases.map { it.id }.toSet()
            val allowedPurSyncs = allowedPurchases.map { it.syncId }.toSet()
            content.copy(
                businessProfile = content.businessProfile?.takeIf { it.syncId !in tombstonedIds },
                allBusinesses = content.allBusinesses.filter { it.syncId !in tombstonedIds },
                products = content.products.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                parties = content.parties.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                sales = allowedSales,
                saleItems = content.saleItems.filter { it.saleSyncId in allowedSaleSyncs || it.saleId in allowedSaleIds },
                transactions = content.transactions.filter {
                    it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds && it.partySyncId !in tombstonedIds
                },
                expenses = content.expenses.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                diaryEntries = content.diaryEntries.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                purchases = allowedPurchases,
                purchaseItems = content.purchaseItems.filter { it.purchaseSyncId in allowedPurSyncs || it.purchaseId in allowedPurIds },
                saleReturns = content.saleReturns.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                purchaseReturns = content.purchaseReturns.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                stockMovements = content.stockMovements.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                cashBankAccounts = content.cashBankAccounts.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds },
                cashBankTransactions = content.cashBankTransactions.filter { it.syncId !in tombstonedIds && it.businessSyncId !in tombstonedIds }
            )
        }

        val ctx = RestoreMappingContext(
            now = System.currentTimeMillis(),
            prevBizBySync = dao.getAllBusinessesSync().associateBy { it.syncId },
            prevProdBySync = dao.getAllProductsSync().associateBy { it.syncId },
            prevPartyBySync = dao.getAllPartiesSync().associateBy { it.syncId },
            prevSaleBySync = dao.getAllSalesSync().associateBy { it.syncId },
            prevTxBySync = dao.getAllKhataTransactionsSync().associateBy { it.syncId },
            prevExpBySync = dao.getAllExpensesSync().associateBy { it.syncId },
            prevDiaryBySync = dao.getAllDiaryEntriesSync().associateBy { it.syncId },
            prevPurBySync = dao.getAllPurchasesSync().associateBy { it.syncId },
            prevSrBySync = dao.getAllSaleReturnsSync().associateBy { it.syncId },
            prevPrBySync = dao.getAllPurchaseReturnsSync().associateBy { it.syncId },
            prevSmBySync = dao.getAllStockMovementsSync().associateBy { it.syncId },
            prevAccBySync = dao.getAllCashBankAccountsSync().associateBy { it.syncId },
            prevCbtBySync = dao.getAllCashBankTransactionsSync().associateBy { it.syncId }
        )

        restoreBusinessesAndClearStep(filteredContent, clearExisting, ctx, protectedOwnDeviceId)
        restoreCatalogPartiesAndAccountsStep(filteredContent, clearExisting, ctx)
        restoreSalesKhataExpensesDiaryStep(filteredContent, clearExisting, ctx)
        restorePurchasesReturnsMovementsCashTxStep(filteredContent, clearExisting, ctx)
        backfillMissingSyncIdsInternal()
        cleanupLegacySeedTestData()
    }

    private suspend fun restoreBusinessesAndClearStep(
        content: BackupContent,
        clearExisting: Boolean,
        ctx: RestoreMappingContext,
        protectedOwnDeviceId: String = ""
    ) {
        val now = ctx.now
        if (content.exportScope == "SINGLE_BUSINESS" && content.businessProfile != null) {
            val incomingBiz = content.businessProfile
            val byNameCand = dao.getBusinessByName(incomingBiz.name)?.takeUnless { cand ->
                protectedOwnDeviceId.isNotBlank() &&
                    cand.createdByDeviceId.trim() == protectedOwnDeviceId.trim() &&
                    incomingBiz.createdByDeviceId.trim() != protectedOwnDeviceId.trim()
            }
            val existingBiz = dao.getBusinessBySyncId(incomingBiz.syncId) ?: byNameCand
            val targetBizId = if (existingBiz != null) {
                val canonicalSync = existingBiz.syncId.ifBlank { incomingBiz.syncId }
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existingBiz.syncStatus,
                    localUpdatedAt = existingBiz.updatedAt,
                    localRevision = existingBiz.revision,
                    incomingUpdatedAt = incomingBiz.updatedAt,
                    incomingRevision = incomingBiz.revision
                )
                val merged = if (keepExistingState) {
                    mergeBusinessProvenance(existingBiz, incomingBiz).copy(syncId = canonicalSync)
                } else {
                    val keepSynced = existingBiz.syncStatus == SyncStatus.SYNCED &&
                        existingBiz.updatedAt == incomingBiz.updatedAt &&
                        existingBiz.revision == incomingBiz.revision &&
                        existingBiz.isDeleted == incomingBiz.isDeleted
                    mergeBusinessProvenance(incomingBiz, existingBiz).copy(
                        id = existingBiz.id,
                        syncId = canonicalSync,
                        updatedAt = if (incomingBiz.updatedAt > 0L) incomingBiz.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateBusiness(merged)
                existingBiz.id
            } else {
                dao.insertBusiness(
                    incomingBiz.copy(
                        id = 0,
                        updatedAt = if (incomingBiz.updatedAt > 0L) incomingBiz.updatedAt else now,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
            val targetBizSync = dao.getBusinessById(targetBizId)?.syncId ?: incomingBiz.syncId
            ctx.bizIdByOldId[incomingBiz.id] = targetBizId
            ctx.bizIdBySyncId[incomingBiz.syncId] = targetBizId
            ctx.bizIdBySyncId[targetBizSync] = targetBizId
            ctx.bizSyncByNewId[targetBizId] = targetBizSync

            if (clearExisting) {
                dao.clearSaleItemsByBusiness(targetBizId)
                dao.clearSalesByBusiness(targetBizId)
                dao.clearKhataTransactionsByBusiness(targetBizId)
                dao.clearExpensesByBusiness(targetBizId)
                dao.clearDiaryEntriesByBusiness(targetBizId)
                dao.clearPartiesByBusiness(targetBizId)
                dao.clearProductsByBusiness(targetBizId)
                dao.getAllPurchasesSync().filter { it.businessId == targetBizId }.forEach {
                    dao.deletePurchaseItems(it.id)
                    dao.hardDeletePurchaseById(it.id)
                }
                dao.getAllSaleReturnsSync().filter { it.businessId == targetBizId }.forEach { dao.hardDeleteSaleReturnById(it.id) }
                dao.getAllPurchaseReturnsSync().filter { it.businessId == targetBizId }.forEach { dao.hardDeletePurchaseReturnById(it.id) }
                dao.getAllStockMovementsSync().filter { it.businessId == targetBizId }.forEach { dao.hardDeleteStockMovementById(it.id) }
                dao.getAllCashBankTransactionsSync().filter { it.businessId == targetBizId }.forEach { dao.hardDeleteCashBankTxById(it.id) }
                dao.getAllCashBankAccountsSync().filter { it.businessId == targetBizId }.forEach { dao.hardDeleteCashBankAccountById(it.id) }
            }
        } else {
            if (clearExisting) {
                dao.clearAllBusinesses()
                dao.clearAllProducts()
                dao.clearAllParties()
                dao.clearAllSales()
                dao.clearAllSaleItems()
                dao.clearAllKhataTransactions()
                dao.clearAllExpenses()
                dao.clearAllDiaryEntries()
                dao.getAllPurchaseItemsSync().map { it.purchaseId }.distinct().forEach { dao.deletePurchaseItems(it) }
                dao.getAllPurchasesSync().forEach { dao.hardDeletePurchaseById(it.id) }
                dao.getAllSaleReturnsSync().forEach { dao.hardDeleteSaleReturnById(it.id) }
                dao.getAllPurchaseReturnsSync().forEach { dao.hardDeletePurchaseReturnById(it.id) }
                dao.getAllStockMovementsSync().forEach { dao.hardDeleteStockMovementById(it.id) }
                dao.getAllCashBankTransactionsSync().forEach { dao.hardDeleteCashBankTxById(it.id) }
                dao.getAllCashBankAccountsSync().forEach { dao.hardDeleteCashBankAccountById(it.id) }
            }

            val incomingBusinesses = content.allBusinesses.ifEmpty { listOfNotNull(content.businessProfile) }
            if (incomingBusinesses.isEmpty()) {
                val def = ensureDefaultBusiness()
                ctx.bizIdByOldId[def.id] = def.id
                ctx.bizIdBySyncId[def.syncId] = def.id
                ctx.bizSyncByNewId[def.id] = def.syncId
            } else {
                for (incomingBiz in incomingBusinesses) {
                    val byNameCand = dao.getBusinessByName(incomingBiz.name)?.takeUnless { cand ->
                        protectedOwnDeviceId.isNotBlank() &&
                            cand.createdByDeviceId.trim() == protectedOwnDeviceId.trim() &&
                            incomingBiz.createdByDeviceId.trim() != protectedOwnDeviceId.trim()
                    }
                    val existing = dao.getBusinessBySyncId(incomingBiz.syncId) ?: byNameCand
                    val prev = ctx.prevBizBySync[incomingBiz.syncId]
                    val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                        prev.updatedAt == incomingBiz.updatedAt && prev.revision == incomingBiz.revision && prev.isDeleted == incomingBiz.isDeleted
                    val canonicalSync = existing?.syncId?.takeIf { it.isNotBlank() } ?: incomingBiz.syncId
                    val newId = if (existing != null) {
                        val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                            localSyncStatus = existing.syncStatus,
                            localUpdatedAt = existing.updatedAt,
                            localRevision = existing.revision,
                            incomingUpdatedAt = incomingBiz.updatedAt,
                            incomingRevision = incomingBiz.revision
                        )
                        val merged = if (keepExistingState) {
                            mergeBusinessProvenance(existing, incomingBiz).copy(syncId = canonicalSync)
                        } else {
                            mergeBusinessProvenance(incomingBiz, existing).copy(
                                id = existing.id,
                                syncId = canonicalSync,
                                updatedAt = if (incomingBiz.updatedAt > 0L) incomingBiz.updatedAt else now,
                                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                            )
                        }
                        dao.updateBusiness(merged)
                        existing.id
                    } else {
                        dao.insertBusiness(
                            incomingBiz.copy(
                                id = 0,
                                updatedAt = if (incomingBiz.updatedAt > 0L) incomingBiz.updatedAt else now,
                                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                            )
                        )
                    }
                    ctx.bizIdByOldId[incomingBiz.id] = newId
                    ctx.bizIdBySyncId[incomingBiz.syncId] = newId
                    ctx.bizIdBySyncId[canonicalSync] = newId
                    ctx.bizSyncByNewId[newId] = canonicalSync
                }
            }
            if (clearExisting || dao.getSettingsOnce() == null) {
                dao.saveSettings(content.settings)
            }
        }
    }

    private suspend fun restoreCatalogPartiesAndAccountsStep(
        content: BackupContent,
        clearExisting: Boolean,
        ctx: RestoreMappingContext
    ) {
        val now = ctx.now
        for (acc in content.cashBankAccounts) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(acc.businessId, acc.businessSyncId)
            val existing = dao.getCashBankAccountBySyncId(acc.syncId)
                ?: dao.getCashBankAccountByNaturalKey(tBizId, acc.accountType, acc.accountName)
            val prev = ctx.prevAccBySync[acc.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == acc.updatedAt && prev.revision == acc.revision
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: acc.syncId
            val newId = if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = acc.updatedAt,
                    incomingRevision = acc.revision
                )
                val merged = if (keepExistingState) {
                    existing.copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        createdByUserName = existing.createdByUserName.ifBlank { acc.createdByUserName },
                        createdByGmail = existing.createdByGmail.ifBlank { acc.createdByGmail },
                        createdByDeviceModel = existing.createdByDeviceModel.ifBlank { acc.createdByDeviceModel }
                    )
                } else {
                    acc.copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        createdByUserName = acc.createdByUserName.ifBlank { existing.createdByUserName },
                        createdByGmail = acc.createdByGmail.ifBlank { existing.createdByGmail },
                        createdByDeviceModel = acc.createdByDeviceModel.ifBlank { existing.createdByDeviceModel },
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateCashBankAccount(merged)
                existing.id
            } else {
                dao.insertCashBankAccount(acc.copy(id = 0, businessId = tBizId, businessSyncId = tBizSync, syncId = sync, syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING))
            }
            ctx.accIdByOldId[acc.id] = newId
            ctx.accIdBySyncId[acc.syncId] = newId
            ctx.accIdBySyncId[sync] = newId
            ctx.accSyncByNewId[newId] = sync
        }

        for (prod in content.products) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(prod.businessId, prod.businessSyncId)
            val existing = dao.getProductBySyncId(prod.syncId)
                ?: (if (prod.skuCode.isNotBlank() || prod.barcode.isNotBlank()) dao.getProductBySkuOrBarcodeIncludingDeleted(tBizId, prod.skuCode, prod.barcode) else null)
                ?: dao.getProductByNameIncludingDeleted(tBizId, prod.name)
            val prev = ctx.prevProdBySync[prod.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == prod.updatedAt && prev.revision == prod.revision && prev.isDeleted == prod.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: prod.syncId
            val newId = if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = prod.updatedAt,
                    incomingRevision = prod.revision
                )
                val prepared = if (keepExistingState) {
                    mergeProductProvenance(existing, prod).copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync
                    )
                } else {
                    mergeProductProvenance(prod, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (prod.updatedAt > 0L) prod.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateProduct(prepared)
                existing.id
            } else {
                dao.insertProduct(
                    prod.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (prod.updatedAt > 0L) prod.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
            ctx.prodIdByOldId[prod.id] = newId
            ctx.prodIdBySyncId[prod.syncId] = newId
            ctx.prodIdBySyncId[sync] = newId
            ctx.prodSyncByNewId[newId] = sync
        }

        for (party in content.parties) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(party.businessId, party.businessSyncId)
            val incomingDigits = party.phone.filter { it.isDigit() }
            val existing = dao.getPartyBySyncId(party.syncId)
                ?: dao.getPartyByNaturalKeyIncludingDeleted(tBizId, party.partyType, party.name)
                    ?.takeIf { matched -> matched.phone.filter { it.isDigit() } == incomingDigits }
            val prev = ctx.prevPartyBySync[party.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == party.updatedAt && prev.revision == party.revision && prev.isDeleted == party.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: party.syncId
            val newId = if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = party.updatedAt,
                    incomingRevision = party.revision
                )
                val prepared = if (keepExistingState) {
                    mergePartyProvenance(existing, party).copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync
                    )
                } else {
                    mergePartyProvenance(party, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (party.updatedAt > 0L) party.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateParty(prepared)
                existing.id
            } else {
                dao.insertParty(
                    party.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (party.updatedAt > 0L) party.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
            ctx.partyIdByOldId[party.id] = newId
            ctx.partyIdBySyncId[party.syncId] = newId
            ctx.partyIdBySyncId[sync] = newId
            ctx.partySyncByNewId[newId] = sync
        }
    }

    private suspend fun restoreSalesKhataExpensesDiaryStep(
        content: BackupContent,
        clearExisting: Boolean,
        ctx: RestoreMappingContext
    ) {
        val now = ctx.now
        for (sale in content.sales) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(sale.businessId, sale.businessSyncId)
            val targetCustId = ctx.partyIdBySyncId[sale.customerSyncId]
                ?: sale.customerId?.let { ctx.partyIdByOldId[it] }
            val targetCustSync = targetCustId?.let { ctx.partySyncByNewId[it] } ?: sale.customerSyncId
            val existing = dao.getSaleBySyncId(sale.syncId)
                ?: dao.getSaleByNaturalKeyIncludingDeleted(tBizId, sale.idempotencyKey, sale.invoiceNumber, sale.grandTotal, sale.timestamp)
            val prev = ctx.prevSaleBySync[sale.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == sale.updatedAt && prev.revision == sale.revision && prev.isDeleted == sale.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: sale.syncId
            val newId = if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = sale.updatedAt,
                    incomingRevision = sale.revision
                )
                val prepared = if (keepExistingState) {
                    mergeSaleProvenance(existing, sale).copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        customerId = targetCustId ?: existing.customerId,
                        customerSyncId = targetCustSync.ifBlank { existing.customerSyncId },
                        syncId = sync
                    )
                } else {
                    mergeSaleProvenance(sale, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        customerId = targetCustId,
                        customerSyncId = targetCustSync,
                        syncId = sync,
                        updatedAt = if (sale.updatedAt > 0L) sale.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateSale(prepared)
                existing.id
            } else {
                dao.insertSale(
                    sale.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        customerId = targetCustId,
                        customerSyncId = targetCustSync,
                        syncId = sync,
                        updatedAt = if (sale.updatedAt > 0L) sale.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
            ctx.saleIdByOldId[sale.id] = newId
            ctx.saleIdBySyncId[sale.syncId] = newId
            ctx.saleIdBySyncId[sync] = newId
            ctx.saleSyncByNewId[newId] = sync
        }

        if (content.saleItems.isNotEmpty()) {
            val groupedSaleItems = content.saleItems.groupBy { item ->
                ctx.saleIdBySyncId[item.saleSyncId] ?: ctx.saleIdByOldId[item.saleId] ?: item.saleId
            }
            for ((targetSaleId, itemsForSale) in groupedSaleItems) {
                if (targetSaleId <= 0L) continue
                val targetSaleSync = ctx.saleSyncByNewId[targetSaleId].orEmpty()
                val dedupItems = itemsForSale.distinctBy {
                    "${it.productName.trim().lowercase()}|${it.quantity}|${it.salePrice}|${it.totalPrice}"
                }
                dao.deleteSaleItems(targetSaleId)
                dao.insertSaleItems(
                    dedupItems.map { item ->
                        item.copy(
                            id = 0,
                            saleId = targetSaleId,
                            saleSyncId = targetSaleSync,
                            productId = item.productId?.let { ctx.prodIdByOldId[it] ?: it }
                        )
                    }
                )
            }
        }

        for (tx in content.transactions) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(tx.businessId, tx.businessSyncId)
            val targetPartyId = ctx.partyIdBySyncId[tx.partySyncId]
                ?: ctx.partyIdByOldId[tx.partyId]
                ?: tx.partyId
            val targetPartySync = ctx.partySyncByNewId[targetPartyId] ?: tx.partySyncId
            val targetRefSaleId = tx.referenceInvoiceId?.let { ctx.saleIdByOldId[it] ?: it }
            val existing = dao.getKhataTransactionBySyncId(tx.syncId)
                ?: dao.getKhataTxByNaturalKeyIncludingDeleted(tBizId, targetPartyId, tx.transactionType, tx.amount, tx.timestamp, tx.note)
            val prev = ctx.prevTxBySync[tx.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == tx.updatedAt && prev.revision == tx.revision && prev.isDeleted == tx.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: tx.syncId
            if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = tx.updatedAt,
                    incomingRevision = tx.revision
                )
                val prepared = if (keepExistingState) {
                    mergeKhataProvenance(existing, tx).copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId,
                        partySyncId = targetPartySync,
                        syncId = sync
                    )
                } else {
                    mergeKhataProvenance(tx, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId,
                        partySyncId = targetPartySync,
                        referenceInvoiceId = targetRefSaleId,
                        syncId = sync,
                        updatedAt = if (tx.updatedAt > 0L) tx.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateKhataTransaction(prepared)
            } else {
                dao.insertKhataTransaction(
                    tx.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId,
                        partySyncId = targetPartySync,
                        referenceInvoiceId = targetRefSaleId,
                        syncId = sync,
                        updatedAt = if (tx.updatedAt > 0L) tx.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
        }

        for (exp in content.expenses) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(exp.businessId, exp.businessSyncId)
            val existing = dao.getExpenseBySyncId(exp.syncId)
                ?: dao.getExpenseByNaturalKeyIncludingDeleted(tBizId, exp.category, exp.amount, exp.timestamp, exp.note)
            val prev = ctx.prevExpBySync[exp.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == exp.updatedAt && prev.revision == exp.revision && prev.isDeleted == exp.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: exp.syncId
            if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = exp.updatedAt,
                    incomingRevision = exp.revision
                )
                val prepared = if (keepExistingState) {
                    mergeExpenseProvenance(existing, exp).copy(businessId = tBizId, businessSyncId = tBizSync, syncId = sync)
                } else {
                    mergeExpenseProvenance(exp, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (exp.updatedAt > 0L) exp.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateExpense(prepared)
            } else {
                dao.insertExpense(
                    exp.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        updatedAt = if (exp.updatedAt > 0L) exp.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
        }

        for (entry in content.diaryEntries) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(entry.businessId, entry.businessSyncId)
            val targetPartyId = entry.partyId?.let { ctx.partyIdByOldId[it] ?: it }
            val existing = dao.getDiaryEntryBySyncId(entry.syncId)
                ?: dao.getDiaryEntryByNaturalKeyIncludingDeleted(tBizId, entry.title, entry.entryTimestamp, entry.content)
            val prev = ctx.prevDiaryBySync[entry.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == entry.updatedAt && prev.revision == entry.revision && prev.isDeleted == entry.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: entry.syncId
            if (existing != null) {
                val keepExistingState = !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = entry.updatedAt,
                    incomingRevision = entry.revision
                )
                val prepared = if (keepExistingState) {
                    mergeDiaryProvenance(existing, entry).copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId ?: existing.partyId,
                        syncId = sync
                    )
                } else {
                    mergeDiaryProvenance(entry, existing).copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId,
                        syncId = sync,
                        updatedAt = if (entry.updatedAt > 0L) entry.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updateDiaryEntry(prepared)
            } else {
                dao.insertDiaryEntry(
                    entry.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        partyId = targetPartyId,
                        syncId = sync,
                        updatedAt = if (entry.updatedAt > 0L) entry.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
        }
    }

    private suspend fun restorePurchasesReturnsMovementsCashTxStep(
        content: BackupContent,
        clearExisting: Boolean,
        ctx: RestoreMappingContext
    ) {
        val now = ctx.now
        for (pur in content.purchases) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(pur.businessId, pur.businessSyncId)
            val targetSupId = ctx.partyIdBySyncId[pur.supplierSyncId] ?: pur.supplierId?.let { ctx.partyIdByOldId[it] }
            val targetSupSync = targetSupId?.let { ctx.partySyncByNewId[it] } ?: pur.supplierSyncId
            val existing = dao.getPurchaseBySyncId(pur.syncId)
                ?: dao.getPurchaseByNaturalKeyIncludingDeleted(tBizId, pur.idempotencyKey, pur.invoiceNumber, pur.grandTotal, pur.timestamp)
            val prev = ctx.prevPurBySync[pur.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED &&
                prev.updatedAt == pur.updatedAt && prev.revision == pur.revision && prev.isDeleted == pur.isDeleted
            val sync = existing?.syncId?.takeIf { it.isNotBlank() } ?: pur.syncId
            val newId = if (existing != null) {
                val keepExistingState = !clearExisting && existing.updatedAt > pur.updatedAt && pur.updatedAt > 0L
                val prepared = if (keepExistingState) {
                    existing.copy(
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        syncId = sync,
                        createdByUserName = existing.createdByUserName.ifBlank { pur.createdByUserName },
                        createdByGmail = existing.createdByGmail.ifBlank { pur.createdByGmail },
                        createdByDeviceModel = existing.createdByDeviceModel.ifBlank { pur.createdByDeviceModel },
                        deletedByUserName = existing.deletedByUserName.ifBlank { if (existing.isDeleted) pur.deletedByUserName else "" },
                        deletedByGmail = existing.deletedByGmail.ifBlank { if (existing.isDeleted) pur.deletedByGmail else "" },
                        deletedByDeviceModel = existing.deletedByDeviceModel.ifBlank { if (existing.isDeleted) pur.deletedByDeviceModel else "" }
                    )
                } else {
                    pur.copy(
                        id = existing.id,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        supplierId = targetSupId,
                        supplierSyncId = targetSupSync,
                        syncId = sync,
                        updatedAt = if (pur.updatedAt > 0L) pur.updatedAt else now,
                        createdByUserName = pur.createdByUserName.ifBlank { existing.createdByUserName },
                        createdByGmail = pur.createdByGmail.ifBlank { existing.createdByGmail },
                        createdByDeviceModel = pur.createdByDeviceModel.ifBlank { existing.createdByDeviceModel },
                        deletedByUserName = pur.deletedByUserName.ifBlank { if (pur.isDeleted) existing.deletedByUserName else "" },
                        deletedByGmail = pur.deletedByGmail.ifBlank { if (pur.isDeleted) existing.deletedByGmail else "" },
                        deletedByDeviceModel = pur.deletedByDeviceModel.ifBlank { if (pur.isDeleted) existing.deletedByDeviceModel else "" },
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                }
                dao.updatePurchase(prepared)
                existing.id
            } else {
                dao.insertPurchase(
                    pur.copy(
                        id = 0L,
                        businessId = tBizId,
                        businessSyncId = tBizSync,
                        supplierId = targetSupId,
                        supplierSyncId = targetSupSync,
                        syncId = sync,
                        updatedAt = if (pur.updatedAt > 0L) pur.updatedAt else now,
                        syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
                    )
                )
            }
            ctx.purIdByOldId[pur.id] = newId
            ctx.purIdBySyncId[pur.syncId] = newId
            ctx.purIdBySyncId[sync] = newId
            ctx.purSyncByNewId[newId] = sync
        }

        if (content.purchaseItems.isNotEmpty()) {
            val groupedPurItems = content.purchaseItems.groupBy { item ->
                ctx.purIdBySyncId[item.purchaseSyncId] ?: ctx.purIdByOldId[item.purchaseId] ?: item.purchaseId
            }
            for ((targetPurId, itemsForPur) in groupedPurItems) {
                if (targetPurId <= 0L) continue
                val targetPurSync = ctx.purSyncByNewId[targetPurId].orEmpty()
                val (tBizId, _) = ctx.resolveTargetBiz(itemsForPur.first().businessId, "")
                val dedupItems = itemsForPur.distinctBy {
                    "${it.productName.trim().lowercase()}|${it.quantity}|${it.purchasePrice}|${it.totalPrice}"
                }
                dao.deletePurchaseItems(targetPurId)
                dao.insertPurchaseItems(
                    dedupItems.map { item ->
                        item.copy(
                            id = 0,
                            purchaseId = targetPurId,
                            purchaseSyncId = targetPurSync,
                            businessId = tBizId,
                            productId = item.productId?.let { ctx.prodIdByOldId[it] ?: it }
                        )
                    }
                )
            }
        }

        for (sr in content.saleReturns) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(sr.businessId, sr.businessSyncId)
            val targetSaleId = ctx.saleIdBySyncId[sr.originalSaleSyncId] ?: ctx.saleIdByOldId[sr.originalSaleId] ?: sr.originalSaleId
            val existing = dao.getSaleReturnBySyncId(sr.syncId) ?: dao.getSaleReturnByNaturalKey(tBizId, sr.returnNumber, sr.timestamp)
            if (existing != null && !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = sr.updatedAt,
                    incomingRevision = sr.revision
                )
            ) continue
            val prev = ctx.prevSrBySync[sr.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED && prev.updatedAt == sr.updatedAt && prev.revision == sr.revision
            val prepared = sr.copy(
                id = existing?.id ?: 0L,
                businessId = tBizId,
                businessSyncId = tBizSync,
                originalSaleId = targetSaleId,
                originalSaleSyncId = ctx.saleSyncByNewId[targetSaleId] ?: sr.originalSaleSyncId,
                customerId = sr.customerId?.let { ctx.partyIdByOldId[it] ?: it },
                createdByUserName = sr.createdByUserName.ifBlank { existing?.createdByUserName.orEmpty() },
                createdByGmail = sr.createdByGmail.ifBlank { existing?.createdByGmail.orEmpty() },
                createdByDeviceModel = sr.createdByDeviceModel.ifBlank { existing?.createdByDeviceModel.orEmpty() },
                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
            )
            if (existing != null) dao.updateSaleReturn(prepared) else dao.insertSaleReturn(prepared)
        }

        for (pr in content.purchaseReturns) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(pr.businessId, pr.businessSyncId)
            val targetPurId = ctx.purIdBySyncId[pr.originalPurchaseSyncId] ?: ctx.purIdByOldId[pr.originalPurchaseId] ?: pr.originalPurchaseId
            val existing = dao.getPurchaseReturnBySyncId(pr.syncId) ?: dao.getPurchaseReturnByNaturalKey(tBizId, pr.returnNumber, pr.timestamp)
            if (existing != null && !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = pr.updatedAt,
                    incomingRevision = pr.revision
                )
            ) continue
            val prev = ctx.prevPrBySync[pr.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED && prev.updatedAt == pr.updatedAt && prev.revision == pr.revision
            val prepared = pr.copy(
                id = existing?.id ?: 0L,
                businessId = tBizId,
                businessSyncId = tBizSync,
                originalPurchaseId = targetPurId,
                originalPurchaseSyncId = ctx.purSyncByNewId[targetPurId] ?: pr.originalPurchaseSyncId,
                supplierId = pr.supplierId?.let { ctx.partyIdByOldId[it] ?: it },
                createdByUserName = pr.createdByUserName.ifBlank { existing?.createdByUserName.orEmpty() },
                createdByGmail = pr.createdByGmail.ifBlank { existing?.createdByGmail.orEmpty() },
                createdByDeviceModel = pr.createdByDeviceModel.ifBlank { existing?.createdByDeviceModel.orEmpty() },
                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
            )
            if (existing != null) dao.updatePurchaseReturn(prepared) else dao.insertPurchaseReturn(prepared)
        }

        for (mv in content.stockMovements) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(mv.businessId, mv.businessSyncId)
            val targetProdId = ctx.prodIdBySyncId[mv.productSyncId] ?: ctx.prodIdByOldId[mv.productId] ?: mv.productId
            val existing = dao.getStockMovementBySyncId(mv.syncId)
                ?: dao.getStockMovementByNaturalKey(tBizId, targetProdId, mv.movementType, mv.previousQty, mv.newQty, mv.timestamp)
            if (existing != null && !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = mv.updatedAt,
                    incomingRevision = mv.revision
                )
            ) continue
            val prev = ctx.prevSmBySync[mv.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED && prev.updatedAt == mv.updatedAt && prev.revision == mv.revision
            val prepared = mv.copy(
                id = existing?.id ?: 0L,
                businessId = tBizId,
                businessSyncId = tBizSync,
                productId = targetProdId,
                productSyncId = ctx.prodSyncByNewId[targetProdId] ?: mv.productSyncId,
                createdByUserName = mv.createdByUserName.ifBlank { existing?.createdByUserName.orEmpty() },
                createdByGmail = mv.createdByGmail.ifBlank { existing?.createdByGmail.orEmpty() },
                createdByDeviceModel = mv.createdByDeviceModel.ifBlank { existing?.createdByDeviceModel.orEmpty() },
                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
            )
            if (existing != null) dao.updateStockMovement(prepared) else dao.insertStockMovement(prepared)
        }

        for (cbt in content.cashBankTransactions) {
            val (tBizId, tBizSync) = ctx.resolveTargetBiz(cbt.businessId, cbt.businessSyncId)
            val targetAccId = ctx.accIdBySyncId[cbt.accountSyncId] ?: ctx.accIdByOldId[cbt.accountId] ?: cbt.accountId
            val existing = dao.getCashBankTransactionBySyncId(cbt.syncId)
                ?: dao.getCashBankTxByNaturalKey(tBizId, targetAccId, cbt.txType, cbt.amount, cbt.timestamp, cbt.note)
            if (existing != null && !clearExisting && SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                    localSyncStatus = existing.syncStatus,
                    localUpdatedAt = existing.updatedAt,
                    localRevision = existing.revision,
                    incomingUpdatedAt = cbt.updatedAt,
                    incomingRevision = cbt.revision
                )
            ) continue
            val prev = ctx.prevCbtBySync[cbt.syncId]
            val keepSynced = prev != null && prev.syncStatus == SyncStatus.SYNCED && prev.updatedAt == cbt.updatedAt && prev.revision == cbt.revision
            val prepared = cbt.copy(
                id = existing?.id ?: 0L,
                businessId = tBizId,
                businessSyncId = tBizSync,
                accountId = targetAccId,
                accountSyncId = ctx.accSyncByNewId[targetAccId] ?: cbt.accountSyncId,
                counterAccountId = cbt.counterAccountId?.let { ctx.accIdByOldId[it] ?: it },
                createdByUserName = cbt.createdByUserName.ifBlank { existing?.createdByUserName.orEmpty() },
                createdByGmail = cbt.createdByGmail.ifBlank { existing?.createdByGmail.orEmpty() },
                createdByDeviceModel = cbt.createdByDeviceModel.ifBlank { existing?.createdByDeviceModel.orEmpty() },
                syncStatus = if (keepSynced) SyncStatus.SYNCED else SyncStatus.PENDING
            )
            if (existing != null) dao.updateCashBankTransaction(prepared) else dao.insertCashBankTransaction(prepared)
        }
    }

    /**
     * Repairs stale local numeric foreign keys whenever parent records arrive out of order
     * across Firestore realtime listeners (preserving existing syncStatus so synced rows stay SYNCED).
     */
    suspend fun reconcileSyncRelationships() = cloudUpsertMutex.withLock {
        reconcileSyncRelationshipsInternal()
    }

    private suspend fun reconcileSyncRelationshipsInternal() {
        val bizBySync = dao.getAllBusinessesSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
        val partyBySync = dao.getAllPartiesSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
        val prodBySync = dao.getAllProductsSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
        val saleBySync = dao.getAllSalesSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
        val purBySync = dao.getAllPurchasesSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }
        val accBySync = dao.getAllCashBankAccountsSync().filter { it.syncId.isNotBlank() }.associateBy { it.syncId }

        dao.getAllProductsSync().forEach { p ->
            val targetBiz = bizBySync[p.businessSyncId]?.id
            if (targetBiz != null && p.businessId != targetBiz) {
                dao.updateProduct(p.copy(businessId = targetBiz))
            }
        }
        dao.getAllPartiesSync().forEach { pt ->
            val targetBiz = bizBySync[pt.businessSyncId]?.id
            if (targetBiz != null && pt.businessId != targetBiz) {
                dao.updateParty(pt.copy(businessId = targetBiz))
            }
        }
        dao.getAllKhataTransactionsSync().forEach { tx ->
            val targetBiz = bizBySync[tx.businessSyncId]?.id ?: tx.businessId
            val targetParty = partyBySync[tx.partySyncId]?.id ?: tx.partyId
            if (targetBiz != tx.businessId || targetParty != tx.partyId) {
                dao.updateKhataTransaction(tx.copy(businessId = targetBiz, partyId = targetParty))
            }
        }
        dao.getAllSalesSync().forEach { s ->
            val targetBiz = bizBySync[s.businessSyncId]?.id ?: s.businessId
            val targetCust = s.customerSyncId.takeIf { it.isNotBlank() }?.let { partyBySync[it]?.id } ?: s.customerId
            if (targetBiz != s.businessId || targetCust != s.customerId) {
                dao.updateSale(s.copy(businessId = targetBiz, customerId = targetCust))
            }
        }
        dao.getAllExpensesSync().forEach { e ->
            val targetBiz = bizBySync[e.businessSyncId]?.id
            if (targetBiz != null && e.businessId != targetBiz) {
                dao.updateExpense(e.copy(businessId = targetBiz))
            }
        }
        dao.getAllDiaryEntriesSync().forEach { d ->
            val targetBiz = bizBySync[d.businessSyncId]?.id
            if (targetBiz != null && d.businessId != targetBiz) {
                dao.updateDiaryEntry(d.copy(businessId = targetBiz))
            }
        }
        dao.getAllCashBankAccountsSync().forEach { a ->
            val targetBiz = bizBySync[a.businessSyncId]?.id
            if (targetBiz != null && a.businessId != targetBiz) {
                dao.updateCashBankAccount(a.copy(businessId = targetBiz))
            }
        }
        dao.getAllCashBankTransactionsSync().forEach { cbt ->
            val targetBiz = bizBySync[cbt.businessSyncId]?.id ?: cbt.businessId
            val targetAcc = accBySync[cbt.accountSyncId]?.id ?: cbt.accountId
            if (targetBiz != cbt.businessId || targetAcc != cbt.accountId) {
                dao.updateCashBankTransaction(cbt.copy(businessId = targetBiz, accountId = targetAcc))
            }
        }
        dao.getAllPurchasesSync().forEach { pur ->
            val targetBiz = bizBySync[pur.businessSyncId]?.id ?: pur.businessId
            val targetSup = pur.supplierSyncId.takeIf { it.isNotBlank() }?.let { partyBySync[it]?.id } ?: pur.supplierId
            if (targetBiz != pur.businessId || targetSup != pur.supplierId) {
                dao.updatePurchase(pur.copy(businessId = targetBiz, supplierId = targetSup))
            }
        }
        dao.getAllSaleReturnsSync().forEach { sr ->
            val targetBiz = bizBySync[sr.businessSyncId]?.id ?: sr.businessId
            val targetSale = saleBySync[sr.originalSaleSyncId]?.id ?: sr.originalSaleId
            if (targetBiz != sr.businessId || targetSale != sr.originalSaleId) {
                dao.updateSaleReturn(sr.copy(businessId = targetBiz, originalSaleId = targetSale))
            }
        }
        dao.getAllPurchaseReturnsSync().forEach { pr ->
            val targetBiz = bizBySync[pr.businessSyncId]?.id ?: pr.businessId
            val targetPur = purBySync[pr.originalPurchaseSyncId]?.id ?: pr.originalPurchaseId
            if (targetBiz != pr.businessId || targetPur != pr.originalPurchaseId) {
                dao.updatePurchaseReturn(pr.copy(businessId = targetBiz, originalPurchaseId = targetPur))
            }
        }
        dao.getAllStockMovementsSync().forEach { mv ->
            val targetBiz = bizBySync[mv.businessSyncId]?.id ?: mv.businessId
            val targetProd = prodBySync[mv.productSyncId]?.id ?: mv.productId
            if (targetBiz != mv.businessId || targetProd != mv.productId) {
                dao.updateStockMovement(mv.copy(businessId = targetBiz, productId = targetProd))
            }
        }
    }

    /**
     * Safely removes duplicate records created by prior sync/restore races while preserving
     * genuine distinct customers/entries, Recycle Bin items, and all parent->child foreign keys.
     */
    private suspend fun deduplicateLocalRecordsInternal(): Int {
        reconcileSyncRelationshipsInternal()
        var removedCount = 0

        // 1. Deduplicate Businesses by syncId / normalized name
        val allBiz = dao.getAllBusinessesSync()
        val bizGroups = allBiz.groupBy { it.name.trim().lowercase() }
        for ((_, group) in bizGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<BusinessProfile> { it.isDeleted }
                    .thenByDescending { it.revision }
                    .thenByDescending { it.syncStatus == SyncStatus.SYNCED }
                    .thenBy { it.id }
            )
            val winner = sorted.first()
            for (loser in sorted.drop(1)) {
                dao.getAllProductsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateProduct(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllPartiesSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateParty(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllSalesSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateSale(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllKhataTransactionsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateKhataTransaction(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllExpensesSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateExpense(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllDiaryEntriesSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateDiaryEntry(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllPurchasesSync().filter { it.businessId == loser.id }.forEach {
                    dao.updatePurchase(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllSaleReturnsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateSaleReturn(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllPurchaseReturnsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updatePurchaseReturn(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllStockMovementsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateStockMovement(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllCashBankAccountsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateCashBankAccount(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.getAllCashBankTransactionsSync().filter { it.businessId == loser.id }.forEach {
                    dao.updateCashBankTransaction(it.copy(businessId = winner.id, businessSyncId = winner.syncId))
                }
                dao.deleteBusiness(loser.id)
                removedCount++
            }
        }

        // 2. Deduplicate Cash & Bank Accounts
        val allAccs = dao.getAllCashBankAccountsSync()
        val accGroups = allAccs.groupBy { "${it.businessId}|${it.accountType}|${it.accountName.trim().lowercase()}" }
        for ((_, group) in accGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<CashBankAccount> { it.isDeleted }
                    .thenByDescending { it.revision }
                    .thenByDescending { kotlin.math.abs(it.currentBalance) }
                    .thenBy { it.id }
            )
            val winner = sorted.first()
            for (loser in sorted.drop(1)) {
                dao.getAllCashBankTransactionsSync().filter { it.accountId == loser.id }.forEach {
                    dao.updateCashBankTransaction(it.copy(accountId = winner.id, accountSyncId = winner.syncId))
                }
                dao.hardDeleteCashBankAccountById(loser.id)
                removedCount++
            }
        }

        // 3. Deduplicate Products within same business (only when syncId/SKU/barcode match or blank SKU)
        val allProds = dao.getAllProductsSync()
        val prodGroups = allProds.groupBy { "${it.businessId}|${it.name.trim().lowercase()}" }
        for ((_, group) in prodGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<ProductItem> { it.isDeleted }
                    .thenByDescending { it.revision }
                    .thenByDescending { it.updatedAt }
                    .thenBy { it.id }
            )
            val winner = sorted.first()
            for (loser in sorted.drop(1)) {
                if (winner.syncId != loser.syncId &&
                    winner.skuCode.isNotBlank() && loser.skuCode.isNotBlank() &&
                    !winner.skuCode.equals(loser.skuCode, ignoreCase = true)
                ) continue
                dao.getAllStockMovementsSync().filter { it.productId == loser.id }.forEach {
                    dao.updateStockMovement(it.copy(productId = winner.id, productSyncId = winner.syncId))
                }
                dao.hardDeleteProductById(loser.id)
                removedCount++
            }
        }

        // 4. Deduplicate Parties ONLY when truly the same person (same syncId, same non-empty phone, or exact clone)
        // Distinct customers who happen to share a name remain preserved so customer counts never auto-drop!
        val allParties = dao.getAllPartiesSync()
        val partyGroups = allParties.groupBy { "${it.businessId}|${it.partyType}|${it.name.trim().lowercase()}" }
        for ((_, group) in partyGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<CustomerParty> { it.isDeleted }
                    .thenByDescending { it.revision }
                    .thenByDescending { it.updatedAt }
                    .thenBy { it.id }
            )
            val winner = sorted.first()
            val winnerDigits = winner.phone.filter { it.isDigit() }
            for (loser in sorted.drop(1)) {
                val loserDigits = loser.phone.filter { it.isDigit() }
                val sameSyncId = winner.syncId.isNotBlank() && winner.syncId == loser.syncId
                val sameNonBlankPhone = winnerDigits.isNotEmpty() && winnerDigits == loserDigits
                val exactBlankPhoneClone = winnerDigits.isEmpty() && loserDigits.isEmpty() &&
                    winner.address.trim().equals(loser.address.trim(), ignoreCase = true) &&
                    (winner.createdAt / 1000L) == (loser.createdAt / 1000L)
                if (!sameSyncId && !sameNonBlankPhone && !exactBlankPhoneClone) continue

                dao.getAllKhataTransactionsSync().filter { it.partyId == loser.id }.forEach {
                    dao.updateKhataTransaction(it.copy(partyId = winner.id, partySyncId = winner.syncId))
                }
                dao.getAllSalesSync().filter { it.customerId == loser.id }.forEach {
                    dao.updateSale(it.copy(customerId = winner.id, customerSyncId = winner.syncId))
                }
                dao.getAllPurchasesSync().filter { it.supplierId == loser.id }.forEach {
                    dao.updatePurchase(it.copy(supplierId = winner.id, supplierSyncId = winner.syncId))
                }
                dao.getAllDiaryEntriesSync().filter { it.partyId == loser.id }.forEach {
                    dao.updateDiaryEntry(it.copy(partyId = winner.id))
                }
                dao.hardDeletePartyById(loser.id)
                removedCount++
            }
        }

        // 5. Deduplicate Sales (same syncId, same non-blank idempotencyKey, or exact invoice + timestamp)
        val allSales = dao.getAllSalesSync()
        val saleGroups = allSales.groupBy {
            if (it.idempotencyKey.isNotBlank()) "key|${it.idempotencyKey}"
            else "sig|${it.businessId}|${it.invoiceNumber.trim().lowercase()}|${Math.round(it.grandTotal * 100)}|${it.timestamp}"
        }
        for ((_, group) in saleGroups) {
            if (group.size <= 1) continue
            val sorted = group.sortedWith(
                compareBy<SaleInvoice> { it.isDeleted }
                    .thenByDescending { it.revision }
                    .thenByDescending { it.updatedAt }
                    .thenBy { it.id }
            )
            val winner = sorted.first()
            val winnerHasItems = dao.getSaleItemsSync(winner.id).isNotEmpty()
            for (loser in sorted.drop(1)) {
                if (!winnerHasItems && dao.getSaleItemsSync(loser.id).isNotEmpty()) {
                    dao.repointSaleItemsSaleId(loser.id, winner.id, winner.syncId)
                } else {
                    dao.deleteSaleItems(loser.id)
                }
                dao.getAllKhataTransactionsSync().filter { it.referenceInvoiceId == loser.id }.forEach {
                    dao.updateKhataTransaction(it.copy(referenceInvoiceId = winner.id))
                }
                dao.getAllSaleReturnsSync().filter { it.originalSaleId == loser.id }.forEach {
                    dao.updateSaleReturn(it.copy(originalSaleId = winner.id, originalSaleSyncId = winner.syncId))
                }
                dao.deleteSale(loser.id)
                removedCount++
            }
        }

        // 6. Deduplicate Khata Transactions (exact syncId OR exact timestamp+party+amount+note so distinct rapid user entries survive)
        val allTxs = dao.getAllKhataTransactionsSync()
        val seenTxSync = mutableSetOf<String>()
        val seenTxSig = mutableSetOf<String>()
        for (tx in allTxs.sortedWith(compareBy<KhataTransaction> { it.isDeleted }.thenByDescending { it.revision }.thenBy { it.id })) {
            val sig = "${tx.businessId}|${tx.partyId}|${tx.transactionType}|${Math.round(tx.amount * 100)}|${tx.timestamp}|${tx.note.trim()}|${tx.isDeleted}"
            if (!seenTxSync.add(tx.syncId) || !seenTxSig.add(sig)) {
                dao.hardDeleteKhataTransactionById(tx.id)
                removedCount++
            }
        }

        // 7. Deduplicate Expenses (exact syncId OR exact timestamp+amount+category+note)
        val allExps = dao.getAllExpensesSync()
        val seenExpSync = mutableSetOf<String>()
        val seenExpSig = mutableSetOf<String>()
        for (exp in allExps.sortedWith(compareBy<BusinessExpense> { it.isDeleted }.thenByDescending { it.revision }.thenBy { it.id })) {
            val sig = "${exp.businessId}|${exp.category.trim().lowercase()}|${Math.round(exp.amount * 100)}|${exp.timestamp}|${exp.note.trim()}|${exp.isDeleted}"
            if (!seenExpSync.add(exp.syncId) || !seenExpSig.add(sig)) {
                dao.hardDeleteExpenseById(exp.id)
                removedCount++
            }
        }

        // 8. Deduplicate Diary Entries (exact syncId OR exact timestamp+title+content)
        val allDiary = dao.getAllDiaryEntriesSync()
        val seenDiarySync = mutableSetOf<String>()
        val seenDiarySig = mutableSetOf<String>()
        for (d in allDiary.sortedWith(compareBy<DiaryEntry> { it.isDeleted }.thenByDescending { it.revision }.thenBy { it.id })) {
            val sig = "${d.businessId}|${d.title.trim().lowercase()}|${d.entryTimestamp}|${d.content.trim()}|${d.isDeleted}"
            if (!seenDiarySync.add(d.syncId) || !seenDiarySig.add(sig)) {
                dao.deleteDiaryEntryById(d.id)
                removedCount++
            }
        }

        // 9. Deduplicate Purchases, SaleReturns, PurchaseReturns, StockMovements, CashBankTransactions, AuditLogs
        val allPurchases = dao.getAllPurchasesSync()
        val seenPurSync = mutableSetOf<String>()
        val seenPurSig = mutableSetOf<String>()
        for (pur in allPurchases.sortedWith(compareBy<PurchaseInvoice> { it.isDeleted }.thenByDescending { it.revision }.thenBy { it.id })) {
            val sig = if (pur.idempotencyKey.isNotBlank()) "key|${pur.idempotencyKey}"
            else "sig|${pur.businessId}|${pur.invoiceNumber.trim().lowercase()}|${Math.round(pur.grandTotal * 100)}|${pur.timestamp}"
            if (!seenPurSync.add(pur.syncId) || !seenPurSig.add(sig)) {
                dao.deletePurchaseItems(pur.id)
                dao.hardDeletePurchaseById(pur.id)
                removedCount++
            }
        }

        val allSr = dao.getAllSaleReturnsSync()
        val seenSrSync = mutableSetOf<String>()
        val seenSrSig = mutableSetOf<String>()
        for (sr in allSr.sortedWith(compareByDescending<SaleReturn> { it.revision }.thenBy { it.id })) {
            val sig = "${sr.businessId}|${sr.returnNumber.trim().lowercase()}|${sr.timestamp}"
            if (!seenSrSync.add(sr.syncId) || !seenSrSig.add(sig)) {
                dao.hardDeleteSaleReturnById(sr.id)
                removedCount++
            }
        }

        val allPr = dao.getAllPurchaseReturnsSync()
        val seenPrSync = mutableSetOf<String>()
        val seenPrSig = mutableSetOf<String>()
        for (pr in allPr.sortedWith(compareByDescending<PurchaseReturn> { it.revision }.thenBy { it.id })) {
            val sig = "${pr.businessId}|${pr.returnNumber.trim().lowercase()}|${pr.timestamp}"
            if (!seenPrSync.add(pr.syncId) || !seenPrSig.add(sig)) {
                dao.hardDeletePurchaseReturnById(pr.id)
                removedCount++
            }
        }

        val allMv = dao.getAllStockMovementsSync()
        val seenMvSync = mutableSetOf<String>()
        val seenMvSig = mutableSetOf<String>()
        for (mv in allMv.sortedBy { it.id }) {
            val sig = "${mv.businessId}|${mv.productId}|${mv.movementType}|${mv.previousQty}|${mv.newQty}|${mv.timestamp}"
            if (!seenMvSync.add(mv.syncId) || !seenMvSig.add(sig)) {
                dao.hardDeleteStockMovementById(mv.id)
                removedCount++
            }
        }

        val allCbt = dao.getAllCashBankTransactionsSync()
        val seenCbtSync = mutableSetOf<String>()
        val seenCbtSig = mutableSetOf<String>()
        for (ctx in allCbt.sortedWith(compareBy<CashBankTransaction> { it.isDeleted }.thenBy { it.id })) {
            val sig = "${ctx.businessId}|${ctx.accountId}|${ctx.txType}|${Math.round(ctx.amount * 100)}|${ctx.timestamp}|${ctx.note.trim()}"
            if (!seenCbtSync.add(ctx.syncId) || !seenCbtSig.add(sig)) {
                dao.hardDeleteCashBankTxById(ctx.id)
                removedCount++
            }
        }

        val allAudit = dao.getAllAuditLogsSync()
        val seenAuditSync = mutableSetOf<String>()
        for (aud in allAudit.sortedBy { it.id }) {
            if (!seenAuditSync.add(aud.syncId)) {
                dao.hardDeleteAuditLogById(aud.id)
                removedCount++
            }
        }

        return removedCount
    }
}
