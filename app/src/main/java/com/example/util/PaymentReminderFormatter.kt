package com.example.util

import com.example.data.entity.CustomerParty
import com.example.data.entity.KhataTransaction
import com.example.data.entity.SaleInvoice
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class ReminderTone(
    val shortLabel: String,
    val subtitle: String
) {
    ROMAN_URDU_ADAB("Roman Urdu (Adab)", "نہایت ادب و احترام (رومن اردو)"),
    URDU_ADAB("اردو (ادب سے)", "خالص اردو میں مہذب یاددہانی"),
    ENGLISH_POLITE("Polite English", "Respectful & courteous English")
}

object PaymentReminderFormatter {

    /**
     * Walks the party's chronological ledger to find the date when the current
     * positive outstanding balance streak began ("is tareekh se rehte hain").
     */
    fun computePendingSinceTimestamp(
        party: CustomerParty,
        transactions: List<KhataTransaction>,
        partySales: List<SaleInvoice> = emptyList()
    ): Long {
        if (party.currentBalance <= 0.005) return 0L

        val validTxs = transactions
            .filter { !it.isDeleted && it.partyId == party.id }
            .sortedWith(compareBy<KhataTransaction> { it.timestamp }.thenBy { it.id })

        if (validTxs.isEmpty()) {
            val earliestDueSale = partySales
                .filter { !it.isDeleted && it.customerId == party.id && it.dueAmount > 0.0 }
                .minOfOrNull { it.timestamp }
            return earliestDueSale
                ?: party.lastTransactionDate.takeIf { it > 0L }
                ?: party.createdAt.takeIf { it > 0L }
                ?: System.currentTimeMillis()
        }

        val netTxDelta = validTxs.sumOf { tx ->
            if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) tx.amount else -tx.amount
        }
        val inferredOpening = party.currentBalance - netTxDelta
        var runningBalance = if (abs(inferredOpening) > 0.01) inferredOpening else 0.0

        val fallbackOpeningTs = party.createdAt.takeIf { it > 0L } ?: validTxs.first().timestamp
        var streakStartTs = if (runningBalance > 0.005) fallbackOpeningTs else 0L

        for (tx in validTxs) {
            val prevBalance = runningBalance
            runningBalance = if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                runningBalance + tx.amount
            } else {
                runningBalance - tx.amount
            }
            if (prevBalance <= 0.005 && runningBalance > 0.005) {
                streakStartTs = tx.timestamp
            } else if (runningBalance <= 0.005) {
                streakStartTs = 0L
            }
        }

        if (streakStartTs > 0L) return streakStartTs

        val firstCreditTs = validTxs
            .firstOrNull { it.transactionType == KhataTransaction.TYPE_GAVE_CREDIT }
            ?.timestamp
        return firstCreditTs
            ?: partySales.filter { !it.isDeleted && it.dueAmount > 0.0 }.minOfOrNull { it.timestamp }
            ?: party.lastTransactionDate.takeIf { it > 0L }
            ?: party.createdAt.takeIf { it > 0L }
            ?: System.currentTimeMillis()
    }

    fun formatDateDisplay(timestamp: Long): String {
        val safeTs = if (timestamp > 0L) timestamp else System.currentTimeMillis()
        return SimpleDateFormat("dd MMM yyyy", Locale.US).format(Date(safeTs))
    }

    fun buildPoliteReminderMessage(
        customerName: String,
        shopName: String,
        formattedBalance: String,
        formattedSinceDate: String,
        tone: ReminderTone = ReminderTone.ROMAN_URDU_ADAB,
        isSupplier: Boolean = false
    ): String {
        val safeName = customerName.trim().ifBlank { "Customer" }
        val safeShop = shopName.trim().ifBlank { "IPKbizpro Store" }
        val safeDate = formattedSinceDate.trim().ifBlank { formatDateDisplay(System.currentTimeMillis()) }

        return when (tone) {
            ReminderTone.ROMAN_URDU_ADAB -> if (!isSupplier) {
                "Assalam-o-Alaikum *$safeName* Sahib/Sahiba,\n" +
                    "Umeed hai aap khairiyat se honge.\n\n" +
                    "Intehai adab aur ehtiram ke sath arz hai ke *$safeShop* ke hisab mein aap ke zimme *$formattedBalance* baqi hain, jo tareekh *$safeDate* se rehte hain.\n\n" +
                    "Aap se guzarish hai ke apni sahulat ke mutabiq yeh raqam ada farma dein. Aap ke taawun ka bohot shukriya.\n\n" +
                    "JazakAllah Khair,\n*$safeShop*"
            } else {
                "Assalam-o-Alaikum *$safeName*,\n" +
                    "Umeed hai aap khairiyat se honge.\n\n" +
                    "Adab se ittila di ja rahi hai ke *$safeShop* par *$formattedBalance* ka hisab tareekh *$safeDate* se baqi hai.\n\n" +
                    "Shukriya,\n*$safeShop*"
            }

            ReminderTone.URDU_ADAB -> if (!isSupplier) {
                "السلام علیکم محترم *$safeName* صاحب/صاحبہ،\n" +
                    "امید ہے آپ خیریت سے ہوں گے۔\n\n" +
                    "نہایت ادب و احترام کے ساتھ گزارش ہے کہ *$safeShop* کے کھاتہ میں آپ کے ذمہ *$formattedBalance* کی رقم تاریخ *$safeDate* سے باقی ہے۔\n\n" +
                    "براہِ کرم اپنی سہولت کے مطابق یہ رقم ادا فرما کر ممنون فرمائیں۔ آپ کے تعاون کا بے حد شکریہ۔\n\n" +
                    "جزاک اللہ خیر،\n*$safeShop*"
            } else {
                "السلام علیکم محترم *$safeName*،\n" +
                    "امید ہے آپ خیریت سے ہوں گے۔\n\n" +
                    "نہایت ادب سے اطلاع ہے کہ *$safeShop* کے ساتھ *$formattedBalance* کا حساب تاریخ *$safeDate* سے باقی ہے۔\n\n" +
                    "شکریہ،\n*$safeShop*"
            }

            ReminderTone.ENGLISH_POLITE -> if (!isSupplier) {
                "Assalam-o-Alaikum Dear *$safeName*,\n" +
                    "We hope you are doing well.\n\n" +
                    "This is a very humble and courteous reminder from *$safeShop* that your remaining balance of *$formattedBalance* has been pending since *$safeDate*.\n\n" +
                    "We kindly request you to clear this amount at your earliest convenience. Thank you sincerely for your continued trust and business.\n\n" +
                    "Warm regards,\n*$safeShop*"
            } else {
                "Assalam-o-Alaikum Dear *$safeName*,\n" +
                    "We hope you are doing well.\n\n" +
                    "A polite update from *$safeShop* regarding the balance of *$formattedBalance* recorded since *$safeDate*.\n\n" +
                    "Best regards,\n*$safeShop*"
            }
        }
    }

    /**
     * Device SMS apps render plain text instead of WhatsApp's *bold* asterisks.
     */
    fun toPlainSmsText(whatsAppFormatted: String): String {
        return whatsAppFormatted.replace("*", "")
    }
}
