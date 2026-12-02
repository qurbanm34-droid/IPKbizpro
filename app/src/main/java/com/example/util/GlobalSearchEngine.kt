package com.example.util

import com.example.data.entity.BusinessExpense
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.VyaparTab
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class SearchCategory(val label: String, val urduLabel: String) {
    ALL("All", "سب"),
    CUSTOMER("Customers", "گاہک"),
    SUPPLIER("Suppliers", "سپلائرز"),
    DIARY("Diary Notes", "ڈائری"),
    KHATA("Khata", "کھاتہ"),
    PRODUCT("Stock", "اسٹاک"),
    SALE("Bills/Sales", "بل/سیل"),
    EXPENSE("Expenses", "اخراجات"),
    PURCHASE("Purchases", "خریداری"),
    CASH_BANK("Cash/Bank", "کیش/بینک")
}

data class GlobalSearchResult(
    val id: String,
    val category: SearchCategory,
    val title: String,
    val subtitle: String,
    val amountDisplay: String,
    val badgeText: String,
    val targetTab: VyaparTab,
    val partyId: Long? = null,
    val productName: String? = null,
    val saleId: Long? = null,
    val diaryEntryId: Long? = null,
    val relevanceScore: Int = 0
)

object GlobalSearchEngine {

    private val numberFormat = DecimalFormat("#,##0.##")

    private fun normalizeNumericQuery(raw: String): String {
        return raw.trim()
            .replace(",", "")
            .replace(" ", "")
            .replace("rs.", "", ignoreCase = true)
            .replace("rs", "", ignoreCase = true)
            .replace("pkr", "", ignoreCase = true)
            .trim()
    }

    private fun formatAmt(currencySymbol: String, value: Double): String {
        val safe = if (value.isFinite()) value else 0.0
        return "$currencySymbol ${numberFormat.format(abs(safe))}"
    }

