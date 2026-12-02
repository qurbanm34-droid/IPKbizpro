package com.example.data.cloud

import androidx.annotation.Keep
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.CustomerParty
import com.example.data.entity.DeletionTombstone
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.SyncStatus
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import org.json.JSONArray
import org.json.JSONObject

fun sanitizeFirestoreId(raw: String, prefix: String = "id"): String {
    val cleaned = raw.trim().replace(Regex("[^a-zA-Z0-9_\\-]"), "_").trim('_')
    val base = if (cleaned.isBlank()) "${prefix}_default" else cleaned
    return base.take(120)
}

internal fun safeFinite(value: Double): Double = if (value.isFinite()) value else 0.0
internal fun safeNonNeg(value: Double): Double = if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0

internal fun truncateUtf8(raw: String, maxBytes: Int): String {
    if (maxBytes <= 0 || raw.isEmpty()) return ""
    if (raw.toByteArray(Charsets.UTF_8).size <= maxBytes) return raw
    val sb = StringBuilder(raw.length)
    var used = 0
    var i = 0
    while (i < raw.length) {
        val cp = raw.codePointAt(i)
        val charCount = Character.charCount(cp)
        val seg = raw.substring(i, i + charCount)
        val bLen = seg.toByteArray(Charsets.UTF_8).size
        if (used + bLen > maxBytes) break
        sb.append(seg)
        used += bLen
        i += charCount
    }
    return sb.toString()
}

