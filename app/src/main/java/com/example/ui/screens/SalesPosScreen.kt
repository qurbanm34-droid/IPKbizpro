package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Undo
import com.example.ui.components.BarcodeScannerModal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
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
import com.example.data.DeviceAuthInfo
import com.example.data.entity.CustomerParty
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.ui.CartItem
import com.example.ui.VyaparViewModel
import com.example.ui.components.CalculatorAmountField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.components.rememberPhoneContactPicker
import com.example.util.ExpressionCalculator
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText

@Composable
fun SalesPosScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    var selectedScreenTab by remember { mutableIntStateOf(0) } // 0 = POS Counter, 1 = Sales History / Returns
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val cartItems by viewModel.cartItems.collectAsStateWithLifecycle()
    val selectedCustomer by viewModel.selectedCustomerForSale.collectAsStateWithLifecycle()
    val paymentMethod by viewModel.posPaymentMethod.collectAsStateWithLifecycle()
    val discountAmount by viewModel.posDiscountAmount.collectAsStateWithLifecycle()
    val posSaleTimestamp by viewModel.posSaleTimestamp.collectAsStateWithLifecycle()
    val allCustomers by viewModel.allParties.collectAsStateWithLifecycle()
    val customerList = allCustomers.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER }
    val allSales by viewModel.allSales.collectAsStateWithLifecycle()
    val allSaleReturns by viewModel.allSaleReturns.collectAsStateWithLifecycle()

    val posCustomerName by viewModel.posCustomerName.collectAsStateWithLifecycle()
    val posCustomerPhone by viewModel.posCustomerPhone.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("All") }
    var showCustomerPicker by remember { mutableStateOf(false) }
    var showQuickCustomerDialog by remember { mutableStateOf(false) }
    var showDiscountDialog by remember { mutableStateOf(false) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var showAddProductDialog by remember { mutableStateOf(false) }
    var initialBarcodeForNewProduct by remember { mutableStateOf("") }
    var initialNameForNewProduct by remember { mutableStateOf("") }
    var showQuickCustomItemDialog by remember { mutableStateOf(false) }
    var partialPaidInput by remember { mutableStateOf("") }

    val context = LocalContext.current

    Column(modifier = modifier.fillMaxSize()) {
        TabRow(selectedTabIndex = selectedScreenTab) {
            Tab(
                selected = selectedScreenTab == 0,
                onClick = { selectedScreenTab = 0 },
                text = { Text("⚡️ POS Billing (${cartItems.size})", fontWeight = FontWeight.SemiBold) }
            )
            Tab(
                selected = selectedScreenTab == 1,
                onClick = { selectedScreenTab = 1 },
                text = { Text("🧾 Sales History & Returns", fontWeight = FontWeight.SemiBold) }
            )
        }

        if (selectedScreenTab == 0) {
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                VyaparSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search item name or barcode..."
                )
            }
            // POS Counter View
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sales_pos_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Customer Information Card (Always prominently visible at the top)
                item {
                    ElevatedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pos_customer_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Person, contentDescription = null, tint = adaptiveBrandAccent())
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Customer Info (گاہک کی تفصیل)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (selectedCustomer != null || posCustomerName.isNotBlank() || posCustomerPhone.isNotBlank()) {
                                    TextButton(
                                        onClick = {
                                            viewModel.setSelectedCustomerForSale(null)
                                            viewModel.setPosCustomerName("")
                                            viewModel.setPosCustomerPhone("")
                                        }
                                    ) {
                                        Text("Clear", color = CrimsonLoss, fontSize = 12.sp)
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Editable Customer Name & Phone Fields
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = posCustomerName,
                                    onValueChange = { viewModel.setPosCustomerName(it) },
                                    label = { Text("Customer Name / گاہک کا نام *") },
                                    placeholder = { Text("Walk-in / گاہک کا نام") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("pos_customer_name_input")
                                )
                                OutlinedTextField(
                                    value = posCustomerPhone,
                                    onValueChange = { viewModel.setPosCustomerPhone(it) },
                                    label = { Text("Mobile / فون") },
                                    placeholder = { Text("0300 1234567") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("pos_customer_phone_input")
                                )
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            // Quick Customer Selection Chips
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        viewModel.setSelectedCustomerForSale(null)
                                        viewModel.setPosCustomerName("Walk-in Customer")
                                        viewModel.setPosCustomerPhone("")
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Text("Walk-in (عام گاہک)", fontSize = 11.sp)
                                }

                                Button(
                                    onClick = { showCustomerPicker = true },
                                    shape = RoundedCornerShape(8.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("From Khata (کھاتہ)", fontSize = 11.sp)
                                }

                                OutlinedButton(
                                    onClick = { showQuickCustomerDialog = true },
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(34.dp)
                                ) {
                                    Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ New Khata", fontSize = 11.sp)
                                }
                            }

                            // Selected Khata Customer Balance Banner
                            if (selectedCustomer != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selectedCustomer!!.currentBalance > 0) adaptiveDangerContainer() else adaptiveSuccessContainer())
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Khata: ${selectedCustomer!!.name} • Udhar: ${formatCurrency(selectedCustomer!!.currentBalance, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selectedCustomer!!.currentBalance > 0) adaptiveDangerText() else adaptiveSuccessText()
                                    )
                                    Text(
                                        text = if (selectedCustomer!!.currentBalance > 0) "Lena Hai (Receivable)" else "Hisab Clear",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (selectedCustomer!!.currentBalance > 0) adaptiveDangerText() else adaptiveSuccessText()
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Barcode Scanner & Add Product Action Buttons
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { showBarcodeScanner = true },
                            modifier = Modifier
                                .weight(1.2f)
                                .height(52.dp)
                                .testTag("open_barcode_scanner_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Scan Barcode (اسکین)", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                Text("Auto adds items to bill", fontSize = 10.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                        }

                        Button(
                            onClick = {
                                initialBarcodeForNewProduct = ""
                                initialNameForNewProduct = ""
                                showAddProductDialog = true
                            },
                            modifier = Modifier
                                .weight(0.9f)
                                .height(52.dp)
                                .testTag("pos_add_product_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Column {
                                Text("+ Add Product", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 14.sp)
                                Text("نئی پروڈکٹ", fontSize = 10.sp, color = Color.White.copy(alpha = 0.85f))
                            }
                        }
                    }
                }

                // Cart Summary Banner if items exist
                if (cartItems.isNotEmpty()) {
                    item {
                        ElevatedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("active_cart_card"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.ShoppingCart, contentDescription = null, tint = NavyPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Current Bill (${cartItems.sumOf { it.quantity }} items)",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    TextButton(onClick = { viewModel.clearCart() }) {
                                        Text("Clear", color = CrimsonLoss)
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                                // Cart Items List
                                cartItems.forEach { cartItem ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1.5f)) {
                                            Text(
                                                text = cartItem.product.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${formatCurrency(cartItem.unitPrice, settings.currencySymbol)} each",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }

                                        // Quantity Controller
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.background(
                                                MaterialTheme.colorScheme.surfaceVariant,
                                                RoundedCornerShape(8.dp)
                                            )
                                        ) {
                                            IconButton(
                                                onClick = { viewModel.updateCartItemQuantity(cartItem.product.id, cartItem.quantity - 1) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Remove, contentDescription = "Decrease", modifier = Modifier.size(16.dp))
                                            }
                                            Text(
                                                text = "${cartItem.quantity}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp)
                                            )
                                            IconButton(
                                                onClick = { viewModel.updateCartItemQuantity(cartItem.product.id, cartItem.quantity + 1) },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Add, contentDescription = "Increase", modifier = Modifier.size(16.dp))
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(12.dp))

                                        Text(
                                            text = formatCurrency(cartItem.total, settings.currencySymbol),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }

                                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

                                // Customer Selection
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showCustomerPicker = true }
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = if (selectedCustomer != null) selectedCustomer!!.name else "Walk-in Counter (Cash)",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            if (selectedCustomer != null) {
                                                Text(
                                                    text = "Previous Udhar: ${formatCurrency(selectedCustomer!!.currentBalance, settings.currencySymbol)}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (selectedCustomer!!.currentBalance > 0) CrimsonLoss else EmeraldProfit
                                                )
                                            }
                                        }
                                    }
                                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = null)
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Payment Method Selection
                                Text("Payment Method:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    listOf(
                                        SaleInvoice.STATUS_PAID_CASH to "Cash",
                                        SaleInvoice.STATUS_PAID_ONLINE to "Bank/Online",
                                        SaleInvoice.STATUS_PARTIAL to "Partial",
                                        SaleInvoice.STATUS_UDHARI_CREDIT to "Udhari"
                                    ).forEach { (method, shortLabel) ->
                                        val isSelected = paymentMethod == method
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(
                                                    if (isSelected) {
                                                        if (method == SaleInvoice.STATUS_UDHARI_CREDIT) CrimsonLoss else NavyPrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant
                                                    }
                                                )
                                                .clickable {
                                                    viewModel.setPosPaymentMethod(method)
                                                    if ((method == SaleInvoice.STATUS_UDHARI_CREDIT || method == SaleInvoice.STATUS_PARTIAL) && selectedCustomer == null) {
                                                        showCustomerPicker = true
                                                    }
                                                }
                                                .padding(vertical = 10.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = shortLabel,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isSelected) Color.White else MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Bill Breakdown: Subtotal, Discount, Grand Total
                                val subtotal = cartItems.sumOf { it.total }
                                val taxableSubtotal = (subtotal - discountAmount).coerceAtLeast(0.0)
                                val taxAmount = if (settings.isTaxEnabled) taxableSubtotal * (settings.taxRatePercent / 100.0) else 0.0
                                val grandTotal = taxableSubtotal + taxAmount

                                if (paymentMethod == SaleInvoice.STATUS_PARTIAL) {
                                    val paidVal = (partialPaidInput.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
                                    val dueVal = (grandTotal - paidVal).coerceAtLeast(0.0)
                                    OutlinedTextField(
                                        value = partialPaidInput,
                                        onValueChange = { partialPaidInput = it },
                                        label = { Text("Paid Amount Now (${settings.currencySymbol})") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("pos_partial_paid_input")
                                    )
                                    Text(
                                        text = "Remaining Udhar (Due): ${formatCurrency(dueVal, settings.currencySymbol)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = adaptiveDangerText(),
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp)
                                    )
                                }

                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Subtotal", style = MaterialTheme.typography.bodySmall)
                                    Text(formatCurrency(subtotal, settings.currencySymbol), style = MaterialTheme.typography.bodySmall)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showDiscountDialog = true },
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("Discount (Tap to edit)", style = MaterialTheme.typography.bodySmall, color = adaptiveBrandAccent())
                                    Text(
                                        if (discountAmount > 0) "- ${formatCurrency(discountAmount, settings.currencySymbol)}" else "Rs 0",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = if (discountAmount > 0) adaptiveSuccessText() else adaptiveSecondaryText()
                                    )
                                }
                                if (settings.isTaxEnabled) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("GST / Tax (${settings.taxRatePercent}%)", style = MaterialTheme.typography.bodySmall)
                                        Text(formatCurrency(taxAmount, settings.currencySymbol), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("Total Amount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        formatCurrency(grandTotal, settings.currencySymbol),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Invoice Date & Time (Default: Right Now, or custom)
                                EntryDateTimePickerField(
                                    timestamp = posSaleTimestamp ?: System.currentTimeMillis(),
                                    onTimestampChanged = { viewModel.setPosSaleTimestamp(it) },
                                    label = "Invoice Date & Time"
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Complete Sale Action Button
                                Button(
                                    onClick = {
                                        if ((paymentMethod == SaleInvoice.STATUS_UDHARI_CREDIT || paymentMethod == SaleInvoice.STATUS_PARTIAL) &&
                                            selectedCustomer == null && posCustomerName.isBlank()
                                        ) {
                                            Toast.makeText(context, "Please select or enter a Customer for Udhari/Partial bill", Toast.LENGTH_SHORT).show()
                                            showCustomerPicker = true
                                        } else {
                                            val customPaid = if (paymentMethod == SaleInvoice.STATUS_PARTIAL) partialPaidInput.toDoubleOrNull() ?: 0.0 else null
                                            viewModel.checkoutSale(customPaidAmount = customPaid)
                                            partialPaidInput = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("checkout_sale_button"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (paymentMethod == SaleInvoice.STATUS_UDHARI_CREDIT) CrimsonLoss else EmeraldProfit
                                    ),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Receipt, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = if (paymentMethod == SaleInvoice.STATUS_UDHARI_CREDIT) "Save Udhari Bill (${formatCurrency(grandTotal, settings.currencySymbol)})"
                                        else "Save & Print Bill (${formatCurrency(grandTotal, settings.currencySymbol)})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 16.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }

                // Item Catalog Header & Search
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Product Catalog",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = { showQuickCustomItemDialog = true },
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .height(36.dp)
                                .testTag("pos_custom_item_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Quick / Unlisted Item", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Category Chips
                item {
                    val categories = listOf("All") + products.map { it.category }.distinct()
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(categories) { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { selectedCategory = cat },
                                label = { Text(cat) }
                            )
                        }
                    }
                }

                // Filtered Products List
                val filteredProducts = products.filter {
                    (searchQuery.isEmpty() || it.name.contains(searchQuery, ignoreCase = true) || it.barcode.contains(searchQuery)) &&
                            (selectedCategory == "All" || it.category == selectedCategory)
                }

                if (filteredProducts.isEmpty()) {
                    item {
                        if (searchQuery.isNotBlank()) {
                            ElevatedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "پروڈکٹ نہیں ملی (No product matching '$searchQuery')",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Add this item to stock immediately and ring it up:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.Gray
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                initialNameForNewProduct = searchQuery
                                                initialBarcodeForNewProduct = if (searchQuery.all { it.isDigit() }) searchQuery else ""
                                                showAddProductDialog = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null, tint = Color.White)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("Add '$searchQuery'", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                initialNameForNewProduct = searchQuery
                                                showQuickCustomItemDialog = true
                                            },
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Text("Quick Sell", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        } else {
                            EmptyStateView(
                                icon = Icons.Default.PointOfSale,
                                title = "No products found in stock",
                                description = "Tap '+ Add Product' above to register your products."
                            )
                        }
                    }
                } else {
                    items(filteredProducts) { product ->
                        ProductPosCard(
                            product = product,
                            currencySymbol = settings.currencySymbol,
                            onAddToCart = { viewModel.addToCart(product) }
                        )
                    }
                }
            }
        } else {
            // Sales History & Return Tab
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("sales_history_screen"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text(
                        text = "Completed Sales Invoices (${allSales.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "View details, share receipt, or process customer return",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                if (allSales.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.Receipt,
                            title = "No sales history yet",
                            description = "Your completed bills will appear here."
                        )
                    }
                } else {
                    items(allSales) { sale ->
                        val isReturned = allSaleReturns.any { it.originalSaleId == sale.id }
                        SaleHistoryItemCard(
                            sale = sale,
                            isAlreadyReturned = isReturned,
                            currencySymbol = settings.currencySymbol,
                            viewerDeviceAuth = deviceAuth,
                            onReturnSale = { refundMode, reason ->
                                viewModel.processSaleReturn(sale.id, refundMode, reason)
                            },
                            onDeleteSale = {
                                viewModel.deleteSaleInvoice(sale)
                            }
                        )
                    }
                }
            }
        }
    }

    // Customer Picker Dialog
    if (showCustomerPicker) {
        ResponsiveMobileFormDialog(
            onDismissRequest = { showCustomerPicker = false },
            title = "Select Customer for Bill",
            dismissButton = {
                TextButton(
                    onClick = { showCustomerPicker = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            TextButton(
                onClick = {
                    viewModel.setSelectedCustomerForSale(null)
                    showCustomerPicker = false
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Walk-in Counter (Cash / No Khata)", fontWeight = FontWeight.Bold)
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
                items(customerList) { customer ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                viewModel.setSelectedCustomerForSale(customer)
                                showCustomerPicker = false
                            }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(customer.name, fontWeight = FontWeight.Bold)
                            Text(customer.phone, style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                        }
                        Text(
                            text = formatCurrency(customer.currentBalance, settings.currencySymbol),
                            fontWeight = FontWeight.Bold,
                            color = if (customer.currentBalance > 0) CrimsonLoss else EmeraldProfit
                        )
                    }
                }
            }
            OutlinedButton(
                onClick = {
                    showCustomerPicker = false
                    showQuickCustomerDialog = true
                },
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add New Customer")
            }
        }
    }

    // Quick Add Customer Dialog
    if (showQuickCustomerDialog) {
        var newName by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        val pickContact = rememberPhoneContactPicker { pickedName, pickedPhone ->
            if (pickedName.isNotBlank()) newName = pickedName
            if (pickedPhone.isNotBlank()) newPhone = pickedPhone
        }
        ResponsiveMobileFormDialog(
            onDismissRequest = { showQuickCustomerDialog = false },
            title = "Add Customer",
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank()) {
                            val newCustomer = CustomerParty(
                                name = newName.trim(),
                                phone = newPhone.trim(),
                                partyType = CustomerParty.PARTY_TYPE_CUSTOMER
                            )
                            viewModel.addParty(newCustomer)
                            viewModel.setSelectedCustomerForSale(newCustomer)
                            showQuickCustomerDialog = false
                        }
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Save & Select")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showQuickCustomerDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            OutlinedButton(
                onClick = pickContact,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
            ) {
                Icon(Icons.Default.ContactPhone, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pick from Contacts (فون بُک)")
            }
            OutlinedTextField(
                value = newName,
                onValueChange = { newName = it },
                label = { Text("Customer Name *") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = newPhone,
                onValueChange = { newPhone = it },
                label = { Text("Phone Number") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Discount Dialog
    if (showDiscountDialog) {
        var discountInput by remember { mutableStateOf(if (discountAmount > 0) "$discountAmount" else "") }
        ResponsiveMobileFormDialog(
            onDismissRequest = { showDiscountDialog = false },
            title = "Set Bill Discount",
            confirmButton = {
                Button(
                    onClick = {
                        val disc = discountInput.toDoubleOrNull() ?: 0.0
                        viewModel.setPosDiscount(disc)
                        showDiscountDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDiscountDialog = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            OutlinedTextField(
                value = discountInput,
                onValueChange = { discountInput = it },
                label = { Text("Discount Amount (${settings.currencySymbol})") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    // Barcode Scanner Modal (Continuous camera scan + manual simulator)
    if (showBarcodeScanner) {
        BarcodeScannerModal(
            viewModel = viewModel,
            onDismiss = { showBarcodeScanner = false },
            onProductNotFound = { code ->
                initialBarcodeForNewProduct = code
                initialNameForNewProduct = ""
                showAddProductDialog = true
            }
        )
    }

    // Add Product Dialog directly from POS
    if (showAddProductDialog) {
        ProductAddEditDialog(
            product = null,
            currencySymbol = settings.currencySymbol,
            initialBarcode = initialBarcodeForNewProduct,
            initialName = initialNameForNewProduct,
            onDismiss = { showAddProductDialog = false },
            onSave = { newProd ->
                viewModel.addProduct(newProd)
                viewModel.addToCart(newProd)
                showAddProductDialog = false
                Toast.makeText(context, "Added '${newProd.name}' to stock & bill!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Quick Unlisted / Calculator Item Dialog (auto-adds name to Stock on checkout!)
    if (showQuickCustomItemDialog) {
        var customName by remember(initialNameForNewProduct) { mutableStateOf(initialNameForNewProduct) }
        var calcAmountExpr by remember { mutableStateOf("") }
        var qtyOverride by remember { mutableStateOf("1") }
        ResponsiveMobileFormDialog(
            onDismissRequest = { showQuickCustomItemDialog = false },
            title = "Quick Unlisted Item (غیر درج سامان)",
            confirmButton = {
                Button(
                    onClick = {
                        val total = ExpressionCalculator.evaluate(calcAmountExpr) ?: 0.0
                        val qr = ExpressionCalculator.extractQtyAndRate(calcAmountExpr)
                        if (customName.isNotBlank() && total > 0.0) {
                            val finalQty = qr?.first ?: (qtyOverride.toIntOrNull()?.coerceAtLeast(1) ?: 1)
                            val finalRate = qr?.second ?: (total / finalQty)
                            viewModel.addCustomItemToCart(customName.trim(), finalQty, finalRate)
                            initialNameForNewProduct = ""
                            showQuickCustomItemDialog = false
                            Toast.makeText(context, "Added '${customName.trim()}' to bill (will auto-add to Stock)", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).testTag("pos_custom_item_save")
                ) {
                    Text("Add to Bill", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        initialNameForNewProduct = ""
                        showQuickCustomItemDialog = false
                    },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            Text(
                text = "اگر کوئی چیز اسٹاک میں درج نہیں تو نام اور حساب (مثلاً 36x15 یا 12+24) لکھیں۔ بل بننے پر یہ نام خودکار اسٹاک لسٹ میں شامل ہو جائے گا!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = customName,
                onValueChange = { customName = it },
                label = { Text("Item Name / سامان کا نام *") },
                placeholder = { Text("e.g. Soap / صابن") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pos_custom_item_name")
            )
            CalculatorAmountField(
                expression = calcAmountExpr,
                onExpressionChange = { expr ->
                    calcAmountExpr = expr
                    ExpressionCalculator.extractQtyAndRate(expr)?.let { (q, _) ->
                        qtyOverride = q.toString()
                    }
                },
                currencySymbol = settings.currencySymbol,
                label = "Amount / Qty×Rate (e.g. 36x15 or 12+24) *",
                showKeypadInitially = true,
                testTag = "pos_custom_item_calc"
            )
            if (ExpressionCalculator.extractQtyAndRate(calcAmountExpr) == null) {
                OutlinedTextField(
                    value = qtyOverride,
                    onValueChange = { qtyOverride = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun ProductPosCard(
    product: ProductItem,
    currencySymbol: String,
    onAddToCart: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAddToCart() }
            .testTag("product_pos_item_${product.id}"),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Sale: ${formatCurrency(product.salePrice, currencySymbol)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = adaptiveBrandAccent()
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Cost: ${formatCurrency(product.purchasePrice, currencySymbol)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (product.isLowStock) adaptiveDangerContainer() else adaptiveSuccessContainer())
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Stock: ${product.stockQuantity} ${product.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (product.isLowStock) adaptiveDangerText() else adaptiveSuccessText(),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${String.format("%.0f", product.profitPercentage)}% margin",
                        style = MaterialTheme.typography.labelSmall,
                        color = adaptiveSuccessText()
                    )
                    if (product.barcode.isNotBlank()) {
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "• Barcode: ${product.barcode}",
                            style = MaterialTheme.typography.labelSmall,
                            color = adaptiveSecondaryText()
                        )
                    }
                }
            }

            Button(
                onClick = onAddToCart,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Add")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaleHistoryItemCard(
    sale: SaleInvoice,
    isAlreadyReturned: Boolean = false,
    currencySymbol: String,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    onReturnSale: (refundMode: String, reason: String) -> Unit,
    onDeleteSale: () -> Unit = {}
) {
    var showReturnConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val actorIsPrimary = sale.createdByDeviceId.startsWith("dev_primary") ||
        (sale.createdByDeviceId.isBlank() && sale.createdByDeviceName.contains("Admin", ignoreCase = true))
    val provSummary = DeleterAuditFormatter.formatProvenanceSummary(
        userName = sale.createdByUserName,
        gmail = sale.createdByGmail,
        deviceModel = sale.createdByDeviceModel,
        fallbackLabel = sale.createdByDeviceName,
        isViewerPrimaryAdmin = viewerDeviceAuth.shouldExposeAdminDetails(),
        actorIsPrimaryAdmin = actorIsPrimary
    )

    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = sale.customerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text(text = "${sale.invoiceNumber} • ${formatDateTime(sale.timestamp)}", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    Text(
                        text = "👤 $provSummary",
                        style = MaterialTheme.typography.labelSmall,
                        color = adaptiveSecondaryText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = formatCurrency(sale.grandTotal, currencySymbol),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${sale.paymentStatus}${if (sale.dueAmount > 0) " (Due: ${formatCurrency(sale.dueAmount, currencySymbol)})" else ""}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (sale.dueAmount > 0) CrimsonLoss else EmeraldProfit
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isAlreadyReturned) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(adaptiveDangerContainer())
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text("Returned (واپس شدہ)", color = adaptiveDangerText(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    OutlinedButton(
                        onClick = { showReturnConfirm = true },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLoss)
                    ) {
                        Icon(Icons.Default.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Return / Refund")
                    }
                }

                IconButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.testTag("delete_sale_${sale.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Move Bill to Recycle Bin",
                        tint = CrimsonLoss
                    )
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("بل Recycle Bin میں بھیجیں؟", fontWeight = FontWeight.Bold) },
            text = {
                Text("کیا آپ بل #${sale.invoiceNumber} کو Recycle Bin میں منتقل کرنا چاہتے ہیں؟ آئٹمز اسٹاک میں بحال ہو جائیں گے اور آپ کا نام ریکارڈ رہے گا۔")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteSale()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Move to Recycle Bin", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showReturnConfirm) {
        @OptIn(ExperimentalLayoutApi::class)
        var refundMode by remember { mutableStateOf("Cash") }
        var reason by remember { mutableStateOf("Customer Return") }
        ResponsiveMobileFormDialog(
            onDismissRequest = { showReturnConfirm = false },
            title = "Confirm Sale Return",
            confirmButton = {
                Button(
                    onClick = {
                        showReturnConfirm = false
                        onReturnSale(refundMode, reason.trim().ifBlank { "Customer Return" })
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) {
                    Text("Yes, Return")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showReturnConfirm = false },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                ) { Text("Cancel") }
            }
        ) {
            Text("Return bill #${sale.invoiceNumber}? Original invoice stays intact; an immutable Sale Return record will restore stock & adjust Khata/Cash.")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf("Cash", "Online / Bank").forEach { mode ->
                    FilterChip(selected = refundMode == mode, onClick = { refundMode = mode }, label = { Text(mode, fontSize = 11.sp) })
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
}
