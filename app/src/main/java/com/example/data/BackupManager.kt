package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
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
import com.example.data.entity.StockMovement
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupContent(
    val exportScope: String = "ALL_BUSINESSES", // "SINGLE_BUSINESS" or "ALL_BUSINESSES"
    val businessProfile: BusinessProfile? = null,
    val allBusinesses: List<BusinessProfile> = emptyList(),
    val settings: BusinessSettings,
    val products: List<ProductItem>,
    val parties: List<CustomerParty>,
    val sales: List<SaleInvoice>,
    val saleItems: List<SaleInvoiceItem>,
    val transactions: List<KhataTransaction>,
    val expenses: List<BusinessExpense>,
    val diaryEntries: List<DiaryEntry> = emptyList(),
    val purchases: List<PurchaseInvoice> = emptyList(),
    val purchaseItems: List<PurchaseInvoiceItem> = emptyList(),
    val saleReturns: List<SaleReturn> = emptyList(),
    val purchaseReturns: List<PurchaseReturn> = emptyList(),
    val stockMovements: List<StockMovement> = emptyList(),
    val cashBankAccounts: List<CashBankAccount> = emptyList(),
    val cashBankTransactions: List<CashBankTransaction> = emptyList(),
    val deletionTombstones: List<DeletionTombstone> = emptyList(),
    val timestamp: Long = System.currentTimeMillis()
)

data class PublicBackupFileEntry(
    val displayName: String,
    val relativePath: String,
    val sizeBytes: Long,
    val lastModifiedMillis: Long,
    val uri: Uri? = null,
    val localFile: File? = null
)

object BackupManager {