    private fun formatDate(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date(ts))
    }

    private fun computeMatchScore(
        rawQuery: String,
        primaryTitle: String,
        texts: List<String>,
        amounts: List<Double> = emptyList()
    ): Int {
        val q = rawQuery.trim()
        if (q.isEmpty()) return 0
        val qLower = q.lowercase(Locale.ROOT)
        val qNum = normalizeNumericQuery(q)

        val titleLower = primaryTitle.lowercase(Locale.ROOT)
        if (titleLower == qLower) return 100
        if (titleLower.startsWith(qLower)) return 90
        if (titleLower.contains(qLower)) return 80

        if (qNum.isNotEmpty() && qNum.any { it.isDigit() }) {
            for (amt in amounts) {
                if (!amt.isFinite()) continue
                val absAmt = abs(amt)
                val intStr = absAmt.toLong().toString()
                val twoDecStr = String.format(Locale.ROOT, "%.2f", absAmt)
                val commaStr = numberFormat.format(absAmt).replace(",", "")
                if (intStr == qNum || twoDecStr == qNum || commaStr == qNum) {
                    return 88
                }
                if (intStr.contains(qNum) || twoDecStr.contains(qNum) || commaStr.contains(qNum)) {
                    return 72
                }
            }
        }

        for (t in texts) {
            if (t.isNotBlank() && t.lowercase(Locale.ROOT).contains(qLower)) {
                return 65
            }
        }
        return 0
    }

    fun searchEverything(
        query: String,
        currencySymbol: String = "Rs",
        parties: List<CustomerParty> = emptyList(),
        diaryEntries: List<DiaryEntry> = emptyList(),
        khataTransactions: List<KhataTransaction> = emptyList(),
        products: List<ProductItem> = emptyList(),
        sales: List<SaleInvoice> = emptyList(),
        saleItems: List<SaleInvoiceItem> = emptyList(),
        expenses: List<BusinessExpense> = emptyList(),
        purchases: List<PurchaseInvoice> = emptyList(),
        cashBankAccounts: List<CashBankAccount> = emptyList()
    ): List<GlobalSearchResult> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return emptyList()

        val results = mutableListOf<GlobalSearchResult>()

        // 1. Customers & Suppliers (Names, phones, addresses, balances)
        for (party in parties) {
            if (party.isDeleted) continue
            val isSupplier = party.partyType == CustomerParty.PARTY_TYPE_SUPPLIER
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = party.name,
                texts = listOf(party.name, party.phone, party.address, party.partyType),
                amounts = listOf(party.currentBalance, party.creditLimit)
            )
            if (score > 0) {
                val balLabel = when {
                    party.currentBalance > 0.0 && !isSupplier -> "لینا ہے: ${formatAmt(currencySymbol, party.currentBalance)}"
                    party.currentBalance < 0.0 && !isSupplier -> "ایڈوانس: ${formatAmt(currencySymbol, party.currentBalance)}"
                    party.currentBalance > 0.0 && isSupplier -> "دینا ہے: ${formatAmt(currencySymbol, party.currentBalance)}"
                    else -> "حساب برابر (${formatAmt(currencySymbol, 0.0)})"
                }
                val phoneOrAddr = listOf(party.phone, party.address).filter { it.isNotBlank() }.joinToString(" • ")
                results.add(
                    GlobalSearchResult(
                        id = "party_${party.id}",
                        category = if (isSupplier) SearchCategory.SUPPLIER else SearchCategory.CUSTOMER,
                        title = party.name,
                        subtitle = phoneOrAddr.ifBlank { if (isSupplier) "Supplier (سپلائر)" else "Customer (گاہک)" },
                        amountDisplay = balLabel,
                        badgeText = if (isSupplier) "سپلائر" else "گاہک",
                        targetTab = VyaparTab.KHATA,
                        partyId = party.id,
                        relevanceScore = score
                    )
                )
            }
        }

        // 2. Diary Notes & Reminders
        for (entry in diaryEntries) {
            if (entry.isDeleted) continue
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = entry.title,
                texts = listOf(entry.title, entry.content, entry.partyName, entry.category, entry.priority),
                amounts = if (entry.amount > 0.0) listOf(entry.amount) else emptyList()
            )
            if (score > 0) {
                val subParts = mutableListOf<String>()
                if (entry.content.isNotBlank()) subParts.add(entry.content.take(70))
                if (entry.partyName.isNotBlank()) subParts.add("پارٹی: ${entry.partyName}")
                subParts.add(formatDate(entry.reminderTimestamp ?: entry.entryTimestamp))
                results.add(
                    GlobalSearchResult(
                        id = "diary_${entry.id}",
                        category = SearchCategory.DIARY,
                        title = entry.title,
                        subtitle = subParts.joinToString(" • "),
                        amountDisplay = if (entry.amount > 0.0) formatAmt(currencySymbol, entry.amount) else if (entry.isCompleted) "✅ مکمل" else "📓 نوٹ",
                        badgeText = if (entry.isReminderEnabled) "⏰ ریمائنڈر" else "📓 ڈائری",
                        targetTab = VyaparTab.DIARY,
                        diaryEntryId = entry.id,
                        relevanceScore = score
                    )
                )
            }
        }

        // 3. Khata Ledger Entries
        for (tx in khataTransactions) {
            if (tx.isDeleted) continue
            val isCredit = tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = tx.partyName,
                texts = listOf(tx.partyName, tx.note, tx.collectedByLabel, tx.transactionType),
                amounts = listOf(tx.amount, tx.balanceAfter)
            )
            if (score > 0) {
                val kindLabel = if (isCredit) "ادھار دیا" else "رقم وصول"
                val sub = listOf(
                    kindLabel,
                    tx.note.takeIf { it.isNotBlank() },
                    formatDate(tx.timestamp)
                ).filterNotNull().joinToString(" • ")
                results.add(
                    GlobalSearchResult(
                        id = "khata_${tx.id}",
                        category = SearchCategory.KHATA,
                        title = "${tx.partyName} — $kindLabel",
                        subtitle = sub,
                        amountDisplay = formatAmt(currencySymbol, tx.amount),
                        badgeText = "کھاتہ",
                        targetTab = VyaparTab.KHATA,
                        partyId = tx.partyId,
                        relevanceScore = score - 2
                    )
                )
            }
        }

        // 4. Stock & Products
        for (prod in products) {
            if (prod.isDeleted) continue
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = prod.name,
                texts = listOf(
                    prod.name,
                    prod.category,
                    prod.barcode,
                    prod.skuCode,
                    prod.description,
                    prod.supplierName,
                    prod.unit
                ),
                amounts = listOf(prod.salePrice, prod.purchasePrice, prod.stockQuantity.toDouble())
            )
            if (score > 0) {
                val sub = "${prod.category} • اسٹاک: ${prod.stockQuantity} ${prod.unit}" +
                    if (prod.barcode.isNotBlank()) " • #${prod.barcode}" else ""
                results.add(
                    GlobalSearchResult(
                        id = "product_${prod.id}",
                        category = SearchCategory.PRODUCT,
                        title = prod.name,
                        subtitle = sub,
                        amountDisplay = formatAmt(currencySymbol, prod.salePrice),
                        badgeText = if (prod.isLowStock) "⚠️ کم اسٹاک" else "اسٹاک",
                        targetTab = VyaparTab.STOCK,
                        productName = prod.name,
                        relevanceScore = score
                    )
                )
            }
        }

        // 5. Sales Invoices & Sold Items
        val itemsBySaleId = saleItems.groupBy { it.saleId }
        for (sale in sales) {
            if (sale.isDeleted) continue
            val itemsForSale = itemsBySaleId[sale.id].orEmpty()
            val itemNamesText = itemsForSale.joinToString(", ") { it.productName }
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = "${sale.invoiceNumber} ${sale.customerName}",
                texts = listOf(
                    sale.invoiceNumber,
                    sale.customerName,
                    sale.note,
                    sale.paymentStatus,
                    itemNamesText
                ),
                amounts = listOf(sale.grandTotal, sale.paidAmount, sale.dueAmount)
            )
            if (score > 0) {
                val itemsHint = if (itemsForSale.isNotEmpty()) {
                    " • ${itemsForSale.take(2).joinToString(", ") { it.productName }}"
                } else ""
                results.add(
                    GlobalSearchResult(
                        id = "sale_${sale.id}",
                        category = SearchCategory.SALE,
                        title = "${sale.invoiceNumber} — ${sale.customerName}",
                        subtitle = "${sale.paymentStatus} • ${formatDate(sale.timestamp)}$itemsHint",
                        amountDisplay = formatAmt(currencySymbol, sale.grandTotal),
                        badgeText = "بل/سیل",
                        targetTab = VyaparTab.REPORTS,
                        saleId = sale.id,
                        relevanceScore = score
                    )
                )
            }
        }

        // 6. Business Expenses
        for (exp in expenses) {
            if (exp.isDeleted) continue
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = exp.category,
                texts = listOf(exp.category, exp.note),
                amounts = listOf(exp.amount)
            )
            if (score > 0) {
                results.add(
                    GlobalSearchResult(
                        id = "expense_${exp.id}",
                        category = SearchCategory.EXPENSE,
                        title = exp.category,
                        subtitle = listOf(exp.note.takeIf { it.isNotBlank() }, formatDate(exp.timestamp))
                            .filterNotNull().joinToString(" • "),
                        amountDisplay = formatAmt(currencySymbol, exp.amount),
                        badgeText = "خرچہ",
                        targetTab = VyaparTab.EXPENSES,
                        relevanceScore = score - 1
                    )
                )
            }
        }

        // 7. Purchases
        for (pur in purchases) {
            if (pur.isDeleted) continue
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = "${pur.invoiceNumber} ${pur.supplierName}",
                texts = listOf(pur.invoiceNumber, pur.supplierName, pur.note, pur.paymentStatus),
                amounts = listOf(pur.grandTotal, pur.paidAmount, pur.dueAmount)
            )
            if (score > 0) {
                results.add(
                    GlobalSearchResult(
                        id = "purchase_${pur.id}",
                        category = SearchCategory.PURCHASE,
                        title = "${pur.invoiceNumber} — ${pur.supplierName}",
                        subtitle = "${pur.paymentStatus} • ${formatDate(pur.timestamp)}",
                        amountDisplay = formatAmt(currencySymbol, pur.grandTotal),
                        badgeText = "خریداری",
                        targetTab = VyaparTab.PURCHASES,
                        relevanceScore = score - 1
                    )
                )
            }
        }

        // 8. Cash & Bank Accounts
        for (acc in cashBankAccounts) {
            if (acc.isDeleted) continue
            val score = computeMatchScore(
                rawQuery = trimmed,
                primaryTitle = acc.accountName,
                texts = listOf(acc.accountName, acc.bankName, acc.accountNumber, acc.accountType),
                amounts = listOf(acc.currentBalance, acc.openingBalance)
            )
            if (score > 0) {
                val sub = listOf(acc.accountType, acc.bankName.takeIf { it.isNotBlank() }, acc.accountNumber.takeIf { it.isNotBlank() })
                    .filterNotNull().joinToString(" • ")
                results.add(
                    GlobalSearchResult(
                        id = "cashbank_${acc.id}",
                        category = SearchCategory.CASH_BANK,
                        title = acc.accountName,
                        subtitle = sub,
                        amountDisplay = formatAmt(currencySymbol, acc.currentBalance),
                        badgeText = if (acc.accountType == CashBankAccount.TYPE_BANK) "بینک" else "کیش",
                        targetTab = VyaparTab.CASH_BANK,
                        relevanceScore = score - 1
                    )
                )
            }
        }

        return results.sortedWith(
            compareByDescending<GlobalSearchResult> { it.relevanceScore }
                .thenBy { it.category.ordinal }
                .thenBy { it.title }
        )
    }
}
