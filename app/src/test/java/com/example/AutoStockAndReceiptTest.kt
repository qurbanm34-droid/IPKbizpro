package com.example

import com.example.data.BusinessStockCatalog
import com.example.data.BusinessTrade
import com.example.data.entity.CustomerParty
import com.example.data.entity.KhataTransaction
import com.example.util.PaymentReminderFormatter
import com.example.util.ReminderTone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoStockAndReceiptTest {

    @Test
    fun `detectBusinessTrade identifies trade from Roman Urdu and English shop names`() {
        assertEquals(
            BusinessTrade.CROCKERY,
            BusinessStockCatalog.detectBusinessTrade("Al-Noor Karakri & Bartan Store", "")
        )
        assertEquals(
            BusinessTrade.MOBILE_REPAIR,
            BusinessStockCatalog.detectBusinessTrade("Bilal Mobile Repairing", "Phosh & Cover")
        )
        assertEquals(
            BusinessTrade.MOBILE_SHOP,
            BusinessStockCatalog.detectBusinessTrade("City Mobile Telecom", "Smartphones")
        )
        assertEquals(
            BusinessTrade.PHOTOSTATE,
            BusinessStockCatalog.detectBusinessTrade("Star Photostate & Print Center", "")
        )
        assertEquals(
            BusinessTrade.HARDWARE,
            BusinessStockCatalog.detectBusinessTrade("Bismillah Hardware & Paints", "")
        )
        assertEquals(
            BusinessTrade.PHARMACY,
            BusinessStockCatalog.detectBusinessTrade("Shifa Medical Store", "Pharmacy")
        )
        assertEquals(
            BusinessTrade.GARMENTS,
            BusinessStockCatalog.detectBusinessTrade("Madina Kapra & Garments", "")
        )
        assertEquals(
            BusinessTrade.GROCERY,
            BusinessStockCatalog.detectBusinessTrade("Rehman Karyana Store", "")
        )
        assertEquals(
            BusinessTrade.GENERAL,
            BusinessStockCatalog.detectBusinessTrade("Alpha Enterprises", "Trading")
        )
    }

    @Test
    fun `buildStarterProductsForTrade filters selected items skips existing and generates deterministic syncIds`() {
        val entries = BusinessStockCatalog.catalogEntriesForTrade(BusinessTrade.MOBILE_REPAIR)
        assertTrue(entries.size >= 5)

        val picked1 = entries[0].name
        val picked2 = entries[1].name
        val picked3 = entries[2].name

        val generated = BusinessStockCatalog.buildStarterProductsForTrade(
            trade = BusinessTrade.MOBILE_REPAIR,
            businessId = 4L,
            businessSyncId = "biz_mrep_04",
            existingProductNames = setOf("  ${picked1.lowercase()}  "),
            selectedEntryNames = setOf(picked1, picked2, picked3)
        )

        // picked1 already exists -> skipped; only picked2 and picked3 should be built
        assertEquals(2, generated.size)
        assertEquals(listOf(picked2, picked3), generated.map { it.name })
        assertTrue(generated.all { it.syncId.startsWith("prd_starter_biz_mrep_04_mobile_repair_") })
        assertEquals(2, generated.map { it.syncId }.distinct().size)
        assertEquals(4L, generated[0].businessId)
        assertEquals("biz_mrep_04", generated[0].businessSyncId)
    }

    @Test
    fun `computePendingSinceTimestamp returns earliest unpaid streak start date`() {
        val t1 = 1_700_000_000_000L
        val t2 = 1_700_500_000_000L
        val t3 = 1_701_000_000_000L
        val t4 = 1_701_500_000_000L

        // Case A: Multiple unpaid credits -> earliest credit timestamp (t1)
        val partyA = CustomerParty(id = 10L, name = "Tariq", currentBalance = 2500.0, createdAt = t1)
        val txsA = listOf(
            KhataTransaction(
                id = 1L,
                partyId = 10L,
                partyName = "Tariq",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 1500.0,
                balanceAfter = 1500.0,
                timestamp = t1
            ),
            KhataTransaction(
                id = 2L,
                partyId = 10L,
                partyName = "Tariq",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 1000.0,
                balanceAfter = 2500.0,
                timestamp = t2
            )
        )
        assertEquals(t1, PaymentReminderFormatter.computePendingSinceTimestamp(partyA, txsA))

        // Case B: Settled to zero mid-ledger at t2, then new credit at t3 + partial payment at t4 -> t3!
        val partyB = CustomerParty(id = 11L, name = "Salman", currentBalance = 800.0, createdAt = t1)
        val txsB = listOf(
            KhataTransaction(
                id = 1L,
                partyId = 11L,
                partyName = "Salman",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 1000.0,
                balanceAfter = 1000.0,
                timestamp = t1
            ),
            KhataTransaction(
                id = 2L,
                partyId = 11L,
                partyName = "Salman",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
                amount = 1000.0,
                balanceAfter = 0.0,
                timestamp = t2
            ),
            KhataTransaction(
                id = 3L,
                partyId = 11L,
                partyName = "Salman",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_GAVE_CREDIT,
                amount = 1200.0,
                balanceAfter = 1200.0,
                timestamp = t3
            ),
            KhataTransaction(
                id = 4L,
                partyId = 11L,
                partyName = "Salman",
                partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                transactionType = KhataTransaction.TYPE_RECEIVED_PAYMENT,
                amount = 400.0,
                balanceAfter = 800.0,
                timestamp = t4
            )
        )
        assertEquals(t3, PaymentReminderFormatter.computePendingSinceTimestamp(partyB, txsB))

        // Case C: Opening balance with no ledger rows -> falls back to party lastTransactionDate/createdAt
        val partyC = CustomerParty(
            id = 12L,
            name = "Kamran",
            currentBalance = 3000.0,
            lastTransactionDate = t2,
            createdAt = t1
        )
        assertEquals(t2, PaymentReminderFormatter.computePendingSinceTimestamp(partyC, emptyList()))
    }

    @Test
    fun `buildPoliteReminderMessage supports all respectful tones and plain SMS stripping`() {
        val roman = PaymentReminderFormatter.buildPoliteReminderMessage(
            customerName = "Haji Akram",
            shopName = "Al-Noor Crockery",
            formattedBalance = "Rs 4,500",
            formattedSinceDate = "12 Oct 2026",
            tone = ReminderTone.ROMAN_URDU_ADAB,
            isSupplier = false
        )
        assertTrue(roman.contains("Assalam-o-Alaikum"))
        assertTrue(roman.contains("adab aur ehtiram"))
        assertTrue(roman.contains("Rs 4,500"))
        assertTrue(roman.contains("12 Oct 2026"))
        assertTrue(roman.contains("*Haji Akram*"))

        val plainSms = PaymentReminderFormatter.toPlainSmsText(roman)
        assertFalse(plainSms.contains("*"))
        assertTrue(plainSms.contains("Haji Akram"))
        assertTrue(plainSms.contains("Al-Noor Crockery"))

        val urdu = PaymentReminderFormatter.buildPoliteReminderMessage(
            customerName = "حاجی اکرم",
            shopName = "النور کراکری",
            formattedBalance = "Rs 4,500",
            formattedSinceDate = "12 Oct 2026",
            tone = ReminderTone.URDU_ADAB
        )
        assertTrue(urdu.contains("نہایت ادب و احترام"))
        assertTrue(urdu.contains("12 Oct 2026"))

        val english = PaymentReminderFormatter.buildPoliteReminderMessage(
            customerName = "Haji Akram",
            shopName = "Al-Noor Crockery",
            formattedBalance = "Rs 4,500",
            formattedSinceDate = "12 Oct 2026",
            tone = ReminderTone.ENGLISH_POLITE
        )
        assertTrue(english.contains("courteous reminder"))
        assertTrue(english.contains("pending since *12 Oct 2026*"))
    }
}
