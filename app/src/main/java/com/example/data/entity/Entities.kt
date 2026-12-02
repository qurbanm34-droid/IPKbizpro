package com.example.data.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.util.UUID

object SyncStatus {
    const val PENDING = "PENDING"
    const val SYNCED = "SYNCED"
    const val FAILED = "FAILED"
    const val CONFLICT = "CONFLICT"
}

@Entity(tableName = "businesses")
data class BusinessProfile(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ownerName: String = "Israr",
    val phone: String = "+92 300 1234567",
    val address: String = "Main Bazar, Shop #12, Commercial Market",
    val businessType: String = "General Store", // Grocery, Cloth House, Mobile Care, Pharmacy, Hardware, Auto Parts, etc.
    val currencySymbol: String = "Rs",
    val isTaxEnabled: Boolean = false,
    val taxRatePercent: Double = 5.0,
    val invoiceFooter: String = "Thank you for shopping with us! No refund without bill.",
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "biz_" + UUID.randomUUID().toString().replace("-", "").take(16),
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
    val deletedByDeviceId: String = "",
    val deletedByDeviceName: String = "",
    val deletedByRole: String = "",
    val deletedByUserName: String = "",
    val deletedByGmail: String = "",
    val deletedByDeviceModel: String = "",
    val deletedAt: Long = 0L,
    val openingDate: Long = 0L,
    val logoUri: String = "",
    val isArchived: Boolean = false
) {
    val category: String get() = businessType
}

@Entity(tableName = "business_settings")
data class BusinessSettings(
    @PrimaryKey val id: Int = 1,
    val shopName: String = "IPKbizpro",
    val ownerName: String = "Israr",
    val phone: String = "+92 300 1234567",
    val address: String = "Main Bazar, Shop #12, Commercial Market",
    val currencySymbol: String = "Rs",
    val isTaxEnabled: Boolean = false,
    val taxRatePercent: Double = 5.0,
    val invoiceFooter: String = "Thank you for shopping with us! No refund without bill."
)

@Entity(tableName = "items")
data class ProductItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val name: String,
    val category: String = "General",
    val barcode: String = "",
    val purchasePrice: Double, // Kharid qeemat
    val salePrice: Double,     // Farokht qeemat
    val stockQuantity: Int,    // Current count
    val lowStockAlert: Int = 5,
    val unit: String = "pcs",  // pcs, kg, ltr, pack, box
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val syncId: String = "prd_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Main Admin",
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
    val skuCode: String = "",
    val supplierName: String = "",
    val supplierId: Long? = null,
    val description: String = "",
    val isArchived: Boolean = false,
    val stockListName: String = "Main Stock"
) {
    val profitPerUnit: Double
        get() = salePrice - purchasePrice

    val profitPercentage: Double
        get() = if (purchasePrice > 0) ((salePrice - purchasePrice) / purchasePrice) * 100.0 else 0.0

    val isLowStock: Boolean
        get() = stockQuantity <= lowStockAlert
}

@Entity(tableName = "customers")
data class CustomerParty(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val name: String,
    val phone: String = "",
    val address: String = "",
    val partyType: String = PARTY_TYPE_CUSTOMER, // CUSTOMER or SUPPLIER
    val currentBalance: Double = 0.0, // For Customer: >0 means Lena Hai (they owe us). For Supplier: >0 means Dena Hai (we owe them).
    val lastTransactionDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "pty_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Main Admin",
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
    val creditLimit: Double = 0.0
) {
    companion object {
        const val PARTY_TYPE_CUSTOMER = "CUSTOMER"
        const val PARTY_TYPE_SUPPLIER = "SUPPLIER"
    }
}

@Entity(tableName = "sales")
data class SaleInvoice(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val invoiceNumber: String,
    val customerId: Long? = null,
    val customerName: String = "Walk-in Customer",
    val subtotal: Double,
    val discountAmount: Double = 0.0,
    val taxAmount: Double = 0.0,
    val grandTotal: Double,
    val paymentStatus: String = STATUS_PAID_CASH, // PAID_CASH, PAID_ONLINE, UDHARI_CREDIT, PARTIAL
    val paidAmount: Double,
    val dueAmount: Double = 0.0,
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val note: String = "",
    val syncId: String = "sal_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val customerSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Main Admin",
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
    val idempotencyKey: String = "",
    val cogsMethod: String = "WEIGHTED_AVG",
    val attachmentUri: String = ""
) {
    companion object {
        const val STATUS_PAID_CASH = "Cash"
        const val STATUS_PAID_ONLINE = "Online / Bank"
        const val STATUS_UDHARI_CREDIT = "Udhari (Credit)"
        const val STATUS_PARTIAL = "Partial Payment"
    }
}