    fun deterministicSyncId(prefix: String, seed: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(Charsets.UTF_8))
        val hex = digest.joinToString("") { "%02x".format(it) }.take(16)
        return "${prefix}_$hex"
    }

    private fun JSONObject.putProvenance(
        cUser: String,
        cGmail: String,
        cModel: String,
        dUser: String = "",
        dGmail: String = "",
        dModel: String = ""
    ) {
        put("createdByUserName", cUser)
        put("createdByGmail", cGmail)
        put("createdByDeviceModel", cModel)
        put("deletedByUserName", dUser)
        put("deletedByGmail", dGmail)
        put("deletedByDeviceModel", dModel)
    }

    private fun businessToJson(bp: BusinessProfile): JSONObject = JSONObject().apply {
        put("id", bp.id)
        put("syncId", bp.syncId)
        put("name", bp.name)
        put("ownerName", bp.ownerName)
        put("phone", bp.phone)
        put("address", bp.address)
        put("businessType", bp.businessType)
        put("currencySymbol", bp.currencySymbol)
        put("isTaxEnabled", bp.isTaxEnabled)
        put("taxRatePercent", bp.taxRatePercent)
        put("invoiceFooter", bp.invoiceFooter)
        put("createdAt", bp.createdAt)
        put("updatedAt", bp.updatedAt)
        put("revision", bp.revision)
        put("openingDate", bp.openingDate)
        put("logoUri", bp.logoUri)
        put("isArchived", bp.isArchived)
        put("createdByDeviceId", bp.createdByDeviceId)
        put("createdByUserId", bp.createdByUserId)
        put("isDeleted", bp.isDeleted)
        put("deletedByDeviceId", bp.deletedByDeviceId)
        put("deletedByDeviceName", bp.deletedByDeviceName)
        put("deletedByRole", bp.deletedByRole)
        put("deletedAt", bp.deletedAt)
        putProvenance(
            bp.createdByUserName, bp.createdByGmail, bp.createdByDeviceModel,
            bp.deletedByUserName, bp.deletedByGmail, bp.deletedByDeviceModel
        )
    }

    private fun jsonToBusiness(obj: JSONObject): BusinessProfile {
        val name = obj.optString("name", "IPKbizpro")
        val id = obj.optLong("id", 0L)
        val phone = obj.optString("phone", "")
        val businessType = obj.optString("businessType", "General Store")
        val rawSync = obj.optString("syncId", "").trim()
        val syncId = rawSync.ifBlank {
            deterministicSyncId("biz", "$id|${name.trim().lowercase()}|${phone.trim()}|${businessType.trim().lowercase()}")
        }
        return BusinessProfile(
            id = id,
            name = name,
            ownerName = obj.optString("ownerName", "Israr"),
            phone = phone,
            address = obj.optString("address", ""),
            businessType = businessType,
            currencySymbol = obj.optString("currencySymbol", "Rs"),
            isTaxEnabled = obj.optBoolean("isTaxEnabled", false),
            taxRatePercent = obj.optDouble("taxRatePercent", 5.0),
            invoiceFooter = obj.optString("invoiceFooter", "Thank you for shopping with us!"),
            createdAt = obj.optLong("createdAt", 0L),
            syncId = syncId,
            updatedAt = obj.optLong("updatedAt", 0L),
            revision = obj.optInt("revision", 1).coerceAtLeast(1),
            openingDate = obj.optLong("openingDate", 0L),
            logoUri = obj.optString("logoUri", ""),
            isArchived = obj.optBoolean("isArchived", false),
            createdByDeviceId = obj.optString("createdByDeviceId", ""),
            createdByUserId = obj.optString("createdByUserId", ""),
            createdByUserName = obj.optString("createdByUserName", ""),
            createdByGmail = obj.optString("createdByGmail", ""),
            createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
            isDeleted = obj.optBoolean("isDeleted", false),
            deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
            deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
            deletedByRole = obj.optString("deletedByRole", ""),
            deletedByUserName = obj.optString("deletedByUserName", ""),
            deletedByGmail = obj.optString("deletedByGmail", ""),
            deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
            deletedAt = obj.optLong("deletedAt", 0L)
        )
    }

    fun generateBackupJson(content: BackupContent): String {
        val root = JSONObject()
        root.put("app", "IPKbizpro")
        root.put("version", 3)
        root.put("exportScope", content.exportScope)
        root.put("backupTimestamp", content.timestamp)
        root.put("formattedDate", SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(content.timestamp)))

        val bizSyncLookup = content.allBusinesses.associate { it.id to it.syncId }
        val saleSyncLookup = content.sales.associate { it.id to it.syncId }
        val partySyncLookup = content.parties.associate { it.id to it.syncId }
        val purSyncLookup = content.purchases.associate { it.id to it.syncId }
        val accSyncLookup = content.cashBankAccounts.associate { it.id to it.syncId }
        val prodSyncLookup = content.products.associate { it.id to it.syncId }

        if (content.businessProfile != null) {
            root.put("businessProfile", businessToJson(content.businessProfile))
        }

        if (content.allBusinesses.isNotEmpty()) {
            val bList = JSONArray()
            for (bp in content.allBusinesses) {
                bList.put(businessToJson(bp))
            }
            root.put("allBusinesses", bList)
        }

        // Settings
        val s = content.settings
        root.put("settings", JSONObject().apply {
            put("shopName", s.shopName)
            put("ownerName", s.ownerName)
            put("phone", s.phone)
            put("address", s.address)
            put("currencySymbol", s.currencySymbol)
            put("isTaxEnabled", s.isTaxEnabled)
            put("taxRatePercent", s.taxRatePercent)
            put("invoiceFooter", s.invoiceFooter)
        })

        // Products
        val productsArr = JSONArray()
        for (p in content.products) {
            val bSync = p.businessSyncId.ifBlank { bizSyncLookup[p.businessId].orEmpty() }
            productsArr.put(JSONObject().apply {
                put("id", p.id)
                put("businessId", p.businessId)
                put("syncId", p.syncId)
                put("businessSyncId", bSync)
                put("name", p.name)
                put("category", p.category)
                put("barcode", p.barcode)
                put("skuCode", p.skuCode)
                put("supplierName", p.supplierName)
                put("supplierId", p.supplierId ?: JSONObject.NULL)
                put("description", p.description)
                put("purchasePrice", p.purchasePrice)
                put("salePrice", p.salePrice)
                put("stockQuantity", p.stockQuantity)
                put("lowStockAlert", p.lowStockAlert)
                put("unit", p.unit)
                put("stockListName", p.stockListName)
                put("isArchived", p.isArchived)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
                put("revision", p.revision)
                put("createdByDeviceId", p.createdByDeviceId)
                put("createdByDeviceName", p.createdByDeviceName)
                put("createdByRole", p.createdByRole)
                put("createdByUserId", p.createdByUserId)
                put("isDeleted", p.isDeleted)
                put("deletedByDeviceId", p.deletedByDeviceId)
                put("deletedByDeviceName", p.deletedByDeviceName)
                put("deletedByRole", p.deletedByRole)
                put("deletedAt", p.deletedAt)
                putProvenance(
                    p.createdByUserName, p.createdByGmail, p.createdByDeviceModel,
                    p.deletedByUserName, p.deletedByGmail, p.deletedByDeviceModel
                )
            })
        }
        root.put("products", productsArr)

        // Customers & Suppliers
        val partiesArr = JSONArray()
        for (party in content.parties) {
            val bSync = party.businessSyncId.ifBlank { bizSyncLookup[party.businessId].orEmpty() }
            partiesArr.put(JSONObject().apply {
                put("id", party.id)
                put("businessId", party.businessId)
                put("syncId", party.syncId)
                put("businessSyncId", bSync)
                put("name", party.name)
                put("phone", party.phone)
                put("address", party.address)
                put("partyType", party.partyType)
                put("currentBalance", party.currentBalance)
                put("creditLimit", party.creditLimit)
                put("lastTransactionDate", party.lastTransactionDate)
                put("createdAt", party.createdAt)
                put("updatedAt", party.updatedAt)
                put("revision", party.revision)
                put("createdByDeviceId", party.createdByDeviceId)
                put("createdByDeviceName", party.createdByDeviceName)
                put("createdByRole", party.createdByRole)
                put("createdByUserId", party.createdByUserId)
                put("isDeleted", party.isDeleted)
                put("deletedByDeviceId", party.deletedByDeviceId)
                put("deletedByDeviceName", party.deletedByDeviceName)
                put("deletedByRole", party.deletedByRole)
                put("deletedAt", party.deletedAt)
                putProvenance(
                    party.createdByUserName, party.createdByGmail, party.createdByDeviceModel,
                    party.deletedByUserName, party.deletedByGmail, party.deletedByDeviceModel
                )
            })
        }
        root.put("parties", partiesArr)

        // Sales Invoices
        val salesArr = JSONArray()
        for (sale in content.sales) {
            val bSync = sale.businessSyncId.ifBlank { bizSyncLookup[sale.businessId].orEmpty() }
            val cSync = sale.customerSyncId.ifBlank { sale.customerId?.let { partySyncLookup[it] }.orEmpty() }
            salesArr.put(JSONObject().apply {
                put("id", sale.id)
                put("businessId", sale.businessId)
                put("syncId", sale.syncId)
                put("businessSyncId", bSync)
                put("customerSyncId", cSync)
                put("invoiceNumber", sale.invoiceNumber)
                put("customerId", sale.customerId ?: JSONObject.NULL)
                put("customerName", sale.customerName)
                put("subtotal", sale.subtotal)
                put("discountAmount", sale.discountAmount)
                put("taxAmount", sale.taxAmount)
                put("grandTotal", sale.grandTotal)
                put("paymentStatus", sale.paymentStatus)
                put("paidAmount", sale.paidAmount)
                put("dueAmount", sale.dueAmount)
                put("timestamp", sale.timestamp)
                put("createdAt", sale.createdAt)
                put("updatedAt", sale.updatedAt)
                put("revision", sale.revision)
                put("note", sale.note)
                put("idempotencyKey", sale.idempotencyKey)
                put("cogsMethod", sale.cogsMethod)
                put("attachmentUri", sale.attachmentUri)
                put("createdByDeviceId", sale.createdByDeviceId)
                put("createdByDeviceName", sale.createdByDeviceName)
                put("createdByRole", sale.createdByRole)
                put("createdByUserId", sale.createdByUserId)
                put("isDeleted", sale.isDeleted)
                put("deletedByDeviceId", sale.deletedByDeviceId)
                put("deletedByDeviceName", sale.deletedByDeviceName)
                put("deletedByRole", sale.deletedByRole)
                put("deletedAt", sale.deletedAt)
                putProvenance(
                    sale.createdByUserName, sale.createdByGmail, sale.createdByDeviceModel,
                    sale.deletedByUserName, sale.deletedByGmail, sale.deletedByDeviceModel
                )
            })
        }
        root.put("sales", salesArr)

        // Sale Items
        val saleItemsArr = JSONArray()
        for (item in content.saleItems) {
            val sSync = item.saleSyncId.ifBlank { saleSyncLookup[item.saleId].orEmpty() }
            saleItemsArr.put(JSONObject().apply {
                put("id", item.id)
                put("saleId", item.saleId)
                put("saleSyncId", sSync)
                put("productId", item.productId ?: JSONObject.NULL)
                put("productSyncId", item.productId?.let { prodSyncLookup[it] }.orEmpty())
                put("productName", item.productName)
                put("quantity", item.quantity)
                put("purchasePrice", item.purchasePrice)
                put("salePrice", item.salePrice)
                put("totalPrice", item.totalPrice)
            })
        }
        root.put("saleItems", saleItemsArr)

        // Khata Transactions
        val txArr = JSONArray()
        for (tx in content.transactions) {
            val bSync = tx.businessSyncId.ifBlank { bizSyncLookup[tx.businessId].orEmpty() }
            val pSync = tx.partySyncId.ifBlank { partySyncLookup[tx.partyId].orEmpty() }
            txArr.put(JSONObject().apply {
                put("id", tx.id)
                put("businessId", tx.businessId)
                put("syncId", tx.syncId)
                put("businessSyncId", bSync)
                put("partySyncId", pSync)
                put("partyId", tx.partyId)
                put("partyName", tx.partyName)
                put("partyType", tx.partyType)
                put("transactionType", tx.transactionType)
                put("amount", tx.amount)
                put("balanceAfter", tx.balanceAfter)
                put("referenceInvoiceId", tx.referenceInvoiceId ?: JSONObject.NULL)
                put("note", tx.note)
                put("timestamp", tx.timestamp)
                put("createdAt", tx.createdAt)
                put("updatedAt", tx.updatedAt)
                put("revision", tx.revision)
                put("collectedByLabel", tx.collectedByLabel)
                put("attachmentUri", tx.attachmentUri)
                put("voiceNoteUri", tx.voiceNoteUri)
                put("createdByDeviceId", tx.createdByDeviceId)
                put("createdByDeviceName", tx.createdByDeviceName)
                put("createdByRole", tx.createdByRole)
                put("createdByUserId", tx.createdByUserId)
                put("isDeleted", tx.isDeleted)
                put("deletedByDeviceId", tx.deletedByDeviceId)
                put("deletedByDeviceName", tx.deletedByDeviceName)
                put("deletedByRole", tx.deletedByRole)
                put("deletedAt", tx.deletedAt)
                putProvenance(
                    tx.createdByUserName, tx.createdByGmail, tx.createdByDeviceModel,
                    tx.deletedByUserName, tx.deletedByGmail, tx.deletedByDeviceModel
                )
            })
        }
        root.put("transactions", txArr)

        // Expenses
        val expArr = JSONArray()
        for (e in content.expenses) {
            val bSync = e.businessSyncId.ifBlank { bizSyncLookup[e.businessId].orEmpty() }
            expArr.put(JSONObject().apply {
                put("id", e.id)
                put("businessId", e.businessId)
                put("syncId", e.syncId)
                put("businessSyncId", bSync)
                put("amount", e.amount)
                put("category", e.category)
                put("note", e.note)
                put("paymentMethod", e.paymentMethod)
                put("referenceNote", e.referenceNote)
                put("timestamp", e.timestamp)
                put("createdAt", e.createdAt)
                put("updatedAt", e.updatedAt)
                put("revision", e.revision)
                put("attachmentUri", e.attachmentUri)
                put("createdByDeviceId", e.createdByDeviceId)
                put("createdByDeviceName", e.createdByDeviceName)
                put("createdByRole", e.createdByRole)
                put("createdByUserId", e.createdByUserId)
                put("isDeleted", e.isDeleted)
                put("deletedByDeviceId", e.deletedByDeviceId)
                put("deletedByDeviceName", e.deletedByDeviceName)
                put("deletedByRole", e.deletedByRole)
                put("deletedAt", e.deletedAt)
                putProvenance(
                    e.createdByUserName, e.createdByGmail, e.createdByDeviceModel,
                    e.deletedByUserName, e.deletedByGmail, e.deletedByDeviceModel
                )
            })
        }
        root.put("expenses", expArr)

        // Diary Entries & Reminders
        val diaryArr = JSONArray()
        for (d in content.diaryEntries) {
            val bSync = d.businessSyncId.ifBlank { bizSyncLookup[d.businessId].orEmpty() }
            diaryArr.put(JSONObject().apply {
                put("id", d.id)
                put("businessId", d.businessId)
                put("syncId", d.syncId)
                put("businessSyncId", bSync)
                put("title", d.title)
                put("content", d.content)
                put("category", d.category)
                put("partyId", d.partyId ?: JSONObject.NULL)
                put("partyName", d.partyName)
                put("amount", d.amount)
                put("entryTimestamp", d.entryTimestamp)
                put("reminderTimestamp", d.reminderTimestamp ?: JSONObject.NULL)
                put("isReminderEnabled", d.isReminderEnabled)
                put("isCompleted", d.isCompleted)
                put("priority", d.priority)
                put("createdAt", d.createdAt)
                put("updatedAt", d.updatedAt)
                put("revision", d.revision)
                put("attachmentUri", d.attachmentUri)
                put("createdByDeviceId", d.createdByDeviceId)
                put("createdByDeviceName", d.createdByDeviceName)
                put("createdByRole", d.createdByRole)
                put("createdByUserId", d.createdByUserId)
                put("isDeleted", d.isDeleted)
                put("deletedByDeviceId", d.deletedByDeviceId)
                put("deletedByDeviceName", d.deletedByDeviceName)
                put("deletedByRole", d.deletedByRole)
                put("deletedAt", d.deletedAt)
                putProvenance(
                    d.createdByUserName, d.createdByGmail, d.createdByDeviceModel,
                    d.deletedByUserName, d.deletedByGmail, d.deletedByDeviceModel
                )
            })
        }
        root.put("diaryEntries", diaryArr)

        // Purchases
        val purchasesArr = JSONArray()
        for (pur in content.purchases) {
            val bSync = pur.businessSyncId.ifBlank { bizSyncLookup[pur.businessId].orEmpty() }
            val sSync = pur.supplierSyncId.ifBlank { pur.supplierId?.let { partySyncLookup[it] }.orEmpty() }
            purchasesArr.put(JSONObject().apply {
                put("id", pur.id)
                put("businessId", pur.businessId)
                put("syncId", pur.syncId)
                put("businessSyncId", bSync)
                put("supplierSyncId", sSync)
                put("invoiceNumber", pur.invoiceNumber)
                put("supplierId", pur.supplierId ?: JSONObject.NULL)
                put("supplierName", pur.supplierName)
                put("subtotal", pur.subtotal)
                put("discountAmount", pur.discountAmount)
                put("taxAmount", pur.taxAmount)
                put("grandTotal", pur.grandTotal)
                put("paymentStatus", pur.paymentStatus)
                put("paidAmount", pur.paidAmount)
                put("dueAmount", pur.dueAmount)
                put("paymentMethod", pur.paymentMethod)
                put("timestamp", pur.timestamp)
                put("createdAt", pur.createdAt)
                put("updatedAt", pur.updatedAt)
                put("revision", pur.revision)
                put("note", pur.note)
                put("idempotencyKey", pur.idempotencyKey)
                put("attachmentUri", pur.attachmentUri)
                put("createdByDeviceId", pur.createdByDeviceId)
                put("createdByDeviceName", pur.createdByDeviceName)
                put("createdByRole", pur.createdByRole)
                put("createdByUserId", pur.createdByUserId)
                put("isDeleted", pur.isDeleted)
                put("deletedByDeviceId", pur.deletedByDeviceId)
                put("deletedByDeviceName", pur.deletedByDeviceName)
                put("deletedByRole", pur.deletedByRole)
                put("deletedAt", pur.deletedAt)
                putProvenance(
                    pur.createdByUserName, pur.createdByGmail, pur.createdByDeviceModel,
                    pur.deletedByUserName, pur.deletedByGmail, pur.deletedByDeviceModel
                )
            })
        }
        root.put("purchases", purchasesArr)

        // Purchase Items
        val purchaseItemsArr = JSONArray()
        for (item in content.purchaseItems) {
            val pSync = item.purchaseSyncId.ifBlank { purSyncLookup[item.purchaseId].orEmpty() }
            purchaseItemsArr.put(JSONObject().apply {
                put("id", item.id)
                put("purchaseId", item.purchaseId)
                put("purchaseSyncId", pSync)
                put("productId", item.productId ?: JSONObject.NULL)
                put("productSyncId", item.productId?.let { prodSyncLookup[it] }.orEmpty())
                put("productName", item.productName)
                put("quantity", item.quantity)
                put("remainingQtyForFifo", item.remainingQtyForFifo)
                put("purchasePrice", item.purchasePrice)
                put("totalPrice", item.totalPrice)
                put("businessId", item.businessId)
                put("timestamp", item.timestamp)
            })
        }
        root.put("purchaseItems", purchaseItemsArr)

        // Sale Returns
        val saleRetArr = JSONArray()
        for (sr in content.saleReturns) {
            val bSync = sr.businessSyncId.ifBlank { bizSyncLookup[sr.businessId].orEmpty() }
            saleRetArr.put(JSONObject().apply {
                put("id", sr.id)
                put("businessId", sr.businessId)
                put("syncId", sr.syncId)
                put("businessSyncId", bSync)
                put("returnNumber", sr.returnNumber)
                put("originalSaleId", sr.originalSaleId)
                put("originalSaleSyncId", sr.originalSaleSyncId.ifBlank { saleSyncLookup[sr.originalSaleId].orEmpty() })
                put("originalInvoiceNumber", sr.originalInvoiceNumber)
                put("customerId", sr.customerId ?: JSONObject.NULL)
                put("customerName", sr.customerName)
                put("refundAmount", sr.refundAmount)
                put("refundMode", sr.refundMode)
                put("reason", sr.reason)
                put("itemsSummaryJson", sr.itemsSummaryJson)
                put("timestamp", sr.timestamp)
                put("createdAt", sr.createdAt)
                put("updatedAt", sr.updatedAt)
                put("revision", sr.revision)
                put("createdByDeviceId", sr.createdByDeviceId)
                put("createdByDeviceName", sr.createdByDeviceName)
                put("createdByRole", sr.createdByRole)
                put("createdByUserId", sr.createdByUserId)
                put("isDeleted", sr.isDeleted)
                putProvenance(
                    sr.createdByUserName, sr.createdByGmail, sr.createdByDeviceModel,
                    sr.deletedByUserName, sr.deletedByGmail, sr.deletedByDeviceModel
                )
            })
        }
        root.put("saleReturns", saleRetArr)

        // Purchase Returns
        val purRetArr = JSONArray()
        for (pr in content.purchaseReturns) {
            val bSync = pr.businessSyncId.ifBlank { bizSyncLookup[pr.businessId].orEmpty() }
            purRetArr.put(JSONObject().apply {
                put("id", pr.id)
                put("businessId", pr.businessId)
                put("syncId", pr.syncId)
                put("businessSyncId", bSync)
                put("returnNumber", pr.returnNumber)
                put("originalPurchaseId", pr.originalPurchaseId)
                put("originalPurchaseSyncId", pr.originalPurchaseSyncId.ifBlank { purSyncLookup[pr.originalPurchaseId].orEmpty() })
                put("originalInvoiceNumber", pr.originalInvoiceNumber)
                put("supplierId", pr.supplierId ?: JSONObject.NULL)
                put("supplierName", pr.supplierName)
                put("refundAmount", pr.refundAmount)
                put("refundMode", pr.refundMode)
                put("reason", pr.reason)
                put("itemsSummaryJson", pr.itemsSummaryJson)
                put("timestamp", pr.timestamp)
                put("createdAt", pr.createdAt)
                put("updatedAt", pr.updatedAt)
                put("revision", pr.revision)
                put("createdByDeviceId", pr.createdByDeviceId)
                put("createdByDeviceName", pr.createdByDeviceName)
                put("createdByRole", pr.createdByRole)
                put("createdByUserId", pr.createdByUserId)
                put("isDeleted", pr.isDeleted)
                putProvenance(
                    pr.createdByUserName, pr.createdByGmail, pr.createdByDeviceModel,
                    pr.deletedByUserName, pr.deletedByGmail, pr.deletedByDeviceModel
                )
            })
        }
        root.put("purchaseReturns", purRetArr)

        // Stock Movements
        val movArr = JSONArray()
        for (mv in content.stockMovements) {
            val bSync = mv.businessSyncId.ifBlank { bizSyncLookup[mv.businessId].orEmpty() }
            val pSync = mv.productSyncId.ifBlank { prodSyncLookup[mv.productId].orEmpty() }
            movArr.put(JSONObject().apply {
                put("id", mv.id)
                put("businessId", mv.businessId)
                put("syncId", mv.syncId)
                put("businessSyncId", bSync)
                put("productId", mv.productId)
                put("productSyncId", pSync)
                put("productName", mv.productName)
                put("movementType", mv.movementType)
                put("previousQty", mv.previousQty)
                put("addedQty", mv.addedQty)
                put("deductedQty", mv.deductedQty)
                put("newQty", mv.newQty)
                put("unitCost", mv.unitCost)
                put("referenceType", mv.referenceType)
                put("referenceId", mv.referenceId)
                put("note", mv.note)
                put("timestamp", mv.timestamp)
                put("createdAt", mv.createdAt)
                put("updatedAt", mv.updatedAt)
                put("revision", mv.revision)
                put("createdByDeviceId", mv.createdByDeviceId)
                put("createdByDeviceName", mv.createdByDeviceName)
                put("createdByRole", mv.createdByRole)
                put("createdByUserId", mv.createdByUserId)
                putProvenance(
                    mv.createdByUserName, mv.createdByGmail, mv.createdByDeviceModel,
                    mv.deletedByUserName, mv.deletedByGmail, mv.deletedByDeviceModel
                )
            })
        }
        root.put("stockMovements", movArr)

        // Cash & Bank Accounts
        val accArr = JSONArray()
        for (acc in content.cashBankAccounts) {
            val bSync = acc.businessSyncId.ifBlank { bizSyncLookup[acc.businessId].orEmpty() }
            accArr.put(JSONObject().apply {
                put("id", acc.id)
                put("businessId", acc.businessId)
                put("syncId", acc.syncId)
                put("businessSyncId", bSync)
                put("accountName", acc.accountName)
                put("accountType", acc.accountType)
                put("bankName", acc.bankName)
                put("accountNumber", acc.accountNumber)
                put("openingBalance", acc.openingBalance)
                put("currentBalance", acc.currentBalance)
                put("isDefault", acc.isDefault)
                put("createdAt", acc.createdAt)
                put("updatedAt", acc.updatedAt)
                put("revision", acc.revision)
                put("createdByDeviceId", acc.createdByDeviceId)
                put("createdByUserId", acc.createdByUserId)
                put("isDeleted", acc.isDeleted)
                putProvenance(
                    acc.createdByUserName, acc.createdByGmail, acc.createdByDeviceModel,
                    acc.deletedByUserName, acc.deletedByGmail, acc.deletedByDeviceModel
                )
            })
        }
        root.put("cashBankAccounts", accArr)

        // Cash & Bank Transactions
        val cbtArr = JSONArray()
        for (ctx in content.cashBankTransactions) {
            val bSync = ctx.businessSyncId.ifBlank { bizSyncLookup[ctx.businessId].orEmpty() }
            val aSync = ctx.accountSyncId.ifBlank { accSyncLookup[ctx.accountId].orEmpty() }
            cbtArr.put(JSONObject().apply {
                put("id", ctx.id)
                put("businessId", ctx.businessId)
                put("syncId", ctx.syncId)
                put("businessSyncId", bSync)
                put("accountId", ctx.accountId)
                put("accountSyncId", aSync)
                put("accountName", ctx.accountName)
                put("txType", ctx.txType)
                put("amount", ctx.amount)
                put("balanceAfter", ctx.balanceAfter)
                put("isInternalTransfer", ctx.isInternalTransfer)
                put("counterAccountId", ctx.counterAccountId ?: JSONObject.NULL)
                put("referenceType", ctx.referenceType)
                put("referenceId", ctx.referenceId)
                put("note", ctx.note)
                put("timestamp", ctx.timestamp)
                put("createdAt", ctx.createdAt)
                put("updatedAt", ctx.updatedAt)
                put("revision", ctx.revision)
                put("createdByDeviceId", ctx.createdByDeviceId)
                put("createdByDeviceName", ctx.createdByDeviceName)
                put("createdByRole", ctx.createdByRole)
                put("createdByUserId", ctx.createdByUserId)
                put("isDeleted", ctx.isDeleted)
                putProvenance(
                    ctx.createdByUserName, ctx.createdByGmail, ctx.createdByDeviceModel,
                    ctx.deletedByUserName, ctx.deletedByGmail, ctx.deletedByDeviceModel
                )
            })
        }
        root.put("cashBankTransactions", cbtArr)

        // Deletion Tombstones (anti-resurrection across backups & devices)
        val tombArr = JSONArray()
        for (tb in content.deletionTombstones) {
            tombArr.put(JSONObject().apply {
                put("syncId", tb.syncId)
                put("entityType", tb.entityType)
                put("businessSyncId", tb.businessSyncId)
                put("deletedByDeviceId", tb.deletedByDeviceId)
                put("deletedByUserId", tb.deletedByUserId)
                put("deletedByName", tb.deletedByName)
                put("deletedAt", tb.deletedAt)
                put("updatedAt", tb.updatedAt)
                put("expiresAt", tb.expiresAt)
            })
        }
        root.put("deletionTombstones", tombArr)

        return root.toString(2)
    }

    fun parseBackupJson(jsonString: String): BackupContent {
        val verifiedJson = BackupIntegrityHelper.unwrapAndVerifyBackupJson(jsonString).getOrThrow()
        val root = JSONObject(verifiedJson)
        val exportScope = root.optString("exportScope", "ALL_BUSINESSES")

        // Parse Settings
        val settingsObj = root.optJSONObject("settings")
        val settings = if (settingsObj != null) {
            BusinessSettings(
                id = 1,
                shopName = settingsObj.optString("shopName", "IPKbizpro"),
                ownerName = settingsObj.optString("ownerName", "Israr"),
                phone = settingsObj.optString("phone", ""),
                address = settingsObj.optString("address", ""),
                currencySymbol = settingsObj.optString("currencySymbol", "Rs"),
                isTaxEnabled = settingsObj.optBoolean("isTaxEnabled", false),
                taxRatePercent = settingsObj.optDouble("taxRatePercent", 0.0),
                invoiceFooter = settingsObj.optString("invoiceFooter", "Thank you for shopping with us!")
            )
        } else {
            BusinessSettings()
        }

        val bpObj = root.optJSONObject("businessProfile")
        val businessProfile = bpObj?.let { jsonToBusiness(it) }

        val allBusinesses = mutableListOf<BusinessProfile>()
        val allBusinessesArr = root.optJSONArray("allBusinesses")
        if (allBusinessesArr != null) {
            for (i in 0 until allBusinessesArr.length()) {
                allBusinesses.add(jsonToBusiness(allBusinessesArr.getJSONObject(i)))
            }
        }

        val bizSyncById = mutableMapOf<Long, String>()
        businessProfile?.let { if (it.id > 0L) bizSyncById[it.id] = it.syncId }
        allBusinesses.forEach { if (it.id > 0L) bizSyncById[it.id] = it.syncId }
        val defaultBizSync = businessProfile?.syncId ?: allBusinesses.firstOrNull()?.syncId ?: ""

        // Parse Products
        val products = mutableListOf<ProductItem>()
        val prodSyncById = mutableMapOf<Long, String>()
        val productsArr = root.optJSONArray("products") ?: JSONArray()
        for (i in 0 until productsArr.length()) {
            val obj = productsArr.getJSONObject(i)
            val id = obj.optLong("id", 0L)
            val bizId = obj.optLong("businessId", 1L)
            val name = obj.getString("name")
            val category = obj.optString("category", "General")
            val barcode = obj.optString("barcode", "")
            val skuCode = obj.optString("skuCode", "")
            val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
            val rawSync = obj.optString("syncId", "").trim()
            val syncId = rawSync.ifBlank {
                deterministicSyncId("prd", "$bSync|$id|${name.trim().lowercase()}|${skuCode.trim().lowercase()}|${barcode.trim()}")
            }
            if (id > 0L) prodSyncById[id] = syncId
            val supId = if (obj.isNull("supplierId")) null else obj.optLong("supplierId")
            val updatedAt = obj.optLong("updatedAt", 0L)
            products.add(
                ProductItem(
                    id = id,
                    businessId = bizId,
                    name = name,
                    category = category,
                    barcode = barcode,
                    skuCode = skuCode,
                    supplierName = obj.optString("supplierName", ""),
                    supplierId = supId,
                    description = obj.optString("description", ""),
                    purchasePrice = obj.optDouble("purchasePrice", 0.0),
                    salePrice = obj.optDouble("salePrice", 0.0),
                    stockQuantity = obj.optInt("stockQuantity", 0),
                    lowStockAlert = obj.optInt("lowStockAlert", 5),
                    unit = obj.optString("unit", "pcs"),
                    stockListName = obj.optString("stockListName", "Main Stock").ifBlank { "Main Stock" },
                    isArchived = obj.optBoolean("isArchived", false),
                    createdAt = obj.optLong("createdAt", updatedAt),
                    updatedAt = updatedAt,
                    revision = obj.optInt("revision", 1).coerceAtLeast(1),
                    syncId = syncId,
                    businessSyncId = bSync,
                    createdByDeviceId = obj.optString("createdByDeviceId", ""),
                    createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                    createdByRole = obj.optString("createdByRole", "Main Admin"),
                    createdByUserId = obj.optString("createdByUserId", ""),
                    createdByUserName = obj.optString("createdByUserName", ""),
                    createdByGmail = obj.optString("createdByGmail", ""),
                    createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                    deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                    deletedByRole = obj.optString("deletedByRole", ""),
                    deletedByUserName = obj.optString("deletedByUserName", ""),
                    deletedByGmail = obj.optString("deletedByGmail", ""),
                    deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                    deletedAt = obj.optLong("deletedAt", 0L)
                )
            )
        }

        // Parse Parties
        val parties = mutableListOf<CustomerParty>()
        val partySyncById = mutableMapOf<Long, String>()
        val partiesArr = root.optJSONArray("parties") ?: JSONArray()
        for (i in 0 until partiesArr.length()) {
            val obj = partiesArr.getJSONObject(i)
            val id = obj.optLong("id", 0L)
            val bizId = obj.optLong("businessId", 1L)
            val name = obj.getString("name")
            val phone = obj.optString("phone", "")
            val partyType = obj.optString("partyType", CustomerParty.PARTY_TYPE_CUSTOMER)
            val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
            val rawSync = obj.optString("syncId", "").trim()
            val syncId = rawSync.ifBlank {
                deterministicSyncId("pty", "$bSync|$id|$partyType|${name.trim().lowercase()}|${phone.trim()}")
            }
            if (id > 0L) partySyncById[id] = syncId
            val lastTx = obj.optLong("lastTransactionDate", 0L)
            parties.add(
                CustomerParty(
                    id = id,
                    businessId = bizId,
                    name = name,
                    phone = phone,
                    address = obj.optString("address", ""),
                    partyType = partyType,
                    currentBalance = obj.optDouble("currentBalance", 0.0),
                    creditLimit = obj.optDouble("creditLimit", 0.0),
                    lastTransactionDate = lastTx,
                    createdAt = obj.optLong("createdAt", lastTx),
                    updatedAt = obj.optLong("updatedAt", lastTx),
                    revision = obj.optInt("revision", 1).coerceAtLeast(1),
                    syncId = syncId,
                    businessSyncId = bSync,
                    createdByDeviceId = obj.optString("createdByDeviceId", ""),
                    createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                    createdByRole = obj.optString("createdByRole", "Main Admin"),
                    createdByUserId = obj.optString("createdByUserId", ""),
                    createdByUserName = obj.optString("createdByUserName", ""),
                    createdByGmail = obj.optString("createdByGmail", ""),
                    createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                    deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                    deletedByRole = obj.optString("deletedByRole", ""),
                    deletedByUserName = obj.optString("deletedByUserName", ""),
                    deletedByGmail = obj.optString("deletedByGmail", ""),
                    deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                    deletedAt = obj.optLong("deletedAt", 0L)
                )
            )
        }

        // Parse Sales
        val sales = mutableListOf<SaleInvoice>()
        val saleSyncById = mutableMapOf<Long, String>()
        val salesArr = root.optJSONArray("sales") ?: JSONArray()
        for (i in 0 until salesArr.length()) {
            val obj = salesArr.getJSONObject(i)
            val id = obj.optLong("id", 0L)
            val bizId = obj.optLong("businessId", 1L)
            val custId = if (obj.isNull("customerId")) null else obj.optLong("customerId")
            val invoiceNumber = obj.getString("invoiceNumber")
            val grandTotal = obj.optDouble("grandTotal", 0.0)
            val ts = obj.optLong("timestamp", 0L)
            val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
            val cSync = obj.optString("customerSyncId", "").ifBlank { custId?.let { partySyncById[it] }.orEmpty() }
            val rawSync = obj.optString("syncId", "").trim()
            val syncId = rawSync.ifBlank {
                deterministicSyncId("sal", "$bSync|$id|$invoiceNumber|$grandTotal|$ts")
            }
            if (id > 0L) saleSyncById[id] = syncId
            sales.add(
                SaleInvoice(
                    id = id,
                    businessId = bizId,
                    invoiceNumber = invoiceNumber,
                    customerId = custId,
                    customerName = obj.optString("customerName", "Walk-in"),
                    subtotal = obj.optDouble("subtotal", 0.0),
                    discountAmount = obj.optDouble("discountAmount", 0.0),
                    taxAmount = obj.optDouble("taxAmount", 0.0),
                    grandTotal = grandTotal,
                    paymentStatus = obj.optString("paymentStatus", SaleInvoice.STATUS_PAID_CASH),
                    paidAmount = obj.optDouble("paidAmount", 0.0),
                    dueAmount = obj.optDouble("dueAmount", 0.0),
                    timestamp = ts,
                    createdAt = obj.optLong("createdAt", ts),
                    updatedAt = obj.optLong("updatedAt", ts),
                    revision = obj.optInt("revision", 1).coerceAtLeast(1),
                    note = obj.optString("note", ""),
                    syncId = syncId,
                    businessSyncId = bSync,
                    customerSyncId = cSync,
                    idempotencyKey = obj.optString("idempotencyKey", ""),
                    cogsMethod = obj.optString("cogsMethod", "WEIGHTED_AVG"),
                    attachmentUri = obj.optString("attachmentUri", ""),
                    createdByDeviceId = obj.optString("createdByDeviceId", ""),
                    createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                    createdByRole = obj.optString("createdByRole", "Main Admin"),
                    createdByUserId = obj.optString("createdByUserId", ""),
                    createdByUserName = obj.optString("createdByUserName", ""),
                    createdByGmail = obj.optString("createdByGmail", ""),
                    createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                    deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                    deletedByRole = obj.optString("deletedByRole", ""),
                    deletedByUserName = obj.optString("deletedByUserName", ""),
                    deletedByGmail = obj.optString("deletedByGmail", ""),
                    deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                    deletedAt = obj.optLong("deletedAt", 0L)
                )
            )
        }

        // Parse Sale Items
        val saleItems = mutableListOf<SaleInvoiceItem>()
        val saleItemsArr = root.optJSONArray("saleItems") ?: JSONArray()
        for (i in 0 until saleItemsArr.length()) {
            val obj = saleItemsArr.getJSONObject(i)
            val saleId = obj.optLong("saleId", 0L)
            val prodId = if (obj.isNull("productId")) null else obj.optLong("productId")
            val saleSync = obj.optString("saleSyncId", "").ifBlank { saleSyncById[saleId].orEmpty() }
            saleItems.add(
                SaleInvoiceItem(
                    id = obj.optLong("id", 0L),
                    saleId = saleId,
                    productId = prodId,
                    productName = obj.getString("productName"),
                    quantity = obj.optInt("quantity", 1),
                    purchasePrice = obj.optDouble("purchasePrice", 0.0),
                    salePrice = obj.optDouble("salePrice", 0.0),
                    totalPrice = obj.optDouble("totalPrice", 0.0),
                    saleSyncId = saleSync
                )
            )
        }

        // Parse Khata Transactions
        val transactions = mutableListOf<KhataTransaction>()
        val txArr = root.optJSONArray("transactions") ?: JSONArray()
        for (i in 0 until txArr.length()) {
            val obj = txArr.getJSONObject(i)
            val id = obj.optLong("id", 0L)
            val bizId = obj.optLong("businessId", 1L)
            val partyId = obj.optLong("partyId", 0L)
            val refId = if (obj.isNull("referenceInvoiceId")) null else obj.optLong("referenceInvoiceId")
            val txType = obj.getString("transactionType")
            val amount = obj.optDouble("amount", 0.0)
            val note = obj.optString("note", "")
            val ts = obj.optLong("timestamp", 0L)
            val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
            val pSync = obj.optString("partySyncId", "").ifBlank { partySyncById[partyId].orEmpty() }
            val rawSync = obj.optString("syncId", "").trim()
            val syncId = rawSync.ifBlank {
                deterministicSyncId("ktx", "$bSync|$id|$pSync|$partyId|$txType|$amount|$ts|${note.trim()}")
            }
            transactions.add(
                KhataTransaction(
                    id = id,
                    businessId = bizId,
                    partyId = partyId,
                    partyName = obj.optString("partyName", ""),
                    partyType = obj.optString("partyType", CustomerParty.PARTY_TYPE_CUSTOMER),
                    transactionType = txType,
                    amount = amount,
                    balanceAfter = obj.optDouble("balanceAfter", 0.0),
                    referenceInvoiceId = refId,
                    note = note,
                    timestamp = ts,
                    createdAt = obj.optLong("createdAt", ts),
                    updatedAt = obj.optLong("updatedAt", ts),
                    revision = obj.optInt("revision", 1).coerceAtLeast(1),
                    syncId = syncId,
                    businessSyncId = bSync,
                    partySyncId = pSync,
                    collectedByLabel = obj.optString("collectedByLabel", ""),
                    attachmentUri = obj.optString("attachmentUri", ""),
                    voiceNoteUri = obj.optString("voiceNoteUri", ""),
                    createdByDeviceId = obj.optString("createdByDeviceId", ""),
                    createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                    createdByRole = obj.optString("createdByRole", "Main Admin"),
                    createdByUserId = obj.optString("createdByUserId", ""),
                    createdByUserName = obj.optString("createdByUserName", ""),
                    createdByGmail = obj.optString("createdByGmail", ""),
                    createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                    deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                    deletedByRole = obj.optString("deletedByRole", ""),
                    deletedByUserName = obj.optString("deletedByUserName", ""),
                    deletedByGmail = obj.optString("deletedByGmail", ""),
                    deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                    deletedAt = obj.optLong("deletedAt", 0L)
                )
            )
        }

        // Parse Expenses
        val expenses = mutableListOf<BusinessExpense>()
        val expArr = root.optJSONArray("expenses") ?: JSONArray()
        for (i in 0 until expArr.length()) {
            val obj = expArr.getJSONObject(i)
            val id = obj.optLong("id", 0L)
            val bizId = obj.optLong("businessId", 1L)
            val amount = obj.optDouble("amount", 0.0)
            val category = obj.getString("category")
            val note = obj.optString("note", "")
            val ts = obj.optLong("timestamp", 0L)
            val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
            val rawSync = obj.optString("syncId", "").trim()
            val syncId = rawSync.ifBlank {
                deterministicSyncId("exp", "$bSync|$id|${category.trim().lowercase()}|$amount|$ts|${note.trim()}")
            }
            expenses.add(
                BusinessExpense(
                    id = id,
                    businessId = bizId,
                    amount = amount,
                    category = category,
                    note = note,
                    paymentMethod = obj.optString("paymentMethod", "Cash"),
                    referenceNote = obj.optString("referenceNote", ""),
                    timestamp = ts,
                    createdAt = obj.optLong("createdAt", ts),
                    updatedAt = obj.optLong("updatedAt", ts),
                    revision = obj.optInt("revision", 1).coerceAtLeast(1),
                    syncId = syncId,
                    businessSyncId = bSync,
                    attachmentUri = obj.optString("attachmentUri", ""),
                    createdByDeviceId = obj.optString("createdByDeviceId", ""),
                    createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                    createdByRole = obj.optString("createdByRole", "Main Admin"),
                    createdByUserId = obj.optString("createdByUserId", ""),
                    createdByUserName = obj.optString("createdByUserName", ""),
                    createdByGmail = obj.optString("createdByGmail", ""),
                    createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                    isDeleted = obj.optBoolean("isDeleted", false),
                    deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                    deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                    deletedByRole = obj.optString("deletedByRole", ""),
                    deletedByUserName = obj.optString("deletedByUserName", ""),
                    deletedByGmail = obj.optString("deletedByGmail", ""),
                    deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                    deletedAt = obj.optLong("deletedAt", 0L)
                )
            )
        }

        // Parse Diary Entries (optional for backward compatibility)
        val diaryEntries = mutableListOf<DiaryEntry>()
        val diaryArr = root.optJSONArray("diaryEntries")
        if (diaryArr != null) {
            for (i in 0 until diaryArr.length()) {
                val obj = diaryArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val pId = if (obj.isNull("partyId")) null else obj.optLong("partyId")
                val remTs = if (obj.isNull("reminderTimestamp")) null else obj.optLong("reminderTimestamp")
                val title = obj.optString("title", "Note")
                val contentStr = obj.optString("content", "")
                val entryTs = obj.optLong("entryTimestamp", 0L)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val rawSync = obj.optString("syncId", "").trim()
                val syncId = rawSync.ifBlank {
                    deterministicSyncId("dry", "$bSync|$id|${title.trim().lowercase()}|$entryTs|${contentStr.trim()}")
                }
                diaryEntries.add(
                    DiaryEntry(
                        id = id,
                        businessId = bizId,
                        title = title,
                        content = contentStr,
                        category = obj.optString("category", DiaryEntry.CATEGORY_REMINDER),
                        partyId = pId,
                        partyName = obj.optString("partyName", ""),
                        amount = obj.optDouble("amount", 0.0),
                        entryTimestamp = entryTs,
                        reminderTimestamp = remTs,
                        isReminderEnabled = obj.optBoolean("isReminderEnabled", false),
                        isCompleted = obj.optBoolean("isCompleted", false),
                        priority = obj.optString("priority", DiaryEntry.PRIORITY_NORMAL),
                        createdAt = obj.optLong("createdAt", entryTs),
                        updatedAt = obj.optLong("updatedAt", entryTs),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        attachmentUri = obj.optString("attachmentUri", ""),
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                        deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                        deletedByRole = obj.optString("deletedByRole", ""),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                        deletedAt = obj.optLong("deletedAt", 0L)
                    )
                )
            }
        }

        // Parse Purchases
        val purchases = mutableListOf<PurchaseInvoice>()
        val purSyncById = mutableMapOf<Long, String>()
        val purchasesArr = root.optJSONArray("purchases")
        if (purchasesArr != null) {
            for (i in 0 until purchasesArr.length()) {
                val obj = purchasesArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val supId = if (obj.isNull("supplierId")) null else obj.optLong("supplierId")
                val invNum = obj.getString("invoiceNumber")
                val grand = obj.optDouble("grandTotal", 0.0)
                val ts = obj.optLong("timestamp", 0L)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val sSync = obj.optString("supplierSyncId", "").ifBlank { supId?.let { partySyncById[it] }.orEmpty() }
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("pur", "$bSync|$id|$invNum|$grand|$ts")
                }
                if (id > 0L) purSyncById[id] = syncId
                purchases.add(
                    PurchaseInvoice(
                        id = id,
                        businessId = bizId,
                        invoiceNumber = invNum,
                        supplierId = supId,
                        supplierName = obj.optString("supplierName", "Cash Supplier"),
                        subtotal = obj.optDouble("subtotal", 0.0),
                        discountAmount = obj.optDouble("discountAmount", 0.0),
                        taxAmount = obj.optDouble("taxAmount", 0.0),
                        grandTotal = grand,
                        paymentStatus = obj.optString("paymentStatus", PurchaseInvoice.STATUS_PAID_CASH),
                        paidAmount = obj.optDouble("paidAmount", 0.0),
                        dueAmount = obj.optDouble("dueAmount", 0.0),
                        paymentMethod = obj.optString("paymentMethod", "Cash"),
                        timestamp = ts,
                        createdAt = obj.optLong("createdAt", ts),
                        updatedAt = obj.optLong("updatedAt", ts),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        note = obj.optString("note", ""),
                        idempotencyKey = obj.optString("idempotencyKey", ""),
                        syncId = syncId,
                        businessSyncId = bSync,
                        supplierSyncId = sSync,
                        attachmentUri = obj.optString("attachmentUri", ""),
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                        deletedByDeviceName = obj.optString("deletedByDeviceName", ""),
                        deletedByRole = obj.optString("deletedByRole", ""),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", ""),
                        deletedAt = obj.optLong("deletedAt", 0L)
                    )
                )
            }
        }

        // Parse Purchase Items
        val purchaseItems = mutableListOf<PurchaseInvoiceItem>()
        val purchaseItemsArr = root.optJSONArray("purchaseItems")
        if (purchaseItemsArr != null) {
            for (i in 0 until purchaseItemsArr.length()) {
                val obj = purchaseItemsArr.getJSONObject(i)
                val purId = obj.optLong("purchaseId", 0L)
                val prodId = if (obj.isNull("productId")) null else obj.optLong("productId")
                val qty = obj.optInt("quantity", 1)
                purchaseItems.add(
                    PurchaseInvoiceItem(
                        id = obj.optLong("id", 0L),
                        purchaseId = purId,
                        productId = prodId,
                        productName = obj.getString("productName"),
                        quantity = qty,
                        remainingQtyForFifo = obj.optInt("remainingQtyForFifo", qty),
                        purchasePrice = obj.optDouble("purchasePrice", 0.0),
                        totalPrice = obj.optDouble("totalPrice", 0.0),
                        purchaseSyncId = obj.optString("purchaseSyncId", "").ifBlank { purSyncById[purId].orEmpty() },
                        businessId = obj.optLong("businessId", 1L),
                        timestamp = obj.optLong("timestamp", 0L)
                    )
                )
            }
        }

        // Parse Sale Returns
        val saleReturns = mutableListOf<SaleReturn>()
        val saleRetArr = root.optJSONArray("saleReturns")
        if (saleRetArr != null) {
            for (i in 0 until saleRetArr.length()) {
                val obj = saleRetArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val origSaleId = obj.optLong("originalSaleId", 0L)
                val retNum = obj.getString("returnNumber")
                val ts = obj.optLong("timestamp", 0L)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("srt", "$bSync|$id|$retNum|$ts")
                }
                saleReturns.add(
                    SaleReturn(
                        id = id,
                        businessId = bizId,
                        returnNumber = retNum,
                        originalSaleId = origSaleId,
                        originalInvoiceNumber = obj.optString("originalInvoiceNumber", ""),
                        customerId = if (obj.isNull("customerId")) null else obj.optLong("customerId"),
                        customerName = obj.optString("customerName", "Walk-in Customer"),
                        refundAmount = obj.optDouble("refundAmount", 0.0),
                        refundMode = obj.optString("refundMode", "Cash"),
                        reason = obj.optString("reason", ""),
                        itemsSummaryJson = obj.optString("itemsSummaryJson", "[]"),
                        timestamp = ts,
                        createdAt = obj.optLong("createdAt", ts),
                        updatedAt = obj.optLong("updatedAt", ts),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        originalSaleSyncId = obj.optString("originalSaleSyncId", "").ifBlank { saleSyncById[origSaleId].orEmpty() },
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", "")
                    )
                )
            }
        }

        // Parse Purchase Returns
        val purchaseReturns = mutableListOf<PurchaseReturn>()
        val purRetArr = root.optJSONArray("purchaseReturns")
        if (purRetArr != null) {
            for (i in 0 until purRetArr.length()) {
                val obj = purRetArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val origPurId = obj.optLong("originalPurchaseId", 0L)
                val retNum = obj.getString("returnNumber")
                val ts = obj.optLong("timestamp", 0L)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("prt", "$bSync|$id|$retNum|$ts")
                }
                purchaseReturns.add(
                    PurchaseReturn(
                        id = id,
                        businessId = bizId,
                        returnNumber = retNum,
                        originalPurchaseId = origPurId,
                        originalInvoiceNumber = obj.optString("originalInvoiceNumber", ""),
                        supplierId = if (obj.isNull("supplierId")) null else obj.optLong("supplierId"),
                        supplierName = obj.optString("supplierName", "Supplier"),
                        refundAmount = obj.optDouble("refundAmount", 0.0),
                        refundMode = obj.optString("refundMode", "Cash"),
                        reason = obj.optString("reason", ""),
                        itemsSummaryJson = obj.optString("itemsSummaryJson", "[]"),
                        timestamp = ts,
                        createdAt = obj.optLong("createdAt", ts),
                        updatedAt = obj.optLong("updatedAt", ts),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        originalPurchaseSyncId = obj.optString("originalPurchaseSyncId", "").ifBlank { purSyncById[origPurId].orEmpty() },
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", "")
                    )
                )
            }
        }

        // Parse Stock Movements
        val stockMovements = mutableListOf<StockMovement>()
        val movArr = root.optJSONArray("stockMovements")
        if (movArr != null) {
            for (i in 0 until movArr.length()) {
                val obj = movArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val prodId = obj.optLong("productId", 0L)
                val ts = obj.optLong("timestamp", 0L)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val pSync = obj.optString("productSyncId", "").ifBlank { prodSyncById[prodId].orEmpty() }
                val mType = obj.optString("movementType", StockMovement.TYPE_ADJUSTMENT_IN)
                val prevQty = obj.optInt("previousQty", 0)
                val newQty = obj.optInt("newQty", 0)
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("smv", "$bSync|$id|$pSync|$mType|$prevQty|$newQty|$ts")
                }
                stockMovements.add(
                    StockMovement(
                        id = id,
                        businessId = bizId,
                        productId = prodId,
                        productName = obj.optString("productName", ""),
                        movementType = mType,
                        previousQty = prevQty,
                        addedQty = obj.optInt("addedQty", 0),
                        deductedQty = obj.optInt("deductedQty", 0),
                        newQty = newQty,
                        unitCost = obj.optDouble("unitCost", 0.0),
                        referenceType = obj.optString("referenceType", ""),
                        referenceId = obj.optLong("referenceId", 0L),
                        note = obj.optString("note", ""),
                        timestamp = ts,
                        createdAt = obj.optLong("createdAt", ts),
                        updatedAt = obj.optLong("updatedAt", ts),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        productSyncId = pSync,
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", "")
                    )
                )
            }
        }

        // Parse Cash & Bank Accounts
        val cashBankAccounts = mutableListOf<CashBankAccount>()
        val accSyncById = mutableMapOf<Long, String>()
        val accArr = root.optJSONArray("cashBankAccounts")
        if (accArr != null) {
            for (i in 0 until accArr.length()) {
                val obj = accArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val accName = obj.getString("accountName")
                val accType = obj.optString("accountType", CashBankAccount.TYPE_CASH)
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("cba", "$bSync|$accType|${accName.trim().lowercase()}")
                }
                if (id > 0L) accSyncById[id] = syncId
                cashBankAccounts.add(
                    CashBankAccount(
                        id = id,
                        businessId = bizId,
                        accountName = accName,
                        accountType = accType,
                        bankName = obj.optString("bankName", ""),
                        accountNumber = obj.optString("accountNumber", ""),
                        openingBalance = obj.optDouble("openingBalance", 0.0),
                        currentBalance = obj.optDouble("currentBalance", 0.0),
                        isDefault = obj.optBoolean("isDefault", false),
                        createdAt = obj.optLong("createdAt", 0L),
                        updatedAt = obj.optLong("updatedAt", 0L),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", "")
                    )
                )
            }
        }

        // Parse Cash & Bank Transactions
        val cashBankTransactions = mutableListOf<CashBankTransaction>()
        val cbtArr = root.optJSONArray("cashBankTransactions")
        if (cbtArr != null) {
            for (i in 0 until cbtArr.length()) {
                val obj = cbtArr.getJSONObject(i)
                val id = obj.optLong("id", 0L)
                val bizId = obj.optLong("businessId", 1L)
                val accId = obj.optLong("accountId", 0L)
                val txType = obj.optString("txType", CashBankTransaction.TX_CASH_IN)
                val amount = obj.optDouble("amount", 0.0)
                val ts = obj.optLong("timestamp", 0L)
                val note = obj.optString("note", "")
                val bSync = obj.optString("businessSyncId", "").ifBlank { bizSyncById[bizId] ?: defaultBizSync }
                val aSync = obj.optString("accountSyncId", "").ifBlank { accSyncById[accId].orEmpty() }
                val syncId = obj.optString("syncId", "").trim().ifBlank {
                    deterministicSyncId("cbt", "$bSync|$id|$aSync|$txType|$amount|$ts|${note.trim()}")
                }
                cashBankTransactions.add(
                    CashBankTransaction(
                        id = id,
                        businessId = bizId,
                        accountId = accId,
                        accountName = obj.optString("accountName", ""),
                        txType = txType,
                        amount = amount,
                        balanceAfter = obj.optDouble("balanceAfter", 0.0),
                        isInternalTransfer = obj.optBoolean("isInternalTransfer", false),
                        counterAccountId = if (obj.isNull("counterAccountId")) null else obj.optLong("counterAccountId"),
                        referenceType = obj.optString("referenceType", ""),
                        referenceId = obj.optLong("referenceId", 0L),
                        note = note,
                        timestamp = ts,
                        createdAt = obj.optLong("createdAt", ts),
                        updatedAt = obj.optLong("updatedAt", ts),
                        revision = obj.optInt("revision", 1).coerceAtLeast(1),
                        syncId = syncId,
                        businessSyncId = bSync,
                        accountSyncId = aSync,
                        createdByDeviceId = obj.optString("createdByDeviceId", ""),
                        createdByDeviceName = obj.optString("createdByDeviceName", "Main Admin"),
                        createdByRole = obj.optString("createdByRole", "Owner"),
                        createdByUserId = obj.optString("createdByUserId", ""),
                        createdByUserName = obj.optString("createdByUserName", ""),
                        createdByGmail = obj.optString("createdByGmail", ""),
                        createdByDeviceModel = obj.optString("createdByDeviceModel", ""),
                        isDeleted = obj.optBoolean("isDeleted", false),
                        deletedByUserName = obj.optString("deletedByUserName", ""),
                        deletedByGmail = obj.optString("deletedByGmail", ""),
                        deletedByDeviceModel = obj.optString("deletedByDeviceModel", "")
                    )
                )
            }
        }

        // Parse Deletion Tombstones
        val deletionTombstones = mutableListOf<DeletionTombstone>()
        val tombArr = root.optJSONArray("deletionTombstones")
        if (tombArr != null) {
            for (i in 0 until tombArr.length()) {
                val obj = tombArr.optJSONObject(i) ?: continue
                val syncId = obj.optString("syncId", "").trim()
                val entityType = obj.optString("entityType", "").trim()
                if (syncId.isBlank() || entityType.isBlank()) continue
                val delAt = obj.optLong("deletedAt", 0L)
                deletionTombstones.add(
                    DeletionTombstone(
                        syncId = syncId,
                        entityType = entityType,
                        businessSyncId = obj.optString("businessSyncId", ""),
                        deletedByDeviceId = obj.optString("deletedByDeviceId", ""),
                        deletedByUserId = obj.optString("deletedByUserId", ""),
                        deletedByName = obj.optString("deletedByName", ""),
                        deletedAt = delAt,
                        updatedAt = obj.optLong("updatedAt", delAt),
                        expiresAt = obj.optLong("expiresAt", 0L)
                    )
                )
            }
        }

        return BackupContent(
            exportScope = exportScope,
            businessProfile = businessProfile,
            allBusinesses = allBusinesses,
            settings = settings,
            products = products,
            parties = parties,
            sales = sales,
            saleItems = saleItems,
            transactions = transactions,
            expenses = expenses,
            diaryEntries = diaryEntries,
            purchases = purchases,
            purchaseItems = purchaseItems,
            saleReturns = saleReturns,
            purchaseReturns = purchaseReturns,
            stockMovements = stockMovements,
            cashBankAccounts = cashBankAccounts,
            cashBankTransactions = cashBankTransactions,
            deletionTombstones = deletionTombstones,
            timestamp = root.optLong("backupTimestamp", System.currentTimeMillis())
        )
    }

    fun saveBackupFileToAppStorage(context: Context, json: String): File {
        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
        val fileName = "israr_business_backup_${dateFormat.format(Date())}.json"
        val backupsDir = File(context.filesDir, "backups")
        if (!backupsDir.exists()) {
            backupsDir.mkdirs()
        }
        val wrapped = BackupIntegrityHelper.wrapWithIntegrityEnvelope(json)
        val file = File(backupsDir, fileName)
        file.writeText(wrapped, Charsets.UTF_8)
        return file
    }

    fun listLocalSavedBackups(context: Context): List<File> {
        val backupsDir = File(context.filesDir, "backups")
        if (!backupsDir.exists()) return emptyList()
        return backupsDir.listFiles { f -> f.isFile && f.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun deleteLocalBackup(file: File): Boolean {
        return try {
            if (file.exists()) file.delete() else false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun writeToUri(context: Context, uri: Uri, content: String): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { os ->
                os.write(content.toByteArray(Charsets.UTF_8))
                os.flush()
            }
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun readFromUri(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                reader.readText()
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun saveBackupToPublicDownloads(
        context: Context,
        json: String,
        fileName: String = "IPKbizpro_Backup_${SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())}.json",
        subFolder: String = "IPKBIZPRO",
        replaceExisting: Boolean = false
    ): Result<String> {
        return try {
            val safeName = if (fileName.endsWith(".json", ignoreCase = true)) fileName else "$fileName.json"
            val cleanSub = subFolder.trim('/').ifBlank { "IPKBIZPRO" }
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = android.provider.MediaStore.Downloads.getContentUri(
                    android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
                )
                val relPath = "${android.os.Environment.DIRECTORY_DOWNLOADS}/$cleanSub"
                var existingUri: Uri? = null
                if (replaceExisting) {
                    try {
                        val proj = arrayOf(
                            android.provider.MediaStore.Downloads._ID,
                            android.provider.MediaStore.Downloads.RELATIVE_PATH
                        )
                        val sel = "${android.provider.MediaStore.Downloads.DISPLAY_NAME} = ?"
                        resolver.query(collection, proj, sel, arrayOf(safeName), null)?.use { c ->
                            val idCol = c.getColumnIndex(android.provider.MediaStore.Downloads._ID)
                            val relCol = c.getColumnIndex(android.provider.MediaStore.Downloads.RELATIVE_PATH)
                            while (c.moveToNext()) {
                                val rel = if (relCol >= 0) c.getString(relCol).orEmpty() else ""
                                if (rel.contains(cleanSub, ignoreCase = true) && idCol >= 0) {
                                    val id = c.getLong(idCol)
                                    existingUri = android.content.ContentUris.withAppendedId(collection, id)
                                    break
                                }
                            }
                        }
                    } catch (_: Exception) {}
                }

                if (existingUri != null) {
                    val wrote = try {
                        resolver.openOutputStream(existingUri!!, "wt")?.use { out ->
                            out.write(json.toByteArray(Charsets.UTF_8))
                            out.flush()
                        } != null
                    } catch (_: Exception) {
                        false
                    }
                    if (wrote) {
                        return Result.success("Download/$cleanSub/$safeName")
                    }
                    try { resolver.delete(existingUri!!, null, null) } catch (_: Exception) {}
                }

                val values = android.content.ContentValues().apply {
                    put(android.provider.MediaStore.Downloads.DISPLAY_NAME, safeName)
                    put(android.provider.MediaStore.Downloads.MIME_TYPE, "application/json")
                    put(android.provider.MediaStore.Downloads.RELATIVE_PATH, relPath)
                    put(android.provider.MediaStore.Downloads.IS_PENDING, 1)
                }
                val uri = resolver.insert(collection, values)
                    ?: return Result.failure(IllegalStateException("Could not create $relPath file"))
                val outStream = resolver.openOutputStream(uri)
                if (outStream == null) {
                    try { resolver.delete(uri, null, null) } catch (_: Exception) {}
                    return Result.failure(IllegalStateException("Could not write to $relPath"))
                }
                outStream.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
                values.clear()
                values.put(android.provider.MediaStore.Downloads.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
                Result.success("Download/$cleanSub/$safeName")
            } else {
                val fallbackDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), cleanSub).apply { mkdirs() }
                val target = File(fallbackDir, safeName)
                target.writeText(json, Charsets.UTF_8)
                Result.success("Download/$cleanSub/$safeName")
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun saveRollingAutoBackupToPublicDownloads(
        context: Context,
        json: String
    ): Result<String> {
        return saveBackupToPublicDownloads(
            context = context,
            json = json,
            fileName = "IPKBIZPRO_AutoBackup_Latest.json",
            subFolder = "IPKBIZPRO/Backup",
            replaceExisting = true
        )
    }

    fun listPublicDownloadsBackups(context: Context): List<PublicBackupFileEntry> {
        val entries = mutableListOf<PublicBackupFileEntry>()
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            try {
                val resolver = context.contentResolver
                val collection = android.provider.MediaStore.Downloads.getContentUri(
                    android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY
                )
                val proj = arrayOf(
                    android.provider.MediaStore.Downloads._ID,
                    android.provider.MediaStore.Downloads.DISPLAY_NAME,
                    android.provider.MediaStore.Downloads.RELATIVE_PATH,
                    android.provider.MediaStore.Downloads.SIZE,
                    android.provider.MediaStore.Downloads.DATE_MODIFIED
                )
                resolver.query(
                    collection,
                    proj,
                    null,
                    null,
                    "${android.provider.MediaStore.Downloads.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndex(android.provider.MediaStore.Downloads._ID)
                    val nameIdx = cursor.getColumnIndex(android.provider.MediaStore.Downloads.DISPLAY_NAME)
                    val relIdx = cursor.getColumnIndex(android.provider.MediaStore.Downloads.RELATIVE_PATH)
                    val sizeIdx = cursor.getColumnIndex(android.provider.MediaStore.Downloads.SIZE)
                    val modIdx = cursor.getColumnIndex(android.provider.MediaStore.Downloads.DATE_MODIFIED)
                    while (cursor.moveToNext()) {
                        val name = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                        val rel = if (relIdx >= 0) cursor.getString(relIdx).orEmpty() else ""
                        if (!name.endsWith(".json", ignoreCase = true)) continue
                        if (!rel.contains("IPKBIZPRO", ignoreCase = true) && !name.contains("IPKbizpro", ignoreCase = true)) continue
                        val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                        val size = if (sizeIdx >= 0) cursor.getLong(sizeIdx) else 0L
                        val modSec = if (modIdx >= 0) cursor.getLong(modIdx) else 0L
                        val uri = android.content.ContentUris.withAppendedId(collection, id)
                        entries.add(
                            PublicBackupFileEntry(
                                displayName = name,
                                relativePath = rel.ifBlank { "Download/IPKBIZPRO/" },
                                sizeBytes = size,
                                lastModifiedMillis = modSec * 1000L,
                                uri = uri
                            )
                        )
                    }
                }
            } catch (_: Exception) {
            }
        }
        // Also scan legacy app external Downloads/IPKBIZPRO folders if present
        listOf("IPKBIZPRO", "IPKBIZPRO/Backup", "IPKbizpro").forEach { sub ->
            val dir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS), sub)
            if (dir.exists() && dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.name.endsWith(".json", ignoreCase = true) }
                    ?.forEach { file ->
                        if (entries.none { it.displayName == file.name && it.sizeBytes == file.length() }) {
                            entries.add(
                                PublicBackupFileEntry(
                                    displayName = file.name,
                                    relativePath = "Download/$sub/",
                                    sizeBytes = file.length(),
                                    lastModifiedMillis = file.lastModified(),
                                    localFile = file
                                )
                            )
                        }
                    }
            }
        }
        return entries.sortedByDescending { it.lastModifiedMillis }.take(15)
    }

    fun readPublicBackupEntry(context: Context, entry: PublicBackupFileEntry): String? {
        return try {
            when {
                entry.uri != null -> readFromUri(context, entry.uri)
                entry.localFile != null && entry.localFile.exists() -> entry.localFile.readText(Charsets.UTF_8)
                else -> null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun shareToDriveOrGmail(context: Context, json: String, shopName: String = "Israr Business") {
        try {
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
            val dateLabel = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date())
            val fileName = "israr_business_backup_${dateFormat.format(Date())}.json"

            // Save in cacheDir for clean sharing
            val shareDir = File(context.cacheDir, "shared_backups")
            if (!shareDir.exists()) shareDir.mkdirs()
            val file = File(shareDir, fileName)
            file.writeText(json)

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "$shopName - Cloud Backup ($dateLabel)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "📦 $shopName Database Backup\n" +
                            "Date: $dateLabel\n\n" +
                            "How to save to Cloud:\n" +
                            "1. Select 'Save to Drive' to store this backup on Google Drive.\n" +
                            "2. Or select 'Gmail' to send this backup file to your email address.\n\n" +
                            "You can restore this backup anytime in the app from Google Drive or Downloads."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Google Drive / Gmail کلاؤڈ بیک اپ")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            // Fallback to text share
            shareBackup(context, json)
        }
    }

    fun shareLaptopHtmlToDriveOrGmail(context: Context, html: String, shopName: String = "Israr Business") {
        try {
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
            val dateLabel = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
            val fileName = "israr_business_laptop_${dateFormat.format(Date())}.html"

            val shareDir = File(context.cacheDir, "shared_dashboards")
            if (!shareDir.exists()) shareDir.mkdirs()
            val file = File(shareDir, fileName)
            file.writeText(html)

            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.provider",
                file
            )

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/html"
                putExtra(Intent.EXTRA_STREAM, contentUri)
                putExtra(Intent.EXTRA_SUBJECT, "$shopName - Laptop Web Dashboard ($dateLabel)")
                putExtra(
                    Intent.EXTRA_TEXT,
                    "💻 $shopName Laptop/PC Dashboard file.\n" +
                            "Save to Drive or Email to your Gmail to open on your computer browser (Chrome/Edge)."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            val chooser = Intent.createChooser(shareIntent, "Send Laptop Dashboard (Google Drive / Gmail)")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
            shareBackup(context, html, "israr_business_laptop_dashboard.html")
        }
    }

    fun shareBackup(context: Context, json: String, fileName: String = "israr_business_backup.json") {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Israr Business - Offline Backup Data")
                putExtra(Intent.EXTRA_TEXT, json)
            }
            val chooser = Intent.createChooser(shareIntent, "Share / Save Backup via")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun generateLaptopWebDashboard(content: BackupContent): String {
        val activeProducts = content.products.filter { !it.isDeleted }
        val activeParties = content.parties.filter { !it.isDeleted }
        val activeSales = content.sales.filter { !it.isDeleted }
        val activeExpenses = content.expenses.filter { !it.isDeleted }
        val json = generateBackupJson(content)
        val s = content.settings
        val currency = s.currencySymbol

        return """
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>${s.shopName} - Laptop & PC Dashboard</title>
    <style>
        :root {
            --primary: #1E3A8A;
            --primary-light: #DBEAFE;
            --emerald: #059669;
            --crimson: #DC2626;
            --amber: #D97706;
            --bg: #F8FAFC;
            --surface: #FFFFFF;
            --text: #0F172A;
            --border: #E2E8F0;
        }
        * { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; }
        body { background: var(--bg); color: var(--text); padding: 20px; }
        .header { background: var(--primary); color: white; padding: 20px 30px; border-radius: 14px; display: flex; justify-content: space-between; align-items: center; margin-bottom: 24px; box-shadow: 0 4px 12px rgba(30,58,138,0.15); }
        .stats-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 16px; margin-bottom: 24px; }
        .stat-card { background: var(--surface); padding: 18px; border-radius: 12px; border: 1px solid var(--border); box-shadow: 0 2px 6px rgba(0,0,0,0.04); }
        .stat-title { font-size: 13px; color: #64748B; font-weight: 600; margin-bottom: 6px; }
        .stat-value { font-size: 24px; font-weight: 700; }
        .tabs { display: flex; gap: 8px; margin-bottom: 20px; border-bottom: 2px solid var(--border); padding-bottom: 8px; }
        .tab-btn { background: none; border: none; padding: 10px 20px; font-size: 15px; font-weight: 600; cursor: pointer; border-radius: 8px; color: #64748B; }
        .tab-btn.active { background: var(--primary-light); color: var(--primary); }
        .content-section { background: var(--surface); border-radius: 14px; padding: 24px; border: 1px solid var(--border); }
        table { width: 100%; border-collapse: collapse; margin-top: 14px; }
        th, td { padding: 12px 14px; text-align: left; border-bottom: 1px solid var(--border); }
        th { background: #F1F5F9; font-size: 13px; color: #475569; }
        .badge { display: inline-block; padding: 4px 8px; border-radius: 6px; font-size: 12px; font-weight: 600; }
        .badge-green { background: #D1FAE5; color: #065F46; }
        .badge-red { background: #FEE2E2; color: #991B1B; }
        .btn { background: var(--primary); color: white; border: none; padding: 10px 18px; border-radius: 8px; cursor: pointer; font-weight: 600; font-size: 14px; }
        .btn-emerald { background: var(--emerald); }
        .search-box { width: 100%; max-width: 380px; padding: 10px 14px; border-radius: 8px; border: 1px solid var(--border); font-size: 14px; margin-bottom: 14px; }
        @media print { .header, .tabs, .search-box, .btn { display: none; } body { padding: 0; background: white; } }
    </style>
</head>
<body>
    <div class="header">
        <div>
            <h1>${s.shopName}</h1>
            <p>Proprietor: ${s.ownerName} | Ph: ${s.phone} | ${s.address}</p>
        </div>
        <div>
            <button class="btn btn-emerald" onclick="window.print()">🖨️ Print Report</button>
            <button class="btn" onclick="exportDataJson()">💾 Export Data JSON</button>
        </div>
    </div>

    <div class="stats-grid">
        <div class="stat-card">
            <div class="stat-title">Total Products in Stock</div>
            <div class="stat-value" id="total-prods">${activeProducts.size} Items</div>
        </div>
        <div class="stat-card">
            <div class="stat-title">Total Customer Khata (Lena Hai)</div>
            <div class="stat-value" style="color: var(--crimson);">${currency} ${String.format(Locale.US, "%.0f", activeParties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0 }.sumOf { it.currentBalance })}</div>
        </div>
        <div class="stat-card">
            <div class="stat-title">Total Supplier Khata (Dena Hai)</div>
            <div class="stat-value" style="color: var(--amber);">${currency} ${String.format(Locale.US, "%.0f", activeParties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && it.currentBalance > 0 }.sumOf { it.currentBalance })}</div>
        </div>
        <div class="stat-card">
            <div class="stat-title">Total Invoices Generated</div>
            <div class="stat-value" style="color: var(--emerald);">${activeSales.size} Bills</div>
        </div>
    </div>

    <div class="tabs">
        <button class="tab-btn active" onclick="showTab('stock')">📦 Stock & Inventory</button>
        <button class="tab-btn" onclick="showTab('sales')">🧾 Sales Invoices</button>
        <button class="tab-btn" onclick="showTab('khata')">👥 Khata (Udhari Ledger)</button>
        <button class="tab-btn" onclick="showTab('expenses')">💸 Shop Expenses</button>
    </div>

    <!-- Stock Section -->
    <div id="section-stock" class="content-section">
        <h2>Stock & Inventory Catalog</h2>
        <input type="text" class="search-box" id="stock-search" onkeyup="filterStock()" placeholder="Search product name or category...">
        <table id="stock-table">
            <thead>
                <tr>
                    <th>Item Name</th>
                    <th>Category</th>
                    <th>Purchase Price</th>
                    <th>Sale Price</th>
                    <th>Stock Qty</th>
                    <th>Status</th>
                </tr>
            </thead>
            <tbody>
                ${activeProducts.joinToString("") { p ->
                    """
                    <tr>
                        <td><strong>${p.name}</strong></td>
                        <td>${p.category}</td>
                        <td>$currency ${p.purchasePrice}</td>
                        <td><strong>$currency ${p.salePrice}</strong></td>
                        <td>${p.stockQuantity} ${p.unit}</td>
                        <td><span class="badge ${if (p.isLowStock) "badge-red" else "badge-green"}">${if (p.isLowStock) "Low Stock" else "In Stock"}</span></td>
                    </tr>
                    """
                }}
            </tbody>
        </table>
    </div>

    <!-- Sales Section -->
    <div id="section-sales" class="content-section" style="display: none;">
        <h2>Sales Invoices & Transactions</h2>
        <table>
            <thead>
                <tr>
                    <th>Bill #</th>
                    <th>Customer</th>
                    <th>Date</th>
                    <th>Subtotal</th>
                    <th>Grand Total</th>
                    <th>Status</th>
                </tr>
            </thead>
            <tbody>
                ${activeSales.joinToString("") { s ->
                    """
                    <tr>
                        <td><strong>${s.invoiceNumber}</strong></td>
                        <td>${s.customerName}</td>
                        <td>${SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.getDefault()).format(Date(s.timestamp))}</td>
                        <td>$currency ${s.subtotal}</td>
                        <td><strong>$currency ${s.grandTotal}</strong></td>
                        <td><span class="badge ${if (s.dueAmount > 0) "badge-red" else "badge-green"}">${s.paymentStatus}</span></td>
                    </tr>
                    """
                }}
            </tbody>
        </table>
    </div>

    <!-- Khata Section -->
    <div id="section-khata" class="content-section" style="display: none;">
        <h2>Khata (Customer & Supplier Ledger)</h2>
        <table>
            <thead>
                <tr>
                    <th>Party Name</th>
                    <th>Type</th>
                    <th>Contact Phone</th>
                    <th>Current Balance</th>
                    <th>Status</th>
                </tr>
            </thead>
            <tbody>
                ${activeParties.joinToString("") { party ->
                    """
                    <tr>
                        <td><strong>${party.name}</strong></td>
                        <td>${party.partyType}</td>
                        <td>${party.phone}</td>
                        <td><strong>$currency ${party.currentBalance}</strong></td>
                        <td><span class="badge ${if (party.currentBalance > 0) "badge-red" else "badge-green"}">${if (party.currentBalance > 0) "Pending" else "Cleared"}</span></td>
                    </tr>
                    """
                }}
            </tbody>
        </table>
    </div>

    <!-- Expenses Section -->
    <div id="section-expenses" class="content-section" style="display: none;">
        <h2>Shop Operating Expenses</h2>
        <table>
            <thead>
                <tr>
                    <th>Category</th>
                    <th>Note</th>
                    <th>Date</th>
                    <th>Amount</th>
                </tr>
            </thead>
            <tbody>
                ${activeExpenses.joinToString("") { exp ->
                    """
                    <tr>
                        <td><strong>${exp.category}</strong></td>
                        <td>${exp.note}</td>
                        <td>${SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(exp.timestamp))}</td>
                        <td style="color: var(--crimson); font-weight: 700;">$currency ${exp.amount}</td>
                    </tr>
                    """
                }}
            </tbody>
        </table>
    </div>

    <script>
        const rawData = $json;

        function showTab(tabName) {
            document.querySelectorAll('.content-section').forEach(el => el.style.display = 'none');
            document.querySelectorAll('.tab-btn').forEach(el => el.classList.remove('active'));
            document.getElementById('section-' + tabName).style.display = 'block';
            event.target.classList.add('active');
        }

        function filterStock() {
            const query = document.getElementById('stock-search').value.toLowerCase();
            const rows = document.querySelectorAll('#stock-table tbody tr');
            rows.forEach(row => {
                const text = row.innerText.toLowerCase();
                row.style.display = text.includes(query) ? '' : 'none';
            });
        }

        function exportDataJson() {
            const dataStr = "data:text/json;charset=utf-8," + encodeURIComponent(JSON.stringify(rawData, null, 2));
            const dlAnchor = document.createElement('a');
            dlAnchor.setAttribute("href", dataStr);
            dlAnchor.setAttribute("download", "israr_business_backup.json");
            dlAnchor.click();
        }
    </script>
</body>
</html>
        """.trimIndent()
    }
}
