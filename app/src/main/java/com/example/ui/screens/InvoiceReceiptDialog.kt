package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.entity.BusinessSettings
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.theme.EmeraldProfit

@Composable
fun InvoiceReceiptDialog(
    sale: SaleInvoice,
    items: List<SaleInvoiceItem>,
    settings: BusinessSettings,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val receiptText = buildReceiptString(sale, items, settings)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .padding(8.dp),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldProfit,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sale Completed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = EmeraldProfit
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_receipt_button")) {
                        Icon(Icons.Default.Close, contentDescription = "Close")
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Thermal-style invoice card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFFFFBEB)),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = settings.shopName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 18.sp
                            ),
                            textAlign = TextAlign.Center
                        )
                        if (settings.address.isNotEmpty()) {
                            Text(
                                text = settings.address,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color.Gray,
                                textAlign = TextAlign.Center
                            )
                        }
                        if (settings.phone.isNotEmpty()) {
                            Text(
                                text = "Ph: ${settings.phone}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                color = Color.Gray,
                                textAlign = TextAlign.Center
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = Color.LightGray)
                        Spacer(modifier = Modifier.height(8.dp))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Bill #: ${sale.invoiceNumber}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace))
                            Text(formatDateTime(sale.timestamp), style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Customer: ${sale.customerName}", style = MaterialTheme.typography.labelMedium.copy(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold))
                            Text("Mode: ${sale.paymentStatus}", style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace))
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        HorizontalDivider(color = Color.LightGray)
                        Spacer(modifier = Modifier.height(6.dp))

                        // Table Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Item", modifier = Modifier.weight(1.8f), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
                            Text("Qty", modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
                            Text("Rate", modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
                            Text("Total", modifier = Modifier.weight(1.2f), textAlign = TextAlign.End, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace))
                        }

                        Spacer(modifier = Modifier.height(4.dp))
                        HorizontalDivider(color = Color.LightGray)
                        Spacer(modifier = Modifier.height(6.dp))

                        // Item Rows
                        items.forEach { item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 3.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(item.productName, modifier = Modifier.weight(1.8f), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                                Text("${item.quantity}", modifier = Modifier.weight(0.7f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                                Text(formatCurrency(item.salePrice, settings.currencySymbol), modifier = Modifier.weight(1f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                                Text(formatCurrency(item.totalPrice, settings.currencySymbol), modifier = Modifier.weight(1.2f), textAlign = TextAlign.End, style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium, fontFamily = FontFamily.Monospace))
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        HorizontalDivider(color = Color.LightGray)
                        Spacer(modifier = Modifier.height(6.dp))

                        // Totals Summary
                        ReceiptRow("Subtotal", formatCurrency(sale.subtotal, settings.currencySymbol))
                        if (sale.discountAmount > 0) {
                            ReceiptRow("Discount", "- ${formatCurrency(sale.discountAmount, settings.currencySymbol)}")
                        }
                        if (sale.taxAmount > 0) {
                            ReceiptRow("Tax", formatCurrency(sale.taxAmount, settings.currencySymbol))
                        }
                        ReceiptRow("Grand Total", formatCurrency(sale.grandTotal, settings.currencySymbol), isBold = true)
                        ReceiptRow("Paid Amount", formatCurrency(sale.paidAmount, settings.currencySymbol))
                        if (sale.dueAmount > 0) {
                            ReceiptRow("Remaining Balance (Udhar)", formatCurrency(sale.dueAmount, settings.currencySymbol), isBold = true, isAlert = true)
                        }

                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = settings.invoiceFooter,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            textAlign = TextAlign.Center,
                            color = Color.DarkGray
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val invoiceHtml = com.example.util.ReportPrintHelper.buildInvoiceReceiptHtml(settings, sale, items)
                            com.example.util.ReportPrintHelper.printHtml(context, "Invoice_${sale.invoiceNumber}", invoiceHtml)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("print_invoice_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = com.example.ui.theme.NavyPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Print, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Print / PDF", color = Color.White, fontWeight = FontWeight.Bold)
                    }

                    Button(
                        onClick = {
                            openWhatsAppMessage(context, "", receiptText)
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("whatsapp_share_bill_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("WhatsApp", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val clip = ClipData.newPlainText("Vyapar Invoice", receiptText)
                            clipboard.setPrimaryClip(clip)
                            Toast.makeText(context, "Bill copied to clipboard", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("copy_bill_button")
                    ) {
                        Icon(imageVector = Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copy")
                    }

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("done_receipt_button")
                    ) {
                        Text("Done")
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptRow(label: String, value: String, isBold: Boolean = false, isAlert: Boolean = false) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                color = if (isAlert) Color.Red else Color.Black
            )
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
                color = if (isAlert) Color.Red else Color.Black
            )
        )
    }
}

fun buildReceiptString(
    sale: SaleInvoice,
    items: List<SaleInvoiceItem>,
    settings: BusinessSettings
): String {
    val sb = StringBuilder()
    sb.append("🧾 *${settings.shopName}*\n")
    if (settings.address.isNotEmpty()) sb.append("📍 ${settings.address}\n")
    if (settings.phone.isNotEmpty()) sb.append("📞 ${settings.phone}\n")
    sb.append("--------------------------------\n")
    sb.append("Bill #: ${sale.invoiceNumber}\n")
    sb.append("Date: ${formatDateTime(sale.timestamp)}\n")
    sb.append("Customer: ${sale.customerName}\n")
    sb.append("Payment: ${sale.paymentStatus}\n")
    sb.append("--------------------------------\n")
    items.forEach { item ->
        sb.append("• ${item.productName}\n")
        sb.append("   ${item.quantity} x ${formatCurrency(item.salePrice, settings.currencySymbol)} = ${formatCurrency(item.totalPrice, settings.currencySymbol)}\n")
    }
    sb.append("--------------------------------\n")
    sb.append("Subtotal: ${formatCurrency(sale.subtotal, settings.currencySymbol)}\n")
    if (sale.discountAmount > 0) sb.append("Discount: -${formatCurrency(sale.discountAmount, settings.currencySymbol)}\n")
    if (sale.taxAmount > 0) sb.append("Tax: ${formatCurrency(sale.taxAmount, settings.currencySymbol)}\n")
    sb.append("*Grand Total: ${formatCurrency(sale.grandTotal, settings.currencySymbol)}*\n")
    sb.append("Paid Amount: ${formatCurrency(sale.paidAmount, settings.currencySymbol)}\n")
    if (sale.dueAmount > 0) {
        sb.append("⚠️ *Udhar / Remaining: ${formatCurrency(sale.dueAmount, settings.currencySymbol)}*\n")
    }
    sb.append("--------------------------------\n")
    sb.append("${settings.invoiceFooter}\n")
    return sb.toString()
}
