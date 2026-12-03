package com.example

import com.example.data.BusinessStockCatalog
import com.example.data.BusinessTrade
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.ai.FirebaseAiBusinessService
import com.example.data.entity.BusinessProfile
import com.example.data.entity.CustomerParty
import com.example.ui.components.switchableBusinessesForDevice
import com.example.ui.screens.shouldRevealSecondaryKhataFields
import com.example.ui.theme.computeAppDisplayMetrics
import com.example.util.AppLockManager
import com.example.util.BarcodePriceHelper
import com.example.util.CustomerPdfHelper
import com.example.util.EscrowVaultHelper
import com.example.util.ExpressionCalculator
import com.example.util.computeAuthorizedLanBusinessSyncIds
import com.example.util.intersectAuthorizedLanBusinesses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IpkBizproV15FeatureTest {

    @Test
    fun calculatorSupportsMultiplyDivideAndPercentExpressions() {
        assertEquals(330.0, ExpressionCalculator.evaluate("55x6")!!, 0.001)
        assertEquals(110.0, ExpressionCalculator.evaluate("100+10%")!!, 0.001)
        assertEquals(90.0, ExpressionCalculator.evaluate("100-10%")!!, 0.001)
        assertEquals(25.0, ExpressionCalculator.evaluate("200÷8")!!, 0.001)
    }

    @Test
    fun appLockHashVerifyAndElapsedTimeoutWorkDeterministically() {
        val salt = "0123456789abcdef"
        val hash = AppLockManager.hashPinWithSalt("4829", salt)
        assertTrue(AppLockManager.constantTimeEquals(hash, AppLockManager.hashPinWithSalt("4829", salt)))
        assertFalse(AppLockManager.constantTimeEquals(hash, AppLockManager.hashPinWithSalt("4828", salt)))
        assertTrue(AppLockManager.shouldLockForElapsed(1000L, 1000L, AppLockManager.TIMEOUT_IMMEDIATE_MS))
        assertFalse(AppLockManager.shouldLockForElapsed(1000L, 15_000L, AppLockManager.TIMEOUT_30_SEC_MS))
        assertTrue(AppLockManager.shouldLockForElapsed(1000L, 35_000L, AppLockManager.TIMEOUT_30_SEC_MS))
    }

    @Test
    fun barcodePriceHelperGeneratesValidEan13EncodingPrice() {
        val code1 = BarcodePriceHelper.generatePriceEncodedBarcode(250.0, "Dinner Set")
        val code2 = BarcodePriceHelper.generatePriceEncodedBarcode(480.0, "Dinner Set")
        assertEquals(13, code1.length)
        assertTrue(BarcodePriceHelper.isValidEan13(code1))
        assertTrue(BarcodePriceHelper.isValidEan13(code2))
        assertTrue(code1.startsWith("29"))
        assertEquals("000250", code1.substring(6, 12))
        assertNotEquals(code1, code2)
        assertFalse(BarcodePriceHelper.isValidEan13("1234567890120"))
    }

    @Test
    fun multiTradeSuperstoreCatalogDeduplicatesAndAssignsStockListName() {
        val combined = BusinessStockCatalog.buildStarterProductsForTrades(
            trades = setOf(BusinessTrade.GROCERY, BusinessTrade.CROCKERY, BusinessTrade.HARDWARE),
            businessId = 1L,
            businessSyncId = "biz_test_1",
            existingProductNames = setOf("Tea Cup & Saucer Set (12-Pcs)"),
            stockListName = "Superstore Branch A"
        )
        assertTrue(combined.size >= 15)
        assertTrue(combined.all { it.stockListName == "Superstore Branch A" })
        assertFalse(combined.any { it.name.equals("Tea Cup & Saucer Set (12-Pcs)", ignoreCase = true) })
    }

    @Test
    fun bulkPdfPartyFilterSupportsZeroBalanceAndDebitCreditSplits() {
        val parties = listOf(
            CustomerParty(id = 1, name = "Ali Zero", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 0.0),
            CustomerParty(id = 2, name = "Bilal Due", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 1500.0),
            CustomerParty(id = 3, name = "Usman Adv", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = -600.0),
            CustomerParty(id = 4, name = "Kareem Wholesaler", partyType = CustomerParty.PARTY_TYPE_SUPPLIER, currentBalance = 3200.0)
        )
        assertEquals(3, CustomerPdfHelper.filterPartiesForExport(parties, CustomerPdfHelper.PdfExportFilter.ALL_CUSTOMERS).size)
        assertEquals(listOf("Ali Zero"), CustomerPdfHelper.filterPartiesForExport(parties, CustomerPdfHelper.PdfExportFilter.ZERO_BALANCE).map { it.name })
        assertEquals(listOf("Bilal Due"), CustomerPdfHelper.filterPartiesForExport(parties, CustomerPdfHelper.PdfExportFilter.DEBIT_DUE).map { it.name })
        assertEquals(listOf("Usman Adv"), CustomerPdfHelper.filterPartiesForExport(parties, CustomerPdfHelper.PdfExportFilter.CREDIT_ADVANCE).map { it.name })
        assertEquals(listOf("Kareem Wholesaler"), CustomerPdfHelper.filterPartiesForExport(parties, CustomerPdfHelper.PdfExportFilter.SUPPLIERS).map { it.name })
    }

    @Test
    fun escrowVaultKeyIsDeterministicAndMasksEmail() {
        val keyA = EscrowVaultHelper.deriveVaultKey("  Merchant.Test@GMAIL.com ")
        val keyB = EscrowVaultHelper.deriveVaultKey("merchant.test@gmail.com")
        assertEquals(keyA, keyB)
        assertTrue(keyA.startsWith("vlt_"))
        assertEquals("me***@gmail.com", EscrowVaultHelper.maskEmailForDisplay("Merchant@gmail.com"))
    }

    @Test
    fun aiServiceSanitizesPiiProvidesOfflineSummaryAndExtractsPendingAction() {
        val sanitized = FirebaseAiBusinessService.sanitizeBusinessContextForAi(
            "Shop Owner: Ahmed • pin=1234 • email: owner@gmail.com • token: abc999"
        )
        assertFalse(sanitized.contains("1234"))
        assertFalse(sanitized.contains("owner@gmail.com"))
        assertFalse(sanitized.contains("abc999"))

        val offlineReply = FirebaseAiBusinessService.answerOfflineFallback(
            question = "Kisko zyada udhar hai?",
            todaySalesTotal = 12000.0,
            todayExpensesTotal = 1500.0,
            estimatedProfit = 3200.0,
            lowStockNames = listOf("Sugar"),
            topDueCustomers = listOf("Tariq" to 4500.0),
            currencySymbol = "Rs"
        )
        assertTrue(offlineReply.contains("Tariq"))
        assertTrue(offlineReply.contains("4500"))

        val (clean, action) = FirebaseAiBusinessService.extractPendingAction(
            "Sure, I can log this electricity expense.\nACTION_JSON:{\"type\":\"EXPENSE\",\"title\":\"Electricity Bill\",\"amount\":3400,\"category\":\"Utilities\"}"
        )
        assertEquals("Sure, I can log this electricity expense.", clean)
        assertNotNull(action)
        assertEquals("EXPENSE", action?.type)
        assertEquals(3400.0, action?.amount ?: 0.0, 0.01)

        val (noActText, noAct) = FirebaseAiBusinessService.extractPendingAction("Today's net profit is Rs 3,200.")
        assertEquals("Today's net profit is Rs 3,200.", noActText)
        assertNull(noAct)
    }

    @Test
    fun threeCaseMultiBusinessSwitchingAndCreatorAuthorityWorkStrictly() {
        val adminOwnShop = BusinessProfile(id = 1L, syncId = "biz_admin_main", name = "Main Mart", createdByDeviceId = "dev_admin_1")
        val adminBranch2 = BusinessProfile(id = 2L, syncId = "biz_admin_branch", name = "Main Branch 2", createdByDeviceId = "dev_admin_1")
        val counterOwnShop = BusinessProfile(id = 3L, syncId = "biz_counter_private", name = "Counter Private Shop", createdByDeviceId = "dev_counter_own_9")
        val allBusinesses = listOf(adminOwnShop, adminBranch2, counterOwnShop)

        // Case 3: Primary Admin NEVER displays counter device's private shop
        val adminAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
            deviceId = "dev_admin_1",
            ownDeviceId = "dev_admin_1"
        )
        val adminSwitchable = switchableBusinessesForDevice(allBusinesses, adminAuth).map { it.syncId }
        assertEquals(listOf("biz_admin_main", "biz_admin_branch"), adminSwitchable)
        assertTrue(DeviceRegistrationManager.canDeviceManageBusiness(adminOwnShop, adminAuth))
        assertFalse(DeviceRegistrationManager.canDeviceManageBusiness(counterOwnShop, adminAuth))

        // Case 2: Linked without own main account -> keep single shared profile only (no switch list), no admin authority
        val case2CounterAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            deviceId = "dev_counter_2",
            hasOwnMainAccount = false,
            linkedBusinessSyncIds = setOf("biz_admin_main")
        )
        assertTrue(switchableBusinessesForDevice(listOf(adminOwnShop, adminBranch2), case2CounterAuth).isEmpty())
        assertFalse(DeviceRegistrationManager.canDeviceManageBusiness(adminOwnShop, case2CounterAuth))

        // Case 1: User had own account first, then linked admin's shop -> can switch between own + linked, manages ONLY own
        val case1CounterAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            deviceId = "dev_counter_2",
            hasOwnMainAccount = true,
            ownDeviceId = "dev_counter_own_9",
            linkedBusinessSyncIds = setOf("biz_admin_main")
        )
        val case1Switchable = switchableBusinessesForDevice(allBusinesses, case1CounterAuth).map { it.syncId }.toSet()
        assertEquals(setOf("biz_counter_private", "biz_admin_main"), case1Switchable)
        assertTrue(DeviceRegistrationManager.canDeviceManageBusiness(counterOwnShop, case1CounterAuth))
        assertFalse(DeviceRegistrationManager.canDeviceManageBusiness(adminOwnShop, case1CounterAuth))
    }

    @Test
    fun lanSyncIsolatesAuthorizedBusinessesStrictlyBetweenPeers() {
        val adminOwn = BusinessProfile(id = 1L, syncId = "biz_main", name = "Main", createdByDeviceId = "dev_admin")
        val counterPriv = BusinessProfile(id = 2L, syncId = "biz_counter_priv", name = "Counter Priv", createdByDeviceId = "dev_counter_own")
        val unrelatedShop = BusinessProfile(id = 3L, syncId = "biz_other", name = "Other", createdByDeviceId = "dev_someone_else")

        val adminAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_PRIMARY,
            deviceId = "dev_admin",
            ownDeviceId = "dev_admin"
        )
        val case1PeerAuth = DeviceAuthInfo(
            isRegistered = true,
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            deviceId = "dev_c1",
            hasOwnMainAccount = true,
            ownDeviceId = "dev_counter_own",
            linkedBusinessSyncIds = setOf("biz_main")
        )

        val adminLanIds = computeAuthorizedLanBusinessSyncIds(listOf(adminOwn, counterPriv), adminAuth)
        val peerLanIds = computeAuthorizedLanBusinessSyncIds(listOf(adminOwn, counterPriv, unrelatedShop), case1PeerAuth)

        assertEquals(setOf("biz_main"), adminLanIds)
        assertEquals(setOf("biz_main", "biz_counter_priv"), peerLanIds)
        assertEquals(setOf("biz_main"), intersectAuthorizedLanBusinesses(adminLanIds, peerLanIds))
    }

    @Test
    fun progressiveKhataFieldsRevealAndDisplayMetricsClampCorrectly() {
        assertFalse(shouldRevealSecondaryKhataFields(evaluatedAmount = 0.0, hasSelectedItems = false))
        assertTrue(shouldRevealSecondaryKhataFields(evaluatedAmount = 250.0, hasSelectedItems = false))
        assertTrue(shouldRevealSecondaryKhataFields(evaluatedAmount = 0.0, hasSelectedItems = true))

        val adminLabel = DeleterAuditFormatter.resolveUserLabel(
            DeviceAuthInfo(isRegistered = true, deviceRole = DeviceAuthInfo.ROLE_PRIMARY, ownerName = "Israr")
        )
        assertTrue(adminLabel.contains("Main Device"))

        val compact = computeAppDisplayMetrics(fontScale = 0.5f, displayDensity = "COMPACT")
        val large = computeAppDisplayMetrics(fontScale = 2.0f, displayDensity = "LARGE")
        assertEquals(0.85f, compact.fontScale, 0.001f)
        assertEquals(1.35f, large.fontScale, 0.001f)
        assertTrue(large.searchBarHeightDp > compact.searchBarHeightDp)
        assertTrue(large.searchBarTextSp > compact.searchBarTextSp)
    }

    @Test
    fun dualProfileMultiMainIsolatesPermissionsAndBlocksOnlyTrueSelfPairing() {
        val shopB = BusinessProfile(
            id = 10L,
            syncId = "biz_shop_b",
            name = "Device B Own Mart",
            ownerName = "Bilal",
            phone = "03001112222",
            createdByDeviceId = "dev_primary_b"
        )
        val shopA = BusinessProfile(
            id = 11L,
            syncId = "biz_shop_a",
            name = "Device A Main Hub",
            ownerName = "Ahmed",
            phone = "03009998888",
            createdByDeviceId = "dev_primary_a"
        )
        val allBusinesses = listOf(shopB, shopA)

        // Device B originally had its own Main Admin account on Shop B, then linked Shop A as Read-Only
        val dualRawAuth = DeviceAuthInfo(
            isRegistered = true,
            phoneNumber = "03009998888",
            ownerName = "Ahmed",
            businessName = "Device A Main Hub",
            deviceRole = DeviceAuthInfo.ROLE_SECONDARY,
            permissionMode = DeviceAuthInfo.PERMISSION_READ_ONLY,
            workspaceId = "ws_a",
            deviceId = "dev_primary_b",
            hasOwnMainAccount = true,
            ownDeviceId = "dev_primary_b",
            ownWorkspaceId = "ws_b",
            linkedBusinessSyncIds = setOf("biz_shop_a"),
            canRestoreDeleted = false,
            canPermanentDelete = false
        )

        // 1. Linking Device B to Device A is ALLOWED (different workspace/device/phone)
        assertFalse(
            DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = dualRawAuth,
                targetWorkspaceId = "ws_a",
                targetAdminDeviceId = "dev_primary_a",
                targetPhoneNumber = "03009998888",
                ownActivePhoneFallback = "03001112222"
            )
        )
        // True self-pairing is strictly BLOCKED (own workspace, own deviceId, or own phone)
        assertTrue(
            DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = dualRawAuth,
                targetWorkspaceId = "ws_b",
                targetAdminDeviceId = "dev_primary_c",
                targetPhoneNumber = "03005556666",
                ownActivePhoneFallback = "03001112222"
            )
        )
        assertTrue(
            DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = dualRawAuth,
                targetWorkspaceId = "ws_c",
                targetAdminDeviceId = "dev_primary_b",
                targetPhoneNumber = "03005556666",
                ownActivePhoneFallback = "03001112222"
            )
        )
        assertTrue(
            DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = dualRawAuth,
                targetWorkspaceId = "ws_c",
                targetAdminDeviceId = "dev_primary_c",
                targetPhoneNumber = "0300 111 2222",
                ownActivePhoneFallback = "03001112222"
            )
        )

        // 2. Effective Auth on Shop B keeps Device B as full Main Admin (even though Shop A is Read-Only)
        val effOnOwnShopB = DeviceRegistrationManager.effectiveAuthForBusiness(shopB, dualRawAuth)
        assertTrue(effOnOwnShopB.isPrimaryAdmin)
        assertTrue(effOnOwnShopB.canWriteData)
        assertTrue(effOnOwnShopB.canPermanentDeleteItems)
        assertEquals("ws_b", effOnOwnShopB.workspaceId)
        assertTrue(effOnOwnShopB.shouldExposeAdminDetails())

        // Effective Auth on Shop A enforces Shop A's Read-Only restriction & hides Admin details
        val effOnLinkedShopA = DeviceRegistrationManager.effectiveAuthForBusiness(shopA, dualRawAuth)
        assertFalse(effOnLinkedShopA.isPrimaryAdmin)
        assertTrue(effOnLinkedShopA.isReadOnly)
        assertFalse(effOnLinkedShopA.canWriteData)
        assertFalse(effOnLinkedShopA.canPermanentDeleteItems)
        assertEquals("ws_a", effOnLinkedShopA.workspaceId)
        assertFalse(effOnLinkedShopA.shouldExposeAdminDetails())

        // 3. Switcher displays BOTH profiles regardless of whether raw or effective auth is passed
        val switchableFromRaw = switchableBusinessesForDevice(allBusinesses, dualRawAuth).map { it.syncId }.toSet()
        val switchableFromOwnEff = switchableBusinessesForDevice(allBusinesses, effOnOwnShopB).map { it.syncId }.toSet()
        assertEquals(setOf("biz_shop_b", "biz_shop_a"), switchableFromRaw)
        assertEquals(setOf("biz_shop_b", "biz_shop_a"), switchableFromOwnEff)
    }
}

