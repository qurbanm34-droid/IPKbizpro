package com.example

import com.example.data.BackupContent
import com.example.data.DeviceRegistrationManager
import com.example.data.SeedDataSanitizer
import com.example.data.cloud.AutoConflictResolver
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.ConflictResolutionOutcome
import com.example.data.cloud.SyncConflictResolutionPolicy
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.SyncStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class SeedAndIdentitySanitizerTest {

    @Test
    fun seedDataSanitizer_stripsLegacySeedRecordsAndPlaceholderBank_preservesRealData() {
        val realParty = CustomerParty(
            id = 1L,
            syncId = "pty_ali_real",
            name = "Ali Traders",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER
        )
        val seedParty = CustomerParty(
            id = 2L,
            syncId = "seed_cust_1",
            name = "Test Customer",
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER
        )
        val placeholderBank = CashBankAccount(
            id = 10L,
            syncId = "cba_bank_1_default",
            accountName = "Main Bank Account",
            accountType = CashBankAccount.TYPE_BANK,
            bankName = "Business Bank",
            openingBalance = 0.0,
            currentBalance = 0.0
        )
        val realBank = CashBankAccount(
            id = 11L,
            syncId = "cba_bank_mcb",
            accountName = "Main Bank Account",
            accountType = CashBankAccount.TYPE_BANK,
            bankName = "MCB",
            openingBalance = 5000.0,
            currentBalance = 5000.0
        )
        val seedSale = SaleInvoice(
            id = 20L,
            syncId = "seed_sale_1",
            invoiceNumber = "INV-SEED-1",
            subtotal = 500.0,
            grandTotal = 500.0,
            paidAmount = 500.0
        )
        val realSale = SaleInvoice(
            id = 21L,
            syncId = "sal_real_1",
            invoiceNumber = "INV-101",
            subtotal = 1200.0,
            grandTotal = 1200.0,
            paidAmount = 1200.0
        )

        val raw = BackupContent(
            settings = BusinessSettings(shopName = "IPK Master Store"),
            parties = listOf(realParty, seedParty),
            products = listOf(
                ProductItem(id = 1L, syncId = "seed_prod_1", name = "Test Item", purchasePrice = 10.0, salePrice = 15.0, stockQuantity = 5),
                ProductItem(id = 2L, syncId = "prd_real_1", name = "Sugar 50kg", purchasePrice = 4000.0, salePrice = 4500.0, stockQuantity = 20)
            ),
            sales = listOf(seedSale, realSale),
            saleItems = listOf(
                SaleInvoiceItem(id = 1L, saleId = 20L, saleSyncId = "seed_sale_1", productId = 1L, productName = "Test Item", quantity = 1, purchasePrice = 10.0, salePrice = 15.0, totalPrice = 15.0),
                SaleInvoiceItem(id = 2L, saleId = 21L, saleSyncId = "sal_real_1", productId = 2L, productName = "Sugar 50kg", quantity = 1, purchasePrice = 4000.0, salePrice = 4500.0, totalPrice = 4500.0)
            ),
            transactions = listOf(
                KhataTransaction(id = 1L, syncId = "seed_tx_1", partyId = 2L, partyName = "Test Customer", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, transactionType = KhataTransaction.TYPE_GAVE_CREDIT, amount = 100.0, balanceAfter = 100.0),
                KhataTransaction(id = 2L, syncId = "ktx_real_1", partyId = 1L, partyName = "Ali Traders", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, transactionType = KhataTransaction.TYPE_GAVE_CREDIT, amount = 1200.0, balanceAfter = 1200.0)
            ),
            expenses = listOf(
                BusinessExpense(id = 1L, syncId = "seed_exp_1", amount = 50.0, category = "Test"),
                BusinessExpense(id = 2L, syncId = "exp_real_1", amount = 500.0, category = "Rent")
            ),
            cashBankAccounts = listOf(placeholderBank, realBank)
        )

        val cleaned = SeedDataSanitizer.filterBackupContent(raw)

        assertEquals(listOf(realParty), cleaned.parties)
        assertEquals(1, cleaned.products.size)
        assertEquals("prd_real_1", cleaned.products.first().syncId)
        assertEquals(listOf(realSale), cleaned.sales)
        assertEquals(1, cleaned.saleItems.size)
        assertEquals("sal_real_1", cleaned.saleItems.first().saleSyncId)
        assertEquals(1, cleaned.transactions.size)
        assertEquals("ktx_real_1", cleaned.transactions.first().syncId)
        assertEquals(1, cleaned.expenses.size)
        assertEquals("exp_real_1", cleaned.expenses.first().syncId)
        assertEquals(listOf(realBank), cleaned.cashBankAccounts)
    }

    @Test
    fun derivePermanentPrimaryDeviceId_isDeterministicAndStableAcrossFormats() {
        val id1 = DeviceRegistrationManager.derivePermanentPrimaryDeviceId(" Owner@Gmail.com ", "+92 300 1234567")
        val id2 = DeviceRegistrationManager.derivePermanentPrimaryDeviceId("owner@gmail.com", "03001234567")
        val id3 = DeviceRegistrationManager.derivePermanentPrimaryDeviceId("other@gmail.com", "03001234567")

        assertTrue(id1.startsWith("dev_primary_"))
        assertEquals(id1, id2)
        assertFalse(id1 == id3)
    }

    @Test
    fun conflictAndFallbackPolicies_workDeterministically() {
        assertTrue(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.PENDING,
                localUpdatedAt = 5000L,
                localRevision = 2,
                incomingUpdatedAt = 4000L,
                incomingRevision = 1
            )
        )
        assertFalse(
            SyncConflictResolutionPolicy.shouldPreserveLocalRecord(
                localSyncStatus = SyncStatus.SYNCED,
                localUpdatedAt = 4000L,
                localRevision = 1,
                incomingUpdatedAt = 5000L,
                incomingRevision = 2
            )
        )

        val identical = AutoConflictResolver.evaluate(
            coreFieldsMatch = true,
            localUpdatedAt = 1000L,
            cloudUpdatedAt = 2000L,
            localRevision = 1,
            cloudRevision = 2,
            isLocalPrimaryAdmin = false,
            isCloudFromMainAdmin = true,
            isCriticalFinancialDivergence = true
        )
        assertEquals(ConflictResolutionOutcome.AUTO_MERGE_IDENTICAL, identical.outcome)

        val lanStatus = AutoSyncPolicy.resolveOfflineFallbackStatus(
            peersDiscovered = 1,
            peersSynced = 1,
            mergedRecords = 3,
            pendingCount = 0
        )
        assertTrue(lanStatus.syncedViaLan)

        val timeoutErr = CloudSyncErrorClassifier.classify(SocketTimeoutException("timed out"))
        assertTrue(timeoutErr.isOfflineOrTransient)
    }
}
