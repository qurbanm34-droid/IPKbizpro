package com.example.data.cloud

import com.example.data.entity.AuditLog
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.data.entity.DiaryEntry
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.data.entity.PurchaseReturn
import com.example.data.entity.SaleReturn
import com.example.data.entity.StockMovement
import com.example.data.entity.SyncStatus
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import org.json.JSONArray
import org.json.JSONObject

object CloudErpMappers {
    private val estBehavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun purchaseToMap(
        pur: PurchaseInvoice,
        items: List<PurchaseInvoiceItem>,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val arr = JSONArray()
        items.forEach {
            arr.put(
                JSONObject().apply {
                    put("productName", it.productName)
                    put("quantity", it.quantity)
                    put("remainingQtyForFifo", it.remainingQtyForFifo)
                    put("purchasePrice", it.purchasePrice)
                    put("totalPrice", it.totalPrice)
                }
            )
        }
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(pur.syncId, "pur"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(pur.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "invoiceNumber" to truncateUtf8(pur.invoiceNumber.trim().ifBlank { "PUR-1" }, 80),
            "supplierSyncId" to pur.supplierSyncId.trim().take(128),
            "supplierName" to truncateUtf8(pur.supplierName.trim(), 150),
            "subtotal" to safeFinite(pur.subtotal),
            "discountAmount" to safeFinite(pur.discountAmount),
            "taxAmount" to safeFinite(pur.taxAmount),
            "grandTotal" to safeNonNeg(pur.grandTotal),
            "paymentStatus" to truncateUtf8(pur.paymentStatus.trim(), 60),
            "paidAmount" to safeFinite(pur.paidAmount),
            "dueAmount" to safeFinite(pur.dueAmount),
            "paymentMethod" to truncateUtf8(pur.paymentMethod.trim(), 40),
            "timestampMillis" to pur.timestamp,
            "note" to truncateUtf8(pur.note.trim(), 500),
            "itemsSummaryJson" to truncateUtf8(arr.toString(), 49000),
            "revision" to pur.revision,
            "createdByDeviceId" to pur.createdByDeviceId.take(128),
            "createdByDeviceName" to pur.createdByDeviceName.take(120),
            "createdByRole" to pur.createdByRole.take(80),
            "createdByUserId" to pur.createdByUserId.take(128),
            "createdByUserName" to pur.createdByUserName.trim().take(120),
            "createdByGmail" to pur.createdByGmail.trim().take(200),
            "createdByDeviceModel" to pur.createdByDeviceModel.trim().take(120),
            "deleted" to pur.isDeleted,
            "deletedByDeviceId" to pur.deletedByDeviceId.take(128),
            "deletedByDeviceName" to pur.deletedByDeviceName.take(120),
            "deletedByRole" to pur.deletedByRole.take(80),
            "deletedByUserName" to pur.deletedByUserName.trim().take(120),
            "deletedByGmail" to pur.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to pur.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to pur.deletedAt,
            "clientUpdatedAtMillis" to pur.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToPurchaseAndItems(doc: DocumentSnapshot): Pair<PurchaseInvoice, List<PurchaseInvoiceItem>>? {
        val syncId = doc.getString("syncId") ?: return null
        val pur = PurchaseInvoice(
            id = 0,
            businessId = 1L,
            invoiceNumber = doc.getString("invoiceNumber") ?: "PUR",
            supplierId = null,
            supplierName = doc.getString("supplierName") ?: "Cash Supplier",
            subtotal = doc.getDouble("subtotal") ?: 0.0,
            discountAmount = doc.getDouble("discountAmount") ?: 0.0,
            taxAmount = doc.getDouble("taxAmount") ?: 0.0,
            grandTotal = doc.getDouble("grandTotal") ?: 0.0,
            paymentStatus = doc.getString("paymentStatus") ?: PurchaseInvoice.STATUS_PAID_CASH,
            paidAmount = doc.getDouble("paidAmount") ?: 0.0,
            dueAmount = doc.getDouble("dueAmount") ?: 0.0,
            paymentMethod = doc.getString("paymentMethod") ?: "Cash",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            note = doc.getString("note") ?: "",
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            supplierSyncId = doc.getString("supplierSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Owner",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByDeviceId = doc.getString("deletedByDeviceId") ?: "",
            deletedByDeviceName = doc.getString("deletedByDeviceName") ?: "",
            deletedByRole = doc.getString("deletedByRole") ?: "",
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: "",
            deletedAt = doc.getLong("deletedAtMillis") ?: 0L
        )
        val items = mutableListOf<PurchaseInvoiceItem>()
        try {
            val arr = JSONArray(doc.getString("itemsSummaryJson") ?: "[]")
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val q = obj.optInt("quantity", 1)
                items.add(
                    PurchaseInvoiceItem(
                        purchaseId = 0,
                        productId = null,
                        productName = obj.optString("productName", "Item"),
                        quantity = q,
                        remainingQtyForFifo = obj.optInt("remainingQtyForFifo", q),
                        purchasePrice = obj.optDouble("purchasePrice", 0.0),
                        totalPrice = obj.optDouble("totalPrice", 0.0),
                        purchaseSyncId = syncId,
                        timestamp = pur.timestamp
                    )
                )
            }
        } catch (_: Exception) {
        }
        return pur to items
    }

    fun saleReturnToMap(
        ret: SaleReturn,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(ret.syncId, "srt"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(ret.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "returnNumber" to truncateUtf8(ret.returnNumber.trim().ifBlank { "SRT-1" }, 80),
            "originalInvoiceNumber" to truncateUtf8(ret.originalInvoiceNumber.trim(), 80),
            "originalSaleSyncId" to ret.originalSaleSyncId.trim().take(128),
            "customerName" to truncateUtf8(ret.customerName.trim(), 150),
            "refundAmount" to safeNonNeg(ret.refundAmount),
            "refundMode" to truncateUtf8(ret.refundMode.trim(), 60),
            "reason" to truncateUtf8(ret.reason.trim(), 300),
            "itemsSummaryJson" to truncateUtf8(ret.itemsSummaryJson, 49000),
            "timestampMillis" to ret.timestamp,
            "revision" to ret.revision,
            "createdByDeviceId" to ret.createdByDeviceId.take(128),
            "createdByDeviceName" to ret.createdByDeviceName.take(120),
            "createdByRole" to ret.createdByRole.take(80),
            "createdByUserId" to ret.createdByUserId.take(128),
            "createdByUserName" to ret.createdByUserName.trim().take(120),
            "createdByGmail" to ret.createdByGmail.trim().take(200),
            "createdByDeviceModel" to ret.createdByDeviceModel.trim().take(120),
            "deleted" to ret.isDeleted,
            "deletedByUserName" to ret.deletedByUserName.trim().take(120),
            "deletedByGmail" to ret.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to ret.deletedByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to ret.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToSaleReturn(doc: DocumentSnapshot): SaleReturn? {
        val syncId = doc.getString("syncId") ?: return null
        return SaleReturn(
            id = 0,
            businessId = 1L,
            returnNumber = doc.getString("returnNumber") ?: "SRT",
            originalSaleId = 0L,
            originalInvoiceNumber = doc.getString("originalInvoiceNumber") ?: "",
            customerId = null,
            customerName = doc.getString("customerName") ?: "Walk-in Customer",
            refundAmount = doc.getDouble("refundAmount") ?: 0.0,
            refundMode = doc.getString("refundMode") ?: "Cash",
            reason = doc.getString("reason") ?: "",
            itemsSummaryJson = doc.getString("itemsSummaryJson") ?: "[]",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            originalSaleSyncId = doc.getString("originalSaleSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Owner",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: ""
        )
    }

    fun purchaseReturnToMap(
        ret: PurchaseReturn,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(ret.syncId, "prt"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(ret.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "returnNumber" to truncateUtf8(ret.returnNumber.trim().ifBlank { "PRT-1" }, 80),
            "originalInvoiceNumber" to truncateUtf8(ret.originalInvoiceNumber.trim(), 80),
            "originalPurchaseSyncId" to ret.originalPurchaseSyncId.trim().take(128),
            "supplierName" to truncateUtf8(ret.supplierName.trim(), 150),
            "refundAmount" to safeNonNeg(ret.refundAmount),
            "refundMode" to truncateUtf8(ret.refundMode.trim(), 60),
            "reason" to truncateUtf8(ret.reason.trim(), 300),
            "itemsSummaryJson" to truncateUtf8(ret.itemsSummaryJson, 49000),
            "timestampMillis" to ret.timestamp,
            "revision" to ret.revision,
            "createdByDeviceId" to ret.createdByDeviceId.take(128),
            "createdByDeviceName" to ret.createdByDeviceName.take(120),
            "createdByRole" to ret.createdByRole.take(80),
            "createdByUserId" to ret.createdByUserId.take(128),
            "createdByUserName" to ret.createdByUserName.trim().take(120),
            "createdByGmail" to ret.createdByGmail.trim().take(200),
            "createdByDeviceModel" to ret.createdByDeviceModel.trim().take(120),
            "deleted" to ret.isDeleted,
            "deletedByUserName" to ret.deletedByUserName.trim().take(120),
            "deletedByGmail" to ret.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to ret.deletedByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to ret.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToPurchaseReturn(doc: DocumentSnapshot): PurchaseReturn? {
        val syncId = doc.getString("syncId") ?: return null
        return PurchaseReturn(
            id = 0,
            businessId = 1L,
            returnNumber = doc.getString("returnNumber") ?: "PRT",
            originalPurchaseId = 0L,
            originalInvoiceNumber = doc.getString("originalInvoiceNumber") ?: "",
            supplierId = null,
            supplierName = doc.getString("supplierName") ?: "Supplier",
            refundAmount = doc.getDouble("refundAmount") ?: 0.0,
            refundMode = doc.getString("refundMode") ?: "Cash",
            reason = doc.getString("reason") ?: "",
            itemsSummaryJson = doc.getString("itemsSummaryJson") ?: "[]",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            originalPurchaseSyncId = doc.getString("originalPurchaseSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Owner",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: ""
        )
    }

    fun stockMovementToMap(
        mv: StockMovement,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(mv.syncId, "smv"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(mv.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "productSyncId" to sanitizeFirestoreId(mv.productSyncId.ifBlank { "prd_${mv.productId}" }, "prd"),
            "productName" to truncateUtf8(mv.productName.trim().ifBlank { "Item" }, 200),
            "movementType" to truncateUtf8(mv.movementType.trim().ifBlank { StockMovement.TYPE_ADJUSTMENT_IN }, 40),
            "previousQty" to mv.previousQty,
            "addedQty" to mv.addedQty,
            "deductedQty" to mv.deductedQty,
            "newQty" to mv.newQty,
            "unitCost" to safeFinite(mv.unitCost),
            "referenceType" to truncateUtf8(mv.referenceType.trim(), 60),
            "note" to truncateUtf8(mv.note.trim(), 400),
            "timestampMillis" to mv.timestamp,
            "revision" to mv.revision,
            "createdByDeviceId" to mv.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to mv.createdByDeviceName.trim().take(120),
            "createdByRole" to mv.createdByRole.trim().take(80),
            "createdByUserId" to mv.createdByUserId.trim().take(128),
            "createdByUserName" to mv.createdByUserName.trim().take(120),
            "createdByGmail" to mv.createdByGmail.trim().take(200),
            "createdByDeviceModel" to mv.createdByDeviceModel.trim().take(120),
            "deleted" to false,
            "deletedByUserName" to mv.deletedByUserName.trim().take(120),
            "deletedByGmail" to mv.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to mv.deletedByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to mv.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToStockMovement(doc: DocumentSnapshot): StockMovement? {
        val syncId = doc.getString("syncId") ?: return null
        return StockMovement(
            id = 0,
            businessId = 1L,
            productId = 0L,
            productName = doc.getString("productName") ?: "",
            movementType = doc.getString("movementType") ?: StockMovement.TYPE_ADJUSTMENT_IN,
            previousQty = (doc.getLong("previousQty") ?: 0L).toInt(),
            addedQty = (doc.getLong("addedQty") ?: 0L).toInt(),
            deductedQty = (doc.getLong("deductedQty") ?: 0L).toInt(),
            newQty = (doc.getLong("newQty") ?: 0L).toInt(),
            unitCost = doc.getDouble("unitCost") ?: 0.0,
            referenceType = doc.getString("referenceType") ?: "",
            note = doc.getString("note") ?: "",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            productSyncId = doc.getString("productSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Owner",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: ""
        )
    }

    fun cashBankAccountToMap(
        acc: CashBankAccount,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(acc.syncId, "cba"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(acc.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "accountName" to acc.accountName.trim().ifBlank { "Account" }.take(150),
            "accountType" to if (acc.accountType.equals(CashBankAccount.TYPE_BANK, ignoreCase = true)) CashBankAccount.TYPE_BANK else CashBankAccount.TYPE_CASH,
            "bankName" to acc.bankName.trim().take(120),
            "accountNumber" to acc.accountNumber.trim().take(80),
            "openingBalance" to safeFinite(acc.openingBalance),
            "currentBalance" to safeFinite(acc.currentBalance),
            "isDefaultAccount" to acc.isDefault,
            "revision" to acc.revision,
            "createdByDeviceId" to acc.createdByDeviceId.trim().take(128),
            "createdByUserId" to acc.createdByUserId.trim().take(128),
            "createdByUserName" to acc.createdByUserName.trim().take(120),
            "createdByGmail" to acc.createdByGmail.trim().take(200),
            "createdByDeviceModel" to acc.createdByDeviceModel.trim().take(120),
            "deleted" to acc.isDeleted,
            "deletedByUserName" to acc.deletedByUserName.trim().take(120),
            "deletedByGmail" to acc.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to acc.deletedByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to acc.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToCashBankAccount(doc: DocumentSnapshot): CashBankAccount? {
        val syncId = doc.getString("syncId") ?: return null
        return CashBankAccount(
            id = 0,
            businessId = 1L,
            accountName = doc.getString("accountName") ?: "Account",
            accountType = doc.getString("accountType") ?: CashBankAccount.TYPE_CASH,
            bankName = doc.getString("bankName") ?: "",
            accountNumber = doc.getString("accountNumber") ?: "",
            openingBalance = doc.getDouble("openingBalance") ?: 0.0,
            currentBalance = doc.getDouble("currentBalance") ?: 0.0,
            isDefault = doc.getBoolean("isDefaultAccount") ?: false,
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: ""
        )
    }

    fun cashBankTxToMap(
        tx: CashBankTransaction,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(tx.syncId, "cbt"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(tx.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "accountSyncId" to sanitizeFirestoreId(tx.accountSyncId.ifBlank { "cba_${tx.accountId}" }, "cba"),
            "accountName" to truncateUtf8(tx.accountName.trim(), 150),
            "txType" to truncateUtf8(tx.txType.trim().ifBlank { CashBankTransaction.TX_CASH_IN }, 40),
            "amount" to safeNonNeg(tx.amount),
            "balanceAfter" to safeFinite(tx.balanceAfter),
            "internalTransfer" to tx.isInternalTransfer,
            "referenceType" to truncateUtf8(tx.referenceType.trim(), 60),
            "note" to truncateUtf8(tx.note.trim(), 400),
            "timestampMillis" to tx.timestamp,
            "revision" to tx.revision,
            "createdByDeviceId" to tx.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to tx.createdByDeviceName.trim().take(120),
            "createdByRole" to tx.createdByRole.trim().take(80),
            "createdByUserId" to tx.createdByUserId.trim().take(128),
            "createdByUserName" to tx.createdByUserName.trim().take(120),
            "createdByGmail" to tx.createdByGmail.trim().take(200),
            "createdByDeviceModel" to tx.createdByDeviceModel.trim().take(120),
            "deleted" to tx.isDeleted,
            "deletedByUserName" to tx.deletedByUserName.trim().take(120),
            "deletedByGmail" to tx.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to tx.deletedByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to tx.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToCashBankTx(doc: DocumentSnapshot): CashBankTransaction? {
        val syncId = doc.getString("syncId") ?: return null
        return CashBankTransaction(
            id = 0,
            businessId = 1L,
            accountId = 0L,
            accountName = doc.getString("accountName") ?: "",
            txType = doc.getString("txType") ?: CashBankTransaction.TX_CASH_IN,
            amount = doc.getDouble("amount") ?: 0.0,
            balanceAfter = doc.getDouble("balanceAfter") ?: 0.0,
            isInternalTransfer = doc.getBoolean("internalTransfer") ?: false,
            referenceType = doc.getString("referenceType") ?: "",
            note = doc.getString("note") ?: "",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            accountSyncId = doc.getString("accountSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Owner",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: ""
        )
    }

    fun auditLogToMap(
        log: AuditLog,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(log.syncId, "aud"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(log.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "actorName" to truncateUtf8(log.actorName.trim(), 120),
            "actorRole" to truncateUtf8(log.actorRole.trim(), 60),
            "deviceId" to log.deviceId.trim().take(128),
            "action" to truncateUtf8(log.action.trim().ifBlank { "ACTION" }, 80),
            "recordType" to truncateUtf8(log.recordType.trim().ifBlank { "RECORD" }, 60),
            "previousValue" to truncateUtf8(log.previousValue.trim(), 400),
            "newValue" to truncateUtf8(log.newValue.trim(), 400),
            "timestampMillis" to log.timestamp,
            "revision" to 1,
            "createdByUserId" to log.createdByUserId.trim().take(128),
            "createdByUserName" to log.createdByUserName.trim().take(120),
            "createdByGmail" to log.createdByGmail.trim().take(200),
            "createdByDeviceModel" to log.createdByDeviceModel.trim().take(120),
            "deleted" to false,
            "clientUpdatedAtMillis" to log.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToAuditLog(doc: DocumentSnapshot): AuditLog? {
        val syncId = doc.getString("syncId") ?: return null
        return AuditLog(
            id = 0,
            businessId = 1L,
            actorName = doc.getString("actorName") ?: "Owner",
            actorRole = doc.getString("actorRole") ?: "Owner",
            deviceId = doc.getString("deviceId") ?: "",
            action = doc.getString("action") ?: "",
            recordType = doc.getString("recordType") ?: "",
            previousValue = doc.getString("previousValue") ?: "",
            newValue = doc.getString("newValue") ?: "",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: ""
        )
    }

    fun diaryEntryToMap(
        entry: DiaryEntry,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(entry.syncId, "dry"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(entry.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "title" to truncateUtf8(entry.title.trim().ifBlank { "Note" }, 150),
            "content" to truncateUtf8(entry.content.trim(), 2000),
            "category" to truncateUtf8(entry.category.trim().ifBlank { DiaryEntry.CATEGORY_NOTE }, 50),
            "partyName" to truncateUtf8(entry.partyName.trim(), 150),
            "amount" to safeNonNeg(entry.amount),
            "entryTimestamp" to entry.entryTimestamp,
            "reminderEnabled" to entry.isReminderEnabled,
            "completed" to entry.isCompleted,
            "priority" to entry.priority.trim().ifBlank { DiaryEntry.PRIORITY_NORMAL }.take(20),
            "deleted" to entry.isDeleted,
            "deletedByDeviceId" to entry.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to entry.deletedByDeviceName.trim().take(120),
            "deletedByRole" to entry.deletedByRole.trim().take(80),
            "deletedByUserName" to entry.deletedByUserName.trim().take(120),
            "deletedByGmail" to entry.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to entry.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to entry.deletedAt,
            "revision" to entry.revision,
            "createdByDeviceId" to entry.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to entry.createdByDeviceName.trim().take(120),
            "createdByRole" to entry.createdByRole.trim().take(80),
            "createdByUserId" to entry.createdByUserId.trim().take(128),
            "createdByUserName" to entry.createdByUserName.trim().take(120),
            "createdByGmail" to entry.createdByGmail.trim().take(200),
            "createdByDeviceModel" to entry.createdByDeviceModel.trim().take(120),
            "clientUpdatedAtMillis" to entry.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (entry.reminderTimestamp != null) {
            m["reminderTimestamp"] = entry.reminderTimestamp
        }
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToDiaryEntry(doc: DocumentSnapshot): DiaryEntry? {
        val syncId = doc.getString("syncId") ?: return null
        return DiaryEntry(
            id = 0,
            businessId = 1L,
            title = doc.getString("title") ?: "Note",
            content = doc.getString("content") ?: "",
            category = doc.getString("category") ?: DiaryEntry.CATEGORY_NOTE,
            partyId = null,
            partyName = doc.getString("partyName") ?: "",
            amount = doc.getDouble("amount") ?: 0.0,
            entryTimestamp = doc.getLong("entryTimestamp") ?: System.currentTimeMillis(),
            reminderTimestamp = doc.getLong("reminderTimestamp"),
            isReminderEnabled = doc.getBoolean("reminderEnabled") ?: false,
            isCompleted = doc.getBoolean("completed") ?: false,
            priority = doc.getString("priority") ?: DiaryEntry.PRIORITY_NORMAL,
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Main Admin",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            isDeleted = doc.getBoolean("deleted") ?: false,
            deletedByDeviceId = doc.getString("deletedByDeviceId") ?: "",
            deletedByDeviceName = doc.getString("deletedByDeviceName") ?: "",
            deletedByRole = doc.getString("deletedByRole") ?: "",
            deletedByUserName = doc.getString("deletedByUserName") ?: "",
            deletedByGmail = doc.getString("deletedByGmail") ?: "",
            deletedByDeviceModel = doc.getString("deletedByDeviceModel") ?: "",
            deletedAt = doc.getLong("deletedAtMillis") ?: 0L
        )
    }
}