@Keep
@IgnoreExtraProperties
data class CloudWorkspace(
    val ownerUid: String = "",
    val ownerEmail: String = "",
    val ownerPhone: String = "",
    val ownerName: String = "",
    val adminDeviceId: String = "",
    val businessName: String = "",
    val memberUids: List<String> = emptyList(),
    val memberRoles: Map<String, String> = emptyMap(),
    val restoreUids: List<String> = emptyList(),
    val permanentDeleteUids: List<String> = emptyList(),
    val activeInviteToken: String = "",
    val minRequiredVersionCode: Int = 1,
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.3",
    val forceUpdate: Boolean = false,
    val updateMessage: String = "",
    val updateDownloadUrl: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPhoneDirectoryEntry(
    val workspaceId: String = "",
    val ownerUid: String = "",
    val businessName: String = "",
    val ownerName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudQrInvite(
    val workspaceId: String = "",
    val adminUid: String = "",
    val businessName: String = "",
    val grantedPermission: String = "READ_WRITE",
    val mode: String = "QR",
    val used: Boolean = false,
    val claimedByUid: String = "",
    val expiresAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudWorkspaceDevice(
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceRole: String = "SECONDARY_DEVICE",
    val permissionMode: String = "READ_WRITE",
    val phoneNumber: String = "",
    val model: String = "",
    val userName: String = "",
    val userGmail: String = "",
    val ownerUid: String = "",
    val active: Boolean = true,
    val linkedAtMillis: Long = 0L,
    val lastActiveAtMillis: Long = 0L,
    val adminUid: String = "",
    val memberUids: List<String> = emptyList(),
    val canRestoreDeleted: Boolean = false,
    val canPermanentDelete: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CloudPairingRequest(
    val requestId: String = "",
    val workspaceId: String = "",
    val adminUid: String = "",
    val requesterUid: String = "",
    val deviceId: String = "",
    val deviceName: String = "",
    val deviceModel: String = "",
    val phoneNumber: String = "",
    val requestedRole: String = "",
    val status: String = "PENDING",
    val grantedPermission: String = "READ_WRITE",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class CloudSyncState {
    OFFLINE,
    SYNCING,
    SYNCED,
    FAILED,
    LOCAL_ONLY
}

data class RedeemedInviteInfo(
    val workspaceId: String,
    val adminUid: String,
    val ownerPhone: String,
    val ownerName: String,
    val businessName: String,
    val grantedPermission: String,
    val deviceId: String,
    val deviceName: String,
    val businessSyncId: String = ""
)

object CloudMapper {
    private val estBehavior = DocumentSnapshot.ServerTimestampBehavior.ESTIMATE

    fun businessToMap(
        biz: BusinessProfile,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(biz.syncId, "biz"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "name" to truncateUtf8(biz.name.trim().ifBlank { "Business" }, 150),
            "ownerName" to truncateUtf8(biz.ownerName.trim(), 120),
            "phone" to truncateUtf8(biz.phone.trim(), 40),
            "address" to truncateUtf8(biz.address.trim(), 300),
            "businessType" to truncateUtf8(biz.businessType.trim(), 100),
            "currencySymbol" to truncateUtf8(biz.currencySymbol.trim().ifBlank { "Rs" }, 16),
            "taxEnabled" to biz.isTaxEnabled,
            "taxRatePercent" to safeNonNeg(biz.taxRatePercent),
            "invoiceFooter" to truncateUtf8(biz.invoiceFooter.trim(), 300),
            "revision" to biz.revision,
            "createdByDeviceId" to biz.createdByDeviceId.trim().take(128),
            "createdByUserId" to biz.createdByUserId.trim().take(128),
            "createdByUserName" to biz.createdByUserName.trim().take(120),
            "createdByGmail" to biz.createdByGmail.trim().take(200),
            "createdByDeviceModel" to biz.createdByDeviceModel.trim().take(120),
            "deleted" to biz.isDeleted,
            "deletedByDeviceId" to biz.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to biz.deletedByDeviceName.trim().take(120),
            "deletedByRole" to biz.deletedByRole.trim().take(80),
            "deletedByUserName" to biz.deletedByUserName.trim().take(120),
            "deletedByGmail" to biz.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to biz.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to biz.deletedAt,
            "clientUpdatedAtMillis" to biz.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToBusiness(doc: DocumentSnapshot): BusinessProfile? {
        val syncId = doc.getString("syncId") ?: return null
        return BusinessProfile(
            id = 0,
            name = doc.getString("name") ?: "Business",
            ownerName = doc.getString("ownerName") ?: "",
            phone = doc.getString("phone") ?: "",
            address = doc.getString("address") ?: "",
            businessType = doc.getString("businessType") ?: "General Store",
            currencySymbol = doc.getString("currencySymbol") ?: "Rs",
            isTaxEnabled = doc.getBoolean("taxEnabled") ?: false,
            taxRatePercent = doc.getDouble("taxRatePercent") ?: 0.0,
            invoiceFooter = doc.getString("invoiceFooter") ?: "",
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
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

    fun productToMap(
        item: ProductItem,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(item.syncId, "prd"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(item.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "name" to truncateUtf8(item.name.trim().ifBlank { "Product" }, 200),
            "category" to truncateUtf8(item.category.trim(), 100),
            "barcode" to truncateUtf8(item.barcode.trim(), 100),
            "purchasePrice" to safeFinite(item.purchasePrice),
            "salePrice" to safeNonNeg(item.salePrice),
            "stockQuantity" to item.stockQuantity,
            "lowStockAlert" to item.lowStockAlert,
            "unit" to truncateUtf8(item.unit.trim(), 40),
            "stockListName" to truncateUtf8(item.stockListName.trim().ifBlank { "Main Stock" }, 100),
            "revision" to item.revision,
            "createdByDeviceId" to item.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to item.createdByDeviceName.trim().take(120),
            "createdByRole" to item.createdByRole.trim().take(80),
            "createdByUserId" to item.createdByUserId.trim().take(128),
            "createdByUserName" to item.createdByUserName.trim().take(120),
            "createdByGmail" to item.createdByGmail.trim().take(200),
            "createdByDeviceModel" to item.createdByDeviceModel.trim().take(120),
            "deleted" to item.isDeleted,
            "deletedByDeviceId" to item.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to item.deletedByDeviceName.trim().take(120),
            "deletedByRole" to item.deletedByRole.trim().take(80),
            "deletedByUserName" to item.deletedByUserName.trim().take(120),
            "deletedByGmail" to item.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to item.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to item.deletedAt,
            "clientUpdatedAtMillis" to item.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToProduct(doc: DocumentSnapshot): ProductItem? {
        val syncId = doc.getString("syncId") ?: return null
        return ProductItem(
            id = 0,
            businessId = 1L,
            name = doc.getString("name") ?: "",
            category = doc.getString("category") ?: "General",
            barcode = doc.getString("barcode") ?: "",
            purchasePrice = doc.getDouble("purchasePrice") ?: 0.0,
            salePrice = doc.getDouble("salePrice") ?: 0.0,
            stockQuantity = (doc.getLong("stockQuantity") ?: 0L).toInt(),
            lowStockAlert = (doc.getLong("lowStockAlert") ?: 5L).toInt(),
            unit = doc.getString("unit") ?: "pcs",
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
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
            deletedAt = doc.getLong("deletedAtMillis") ?: 0L,
            stockListName = doc.getString("stockListName")?.ifBlank { "Main Stock" } ?: "Main Stock"
        )
    }

    fun partyToMap(
        party: CustomerParty,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(party.syncId, "pty"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(party.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "name" to truncateUtf8(party.name.trim().ifBlank { "Party" }, 150),
            "phone" to truncateUtf8(party.phone.trim(), 40),
            "address" to truncateUtf8(party.address.trim(), 300),
            "partyType" to if (party.partyType == CustomerParty.PARTY_TYPE_SUPPLIER) CustomerParty.PARTY_TYPE_SUPPLIER else CustomerParty.PARTY_TYPE_CUSTOMER,
            "currentBalance" to safeFinite(party.currentBalance),
            "lastTransactionDateMillis" to party.lastTransactionDate,
            "revision" to party.revision,
            "createdByDeviceId" to party.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to party.createdByDeviceName.trim().take(120),
            "createdByRole" to party.createdByRole.trim().take(80),
            "createdByUserId" to party.createdByUserId.trim().take(128),
            "createdByUserName" to party.createdByUserName.trim().take(120),
            "createdByGmail" to party.createdByGmail.trim().take(200),
            "createdByDeviceModel" to party.createdByDeviceModel.trim().take(120),
            "deleted" to party.isDeleted,
            "deletedByDeviceId" to party.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to party.deletedByDeviceName.trim().take(120),
            "deletedByRole" to party.deletedByRole.trim().take(80),
            "deletedByUserName" to party.deletedByUserName.trim().take(120),
            "deletedByGmail" to party.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to party.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to party.deletedAt,
            "clientUpdatedAtMillis" to party.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToParty(doc: DocumentSnapshot): CustomerParty? {
        val syncId = doc.getString("syncId") ?: return null
        return CustomerParty(
            id = 0,
            businessId = 1L,
            name = doc.getString("name") ?: "",
            phone = doc.getString("phone") ?: "",
            address = doc.getString("address") ?: "",
            partyType = doc.getString("partyType") ?: CustomerParty.PARTY_TYPE_CUSTOMER,
            currentBalance = doc.getDouble("currentBalance") ?: 0.0,
            lastTransactionDate = doc.getLong("lastTransactionDateMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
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

    fun khataTxToMap(
        tx: KhataTransaction,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(tx.syncId, "ktx"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(tx.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "partySyncId" to sanitizeFirestoreId(tx.partySyncId.ifBlank { "pty_${tx.partyId}" }, "pty"),
            "partyName" to truncateUtf8(tx.partyName.trim().ifBlank { "Party" }, 150),
            "partyType" to truncateUtf8(tx.partyType.trim(), 40),
            "transactionType" to if (tx.transactionType == KhataTransaction.TYPE_RECEIVED_PAYMENT) KhataTransaction.TYPE_RECEIVED_PAYMENT else KhataTransaction.TYPE_GAVE_CREDIT,
            "amount" to safeNonNeg(tx.amount),
            "balanceAfter" to safeFinite(tx.balanceAfter),
            "note" to truncateUtf8(tx.note.trim(), 500),
            "timestampMillis" to tx.timestamp,
            "revision" to tx.revision,
            "createdByDeviceId" to tx.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to tx.createdByDeviceName.trim().take(120),
            "createdByRole" to tx.createdByRole.trim().take(80),
            "createdByUserId" to tx.createdByUserId.trim().take(128),
            "createdByUserName" to tx.createdByUserName.trim().take(120),
            "createdByGmail" to tx.createdByGmail.trim().take(200),
            "createdByDeviceModel" to tx.createdByDeviceModel.trim().take(120),
            "collectedByLabel" to tx.collectedByLabel.trim().take(120),
            "deleted" to tx.isDeleted,
            "deletedByDeviceId" to tx.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to tx.deletedByDeviceName.trim().take(120),
            "deletedByRole" to tx.deletedByRole.trim().take(80),
            "deletedByUserName" to tx.deletedByUserName.trim().take(120),
            "deletedByGmail" to tx.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to tx.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to tx.deletedAt,
            "clientUpdatedAtMillis" to tx.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToKhataTx(doc: DocumentSnapshot): KhataTransaction? {
        val syncId = doc.getString("syncId") ?: return null
        return KhataTransaction(
            id = 0,
            businessId = 1L,
            partyId = 0L,
            partyName = doc.getString("partyName") ?: "",
            partyType = doc.getString("partyType") ?: CustomerParty.PARTY_TYPE_CUSTOMER,
            transactionType = doc.getString("transactionType") ?: KhataTransaction.TYPE_GAVE_CREDIT,
            amount = doc.getDouble("amount") ?: 0.0,
            balanceAfter = doc.getDouble("balanceAfter") ?: 0.0,
            referenceInvoiceId = null,
            note = doc.getString("note") ?: "",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            partySyncId = doc.getString("partySyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
            revision = (doc.getLong("revision") ?: 1L).toInt().coerceAtLeast(1),
            createdByDeviceId = doc.getString("createdByDeviceId") ?: "",
            createdByDeviceName = doc.getString("createdByDeviceName") ?: "Main Admin",
            createdByRole = doc.getString("createdByRole") ?: "Main Admin",
            createdByUserId = doc.getString("createdByUserId") ?: "",
            createdByUserName = doc.getString("createdByUserName") ?: "",
            createdByGmail = doc.getString("createdByGmail") ?: "",
            createdByDeviceModel = doc.getString("createdByDeviceModel") ?: "",
            collectedByLabel = doc.getString("collectedByLabel") ?: "",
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

    fun saleToMap(
        sale: SaleInvoice,
        items: List<SaleInvoiceItem>,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val arr = JSONArray()
        items.forEach { it ->
            arr.put(
                JSONObject().apply {
                    put("productName", it.productName)
                    put("quantity", it.quantity)
                    put("purchasePrice", it.purchasePrice)
                    put("salePrice", it.salePrice)
                    put("totalPrice", it.totalPrice)
                }
            )
        }
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(sale.syncId, "sal"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(sale.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "invoiceNumber" to truncateUtf8(sale.invoiceNumber.trim().ifBlank { "INV-1" }, 80),
            "customerSyncId" to sale.customerSyncId.trim().take(128),
            "customerName" to truncateUtf8(sale.customerName.trim(), 150),
            "subtotal" to safeFinite(sale.subtotal),
            "discountAmount" to safeFinite(sale.discountAmount),
            "taxAmount" to safeFinite(sale.taxAmount),
            "grandTotal" to safeNonNeg(sale.grandTotal),
            "paymentStatus" to truncateUtf8(sale.paymentStatus.trim(), 60),
            "paidAmount" to safeFinite(sale.paidAmount),
            "dueAmount" to safeFinite(sale.dueAmount),
            "timestampMillis" to sale.timestamp,
            "note" to truncateUtf8(sale.note.trim(), 500),
            "itemsSummaryJson" to truncateUtf8(arr.toString(), 49000),
            "revision" to sale.revision,
            "createdByDeviceId" to sale.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to sale.createdByDeviceName.trim().take(120),
            "createdByRole" to sale.createdByRole.trim().take(80),
            "createdByUserId" to sale.createdByUserId.trim().take(128),
            "createdByUserName" to sale.createdByUserName.trim().take(120),
            "createdByGmail" to sale.createdByGmail.trim().take(200),
            "createdByDeviceModel" to sale.createdByDeviceModel.trim().take(120),
            "deleted" to sale.isDeleted,
            "deletedByDeviceId" to sale.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to sale.deletedByDeviceName.trim().take(120),
            "deletedByRole" to sale.deletedByRole.trim().take(80),
            "deletedByUserName" to sale.deletedByUserName.trim().take(120),
            "deletedByGmail" to sale.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to sale.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to sale.deletedAt,
            "clientUpdatedAtMillis" to sale.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToSaleAndItems(doc: DocumentSnapshot): Pair<SaleInvoice, List<SaleInvoiceItem>>? {
        val syncId = doc.getString("syncId") ?: return null
        val sale = SaleInvoice(
            id = 0,
            businessId = 1L,
            invoiceNumber = doc.getString("invoiceNumber") ?: "INV",
            customerId = null,
            customerName = doc.getString("customerName") ?: "Walk-in Customer",
            subtotal = doc.getDouble("subtotal") ?: 0.0,
            discountAmount = doc.getDouble("discountAmount") ?: 0.0,
            taxAmount = doc.getDouble("taxAmount") ?: 0.0,
            grandTotal = doc.getDouble("grandTotal") ?: 0.0,
            paymentStatus = doc.getString("paymentStatus") ?: SaleInvoice.STATUS_PAID_CASH,
            paidAmount = doc.getDouble("paidAmount") ?: 0.0,
            dueAmount = doc.getDouble("dueAmount") ?: 0.0,
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            note = doc.getString("note") ?: "",
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            customerSyncId = doc.getString("customerSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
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
        val items = mutableListOf<SaleInvoiceItem>()
        val itemsJson = doc.getString("itemsSummaryJson") ?: "[]"
        try {
            val arr = JSONArray(itemsJson)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                items.add(
                    SaleInvoiceItem(
                        saleId = 0,
                        productId = null,
                        productName = obj.optString("productName", "Item"),
                        quantity = obj.optInt("quantity", 1),
                        purchasePrice = obj.optDouble("purchasePrice", 0.0),
                        salePrice = obj.optDouble("salePrice", 0.0),
                        totalPrice = obj.optDouble("totalPrice", 0.0),
                        saleSyncId = syncId
                    )
                )
            }
        } catch (_: Exception) {}
        return Pair(sale, items)
    }

    fun expenseToMap(
        exp: BusinessExpense,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(exp.syncId, "exp"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "businessSyncId" to sanitizeFirestoreId(exp.businessSyncId.ifBlank { "biz_default" }, "biz"),
            "amount" to safeNonNeg(exp.amount),
            "category" to truncateUtf8(exp.category.trim().ifBlank { "Misc" }, 100),
            "note" to truncateUtf8(exp.note.trim(), 500),
            "timestampMillis" to exp.timestamp,
            "revision" to exp.revision,
            "createdByDeviceId" to exp.createdByDeviceId.trim().take(128),
            "createdByDeviceName" to exp.createdByDeviceName.trim().take(120),
            "createdByRole" to exp.createdByRole.trim().take(80),
            "createdByUserId" to exp.createdByUserId.trim().take(128),
            "createdByUserName" to exp.createdByUserName.trim().take(120),
            "createdByGmail" to exp.createdByGmail.trim().take(200),
            "createdByDeviceModel" to exp.createdByDeviceModel.trim().take(120),
            "deleted" to exp.isDeleted,
            "deletedByDeviceId" to exp.deletedByDeviceId.trim().take(128),
            "deletedByDeviceName" to exp.deletedByDeviceName.trim().take(120),
            "deletedByRole" to exp.deletedByRole.trim().take(80),
            "deletedByUserName" to exp.deletedByUserName.trim().take(120),
            "deletedByGmail" to exp.deletedByGmail.trim().take(200),
            "deletedByDeviceModel" to exp.deletedByDeviceModel.trim().take(120),
            "deletedAtMillis" to exp.deletedAt,
            "clientUpdatedAtMillis" to exp.updatedAt,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToExpense(doc: DocumentSnapshot): BusinessExpense? {
        val syncId = doc.getString("syncId") ?: return null
        return BusinessExpense(
            id = 0,
            businessId = 1L,
            amount = doc.getDouble("amount") ?: 0.0,
            category = doc.getString("category") ?: "Misc",
            note = doc.getString("note") ?: "",
            timestamp = doc.getLong("timestampMillis") ?: System.currentTimeMillis(),
            createdAt = doc.getTimestamp("createdAt", estBehavior)?.toDate()?.time ?: System.currentTimeMillis(),
            syncId = syncId,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            syncStatus = SyncStatus.SYNCED,
            updatedAt = doc.getLong("clientUpdatedAtMillis") ?: System.currentTimeMillis(),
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

    fun tombstoneToMap(
        t: DeletionTombstone,
        workspaceId: String,
        adminUid: String,
        memberUids: List<String>,
        includeCreatedAt: Boolean
    ): Map<String, Any> {
        val m = mutableMapOf<String, Any>(
            "syncId" to sanitizeFirestoreId(t.syncId, "tmb"),
            "workspaceId" to sanitizeFirestoreId(workspaceId, "ws"),
            "adminUid" to adminUid,
            "memberUids" to memberUids,
            "entityType" to t.entityType.trim().take(48),
            "businessSyncId" to t.businessSyncId.trim().take(128),
            "deletedAtMillis" to t.deletedAt,
            "deletedByDeviceId" to t.deletedByDeviceId.trim().take(128),
            "deletedByUserId" to t.deletedByUserId.trim().take(128),
            "deletedByUserName" to t.deletedByName.trim().take(120),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        if (includeCreatedAt) m["createdAt"] = FieldValue.serverTimestamp()
        return m
    }

    fun docToTombstone(doc: DocumentSnapshot): DeletionTombstone? {
        val syncId = doc.getString("syncId") ?: return null
        val entityType = doc.getString("entityType") ?: return null
        val deletedAt = doc.getLong("deletedAtMillis") ?: System.currentTimeMillis()
        return DeletionTombstone(
            syncId = syncId,
            entityType = entityType,
            businessSyncId = doc.getString("businessSyncId") ?: "",
            deletedByDeviceId = doc.getString("deletedByDeviceId") ?: "",
            deletedByUserId = doc.getString("deletedByUserId") ?: "",
            deletedByName = doc.getString("deletedByUserName") ?: doc.getString("deletedByName") ?: "",
            deletedAt = deletedAt,
            updatedAt = deletedAt,
            syncStatus = SyncStatus.SYNCED
        )
    }
}

/**
 * Deterministic JSON encoder/decoder for storing cloud snapshots inside `sync_conflicts`
 * so the user can inspect and apply "Keep Mine" or "Use Cloud" without reflection issues.
 */
object CloudConflictCodec {

    fun encodeBusiness(b: BusinessProfile): String = JSONObject().apply {
        put("name", b.name)
        put("ownerName", b.ownerName)
        put("phone", b.phone)
        put("address", b.address)
        put("businessType", b.businessType)
        put("currencySymbol", b.currencySymbol)
        put("isTaxEnabled", b.isTaxEnabled)
        put("taxRatePercent", b.taxRatePercent)
        put("invoiceFooter", b.invoiceFooter)
        put("createdAt", b.createdAt)
        put("syncId", b.syncId)
        put("updatedAt", b.updatedAt)
        put("revision", b.revision)
        put("createdByDeviceId", b.createdByDeviceId)
        put("createdByUserId", b.createdByUserId)
        put("createdByUserName", b.createdByUserName)
        put("createdByGmail", b.createdByGmail)
        put("createdByDeviceModel", b.createdByDeviceModel)
        put("isDeleted", b.isDeleted)
        put("deletedByDeviceId", b.deletedByDeviceId)
        put("deletedByDeviceName", b.deletedByDeviceName)
        put("deletedByRole", b.deletedByRole)
        put("deletedByUserName", b.deletedByUserName)
        put("deletedByGmail", b.deletedByGmail)
        put("deletedByDeviceModel", b.deletedByDeviceModel)
        put("deletedAt", b.deletedAt)
    }.toString()

    fun decodeBusiness(json: String, existingId: Long): BusinessProfile {
        val o = JSONObject(json)
        return BusinessProfile(
            id = existingId,
            name = o.optString("name", "Business"),
            ownerName = o.optString("ownerName", ""),
            phone = o.optString("phone", ""),
            address = o.optString("address", ""),
            businessType = o.optString("businessType", "General Store"),
            currencySymbol = o.optString("currencySymbol", "Rs"),
            isTaxEnabled = o.optBoolean("isTaxEnabled", false),
            taxRatePercent = o.optDouble("taxRatePercent", 0.0),
            invoiceFooter = o.optString("invoiceFooter", ""),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            syncId = o.optString("syncId", ""),
            syncStatus = SyncStatus.SYNCED,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L)
        )
    }

    fun encodeProduct(p: ProductItem): String = JSONObject().apply {
        put("name", p.name)
        put("category", p.category)
        put("barcode", p.barcode)
        put("purchasePrice", p.purchasePrice)
        put("salePrice", p.salePrice)
        put("stockQuantity", p.stockQuantity)
        put("lowStockAlert", p.lowStockAlert)
        put("unit", p.unit)
        put("stockListName", p.stockListName)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
        put("revision", p.revision)
        put("syncId", p.syncId)
        put("businessSyncId", p.businessSyncId)
        put("createdByDeviceId", p.createdByDeviceId)
        put("createdByDeviceName", p.createdByDeviceName)
        put("createdByRole", p.createdByRole)
        put("createdByUserId", p.createdByUserId)
        put("createdByUserName", p.createdByUserName)
        put("createdByGmail", p.createdByGmail)
        put("createdByDeviceModel", p.createdByDeviceModel)
        put("isDeleted", p.isDeleted)
        put("deletedByDeviceId", p.deletedByDeviceId)
        put("deletedByDeviceName", p.deletedByDeviceName)
        put("deletedByRole", p.deletedByRole)
        put("deletedByUserName", p.deletedByUserName)
        put("deletedByGmail", p.deletedByGmail)
        put("deletedByDeviceModel", p.deletedByDeviceModel)
        put("deletedAt", p.deletedAt)
    }.toString()

    fun decodeProduct(json: String, existingId: Long, businessId: Long): ProductItem {
        val o = JSONObject(json)
        return ProductItem(
            id = existingId,
            businessId = businessId,
            name = o.optString("name", ""),
            category = o.optString("category", "General"),
            barcode = o.optString("barcode", ""),
            purchasePrice = o.optDouble("purchasePrice", 0.0),
            salePrice = o.optDouble("salePrice", 0.0),
            stockQuantity = o.optInt("stockQuantity", 0),
            lowStockAlert = o.optInt("lowStockAlert", 5),
            unit = o.optString("unit", "pcs"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            syncId = o.optString("syncId", ""),
            businessSyncId = o.optString("businessSyncId", ""),
            syncStatus = SyncStatus.SYNCED,
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByDeviceName = o.optString("createdByDeviceName", "Main Admin"),
            createdByRole = o.optString("createdByRole", "Main Admin"),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L),
            stockListName = o.optString("stockListName", "Main Stock").ifBlank { "Main Stock" }
        )
    }

    fun encodeParty(p: CustomerParty): String = JSONObject().apply {
        put("name", p.name)
        put("phone", p.phone)
        put("address", p.address)
        put("partyType", p.partyType)
        put("currentBalance", p.currentBalance)
        put("lastTransactionDate", p.lastTransactionDate)
        put("createdAt", p.createdAt)
        put("syncId", p.syncId)
        put("businessSyncId", p.businessSyncId)
        put("updatedAt", p.updatedAt)
        put("revision", p.revision)
        put("createdByDeviceId", p.createdByDeviceId)
        put("createdByDeviceName", p.createdByDeviceName)
        put("createdByRole", p.createdByRole)
        put("createdByUserId", p.createdByUserId)
        put("createdByUserName", p.createdByUserName)
        put("createdByGmail", p.createdByGmail)
        put("createdByDeviceModel", p.createdByDeviceModel)
        put("isDeleted", p.isDeleted)
        put("deletedByDeviceId", p.deletedByDeviceId)
        put("deletedByDeviceName", p.deletedByDeviceName)
        put("deletedByRole", p.deletedByRole)
        put("deletedByUserName", p.deletedByUserName)
        put("deletedByGmail", p.deletedByGmail)
        put("deletedByDeviceModel", p.deletedByDeviceModel)
        put("deletedAt", p.deletedAt)
    }.toString()

    fun decodeParty(json: String, existingId: Long, businessId: Long): CustomerParty {
        val o = JSONObject(json)
        return CustomerParty(
            id = existingId,
            businessId = businessId,
            name = o.optString("name", ""),
            phone = o.optString("phone", ""),
            address = o.optString("address", ""),
            partyType = o.optString("partyType", CustomerParty.PARTY_TYPE_CUSTOMER),
            currentBalance = o.optDouble("currentBalance", 0.0),
            lastTransactionDate = o.optLong("lastTransactionDate", System.currentTimeMillis()),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            syncId = o.optString("syncId", ""),
            businessSyncId = o.optString("businessSyncId", ""),
            syncStatus = SyncStatus.SYNCED,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByDeviceName = o.optString("createdByDeviceName", "Main Admin"),
            createdByRole = o.optString("createdByRole", "Main Admin"),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L)
        )
    }

    fun encodeKhataTx(t: KhataTransaction): String = JSONObject().apply {
        put("partyName", t.partyName)
        put("partyType", t.partyType)
        put("transactionType", t.transactionType)
        put("amount", t.amount)
        put("balanceAfter", t.balanceAfter)
        put("note", t.note)
        put("timestamp", t.timestamp)
        put("createdAt", t.createdAt)
        put("syncId", t.syncId)
        put("businessSyncId", t.businessSyncId)
        put("partySyncId", t.partySyncId)
        put("updatedAt", t.updatedAt)
        put("revision", t.revision)
        put("createdByDeviceId", t.createdByDeviceId)
        put("createdByDeviceName", t.createdByDeviceName)
        put("createdByRole", t.createdByRole)
        put("createdByUserId", t.createdByUserId)
        put("createdByUserName", t.createdByUserName)
        put("createdByGmail", t.createdByGmail)
        put("createdByDeviceModel", t.createdByDeviceModel)
        put("collectedByLabel", t.collectedByLabel)
        put("isDeleted", t.isDeleted)
        put("deletedByDeviceId", t.deletedByDeviceId)
        put("deletedByDeviceName", t.deletedByDeviceName)
        put("deletedByRole", t.deletedByRole)
        put("deletedByUserName", t.deletedByUserName)
        put("deletedByGmail", t.deletedByGmail)
        put("deletedByDeviceModel", t.deletedByDeviceModel)
        put("deletedAt", t.deletedAt)
        put("attachmentUri", t.attachmentUri)
        put("voiceNoteUri", t.voiceNoteUri)
    }.toString()

    fun decodeKhataTx(json: String, existingId: Long, businessId: Long, partyId: Long): KhataTransaction {
        val o = JSONObject(json)
        return KhataTransaction(
            id = existingId,
            businessId = businessId,
            partyId = partyId,
            partyName = o.optString("partyName", ""),
            partyType = o.optString("partyType", CustomerParty.PARTY_TYPE_CUSTOMER),
            transactionType = o.optString("transactionType", KhataTransaction.TYPE_GAVE_CREDIT),
            amount = o.optDouble("amount", 0.0),
            balanceAfter = o.optDouble("balanceAfter", 0.0),
            referenceInvoiceId = null,
            note = o.optString("note", ""),
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            syncId = o.optString("syncId", ""),
            businessSyncId = o.optString("businessSyncId", ""),
            partySyncId = o.optString("partySyncId", ""),
            syncStatus = SyncStatus.SYNCED,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByDeviceName = o.optString("createdByDeviceName", "Main Admin"),
            createdByRole = o.optString("createdByRole", "Main Admin"),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            collectedByLabel = o.optString("collectedByLabel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L),
            attachmentUri = o.optString("attachmentUri", ""),
            voiceNoteUri = o.optString("voiceNoteUri", "")
        )
    }

    fun encodeSale(s: SaleInvoice): String = JSONObject().apply {
        put("invoiceNumber", s.invoiceNumber)
        put("customerName", s.customerName)
        put("subtotal", s.subtotal)
        put("discountAmount", s.discountAmount)
        put("taxAmount", s.taxAmount)
        put("grandTotal", s.grandTotal)
        put("paymentStatus", s.paymentStatus)
        put("paidAmount", s.paidAmount)
        put("dueAmount", s.dueAmount)
        put("timestamp", s.timestamp)
        put("createdAt", s.createdAt)
        put("note", s.note)
        put("syncId", s.syncId)
        put("businessSyncId", s.businessSyncId)
        put("customerSyncId", s.customerSyncId)
        put("updatedAt", s.updatedAt)
        put("revision", s.revision)
        put("createdByDeviceId", s.createdByDeviceId)
        put("createdByDeviceName", s.createdByDeviceName)
        put("createdByRole", s.createdByRole)
        put("createdByUserId", s.createdByUserId)
        put("createdByUserName", s.createdByUserName)
        put("createdByGmail", s.createdByGmail)
        put("createdByDeviceModel", s.createdByDeviceModel)
        put("isDeleted", s.isDeleted)
        put("deletedByDeviceId", s.deletedByDeviceId)
        put("deletedByDeviceName", s.deletedByDeviceName)
        put("deletedByRole", s.deletedByRole)
        put("deletedByUserName", s.deletedByUserName)
        put("deletedByGmail", s.deletedByGmail)
        put("deletedByDeviceModel", s.deletedByDeviceModel)
        put("deletedAt", s.deletedAt)
        put("attachmentUri", s.attachmentUri)
    }.toString()

    fun decodeSale(json: String, existingId: Long, businessId: Long, customerId: Long?): SaleInvoice {
        val o = JSONObject(json)
        return SaleInvoice(
            id = existingId,
            businessId = businessId,
            invoiceNumber = o.optString("invoiceNumber", "INV"),
            customerId = customerId,
            customerName = o.optString("customerName", "Walk-in Customer"),
            subtotal = o.optDouble("subtotal", 0.0),
            discountAmount = o.optDouble("discountAmount", 0.0),
            taxAmount = o.optDouble("taxAmount", 0.0),
            grandTotal = o.optDouble("grandTotal", 0.0),
            paymentStatus = o.optString("paymentStatus", SaleInvoice.STATUS_PAID_CASH),
            paidAmount = o.optDouble("paidAmount", 0.0),
            dueAmount = o.optDouble("dueAmount", 0.0),
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            note = o.optString("note", ""),
            syncId = o.optString("syncId", ""),
            businessSyncId = o.optString("businessSyncId", ""),
            customerSyncId = o.optString("customerSyncId", ""),
            syncStatus = SyncStatus.SYNCED,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByDeviceName = o.optString("createdByDeviceName", "Main Admin"),
            createdByRole = o.optString("createdByRole", "Main Admin"),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L),
            attachmentUri = o.optString("attachmentUri", "")
        )
    }

    fun encodeExpense(e: BusinessExpense): String = JSONObject().apply {
        put("amount", e.amount)
        put("category", e.category)
        put("note", e.note)
        put("timestamp", e.timestamp)
        put("createdAt", e.createdAt)
        put("syncId", e.syncId)
        put("businessSyncId", e.businessSyncId)
        put("updatedAt", e.updatedAt)
        put("revision", e.revision)
        put("createdByDeviceId", e.createdByDeviceId)
        put("createdByDeviceName", e.createdByDeviceName)
        put("createdByRole", e.createdByRole)
        put("createdByUserId", e.createdByUserId)
        put("createdByUserName", e.createdByUserName)
        put("createdByGmail", e.createdByGmail)
        put("createdByDeviceModel", e.createdByDeviceModel)
        put("isDeleted", e.isDeleted)
        put("deletedByDeviceId", e.deletedByDeviceId)
        put("deletedByDeviceName", e.deletedByDeviceName)
        put("deletedByRole", e.deletedByRole)
        put("deletedByUserName", e.deletedByUserName)
        put("deletedByGmail", e.deletedByGmail)
        put("deletedByDeviceModel", e.deletedByDeviceModel)
        put("deletedAt", e.deletedAt)
        put("attachmentUri", e.attachmentUri)
    }.toString()

    fun decodeExpense(json: String, existingId: Long, businessId: Long): BusinessExpense {
        val o = JSONObject(json)
        return BusinessExpense(
            id = existingId,
            businessId = businessId,
            amount = o.optDouble("amount", 0.0),
            category = o.optString("category", "Misc"),
            note = o.optString("note", ""),
            timestamp = o.optLong("timestamp", System.currentTimeMillis()),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
            syncId = o.optString("syncId", ""),
            businessSyncId = o.optString("businessSyncId", ""),
            syncStatus = SyncStatus.SYNCED,
            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
            revision = o.optInt("revision", 1),
            createdByDeviceId = o.optString("createdByDeviceId", ""),
            createdByDeviceName = o.optString("createdByDeviceName", "Main Admin"),
            createdByRole = o.optString("createdByRole", "Main Admin"),
            createdByUserId = o.optString("createdByUserId", ""),
            createdByUserName = o.optString("createdByUserName", ""),
            createdByGmail = o.optString("createdByGmail", ""),
            createdByDeviceModel = o.optString("createdByDeviceModel", ""),
            isDeleted = o.optBoolean("isDeleted", false),
            deletedByDeviceId = o.optString("deletedByDeviceId", ""),
            deletedByDeviceName = o.optString("deletedByDeviceName", ""),
            deletedByRole = o.optString("deletedByRole", ""),
            deletedByUserName = o.optString("deletedByUserName", ""),
            deletedByGmail = o.optString("deletedByGmail", ""),
            deletedByDeviceModel = o.optString("deletedByDeviceModel", ""),
            deletedAt = o.optLong("deletedAt", 0L),
            attachmentUri = o.optString("attachmentUri", "")
        )
    }
}
