package com.example.ui.screens

import android.widget.Toast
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Undo
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeleterAuditFormatter
import com.example.data.entity.CustomerParty
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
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
import com.example.util.MoneyMath
import com.example.util.ReceiptPhotoAttachmentField
import com.example.util.ReceiptPhotoThumbnailBadge
import com.example.util.ReceiptPhotoViewerDialog

private data class PurchaseDraftLine(
    val product: ProductItem,
    val quantity: Int,
    val unitCost: Double
) {
    val lineTotal: Double get() = MoneyMath.lineTotal(quantity, unitCost)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PurchasesScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val allParties by viewModel.allParties.collectAsStateWithLifecycle()
    val allPurchases by viewModel.allPurchases.collectAsStateWithLifecycle()
    val allPurchaseReturns by viewModel.allPurchaseReturns.collectAsStateWithLifecycle()
    val isUrdu = erpConfig.isUrdu

    val suppliers = remember(allParties) {
        allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER }
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = New Purchase, 1 = Purchase History & Returns
    var selectedSupplier by remember { mutableStateOf<CustomerParty?>(null) }
    var customSupplierName by remember { mutableStateOf("") }
    var searchProduct by remember { mutableStateOf("") }
    var discountInput by remember { mutableStateOf("") }
    var taxInput by remember { mutableStateOf("") }
    var paymentMethod by remember { mutableStateOf("Cash") } // Cash, Bank, Credit, Partial
    var partialPaidInput by remember { mutableStateOf("") }
    var purchaseNote by remember { mutableStateOf("") }
    var purchaseTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var purchasePhotoPath by remember { mutableStateOf("") }
    var viewingPhotoPurchase by remember { mutableStateOf<PurchaseInvoice?>(null) }

    val draftLines = remember { mutableStateListOf<PurchaseDraftLine>() }
    var showSupplierPicker by remember { mutableStateOf(false) }
    var editingLineProduct by remember { mutableStateOf<ProductItem?>(null) }
    var returnTargetPurchase by remember { mutableStateOf<PurchaseInvoice?>(null) }
    var showAddProductDialog by remember { mutableStateOf(false) }

    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize().testTag("purchases_screen")) {
        TabRow(selectedTabIndex = selectedTab) {
            Tab(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                text = {
                    Text(
                        if (isUrdu) "📦 نئی خریداری (${draftLines.size})" else "📦 New Purchase (${draftLines.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        if (isUrdu) "🧾 خریداری ریکارڈ (${allPurchases.size})" else "🧾 History & Returns (${allPurchases.size})",
                        fontWeight = FontWeight.Bold
                    )
                }
            )
        }

        if (selectedTab == 0) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                VyaparSearchBar(
                    query = searchProduct,
                    onQueryChange = { searchProduct = it },
                    placeholder = "Search product name, SKU, or barcode..."
                )
            }
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Supplier Card
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.LocalShipping, contentDescription = null, tint = adaptiveBrandAccent())
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (isUrdu) "سپلائر / ہول سیلر" else "Supplier Details",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(onClick = { showSupplierPicker = true }) {
                                    Text(if (isUrdu) "کھاتہ سے منتخب" else "Pick Supplier", fontSize = 11.sp)
                                }
                            }

                            OutlinedTextField(
                                value = selectedSupplier?.name ?: customSupplierName,
                                onValueChange = {
                                    selectedSupplier = null
                                    customSupplierName = it
                                },
                                label = { Text(if (isUrdu) "سپلائر کا نام" else "Supplier Name (or Cash Supplier)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("purchase_supplier_input")
                            )

                            if (selectedSupplier != null) {
                                Text(
                                    text = "Payable Balance (Dena Hai): ${formatCurrency(selectedSupplier!!.currentBalance, settings.currencySymbol)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selectedSupplier!!.currentBalance > 0) adaptiveDangerText() else adaptiveSuccessText(),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Draft Cart Card
                if (draftLines.isNotEmpty()) {
                    item {
                        val subtotal = MoneyMath.round2(draftLines.sumOf { it.lineTotal })
                        val discount = MoneyMath.round2(discountInput.toDoubleOrNull() ?: 0.0)
                        val tax = MoneyMath.round2(taxInput.toDoubleOrNull() ?: 0.0)
                        val grandTotal = MoneyMath.add(MoneyMath.subtract(subtotal, discount).coerceAtLeast(0.0), tax)
                        val paidAmount = when (paymentMethod) {
                            "Cash", "Bank" -> grandTotal
                            "Credit" -> 0.0
                            else -> (partialPaidInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
                        }
                        val dueAmount = MoneyMath.subtract(grandTotal, paidAmount).coerceAtLeast(0.0)

                        ElevatedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        if (isUrdu) "خریداری بل (${draftLines.size} اشیاء)" else "Purchase Bill (${draftLines.size} items)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    TextButton(onClick = { draftLines.clear() }) {
                                        Text("Clear", color = CrimsonLoss)
                                    }
                                }
                                HorizontalDivider()

                                draftLines.forEachIndexed { idx, line ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(line.product.name, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                "${line.quantity} ${line.product.unit} × ${formatCurrency(line.unitCost, settings.currencySymbol)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = adaptiveSecondaryText()
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(formatCurrency(line.lineTotal, settings.currencySymbol), fontWeight = FontWeight.Bold)
                                            IconButton(onClick = { draftLines.removeAt(idx) }, modifier = Modifier.size(32.dp)) {
                                                Icon(Icons.Default.Delete, contentDescription = "Remove", tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                            }
                                        }
                                    }
                                }

                                HorizontalDivider()
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = discountInput,
                                        onValueChange = { discountInput = it },
                                        label = { Text("Discount") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = taxInput,
                                        onValueChange = { taxInput = it },
                                        label = { Text("Tax / Freight") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Text("Payment Mode:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    listOf("Cash", "Bank", "Credit", "Partial").forEach { mode ->
                                        FilterChip(
                                            selected = paymentMethod == mode,
                                            onClick = { paymentMethod = mode },
                                            label = { Text(mode, fontSize = 11.sp) }
                                        )
                                    }
                                }

                                if (paymentMethod == "Partial") {
                                    OutlinedTextField(
                                        value = partialPaidInput,
                                        onValueChange = { partialPaidInput = it },
                                        label = { Text("Paid Now (${settings.currencySymbol})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }

                                OutlinedTextField(
                                    value = purchaseNote,
                                    onValueChange = { purchaseNote = it },
                                    label = { Text("Bill Note / Reference") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                EntryDateTimePickerField(
                                    timestamp = purchaseTimestamp,
                                    onTimestampChanged = { purchaseTimestamp = it },
                                    label = "Purchase Date & Time"
                                )

                                ReceiptPhotoAttachmentField(
                                    photoPath = purchasePhotoPath,
                                    onPhotoPathChanged = { purchasePhotoPath = it },
                                    label = "Supplier Purchase Bill Photo (خریداری بل فوٹو)"
                                )

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Grand Total:", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        formatCurrency(grandTotal, settings.currencySymbol),
                                        fontWeight = FontWeight.ExtraBold,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = adaptiveBrandAccent()
                                    )
                                }
                                if (dueAmount > 0.0) {
                                    Text(
                                        "Supplier Payable (Dena Hai): ${formatCurrency(dueAmount, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = adaptiveDangerText(),
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Button(
                                    onClick = {
                                        if ((paymentMethod == "Credit" || paymentMethod == "Partial") && selectedSupplier == null) {
                                            Toast.makeText(context, "Select a Khata Supplier for credit/partial purchase", Toast.LENGTH_SHORT).show()
                                            showSupplierPicker = true
                                            return@Button
                                        }
                                        val invoiceItems = draftLines.map { line ->
                                            PurchaseInvoiceItem(
                                                purchaseId = 0L,
                                                productId = line.product.id,
                                                productName = line.product.name,
                                                quantity = line.quantity,
                                                remainingQtyForFifo = line.quantity,
                                                purchasePrice = line.unitCost,
                                                totalPrice = line.lineTotal,
                                                timestamp = purchaseTimestamp
                                            )
                                        }
                                        viewModel.recordPurchase(
                                            supplier = selectedSupplier,
                                            supplierName = customSupplierName.trim().ifBlank { "Cash Supplier" },
                                            items = invoiceItems,
                                            discountAmount = discount,
                                            taxAmount = tax,
                                            paidAmount = paidAmount,
                                            paymentMethod = if (paymentMethod == "Bank") "Bank" else "Cash",
                                            note = purchaseNote.trim(),
                                            attachmentUri = purchasePhotoPath,
                                            timestamp = purchaseTimestamp
                                        )
                                        draftLines.clear()
                                        selectedSupplier = null
                                        customSupplierName = ""
                                        discountInput = ""
                                        taxInput = ""
                                        paymentMethod = "Cash"
                                        partialPaidInput = ""
                                        purchaseNote = ""
                                        purchasePhotoPath = ""
                                        purchaseTimestamp = System.currentTimeMillis()
                                    },
                                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("save_purchase_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        if (isUrdu) "خریداری محفوظ کریں & اسٹاک بڑھائیں" else "Save Purchase & Update Stock",
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }

                // Product Picker Section
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            if (isUrdu) "اسٹاک میں مال شامل کریں" else "Select Products to Purchase",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(onClick = { showAddProductDialog = true }) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Product", fontSize = 11.sp)
                        }
                    }
                }

                val filtered = products.filter {
                    !it.isArchived && (searchProduct.isBlank() ||
                        it.name.contains(searchProduct, ignoreCase = true) ||
                        it.skuCode.contains(searchProduct, ignoreCase = true) ||
                        it.barcode.contains(searchProduct, ignoreCase = true))
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Inventory2,
                            title = "No matching products",
                            description = "Create a product first or clear your search filter."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { prod ->
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth().clickable { editingLineProduct = prod },
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(prod.name, fontWeight = FontWeight.Bold)
                                    Text(
                                        "Stock: ${prod.stockQuantity} ${prod.unit} • Cost: ${formatCurrency(prod.purchasePrice, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                                Button(
                                    onClick = { editingLineProduct = prod },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Buy", color = Color.White, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Purchase History & Returns Tab
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (allPurchases.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.LocalShipping,
                            title = "No purchases recorded yet",
                            description = "Purchase invoices from suppliers will appear here with FIFO & cost tracking."
                        )
                    }
                } else {
                    items(allPurchases, key = { it.id }) { pur ->
                        val isAlreadyReturned = allPurchaseReturns.any { it.originalPurchaseId == pur.id }
                        OutlinedCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pur.supplierName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                        val purActorIsPrimary = pur.createdByDeviceId.startsWith("dev_primary") ||
                                            (pur.createdByDeviceId.isBlank() && pur.createdByDeviceName.contains("Admin", ignoreCase = true))
                                        val purProv = DeleterAuditFormatter.formatProvenanceSummary(
                                            userName = pur.createdByUserName,
                                            gmail = pur.createdByGmail,
                                            deviceModel = pur.createdByDeviceModel,
                                            fallbackLabel = pur.createdByDeviceName,
                                            isViewerPrimaryAdmin = deviceAuth.shouldExposeAdminDetails(),
                                            actorIsPrimaryAdmin = purActorIsPrimary
                                        )
                                        Text(
                                            "${pur.invoiceNumber} • ${formatDateTime(pur.timestamp)} • 👤 $purProv",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = adaptiveSecondaryText(),
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(formatCurrency(pur.grandTotal, settings.currencySymbol), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${pur.paymentStatus} (Paid: ${formatCurrency(pur.paidAmount, settings.currencySymbol)})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (pur.dueAmount > 0) adaptiveDangerText() else adaptiveSuccessText()
                                        )
                                    }
                                }
                                if (pur.note.isNotBlank()) {
                                    Text("Note: ${pur.note}", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                                if (pur.attachmentUri.isNotBlank()) {
                                    ReceiptPhotoThumbnailBadge(
                                        photoPath = pur.attachmentUri,
                                        onClick = { viewingPhotoPurchase = pur },
                                        label = "Purchase Bill (بل فوٹو)"
                                    )
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    if (isAlreadyReturned) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(adaptiveDangerContainer())
                                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                        ) {
                                            Text("Returned", color = adaptiveDangerText(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { returnTargetPurchase = pur },
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLoss)
                                        ) {
                                            Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Purchase Return")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Add Purchase Line Dialog
    if (editingLineProduct != null) {
        val prod = editingLineProduct!!
        var qtyText by remember(prod) { mutableStateOf("10") }
        var costText by remember(prod) { mutableStateOf(if (prod.purchasePrice > 0) "${prod.purchasePrice}" else "") }
        ResponsiveMobileFormDialog(
            onDismissRequest = { editingLineProduct = null },
            title = "Purchase '${prod.name}'",
            confirmButton = {
                Button(
                    onClick = {
                        val qty = qtyText.toIntOrNull() ?: 0
                        val cost = costText.toDoubleOrNull() ?: 0.0
                        if (qty > 0 && cost >= 0.0) {
                            val existingIdx = draftLines.indexOfFirst { it.product.id == prod.id }
                            val newLine = PurchaseDraftLine(prod, qty, cost)
                            if (existingIdx >= 0) draftLines[existingIdx] = newLine else draftLines.add(newLine)
                            editingLineProduct = null
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Add to Bill") }
            },
            dismissButton = {
                TextButton(
                    onClick = { editingLineProduct = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            OutlinedTextField(
                value = qtyText,
                onValueChange = { qtyText = it },
                label = { Text("Quantity (${prod.unit}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = costText,
                onValueChange = { costText = it },
                label = { Text("Unit Purchase Cost (${settings.currencySymbol}) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Supplier Picker Dialog
    if (showSupplierPicker) {
        ResponsiveMobileFormDialog(
            onDismissRequest = { showSupplierPicker = false },
            title = "Select Supplier",
            dismissButton = {
                TextButton(
                    onClick = { showSupplierPicker = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Close") }
            }
        ) {
            if (suppliers.isEmpty()) {
                Text("No suppliers in Khata yet. Add a supplier from Khata -> Suppliers tab or type a cash supplier name.")
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp)) {
                    items(suppliers, key = { it.id }) { sup ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selectedSupplier = sup
                                    customSupplierName = sup.name
                                    showSupplierPicker = false
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(sup.name, fontWeight = FontWeight.Bold)
                                Text(sup.phone, style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                            }
                            Text(formatCurrency(sup.currentBalance, settings.currencySymbol), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }

    // Purchase Return Confirmation
    if (returnTargetPurchase != null) {
        val pur = returnTargetPurchase!!
        var refundMode by remember(pur) { mutableStateOf("Cash") }
        var reason by remember(pur) { mutableStateOf("Defective / Excess Stock Return") }
        ResponsiveMobileFormDialog(
            onDismissRequest = { returnTargetPurchase = null },
            title = "Return Purchase #${pur.invoiceNumber}",
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.processPurchaseReturn(pur.id, refundMode, reason.trim())
                        returnTargetPurchase = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Confirm Return") }
            },
            dismissButton = {
                TextButton(
                    onClick = { returnTargetPurchase = null },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            Text("Stock will be deducted and supplier payable / cash account adjusted.")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Cash", "Bank").forEach { mode ->
                    FilterChip(
                        selected = refundMode == mode,
                        onClick = { refundMode = mode },
                        label = { Text("Refund to $mode") }
                    )
                }
            }
            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("Return Reason") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showAddProductDialog) {
        ProductAddEditDialog(
            product = null,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showAddProductDialog = false },
            onSave = {
                viewModel.addProduct(it)
                showAddProductDialog = false
            }
        )
    }

    if (viewingPhotoPurchase != null) {
        ReceiptPhotoViewerDialog(
            photoPath = viewingPhotoPurchase!!.attachmentUri,
            title = "Purchase Bill — ${viewingPhotoPurchase!!.supplierName}",
            onDismiss = { viewingPhotoPurchase = null }
        )
    }
}