@Entity(tableName = "sale_items")
data class SaleInvoiceItem(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val saleId: Long,
    val productId: Long?,
    val productName: String,
    val quantity: Int,
    val purchasePrice: Double, // Stored to compute exact historical profit
    val salePrice: Double,
    val totalPrice: Double,
    val saleSyncId: String = ""
) {
    val profit: Double
        get() = (salePrice - purchasePrice) * quantity
}

@Entity(tableName = "khata_transactions")
data class KhataTransaction(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val partyId: Long,
    val partyName: String,
    val partyType: String, // CUSTOMER or SUPPLIER
    val transactionType: String, // GAVE_CREDIT ("Maine Diye / Maal Diya"), RECEIVED_PAYMENT ("Mujhe Mile / Vasooli")
    val amount: Double,
    val balanceAfter: Double,
    val referenceInvoiceId: Long? = null,
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "ktx_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val partySyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Main Admin",
    val createdByUserId: String = "",
    val createdByUserName: String = "",
    val createdByGmail: String = "",
    val createdByDeviceModel: String = "",
    val collectedByLabel: String = "",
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
    val attachmentUri: String = "",
    val voiceNoteUri: String = ""
) {
    companion object {
        const val TYPE_GAVE_CREDIT = "GAVE_CREDIT" // Added to credit
        const val TYPE_RECEIVED_PAYMENT = "RECEIVED_PAYMENT" // Payment received/reduced credit
    }
}

@Entity(tableName = "expenses")
data class BusinessExpense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val businessId: Long = 1,
    val amount: Double,
    val category: String, // Rent, Electricity, Salaries, Transport, Tea/Food, Packaging, Misc
    val note: String = "",
    val timestamp: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncId: String = "exp_" + UUID.randomUUID().toString().replace("-", "").take(16),
    val businessSyncId: String = "",
    val syncStatus: String = SyncStatus.PENDING,
    val updatedAt: Long = System.currentTimeMillis(),
    val revision: Int = 1,
    val createdByDeviceId: String = "",
    val createdByDeviceName: String = "Main Admin",
    val createdByRole: String = "Main Admin",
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
    val paymentMethod: String = "Cash",
    val referenceNote: String = "",
    val attachmentUri: String = ""
)

@Entity(tableName = "sync_conflicts")
data class SyncConflict(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entityType: String, // "BUSINESS", "PRODUCT", "PARTY", "SALE", "KHATA", "EXPENSE"
    val localEntityId: Long,
    val syncId: String,
    val recordLabel: String,
    val localSummary: String,
    val cloudSummary: String,
    val cloudPayloadJson: String,
    val localUpdatedAt: Long,
    val cloudUpdatedAt: Long,
    val localRevision: Int,
    val cloudRevision: Int,
    val cloudUpdatedByDevice: String,
    val detectedAt: Long = System.currentTimeMillis(),
    val isResolved: Boolean = false,
    val resolutionChoice: String = "" // "KEEP_LOCAL" or "USE_CLOUD"
) {
    companion object {
        const val TYPE_BUSINESS = "BUSINESS"
        const val TYPE_PRODUCT = "PRODUCT"
        const val TYPE_PARTY = "PARTY"
        const val TYPE_SALE = "SALE"
        const val TYPE_KHATA = "KHATA"
        const val TYPE_EXPENSE = "EXPENSE"
    }
}

@Entity(tableName = "deletion_tombstones")
data class DeletionTombstone(
    @PrimaryKey val syncId: String,
    val entityType: String, // "BUSINESS", "PRODUCT", "PARTY", "SALE", "KHATA", "EXPENSE", "DIARY", "PURCHASE", "SALE_RETURN", "PURCHASE_RETURN"
    val businessSyncId: String = "",
    val deletedByDeviceId: String = "",
    val deletedByUserId: String = "",
    val deletedByName: String = "",
    val deletedAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val expiresAt: Long = 0L, // 0L = retained indefinitely for financial audit integrity
    val syncStatus: String = SyncStatus.PENDING,
    val lastSyncError: String = "",
    val retryCount: Int = 0
) {
    companion object {
        const val TYPE_BUSINESS = "BUSINESS"
        const val TYPE_PRODUCT = "PRODUCT"
        const val TYPE_PARTY = "PARTY"
        const val TYPE_SALE = "SALE"
        const val TYPE_KHATA = "KHATA"
        const val TYPE_EXPENSE = "EXPENSE"
        const val TYPE_DIARY = "DIARY"
        const val TYPE_PURCHASE = "PURCHASE"
        const val TYPE_SALE_RETURN = "SALE_RETURN"
        const val TYPE_PURCHASE_RETURN = "PURCHASE_RETURN"
    }
}
