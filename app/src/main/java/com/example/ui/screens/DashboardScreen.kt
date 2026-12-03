package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.SaleInvoice
import com.example.ui.ReportPeriod
import com.example.ui.TopProductSummary
import com.example.ui.VyaparTab
import com.example.ui.VyaparViewModel
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.MetricStatCard
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatDateTime
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.adaptiveWarningContainer
import com.example.ui.theme.adaptiveWarningText
import com.example.util.AppStrings

@Composable
fun DashboardScreen(
    viewModel: VyaparViewModel,
    onNavigateTab: (VyaparTab) -> Unit,
    onOpenAddProductDialog: () -> Unit,
    onOpenAddExpenseDialog: () -> Unit,
    onOpenAddPartyDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val currentRole by viewModel.currentRoleProfile.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val allSales by viewModel.allSales.collectAsStateWithLifecycle()
    val allSaleItems by viewModel.allSaleItems.collectAsStateWithLifecycle()
    val allPurchases by viewModel.allPurchases.collectAsStateWithLifecycle()
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val allParties by viewModel.allParties.collectAsStateWithLifecycle()
    val cashBankAccounts by viewModel.allCashBankAccounts.collectAsStateWithLifecycle()
    val diaryEntries by viewModel.diaryEntries.collectAsStateWithLifecycle()
    val trashEntries by viewModel.trashEntries.collectAsStateWithLifecycle()
    val customStartMillis by viewModel.customStartMillis.collectAsStateWithLifecycle()
    val customEndMillis by viewModel.customEndMillis.collectAsStateWithLifecycle()

    val dueDiaryCount = remember(diaryEntries) {
        val cutoff = System.currentTimeMillis() + 24 * 60 * 60 * 1000L
        diaryEntries.count { !it.isCompleted && it.isReminderEnabled && (it.reminderTimestamp ?: Long.MAX_VALUE) <= cutoff }
    }

    val isUrdu = erpConfig.isUrdu
    var dashPeriod by remember { mutableStateOf(ReportPeriod.TODAY) }
    var showCustomDateDialog by remember { mutableStateOf(false) }

    // Period-filtered metrics (using real Room records)
    val periodSales = allSales.filter { viewModel.isTimestampInPeriod(it.timestamp, dashPeriod) }
    val periodRevenue = periodSales.sumOf { it.grandTotal }
    val periodCashSales = periodSales.sumOf { it.paidAmount }
    val periodCreditSales = periodSales.sumOf { it.dueAmount }

    val periodPurchases = allPurchases.filter { viewModel.isTimestampInPeriod(it.timestamp, dashPeriod) }
    val periodPurchaseTotal = periodPurchases.sumOf { it.grandTotal }

    val periodExpenses = allExpenses.filter { viewModel.isTimestampInPeriod(it.timestamp, dashPeriod) }
    val periodExpenseTotal = periodExpenses.sumOf { it.amount }

    val periodSaleIds = periodSales.map { it.id }.toSet()
    val periodItems = allSaleItems.filter { it.saleId in periodSaleIds }
    val periodGrossProfit = periodItems.sumOf { it.profit }
    val periodNetProfit = periodGrossProfit - periodExpenseTotal

    // Cash & Bank balances
    val cashInHand = cashBankAccounts.filter { it.accountType == CashBankAccount.TYPE_CASH }.sumOf { it.currentBalance }
    val bankBalance = cashBankAccounts.filter { it.accountType == CashBankAccount.TYPE_BANK }.sumOf { it.currentBalance }

    // Khata Receivables & Payables
    val customers = allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER }
    val totalCustomerUdhar = customers.sumOf { if (it.currentBalance > 0) it.currentBalance else 0.0 }
    val suppliers = allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER }
    val totalSupplierDena = suppliers.sumOf { if (it.currentBalance > 0) it.currentBalance else 0.0 }

    // Stock Valuation & Low stock
    val activeProducts = products.filter { !it.isArchived }
    val totalStockValue = activeProducts.sumOf { it.purchasePrice * it.stockQuantity }
    val lowStockItems = activeProducts.filter { it.isLowStock }

    // Top selling products in selected period
    val topProducts = periodItems
        .groupBy { it.productName }
        .map { (name, items) ->
            TopProductSummary(
                productName = name,
                quantitySold = items.sumOf { it.quantity },
                revenue = items.sumOf { it.totalPrice }
            )
        }
        .sortedByDescending { it.quantitySold }
        .take(4)

    val periods = listOf(
        ReportPeriod.TODAY to AppStrings.today(isUrdu),
        ReportPeriod.YESTERDAY to AppStrings.yesterday(isUrdu),
        ReportPeriod.THIS_WEEK to AppStrings.thisWeek(isUrdu),
        ReportPeriod.THIS_MONTH to AppStrings.thisMonth(isUrdu),
        ReportPeriod.CUSTOM to AppStrings.customRange(isUrdu)
    )

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("dashboard_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Business Profile Header Banner
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = NavyPrimary)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = settings.shopName,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (LocalIsDarkTheme.current) BrandGoldDark else Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (deviceAuth.shouldExposeAdminDetails()) {
                                    "${if (isUrdu) "مالک" else "Owner"}: ${settings.ownerName} • ${erpConfig.activeStaffRole}"
                                } else {
                                    "${com.example.ui.components.formatLinkedDeviceBanner(deviceAuth)} • ${erpConfig.activeStaffRole}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.2f))
                                .clickable { onNavigateTab(VyaparTab.SETTINGS) }
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = AppStrings.settings(isUrdu),
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        QuickStatsPill(if (isUrdu) "کل اشیاء" else "Products", "${activeProducts.size}")
                        QuickStatsPill(if (isUrdu) "پارٹیاں" else "Parties", "${allParties.size}")
                        QuickStatsPill(if (isUrdu) "بلز" else "Invoices", "${periodSales.size}")
                        QuickStatsPill(if (isUrdu) "اسٹاک مالیت" else "Stock Value", formatCurrency(totalStockValue, settings.currencySymbol))
                    }
                }
            }
        }

        // Date Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(periods) { (period, label) ->
                    FilterChip(
                        selected = dashPeriod == period,
                        onClick = {
                            if (period == ReportPeriod.CUSTOM) {
                                showCustomDateDialog = true
                            } else {
                                dashPeriod = period
                            }
                        },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }
            if (dashPeriod == ReportPeriod.CUSTOM) {
                Text(
                    text = "Range: ${formatDateOnly(customStartMillis)} — ${formatDateOnly(customEndMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = adaptiveBrandAccent(),
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }

        // Low Stock Alert Banner
        if (lowStockItems.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            viewModel.toggleStockLowStockOnly()
                            onNavigateTab(VyaparTab.STOCK)
                        },
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = adaptiveWarningContainer())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Warning",
                            tint = adaptiveWarningText(),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Low Stock Alert: ${lowStockItems.size} items (${lowStockItems.take(2).joinToString { it.name }})",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveWarningText()
                            )
                            Text(
                                text = "Tap to restock or create a supplier purchase",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveWarningText().copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }
        }

        // Due / Overdue Diary Reminders Banner
        if (dueDiaryCount > 0) {
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateTab(VyaparTab.DIARY) }
                        .testTag("dashboard_diary_due_banner"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = adaptiveBrandContainer())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsActive,
                            contentDescription = "Diary Reminders",
                            tint = adaptiveBrandAccent(),
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "📓 ڈائری یاددہانی: $dueDiaryCount Reminder(s) Due Today",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "Tap to view or complete your scheduled reminders & notes",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Quick Action Buttons Grid Category
        item {
            DashboardCategoryContainer(
                title = if (isUrdu) "فوری ایکشنز اور ماڈیولز" else "Quick Actions & ERP Modules",
                accentColor = adaptiveBrandAccent(),
                modifier = Modifier.testTag("home_category_quick_actions")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        icon = Icons.Default.PointOfSale,
                        label = if (isUrdu) "نیا بل (POS)" else "New Sale (POS)",
                        containerColor = adaptiveSuccessContainer(),
                        contentColor = adaptiveSuccessText(),
                        modifier = Modifier.weight(1f),
                        testTag = "quick_new_sale_button",
                        onClick = { onNavigateTab(VyaparTab.POS) }
                    )
                    QuickActionButton(
                        icon = Icons.Default.LocalShipping,
                        label = if (isUrdu) "خریداری (Purchase)" else "New Purchase",
                        containerColor = adaptiveBrandContainer(),
                        contentColor = adaptiveBrandAccent(),
                        modifier = Modifier.weight(1f),
                        testTag = "quick_purchases_button",
                        onClick = { onNavigateTab(VyaparTab.PURCHASES) }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        icon = Icons.Default.Category,
                        label = if (isUrdu) "+ نئی پروڈکٹ" else "+ Add Product",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_add_stock_button",
                        onClick = onOpenAddProductDialog
                    )
                    QuickActionButton(
                        icon = Icons.Default.AccountBalance,
                        label = if (isUrdu) "نقد و بینک" else "Cash & Bank",
                        containerColor = adaptiveSuccessContainer(),
                        contentColor = adaptiveSuccessText(),
                        modifier = Modifier.weight(1f),
                        testTag = "quick_cash_bank_button",
                        onClick = { onNavigateTab(VyaparTab.CASH_BANK) }
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickActionButton(
                        icon = Icons.Default.MenuBook,
                        label = if (isUrdu) "+ نیا کھاتہ" else "+ Add Khata",
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f),
                        testTag = "quick_khata_button",
                        onClick = onOpenAddPartyDialog
                    )
                    QuickActionButton(
                        icon = Icons.Default.MoneyOff,
                        label = if (isUrdu) "+ نیا خرچہ" else "Add Expense",
                        containerColor = adaptiveDangerContainer(),
                        contentColor = adaptiveDangerText(),
                        modifier = Modifier.weight(1f),
                        testTag = "quick_add_expense_button",
                        onClick = onOpenAddExpenseDialog
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onNavigateTab(VyaparTab.DIARY) }
                            .testTag("quick_diary_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.EventNote, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = if (isUrdu) "ڈائری / نوٹس" else "Diary",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onNavigateTab(VyaparTab.EXPENSES) },
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.25.dp, adaptiveDangerText().copy(alpha = 0.45f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.MoneyOff, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Expenses",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    OutlinedCard(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .clickable { onNavigateTab(VyaparTab.TRASH) }
                            .testTag("quick_trash_button"),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.25.dp, adaptiveWarningText().copy(alpha = 0.55f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = adaptiveWarningText(), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "Bin (${trashEntries.size})",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .clickable { onNavigateTab(VyaparTab.AI_ASSISTANT) }
                        .testTag("quick_ai_assistant_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = adaptiveBrandContainer()),
                    border = BorderStroke(1.5.dp, adaptiveBrandBorder())
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(NavyPrimary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.AutoAwesome,
                                    contentDescription = "AI Business Assistant",
                                    tint = BrandGoldDark,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = if (isUrdu) "✨ AI بزنس اسسٹنٹ (کاروبار کا حال جانیں)" else "✨ AI Business Assistant (Ask About Your Shop)",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent()
                                )
                                Text(
                                    text = if (isUrdu) "سیلز، ادھار، کم اسٹاک اور منافع کا فوری تجزیہ" else "Ask profit, udhar, low-stock & trade insights in Urdu or English",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                        }
                    }
                }
            }
        }

        // KPI Grid Category
        item {
            DashboardCategoryContainer(
                title = if (isUrdu) "مالی خلاصہ (Financial Overview)" else "Financial & Business Summary",
                accentColor = EmeraldProfit,
                modifier = Modifier.testTag("home_category_financial_summary")
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricStatCard(
                        title = if (isUrdu) "کل فروخت" else "Total Sales",
                        value = formatCurrency(periodRevenue, settings.currencySymbol),
                        subtitle = "${periodSales.size} bills • Cash: ${formatCurrency(periodCashSales, settings.currencySymbol)}",
                        icon = Icons.Default.AttachMoney,
                        containerColor = MaterialTheme.colorScheme.surface,
                        accentColor = adaptiveBrandAccent(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.REPORTS) }
                    )
                    MetricStatCard(
                        title = if (isUrdu) "ادھار فروخت" else "Credit Sales",
                        value = formatCurrency(periodCreditSales, settings.currencySymbol),
                        subtitle = "Cash Sales: ${formatCurrency(periodCashSales, settings.currencySymbol)}",
                        icon = Icons.Default.Receipt,
                        containerColor = adaptiveWarningContainer(),
                        accentColor = adaptiveWarningText(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.POS) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricStatCard(
                        title = if (isUrdu) "خریداری (Purchases)" else "Purchases",
                        value = formatCurrency(periodPurchaseTotal, settings.currencySymbol),
                        subtitle = "${periodPurchases.size} supplier bills",
                        icon = Icons.Default.LocalShipping,
                        containerColor = MaterialTheme.colorScheme.surface,
                        accentColor = adaptiveBrandAccent(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.PURCHASES) }
                    )
                    MetricStatCard(
                        title = if (isUrdu) "اخراجات (Expenses)" else "Expenses",
                        value = formatCurrency(periodExpenseTotal, settings.currencySymbol),
                        subtitle = "${periodExpenses.size} entries",
                        icon = Icons.Default.MoneyOff,
                        containerColor = adaptiveDangerContainer(),
                        accentColor = adaptiveDangerText(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.EXPENSES) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricStatCard(
                        title = if (isUrdu) "نقد (Cash in Hand)" else "Cash in Hand",
                        value = formatCurrency(cashInHand, settings.currencySymbol),
                        subtitle = "Live shop drawer",
                        icon = Icons.Default.AttachMoney,
                        containerColor = adaptiveSuccessContainer(),
                        accentColor = adaptiveSuccessText(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.CASH_BANK) }
                    )
                    MetricStatCard(
                        title = if (isUrdu) "بینک بیلنس" else "Bank Balance",
                        value = formatCurrency(bankBalance, settings.currencySymbol),
                        subtitle = "All bank accounts",
                        icon = Icons.Default.AccountBalance,
                        containerColor = adaptiveBrandContainer(),
                        accentColor = adaptiveBrandAccent(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.CASH_BANK) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricStatCard(
                        title = if (isUrdu) "لینے ہیں (Receivables)" else "Customer Receivables",
                        value = formatCurrency(totalCustomerUdhar, settings.currencySymbol),
                        subtitle = "Pending customer udhar",
                        icon = Icons.Default.NotificationsActive,
                        containerColor = adaptiveDangerContainer(),
                        accentColor = adaptiveDangerText(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.KHATA) }
                    )
                    MetricStatCard(
                        title = if (isUrdu) "دینے ہیں (Payables)" else "Supplier Payables",
                        value = formatCurrency(totalSupplierDena, settings.currencySymbol),
                        subtitle = "Payable to suppliers",
                        icon = Icons.Default.MenuBook,
                        containerColor = adaptiveWarningContainer(),
                        accentColor = adaptiveWarningText(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.KHATA) }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricStatCard(
                        title = if (isUrdu) "کل اسٹاک ویلیو" else "Total Stock Value",
                        value = formatCurrency(totalStockValue, settings.currencySymbol),
                        subtitle = "${activeProducts.size} active items",
                        icon = Icons.Default.Inventory2,
                        containerColor = MaterialTheme.colorScheme.surface,
                        accentColor = adaptiveBrandAccent(),
                        modifier = Modifier.weight(1f),
                        onClick = { onNavigateTab(VyaparTab.STOCK) }
                    )
                    if (currentRole.canViewProfitReports) {
                        MetricStatCard(
                            title = if (isUrdu) "مجموعی و صافی منافع" else "Gross / Net Profit",
                            value = formatCurrency(periodNetProfit, settings.currencySymbol),
                            subtitle = "Gross: ${formatCurrency(periodGrossProfit, settings.currencySymbol)}",
                            icon = Icons.Default.TrendingUp,
                            containerColor = if (periodNetProfit >= 0) adaptiveSuccessContainer() else adaptiveDangerContainer(),
                            accentColor = if (periodNetProfit >= 0) adaptiveSuccessText() else adaptiveDangerText(),
                            modifier = Modifier.weight(1f),
                            onClick = { onNavigateTab(VyaparTab.REPORTS) }
                        )
                    }
                }
            }
        }

        // Top Selling Products Category
        if (topProducts.isNotEmpty()) {
            item {
                DashboardCategoryContainer(
                    title = if (isUrdu) "سب سے زیادہ فروخت اشیاء" else "Top-Selling Products",
                    accentColor = adaptiveBrandAccent(),
                    modifier = Modifier.testTag("home_category_top_products")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topProducts.forEach { tp ->
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(tp.productName, fontWeight = FontWeight.Bold)
                                        Text("${tp.quantitySold} sold", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                    }
                                    Text(formatCurrency(tp.revenue, settings.currencySymbol), fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                                }
                            }
                        }
                    }
                }
            }
        }

        // Devices, Cloud & Recycle Bin Category
        item {
            DashboardCategoryContainer(
                title = if (isUrdu) "ڈیوائسز، بیک اپ اور ری سائیکل بن" else "Devices, Cloud & Recycle Bin",
                accentColor = adaptiveBrandAccent(),
                modifier = Modifier.testTag("home_category_devices_cloud_trash")
            ) {
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateTab(VyaparTab.MULTI_DEVICE) }
                        .testTag("dashboard_multi_device_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = adaptiveSuccessContainer()),
                    border = BorderStroke(1.25.dp, EmeraldProfit.copy(alpha = 0.5f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(EmeraldProfit),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Devices, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Multi-Device Hub (ایک اکاؤنٹ پر 2 سے 5 موبائل)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = adaptiveSuccessText())
                            Text("بارکوڈ / کیمرہ، آن لائن PIN یا سم SMS سے دوسرا موبائل لنک کریں", style = MaterialTheme.typography.bodySmall, color = adaptiveSuccessText().copy(alpha = 0.85f))
                        }
                        Icon(Icons.Default.Link, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateTab(VyaparTab.SYNC_BACKUP) }
                        .testTag("dashboard_laptop_sync_card"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Laptop, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Use on Laptop & Cloud Backup", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                            Text("Auto-syncs every 10s online & exports Laptop HTML / JSON", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                        }
                        Icon(Icons.Default.Devices, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(20.dp))
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateTab(VyaparTab.TRASH) }
                        .testTag("dashboard_recycle_bin_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.outlinedCardColors(containerColor = adaptiveWarningContainer()),
                    border = BorderStroke(1.25.dp, adaptiveWarningText().copy(alpha = 0.55f))
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(adaptiveWarningText()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Recycle Bin (${trashEntries.size} آئٹمز)", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, color = adaptiveWarningText())
                            Text("3+ سال مستقل محفوظ • ڈیلیٹ کرنے والے یوزر کا نام دیکھیں و Recover کریں", style = MaterialTheme.typography.bodySmall, color = adaptiveWarningText().copy(alpha = 0.9f))
                        }
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = adaptiveWarningText(), modifier = Modifier.size(20.dp))
                    }
                }
            }
        }

        // Recent Transactions Category
        item {
            DashboardCategoryContainer(
                title = if (isUrdu) "حالیہ سیلز انوائسز" else "Recent Transactions",
                accentColor = adaptiveBrandAccent(),
                modifier = Modifier.testTag("home_category_recent_transactions"),
                headerAction = {
                    TextButton(onClick = { onNavigateTab(VyaparTab.POS) }) {
                        Text("Go to POS")
                    }
                }
            ) {
                if (allSales.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        border = BorderStroke(1.dp, adaptiveBrandBorder())
                    ) {
                        Box(modifier = Modifier.padding(20.dp), contentAlignment = Alignment.Center) {
                            Text("No sales recorded yet. Click 'New Sale' to make your first bill!")
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        allSales.take(5).forEach { sale ->
                            SaleInvoiceListItem(sale = sale, currencySymbol = settings.currencySymbol)
                        }
                    }
                }
            }
        }
    }

    if (showCustomDateDialog) {
        var tempStart by remember { mutableStateOf(customStartMillis) }
        var tempEnd by remember { mutableStateOf(customEndMillis) }
        ResponsiveMobileFormDialog(
            onDismissRequest = { showCustomDateDialog = false },
            title = "Select Custom Date Range",
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setCustomDateRange(tempStart, tempEnd)
                        dashPeriod = ReportPeriod.CUSTOM
                        showCustomDateDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Apply Range") }
            },
            dismissButton = {
                TextButton(
                    onClick = { showCustomDateDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            EntryDateTimePickerField(
                timestamp = tempStart,
                onTimestampChanged = { tempStart = it },
                label = "Start Date"
            )
            EntryDateTimePickerField(
                timestamp = tempEnd,
                onTimestampChanged = { tempEnd = it },
                label = "End Date"
            )
        }
    }
}

@Composable
fun DashboardCategoryContainer(
    title: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
    headerAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    val borderColor = if (isDark) BrandGoldDark.copy(alpha = 0.7f) else accentColor.copy(alpha = 0.45f)
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.5.dp, borderColor),
        shadowElevation = 2.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(4.dp)
                            .height(18.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(if (isDark) BrandGoldDark else accentColor)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = if (isDark) BrandGoldDark else MaterialTheme.colorScheme.onSurface
                    )
                }
                if (headerAction != null) {
                    headerAction()
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun QuickActionButton(
    icon: ImageVector,
    label: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    testTag: String,
    onClick: () -> Unit
) {
    val isDark = LocalIsDarkTheme.current
    Card(
        modifier = modifier
            .defaultMinSize(minHeight = 52.dp)
            .testTag(testTag)
            .clickable { onClick() },
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.25.dp, if (isDark) BrandGoldDark.copy(alpha = 0.65f) else contentColor.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(contentColor.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = contentColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun QuickStatsPill(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
        Text(text = value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
fun SaleInvoiceListItem(sale: SaleInvoice, currencySymbol: String) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.25.dp, adaptiveBrandBorder())
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Receipt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column {
                    Text(
                        text = sale.customerName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${sale.invoiceNumber} • ${formatDateTime(sale.timestamp)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = formatCurrency(sale.grandTotal, currencySymbol),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            if (sale.paymentStatus.contains("Udhari") || sale.dueAmount > 0) adaptiveDangerContainer()
                            else adaptiveSuccessContainer()
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = sale.paymentStatus,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sale.paymentStatus.contains("Udhari") || sale.dueAmount > 0) adaptiveDangerText() else adaptiveSuccessText(),
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
