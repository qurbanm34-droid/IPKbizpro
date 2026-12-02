package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TrendingDown
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.CashBankAccount
import com.example.data.entity.SaleInvoice
import com.example.ui.ReportPeriod
import com.example.ui.TopProductSummary
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatDateTime
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessText
import com.example.util.ReportPrintHelper
import java.text.SimpleDateFormat
import java.util.Locale

enum class ReportCategory(val title: String, val urduTitle: String) {
    PROFIT_LOSS("P&L Statement", "منافع و نقصان"),
    SALES("Sales & Invoices", "فروخت اور بلز"),
    KHATA_UDHAR("Khata Receivables", "کھاتہ بقایا"),
    STOCK("Stock Valuation", "اسٹاک مال")
}

@Composable
fun ReportsScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val allSales by viewModel.allSales.collectAsStateWithLifecycle()
    val allSaleItems by viewModel.allSaleItems.collectAsStateWithLifecycle()
    val allPurchases by viewModel.allPurchases.collectAsStateWithLifecycle()
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val allParties by viewModel.allParties.collectAsStateWithLifecycle()
    val allTransactions by viewModel.allKhataTransactions.collectAsStateWithLifecycle()
    val cashBankAccounts by viewModel.allCashBankAccounts.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val currentPeriod by viewModel.selectedReportPeriod.collectAsStateWithLifecycle()
    val customStartMillis by viewModel.customStartMillis.collectAsStateWithLifecycle()
    val customEndMillis by viewModel.customEndMillis.collectAsStateWithLifecycle()
    val currentRole by viewModel.currentRoleProfile.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf(ReportCategory.PROFIT_LOSS) }
    var showCustomRangeDialog by remember { mutableStateOf(false) }
    var showBulkPdfDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val metrics = LocalAppDisplayMetrics.current

    // Filter transactions by selected period
    val periodSales = allSales.filter { viewModel.isTimestampInPeriod(it.timestamp, currentPeriod) }
    val periodSaleIds = periodSales.map { it.id }.toSet()
    val periodSaleItems = allSaleItems.filter { it.saleId in periodSaleIds }
    val periodPurchases = allPurchases.filter { viewModel.isTimestampInPeriod(it.timestamp, currentPeriod) }
    val periodExpenses = allExpenses.filter { viewModel.isTimestampInPeriod(it.timestamp, currentPeriod) }

    val totalRevenue = periodSales.sumOf { it.grandTotal }
    val totalPurchases = periodPurchases.sumOf { it.grandTotal }
    val totalCostOfGoods = periodSaleItems.sumOf { it.purchasePrice * it.quantity }
    val grossProfit = periodSaleItems.sumOf { it.profit }
    val totalExpenses = periodExpenses.sumOf { it.amount }
    val netProfit = grossProfit - totalExpenses
    val isNetProfitable = netProfit >= 0

    val cashInHandTotal = cashBankAccounts.filter { it.accountType == CashBankAccount.TYPE_CASH }.sumOf { it.currentBalance }
    val bankBalanceTotal = cashBankAccounts.filter { it.accountType == CashBankAccount.TYPE_BANK }.sumOf { it.currentBalance }

    val topProducts = periodSaleItems
        .groupBy { it.productName }
        .map { (name, items) ->
            TopProductSummary(
                productName = name,
                quantitySold = items.sumOf { it.quantity },
                revenue = items.sumOf { it.totalPrice }
            )
        }
        .sortedByDescending { it.quantitySold }
        .take(5)

    val periods = listOf(
        ReportPeriod.TODAY to "Today (آج)",
        ReportPeriod.YESTERDAY to "Yesterday (کل)",
        ReportPeriod.THIS_WEEK to "This Week (ہفتہ)",
        ReportPeriod.THIS_MONTH to "This Month (مہینہ)",
        ReportPeriod.CUSTOM to "Custom Range",
        ReportPeriod.ALL_TIME to "All Time (سب)"
    )

    val triggerCurrentReportPrint = {
        when (selectedCategory) {
            ReportCategory.PROFIT_LOSS -> {
                if (currentRole.canViewProfitReports) {
                    val html = ReportPrintHelper.buildProfitAndLossReportHtml(
                        settings = settings,
                        period = currentPeriod,
                        periodSales = periodSales,
                        periodSaleItems = periodSaleItems,
                        periodExpenses = periodExpenses,
                        topProducts = topProducts
                    )
                    ReportPrintHelper.printHtml(context, "Profit_Loss_Report", html)
                }
            }
            ReportCategory.SALES -> {
                val html = ReportPrintHelper.buildSalesSummaryReportHtml(
                    settings = settings,
                    period = currentPeriod,
                    sales = periodSales
                )
                ReportPrintHelper.printHtml(context, "Sales_Report", html)
            }
            ReportCategory.KHATA_UDHAR -> {
                val html = ReportPrintHelper.buildKhataUdharReportHtml(
                    settings = settings,
                    customers = allParties
                )
                ReportPrintHelper.printHtml(context, "Khata_Udhar_Report", html)
            }
            ReportCategory.STOCK -> {
                val html = ReportPrintHelper.buildStockInventoryReportHtml(
                    settings = settings,
                    products = products.filter { !it.isArchived }
                )
                ReportPrintHelper.printHtml(context, "Stock_Inventory_Report", html)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("reports_screen"),
        contentPadding = PaddingValues(metrics.screenPaddingDp.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
    ) {
        // Print & Category Header Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(metrics.cardPaddingDp.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Business Reports / رپورٹس",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Print or Save as PDF • PKR & DD-MM-YYYY",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { showBulkPdfDialog = true },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("bulk_pdf_report_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = "Bulk Filtered PDF", modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Bulk PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { triggerCurrentReportPrint() },
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .testTag("print_report_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Print, contentDescription = "Print", tint = Color.White, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Print", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(ReportCategory.values().toList()) { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = { selectedCategory = category },
                                label = {
                                    Text(
                                        text = category.title,
                                        fontSize = 12.sp,
                                        fontWeight = if (selectedCategory == category) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                leadingIcon = {
                                    val icon = when (category) {
                                        ReportCategory.PROFIT_LOSS -> Icons.Default.Assessment
                                        ReportCategory.SALES -> Icons.Default.PointOfSale
                                        ReportCategory.KHATA_UDHAR -> Icons.Default.People
                                        ReportCategory.STOCK -> Icons.Default.Inventory
                                    }
                                    Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                modifier = Modifier.testTag("report_category_${category.name.lowercase()}"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                )
                            )
                        }
                    }
                }
            }
        }

        // Scrollable Period Selector (All 6 Master Project date ranges)
        if (selectedCategory == ReportCategory.PROFIT_LOSS || selectedCategory == ReportCategory.SALES) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScrollableTabRow(
                        selectedTabIndex = periods.indexOfFirst { it.first == currentPeriod }.coerceAtLeast(0),
                        edgePadding = 4.dp
                    ) {
                        periods.forEach { (period, label) ->
                            Tab(
                                selected = currentPeriod == period,
                                onClick = {
                                    if (period == ReportPeriod.CUSTOM) {
                                        showCustomRangeDialog = true
                                    }
                                    viewModel.setReportPeriod(period)
                                },
                                text = { Text(label, fontWeight = FontWeight.SemiBold, fontSize = 12.sp) }
                            )
                        }
                    }
                    if (currentPeriod == ReportPeriod.CUSTOM) {
                        OutlinedButton(
                            onClick = { showCustomRangeDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Range: ${formatDateOnly(customStartMillis)} → ${formatDateOnly(customEndMillis)} (Change)")
                        }
                    }
                }
            }
        }

        // CONTENT BASED ON SELECTED CATEGORY
        when (selectedCategory) {
            ReportCategory.PROFIT_LOSS -> {
                if (!currentRole.canViewProfitReports) {
                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(36.dp))
                                Text("Profit & Loss Restricted", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    "Your active staff role ('${currentRole.roleName}') does not have permission to view COGS and Net Profit reports. Switch to Owner/Accountant or grant access in Roles & Audit.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                        }
                    }
                } else {
                    item {
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = if (isNetProfitable) EmeraldProfit else CrimsonLoss
                            )
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Net Profit (صافی منافع)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = formatCurrency(netProfit, settings.currencySymbol),
                                            style = MaterialTheme.typography.headlineLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.25f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (isNetProfitable) Icons.Default.TrendingUp else Icons.Default.TrendingDown,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(28.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${periodSales.size} Sales • ${periodPurchases.size} Purchases",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                    Text(
                                        text = if (totalRevenue > 0) String.format("Margin: %.1f%%", (netProfit / totalRevenue) * 100) else "Margin: 0%",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(modifier = Modifier.padding(18.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Profit & Loss + Cash Snapshot", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    OutlinedButton(onClick = { triggerCurrentReportPrint() }, shape = RoundedCornerShape(8.dp)) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Print P&L", fontSize = 12.sp)
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))

                                ReportDetailRow("Total Sales Revenue", formatCurrency(totalRevenue, settings.currencySymbol), isPositive = true)
                                ReportDetailRow("Cost of Goods Sold (COGS)", "- ${formatCurrency(totalCostOfGoods, settings.currencySymbol)}", isPositive = false)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                ReportDetailRow("Gross Profit", formatCurrency(grossProfit, settings.currencySymbol), isBold = true, isPositive = grossProfit >= 0)
                                ReportDetailRow("Total Shop Expenses", "- ${formatCurrency(totalExpenses, settings.currencySymbol)}", isPositive = false)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                ReportDetailRow("Net Profit / Loss", formatCurrency(netProfit, settings.currencySymbol), isBold = true, isPositive = isNetProfitable)
                                HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                                ReportDetailRow("Period Stock Purchases", formatCurrency(totalPurchases, settings.currencySymbol))
                                ReportDetailRow("Cash in Hand + Bank", "${formatCurrency(cashInHandTotal, settings.currencySymbol)} / ${formatCurrency(bankBalanceTotal, settings.currencySymbol)}")
                            }
                        }
                    }

                    item {
                        Text("Top Selling Products", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    if (topProducts.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.Assessment,
                                title = "No sales in this period",
                                description = "Sales transactions will show product performance and profit insights."
                            )
                        }
                    } else {
                        itemsIndexed(topProducts) { index, item ->
                            OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(36.dp)
                                                .clip(CircleShape)
                                                .background(adaptiveBrandContainer()),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text("#${index + 1}", fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                                        }
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text(item.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                                            Text("${item.quantitySold} units sold", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                        }
                                    }

                                    Text(
                                        text = formatCurrency(item.revenue, settings.currencySymbol),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = adaptiveBrandAccent()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ReportCategory.SALES -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Sales Invoices Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${periodSales.size} Invoices in selected period", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                                Button(
                                    onClick = { triggerCurrentReportPrint() },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                    border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Print Sales", fontSize = 12.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            ReportDetailRow("Total Sales", formatCurrency(totalRevenue, settings.currencySymbol), isBold = true, isPositive = true)
                            val cashCollected = periodSales.sumOf { it.paidAmount }
                            val udharPending = periodSales.sumOf { it.dueAmount }
                            ReportDetailRow("Collected (Cash & Bank)", formatCurrency(cashCollected, settings.currencySymbol))
                            ReportDetailRow("Udhar / Credit Due", formatCurrency(udharPending, settings.currencySymbol), isPositive = false)
                        }
                    }
                }

                if (periodSales.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.ReceiptLong,
                            title = "No invoices found",
                            description = "Invoices generated in this period will appear here."
                        )
                    }
                } else {
                    itemsIndexed(periodSales) { _, sale ->
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(sale.invoiceNumber, fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                                    Text(
                                        text = formatCurrency(sale.grandTotal, settings.currencySymbol),
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(sale.customerName, style = MaterialTheme.typography.bodyMedium)
                                    Text(formatDateTime(sale.timestamp), style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                                if (sale.dueAmount > 0) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Pending Udhar: ${formatCurrency(sale.dueAmount, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveDangerText(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ReportCategory.KHATA_UDHAR -> {
                val totalReceivable = allParties.filter { it.currentBalance > 0 }.sumOf { it.currentBalance }
                val totalPayable = allParties.filter { it.currentBalance < 0 }.sumOf { -it.currentBalance }

                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = CrimsonLoss)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Market Udhar to Collect (لینے ہیں)", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f))
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        formatCurrency(totalReceivable, settings.currencySymbol),
                                        style = MaterialTheme.typography.headlineMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    )
                                }
                                Button(
                                    onClick = { triggerCurrentReportPrint() },
                                    colors = ButtonDefaults.buttonColors(containerColor = Color.White),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, tint = CrimsonLoss, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Print Khata", color = CrimsonLoss, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                            if (totalPayable > 0) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Payable to Suppliers: ${formatCurrency(totalPayable, settings.currencySymbol)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.9f)
                                )
                            }
                        }
                    }
                }

                val debtors = allParties.filter { it.currentBalance != 0.0 }.sortedByDescending { it.currentBalance }
                if (debtors.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.People,
                            title = "No pending udhari",
                            description = "All customer balances are clear!"
                        )
                    }
                } else {
                    itemsIndexed(debtors) { _, party ->
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(party.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
                                    if (party.phone.isNotEmpty()) {
                                        Text("📞 ${party.phone}", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    val isReceivable = party.currentBalance > 0
                                    Text(
                                        text = formatCurrency(Math.abs(party.currentBalance), settings.currencySymbol),
                                        fontWeight = FontWeight.Bold,
                                        color = if (isReceivable) adaptiveDangerText() else adaptiveSuccessText(),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Text(
                                        text = if (isReceivable) "Lene Hain (لینے ہیں)" else "Dene Hain (دینے ہیں)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (isReceivable) adaptiveDangerText() else adaptiveSuccessText()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            ReportCategory.STOCK -> {
                val activeProducts = products.filter { !it.isArchived }
                val totalCostVal = activeProducts.sumOf { it.purchasePrice * it.stockQuantity }
                val totalRetailVal = activeProducts.sumOf { it.salePrice * it.stockQuantity }
                val lowStockCount = activeProducts.count { it.isLowStock }

                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(modifier = Modifier.padding(18.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Stock Inventory Valuation", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text("${activeProducts.size} Active Products", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                                Button(
                                    onClick = { triggerCurrentReportPrint() },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                    border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null
                                ) {
                                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Print Stock", fontSize = 12.sp)
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            ReportDetailRow("Stock Cost Value (خرید لاگت)", formatCurrency(totalCostVal, settings.currencySymbol))
                            ReportDetailRow("Retail Value (فروخت قیمت)", formatCurrency(totalRetailVal, settings.currencySymbol), isPositive = true)
                            ReportDetailRow("Potential Profit", formatCurrency(totalRetailVal - totalCostVal, settings.currencySymbol), isBold = true, isPositive = true)
                            if (lowStockCount > 0) {
                                ReportDetailRow("Low Stock Warning", "$lowStockCount items low", isPositive = false)
                            }
                        }
                    }
                }

                if (activeProducts.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Inventory,
                            title = "No products found",
                            description = "Add products to stock to view valuation reports."
                        )
                    }
                } else {
                    itemsIndexed(activeProducts) { _, p ->
                        OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(p.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Qty: ${p.stockQuantity} ${p.unit} | Buy: ${formatCurrency(p.purchasePrice, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        formatCurrency(p.salePrice * p.stockQuantity, settings.currencySymbol),
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                    if (p.isLowStock) {
                                        Text("Low Stock!", color = adaptiveDangerText(), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Print & WhatsApp Share Footer Buttons
        item {
            val periodName = periods.firstOrNull { it.first == currentPeriod }?.second ?: "Report"
            val reportShareText = buildString {
                append("📊 *${settings.shopName} - Business Summary ($periodName)*\n")
                append("--------------------------------\n")
                append("💰 *Total Sales:* ${formatCurrency(totalRevenue, settings.currencySymbol)}\n")
                append("🛒 *Purchases:* ${formatCurrency(totalPurchases, settings.currencySymbol)}\n")
                if (currentRole.canViewProfitReports) {
                    append("📦 *Cost of Goods:* ${formatCurrency(totalCostOfGoods, settings.currencySymbol)}\n")
                    append("📈 *Gross Profit:* ${formatCurrency(grossProfit, settings.currencySymbol)}\n")
                    append("💸 *Shop Expenses:* ${formatCurrency(totalExpenses, settings.currencySymbol)}\n")
                    append("✨ *Net Profit:* ${formatCurrency(netProfit, settings.currencySymbol)}\n")
                }
                append("🧾 Total Bills: ${periodSales.size}\n")
                append("Generated via IPKbizpro.")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { triggerCurrentReportPrint() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("footer_print_report_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print Report (PDF)", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }

                Button(
                    onClick = { openWhatsAppMessage(context, "", reportShareText) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("share_report_whatsapp_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("WhatsApp", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }

    if (showCustomRangeDialog) {
        val df = remember { SimpleDateFormat("dd-MM-yyyy", Locale.getDefault()) }
        var startStr by remember { mutableStateOf(formatDateOnly(customStartMillis)) }
        var endStr by remember { mutableStateOf(formatDateOnly(customEndMillis)) }

        AlertDialog(
            onDismissRequest = { showCustomRangeDialog = false },
            title = { Text("Custom Date Range (DD-MM-YYYY)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(7 to "Last 7d", 30 to "Last 30d", 90 to "Last 90d").forEach { (days, label) ->
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val now = System.currentTimeMillis()
                                    val start = now - days.toLong() * 24 * 60 * 60 * 1000L
                                    startStr = formatDateOnly(start)
                                    endStr = formatDateOnly(now)
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = startStr,
                        onValueChange = { startStr = it },
                        label = { Text("From Date (DD-MM-YYYY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = endStr,
                        onValueChange = { endStr = it },
                        label = { Text("To Date (DD-MM-YYYY)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val s = runCatching { df.parse(startStr.trim())?.time }.getOrNull() ?: customStartMillis
                        val eRaw = runCatching { df.parse(endStr.trim())?.time }.getOrNull() ?: customEndMillis
                        val e = eRaw + (23L * 60 * 60 * 1000L + 59L * 60 * 1000L + 59L * 1000L)
                        viewModel.setCustomDateRange(s, e)
                        showCustomRangeDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary)
                ) {
                    Text("Apply Range")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCustomRangeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBulkPdfDialog) {
        BulkPdfExportDialog(
            allParties = allParties,
            allTransactions = allTransactions,
            products = products,
            settings = settings,
            onDismiss = { showBulkPdfDialog = false }
        )
    }
}

@Composable
private fun ReportDetailRow(
    label: String,
    value: String,
    isBold: Boolean = false,
    isPositive: Boolean = true
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = if (isBold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = value,
            style = if (isBold) MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold) else MaterialTheme.typography.bodyMedium,
            color = if (isBold) {
                if (isPositive) EmeraldProfit else CrimsonLoss
            } else MaterialTheme.colorScheme.onSurface
        )
    }
}
