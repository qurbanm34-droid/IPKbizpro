package com.example.data

import androidx.room.withTransaction
import com.example.data.dao.VyaparDao
import com.example.data.entity.AuditLog
import com.example.data.entity.BusinessExpense
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.data.entity.CustomerParty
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
import com.example.data.entity.SyncStatus
import com.example.util.ErpConfig
import com.example.util.MoneyMath
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class ErpRepositoryHelper(
    private val dao: VyaparDao,
    private val db: AppDatabase? = null
) {
    private val cashAccountInitMutex = Mutex()

    private suspend fun <T> runAtomic(block: suspend () -> T): T {
        return if (db != null) {
            db.withTransaction { block() }
        } else {
            block()
        }
    }

    private suspend fun resolveBizSyncId(businessId: Long): String {
        return dao.getBusinessById(businessId)?.syncId ?: "biz_default"
    }

    suspend fun ensureDefaultStaffRoles() {
        if (dao.getAllStaffRolesSync().isNotEmpty()) return
        val defaults = listOf(
            StaffRoleProfile(
                roleName = ErpConfig.ROLE_OWNER,
                canSell = true, canPurchase = true, canEditStock = true, canAdjustKhata = true,
                canEditExpense = true, canViewProfitReports = true, canManageSettings = true,
                canRecoverDeleted = true, canTransferBusinessStock = true
            ),
            StaffRoleProfile(
                roleName = ErpConfig.ROLE_MANAGER,
                canSell = true, canPurchase = true, canEditStock = true, canAdjustKhata = true,
                canEditExpense = true, canViewProfitReports = true, canManageSettings = false,
                canRecoverDeleted = false, canTransferBusinessStock = true
            ),
            StaffRoleProfile(
                roleName = ErpConfig.ROLE_SALESPERSON,
                canSell = true, canPurchase = false, canEditStock = false, canAdjustKhata = true,
                canEditExpense = false, canViewProfitReports = false, canManageSettings = false,
                canRecoverDeleted = false, canTransferBusinessStock = false
            ),
            StaffRoleProfile(
                roleName = ErpConfig.ROLE_STOCK_MANAGER,
                canSell = false, canPurchase = true, canEditStock = true, canAdjustKhata = false,
                canEditExpense = false, canViewProfitReports = false, canManageSettings = false,
                canRecoverDeleted = false, canTransferBusinessStock = false
            ),
            StaffRoleProfile(
                roleName = ErpConfig.ROLE_ACCOUNTANT,
                canSell = false, canPurchase = true, canEditStock = false, canAdjustKhata = true,
                canEditExpense = true, canViewProfitReports = true, canManageSettings = false,
                canRecoverDeleted = false, canTransferBusinessStock = false
            )
        )
        defaults.forEach { dao.insertStaffRole(it) }
    }

    suspend fun ensureDefaultCashBankAccounts(
        businessId: Long,
        auth: DeviceAuthInfo? = null,
        userId: String = ""
    ): Pair<CashBankAccount, CashBankAccount> = cashAccountInitMutex.withLock {
        val existing = dao.getCashBankAccountsForBusinessSync(businessId)
        val bSync = resolveBizSyncId(businessId)
        val cashName = "Cash in Hand (Shop Counter)"
        var cash = existing.firstOrNull { it.accountType == CashBankAccount.TYPE_CASH }
            ?: dao.getCashBankAccountByNaturalKey(businessId, CashBankAccount.TYPE_CASH, cashName)?.takeIf { !it.isDeleted }
        val userBank = existing.firstOrNull { it.accountType == CashBankAccount.TYPE_BANK }
        val now = System.currentTimeMillis()
        val safeBizKey = bSync.ifBlank { "biz_$businessId" }.replace(Regex("[^a-zA-Z0-9_]"), "_").take(24)
        if (cash == null) {
            val acc = CashBankAccount(
                businessId = businessId,
                businessSyncId = bSync,
                accountName = cashName,
                accountType = CashBankAccount.TYPE_CASH,
                openingBalance = 0.0,
                currentBalance = 0.0,
                isDefault = true,
                syncId = "cba_cash_${safeBizKey}",
                createdAt = now,
                updatedAt = now,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
            val existingBySync = dao.getCashBankAccountBySyncId(acc.syncId)
            cash = if (existingBySync != null && !existingBySync.isDeleted) {
                existingBySync
            } else {
                val id = dao.insertCashBankAccount(acc)
                acc.copy(id = id)
            }
        }
        return@withLock cash to (userBank ?: cash)
    }

    suspend fun validateProductSkuAndBarcode(
        businessId: Long,
        skuCode: String,
        barcode: String,
        excludeId: Long = 0L
    ): String? {
        val sku = skuCode.trim()
        val code = barcode.trim()
        if (sku.isEmpty() && code.isEmpty()) return null
        val dup = dao.findDuplicateSkuOrBarcode(businessId, sku, code, excludeId) ?: return null
        return when {
            sku.isNotEmpty() && dup.skuCode.equals(sku, ignoreCase = true) ->
                "SKU '$sku' already exists on '${dup.name}'."
            else ->
                "Barcode '$code' already belongs to '${dup.name}'."
        }
    }

    suspend fun recordAudit(
        businessId: Long,
        action: String,
        recordType: String,
        recordId: Long = 0L,
        previousValue: String = "",
        newValue: String = "",
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) {
        val now = System.currentTimeMillis()
        val bSync = resolveBizSyncId(businessId)
        dao.insertAuditLog(
            AuditLog(
                businessId = businessId,
                actorName = auth?.deviceName?.ifBlank { "Owner" } ?: "Owner",
                actorRole = actorRole,
                deviceId = auth?.deviceId ?: "",
                action = action,
                recordType = recordType,
                recordId = recordId,
                previousValue = previousValue.take(400),
                newValue = newValue.take(400),
                timestamp = now,
                businessSyncId = bSync,
                syncStatus = SyncStatus.PENDING,
                updatedAt = now,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
    }

    suspend fun completeSaleWithErp(
        sale: SaleInvoice,
        items: List<SaleInvoiceItem>,
        allowNegativeStock: Boolean,
        costingMethod: String,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Long = runAtomic {
        if (sale.idempotencyKey.isNotBlank()) {
            val dup = dao.getSaleByIdempotencyKey(sale.idempotencyKey)
            if (dup != null) return@runAtomic dup.id
        }

        val now = System.currentTimeMillis()
        val bSync = sale.businessSyncId.ifBlank { resolveBizSyncId(sale.businessId) }
        val customer = if (sale.customerId != null) dao.getPartyById(sale.customerId) else null
        val saleSyncId = sale.syncId.ifBlank { "sal_" + UUID.randomUUID().toString().replace("-", "").take(16) }

        val preparedItems = mutableListOf<SaleInvoiceItem>()
        val autoCreatedProductIds = mutableSetOf<Long>()
        for (item in items) {
            val prodId = item.productId
            if (prodId == null) {
                val cleanName = item.productName.trim()
                val isGenericPlaceholder = cleanName.isBlank() ||
                    cleanName.equals("Khata Purchase", ignoreCase = true) ||
                    cleanName.equals("Miscellaneous", ignoreCase = true)
                if (isGenericPlaceholder) {
                    preparedItems.add(item)
                    continue
                }
                val existingProd = dao.findProductInBusinessBySkuOrName(sale.businessId, "", cleanName)
                if (existingProd != null) {
                    val effectiveCost = if (costingMethod == ErpConfig.COST_FIFO) {
                        consumeFifoCost(existingProd.id, item.quantity, existingProd.purchasePrice)
                    } else {
                        MoneyMath.round2(existingProd.purchasePrice)
                    }
                    preparedItems.add(
                        item.copy(
                            productId = existingProd.id,
                            purchasePrice = if (item.purchasePrice > 0.0) item.purchasePrice else effectiveCost
                        )
                    )
                } else {
                    val unitSalePrice = MoneyMath.round2(
                        if (item.salePrice > 0.0) item.salePrice
                        else if (item.quantity > 0) item.totalPrice / item.quantity else item.totalPrice
                    )
                    val newProd = ProductItem(
                        businessId = sale.businessId,
                        name = cleanName,
                        category = "Auto-Added",
                        purchasePrice = MoneyMath.round2(item.purchasePrice.coerceAtLeast(0.0)),
                        salePrice = unitSalePrice,
                        stockQuantity = 0,
                        lowStockAlert = 5,
                        unit = "pcs",
                        createdAt = now,
                        updatedAt = now,
                        businessSyncId = bSync,
                        syncStatus = SyncStatus.PENDING,
                        revision = 1,
                        createdByDeviceId = auth?.deviceId ?: sale.createdByDeviceId,
                        createdByDeviceName = auth?.deviceName ?: sale.createdByDeviceName,
                        createdByRole = auth?.roleDisplayLabel ?: actorRole,
                        createdByUserId = userId.ifBlank { sale.createdByUserId },
                        createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole).ifBlank { sale.createdByUserName },
                        createdByGmail = DeleterAuditFormatter.resolveGmail(auth).ifBlank { sale.createdByGmail },
                        createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth).ifBlank { sale.createdByDeviceModel }
                    )
                    val newProdId = dao.insertProduct(newProd)
                    autoCreatedProductIds.add(newProdId)
                    recordAudit(
                        businessId = sale.businessId,
                        action = "AUTO_ADD_STOCK",
                        recordType = "PRODUCT",
                        recordId = newProdId,
                        newValue = "$cleanName (Auto-added to Stock on Sale @ Rs $unitSalePrice)",
                        auth = auth,
                        actorRole = actorRole,
                        userId = userId
                    )
                    preparedItems.add(item.copy(productId = newProdId))
                }
                continue
            }
            val prod = dao.getProductById(prodId) ?: continue
            if (!allowNegativeStock && prod.stockQuantity < item.quantity) {
                throw IllegalStateException("Insufficient stock for '${prod.name}': available ${prod.stockQuantity} ${prod.unit}, requested ${item.quantity}")
            }

            val effectiveUnitCost = if (costingMethod == ErpConfig.COST_FIFO) {
                consumeFifoCost(prodId, item.quantity, prod.purchasePrice)
            } else {
                MoneyMath.round2(prod.purchasePrice)
            }
            preparedItems.add(item.copy(purchasePrice = effectiveUnitCost))
        }

        val preparedSale = sale.copy(
            syncId = saleSyncId,
            businessSyncId = bSync,
            customerSyncId = customer?.syncId ?: sale.customerSyncId,
            cogsMethod = costingMethod,
            syncStatus = SyncStatus.PENDING,
            createdAt = if (sale.createdAt > 0L) sale.createdAt else now,
            updatedAt = now,
            revision = sale.revision.coerceAtLeast(1),
            createdByDeviceId = auth?.deviceId ?: sale.createdByDeviceId,
            createdByDeviceName = auth?.deviceName ?: sale.createdByDeviceName,
            createdByRole = auth?.roleDisplayLabel ?: sale.createdByRole,
            createdByUserId = userId.ifBlank { sale.createdByUserId },
            createdByUserName = sale.createdByUserName.ifBlank { DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole) },
            createdByGmail = sale.createdByGmail.ifBlank { DeleterAuditFormatter.resolveGmail(auth) },
            createdByDeviceModel = sale.createdByDeviceModel.ifBlank { DeleterAuditFormatter.resolveDeviceModel(auth) },
            lastSyncError = "",
            retryCount = 0
        )
        val saleId = dao.insertSale(preparedSale)
        dao.insertSaleItems(preparedItems.map { it.copy(saleId = saleId, saleSyncId = saleSyncId) })

        for (item in preparedItems) {
            val prodId = item.productId ?: continue
            val prod = dao.getProductById(prodId) ?: continue
            if (prodId in autoCreatedProductIds) {
                dao.insertStockMovement(
                    StockMovement(
                        businessId = sale.businessId,
                        productId = prod.id,
                        productName = prod.name,
                        movementType = StockMovement.TYPE_OPENING,
                        previousQty = 0,
                        addedQty = 0,
                        deductedQty = 0,
                        newQty = 0,
                        unitCost = item.purchasePrice,
                        referenceType = "SALE",
                        referenceId = saleId,
                        note = "Auto-added unlisted item from Bill #${sale.invoiceNumber} (Sold Qty: ${item.quantity})",
                        timestamp = sale.timestamp,
                        createdAt = now,
                        businessSyncId = bSync,
                        productSyncId = prod.syncId,
                        createdByDeviceId = auth?.deviceId ?: "",
                        createdByDeviceName = auth?.deviceName ?: "Main Admin",
                        createdByRole = actorRole,
                        createdByUserId = userId,
                        createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                        createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                        createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                    )
                )
                continue
            }
            val newQty = if (allowNegativeStock) prod.stockQuantity - item.quantity else (prod.stockQuantity - item.quantity).coerceAtLeast(0)
            dao.updateStock(prod.id, newQty, now, SyncStatus.PENDING)
            dao.insertStockMovement(
                StockMovement(
                    businessId = sale.businessId,
                    productId = prod.id,
                    productName = prod.name,
                    movementType = StockMovement.TYPE_SALE_OUT,
                    previousQty = prod.stockQuantity,
                    addedQty = 0,
                    deductedQty = item.quantity,
                    newQty = newQty,
                    unitCost = item.purchasePrice,
                    referenceType = "SALE",
                    referenceId = saleId,
                    note = "Invoice #${sale.invoiceNumber}",
                    timestamp = sale.timestamp,
                    createdAt = now,
                    businessSyncId = bSync,
                    productSyncId = prod.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        if (sale.paidAmount > 0.0) {
            val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(sale.businessId, auth, userId)
            val isBank = sale.paymentStatus == SaleInvoice.STATUS_PAID_ONLINE
            val targetAcc = if (isBank) bankAcc else cashAcc
            val newAccBal = MoneyMath.add(targetAcc.currentBalance, sale.paidAmount)
            dao.updateCashBankAccount(targetAcc.copy(currentBalance = newAccBal, updatedAt = now, revision = targetAcc.revision + 1, syncStatus = SyncStatus.PENDING))
            dao.insertCashBankTransaction(
                CashBankTransaction(
                    businessId = sale.businessId,
                    accountId = targetAcc.id,
                    accountName = targetAcc.accountName,
                    txType = if (isBank) CashBankTransaction.TX_BANK_DEPOSIT else CashBankTransaction.TX_CASH_IN,
                    amount = MoneyMath.round2(sale.paidAmount),
                    balanceAfter = newAccBal,
                    isInternalTransfer = false,
                    referenceType = "SALE",
                    referenceId = saleId,
                    note = "Sale #${sale.invoiceNumber} (${sale.customerName})",
                    timestamp = sale.timestamp,
                    createdAt = now,
                    businessSyncId = bSync,
                    accountSyncId = targetAcc.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        if (sale.dueAmount > 0.0 && customer != null) {
            val newBal = MoneyMath.add(customer.currentBalance, sale.dueAmount)
            dao.updatePartyBalance(customer.id, newBal, now, SyncStatus.PENDING)
            val devName = auth?.deviceName ?: "Main Admin"
            dao.insertKhataTransaction(
                KhataTransaction(
                    businessId = sale.businessId,
                    partyId = customer.id,
                    partyName = customer.name,
                    partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                    transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                    amount = MoneyMath.round2(sale.dueAmount),
                    balanceAfter = newBal,
                    referenceInvoiceId = saleId,
                    note = "Bill #${sale.invoiceNumber} Credit (Total: ${sale.grandTotal}, Paid: ${sale.paidAmount})",
                    businessSyncId = bSync,
                    partySyncId = customer.syncId,
                    createdAt = now,
                    updatedAt = now,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = devName,
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    collectedByLabel = devName,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        recordAudit(
            businessId = sale.businessId,
            action = "CREATE_SALE",
            recordType = "SALE",
            recordId = saleId,
            newValue = "Invoice #${sale.invoiceNumber}, Total: Rs ${sale.grandTotal}, Paid: Rs ${sale.paidAmount}",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
        saleId
    }

    private suspend fun consumeFifoCost(productId: Long, qtyNeeded: Int, fallbackCost: Double): Double {
        if (qtyNeeded <= 0) return MoneyMath.round2(fallbackCost)
        val lots = dao.getOpenFifoLotsForProduct(productId)
        if (lots.isEmpty()) return MoneyMath.round2(fallbackCost)
        var remainingToConsume = qtyNeeded
        var totalCost = 0.0
        for (lot in lots) {
            if (remainingToConsume <= 0) break
            val take = minOf(remainingToConsume, lot.remainingQtyForFifo)
            totalCost = MoneyMath.add(totalCost, MoneyMath.multiply(take.toDouble(), lot.purchasePrice))
            dao.updatePurchaseItemFifoRemaining(lot.id, lot.remainingQtyForFifo - take)
            remainingToConsume -= take
        }
        if (remainingToConsume > 0) {
            totalCost = MoneyMath.add(totalCost, MoneyMath.multiply(remainingToConsume.toDouble(), fallbackCost))
        }
        return MoneyMath.round2(totalCost / qtyNeeded.toDouble())
    }

    suspend fun processSaleReturnErp(
        saleId: Long,
        refundMode: String,
        reason: String,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Long = runAtomic {
        val sale = dao.getSaleById(saleId) ?: throw IllegalStateException("Sale not found")
        if (dao.getSaleReturnsForSaleSync(saleId).isNotEmpty()) {
            throw IllegalStateException("Sale return already processed for Bill #${sale.invoiceNumber}")
        }
        val items = dao.getSaleItemsSync(saleId)
        val now = System.currentTimeMillis()
        val bSync = sale.businessSyncId.ifBlank { resolveBizSyncId(sale.businessId) }
        val arr = JSONArray()

        for (item in items) {
            arr.put(
                JSONObject().apply {
                    put("productId", item.productId ?: 0L)
                    put("productName", item.productName)
                    put("quantity", item.quantity)
                    put("salePrice", item.salePrice)
                    put("totalPrice", item.totalPrice)
                }
            )
            val prodId = item.productId ?: continue
            val prod = dao.getProductById(prodId) ?: continue
            val newQty = prod.stockQuantity + item.quantity
            dao.updateStock(prod.id, newQty, now, SyncStatus.PENDING)
            dao.insertStockMovement(
                StockMovement(
                    businessId = sale.businessId,
                    productId = prod.id,
                    productName = prod.name,
                    movementType = StockMovement.TYPE_SALE_RETURN_IN,
                    previousQty = prod.stockQuantity,
                    addedQty = item.quantity,
                    deductedQty = 0,
                    newQty = newQty,
                    unitCost = item.purchasePrice,
                    referenceType = "SALE_RETURN",
                    referenceId = saleId,
                    note = "Return #${sale.invoiceNumber}: $reason",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = bSync,
                    productSyncId = prod.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        val df = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault())
        val returnNo = "SRT-${df.format(Date(now))}"
        val retId = dao.insertSaleReturn(
            SaleReturn(
                businessId = sale.businessId,
                returnNumber = returnNo,
                originalSaleId = sale.id,
                originalInvoiceNumber = sale.invoiceNumber,
                customerId = sale.customerId,
                customerName = sale.customerName,
                refundAmount = sale.grandTotal,
                refundMode = refundMode,
                reason = reason,
                itemsSummaryJson = arr.toString(),
                timestamp = now,
                createdAt = now,
                businessSyncId = bSync,
                originalSaleSyncId = sale.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )

        if (sale.dueAmount > 0.0 && sale.customerId != null) {
            val cust = dao.getPartyById(sale.customerId)
            if (cust != null) {
                val creditToReverse = minOf(cust.currentBalance, sale.dueAmount).coerceAtLeast(0.0)
                val newBal = MoneyMath.subtract(cust.currentBalance, creditToReverse)
                dao.updatePartyBalance(cust.id, newBal, now, SyncStatus.PENDING)
                dao.insertKhataTransaction(
                    KhataTransaction(
                        businessId = sale.businessId,
                        partyId = cust.id,
                        partyName = cust.name,
                        partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                        transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
                        amount = creditToReverse,
                        balanceAfter = newBal,
                        referenceInvoiceId = sale.id,
                        note = "Sale Return #$returnNo for Bill #${sale.invoiceNumber}",
                        businessSyncId = bSync,
                        partySyncId = cust.syncId,
                        createdAt = now,
                        updatedAt = now,
                        createdByDeviceId = auth?.deviceId ?: "",
                        createdByDeviceName = auth?.deviceName ?: "Main Admin",
                        createdByRole = actorRole,
                        createdByUserId = userId,
                        collectedByLabel = auth?.deviceName ?: "Main Admin",
                        createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                        createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                        createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                    )
                )
            }
        }

        val cashRefundAmount = if (refundMode == "Khata Credit") 0.0 else sale.paidAmount
        if (cashRefundAmount > 0.0) {
            val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(sale.businessId, auth, userId)
            val isBank = refundMode.equals("Bank", ignoreCase = true)
            val targetAcc = if (isBank) bankAcc else cashAcc
            val newAccBal = MoneyMath.subtract(targetAcc.currentBalance, cashRefundAmount)
            dao.updateCashBankAccount(targetAcc.copy(currentBalance = newAccBal, updatedAt = now, revision = targetAcc.revision + 1, syncStatus = SyncStatus.PENDING))
            dao.insertCashBankTransaction(
                CashBankTransaction(
                    businessId = sale.businessId,
                    accountId = targetAcc.id,
                    accountName = targetAcc.accountName,
                    txType = if (isBank) CashBankTransaction.TX_BANK_WITHDRAWAL else CashBankTransaction.TX_CASH_OUT,
                    amount = cashRefundAmount,
                    balanceAfter = newAccBal,
                    isInternalTransfer = false,
                    referenceType = "SALE_RETURN",
                    referenceId = retId,
                    note = "Refund #$returnNo (${sale.customerName})",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = bSync,
                    accountSyncId = targetAcc.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        recordAudit(
            businessId = sale.businessId,
            action = "SALE_RETURN",
            recordType = "SALE_RETURN",
            recordId = retId,
            previousValue = "Invoice #${sale.invoiceNumber} (${sale.grandTotal})",
            newValue = "Return #$returnNo ($refundMode): Rs ${sale.grandTotal}",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
        retId
    }

    suspend fun recordPurchaseInvoice(
        purchase: PurchaseInvoice,
        items: List<PurchaseInvoiceItem>,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Long = runAtomic {
        if (purchase.idempotencyKey.isNotBlank()) {
            val dup = dao.getPurchaseByIdempotencyKey(purchase.idempotencyKey)
            if (dup != null) return@runAtomic dup.id
        }
        val now = System.currentTimeMillis()
        val bSync = purchase.businessSyncId.ifBlank { resolveBizSyncId(purchase.businessId) }
        val supplier = if (purchase.supplierId != null) dao.getPartyById(purchase.supplierId) else null
        val purSyncId = purchase.syncId.ifBlank { "pur_" + UUID.randomUUID().toString().replace("-", "").take(16) }

        val prepared = purchase.copy(
            syncId = purSyncId,
            businessSyncId = bSync,
            supplierSyncId = supplier?.syncId ?: purchase.supplierSyncId,
            syncStatus = SyncStatus.PENDING,
            createdAt = if (purchase.createdAt > 0L) purchase.createdAt else now,
            updatedAt = now,
            createdByDeviceId = auth?.deviceId ?: "",
            createdByDeviceName = auth?.deviceName ?: "Main Admin",
            createdByRole = actorRole,
            createdByUserId = userId,
            createdByUserName = purchase.createdByUserName.ifBlank { DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole) },
            createdByGmail = purchase.createdByGmail.ifBlank { DeleterAuditFormatter.resolveGmail(auth) },
            createdByDeviceModel = purchase.createdByDeviceModel.ifBlank { DeleterAuditFormatter.resolveDeviceModel(auth) }
        )
        val purchaseId = dao.insertPurchase(prepared)
        val taggedItems = items.map {
            it.copy(
                purchaseId = purchaseId,
                remainingQtyForFifo = it.quantity,
                purchaseSyncId = purSyncId,
                businessId = purchase.businessId,
                timestamp = purchase.timestamp
            )
        }
        dao.insertPurchaseItems(taggedItems)

        for (item in taggedItems) {
            val prodId = item.productId ?: continue
            val prod = dao.getProductById(prodId) ?: continue
            val newQty = prod.stockQuantity + item.quantity
            val newWeightedCost = MoneyMath.computeWeightedAvgCost(
                existingQty = prod.stockQuantity,
                existingUnitCost = prod.purchasePrice,
                addedQty = item.quantity,
                addedUnitCost = item.purchasePrice
            )
            dao.updateProduct(
                prod.copy(
                    stockQuantity = newQty,
                    purchasePrice = newWeightedCost,
                    updatedAt = now,
                    revision = prod.revision + 1,
                    syncStatus = SyncStatus.PENDING
                )
            )
            dao.insertStockMovement(
                StockMovement(
                    businessId = purchase.businessId,
                    productId = prod.id,
                    productName = prod.name,
                    movementType = StockMovement.TYPE_PURCHASE_IN,
                    previousQty = prod.stockQuantity,
                    addedQty = item.quantity,
                    deductedQty = 0,
                    newQty = newQty,
                    unitCost = item.purchasePrice,
                    referenceType = "PURCHASE",
                    referenceId = purchaseId,
                    note = "Purchase #${purchase.invoiceNumber}",
                    timestamp = purchase.timestamp,
                    createdAt = now,
                    businessSyncId = bSync,
                    productSyncId = prod.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        if (purchase.paidAmount > 0.0) {
            val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(purchase.businessId, auth, userId)
            val isBank = purchase.paymentMethod.equals("Bank", ignoreCase = true)
            val targetAcc = if (isBank) bankAcc else cashAcc
            val newAccBal = MoneyMath.subtract(targetAcc.currentBalance, purchase.paidAmount)
            dao.updateCashBankAccount(targetAcc.copy(currentBalance = newAccBal, updatedAt = now, revision = targetAcc.revision + 1, syncStatus = SyncStatus.PENDING))
            dao.insertCashBankTransaction(
                CashBankTransaction(
                    businessId = purchase.businessId,
                    accountId = targetAcc.id,
                    accountName = targetAcc.accountName,
                    txType = if (isBank) CashBankTransaction.TX_BANK_WITHDRAWAL else CashBankTransaction.TX_CASH_OUT,
                    amount = purchase.paidAmount,
                    balanceAfter = newAccBal,
                    isInternalTransfer = false,
                    referenceType = "PURCHASE",
                    referenceId = purchaseId,
                    note = "Purchase #${purchase.invoiceNumber} (${purchase.supplierName})",
                    timestamp = purchase.timestamp,
                    createdAt = now,
                    businessSyncId = bSync,
                    accountSyncId = targetAcc.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        if (purchase.dueAmount > 0.0 && supplier != null) {
            val newBal = MoneyMath.add(supplier.currentBalance, purchase.dueAmount)
            dao.updatePartyBalance(supplier.id, newBal, now, SyncStatus.PENDING)
            dao.insertKhataTransaction(
                KhataTransaction(
                    businessId = purchase.businessId,
                    partyId = supplier.id,
                    partyName = supplier.name,
                    partyType = CustomerParty.PARTY_TYPE_SUPPLIER,
                    transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                    amount = purchase.dueAmount,
                    balanceAfter = newBal,
                    referenceInvoiceId = purchaseId,
                    note = "Purchase #${purchase.invoiceNumber} Credit Payable",
                    businessSyncId = bSync,
                    partySyncId = supplier.syncId,
                    createdAt = now,
                    updatedAt = now,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    collectedByLabel = auth?.deviceName ?: "Main Admin",
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        recordAudit(
            businessId = purchase.businessId,
            action = "CREATE_PURCHASE",
            recordType = "PURCHASE",
            recordId = purchaseId,
            newValue = "Purchase #${purchase.invoiceNumber}, Total: Rs ${purchase.grandTotal}",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
        purchaseId
    }

    suspend fun processPurchaseReturn(
        purchaseId: Long,
        refundMode: String,
        reason: String,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Long = runAtomic {
        val pur = dao.getPurchaseById(purchaseId) ?: throw IllegalStateException("Purchase not found")
        val items = dao.getPurchaseItemsSync(purchaseId)
        val now = System.currentTimeMillis()
        val bSync = pur.businessSyncId.ifBlank { resolveBizSyncId(pur.businessId) }
        val arr = JSONArray()

        for (item in items) {
            val prodId = item.productId ?: continue
            val prod = dao.getProductById(prodId) ?: continue
            if (prod.stockQuantity < item.quantity) {
                throw IllegalStateException("Cannot return '${prod.name}': only ${prod.stockQuantity} in stock.")
            }
            val newQty = prod.stockQuantity - item.quantity
            dao.updateStock(prod.id, newQty, now, SyncStatus.PENDING)
            dao.insertStockMovement(
                StockMovement(
                    businessId = pur.businessId,
                    productId = prod.id,
                    productName = prod.name,
                    movementType = StockMovement.TYPE_PURCHASE_RETURN_OUT,
                    previousQty = prod.stockQuantity,
                    addedQty = 0,
                    deductedQty = item.quantity,
                    newQty = newQty,
                    unitCost = item.purchasePrice,
                    referenceType = "PURCHASE_RETURN",
                    referenceId = pur.id,
                    note = "Purchase Return #${pur.invoiceNumber}: $reason",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = bSync,
                    productSyncId = prod.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
            arr.put(
                JSONObject().apply {
                    put("productName", item.productName)
                    put("quantity", item.quantity)
                    put("purchasePrice", item.purchasePrice)
                }
            )
        }

        val df = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault())
        val returnNo = "PRT-${df.format(Date(now))}"
        val retId = dao.insertPurchaseReturn(
            PurchaseReturn(
                businessId = pur.businessId,
                returnNumber = returnNo,
                originalPurchaseId = pur.id,
                originalInvoiceNumber = pur.invoiceNumber,
                supplierId = pur.supplierId,
                supplierName = pur.supplierName,
                refundAmount = pur.grandTotal,
                refundMode = refundMode,
                reason = reason,
                itemsSummaryJson = arr.toString(),
                timestamp = now,
                createdAt = now,
                businessSyncId = bSync,
                originalPurchaseSyncId = pur.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )

        if (pur.dueAmount > 0.0 && pur.supplierId != null) {
            val sup = dao.getPartyById(pur.supplierId)
            if (sup != null) {
                val reduce = minOf(sup.currentBalance, pur.dueAmount).coerceAtLeast(0.0)
                val newBal = MoneyMath.subtract(sup.currentBalance, reduce)
                dao.updatePartyBalance(sup.id, newBal, now, SyncStatus.PENDING)
                dao.insertKhataTransaction(
                    KhataTransaction(
                        businessId = pur.businessId,
                        partyId = sup.id,
                        partyName = sup.name,
                        partyType = CustomerParty.PARTY_TYPE_SUPPLIER,
                        transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
                        amount = reduce,
                        balanceAfter = newBal,
                        referenceInvoiceId = retId,
                        note = "Purchase Return #$returnNo",
                        businessSyncId = bSync,
                        partySyncId = sup.syncId,
                        createdAt = now,
                        updatedAt = now,
                        createdByDeviceId = auth?.deviceId ?: "",
                        createdByDeviceName = auth?.deviceName ?: "Main Admin",
                        createdByRole = actorRole,
                        createdByUserId = userId,
                        collectedByLabel = auth?.deviceName ?: "Main Admin",
                        createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                        createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                        createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                    )
                )
            }
        }

        if (pur.paidAmount > 0.0) {
            val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(pur.businessId, auth, userId)
            val isBank = refundMode.equals("Bank", ignoreCase = true)
            val targetAcc = if (isBank) bankAcc else cashAcc
            val newBal = MoneyMath.add(targetAcc.currentBalance, pur.paidAmount)
            dao.updateCashBankAccount(targetAcc.copy(currentBalance = newBal, updatedAt = now, revision = targetAcc.revision + 1, syncStatus = SyncStatus.PENDING))
            dao.insertCashBankTransaction(
                CashBankTransaction(
                    businessId = pur.businessId,
                    accountId = targetAcc.id,
                    accountName = targetAcc.accountName,
                    txType = if (isBank) CashBankTransaction.TX_BANK_DEPOSIT else CashBankTransaction.TX_CASH_IN,
                    amount = pur.paidAmount,
                    balanceAfter = newBal,
                    isInternalTransfer = false,
                    referenceType = "PURCHASE_RETURN",
                    referenceId = retId,
                    note = "Purchase Return Refund #$returnNo",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = bSync,
                    accountSyncId = targetAcc.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
        }

        recordAudit(
            businessId = pur.businessId,
            action = "PURCHASE_RETURN",
            recordType = "PURCHASE_RETURN",
            recordId = retId,
            previousValue = "Purchase #${pur.invoiceNumber}",
            newValue = "Return #$returnNo: Rs ${pur.grandTotal}",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
        retId
    }

    suspend fun adjustStockWithMovement(
        productId: Long,
        deltaQty: Int,
        movementType: String,
        note: String,
        allowNegativeStock: Boolean,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) = runAtomic {
        val prod = dao.getProductById(productId) ?: return@runAtomic
        val newQty = prod.stockQuantity + deltaQty
        if (!allowNegativeStock && newQty < 0) {
            throw IllegalStateException("Cannot adjust below 0 stock for '${prod.name}'.")
        }
        val now = System.currentTimeMillis()
        dao.updateStock(prod.id, newQty, now, SyncStatus.PENDING)
        dao.insertStockMovement(
            StockMovement(
                businessId = prod.businessId,
                productId = prod.id,
                productName = prod.name,
                movementType = movementType,
                previousQty = prod.stockQuantity,
                addedQty = if (deltaQty > 0) deltaQty else 0,
                deductedQty = if (deltaQty < 0) -deltaQty else 0,
                newQty = newQty,
                unitCost = prod.purchasePrice,
                referenceType = "ADJUSTMENT",
                referenceId = prod.id,
                note = note,
                timestamp = now,
                createdAt = now,
                businessSyncId = prod.businessSyncId.ifBlank { resolveBizSyncId(prod.businessId) },
                productSyncId = prod.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
        recordAudit(
            businessId = prod.businessId,
            action = "STOCK_$movementType",
            recordType = "PRODUCT",
            recordId = prod.id,
            previousValue = "Stock: ${prod.stockQuantity}",
            newValue = "Stock: $newQty ($note)",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
    }

    suspend fun transferStockBetweenBusinesses(
        sourceProductId: Long,
        targetBusinessId: Long,
        qty: Int,
        note: String,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) = runAtomic {
        if (qty <= 0) throw IllegalArgumentException("Transfer quantity must be positive.")
        val source = dao.getProductById(sourceProductId) ?: throw IllegalStateException("Source product not found.")
        if (source.businessId == targetBusinessId) throw IllegalArgumentException("Select a different destination business.")
        if (source.stockQuantity < qty) throw IllegalStateException("Insufficient stock (${source.stockQuantity} ${source.unit}) to transfer $qty.")

        val now = System.currentTimeMillis()
        val srcNewQty = source.stockQuantity - qty
        dao.updateStock(source.id, srcNewQty, now, SyncStatus.PENDING)
        dao.insertStockMovement(
            StockMovement(
                businessId = source.businessId,
                productId = source.id,
                productName = source.name,
                movementType = StockMovement.TYPE_TRANSFER_OUT,
                previousQty = source.stockQuantity,
                addedQty = 0,
                deductedQty = qty,
                newQty = srcNewQty,
                unitCost = source.purchasePrice,
                referenceType = "BIZ_TRANSFER",
                referenceId = targetBusinessId,
                note = "Transfer to Biz #$targetBusinessId: $note",
                timestamp = now,
                createdAt = now,
                businessSyncId = resolveBizSyncId(source.businessId),
                productSyncId = source.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )

        val targetBizSync = resolveBizSyncId(targetBusinessId)
        val existingTarget = dao.findProductInBusinessBySkuOrName(targetBusinessId, source.skuCode, source.name)
        val targetProdId = if (existingTarget != null) {
            val dstNewQty = existingTarget.stockQuantity + qty
            dao.updateStock(existingTarget.id, dstNewQty, now, SyncStatus.PENDING)
            dao.insertStockMovement(
                StockMovement(
                    businessId = targetBusinessId,
                    productId = existingTarget.id,
                    productName = existingTarget.name,
                    movementType = StockMovement.TYPE_TRANSFER_IN,
                    previousQty = existingTarget.stockQuantity,
                    addedQty = qty,
                    deductedQty = 0,
                    newQty = dstNewQty,
                    unitCost = source.purchasePrice,
                    referenceType = "BIZ_TRANSFER",
                    referenceId = source.businessId,
                    note = "Transfer from Biz #${source.businessId}: $note",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = targetBizSync,
                    productSyncId = existingTarget.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
            existingTarget.id
        } else {
            val newProd = source.copy(
                id = 0,
                businessId = targetBusinessId,
                businessSyncId = targetBizSync,
                syncId = "prd_" + UUID.randomUUID().toString().replace("-", "").take(16),
                stockQuantity = qty,
                createdAt = now,
                updatedAt = now,
                revision = 1,
                syncStatus = SyncStatus.PENDING,
                createdByDeviceId = auth?.deviceId ?: source.createdByDeviceId,
                createdByDeviceName = auth?.deviceName ?: source.createdByDeviceName,
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
            val newId = dao.insertProduct(newProd)
            dao.insertStockMovement(
                StockMovement(
                    businessId = targetBusinessId,
                    productId = newId,
                    productName = newProd.name,
                    movementType = StockMovement.TYPE_TRANSFER_IN,
                    previousQty = 0,
                    addedQty = qty,
                    deductedQty = 0,
                    newQty = qty,
                    unitCost = source.purchasePrice,
                    referenceType = "BIZ_TRANSFER",
                    referenceId = source.businessId,
                    note = "Transfer from Biz #${source.businessId}: $note",
                    timestamp = now,
                    createdAt = now,
                    businessSyncId = targetBizSync,
                    productSyncId = newProd.syncId,
                    createdByDeviceId = auth?.deviceId ?: "",
                    createdByDeviceName = auth?.deviceName ?: "Main Admin",
                    createdByRole = actorRole,
                    createdByUserId = userId,
                    createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                    createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                    createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
                )
            )
            newId
        }
        recordAudit(
            businessId = source.businessId,
            action = "INTER_BUSINESS_TRANSFER",
            recordType = "PRODUCT",
            recordId = targetProdId,
            previousValue = "${source.name}: ${source.stockQuantity}",
            newValue = "Transferred $qty to Biz #$targetBusinessId",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
    }

    suspend fun insertExpenseWithCashBank(
        expense: BusinessExpense,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Long = runAtomic {
        val now = System.currentTimeMillis()
        val bSync = expense.businessSyncId.ifBlank { resolveBizSyncId(expense.businessId) }
        val expId = dao.insertExpense(
            expense.copy(
                syncId = expense.syncId.ifBlank { "exp_" + UUID.randomUUID().toString().replace("-", "").take(16) },
                businessSyncId = bSync,
                syncStatus = SyncStatus.PENDING,
                createdAt = if (expense.createdAt > 0L) expense.createdAt else now,
                updatedAt = now,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = expense.createdByUserName.ifBlank { DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole) },
                createdByGmail = expense.createdByGmail.ifBlank { DeleterAuditFormatter.resolveGmail(auth) },
                createdByDeviceModel = expense.createdByDeviceModel.ifBlank { DeleterAuditFormatter.resolveDeviceModel(auth) }
            )
        )
        val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(expense.businessId, auth, userId)
        val isBank = expense.paymentMethod.equals("Bank", ignoreCase = true)
        val target = if (isBank) bankAcc else cashAcc
        val newBal = MoneyMath.subtract(target.currentBalance, expense.amount)
        dao.updateCashBankAccount(target.copy(currentBalance = newBal, updatedAt = now, revision = target.revision + 1, syncStatus = SyncStatus.PENDING))
        dao.insertCashBankTransaction(
            CashBankTransaction(
                businessId = expense.businessId,
                accountId = target.id,
                accountName = target.accountName,
                txType = if (isBank) CashBankTransaction.TX_BANK_WITHDRAWAL else CashBankTransaction.TX_CASH_OUT,
                amount = expense.amount,
                balanceAfter = newBal,
                isInternalTransfer = false,
                referenceType = "EXPENSE",
                referenceId = expId,
                note = "Expense (${expense.category}): ${expense.note}",
                timestamp = expense.timestamp,
                createdAt = now,
                businessSyncId = bSync,
                accountSyncId = target.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
        recordAudit(expense.businessId, "ADD_EXPENSE", "EXPENSE", expId, "", "${expense.category}: Rs ${expense.amount}", auth, actorRole, userId)
        expId
    }

    suspend fun updateExpenseWithCashBank(
        updated: BusinessExpense,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) = runAtomic {
        val old = dao.getExpenseById(updated.id) ?: return@runAtomic
        val now = System.currentTimeMillis()
        val (cashAcc, bankAcc) = ensureDefaultCashBankAccounts(updated.businessId, auth, userId)

        // Reverse old account deduction & apply new deduction cleanly
        val oldAcc = if (old.paymentMethod.equals("Bank", ignoreCase = true)) bankAcc else cashAcc
        val restoredOldBal = MoneyMath.add(oldAcc.currentBalance, old.amount)
        dao.updateCashBankAccount(oldAcc.copy(currentBalance = restoredOldBal, updatedAt = now, revision = oldAcc.revision + 1, syncStatus = SyncStatus.PENDING))

        val freshAccounts = dao.getCashBankAccountsForBusinessSync(updated.businessId)
        val newAcc = if (updated.paymentMethod.equals("Bank", ignoreCase = true)) {
            freshAccounts.firstOrNull { it.accountType == CashBankAccount.TYPE_BANK }
                ?: freshAccounts.firstOrNull { it.accountType == CashBankAccount.TYPE_CASH }
                ?: cashAcc
        } else {
            freshAccounts.firstOrNull { it.accountType == CashBankAccount.TYPE_CASH } ?: cashAcc
        }
        val finalNewBal = MoneyMath.subtract(newAcc.currentBalance, updated.amount)
        dao.updateCashBankAccount(newAcc.copy(currentBalance = finalNewBal, updatedAt = now, revision = newAcc.revision + 1, syncStatus = SyncStatus.PENDING))

        dao.updateExpense(
            updated.copy(
                updatedAt = now,
                revision = old.revision + 1,
                syncStatus = SyncStatus.PENDING
            )
        )
        recordAudit(
            businessId = updated.businessId,
            action = "EDIT_EXPENSE",
            recordType = "EXPENSE",
            recordId = updated.id,
            previousValue = "${old.category}: Rs ${old.amount} (${old.paymentMethod})",
            newValue = "${updated.category}: Rs ${updated.amount} (${updated.paymentMethod})",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
    }

    suspend fun recordCashBankManualTx(
        businessId: Long,
        accountId: Long,
        isDeposit: Boolean,
        amount: Double,
        note: String,
        isDailyClosing: Boolean = false,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) = runAtomic {
        val acc = dao.getCashBankAccountById(accountId) ?: return@runAtomic
        val now = System.currentTimeMillis()
        val newBal = if (isDeposit) MoneyMath.add(acc.currentBalance, amount) else MoneyMath.subtract(acc.currentBalance, amount)
        val bSync = resolveBizSyncId(businessId)
        dao.updateCashBankAccount(acc.copy(currentBalance = newBal, updatedAt = now, revision = acc.revision + 1, syncStatus = SyncStatus.PENDING))
        val txType = when {
            isDailyClosing -> CashBankTransaction.TX_DAILY_CLOSING
            acc.accountType == CashBankAccount.TYPE_BANK && isDeposit -> CashBankTransaction.TX_BANK_DEPOSIT
            acc.accountType == CashBankAccount.TYPE_BANK && !isDeposit -> CashBankTransaction.TX_BANK_WITHDRAWAL
            isDeposit -> CashBankTransaction.TX_CASH_IN
            else -> CashBankTransaction.TX_CASH_OUT
        }
        dao.insertCashBankTransaction(
            CashBankTransaction(
                businessId = businessId,
                accountId = acc.id,
                accountName = acc.accountName,
                txType = txType,
                amount = MoneyMath.round2(amount),
                balanceAfter = newBal,
                isInternalTransfer = false,
                referenceType = if (isDailyClosing) "CLOSING" else "MANUAL",
                note = note,
                timestamp = now,
                createdAt = now,
                businessSyncId = bSync,
                accountSyncId = acc.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
        recordAudit(businessId, txType, "CASH_BANK", acc.id, "${acc.currentBalance}", "$newBal ($note)", auth, actorRole, userId)
    }

    suspend fun transferCashBetweenAccounts(
        businessId: Long,
        fromAccountId: Long,
        toAccountId: Long,
        amount: Double,
        note: String,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ) = runAtomic {
        if (fromAccountId == toAccountId || amount <= 0.0) throw IllegalArgumentException("Select valid source/target accounts and positive amount.")
        val from = dao.getCashBankAccountById(fromAccountId) ?: throw IllegalStateException("Source account missing")
        val to = dao.getCashBankAccountById(toAccountId) ?: throw IllegalStateException("Destination account missing")
        val now = System.currentTimeMillis()
        val bSync = resolveBizSyncId(businessId)

        val newFromBal = MoneyMath.subtract(from.currentBalance, amount)
        val newToBal = MoneyMath.add(to.currentBalance, amount)
        dao.updateCashBankAccount(from.copy(currentBalance = newFromBal, updatedAt = now, revision = from.revision + 1, syncStatus = SyncStatus.PENDING))
        dao.updateCashBankAccount(to.copy(currentBalance = newToBal, updatedAt = now, revision = to.revision + 1, syncStatus = SyncStatus.PENDING))

        dao.insertCashBankTransaction(
            CashBankTransaction(
                businessId = businessId,
                accountId = from.id,
                accountName = from.accountName,
                txType = CashBankTransaction.TX_INTERNAL_TRANSFER,
                amount = MoneyMath.round2(amount),
                balanceAfter = newFromBal,
                isInternalTransfer = true,
                counterAccountId = to.id,
                referenceType = "TRANSFER_OUT",
                note = "Transfer to ${to.accountName}: $note",
                timestamp = now,
                createdAt = now,
                businessSyncId = bSync,
                accountSyncId = from.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
        dao.insertCashBankTransaction(
            CashBankTransaction(
                businessId = businessId,
                accountId = to.id,
                accountName = to.accountName,
                txType = CashBankTransaction.TX_INTERNAL_TRANSFER,
                amount = MoneyMath.round2(amount),
                balanceAfter = newToBal,
                isInternalTransfer = true,
                counterAccountId = from.id,
                referenceType = "TRANSFER_IN",
                note = "Transfer from ${from.accountName}: $note",
                timestamp = now,
                createdAt = now,
                businessSyncId = bSync,
                accountSyncId = to.syncId,
                createdByDeviceId = auth?.deviceId ?: "",
                createdByDeviceName = auth?.deviceName ?: "Main Admin",
                createdByRole = actorRole,
                createdByUserId = userId,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, actorRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
        )
        recordAudit(businessId, "INTERNAL_TRANSFER", "CASH_BANK", from.id, "${from.accountName} -> ${to.accountName}", "Rs $amount ($note)", auth, actorRole, userId)
    }

    suspend fun updateKhataTransactionErp(
        txId: Long,
        isCreditGiven: Boolean,
        amount: Double,
        note: String,
        timestamp: Long,
        attachmentUri: String? = null,
        voiceNoteUri: String? = null,
        auth: DeviceAuthInfo? = null,
        actorRole: String = ErpConfig.ROLE_OWNER,
        userId: String = ""
    ): Boolean = runAtomic {
        val old = dao.getKhataTransactionById(txId) ?: return@runAtomic false
        if (old.isDeleted) return@runAtomic false
        val party = dao.getPartyById(old.partyId) ?: return@runAtomic false
        val now = System.currentTimeMillis()

        val activeTxs = dao.getTransactionsForPartySync(party.id)
        val currentTxNet = activeTxs.sumOf {
            if (it.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) it.amount else -it.amount
        }
        val baseOpening = MoneyMath.subtract(party.currentBalance, currentTxNet)

        val newType = if (isCreditGiven) KhataTransaction.TYPE_GAVE_CREDIT else KhataTransaction.TYPE_RECEIVED_PAYMENT
        val cleanAmount = MoneyMath.round2(amount.coerceAtLeast(0.0))
        val updatedEntry = old.copy(
            transactionType = newType,
            amount = cleanAmount,
            note = note.trim(),
            timestamp = timestamp,
            attachmentUri = attachmentUri ?: old.attachmentUri,
            voiceNoteUri = voiceNoteUri ?: old.voiceNoteUri,
            updatedAt = now,
            revision = old.revision + 1,
            syncStatus = SyncStatus.PENDING,
            lastSyncError = "",
            retryCount = 0
        )

        val sorted = activeTxs.map { if (it.id == txId) updatedEntry else it }
            .sortedWith(compareBy<KhataTransaction>({ it.timestamp }, { it.id }))

        var running = baseOpening
        for (item in sorted) {
            running = if (item.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                MoneyMath.add(running, item.amount)
            } else {
                MoneyMath.subtract(running, item.amount)
            }
            if (item.id == txId) {
                dao.updateKhataTransaction(item.copy(balanceAfter = running))
            } else if (kotlin.math.abs(item.balanceAfter - running) > 0.009) {
                dao.updateKhataTransaction(
                    item.copy(
                        balanceAfter = running,
                        updatedAt = now,
                        revision = item.revision + 1,
                        syncStatus = SyncStatus.PENDING
                    )
                )
            }
        }

        val latestTs = maxOf(party.lastTransactionDate, sorted.maxOfOrNull { it.timestamp } ?: timestamp)
        dao.updateParty(
            party.copy(
                currentBalance = running,
                lastTransactionDate = latestTs,
                updatedAt = now,
                revision = party.revision + 1,
                syncStatus = SyncStatus.PENDING,
                lastSyncError = "",
                retryCount = 0
            )
        )

        recordAudit(
            businessId = party.businessId,
            action = "EDIT_KHATA_TX",
            recordType = "KHATA",
            recordId = txId,
            previousValue = "${old.partyName}: ${old.transactionType} Rs ${old.amount} (${old.note})",
            newValue = "${old.partyName}: $newType Rs $cleanAmount (${note.trim()})",
            auth = auth,
            actorRole = actorRole,
            userId = userId
        )
        true
    }
}
