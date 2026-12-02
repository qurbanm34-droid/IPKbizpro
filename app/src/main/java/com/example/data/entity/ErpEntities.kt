package com.example.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(tableName = "purchases")
data class PurchaseInvoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val invoiceNumber: String,
    val supplierId: Long? = null,
    val supplierName: String = "Cash Supplier",
    val subtotal: Double = 0.0,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double = 0.0,
    val paymentStatus: String = STATUS_PAID_CASH,
    val paidAmount: Double = 0.0,
    val dueAmount: Double = 0.0,
    val paymentMethod: String = "Cash",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val idempotencyKey: String = "",
    val syncId: String = "pur_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val supplierSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0,
    val isDeleted: Boolean = false,
    val deletedByDeviceId: String = "",
    val deletedByDeviceName: String = "",
    val deletedByRole: String = "",
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val deletedAt: Long = 0L,
    val attachmentUri: String = ""
) {
    companion object {
        const val STATUS_PAID_CASH = "Cash"
        const val STATUS_PAID_BANK = "Bank"
        const val STATUS_CREDIT = "Credit"
        const val STATUS_PARTIAL = "Partial"
    }
}

@Entity(tableName = "purchase_items")
data class PurchaseInvoiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val purchaseId: Long,
    val productId: Long?,
    val productName: String,
    val quantity: Int,
    val remainingQtyForFifo: Int = quantity,
    val purchasePrice: Double,
    val totalPrice: Double,
    val purchaseSyncId: String = "",
    val businessId: Long = 1,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(tableName = "sale_returns")
data class SaleReturn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val returnNumber: String,
    val originalSaleId: Long,
    val originalInvoiceNumber: String,
    val customerId: Long? = null,
    val customerName: String = "Walk-in Customer",
    val refundAmount: Double = 0.0,
    val refundMode: String = "Cash",
    val reason: String = "",
    val itemsSummaryJson: String = "[]",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "srt_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val originalSaleSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0,
    val isDeleted: Boolean = false,
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = ""
)

@Entity(tableName = "purchase_returns")
data class PurchaseReturn(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val returnNumber: String,
    val originalPurchaseId: Long,
    val originalInvoiceNumber: String,
    val supplierId: Long? = null,
    val supplierName: String = "Supplier",
    val refundAmount: Double = 0.0,
    val refundMode: String = "Cash",
    val reason: String = "",
    val itemsSummaryJson: String = "[]",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "prt_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val originalPurchaseSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0,
    val isDeleted: Boolean = false,
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = ""
)

@Entity(tableName = "stock_movements")
data class StockMovement(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val productId: Long,
    val productName: String,
    val movementType: String,
    val previousQty: Int,
    val addedQty: Int = 0,
    val deductedQty: Int = 0,
    val newQty: Int,
    val unitCost: Double = 0.0,
    val referenceType: String = "",
    val referenceId: Long = 0L,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "smv_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val productSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0
) {
    companion object {
        const val TYPE_OPENING = "OPENING"
        const val TYPE_PURCHASE_IN = "PURCHASE_IN"
        const val TYPE_SALE_OUT = "SALE_OUT"
        const val TYPE_SALE_RETURN_IN = "SALE_RETURN_IN"
        const val TYPE_PURCHASE_RETURN_OUT = "PURCHASE_RETURN_OUT"
        const val TYPE_ADJUSTMENT_IN = "ADJUSTMENT_IN"
        const val TYPE_ADJUSTMENT_OUT = "ADJUSTMENT_OUT"
        const val TYPE_DAMAGED = "DAMAGED"
        const val TYPE_EXPIRED = "EXPIRED"
        const val TYPE_TRANSFER_IN = "TRANSFER_IN"
        const val TYPE_TRANSFER_OUT = "TRANSFER_OUT"
    }
}

@Entity(tableName = "cash_bank_accounts")
data class CashBankAccount(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val accountName: String,
    val accountType: String = TYPE_CASH,
    val bankName: String = "",
    val accountNumber: String = "",
    val openingBalance: Double = 0.0,
    val currentBalance: Double = 0.0,
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "cba_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0,
    val isDeleted: Boolean = false,
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = ""
) {
    companion object {
        const val TYPE_CASH = "CASH"
        const val TYPE_BANK = "BANK"
    }
}

@Entity(tableName = "cash_bank_transactions")
data class CashBankTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val accountId: Long,
    val accountName: String,
    val txType: String,
    val amount: Double,
    val balanceAfter: Double,
    val isInternalTransfer: Boolean = false,
    val counterAccountId: Long? = null,
    val referenceType: String = "",
    val referenceId: Long = 0L,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "cbt_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val accountSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Owner",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0,
    val isDeleted: Boolean = false,
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = ""
) {
    companion object {
        const val TX_CASH_IN = "CASH_IN"
        const val TX_CASH_OUT = "CASH_OUT"
        const val TX_BANK_DEPOSIT = "BANK_DEPOSIT"
        const val TX_BANK_WITHDRAWAL = "BANK_WITHDRAWAL"
        const val TX_INTERNAL_TRANSFER = "INTERNAL_TRANSFER"
        const val TX_DAILY_CLOSING = "DAILY_CLOSING"
    }
}

@Entity(tableName = "audit_logs")
data class AuditLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val actorName: String = "Owner",
    val actorRole: String = "Owner",
    val deviceId: String = "",
    val action: String,
    val recordType: String,
    val recordId: Long = 0L,
    val previousValue: String = "",
    val newValue: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val syncId: String = "aud_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val lastSyncError: String = "",
    val retryCount: Int = 0
)

@Entity(tableName = "staff_roles")
data class StaffRoleProfile(
    @PrimaryKey val roleName: String,
    val canSell: Boolean = true,
    val canPurchase: Boolean = true,
    val canEditStock: Boolean = true,
    val canAdjustKhata: Boolean = true,
    val canEditExpense: Boolean = true,
    val canViewProfitReports: Boolean = true,
    val canManageSettings: Boolean = false,
    val canRecoverDeleted: Boolean = false,
    val canTransferBusinessStock: Boolean = false
)
