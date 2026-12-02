package com.example.util

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.ReportPeriod
import com.example.ui.TopProductSummary
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReportPrintHelper {

    fun printHtml(context: Context, jobName: String, htmlContent: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (printManager == null) {
            Toast.makeText(context, "Printing not supported on this device", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val webView = WebView(context)
            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val printAdapter = webView.createPrintDocumentAdapter(jobName)
                    val attributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                    printManager.print(jobName, printAdapter, attributes)
                }
            }
            webView.loadDataWithBaseURL(null, htmlContent, "text/html; charset=utf-8", "UTF-8", null)
            Toast.makeText(context, "Opening Print / Save as PDF...", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(context, "Error initiating print: ${e.message}", Toast.LENGTH_LONG).show()
        }
    }

    private fun formatAmount(amount: Double, symbol: String): String {
        val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
            maximumFractionDigits = 2
            minimumFractionDigits = 0
        }
        return "$symbol ${formatter.format(amount)}"
    }

    private fun formatDateTime(ts: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())
        return sdf.format(Date(ts))
    }

    private fun getBaseCss(): String {
        return """
            body {
                font-family: 'Segoe UI', Roboto, Helvetica, Arial, sans-serif;
                margin: 0;
                padding: 24px;
                color: #1e293b;
                background-color: #ffffff;
                font-size: 13px;
                line-height: 1.5;
            }
            .header-card {
                border-bottom: 2px solid #0f172a;
                padding-bottom: 16px;
                margin-bottom: 20px;
                display: flex;
                justify-content: space-between;
                align-items: flex-start;
            }
            .shop-title {
                font-size: 22px;
                font-weight: 800;
                color: #0f172a;
                margin: 0 0 4px 0;
            }
            .shop-sub {
                color: #64748b;
                font-size: 12px;
                margin: 2px 0;
            }
            .report-title-badge {
                text-align: right;
            }
            .report-title {
                font-size: 16px;
                font-weight: 700;
                color: #1e3a8a;
                text-transform: uppercase;
                margin: 0 0 4px 0;
            }
            .report-urdu {
                font-size: 13px;
                color: #475569;
                margin: 0 0 4px 0;
            }
            .report-meta {
                font-size: 11px;
                color: #64748b;
            }
            .kpi-grid {
                display: flex;
                gap: 12px;
                margin-bottom: 20px;
            }
            .kpi-card {
                flex: 1;
                border: 1px solid #e2e8f0;
                border-radius: 8px;
                padding: 12px 14px;
                background: #f8fafc;
            }
            .kpi-label {
                font-size: 11px;
                color: #64748b;
                text-transform: uppercase;
                font-weight: 600;
                margin-bottom: 4px;
            }
            .kpi-value {
                font-size: 18px;
                font-weight: 800;
                color: #0f172a;
            }
            .kpi-value.profit { color: #059669; }
            .kpi-value.loss { color: #dc2626; }
            .kpi-sub {
                font-size: 11px;
                color: #64748b;
                margin-top: 2px;
            }
            table {
                width: 100%;
                border-collapse: collapse;
                margin-bottom: 20px;
                font-size: 12px;
            }
            th {
                background: #0f172a;
                color: #ffffff;
                text-align: left;
                padding: 9px 12px;
                font-weight: 600;
                border: 1px solid #0f172a;
            }
            th.text-right, td.text-right {
                text-align: right;
            }
            th.text-center, td.text-center {
                text-align: center;
            }
            td {
                padding: 8px 12px;
                border: 1px solid #e2e8f0;
            }
            tr:nth-child(even) td {
                background-color: #f8fafc;
            }
            .total-row td {
                font-weight: 800;
                background-color: #f1f5f9 !important;
                border-top: 2px solid #0f172a;
            }
            .badge-cash {
                background: #dcfce7;
                color: #166534;
                padding: 2px 6px;
                border-radius: 4px;
                font-weight: 600;
                font-size: 10px;
            }
            .badge-udhar {
                background: #fee2e2;
                color: #991b1b;
                padding: 2px 6px;
                border-radius: 4px;
                font-weight: 600;
                font-size: 10px;
            }
            .footer-note {
                margin-top: 30px;
                border-top: 1px solid #e2e8f0;
                padding-top: 12px;
                display: flex;
                justify-content: space-between;
                font-size: 11px;
                color: #64748b;
            }
            .signature-block {
                margin-top: 40px;
                display: flex;
                justify-content: flex-end;
            }
            .signature-line {
                width: 200px;
                border-top: 1px dashed #475569;
                text-align: center;
                padding-top: 6px;
                font-size: 11px;
                color: #475569;
            }
            @media print {
                body { padding: 12px; }
                .no-print { display: none; }
                @page { margin: 1.5cm; }
            }
        """.trimIndent()
    }

    fun buildProfitAndLossReportHtml(
        settings: BusinessSettings,
        period: ReportPeriod,
        periodSales: List<SaleInvoice>,
        periodSaleItems: List<SaleInvoiceItem>,
        periodExpenses: List<BusinessExpense>,
        topProducts: List<TopProductSummary>
    ): String {
        val totalRevenue = periodSales.sumOf { it.grandTotal }
        val totalCostOfGoods = periodSaleItems.sumOf { it.purchasePrice * it.quantity }
        val grossProfit = periodSaleItems.sumOf { it.profit }
        val totalExpenses = periodExpenses.sumOf { it.amount }
        val netProfit = grossProfit - totalExpenses
        val isNetProfitable = netProfit >= 0
        val marginPercent = if (totalRevenue > 0) (netProfit / totalRevenue) * 100 else 0.0

        val periodLabel = when (period) {
            ReportPeriod.TODAY -> "Today (آج کا دن)"
            ReportPeriod.YESTERDAY -> "Yesterday (گزشتہ کل)"
            ReportPeriod.THIS_WEEK -> "This Week (اس ہفتے)"
            ReportPeriod.THIS_MONTH -> "This Month (اس مہینے)"
            ReportPeriod.CUSTOM -> "Custom Date Range (منتخب تاریخ)"
            ReportPeriod.ALL_TIME -> "All Time (مکمل ریکارڈ)"
        }

        val topProductsRows = if (topProducts.isEmpty()) {
            "<tr><td colspan='4' class='text-center' style='color:#94a3b8;'>No products sold in this period</td></tr>"
        } else {
            topProducts.mapIndexed { idx, p ->
                """
                <tr>
                    <td class='text-center'>${idx + 1}</td>
                    <td><strong>${p.productName}</strong></td>
                    <td class='text-center'>${p.quantitySold} units</td>
                    <td class='text-right'><strong>${formatAmount(p.revenue, settings.currencySymbol)}</strong></td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        val expenseCategorySummary = periodExpenses
            .groupBy { it.category }
            .map { (cat, list) -> cat to list.sumOf { it.amount } }
            .sortedByDescending { it.second }

        val expenseRows = if (expenseCategorySummary.isEmpty()) {
            "<tr><td colspan='2' class='text-center' style='color:#94a3b8;'>No expenses recorded in this period</td></tr>"
        } else {
            expenseCategorySummary.map { (cat, amt) ->
                """
                <tr>
                    <td>$cat</td>
                    <td class='text-right'>${formatAmount(amt, settings.currencySymbol)}</td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Profit and Loss Report</title>
            <style>${getBaseCss()}</style>
        </head>
        <body>
            <div class="header-card">
                <div>
                    <h1 class="shop-title">${settings.shopName}</h1>
                    ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 Phone: ${settings.phone}</div>" else ""}
                    ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 Address: ${settings.address}</div>" else ""}
                </div>
                <div class="report-title-badge">
                    <div class="report-title">Profit & Loss Statement</div>
                    <div class="report-urdu">کاروباری منافع و نقصان رپورٹ</div>
                    <div class="report-meta">Period: <strong>$periodLabel</strong></div>
                    <div class="report-meta">Generated: ${formatDateTime(System.currentTimeMillis())}</div>
                </div>
            </div>

            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-label">Total Sales Revenue</div>
                    <div class="kpi-value">${formatAmount(totalRevenue, settings.currencySymbol)}</div>
                    <div class="kpi-sub">${periodSales.size} Invoices Generated</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Gross Profit</div>
                    <div class="kpi-value ${if (grossProfit >= 0) "profit" else "loss"}">${formatAmount(grossProfit, settings.currencySymbol)}</div>
                    <div class="kpi-sub">COGS: ${formatAmount(totalCostOfGoods, settings.currencySymbol)}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Net Profit (صافی منافع)</div>
                    <div class="kpi-value ${if (isNetProfitable) "profit" else "loss"}">${formatAmount(netProfit, settings.currencySymbol)}</div>
                    <div class="kpi-sub">Margin: ${String.format(Locale.US, "%.1f", marginPercent)}%</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Shop Expenses</div>
                    <div class="kpi-value loss">${formatAmount(totalExpenses, settings.currencySymbol)}</div>
                    <div class="kpi-sub">${periodExpenses.size} Expense Entries</div>
                </div>
            </div>

            <h3 style="margin: 20px 0 8px 0; color:#0f172a;">1. Financial Breakdown (مالی تفصیلات)</h3>
            <table>
                <thead>
                    <tr>
                        <th>Particulars / تفصیلات</th>
                        <th class="text-right">Amount (${settings.currencySymbol})</th>
                    </tr>
                </thead>
                <tbody>
                    <tr>
                        <td><strong>Total Sales Revenue (کل آمدن / فروخت)</strong></td>
                        <td class="text-right" style="color:#059669; font-weight:700;">${formatAmount(totalRevenue, settings.currencySymbol)}</td>
                    </tr>
                    <tr>
                        <td>Cost of Goods Sold (مال کی لاگت / خرید)</td>
                        <td class="text-right" style="color:#dc2626;">- ${formatAmount(totalCostOfGoods, settings.currencySymbol)}</td>
                    </tr>
                    <tr class="total-row">
                        <td>Gross Profit (مجموعی منافع)</td>
                        <td class="text-right">${formatAmount(grossProfit, settings.currencySymbol)}</td>
                    </tr>
                    <tr>
                        <td>Shop Operating Expenses (دکان کے اخراجات)</td>
                        <td class="text-right" style="color:#dc2626;">- ${formatAmount(totalExpenses, settings.currencySymbol)}</td>
                    </tr>
                    <tr class="total-row" style="background:#e0f2fe !important;">
                        <td><strong>NET PROFIT / LOSS (صافی منافع / نقصان)</strong></td>
                        <td class="text-right" style="font-size:14px; color:${if (isNetProfitable) "#059669" else "#dc2626"};">${formatAmount(netProfit, settings.currencySymbol)}</td>
                    </tr>
                </tbody>
            </table>

            <div style="display:flex; gap:20px; margin-top:20px;">
                <div style="flex:1;">
                    <h3 style="margin: 0 0 8px 0; color:#0f172a;">2. Top Selling Products (سب سے زیادہ فروخت اشیاء)</h3>
                    <table>
                        <thead>
                            <tr>
                                <th class="text-center" style="width:30px;">#</th>
                                <th>Product</th>
                                <th class="text-center">Qty</th>
                                <th class="text-right">Total</th>
                            </tr>
                        </thead>
                        <tbody>
                            $topProductsRows
                        </tbody>
                    </table>
                </div>

                <div style="flex:1;">
                    <h3 style="margin: 0 0 8px 0; color:#0f172a;">3. Expenses by Category (اخراجات کی تفصیل)</h3>
                    <table>
                        <thead>
                            <tr>
                                <th>Category</th>
                                <th class="text-right">Amount</th>
                            </tr>
                        </thead>
                        <tbody>
                            $expenseRows
                            ${if (expenseCategorySummary.isNotEmpty()) "<tr class='total-row'><td>Total Expenses</td><td class='text-right'>${formatAmount(totalExpenses, settings.currencySymbol)}</td></tr>" else ""}
                        </tbody>
                    </table>
                </div>
            </div>

            <div class="signature-block">
                <div class="signature-line">
                    Authorized Signature / دستخط
                </div>
            </div>

            <div class="footer-note">
                <div>Printed from ${settings.shopName} Business Management App</div>
                <div>${settings.invoiceFooter}</div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildSalesSummaryReportHtml(
        settings: BusinessSettings,
        period: ReportPeriod,
        sales: List<SaleInvoice>
    ): String {
        val totalRevenue = sales.sumOf { it.grandTotal }
        val cashSales = sales.filter { it.paymentStatus == SaleInvoice.STATUS_PAID_CASH }.sumOf { it.grandTotal }
        val udharSales = sales.filter { it.paymentStatus == SaleInvoice.STATUS_UDHARI_CREDIT }.sumOf { it.grandTotal }
        val onlineSales = sales.filter { it.paymentStatus == SaleInvoice.STATUS_PAID_ONLINE }.sumOf { it.grandTotal }
        val totalDue = sales.sumOf { it.dueAmount }

        val periodLabel = when (period) {
            ReportPeriod.TODAY -> "Today"
            ReportPeriod.YESTERDAY -> "Yesterday"
            ReportPeriod.THIS_WEEK -> "This Week"
            ReportPeriod.THIS_MONTH -> "This Month"
            ReportPeriod.CUSTOM -> "Custom Range"
            ReportPeriod.ALL_TIME -> "All Time"
        }

        val rows = if (sales.isEmpty()) {
            "<tr><td colspan='7' class='text-center' style='color:#94a3b8; padding:20px;'>No sales invoices in this period</td></tr>"
        } else {
            sales.mapIndexed { idx, s ->
                val badgeClass = if (s.paymentStatus == SaleInvoice.STATUS_UDHARI_CREDIT) "badge-udhar" else "badge-cash"
                """
                <tr>
                    <td class="text-center">${idx + 1}</td>
                    <td><strong>${s.invoiceNumber}</strong></td>
                    <td>${formatDateTime(s.timestamp)}</td>
                    <td>${s.customerName}</td>
                    <td class="text-center"><span class="$badgeClass">${s.paymentStatus}</span></td>
                    <td class="text-right"><strong>${formatAmount(s.grandTotal, settings.currencySymbol)}</strong></td>
                    <td class="text-right" style="color:${if (s.dueAmount > 0) "#dc2626" else "#059669"}; font-weight:${if (s.dueAmount > 0) "bold" else "normal"};">
                        ${if (s.dueAmount > 0) formatAmount(s.dueAmount, settings.currencySymbol) else "Paid"}
                    </td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Sales Report</title>
            <style>${getBaseCss()}</style>
        </head>
        <body>
            <div class="header-card">
                <div>
                    <h1 class="shop-title">${settings.shopName}</h1>
                    ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 Phone: ${settings.phone}</div>" else ""}
                    ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 Address: ${settings.address}</div>" else ""}
                </div>
                <div class="report-title-badge">
                    <div class="report-title">Sales & Invoices Report</div>
                    <div class="report-urdu">فروخت اور بلز رپورٹ</div>
                    <div class="report-meta">Period: <strong>$periodLabel</strong></div>
                    <div class="report-meta">Generated: ${formatDateTime(System.currentTimeMillis())}</div>
                </div>
            </div>

            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-label">Total Sales</div>
                    <div class="kpi-value">${formatAmount(totalRevenue, settings.currencySymbol)}</div>
                    <div class="kpi-sub">${sales.size} Bills</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Cash Received</div>
                    <div class="kpi-value profit">${formatAmount(cashSales + onlineSales, settings.currencySymbol)}</div>
                    <div class="kpi-sub">Cash & Online</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Udhar / Credit Sales</div>
                    <div class="kpi-value loss">${formatAmount(udharSales, settings.currencySymbol)}</div>
                    <div class="kpi-sub">Unpaid Balance: ${formatAmount(totalDue, settings.currencySymbol)}</div>
                </div>
            </div>

            <table>
                <thead>
                    <tr>
                        <th class="text-center" style="width:30px;">#</th>
                        <th>Bill #</th>
                        <th>Date & Time</th>
                        <th>Customer Name</th>
                        <th class="text-center">Mode</th>
                        <th class="text-right">Grand Total</th>
                        <th class="text-right">Due / Udhar</th>
                    </tr>
                </thead>
                <tbody>
                    $rows
                    <tr class="total-row">
                        <td colspan="5" style="text-align:right;">Total Sales Revenue:</td>
                        <td class="text-right">${formatAmount(totalRevenue, settings.currencySymbol)}</td>
                        <td class="text-right" style="color:#dc2626;">${formatAmount(totalDue, settings.currencySymbol)}</td>
                    </tr>
                </tbody>
            </table>

            <div class="signature-block">
                <div class="signature-line">
                    Authorized Signature / دستخط
                </div>
            </div>

            <div class="footer-note">
                <div>Printed from ${settings.shopName} App</div>
                <div>${settings.invoiceFooter}</div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildKhataUdharReportHtml(
        settings: BusinessSettings,
        customers: List<CustomerParty>
    ): String {
        val totalReceivables = customers.filter { it.currentBalance > 0 }.sumOf { it.currentBalance }
        val totalPayables = customers.filter { it.currentBalance < 0 }.sumOf { -it.currentBalance }
        val udharCustomers = customers.filter { it.currentBalance != 0.0 }.sortedByDescending { it.currentBalance }

        val rows = if (udharCustomers.isEmpty()) {
            "<tr><td colspan='6' class='text-center' style='color:#94a3b8; padding:20px;'>No pending customer or supplier balances!</td></tr>"
        } else {
            udharCustomers.mapIndexed { idx, c ->
                val isReceivable = c.currentBalance > 0
                """
                <tr>
                    <td class="text-center">${idx + 1}</td>
                    <td><strong>${c.name}</strong></td>
                    <td class="text-center">${c.partyType}</td>
                    <td>${if (c.phone.isNotEmpty()) c.phone else "-"}</td>
                    <td>${if (c.address.isNotEmpty()) c.address else "-"}</td>
                    <td class="text-right" style="font-size:13px; font-weight:800; color:${if (isReceivable) "#dc2626" else "#059669"};">
                        ${formatAmount(Math.abs(c.currentBalance), settings.currencySymbol)}
                        <span style="font-size:10px; font-weight:normal;">(${if (isReceivable) "Lene Hain / لینے ہیں" else "Dene Hain / دینے ہیں"})</span>
                    </td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Khata Udhari Report</title>
            <style>${getBaseCss()}</style>
        </head>
        <body>
            <div class="header-card">
                <div>
                    <h1 class="shop-title">${settings.shopName}</h1>
                    ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 Phone: ${settings.phone}</div>" else ""}
                    ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 Address: ${settings.address}</div>" else ""}
                </div>
                <div class="report-title-badge">
                    <div class="report-title">Khata / Udhar Ledger Report</div>
                    <div class="report-urdu">کھاتہ ادھار و بقایا جات رپورٹ</div>
                    <div class="report-meta">Total Active Khata Accounts: <strong>${customers.size}</strong></div>
                    <div class="report-meta">Generated: ${formatDateTime(System.currentTimeMillis())}</div>
                </div>
            </div>

            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-label">Total Udhar to Collect (مارکیٹ سے لینے ہیں)</div>
                    <div class="kpi-value loss">${formatAmount(totalReceivables, settings.currencySymbol)}</div>
                    <div class="kpi-sub">${customers.count { it.currentBalance > 0 }} Customers with pending balance</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Suppliers to Pay (سپلائرز کو دینے ہیں)</div>
                    <div class="kpi-value profit">${formatAmount(totalPayables, settings.currencySymbol)}</div>
                    <div class="kpi-sub">${customers.count { it.currentBalance < 0 }} Suppliers pending</div>
                </div>
            </div>

            <table>
                <thead>
                    <tr>
                        <th class="text-center" style="width:30px;">#</th>
                        <th>Party Name (گاہک / سپلائر)</th>
                        <th class="text-center">Type</th>
                        <th>Phone</th>
                        <th>Address</th>
                        <th class="text-right">Pending Balance (بقایا رقم)</th>
                    </tr>
                </thead>
                <tbody>
                    $rows
                    <tr class="total-row">
                        <td colspan="5" style="text-align:right;">Net Market Receivables (کل بقایا ادھار):</td>
                        <td class="text-right" style="color:#dc2626; font-size:14px;">${formatAmount(totalReceivables, settings.currencySymbol)}</td>
                    </tr>
                </tbody>
            </table>

            <div class="signature-block">
                <div class="signature-line">
                    Manager Signature / دستخط
                </div>
            </div>

            <div class="footer-note">
                <div>Printed from ${settings.shopName} App</div>
                <div>${settings.invoiceFooter}</div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildStockInventoryReportHtml(
        settings: BusinessSettings,
        products: List<ProductItem>
    ): String {
        val totalItems = products.sumOf { it.stockQuantity }
        val totalCostValuation = products.sumOf { it.purchasePrice * it.stockQuantity }
        val totalRetailValuation = products.sumOf { it.salePrice * it.stockQuantity }
        val potentialProfit = totalRetailValuation - totalCostValuation
        val lowStockCount = products.count { it.isLowStock }

        val rows = if (products.isEmpty()) {
            "<tr><td colspan='8' class='text-center' style='color:#94a3b8; padding:20px;'>No stock items found in inventory</td></tr>"
        } else {
            products.mapIndexed { idx, p ->
                val isLow = p.isLowStock
                """
                <tr style="${if (isLow) "background-color:#fff1f2;" else ""}">
                    <td class="text-center">${idx + 1}</td>
                    <td>
                        <strong>${p.name}</strong>
                        ${if (isLow) "<span class='badge-udhar' style='margin-left:6px;'>LOW STOCK</span>" else ""}
                    </td>
                    <td>${p.category}</td>
                    <td class="text-center" style="font-weight:700; color:${if (isLow) "#dc2626" else "#0f172a"};">${p.stockQuantity} ${p.unit}</td>
                    <td class="text-right">${formatAmount(p.purchasePrice, settings.currencySymbol)}</td>
                    <td class="text-right">${formatAmount(p.salePrice, settings.currencySymbol)}</td>
                    <td class="text-right">${formatAmount(p.purchasePrice * p.stockQuantity, settings.currencySymbol)}</td>
                    <td class="text-right" style="font-weight:700;">${formatAmount(p.salePrice * p.stockQuantity, settings.currencySymbol)}</td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Stock Inventory Report</title>
            <style>${getBaseCss()}</style>
        </head>
        <body>
            <div class="header-card">
                <div>
                    <h1 class="shop-title">${settings.shopName}</h1>
                    ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 Phone: ${settings.phone}</div>" else ""}
                    ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 Address: ${settings.address}</div>" else ""}
                </div>
                <div class="report-title-badge">
                    <div class="report-title">Stock Valuation & Inventory Report</div>
                    <div class="report-urdu">اسٹاک مال اور انوینٹری ویلیوایشن رپورٹ</div>
                    <div class="report-meta">Total Products: <strong>${products.size}</strong> (${totalItems} Units)</div>
                    <div class="report-meta">Generated: ${formatDateTime(System.currentTimeMillis())}</div>
                </div>
            </div>

            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-label">Stock Cost Value (خرید لاگت)</div>
                    <div class="kpi-value">${formatAmount(totalCostValuation, settings.currencySymbol)}</div>
                    <div class="kpi-sub">Total inventory cost</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Retail Value (فروخت قیمت)</div>
                    <div class="kpi-value profit">${formatAmount(totalRetailValuation, settings.currencySymbol)}</div>
                    <div class="kpi-sub">Potential Profit: ${formatAmount(potentialProfit, settings.currencySymbol)}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Low Stock Alerts</div>
                    <div class="kpi-value ${if (lowStockCount > 0) "loss" else "profit"}">$lowStockCount</div>
                    <div class="kpi-sub">Needs replenishment</div>
                </div>
            </div>

            <table>
                <thead>
                    <tr>
                        <th class="text-center" style="width:30px;">#</th>
                        <th>Product Name</th>
                        <th>Category</th>
                        <th class="text-center">Stock</th>
                        <th class="text-right">Buy Rate</th>
                        <th class="text-right">Sale Rate</th>
                        <th class="text-right">Total Cost</th>
                        <th class="text-right">Total Retail</th>
                    </tr>
                </thead>
                <tbody>
                    $rows
                    <tr class="total-row">
                        <td colspan="6" style="text-align:right;">Total Inventory Valuation:</td>
                        <td class="text-right">${formatAmount(totalCostValuation, settings.currencySymbol)}</td>
                        <td class="text-right" style="color:#059669;">${formatAmount(totalRetailValuation, settings.currencySymbol)}</td>
                    </tr>
                </tbody>
            </table>

            <div class="signature-block">
                <div class="signature-line">
                    Stock Incharge / انچارج دستخط
                </div>
            </div>

            <div class="footer-note">
                <div>Printed from ${settings.shopName} App</div>
                <div>${settings.invoiceFooter}</div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildInvoiceReceiptHtml(
        settings: BusinessSettings,
        sale: SaleInvoice,
        items: List<SaleInvoiceItem>
    ): String {
        val itemRows = items.mapIndexed { idx, itm ->
            """
            <tr>
                <td class="text-center">${idx + 1}</td>
                <td><strong>${itm.productName}</strong></td>
                <td class="text-center">${itm.quantity}</td>
                <td class="text-right">${formatAmount(itm.salePrice, settings.currencySymbol)}</td>
                <td class="text-right"><strong>${formatAmount(itm.totalPrice, settings.currencySymbol)}</strong></td>
            </tr>
            """.trimIndent()
        }.joinToString("\n")

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Invoice - ${sale.invoiceNumber}</title>
            <style>
                ${getBaseCss()}
                .bill-container {
                    max-width: 650px;
                    margin: 0 auto;
                    border: 1px solid #cbd5e1;
                    padding: 24px;
                    border-radius: 8px;
                }
            </style>
        </head>
        <body>
            <div class="bill-container">
                <div class="header-card">
                    <div>
                        <h1 class="shop-title">${settings.shopName}</h1>
                        ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 Phone: ${settings.phone}</div>" else ""}
                        ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 Address: ${settings.address}</div>" else ""}
                    </div>
                    <div class="report-title-badge">
                        <div class="report-title">TAX INVOICE / رسید بل</div>
                        <div style="font-size:14px; font-weight:800; color:#0f172a;">${sale.invoiceNumber}</div>
                        <div class="report-meta">Date: ${formatDateTime(sale.timestamp)}</div>
                    </div>
                </div>

                <div style="display:flex; justify-content:space-between; margin-bottom:16px; background:#f8fafc; padding:10px 14px; border-radius:6px; font-size:12px;">
                    <div>
                        <div style="color:#64748b;">Customer Name:</div>
                        <div style="font-weight:700; font-size:14px; color:#0f172a;">${sale.customerName}</div>
                    </div>
                    <div style="text-align:right;">
                        <div style="color:#64748b;">Payment Status:</div>
                        <div style="font-weight:700; font-size:13px; color:${if (sale.paymentStatus == SaleInvoice.STATUS_UDHARI_CREDIT) "#dc2626" else "#059669"};">${sale.paymentStatus}</div>
                    </div>
                </div>

                <table>
                    <thead>
                        <tr>
                            <th class="text-center" style="width:30px;">#</th>
                            <th>Item Description</th>
                            <th class="text-center" style="width:60px;">Qty</th>
                            <th class="text-right" style="width:100px;">Rate</th>
                            <th class="text-right" style="width:110px;">Total</th>
                        </tr>
                    </thead>
                    <tbody>
                        $itemRows
                        <tr>
                            <td colspan="4" style="text-align:right;">Subtotal:</td>
                            <td class="text-right">${formatAmount(sale.subtotal, settings.currencySymbol)}</td>
                        </tr>
                        ${if (sale.discountAmount > 0) "<tr><td colspan='4' style='text-align:right;'>Discount:</td><td class='text-right' style='color:#dc2626;'>- ${formatAmount(sale.discountAmount, settings.currencySymbol)}</td></tr>" else ""}
                        ${if (sale.taxAmount > 0) "<tr><td colspan='4' style='text-align:right;'>Tax (${settings.taxRatePercent}%):</td><td class='text-right'>${formatAmount(sale.taxAmount, settings.currencySymbol)}</td></tr>" else ""}
                        <tr class="total-row" style="font-size:14px;">
                            <td colspan="4" style="text-align:right;">Grand Total (کل رقم):</td>
                            <td class="text-right" style="color:#0f172a;">${formatAmount(sale.grandTotal, settings.currencySymbol)}</td>
                        </tr>
                        <tr>
                            <td colspan="4" style="text-align:right;">Amount Paid (وصول شدہ):</td>
                            <td class="text-right" style="color:#059669; font-weight:700;">${formatAmount(sale.paidAmount, settings.currencySymbol)}</td>
                        </tr>
                        ${if (sale.dueAmount > 0) "<tr style='background:#fee2e2;'><td colspan='4' style='text-align:right; font-weight:800; color:#dc2626;'>Remaining Balance / Udhar (بقایا ادھار):</td><td class='text-right' style='font-weight:800; color:#dc2626;'>${formatAmount(sale.dueAmount, settings.currencySymbol)}</td></tr>" else ""}
                    </tbody>
                </table>

                <div class="signature-block">
                    <div class="signature-line">
                        Signature / Stamp
                    </div>
                </div>

                <div style="text-align:center; margin-top:20px; font-size:12px; color:#475569; font-style:italic;">
                    ${settings.invoiceFooter}
                </div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildCustomerStatementHtml(
        settings: BusinessSettings,
        party: CustomerParty,
        partySales: List<SaleInvoice>,
        saleItemsBySaleId: Map<Long, List<SaleInvoiceItem>>,
        transactions: List<com.example.data.entity.KhataTransaction>
    ): String {
        val totalCredit = transactions.filter { it.transactionType == com.example.data.entity.KhataTransaction.TYPE_GAVE_CREDIT }.sumOf { it.amount }
        val totalPaid = transactions.filter { it.transactionType == com.example.data.entity.KhataTransaction.TYPE_RECEIVED_PAYMENT }.sumOf { it.amount }

        val billsHtml = if (partySales.isEmpty()) {
            ""
        } else {
            val cards = partySales.joinToString("\n") { sale ->
                val items = saleItemsBySaleId[sale.id].orEmpty()
                val itemLines = if (items.isEmpty()) {
                    "<li>${sale.note.ifBlank { "Goods Purchased" }}</li>"
                } else {
                    items.joinToString("") { "<li>${it.productName} &mdash; Qty: ${it.quantity} &times; ${formatAmount(it.salePrice, settings.currencySymbol)} = <strong>${formatAmount(it.totalPrice, settings.currencySymbol)}</strong></li>" }
                }
                """
                <div style="border:1px solid #e2e8f0; border-radius:8px; padding:10px 14px; margin-bottom:10px;">
                    <div style="display:flex; justify-content:space-between; font-weight:700; margin-bottom:6px;">
                        <span>🧾 ${sale.invoiceNumber} (${formatDateTime(sale.timestamp)})</span>
                        <span>Total: ${formatAmount(sale.grandTotal, settings.currencySymbol)} | Due: ${formatAmount(sale.dueAmount, settings.currencySymbol)}</span>
                    </div>
                    <ul style="margin:0; padding-left:18px; color:#334155;">$itemLines</ul>
                </div>
                """.trimIndent()
            }
            "<h3 style='margin-top:16px;'>Bills &amp; Purchased Items (${partySales.size})</h3>$cards"
        }

        val txRows = if (transactions.isEmpty()) {
            "<tr><td colspan='5' class='text-center' style='color:#94a3b8;'>No Khata entries recorded</td></tr>"
        } else {
            transactions.sortedWith(compareBy({ it.timestamp }, { it.id })).joinToString("\n") { tx ->
                val isCredit = tx.transactionType == com.example.data.entity.KhataTransaction.TYPE_GAVE_CREDIT
                val collector = tx.collectedByLabel.ifBlank { tx.createdByDeviceName.ifBlank { "Admin" } }
                """
                <tr>
                    <td>${formatDateTime(tx.timestamp)}</td>
                    <td>${tx.note.ifBlank { "-" }} <span style="color:#64748b; font-size:11px;">($collector)</span></td>
                    <td><span class="${if (isCredit) "badge-udhar" else "badge-cash"}">${if (isCredit) "Gave Credit" else "Received"}</span></td>
                    <td class="text-right" style="font-weight:700; color:${if (isCredit) "#dc2626" else "#059669"};">${formatAmount(tx.amount, settings.currencySymbol)}</td>
                    <td class="text-right" style="font-weight:700;">${formatAmount(tx.balanceAfter, settings.currencySymbol)}</td>
                </tr>
                """.trimIndent()
            }
        }

        return """
        <!DOCTYPE html>
        <html>
        <head>
            <meta charset="utf-8">
            <title>Customer Statement - ${party.name}</title>
            <style>${getBaseCss()}</style>
        </head>
        <body>
            <div class="header-card">
                <div>
                    <h1 class="shop-title">${settings.shopName}</h1>
                    ${if (settings.phone.isNotEmpty()) "<div class='shop-sub'>📞 ${settings.phone}</div>" else ""}
                    ${if (settings.address.isNotEmpty()) "<div class='shop-sub'>📍 ${settings.address}</div>" else ""}
                </div>
                <div class="report-title-badge">
                    <div class="report-title">Customer Khata Statement</div>
                    <div class="report-urdu">${party.name} ${if (party.phone.isNotBlank()) "• ${party.phone}" else ""}</div>
                    <div class="report-meta">Generated: ${formatDateTime(System.currentTimeMillis())}</div>
                </div>
            </div>

            <div class="kpi-grid">
                <div class="kpi-card">
                    <div class="kpi-label">Total Udhar / Credit Given</div>
                    <div class="kpi-value loss">${formatAmount(totalCredit, settings.currencySymbol)}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Total Payments Received</div>
                    <div class="kpi-value profit">${formatAmount(totalPaid, settings.currencySymbol)}</div>
                </div>
                <div class="kpi-card">
                    <div class="kpi-label">Net Remaining Balance</div>
                    <div class="kpi-value ${if (party.currentBalance > 0) "loss" else "profit"}">${formatAmount(party.currentBalance, settings.currencySymbol)}</div>
                </div>
            </div>

            $billsHtml

            <h3 style="margin-top:16px;">Khata Ledger Entries (${transactions.size})</h3>
            <table>
                <thead>
                    <tr>
                        <th>Date &amp; Time</th>
                        <th>Description</th>
                        <th>Type</th>
                        <th class="text-right">Amount</th>
                        <th class="text-right">Balance</th>
                    </tr>
                </thead>
                <tbody>
                    $txRows
                </tbody>
            </table>

            <div class="footer-note">
                <div>${settings.shopName}</div>
                <div>${settings.invoiceFooter}</div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }
}
