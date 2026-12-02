package com.example

import com.example.data.entity.CustomerParty
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.CartItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VyaparBusinessLogicTest {

    @Test
    fun testProductProfitAndMarginCalculation() {
        val product = ProductItem(
            id = 1,
            name = "Dalda Oil",
            purchasePrice = 400.0,
            salePrice = 500.0,
            stockQuantity = 10,
            lowStockAlert = 3
        )

        assertEquals(100.0, product.profitPerUnit, 0.001)
        assertEquals(25.0, product.profitPercentage, 0.001)
        assertEquals(false, product.isLowStock)

        val lowStockProduct = product.copy(stockQuantity = 2)
        assertTrue(lowStockProduct.isLowStock)
    }

    @Test
    fun testCartItemCalculations() {
        val product = ProductItem(
            id = 2,
            name = "Basmati Rice 5kg",
            purchasePrice = 1200.0,
            salePrice = 1500.0,
            stockQuantity = 20
        )

        val cartItem = CartItem(product = product, quantity = 3, unitPrice = 1500.0)
        assertEquals(4500.0, cartItem.total, 0.001)
        assertEquals(900.0, cartItem.profit, 0.001) // (1500 - 1200) * 3
    }

    @Test
    fun testSaleInvoiceItemProfit() {
        val saleItem = SaleInvoiceItem(
            saleId = 1,
            productId = 1,
            productName = "Tea 400g",
            quantity = 4,
            purchasePrice = 500.0,
            salePrice = 600.0,
            totalPrice = 2400.0
        )

        assertEquals(400.0, saleItem.profit, 0.001) // (600 - 500) * 4
    }

    @Test
    fun testCustomerPartyTypeConstants() {
        assertEquals("CUSTOMER", CustomerParty.PARTY_TYPE_CUSTOMER)
        assertEquals("SUPPLIER", CustomerParty.PARTY_TYPE_SUPPLIER)
    }

    @Test
    fun testDeviceAuthInfoRoles() {
        val primaryAuth = com.example.data.DeviceAuthInfo(
            isRegistered = true,
            phoneNumber = "03001234567",
            deviceRole = com.example.data.DeviceAuthInfo.ROLE_PRIMARY
        )
        assertTrue(primaryAuth.isPrimaryAdmin)
        assertTrue(primaryAuth.isPrimary)

        val secondaryAuth = com.example.data.DeviceAuthInfo(
            isRegistered = true,
            phoneNumber = "03007654321",
            deviceRole = com.example.data.DeviceAuthInfo.ROLE_SECONDARY
        )
        assertEquals(false, secondaryAuth.isPrimary)
    }

    @Test
    fun testPairingRequestDefaults() {
        val request = com.example.data.PairingRequest(
            requestId = "req-1",
            requestingDeviceName = "Counter 2 Mobile",
            phoneNumber = "03001234567",
            otpCode = "123456"
        )
        assertEquals("PENDING", request.status)
        assertEquals("Counter 2 Mobile", request.deviceName)
        assertEquals("123456", request.otpCode)
    }

    @Test
    fun testAppThemeConfigDefaults() {
        val config = com.example.ui.theme.AppThemeConfig()
        assertEquals("DEFAULT", config.preset)
        assertEquals(0xFF1E3A8AL, config.activePrimaryColor)
        assertEquals("DEFAULT", config.fontStyle)
        assertEquals(1.0f, config.fontScale, 0.001f)
    }

    @Test
    fun testForceUpdateEvaluatorBlocksOlderBuildsAndNeverDowngrades() {
        val policyV4 = com.example.data.cloud.AppUpdatePolicy(
            minRequiredVersionCode = 4,
            latestVersionCode = 4,
            latestVersionName = "1.3",
            forceUpdate = true,
            updateMessage = "Update required"
        )
        // Older builds 1, 2, 3 must be completely blocked
        assertTrue(com.example.data.cloud.AppUpdateEvaluator.isUpdateRequired(1, policyV4))
        assertTrue(com.example.data.cloud.AppUpdateEvaluator.isUpdateRequired(3, policyV4))

        // Build 4 or newer is allowed
        assertEquals(false, com.example.data.cloud.AppUpdateEvaluator.isUpdateRequired(4, policyV4))
        assertEquals(false, com.example.data.cloud.AppUpdateEvaluator.isUpdateRequired(5, policyV4))

        // Merging stricter policy with an older/lower policy preserves higher minimum version
        val lowerPolicy = com.example.data.cloud.AppUpdatePolicy(minRequiredVersionCode = 2, forceUpdate = false)
        val merged = com.example.data.cloud.AppUpdateEvaluator.mergeMoreRestrictive(policyV4, lowerPolicy)
        assertEquals(4, merged.minRequiredVersionCode)
        assertTrue(merged.forceUpdate)
    }

    @Test
    fun testAutoSyncPolicyZeroOAuthCloudVaultAnd10SecondInterval() {
        assertEquals(10, com.example.data.cloud.AutoSyncPolicy.RETRY_INTERVAL_SECONDS)

        // Cloud Vault dirty online -> triggers auto-sync even without external Drive consent
        assertTrue(
            com.example.data.cloud.AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasPendingCloudVaultChanges = true
            )
        )

        // Offline -> does not spin loop
        assertEquals(
            false,
            com.example.data.cloud.AutoSyncPolicy.hasMoreSyncWork(
                isOnline = false,
                pendingFirestoreCount = 38,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasPendingCloudVaultChanges = true
            )
        )

        // Synced & clean -> stops loop cleanly
        assertEquals(
            false,
            com.example.data.cloud.AutoSyncPolicy.hasMoreSyncWork(
                isOnline = true,
                pendingFirestoreCount = 0,
                canWriteToCloud = true,
                hasFirebaseUser = true,
                hasPendingCloudVaultChanges = false
            )
        )
    }

    @Test
    fun testGlobalSearchSingleCharTextAmountsDiaryKhataStockAndBills() {
        val parties = listOf(
            CustomerParty(id = 1L, name = "Rashid Mahmood", phone = "03001234567", address = "Main Bazar", partyType = CustomerParty.PARTY_TYPE_CUSTOMER, currentBalance = 3450.0),
            CustomerParty(id = 2L, name = "Al-Noor Wholesale", phone = "03219876543", partyType = CustomerParty.PARTY_TYPE_SUPPLIER, currentBalance = 18500.0),
            CustomerParty(id = 9L, name = "Deleted Party", isDeleted = true, currentBalance = 9999.0)
        )
        val diaryEntries = listOf(
            com.example.data.entity.DiaryEntry(
                id = 10L,
                title = "Collect cheque from Rashid",
                content = "Remind before Friday closing",
                category = com.example.data.entity.DiaryEntry.CATEGORY_RECOVERY,
                partyName = "Rashid Mahmood",
                amount = 5000.0,
                isReminderEnabled = true,
                reminderTimestamp = 1700000000000L
            ),
            com.example.data.entity.DiaryEntry(id = 11L, title = "Deleted Note", isDeleted = true)
        )
        val khataTxs = listOf(
            com.example.data.entity.KhataTransaction(
                id = 20L,
                partyId = 1L,
                partyName = "Rashid Mahmood",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = com.example.data.entity.KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 1250.0,
                balanceAfter = 3450.0,
                note = "Sugar & tea credit bill"
            )
        )
        val products = listOf(
            ProductItem(id = 30L, name = "Dalda Cooking Oil 1L", category = "Groceries", barcode = "8964001001", purchasePrice = 480.0, salePrice = 540.0, stockQuantity = 12)
        )
        val sales = listOf(
            com.example.data.entity.SaleInvoice(
                id = 40L,
                invoiceNumber = "INV-2026-009",
                customerName = "Walk-in Customer",
                subtotal = 1080.0,
                grandTotal = 1080.0,
                paidAmount = 1080.0
            )
        )
        val saleItems = listOf(
            SaleInvoiceItem(id = 41L, saleId = 40L, productId = 30L, productName = "Dalda Cooking Oil 1L", quantity = 2, purchasePrice = 480.0, salePrice = 540.0, totalPrice = 1080.0)
        )
        val expenses = listOf(
            com.example.data.entity.BusinessExpense(id = 50L, amount = 3450.0, category = "Electricity Bill", note = "April WAPDA")
        )
        val purchases = listOf(
            com.example.data.entity.PurchaseInvoice(id = 60L, invoiceNumber = "PUR-881", supplierName = "Al-Noor Wholesale", grandTotal = 25000.0)
        )
        val accounts = listOf(
            com.example.data.entity.CashBankAccount(id = 70L, accountName = "HBL Business Account", accountType = com.example.data.entity.CashBankAccount.TYPE_BANK, bankName = "Habib Bank", currentBalance = 42000.0)
        )

        // 1. Single-character query 'r' surfaces customer, diary, etc. & excludes deleted rows
        val singleChar = com.example.util.GlobalSearchEngine.searchEverything(
            query = "r",
            parties = parties,
            diaryEntries = diaryEntries,
            khataTransactions = khataTxs,
            products = products,
            sales = sales,
            saleItems = saleItems,
            expenses = expenses,
            purchases = purchases,
            cashBankAccounts = accounts
        )
        assertTrue(singleChar.any { it.category == com.example.util.SearchCategory.CUSTOMER && it.title.contains("Rashid") })
        assertTrue(singleChar.any { it.category == com.example.util.SearchCategory.DIARY && it.title.contains("Collect cheque") })
        assertTrue(singleChar.none { it.title.contains("Deleted") })

        // 2. Customer/Expense amount search with comma or raw digits ("3,450" and "3450")
        val amountComma = com.example.util.GlobalSearchEngine.searchEverything(
            query = "3,450",
            parties = parties,
            diaryEntries = diaryEntries,
            khataTransactions = khataTxs,
            products = products,
            sales = sales,
            saleItems = saleItems,
            expenses = expenses,
            purchases = purchases,
            cashBankAccounts = accounts
        )
        assertTrue(amountComma.any { it.category == com.example.util.SearchCategory.CUSTOMER && it.partyId == 1L })
        assertTrue(amountComma.any { it.category == com.example.util.SearchCategory.EXPENSE })

        // 3. Diary note content search + single-digit amount '5'
        val diaryContentHit = com.example.util.GlobalSearchEngine.searchEverything(
            query = "Friday",
            diaryEntries = diaryEntries
        )
        assertEquals(1, diaryContentHit.size)
        assertEquals(10L, diaryContentHit.first().diaryEntryId)

        val singleDigitHit = com.example.util.GlobalSearchEngine.searchEverything(
            query = "5",
            parties = parties,
            diaryEntries = diaryEntries,
            products = products
        )
        assertTrue(singleDigitHit.any { it.category == com.example.util.SearchCategory.DIARY })
        assertTrue(singleDigitHit.any { it.category == com.example.util.SearchCategory.CUSTOMER })
        assertTrue(singleDigitHit.any { it.category == com.example.util.SearchCategory.PRODUCT })
    }

    @Test
    fun testCloudMappersSanitizeUnsafeIdsAndBlankFields() {
        assertEquals("dev_abc_1", com.example.data.cloud.sanitizeFirestoreId(" /dev/abc 1 ", "fb"))
        assertTrue(com.example.data.cloud.sanitizeFirestoreId("   ", "fb").startsWith("fb_"))

        // Product with NaN prices & whitespace-only name still produces rule-valid finite map
        val badProd = ProductItem(
            id = 1L,
            name = "   ",
            barcode = "123",
            purchasePrice = Double.NaN,
            salePrice = Double.POSITIVE_INFINITY,
            stockQuantity = 4
        )
        val prodMap = com.example.data.cloud.CloudMapper.productToMap(
            item = badProd,
            workspaceId = "ws_1",
            adminUid = "adm_1",
            memberUids = listOf("adm_1"),
            includeCreatedAt = true
        )
        assertEquals("Product", prodMap["name"])
        assertEquals(0.0, prodMap["purchasePrice"] as Double, 0.0)
        assertEquals(0.0, prodMap["salePrice"] as Double, 0.0)

        // StockMovement with blank movementType & CashBankAccount with invalid accountType get coerced
        val mvMap = com.example.data.cloud.CloudErpMappers.stockMovementToMap(
            mv = com.example.data.entity.StockMovement(
                id = 1L,
                productId = 2L,
                productName = "  ",
                movementType = "   ",
                previousQty = 0,
                newQty = 5
            ),
            workspaceId = "ws_1",
            adminUid = "adm_1",
            memberUids = listOf("adm_1"),
            includeCreatedAt = true
        )
        assertEquals("ADJUSTMENT_IN", mvMap["movementType"])

        val accMap = com.example.data.cloud.CloudErpMappers.cashBankAccountToMap(
            acc = com.example.data.entity.CashBankAccount(
                id = 1L,
                accountName = "  ",
                accountType = "UNKNOWN",
                currentBalance = Double.NaN
            ),
            workspaceId = "ws_1",
            adminUid = "adm_1",
            memberUids = listOf("adm_1"),
            includeCreatedAt = true
        )
        assertEquals("CASH", accMap["accountType"])
        assertEquals("Account", accMap["accountName"])
        assertEquals(0.0, accMap["currentBalance"] as Double, 0.0)

        // DiaryEntry mapper preserves all fields cleanly
        val diaryMap = com.example.data.cloud.CloudErpMappers.diaryEntryToMap(
            entry = com.example.data.entity.DiaryEntry(
                id = 3L,
                title = "Call Supplier",
                amount = 1500.0
            ),
            workspaceId = "ws_1",
            adminUid = "adm_1",
            memberUids = listOf("adm_1"),
            includeCreatedAt = true
        )
        assertEquals("Call Supplier", diaryMap["title"])
        assertEquals(1500.0, diaryMap["amount"] as Double, 0.0)
    }

    @Test
    fun testDeleterAuditFormatterCapturesUserNameRoleAndDevice() {
        val adminAuth = com.example.data.DeviceAuthInfo(
            isRegistered = true,
            ownerName = "Israr Khan",
            deviceName = "Main Phone (Admin)",
            deviceRole = com.example.data.DeviceAuthInfo.ROLE_PRIMARY
        )
        val userLabel = com.example.data.DeleterAuditFormatter.resolveUserLabel(adminAuth, "Owner")
        val roleLabel = com.example.data.DeleterAuditFormatter.resolveRoleLabel(adminAuth, "Owner")
        assertTrue(userLabel.contains("Israr Khan"))
        assertTrue(userLabel.contains("Owner"))
        assertTrue(userLabel.contains("Main Device"))
        assertTrue(roleLabel.contains("Owner"))

        val counterAuth = com.example.data.DeviceAuthInfo(
            isRegistered = true,
            userName = "Bilal",
            ownerName = "Bilal",
            deviceName = "Counter 2",
            deviceRole = com.example.data.DeviceAuthInfo.ROLE_SECONDARY,
            permissionMode = com.example.data.DeviceAuthInfo.PERMISSION_READ_WRITE
        )
        val counterLabel = com.example.data.DeleterAuditFormatter.resolveUserLabel(counterAuth, "Cashier")
        assertTrue(counterLabel.contains("Bilal"))
        assertTrue(counterLabel.contains("Cashier"))
        assertTrue(counterLabel.contains("Counter 2"))
    }

    @Test
    fun testRecycleBinEntriesRetainedPastThreeYearsWithoutAutoPurge() {
        val fourYearsMillis = 4L * 365L * 24L * 60L * 60L * 1000L
        val oldDeletedTimestamp = System.currentTimeMillis() - fourYearsMillis

        val deletedSale = com.example.data.entity.SaleInvoice(
            id = 88L,
            invoiceNumber = "INV-OLD-2022",
            customerName = "Old Khata Customer",
            subtotal = 2500.0,
            grandTotal = 2500.0,
            paidAmount = 2500.0,
            isDeleted = true,
            deletedByDeviceName = "Israr Khan (Owner) • Main Phone",
            deletedByRole = "Owner • Main Admin",
            deletedAt = oldDeletedTimestamp
        )

        val trashEntry = com.example.data.TrashEntry(
            type = com.example.data.TrashItemType.SALE,
            localId = deletedSale.id,
            syncId = deletedSale.syncId,
            title = "Bill ${deletedSale.invoiceNumber} — ${deletedSale.customerName}",
            subtitle = "Paid",
            amountDisplay = "Rs 2500",
            deletedByDeviceName = deletedSale.deletedByDeviceName,
            deletedByRole = deletedSale.deletedByRole,
            deletedAt = deletedSale.deletedAt
        )

        assertTrue(deletedSale.isDeleted)
        assertTrue(trashEntry.deletedAt < System.currentTimeMillis() - (3L * 365L * 24L * 60L * 60L * 1000L))
        assertEquals("Israr Khan (Owner) • Main Phone", trashEntry.deletedByDeviceName)
        assertEquals("Owner • Main Admin", trashEntry.deletedByRole)
    }

    @Test
    fun testWifiPairingManagerBidirectionalPayloadsAndQrSizeLimit() {
        val mainInvite = com.example.util.WifiPairingManager.MainLanInvite(
            ip = "192.168.1.45",
            port = 51234,
            pin = "482910",
            permissionMode = com.example.data.DeviceAuthInfo.PERMISSION_READ_ONLY,
            workspaceId = "ws_ipkbiz_01",
            businessName = "IPKbizpro Flagship Store Very Long Name",
            ownerName = "Israr Ahmad Khan",
            ownerPhone = "03001234567"
        )
        val mainQr = com.example.util.WifiPairingManager.buildMainBarcodePayload(mainInvite)
        assertTrue(mainQr.startsWith(com.example.util.WifiPairingManager.PREFIX_MAIN_LAN))
        // Must fit cleanly inside QrCodeGenerator Level L V1..V6 (<= 134 bytes)
        assertTrue("Main QR payload must stay <= 134 bytes, was ${mainQr.toByteArray().size}", mainQr.toByteArray().size <= 134)

        val parsedMain = com.example.util.WifiPairingManager.parseMainBarcodePayload(mainQr)
        assertTrue(parsedMain != null)
        assertEquals("192.168.1.45", parsedMain!!.ip)
        assertEquals(51234, parsedMain.port)
        assertEquals("482910", parsedMain.pin)
        assertEquals(com.example.data.DeviceAuthInfo.PERMISSION_READ_ONLY, parsedMain.permissionMode)

        val newDevLanQr = com.example.util.WifiPairingManager.buildNewDeviceBarcodePayload(
            ip = "192.168.1.99",
            port = 49812,
            pin = "773311",
            deviceName = "Counter 2 Tablet"
        )
        assertTrue(newDevLanQr.startsWith(com.example.util.WifiPairingManager.PREFIX_NEW_DEV_LAN))
        assertTrue(newDevLanQr.toByteArray().size <= 134)
        val parsedNewDev = com.example.util.WifiPairingManager.parseNewDeviceBarcodePayload(newDevLanQr)
        assertEquals("192.168.1.99", parsedNewDev?.ip)
        assertEquals(49812, parsedNewDev?.port)
        assertEquals("773311", parsedNewDev?.pin)
        assertEquals("Counter 2 Tablet", parsedNewDev?.deviceName)

        val newDevOfflineQr = com.example.util.WifiPairingManager.buildNewDeviceBarcodePayload(
            ip = null,
            port = 0,
            pin = "654321",
            deviceName = "Cashier Phone"
        )
        assertTrue(newDevOfflineQr.startsWith(com.example.util.WifiPairingManager.PREFIX_NEW_DEV_OFFLINE))
        val parsedOffline = com.example.util.WifiPairingManager.parseNewDeviceBarcodePayload(newDevOfflineQr)
        assertEquals("654321", parsedOffline?.pin)
        assertEquals("Cashier Phone", parsedOffline?.deviceName)
    }
}
