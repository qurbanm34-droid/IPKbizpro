package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.PlaylistAddCheck
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BusinessStockCatalog
import com.example.data.BusinessTrade
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.StarterCatalogEntry
import com.example.data.ai.AiUiState
import com.example.data.entity.BusinessProfile
import com.example.data.entity.ProductItem
import com.example.data.entity.StockMovement
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.adaptiveWarningContainer
import com.example.ui.theme.adaptiveWarningText
import com.example.util.BarcodePriceHelper

private val STANDARD_UNITS = listOf("pcs", "box", "pack", "kg", "g", "ltr", "m", "dozen")

@Composable
fun StockScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val stockMovements by viewModel.allStockMovements.collectAsStateWithLifecycle()
    val allBusinesses by viewModel.allBusinesses.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val activeBusinessId by viewModel.activeBusinessId.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val aiStockState by viewModel.aiStockState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.stockSearchQuery.collectAsStateWithLifecycle()
    val selectedCategory by viewModel.stockCategoryFilter.collectAsStateWithLifecycle()
    val selectedStockList by viewModel.stockListFilter.collectAsStateWithLifecycle()
    val availableStockLists by viewModel.availableStockLists.collectAsStateWithLifecycle()
    val onlyLowStock by viewModel.stockOnlyLowStock.collectAsStateWithLifecycle()
    val detectedTrade = remember(activeBusiness.name, activeBusiness.businessType) {
        BusinessStockCatalog.detectBusinessTrade(activeBusiness.name, activeBusiness.businessType)
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Inventory, 1 = Stock Ledger
    var showArchived by remember { mutableStateOf(false) }

    var showAddEditDialog by remember { mutableStateOf(false) }
    var showTradeStockDialog by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductItem?>(null) }
    var productToDelete by remember { mutableStateOf<ProductItem?>(null) }
    var productForLossAdjust by remember { mutableStateOf<ProductItem?>(null) }
    var productForTransfer by remember { mutableStateOf<ProductItem?>(null) }

    val context = LocalContext.current
    val otherBusinesses = allBusinesses.filter { it.id != activeBusinessId && !it.isDeleted && !it.isArchived }

    val activeProducts = products.filter { !it.isArchived }
    val categories = listOf("All") + products.map { it.category }.distinct()

    val filteredProducts = products.filter { product ->
        val matchesArchive = if (showArchived) true else !product.isArchived
        val matchesStockList = selectedStockList == "All" || product.stockListName.ifBlank { "Main Stock" } == selectedStockList
        val matchesSearch = searchQuery.isEmpty() ||
            product.name.contains(searchQuery, ignoreCase = true) ||
            product.barcode.contains(searchQuery, ignoreCase = true) ||
            product.skuCode.contains(searchQuery, ignoreCase = true) ||
            product.supplierName.contains(searchQuery, ignoreCase = true) ||
            product.stockListName.contains(searchQuery, ignoreCase = true)
        val matchesCategory = selectedCategory == "All" || product.category == selectedCategory
        val matchesLowStock = !onlyLowStock || product.isLowStock
        matchesArchive && matchesStockList && matchesSearch && matchesCategory && matchesLowStock
    }

    val filteredMovements = stockMovements.filter { mv ->
        searchQuery.isEmpty() ||
            mv.productName.contains(searchQuery, ignoreCase = true) ||
            mv.movementType.contains(searchQuery, ignoreCase = true) ||
            mv.note.contains(searchQuery, ignoreCase = true)
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            if (selectedTab == 0) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = null
                        showAddEditDialog = true
                    },
                    containerColor = NavyPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_product_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add Product")
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("stock_screen")
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            if (erpConfig.isUrdu) "اسٹاک (${activeProducts.size})" else "Inventory (${activeProducts.size})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            if (erpConfig.isUrdu) "اسٹاک لیجر (${stockMovements.size})" else "Stock Ledger (${stockMovements.size})",
                            fontWeight = FontWeight.Bold
                        )
                    }
                )
            }

            if (selectedTab == 0) {
                // TOP SEARCH BAR & TRADE/CATEGORY FILTERS (Always visible at top!)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    VyaparSearchBar(
                        query = searchQuery,
                        onQueryChange = { viewModel.setStockSearch(it) },
                        placeholder = "Search product, SKU, barcode or supplier..."
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = true,
                                onClick = { showTradeStockDialog = true },
                                label = {
                                    Text(
                                        "🏷️ ${detectedTrade.urduTitle} (${activeProducts.size})",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                modifier = Modifier.testTag("selected_trade_badge_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = selectedStockList == "All",
                                onClick = { viewModel.setStockListFilter("All") },
                                label = { Text("All Lists") },
                                modifier = Modifier.testTag("stock_list_filter_all")
                            )
                        }
                        items(availableStockLists) { listName ->
                            FilterChip(
                                selected = selectedStockList == listName,
                                onClick = { viewModel.setStockListFilter(listName) },
                                label = { Text("📋 $listName") },
                                modifier = Modifier.testTag("stock_list_filter_$listName")
                            )
                        }
                        item {
                            FilterChip(
                                selected = onlyLowStock,
                                onClick = { viewModel.toggleStockLowStockOnly() },
                                label = { Text("⚠️ Low Stock") },
                                modifier = Modifier.testTag("low_stock_filter_chip")
                            )
                        }
                        item {
                            FilterChip(
                                selected = showArchived,
                                onClick = { showArchived = !showArchived },
                                label = { Text("📦 Archived") },
                                modifier = Modifier.testTag("archived_filter_chip")
                            )
                        }
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { viewModel.setStockCategory(cat) },
                                label = { Text(cat) }
                            )
                        }
                    }
                }

                // Scrollable Stock Content: Stats + Trade Action Controls + Products List
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 84.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Selected Trade & Valuation Stats Banner
                    item {
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (erpConfig.isUrdu) "کل اسٹاک مالیت" else "Total Stock Value",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = adaptiveSecondaryText()
                                    )
                                    val totalStockValue = activeProducts.sumOf { it.purchasePrice * it.stockQuantity }
                                    Text(
                                        text = formatCurrency(totalStockValue, settings.currencySymbol),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Selected Trade: ${detectedTrade.displayTitle}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = adaptiveBrandAccent(),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Active", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                        Text("${activeProducts.size}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text("Low Stock", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                        val lowStockCount = activeProducts.count { it.isLowStock }
                                        Text(
                                            "$lowStockCount",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (lowStockCount > 0) adaptiveDangerText() else adaptiveSuccessText()
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Add Product + Auto Trade / AI Stock Bar
                    item {
                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = NavyPrimary)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "نئی پروڈکٹ شامل کریں (+ Add Product)",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "Selected: ${detectedTrade.displayTitle} (${activeProducts.size} items)",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            editingProduct = null
                                            showAddEditDialog = true
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 44.dp)
                                            .testTag("top_add_product_button")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Add Item", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                                    }
                                }

                                @OptIn(ExperimentalLayoutApi::class)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Button(
                                        onClick = { showTradeStockDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = NavyPrimary),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("select_trade_stock_button")
                                    ) {
                                        Icon(Icons.Default.Category, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Select Stock (${detectedTrade.urduTitle})", fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }

                                    OutlinedButton(
                                        onClick = { viewModel.applyTradeStarterStockNow() },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("auto_add_trade_stock_button")
                                    ) {
                                        Icon(Icons.Default.PlaylistAddCheck, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Auto-Add Trade Stock", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }

                                    Button(
                                        onClick = { viewModel.generateAiStockForActiveBusiness() },
                                        enabled = aiStockState !is AiUiState.Loading,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFFEF3C7), contentColor = Color(0xFF92400E)),
                                        modifier = Modifier
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("ai_generate_stock_button")
                                    ) {
                                        if (aiStockState is AiUiState.Loading) {
                                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color(0xFF92400E))
                                        } else {
                                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (aiStockState is AiUiState.Loading) "AI Preparing..." else "✨ AI Stock",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Live AI Stock Feedback Banner
                    when (val st = aiStockState) {
                        AiUiState.Idle, AiUiState.Loading -> Unit
                        is AiUiState.Streaming -> Unit
                        is AiUiState.Success -> {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = adaptiveSuccessContainer(),
                                    border = BorderStroke(1.dp, adaptiveBrandBorder())
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(st.text, style = MaterialTheme.typography.bodySmall, color = adaptiveSuccessText(), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { viewModel.resetAiStockState() }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = adaptiveSuccessText(), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                        is AiUiState.Error -> {
                            item {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = adaptiveDangerContainer()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("⚠️ ${st.message}", style = MaterialTheme.typography.bodySmall, color = adaptiveDangerText(), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                        IconButton(onClick = { viewModel.resetAiStockState() }, modifier = Modifier.size(28.dp)) {
                                            Icon(Icons.Default.Close, contentDescription = "Dismiss", tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (filteredProducts.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Default.Inventory,
                                title = "No products found",
                                description = "Tap Add Item or Select Stock above to add items for ${detectedTrade.displayTitle}."
                            )
                        }
                    } else {
                        items(filteredProducts, key = { it.id }) { product ->
                            ProductInventoryCard(
                                product = product,
                                currencySymbol = settings.currencySymbol,
                                viewerDeviceAuth = deviceAuth,
                                canTransferBetweenBusinesses = otherBusinesses.isNotEmpty(),
                                onAdjustStock = { diff ->
                                    viewModel.adjustProductStock(product.id, diff)
                                },
                                onDamageOrExpire = { productForLossAdjust = product },
                                onToggleArchive = { viewModel.toggleProductArchive(product) },
                                onTransferBusiness = { productForTransfer = product },
                                onEdit = {
                                    editingProduct = product
                                    showAddEditDialog = true
                                },
                                onDelete = { productToDelete = product }
                            )
                        }
                    }
                }
            } else {
                // STOCK MOVEMENTS LEDGER TAB (Search pinned cleanly at TOP!)
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    VyaparSearchBar(
                        query = searchQuery,
                        onQueryChange = { viewModel.setStockSearch(it) },
                        placeholder = "Search ledger by product, type or note..."
                    )
                }
                if (filteredMovements.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.History,
                        title = "No stock movements yet",
                        description = "Purchases, sales, returns, adjustments, and transfers automatically create immutable ledger entries here."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredMovements, key = { it.id }) { mv ->
                            StockMovementCard(
                                mv = mv,
                                currencySymbol = settings.currencySymbol,
                                viewerDeviceAuth = deviceAuth
                            )
                        }
                    }
                }
            }
        }
    }

    // Add / Edit Product Dialog
    if (showAddEditDialog) {
        ProductAddEditDialog(
            product = editingProduct,
            currencySymbol = settings.currencySymbol,
            availableStockLists = availableStockLists,
            defaultStockListName = if (selectedStockList == "All") "Main Stock" else selectedStockList,
            onDismiss = { showAddEditDialog = false },
            onSave = { savedProduct ->
                if (editingProduct != null) {
                    viewModel.updateProduct(savedProduct)
                    Toast.makeText(context, "Product updated", Toast.LENGTH_SHORT).show()
                } else {
                    viewModel.addProduct(savedProduct)
                    Toast.makeText(context, "Product added to inventory", Toast.LENGTH_SHORT).show()
                }
                showAddEditDialog = false
            }
        )
    }

    // Damaged / Expired / Manual Adjustment Dialog
    if (productForLossAdjust != null) {
        val target = productForLossAdjust!!
        var qtyInput by remember { mutableStateOf("1") }
        var reasonType by remember { mutableStateOf(StockMovement.TYPE_DAMAGED) }
        var noteInput by remember { mutableStateOf("") }

        @OptIn(ExperimentalLayoutApi::class)
        ResponsiveMobileFormDialog(
            title = "Stock Adjustment: ${target.name}",
            subtitle = "Available: ${target.stockQuantity} ${target.unit}",
            onDismiss = { productForLossAdjust = null },
            confirmText = "Apply Adjustment",
            confirmColor = NavyPrimary,
            onConfirm = {
                val qty = (qtyInput.toIntOrNull() ?: 0).coerceAtLeast(1)
                val delta = if (reasonType == StockMovement.TYPE_ADJUSTMENT_IN) qty else -qty
                viewModel.adjustProductStock(
                    productId = target.id,
                    diff = delta,
                    movementType = reasonType,
                    note = noteInput.trim().ifEmpty { reasonType }
                )
                productForLossAdjust = null
            }
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = reasonType == StockMovement.TYPE_DAMAGED,
                    onClick = { reasonType = StockMovement.TYPE_DAMAGED },
                    label = { Text("Damaged", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = reasonType == StockMovement.TYPE_EXPIRED,
                    onClick = { reasonType = StockMovement.TYPE_EXPIRED },
                    label = { Text("Expired", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = reasonType == StockMovement.TYPE_ADJUSTMENT_IN,
                    onClick = { reasonType = StockMovement.TYPE_ADJUSTMENT_IN },
                    label = { Text("Restock (+)", fontSize = 11.sp) }
                )
            }
            OutlinedTextField(
                value = qtyInput,
                onValueChange = { qtyInput = it },
                label = { Text("Quantity (${target.unit})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Reason / Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Inter-Business Stock Transfer Dialog
    if (productForTransfer != null && otherBusinesses.isNotEmpty()) {
        val target = productForTransfer!!
        var selectedBiz by remember { mutableStateOf(otherBusinesses.first()) }
        var qtyInput by remember { mutableStateOf("1") }
        var noteInput by remember { mutableStateOf("Inter-business stock transfer") }

        @OptIn(ExperimentalLayoutApi::class)
        ResponsiveMobileFormDialog(
            title = "Transfer '${target.name}'",
            subtitle = "Available: ${target.stockQuantity} ${target.unit}",
            onDismiss = { productForTransfer = null },
            confirmText = "Transfer Stock",
            confirmColor = NavyPrimary,
            onConfirm = {
                val qty = qtyInput.toIntOrNull() ?: 0
                if (qty > 0) {
                    viewModel.transferStockToBusiness(target.id, selectedBiz.id, qty, noteInput.trim())
                    productForTransfer = null
                }
            }
        ) {
            Text("Destination Business:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                otherBusinesses.forEach { biz: BusinessProfile ->
                    FilterChip(
                        selected = selectedBiz.id == biz.id,
                        onClick = { selectedBiz = biz },
                        label = { Text(biz.name, fontSize = 11.sp) }
                    )
                }
            }
            OutlinedTextField(
                value = qtyInput,
                onValueChange = { qtyInput = it },
                label = { Text("Quantity to Transfer") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = noteInput,
                onValueChange = { noteInput = it },
                label = { Text("Transfer Note") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Confirm Delete Dialog
    if (productToDelete != null) {
        AlertDialog(
            onDismissRequest = { productToDelete = null },
            title = { Text("Delete Product") },
            text = { Text("Move '${productToDelete!!.name}' to Recycle Bin? You can restore it later from Trash.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteProduct(productToDelete!!)
                        productToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Move to Bin")
                }
            },
            dismissButton = {
                TextButton(onClick = { productToDelete = null }) { Text("Cancel") }
            }
        )
    }

    if (showTradeStockDialog) {
        TradeStockSelectionDialog(
            initialTrade = detectedTrade,
            existingProductNames = products.map { it.name.trim().lowercase() }.toSet(),
            availableStockLists = availableStockLists,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showTradeStockDialog = false },
            onAiSuggestForTrade = { chosenTrade ->
                showTradeStockDialog = false
                viewModel.generateAiStockForTrade(chosenTrade)
            },
            onConfirmSelected = { chosenTrade, chosenItems, applyTradeToBusiness ->
                viewModel.addSelectedStarterProducts(
                    trade = chosenTrade,
                    selectedEntries = chosenItems,
                    alsoUpdateBusinessType = applyTradeToBusiness
                )
                showTradeStockDialog = false
            },
            onConfirmMultiTradeSelected = { chosenTrades, chosenItems, targetListName, applyPrimaryTrade ->
                viewModel.addProductsFromSelectedTrades(
                    trades = chosenTrades,
                    selectedEntries = chosenItems,
                    targetStockListName = targetListName,
                    applyPrimaryTrade = applyPrimaryTrade
                )
                showTradeStockDialog = false
            }
        )
    }
}

@Composable
private fun StockMovementCard(
    mv: StockMovement,
    currencySymbol: String,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo()
) {
    val isInflow = mv.addedQty > 0
    val actorIsPrimary = mv.createdByDeviceId.startsWith("dev_primary") ||
        (mv.createdByDeviceId.isBlank() && mv.createdByDeviceName.contains("Admin", ignoreCase = true))
    val provenance = DeleterAuditFormatter.formatProvenanceSummary(
        userName = mv.createdByUserName,
        gmail = mv.createdByGmail,
        deviceModel = mv.createdByDeviceModel,
        fallbackLabel = mv.createdByDeviceName,
        isViewerPrimaryAdmin = viewerDeviceAuth.shouldExposeAdminDetails(),
        actorIsPrimaryAdmin = actorIsPrimary
    )
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(mv.productName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
                Text(
                    "${mv.movementType} • ${mv.previousQty} → ${mv.newQty}",
                    style = MaterialTheme.typography.bodySmall,
                    color = adaptiveBrandAccent()
                )
                if (mv.note.isNotBlank()) {
                    Text(mv.note, style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                }
                Text(
                    "${formatDateTime(mv.timestamp)} • 👤 $provenance",
                    style = MaterialTheme.typography.labelSmall,
                    color = adaptiveSecondaryText(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (isInflow) "+${mv.addedQty}" else "-${mv.deductedQty}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (isInflow) adaptiveSuccessText() else adaptiveDangerText()
                )
                if (mv.unitCost > 0) {
                    Text(
                        "@ ${formatCurrency(mv.unitCost, currencySymbol)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = adaptiveSecondaryText()
                    )
                }
            }
        }
    }
}

@Composable
fun ProductInventoryCard(
    product: ProductItem,
    currencySymbol: String,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    canTransferBetweenBusinesses: Boolean = false,
    onAdjustStock: (Int) -> Unit,
    onDamageOrExpire: () -> Unit = {},
    onToggleArchive: () -> Unit = {},
    onTransferBusiness: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inventory_item_${product.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = product.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (product.isArchived) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(adaptiveWarningContainer())
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("ARCHIVED", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = adaptiveWarningText())
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append("${product.category} • Unit: ${product.unit}")
                            if (product.skuCode.isNotBlank()) append(" • SKU: ${product.skuCode}")
                            if (product.barcode.isNotBlank()) append(" • Code: ${product.barcode}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (product.supplierName.isNotBlank() || product.description.isNotBlank()) {
                        Text(
                            text = listOfNotNull(
                                product.supplierName.takeIf { it.isNotBlank() }?.let { "Supplier: $it" },
                                product.description.takeIf { it.isNotBlank() }
                            ).joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = adaptiveSecondaryText()
                        )
                    }
                    if (product.createdByUserName.isNotBlank() || product.createdByGmail.isNotBlank() || product.createdByDeviceModel.isNotBlank() || product.createdByDeviceName.isNotBlank()) {
                        val actorIsPrimary = product.createdByDeviceId.startsWith("dev_primary") ||
                            (product.createdByDeviceId.isBlank() && product.createdByDeviceName.contains("Admin", ignoreCase = true))
                        val prov = DeleterAuditFormatter.formatProvenanceSummary(
                            userName = product.createdByUserName,
                            gmail = product.createdByGmail,
                            deviceModel = product.createdByDeviceModel,
                            fallbackLabel = product.createdByDeviceName,
                            isViewerPrimaryAdmin = viewerDeviceAuth.shouldExposeAdminDetails(),
                            actorIsPrimaryAdmin = actorIsPrimary
                        )
                        Text(
                            text = "👤 $prov",
                            style = MaterialTheme.typography.labelSmall,
                            color = adaptiveSecondaryText(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = adaptiveBrandAccent(), modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = adaptiveDangerText(), modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pricing Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Purchase Price", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                    Text(formatCurrency(product.purchasePrice, currencySymbol), fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text("Sale Price", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                    Text(formatCurrency(product.salePrice, currencySymbol), fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("Profit Margin", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                    Text(
                        "${String.format("%.1f", product.profitPercentage)}% (+${formatCurrency(product.profitPerUnit, currencySymbol)})",
                        fontWeight = FontWeight.Bold,
                        color = adaptiveSuccessText()
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Stock Count & Adjustment Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (product.isLowStock) adaptiveDangerContainer() else adaptiveSuccessContainer())
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (product.isLowStock) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "In Stock: ${product.stockQuantity} ${product.unit}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (product.isLowStock) adaptiveDangerText() else adaptiveSuccessText()
                            )
                        }
                    }
                    if (product.isLowStock) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("(<= ${product.lowStockAlert})", style = MaterialTheme.typography.labelSmall, color = adaptiveDangerText())
                    }
                }

                // Quick Stock In / Out Adjustment buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { onAdjustStock(-1) },
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = "-1", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("1", fontSize = 12.sp)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        onClick = { onAdjustStock(+1) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "+1", modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("1", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // ERP Stock Actions (Damaged/Expired, Archive, Inter-business Transfer)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedButton(
                        onClick = onDamageOrExpire,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(Icons.Default.ReportProblem, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Damage / Adjust", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = onToggleArchive,
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                    ) {
                        Icon(
                            if (product.isArchived) Icons.Default.Unarchive else Icons.Default.Archive,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (product.isArchived) "Unarchive" else "Archive", fontSize = 11.sp, maxLines = 1)
                    }
                }
                if (canTransferBetweenBusinesses) {
                    item {
                        OutlinedButton(
                            onClick = onTransferBusiness,
                            shape = RoundedCornerShape(8.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 36.dp)
                        ) {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Transfer Biz", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProductAddEditDialog(
    product: ProductItem?,
    currencySymbol: String,
    initialBarcode: String = "",
    initialName: String = "",
    availableStockLists: List<String> = listOf("Main Stock"),
    defaultStockListName: String = "Main Stock",
    onDismiss: () -> Unit,
    onSave: (ProductItem) -> Unit
) {
    var name by remember { mutableStateOf(product?.name ?: initialName) }
    var category by remember { mutableStateOf(product?.category ?: "Groceries") }
    var stockListName by remember { mutableStateOf(product?.stockListName?.ifBlank { defaultStockListName } ?: defaultStockListName) }
    var skuCode by remember { mutableStateOf(product?.skuCode ?: "") }
    var barcode by remember { mutableStateOf(product?.barcode ?: initialBarcode) }
    var barcodeAutoGenEnabled by remember { mutableStateOf(product?.barcode.isNullOrBlank() && initialBarcode.isBlank()) }
    var unit by remember { mutableStateOf(product?.unit ?: "pcs") }
    var supplierName by remember { mutableStateOf(product?.supplierName ?: "") }
    var description by remember { mutableStateOf(product?.description ?: "") }
    var purchasePriceInput by remember { mutableStateOf(product?.purchasePrice?.let { if (it > 0) "$it" else "" } ?: "") }
    var salePriceInput by remember { mutableStateOf(product?.salePrice?.let { if (it > 0) "$it" else "" } ?: "") }
    var profitMarginInput by remember {
        mutableStateOf(
            if (product != null && product.purchasePrice > 0) String.format("%.1f", product.profitPercentage) else "15"
        )
    }
    var stockQuantityInput by remember { mutableStateOf(product?.stockQuantity?.toString() ?: "10") }
    var lowStockAlertInput by remember { mutableStateOf(product?.lowStockAlert?.toString() ?: "5") }

    fun maybeRefreshAutoBarcode(salePriceVal: Double) {
        if (salePriceVal > 0.0 && (barcode.isBlank() || barcodeAutoGenEnabled)) {
            barcode = BarcodePriceHelper.generatePriceEncodedBarcode(salePriceVal, name)
            barcodeAutoGenEnabled = true
        }
    }

    fun onPurchasePriceChanged(newVal: String) {
        purchasePriceInput = newVal
        val cost = newVal.toDoubleOrNull() ?: 0.0
        val margin = profitMarginInput.toDoubleOrNull() ?: 0.0
        if (cost > 0 && margin > 0) {
            val calculatedSale = cost * (1.0 + (margin / 100.0))
            salePriceInput = String.format("%.0f", calculatedSale)
            maybeRefreshAutoBarcode(calculatedSale)
        }
    }

    fun onProfitMarginChanged(newMargin: String) {
        profitMarginInput = newMargin
        val cost = purchasePriceInput.toDoubleOrNull() ?: 0.0
        val margin = newMargin.toDoubleOrNull() ?: 0.0
        if (cost > 0) {
            val calculatedSale = cost * (1.0 + (margin / 100.0))
            salePriceInput = String.format("%.0f", calculatedSale)
            maybeRefreshAutoBarcode(calculatedSale)
        }
    }

    fun onSalePriceChanged(newSalePrice: String) {
        salePriceInput = newSalePrice
        val sale = newSalePrice.toDoubleOrNull() ?: 0.0
        val cost = purchasePriceInput.toDoubleOrNull() ?: 0.0
        if (cost > 0 && sale >= cost) {
            val margin = ((sale - cost) / cost) * 100.0
            profitMarginInput = String.format("%.1f", margin)
        }
        maybeRefreshAutoBarcode(sale)
    }

    val useSingleCol = LocalDensity.current.fontScale >= 1.2f

    @OptIn(ExperimentalLayoutApi::class)
    ResponsiveMobileFormDialog(
        title = if (product == null) "Add New Product" else "Edit Product",
        subtitle = "Auto-generates price-encoded EAN-13 barcode & smart margin",
        onDismiss = onDismiss,
        confirmText = "Save Product",
        confirmColor = NavyPrimary,
        confirmTestTag = "save_product_button",
        onConfirm = {
            val purchase = purchasePriceInput.toDoubleOrNull() ?: 0.0
            val sale = salePriceInput.toDoubleOrNull() ?: 0.0
            val stock = stockQuantityInput.toIntOrNull() ?: 0
            val lowAlert = lowStockAlertInput.toIntOrNull() ?: 5

            if (name.isNotBlank() && sale > 0) {
                val finalBarcode = barcode.trim().ifBlank {
                    BarcodePriceHelper.generatePriceEncodedBarcode(sale, name)
                }
                val itemToSave = (product ?: ProductItem(
                    name = name.trim(),
                    purchasePrice = purchase,
                    salePrice = sale,
                    stockQuantity = stock
                )).copy(
                    name = name.trim(),
                    category = if (category.isBlank()) "General" else category.trim(),
                    stockListName = stockListName.trim().ifBlank { "Main Stock" },
                    skuCode = skuCode.trim(),
                    barcode = finalBarcode,
                    unit = if (unit.isBlank()) "pcs" else unit.trim(),
                    supplierName = supplierName.trim(),
                    description = description.trim(),
                    purchasePrice = purchase,
                    salePrice = sale,
                    stockQuantity = stock,
                    lowStockAlert = lowAlert
                )
                onSave(itemToSave)
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Product Name *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("product_name_input")
        )

        if (useSingleCol) {
            OutlinedTextField(
                value = category,
                onValueChange = { category = it },
                label = { Text("Category") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = unit,
                onValueChange = { unit = it },
                label = { Text("Unit / Custom") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it },
                    label = { Text("Category") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit / Custom") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Stocklist Selector
        OutlinedTextField(
            value = stockListName,
            onValueChange = { stockListName = it },
            label = { Text("Stocklist Name (e.g. Main Stock, Counter, Godown)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("product_stocklist_input")
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            (availableStockLists + listOf("Main Stock", "Wholesale", "Counter")).distinct().forEach { listPreset ->
                FilterChip(
                    selected = stockListName.equals(listPreset, ignoreCase = true),
                    onClick = { stockListName = listPreset },
                    label = { Text(listPreset, fontSize = 11.sp) }
                )
            }
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            STANDARD_UNITS.forEach { presetUnit ->
                FilterChip(
                    selected = unit.equals(presetUnit, ignoreCase = true),
                    onClick = { unit = presetUnit },
                    label = { Text(presetUnit, fontSize = 11.sp) }
                )
            }
        }

        OutlinedTextField(
            value = skuCode,
            onValueChange = { skuCode = it },
            label = { Text("SKU / Code") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = barcode,
            onValueChange = {
                barcode = it
                barcodeAutoGenEnabled = false
            },
            label = { Text("Barcode (Auto-generated from Sale Price)") },
            singleLine = true,
            trailingIcon = {
                IconButton(
                    onClick = {
                        val sale = salePriceInput.toDoubleOrNull() ?: 0.0
                        barcode = BarcodePriceHelper.generatePriceEncodedBarcode(sale, name)
                        barcodeAutoGenEnabled = true
                    },
                    modifier = Modifier.testTag("auto_generate_barcode_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCode2,
                        contentDescription = "Auto-Generate Price Barcode",
                        tint = adaptiveBrandAccent()
                    )
                }
            },
            modifier = Modifier.fillMaxWidth().testTag("product_barcode_input")
        )

        OutlinedTextField(
            value = supplierName,
            onValueChange = { supplierName = it },
            label = { Text("Supplier Name (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = description,
            onValueChange = { description = it },
            label = { Text("Description / Notes (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        // Smart Pricing Box
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer()),
            shape = RoundedCornerShape(12.dp)
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Smart Pricing Calculator (auto-generates barcode)",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = adaptiveSuccessText()
                )

                if (useSingleCol) {
                    OutlinedTextField(
                        value = purchasePriceInput,
                        onValueChange = { onPurchasePriceChanged(it) },
                        label = { Text("Purchase ($currencySymbol) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("purchase_price_input")
                    )
                    OutlinedTextField(
                        value = profitMarginInput,
                        onValueChange = { onProfitMarginChanged(it) },
                        label = { Text("Profit %") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profit_margin_input")
                    )
                } else {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = purchasePriceInput,
                            onValueChange = { onPurchasePriceChanged(it) },
                            label = { Text("Purchase ($currencySymbol) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("purchase_price_input")
                        )

                        OutlinedTextField(
                            value = profitMarginInput,
                            onValueChange = { onProfitMarginChanged(it) },
                            label = { Text("Profit %") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("profit_margin_input")
                        )
                    }
                }

                OutlinedTextField(
                    value = salePriceInput,
                    onValueChange = { onSalePriceChanged(it) },
                    label = { Text("Sale Price ($currencySymbol) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("sale_price_input")
                )
            }
        }

        // Stock Quantity & Alert
        if (useSingleCol) {
            OutlinedTextField(
                value = stockQuantityInput,
                onValueChange = { stockQuantityInput = it },
                label = { Text("Stock Qty *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("stock_quantity_input")
            )
            OutlinedTextField(
                value = lowStockAlertInput,
                onValueChange = { lowStockAlertInput = it },
                label = { Text("Min Stock Alert") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        } else {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = stockQuantityInput,
                    onValueChange = { stockQuantityInput = it },
                    label = { Text("Stock Qty *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("stock_quantity_input")
                )

                OutlinedTextField(
                    value = lowStockAlertInput,
                    onValueChange = { lowStockAlertInput = it },
                    label = { Text("Min Stock Alert") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TradeStockSelectionDialog(
    initialTrade: BusinessTrade,
    existingProductNames: Set<String>,
    availableStockLists: List<String> = listOf("Main Stock"),
    currencySymbol: String,
    onDismiss: () -> Unit,
    onAiSuggestForTrade: (BusinessTrade) -> Unit,
    onConfirmSelected: (BusinessTrade, List<StarterCatalogEntry>, Boolean) -> Unit,
    onConfirmMultiTradeSelected: ((List<BusinessTrade>, List<StarterCatalogEntry>, String, Boolean) -> Unit)? = null
) {
    var selectedTrades by remember(initialTrade) { mutableStateOf(setOf(initialTrade)) }
    var targetStockListName by remember { mutableStateOf(availableStockLists.firstOrNull() ?: "Main Stock") }
    val tradeEntries = remember(selectedTrades) {
        BusinessStockCatalog.catalogEntriesForTrades(selectedTrades)
    }
    var selectedNames by remember(selectedTrades, existingProductNames) {
        mutableStateOf(
            tradeEntries
                .filter { it.name.trim().lowercase() !in existingProductNames }
                .map { it.name }
                .toSet()
        )
    }
    var applyTradeToBusiness by remember(initialTrade) { mutableStateOf(true) }

    val selectedEntries = tradeEntries.filter { it.name in selectedNames }
    val primaryTrade = selectedTrades.firstOrNull() ?: initialTrade

    ResponsiveMobileFormDialog(
        title = "Superstore & Business Stock Selection",
        subtitle = "Select 1 or multiple business trades and tick items to add",
        onDismiss = onDismiss,
        confirmText = "Add Selected (${selectedEntries.size})",
        confirmEnabled = selectedEntries.isNotEmpty(),
        confirmColor = EmeraldProfit,
        confirmTestTag = "confirm_trade_stock_selection_button",
        onConfirm = {
            if (onConfirmMultiTradeSelected != null) {
                onConfirmMultiTradeSelected(
                    selectedTrades.toList(),
                    selectedEntries,
                    targetStockListName,
                    applyTradeToBusiness
                )
            } else {
                onConfirmSelected(primaryTrade, selectedEntries, applyTradeToBusiness)
            }
        }
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "1. Select Trades (Multi-Select Superstore):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = adaptiveBrandAccent()
            )
            TextButton(
                onClick = {
                    selectedTrades = if (selectedTrades.size == BusinessTrade.entries.size) {
                        setOf(initialTrade)
                    } else {
                        BusinessTrade.entries.toSet()
                    }
                },
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                modifier = Modifier.testTag("superstore_all_trades_button")
            ) {
                Text(
                    if (selectedTrades.size == BusinessTrade.entries.size) "Reset" else "Superstore (All)",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(BusinessTrade.entries) { trade ->
                val active = trade in selectedTrades
                FilterChip(
                    selected = active,
                    onClick = {
                        selectedTrades = if (active && selectedTrades.size > 1) {
                            selectedTrades - trade
                        } else {
                            selectedTrades + trade
                        }
                    },
                    label = {
                        Text(
                            text = "${trade.urduTitle} (${trade.displayTitle.substringBefore(" (")})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.testTag("trade_chip_${trade.name}")
                )
            }
        }

        OutlinedTextField(
            value = targetStockListName,
            onValueChange = { targetStockListName = it },
            label = { Text("Target Stocklist (e.g. Main Stock, Superstore, Godown)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("trade_target_stocklist_input")
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { applyTradeToBusiness = !applyTradeToBusiness }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = applyTradeToBusiness,
                onCheckedChange = { applyTradeToBusiness = it }
            )
            Text(
                text = "Set Business Type to '${primaryTrade.displayTitle}'",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "2. Items (${selectedEntries.size}/${tradeEntries.size}):",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { selectedNames = tradeEntries.map { it.name }.toSet() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("All", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                TextButton(
                    onClick = { selectedNames = emptySet() },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("Clear", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 260.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(tradeEntries, key = { "${it.skuPrefix}_${it.name}" }) { entry ->
                    val alreadyAdded = entry.name.trim().lowercase() in existingProductNames
                    val isChecked = entry.name in selectedNames
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selectedNames = if (isChecked) selectedNames - entry.name else selectedNames + entry.name
                            }
                            .testTag("trade_item_row_${entry.skuPrefix}_${entry.name}"),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(
                            1.dp,
                            if (isChecked) EmeraldProfit else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                        ),
                        colors = CardDefaults.outlinedCardColors(
                            containerColor = if (isChecked) adaptiveSuccessContainer().copy(alpha = 0.45f) else MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isChecked,
                                onCheckedChange = { checked ->
                                    selectedNames = if (checked) selectedNames + entry.name else selectedNames - entry.name
                                }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = entry.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${entry.category} • Sale: ${formatCurrency(entry.salePrice, currencySymbol)} / ${entry.unit}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                            if (alreadyAdded) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = adaptiveBrandContainer()
                                ) {
                                    Text(
                                        text = "Added",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent(),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        OutlinedButton(
            onClick = { onAiSuggestForTrade(primaryTrade) },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("dialog_ai_suggest_trade_stock_button"),
            shape = RoundedCornerShape(10.dp)
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Generate More Items with Gemini AI", fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

