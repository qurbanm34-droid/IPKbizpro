package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.KhataTransaction
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Generates clean A4 PDF account statements for a single customer/party,
 * including customer summary, itemized bills & purchased items, and Khata ledger entries.
 */
object CustomerPdfHelper {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 34f
    private const val TOP_MARGIN = 34f
    private const val BOTTOM_LIMIT = 795f

    private fun fmtMoney(amount: Double, currency: String): String {
        val nf = NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }
        return "$currency ${nf.format(amount)}"
    }

    private fun fmtDate(ts: Long): String =
        SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(ts))

    private fun fmtShortDate(ts: Long): String =
        SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()).format(Date(ts))

    fun suggestedPdfFileName(party: CustomerParty): String {
        val cleanName = party.name.trim().replace("[^a-zA-Z0-9_\\-]".toRegex(), "_").ifBlank { "Customer" }
        val dateStr = SimpleDateFormat("ddMMyyyy", Locale.getDefault()).format(Date())
        return "Khata_${cleanName}_$dateStr.pdf"
    }

    fun generateCustomerStatementPdfBytes(
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeCustomerStatementPdf(
            outputStream = baos,
            settings = settings,
            party = party,
            partySales = partySales,
            saleItemsBySaleId = saleItemsBySaleId,
            transactions = transactions
        )
        return baos.toByteArray()
    }

    fun writeCustomerStatementPdf(
        outputStream: OutputStream,
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ) {
        val rendered = try {
            val tmp = ByteArrayOutputStream()
            writeNativeAndroidPdf(tmp, settings, party, partySales, saleItemsBySaleId, transactions)
            tmp.toByteArray()
        } catch (_: Throwable) {
            buildFallbackTextPdfBytes(settings, party, partySales, saleItemsBySaleId, transactions)
        }
        outputStream.write(rendered)
        outputStream.flush()
    }

    private fun writeNativeAndroidPdf(
        outputStream: OutputStream,
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ) {
        val doc = PdfDocument()

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 16f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 9.5f
        }
        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 9.2f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8.4f
        }
        val debitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#047857")
            textSize = 9.2f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val fillNavy = Paint().apply { color = Color.parseColor("#1E3A8A") }
        val fillSlate = Paint().apply { color = Color.parseColor("#0F172A") }
        val fillSoftBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val fillAltRow = Paint().apply { color = Color.parseColor("#F1F5F9") }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }

        var pageNum = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
        var canvas = page.canvas
        var y = TOP_MARGIN

        fun drawFooter(c: Canvas, pNum: Int) {
            c.drawLine(MARGIN_X, PAGE_HEIGHT - 34f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 34f, borderPaint)
            c.drawText(
                "${settings.shopName} • ${settings.invoiceFooter}".take(78),
                MARGIN_X,
                PAGE_HEIGHT - 20f,
                mutedPaint
            )
            val pText = "Page $pNum"
            c.drawText(pText, PAGE_WIDTH - MARGIN_X - mutedPaint.measureText(pText), PAGE_HEIGHT - 20f, mutedPaint)
        }

        fun ensureSpace(neededHeight: Float) {
            if (y + neededHeight > BOTTOM_LIMIT) {
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = TOP_MARGIN
                // Compact continuation header
                canvas.drawText(
                    "${settings.shopName} — Customer Statement: ${party.name} (Cont.)",
                    MARGIN_X,
                    y + 10f,
                    mutedPaint
                )
                y += 22f
            }
        }

        // 1. TOP BUSINESS BANNER
        val bannerRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 66f)
        canvas.drawRoundRect(bannerRect, 8f, 8f, fillNavy)
        canvas.drawText(settings.shopName.ifBlank { "IPKbizpro" }.take(38), MARGIN_X + 14f, y + 24f, titlePaint)
        canvas.drawText(
            "Owner: ${settings.ownerName} • Ph: ${settings.phone}".take(65),
            MARGIN_X + 14f,
            y + 40f,
            headerSubPaint
        )
        if (settings.address.isNotBlank()) {
            canvas.drawText(settings.address.take(70), MARGIN_X + 14f, y + 54f, headerSubPaint)
        }
        val rightLabel = "CUSTOMER STATEMENT"
        canvas.drawText(
            rightLabel,
            PAGE_WIDTH - MARGIN_X - 14f - boldBodyPaint.measureText(rightLabel),
            y + 24f,
            Paint(boldBodyPaint).apply { color = Color.parseColor("#FDE68A") }
        )
        val genDate = fmtDate(System.currentTimeMillis())
        canvas.drawText(
            genDate,
            PAGE_WIDTH - MARGIN_X - 14f - headerSubPaint.measureText(genDate),
            y + 40f,
            headerSubPaint
        )
        y += 80f

        // 2. CUSTOMER PROFILE & CURRENT BALANCE CARD
        val profileRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 64f)
        canvas.drawRoundRect(profileRect, 8f, 8f, fillSoftBg)
        canvas.drawRoundRect(profileRect, 8f, 8f, borderPaint)

        canvas.drawText("Customer / Party:", MARGIN_X + 12f, y + 17f, mutedPaint)
        canvas.drawText(party.name.take(36), MARGIN_X + 12f, y + 32f, sectionTitlePaint)
        val contactLine = listOfNotNull(
            party.phone.takeIf { it.isNotBlank() }?.let { "Ph: $it" },
            party.address.takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { "No phone/address" }
        canvas.drawText(contactLine.take(54), MARGIN_X + 12f, y + 48f, bodyPaint)

        val balTitle = when {
            party.currentBalance > 0 ->
                if (party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) "Remaining Udhar (Lena Hai)" else "Payable (Dena Hai)"
            party.currentBalance < 0 -> "Advance / Jama"
            else -> "Account Settled"
        }
        val balAmtText = fmtMoney(abs(party.currentBalance), settings.currencySymbol)
        val balPaint = if (party.currentBalance > 0) Paint(debitPaint).apply { textSize = 14f }
        else Paint(creditPaint).apply { textSize = 14f }

        canvas.drawText(
            balTitle,
            PAGE_WIDTH - MARGIN_X - 12f - mutedPaint.measureText(balTitle),
            y + 20f,
            mutedPaint
        )
        canvas.drawText(
            balAmtText,
            PAGE_WIDTH - MARGIN_X - 12f - balPaint.measureText(balAmtText),
            y + 42f,
            balPaint
        )
        y += 78f

        // 3. SUMMARY KPI BOXES
        val totalCreditGiven = transactions.filter { it.transactionType == KhataTransaction.TYPE_GAVE_CREDIT }.sumOf { it.amount }
        val totalPaidReceived = transactions.filter { it.transactionType == KhataTransaction.TYPE_RECEIVED_PAYMENT }.sumOf { it.amount }
        val totalBilled = partySales.sumOf { it.grandTotal }

        val boxGap = 8f
        val boxW = ((PAGE_WIDTH - MARGIN_X * 2) - boxGap * 3) / 4f
        val summaries = listOf(
            Triple("Total Bills", "${partySales.size} (${fmtMoney(totalBilled, settings.currencySymbol)})", false),
            Triple("Total Udhar/Debit", fmtMoney(totalCreditGiven, settings.currencySymbol), true),
            Triple("Total Paid/Credit", fmtMoney(totalPaidReceived, settings.currencySymbol), false),
            Triple("Net Balance", fmtMoney(party.currentBalance, settings.currencySymbol), party.currentBalance > 0)
        )
        summaries.forEachIndexed { idx, (label, value, isRed) ->
            val left = MARGIN_X + idx * (boxW + boxGap)
            val rect = RectF(left, y, left + boxW, y + 42f)
            canvas.drawRoundRect(rect, 6f, 6f, fillSoftBg)
            canvas.drawRoundRect(rect, 6f, 6f, borderPaint)
            canvas.drawText(label, left + 8f, y + 14f, mutedPaint)
            canvas.drawText(
                value.take(19),
                left + 8f,
                y + 32f,
                if (isRed) debitPaint else boldBodyPaint
            )
        }
        y += 58f

        // 4. BILLS & PURCHASED ITEMS SECTION (IF ANY BILLS EXIST)
        if (partySales.isNotEmpty()) {
            ensureSpace(48f)
            canvas.drawText("Bills & Purchased Items (${partySales.size})", MARGIN_X, y + 12f, sectionTitlePaint)
            y += 20f

            for (sale in partySales) {
                val items = saleItemsBySaleId[sale.id].orEmpty()
                val estHeight = 36f + (items.size.coerceAtLeast(1) * 16f) + 12f
                ensureSpace(estHeight.coerceAtMost(160f))

                // Bill Header strip
                val stripRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 20f)
                canvas.drawRect(stripRect, fillAltRow)
                canvas.drawRect(stripRect, borderPaint)
                canvas.drawText(
                    "${sale.invoiceNumber} • ${fmtShortDate(sale.timestamp)} • ${sale.paymentStatus}",
                    MARGIN_X + 8f,
                    y + 13.5f,
                    boldBodyPaint
                )
                val billTotals = "Total: ${fmtMoney(sale.grandTotal, settings.currencySymbol)} | Paid: ${fmtMoney(sale.paidAmount, settings.currencySymbol)} | Due: ${fmtMoney(sale.dueAmount, settings.currencySymbol)}"
                canvas.drawText(
                    billTotals,
                    PAGE_WIDTH - MARGIN_X - 8f - mutedPaint.measureText(billTotals),
                    y + 13.5f,
                    mutedPaint
                )
                y += 20f

                if (items.isEmpty()) {
                    ensureSpace(18f)
                    canvas.drawText("  • Direct Bill / Note: ${sale.note.ifBlank { "Goods Purchased" }.take(68)}", MARGIN_X + 8f, y + 12f, bodyPaint)
                    y += 18f
                } else {
                    items.forEach { item ->
                        ensureSpace(16f)
                        val leftTxt = "  • ${item.productName.take(36)} (Qty: ${item.quantity} x ${fmtMoney(item.salePrice, settings.currencySymbol)})"
                        val rightTxt = fmtMoney(item.totalPrice, settings.currencySymbol)
                        canvas.drawText(leftTxt, MARGIN_X + 8f, y + 12f, bodyPaint)
                        canvas.drawText(
                            rightTxt,
                            PAGE_WIDTH - MARGIN_X - 8f - bodyPaint.measureText(rightTxt),
                            y + 12f,
                            bodyPaint
                        )
                        y += 16f
                    }
                }
                y += 6f
            }
            y += 8f
        }

        // 5. KHATA LEDGER STATEMENT TABLE
        ensureSpace(50f)
        canvas.drawText("Khata Ledger History (${transactions.size} entries)", MARGIN_X, y + 12f, sectionTitlePaint)
        y += 20f

        val colDateX = MARGIN_X + 6f
        val colDescX = MARGIN_X + 94f
        val colTypeX = MARGIN_X + 290f
        val colAmtX = MARGIN_X + 382f
        val colBalX = PAGE_WIDTH - MARGIN_X - 6f

        fun drawLedgerHeader() {
            val hRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 22f)
            canvas.drawRect(hRect, fillSlate)
            canvas.drawText("Date", colDateX, y + 14.5f, tableHeaderPaint)
            canvas.drawText("Description / Collector", colDescX, y + 14.5f, tableHeaderPaint)
            canvas.drawText("Type", colTypeX, y + 14.5f, tableHeaderPaint)
            canvas.drawText("Amount", colAmtX, y + 14.5f, tableHeaderPaint)
            val balHdr = "Balance"
            canvas.drawText(balHdr, colBalX - tableHeaderPaint.measureText(balHdr), y + 14.5f, tableHeaderPaint)
            y += 22f
        }

        drawLedgerHeader()

        if (transactions.isEmpty()) {
            val emptyRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 28f)
            canvas.drawRect(emptyRect, borderPaint)
            canvas.drawText("No ledger entries recorded yet.", MARGIN_X + 12f, y + 18f, mutedPaint)
            y += 32f
        } else {
            val chronological = transactions.sortedWith(compareBy<KhataTransaction>({ it.timestamp }, { it.id }))
            chronological.forEachIndexed { idx, tx ->
                if (y + 24f > BOTTOM_LIMIT) {
                    ensureSpace(48f)
                    drawLedgerHeader()
                }
                val rowRect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 22f)
                if (idx % 2 == 1) canvas.drawRect(rowRect, fillAltRow)
                canvas.drawRect(rowRect, borderPaint)

                val isCredit = tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT
                val dateStr = fmtShortDate(tx.timestamp)
                val collector = tx.collectedByLabel.ifBlank { tx.createdByDeviceName.ifBlank { "Admin" } }
                val desc = listOfNotNull(
                    tx.note.takeIf { it.isNotBlank() },
                    "($collector)"
                ).joinToString(" ").take(36)

                canvas.drawText(dateStr, colDateX, y + 14.5f, bodyPaint)
                canvas.drawText(desc, colDescX, y + 14.5f, bodyPaint)
                canvas.drawText(
                    if (isCredit) "Gave (Udhar)" else "Received",
                    colTypeX,
                    y + 14.5f,
                    if (isCredit) debitPaint else creditPaint
                )
                canvas.drawText(
                    fmtMoney(tx.amount, settings.currencySymbol),
                    colAmtX,
                    y + 14.5f,
                    if (isCredit) debitPaint else creditPaint
                )
                val balStr = fmtMoney(tx.balanceAfter, settings.currencySymbol)
                canvas.drawText(balStr, colBalX - boldBodyPaint.measureText(balStr), y + 14.5f, boldBodyPaint)
                y += 22f
            }
        }

        drawFooter(canvas, pageNum)
        doc.finishPage(page)

        doc.writeTo(outputStream)
        outputStream.flush()
        doc.close()
    }

    private fun buildFallbackTextPdfBytes(
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ): ByteArray {
        fun escPdf(s: String): String = s
            .replace("\\", "\\\\")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .filter { it.code in 32..126 }

        val lines = mutableListOf(
            "${settings.shopName.ifBlank { "IPKbizpro" }} - CUSTOMER STATEMENT",
            "Customer: ${party.name} | Ph: ${party.phone.ifBlank { "-" }}",
            "Current Balance: ${fmtMoney(party.currentBalance, settings.currencySymbol)}",
            "Bills: ${partySales.size} | Ledger Entries: ${transactions.size}",
            "------------------------------------------------------------"
        )
        partySales.take(12).forEach { s ->
            lines += "Bill ${s.invoiceNumber}: Total ${fmtMoney(s.grandTotal, settings.currencySymbol)}, Due ${fmtMoney(s.dueAmount, settings.currencySymbol)}"
            saleItemsBySaleId[s.id].orEmpty().take(5).forEach { itm ->
                lines += "  - ${itm.productName} x${itm.quantity} = ${fmtMoney(itm.totalPrice, settings.currencySymbol)}"
            }
        }
        transactions.sortedWith(compareBy({ it.timestamp }, { it.id })).take(25).forEach { tx ->
            val kind = if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) "Gave" else "Paid"
            lines += "${fmtShortDate(tx.timestamp)} [$kind] ${fmtMoney(tx.amount, settings.currencySymbol)} Bal:${fmtMoney(tx.balanceAfter, settings.currencySymbol)} ${tx.note}"
        }

        val streamBody = buildString {
            append("BT\n/F1 10 Tf\n40 790 Td\n14 TL\n")
            lines.take(48).forEachIndexed { idx, line ->
                if (idx > 0) append("T*\n")
                append("(${escPdf(line.take(86))}) Tj\n")
            }
            append("ET\n")
        }.toByteArray(Charsets.US_ASCII)

        val objs = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R /Resources << /Font << /F1 5 0 R >> >> >>\nendobj\n",
            "4 0 obj\n<< /Length ${streamBody.size} >>\nstream\n${String(streamBody, Charsets.US_ASCII)}endstream\nendobj\n",
            "5 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n"
        )

        val out = ByteArrayOutputStream()
        out.write("%PDF-1.4\n".toByteArray(Charsets.US_ASCII))
        val offsets = mutableListOf<Int>()
        objs.forEach { obj ->
            offsets += out.size()
            out.write(obj.toByteArray(Charsets.US_ASCII))
        }
        val xrefOffset = out.size()
        out.write("xref\n0 ${objs.size + 1}\n0000000000 65535 f \n".toByteArray(Charsets.US_ASCII))
        offsets.forEach { off ->
            out.write(String.format(Locale.US, "%010d 00000 n \n", off).toByteArray(Charsets.US_ASCII))
        }
        out.write("trailer\n<< /Size ${objs.size + 1} /Root 1 0 R >>\nstartxref\n$xrefOffset\n%%EOF\n".toByteArray(Charsets.US_ASCII))
        return out.toByteArray()
    }

    fun writeCustomerPdfToUri(
        context: Context,
        uri: Uri,
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writeCustomerStatementPdf(out, settings, party, partySales, saleItemsBySaleId, transactions)
            } ?: return false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun shareCustomerPdf(
        context: Context,
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<KhataTransaction>
    ) {
        try {
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val pdfFile = File(pdfDir, suggestedPdfFileName(party))
            FileOutputStream(pdfFile).use { fos ->
                writeCustomerStatementPdf(fos, settings, party, partySales, saleItemsBySaleId, transactions)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", pdfFile)
            val summary = "Assalam-o-Alaikum ${party.name},\n" +
                "${settings.shopName} Khata Statement PDF attached.\n" +
                "Current Balance: ${fmtMoney(party.currentBalance, settings.currencySymbol)}"

            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${party.name} - Khata Statement (${settings.shopName})")
                putExtra(Intent.EXTRA_TEXT, summary)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share Customer PDF Statement").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        } catch (e: Exception) {
            Toast.makeText(context, "PDF share error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
        }
    }

    enum class PdfExportFilter(val label: String) {
        ALL_CUSTOMERS("All Customers"),
        ZERO_BALANCE("Zero Balance (Rs 0)"),
        DEBIT_DUE("Debit / Due Only (You'll Get)"),
        CREDIT_ADVANCE("Credit / Advance Only (You'll Give)"),
        SUPPLIERS("Suppliers Ledger"),
        STOCKLIST("Stocklist Inventory"),
        REPORTS("Financial & Sales Summary")
    }

    fun suggestedBulkPdfFileName(filter: PdfExportFilter, customTag: String = ""): String {
        val dateStr = SimpleDateFormat("ddMMyyyy", Locale.getDefault()).format(Date())
        val slug = filter.name.lowercase(Locale.US)
        val extra = customTag.trim().replace("[^a-zA-Z0-9_\\-]".toRegex(), "_")
        return if (extra.isNotBlank()) "IPKbizpro_${slug}_${extra}_$dateStr.pdf" else "IPKbizpro_${slug}_$dateStr.pdf"
    }

    fun filterPartiesForExport(
        parties: List<CustomerParty>,
        filter: PdfExportFilter
    ): List<CustomerParty> {
        return when (filter) {
            PdfExportFilter.ALL_CUSTOMERS -> parties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER }
            PdfExportFilter.ZERO_BALANCE -> parties.filter {
                it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && abs(it.currentBalance) < 0.01
            }
            PdfExportFilter.DEBIT_DUE -> parties.filter {
                it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance >= 0.01
            }
            PdfExportFilter.CREDIT_ADVANCE -> parties.filter {
                it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance <= -0.01
            }
            PdfExportFilter.SUPPLIERS -> parties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER }
            else -> emptyList()
        }.sortedByDescending { abs(it.currentBalance) }
    }

    fun writeBulkFilteredPdf(
        outputStream: OutputStream,
        settings: BusinessSettings,
        filter: PdfExportFilter,
        allParties: List<CustomerParty>,
        allTransactions: List<KhataTransaction>,
        allProducts: List<com.example.data.entity.ProductItem> = emptyList(),
        allSales: List<SaleInvoice> = emptyList(),
        stockListFilter: String = "ALL"
    ) {
        val doc = PdfDocument()
        val headerBgPaint = Paint().apply { color = Color.parseColor("#0D2B6B") }
        val tableHeaderBgPaint = Paint().apply { color = Color.parseColor("#1E3A8A") }
        val zebraPaint = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val linePaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            strokeWidth = 0.8f
        }
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val headerSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            textSize = 8.8f
        }
        val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.8f
        }
        val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val debitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#B91C1C")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val creditPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#047857")
            textSize = 8.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val tableHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 8f
        }

        var pageNum = 0
        var page: PdfDocument.Page? = null
        var canvas: Canvas? = null
        var y = TOP_MARGIN

        fun startPage(subtitle: String) {
            page?.let { p ->
                canvas?.let { c ->
                    c.drawText("IPKbizpro • ${filter.label} • Page $pageNum", MARGIN_X, 822f, mutedPaint)
                }
                doc.finishPage(p)
            }
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            canvas = page!!.canvas
            val c = canvas!!
            c.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 58f, headerBgPaint)
            c.drawText(settings.shopName.ifBlank { "IPKbizpro" }, MARGIN_X, 24f, titlePaint)
            c.drawText(subtitle, MARGIN_X, 42f, headerSubPaint)
            y = 74f
        }

        fun ensureSpace(neededHeight: Float, repeatSubtitle: String, onNewPage: () -> Unit = {}) {
            if (y + neededHeight > BOTTOM_LIMIT) {
                startPage(repeatSubtitle)
                onNewPage()
            }
        }

        val generatedDate = SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date())

        when (filter) {
            PdfExportFilter.STOCKLIST -> {
                val filteredProducts = allProducts.filter { !it.isArchived && (stockListFilter == "ALL" || it.stockListName.equals(stockListFilter, true)) }
                val sub = "Stocklist Report ($stockListFilter) • ${filteredProducts.size} Items • $generatedDate"
                startPage(sub)
                fun drawStockHeader() {
                    val c = canvas!!
                    c.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 20f, tableHeaderBgPaint)
                    c.drawText("Item Name", MARGIN_X + 6f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Stocklist", 245f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Qty", 355f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Purchase", 405f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Sale", 485f, y + 13.5f, tableHeaderPaint)
                    y += 22f
                }
                drawStockHeader()
                filteredProducts.forEachIndexed { idx, p ->
                    ensureSpace(20f, sub) { drawStockHeader() }
                    val c = canvas!!
                    if (idx % 2 == 1) c.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 18f, zebraPaint)
                    c.drawText(p.name.take(32), MARGIN_X + 6f, y + 12.5f, boldBodyPaint)
                    c.drawText(p.stockListName.take(16), 245f, y + 12.5f, bodyPaint)
                    c.drawText("${p.stockQuantity} ${p.unit}".take(10), 355f, y + 12.5f, bodyPaint)
                    c.drawText(fmtMoney(p.purchasePrice, settings.currencySymbol), 405f, y + 12.5f, bodyPaint)
                    c.drawText(fmtMoney(p.salePrice, settings.currencySymbol), 485f, y + 12.5f, creditPaint)
                    y += 18f
                }
            }

            PdfExportFilter.REPORTS -> {
                val sub = "Financial & Sales Summary Report • ${allSales.size} Bills • $generatedDate"
                startPage(sub)
                val c0 = canvas!!
                val totalSalesAmt = allSales.sumOf { it.grandTotal }
                val totalPaidAmt = allSales.sumOf { it.paidAmount }
                val totalDueAmt = allSales.sumOf { it.dueAmount }
                val totalCustReceivable = allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0 }.sumOf { it.currentBalance }
                val totalSupPayable = allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && it.currentBalance > 0 }.sumOf { it.currentBalance }
                val totalStockVal = allProducts.filter { !it.isArchived }.sumOf { it.purchasePrice * it.stockQuantity }

                c0.drawText("Summary Metrics", MARGIN_X, y, sectionPaint); y += 18f
                c0.drawText("Total Sales: ${fmtMoney(totalSalesAmt, settings.currencySymbol)}  |  Paid: ${fmtMoney(totalPaidAmt, settings.currencySymbol)}  |  Due: ${fmtMoney(totalDueAmt, settings.currencySymbol)}", MARGIN_X, y, boldBodyPaint); y += 15f
                c0.drawText("Customer Receivables: ${fmtMoney(totalCustReceivable, settings.currencySymbol)}  |  Supplier Payables: ${fmtMoney(totalSupPayable, settings.currencySymbol)}", MARGIN_X, y, bodyPaint); y += 15f
                c0.drawText("Inventory Valuation (Cost): ${fmtMoney(totalStockVal, settings.currencySymbol)}", MARGIN_X, y, bodyPaint); y += 22f

                fun drawSalesHdr() {
                    val c = canvas!!
                    c.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 20f, tableHeaderBgPaint)
                    c.drawText("Date", MARGIN_X + 6f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Invoice #", 125f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Customer", 215f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Total", 390f, y + 13.5f, tableHeaderPaint)
                    c.drawText("Status", 475f, y + 13.5f, tableHeaderPaint)
                    y += 22f
                }
                drawSalesHdr()
                allSales.forEachIndexed { idx, s ->
                    ensureSpace(20f, sub) { drawSalesHdr() }
                    val c = canvas!!
                    if (idx % 2 == 1) c.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 18f, zebraPaint)
                    c.drawText(fmtShortDate(s.timestamp), MARGIN_X + 6f, y + 12.5f, bodyPaint)
                    c.drawText(s.invoiceNumber.take(14), 125f, y + 12.5f, boldBodyPaint)
                    c.drawText(s.customerName.take(24), 215f, y + 12.5f, bodyPaint)
                    c.drawText(fmtMoney(s.grandTotal, settings.currencySymbol), 390f, y + 12.5f, boldBodyPaint)
                    c.drawText(s.paymentStatus.take(14), 475f, y + 12.5f, bodyPaint)
                    y += 18f
                }
            }

            else -> {
                val filteredParties = filterPartiesForExport(allParties, filter)
                val txByParty = allTransactions.filter { !it.isDeleted }.groupBy { it.partyId }
                val sub = "${filter.label} • ${filteredParties.size} Parties • $generatedDate"
                startPage(sub)

                // Overview index first
                val c0 = canvas!!
                val netTotal = filteredParties.sumOf { it.currentBalance }
                c0.drawText(
                    "Bulk Ledger Export (${filteredParties.size} accounts) • Net Balance: ${fmtMoney(netTotal, settings.currencySymbol)}",
                    MARGIN_X,
                    y,
                    sectionPaint
                )
                y += 18f

                if (filteredParties.isEmpty()) {
                    c0.drawText("No matching accounts for filter '${filter.label}'.", MARGIN_X, y, bodyPaint)
                } else {
                    filteredParties.forEach { party ->
                        val partyTxs = txByParty[party.id].orEmpty().sortedWith(compareBy({ it.timestamp }, { it.id }))
                        ensureSpace(64f, sub)
                        val c = canvas!!
                        val statusText = when {
                            abs(party.currentBalance) < 0.01 -> "Rs 0 (Settled)"
                            party.currentBalance > 0 -> "You'll Get ${fmtMoney(party.currentBalance, settings.currencySymbol)}"
                            else -> "You'll Give ${fmtMoney(abs(party.currentBalance), settings.currencySymbol)}"
                        }
                        c.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 22f, zebraPaint)
                        c.drawText("${party.name.take(30)} (${party.phone.ifBlank { "-" }})", MARGIN_X + 6f, y + 14.5f, boldBodyPaint)
                        val balPaint = if (party.currentBalance >= 0.01) debitPaint else creditPaint
                        c.drawText(statusText, PAGE_WIDTH - MARGIN_X - balPaint.measureText(statusText) - 6f, y + 14.5f, balPaint)
                        y += 24f

                        fun drawLedgerHeader() {
                            val ch = canvas!!
                            ch.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 18f, tableHeaderBgPaint)
                            ch.drawText("Date & Details", MARGIN_X + 6f, y + 12f, tableHeaderPaint)
                            ch.drawText("You Gave", 320f, y + 12f, tableHeaderPaint)
                            ch.drawText("You Got", 405f, y + 12f, tableHeaderPaint)
                            ch.drawText("Balance", 495f, y + 12f, tableHeaderPaint)
                            y += 20f
                        }

                        if (partyTxs.isEmpty()) {
                            c.drawText("  No ledger transactions yet.", MARGIN_X + 6f, y + 11f, mutedPaint)
                            y += 18f
                        } else {
                            drawLedgerHeader()
                            partyTxs.forEachIndexed { idx, tx ->
                                ensureSpace(20f, "${party.name} • $sub") { drawLedgerHeader() }
                                val cr = canvas!!
                                if (idx % 2 == 1) cr.drawRect(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 18f, zebraPaint)
                                val desc = "${fmtShortDate(tx.timestamp)} ${tx.note.ifBlank { if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) "Credit" else "Payment" }}".take(38)
                                cr.drawText(desc, MARGIN_X + 6f, y + 12.5f, bodyPaint)
                                if (tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) {
                                    cr.drawText(fmtMoney(tx.amount, settings.currencySymbol), 320f, y + 12.5f, debitPaint)
                                } else {
                                    cr.drawText(fmtMoney(tx.amount, settings.currencySymbol), 405f, y + 12.5f, creditPaint)
                                }
                                cr.drawText(fmtMoney(tx.balanceAfter, settings.currencySymbol), 495f, y + 12.5f, boldBodyPaint)
                                y += 18f
                            }
                        }
                        canvas?.drawLine(MARGIN_X, y + 2f, PAGE_WIDTH - MARGIN_X, y + 2f, linePaint)
                        y += 10f
                    }
                }
            }
        }

        page?.let { p ->
            canvas?.drawText("IPKbizpro • ${filter.label} • Page $pageNum", MARGIN_X, 822f, mutedPaint)
            doc.finishPage(p)
        }
        doc.writeTo(outputStream)
        outputStream.flush()
        doc.close()
    }

    fun writeBulkFilteredPdfToUri(
        context: Context,
        uri: Uri,
        settings: BusinessSettings,
        filter: PdfExportFilter,
        allParties: List<CustomerParty>,
        allTransactions: List<KhataTransaction>,
        allProducts: List<com.example.data.entity.ProductItem> = emptyList(),
        allSales: List<SaleInvoice> = emptyList(),
        stockListFilter: String = "ALL"
    ): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                writeBulkFilteredPdf(out, settings, filter, allParties, allTransactions, allProducts, allSales, stockListFilter)
            } ?: return false
            true
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun shareBulkFilteredPdf(
        context: Context,
        settings: BusinessSettings,
        filter: PdfExportFilter,
        allParties: List<CustomerParty>,
        allTransactions: List<KhataTransaction>,
        allProducts: List<com.example.data.entity.ProductItem> = emptyList(),
        allSales: List<SaleInvoice> = emptyList(),
        stockListFilter: String = "ALL"
    ): Boolean {
        return try {
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            val pdfFile = File(pdfDir, suggestedBulkPdfFileName(filter))
            FileOutputStream(pdfFile).use { fos ->
                writeBulkFilteredPdf(fos, settings, filter, allParties, allTransactions, allProducts, allSales, stockListFilter)
            }
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", pdfFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "${settings.shopName} - ${filter.label} PDF")
                putExtra(Intent.EXTRA_TEXT, "${settings.shopName}: ${filter.label} multi-page PDF statement attached.")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share ${filter.label} PDF").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (e: Exception) {
            Toast.makeText(context, "Bulk PDF error: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
            false
        }
    }
}
