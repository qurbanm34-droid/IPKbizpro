package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddShoppingCart
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContactPhone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.KeyboardHide
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.example.data.ai.AiReceiptExtraction
import com.example.data.ai.AiUiState
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CustomerParty
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.ui.KhataCreditBillLineInput
import com.example.ui.components.CalculatorAmountField
import com.example.ui.components.CalculatorKeypadPanel
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.formatCurrency
import com.example.ui.components.openSmsMessage
import com.example.ui.components.openWhatsAppMessage
import com.example.ui.components.rememberPhoneContactPicker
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
import com.example.util.CustomerPdfHelper
import com.example.util.CustomerPdfHelper.PdfExportFilter
import com.example.util.ExpressionCalculator
import com.example.util.PaymentReminderFormatter
import com.example.util.ReceiptPhotoAttachmentField
import com.example.util.ReminderTone
import com.example.util.VoiceNoteRecorderHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddPartyDialog(
    partyType: String,
    existingParties: List<CustomerParty> = emptyList(),
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSelectExistingParty: ((CustomerParty) -> Unit)? = null,
    onSave: (CustomerParty) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var openingBalanceExpr by remember { mutableStateOf("") }
    var isOwedByParty by remember { mutableStateOf(true) }
    var showFullManualForm by remember { mutableStateOf(false) }

    val cleanQuery = name.trim()
    val matchingContacts = remember(cleanQuery, existingParties, partyType) {
        val base = existingParties.filter { it.partyType == partyType }
        if (cleanQuery.isBlank()) base.take(6)
        else base.filter {
            it.name.contains(cleanQuery, ignoreCase = true) ||
                it.phone.contains(cleanQuery, ignoreCase = true)
        }.take(6)
    }
    // Auto-dismiss contact suggestions whenever typed text does NOT match any existing/suggested contact
    val showContactSuggestions = !showFullManualForm && matchingContacts.isNotEmpty()

    val pickContact = rememberPhoneContactPicker { pickedName, pickedPhone ->
        if (pickedName.isNotBlank()) name = pickedName
        if (pickedPhone.isNotBlank()) phone = pickedPhone
        showFullManualForm = true
    }

    val entityLabel = if (partyType == CustomerParty.PARTY_TYPE_CUSTOMER) "Customer" else "Supplier"

    ResponsiveMobileFormDialog(
        title = "Add $entityLabel",
        subtitle = "Type name, pick from Phone Contacts, or enter details",
        onDismiss = onDismiss,
        confirmText = "Save $entityLabel",
        confirmColor = NavyPrimary,
        confirmTestTag = "save_party_button",
        onConfirm = {
            if (name.isNotBlank()) {
                val rawBal = ExpressionCalculator.evaluate(openingBalanceExpr) ?: 0.0
                val signedBal = if (isOwedByParty) rawBal else -rawBal
                onSave(
                    CustomerParty(
                        name = name.trim(),
                        phone = phone.trim(),
                        address = address.trim(),
                        partyType = partyType,
                        currentBalance = signedBal
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Type $entityLabel Name *") },
            placeholder = { Text("Type $entityLabel Name") },
            singleLine = true,
            trailingIcon = {
                if (name.isNotEmpty()) {
                    IconButton(onClick = { name = "" }) {
                        Icon(Icons.Default.Clear, contentDescription = "Clear Name")
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("party_name_input")
        )

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { showFullManualForm = true }
                .testTag("add_new_customer_row"),
            color = adaptiveBrandContainer(),
            shape = RoundedCornerShape(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PersonAdd, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (cleanQuery.isNotBlank()) "Add New $entityLabel: '$cleanQuery'" else "Add New $entityLabel",
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                        color = adaptiveBrandAccent()
                    )
                }
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = adaptiveBrandAccent())
            }
        }

        OutlinedButton(
            onClick = pickContact,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("pick_contact_party_button")
        ) {
            Icon(Icons.Default.ContactPhone, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Pick from Phone Contacts", fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }

        if (showContactSuggestions) {
            Text(
                text = "Existing Contacts",
                style = MaterialTheme.typography.labelSmall,
                color = adaptiveSecondaryText(),
                fontWeight = FontWeight.SemiBold
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("add_customer_suggestions_list"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                matchingContacts.forEach { contact ->
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectExistingParty?.invoke(contact) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(contact.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                if (contact.phone.isNotBlank()) {
                                    Text(contact.phone, fontSize = 11.sp, color = adaptiveSecondaryText())
                                }
                            }
                            Surface(
                                color = adaptiveSuccessContainer(),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "Already Added",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText(),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("party_phone_input")
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Address / City (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        CalculatorAmountField(
            expression = openingBalanceExpr,
            onExpressionChange = { openingBalanceExpr = it },
            currencySymbol = currencySymbol,
            label = "Starting Balance",
            placeholder = "0",
            testTag = "party_opening_balance_input"
        )
        if ((ExpressionCalculator.evaluate(openingBalanceExpr) ?: 0.0) > 0.0) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = isOwedByParty,
                    onClick = { isOwedByParty = true },
                    label = {
                        Text(
                            if (partyType == CustomerParty.PARTY_TYPE_CUSTOMER) "You'll Get (Lena Hai)" else "You'll Give (Dena Hai)",
                            fontSize = 11.sp
                        )
                    }
                )
                FilterChip(
                    selected = !isOwedByParty,
                    onClick = { isOwedByParty = false },
                    label = { Text("Advance / Jama", fontSize = 11.sp) }
                )
            }
        }
    }
}

@Composable
fun EditPartyDialog(
    party: CustomerParty,
    onDismiss: () -> Unit,
    onSave: (CustomerParty) -> Unit
) {
    var name by remember(party) { mutableStateOf(party.name) }
    var phone by remember(party) { mutableStateOf(party.phone) }
    var address by remember(party) { mutableStateOf(party.address) }

    val pickContact = rememberPhoneContactPicker { pickedName, pickedPhone ->
        if (pickedName.isNotBlank()) name = pickedName
        if (pickedPhone.isNotBlank()) phone = pickedPhone
    }

    ResponsiveMobileFormDialog(
        title = "Edit Party Details",
        subtitle = "Update contact details",
        onDismiss = onDismiss,
        confirmText = "Update Party",
        confirmColor = NavyPrimary,
        confirmTestTag = "update_party_save_button",
        onConfirm = {
            if (name.isNotBlank()) {
                onSave(
                    party.copy(
                        name = name.trim(),
                        phone = phone.trim(),
                        address = address.trim()
                    )
                )
            }
        }
    ) {
        OutlinedButton(
            onClick = pickContact,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp)
        ) {
            Icon(Icons.Default.ContactPhone, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Pick Phone from Contacts")
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Name *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("edit_party_name_input")
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("Address / City") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

fun shouldRevealSecondaryKhataFields(
    evaluatedAmount: Double,
    hasSelectedItems: Boolean
): Boolean = evaluatedAmount > 0.0 || hasSelectedItems

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KhataEntryDialog(
    party: CustomerParty,
    isCredit: Boolean,
    products: List<ProductItem>,
    currencySymbol: String,
    aiReceiptScanState: AiUiState,
    onAiReadReceipt: ((String, (AiReceiptExtraction) -> Unit) -> Unit)?,
    onResetAiReceipt: () -> Unit,
    onDismiss: () -> Unit,
    onSaveEntry: (isCredit: Boolean, amount: Double, note: String, timestamp: Long, attachmentUri: String, voiceNoteUri: String) -> Unit,
    onSaveCreditBill: (itemName: String, product: ProductItem?, qty: Int, rate: Double, paidNow: Double, note: String, timestamp: Long, attachmentUri: String) -> Unit,
    onSaveCreditBillMulti: ((lines: List<KhataCreditBillLineInput>, paidNow: Double, note: String, timestamp: Long, attachmentUri: String) -> Unit)? = null
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scrollState = rememberScrollState()

    var amountExpr by remember { mutableStateOf("") }
    var memoryValue by remember { mutableDoubleStateOf(0.0) }
    var showCalculatorIme by remember { mutableStateOf(true) }

    var noteInput by remember { mutableStateOf("") }
    var billNumberInput by remember { mutableStateOf("") }
    var entryTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var attachmentUri by remember { mutableStateOf("") }
    var voiceNotePath by remember { mutableStateOf("") }
    var paidNowExpr by remember { mutableStateOf("") }

    // Multi-select Stock Items state
    val selectedLines = remember { mutableStateListOf<KhataCreditBillLineInput>() }
    var showStockPickerModal by remember { mutableStateOf(false) }

    var isRecording by remember { mutableStateOf(false) }
    var isPlayingVoice by remember { mutableStateOf(false) }
    var recSeconds by remember { mutableIntStateOf(0) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val started = VoiceNoteRecorderHelper.startRecording(context)
            isRecording = started != null
            if (!isRecording) Toast.makeText(context, "Unable to start recorder", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Microphone permission denied", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recSeconds = 0
            while (isRecording) {
                delay(1000L)
                recSeconds++
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            if (VoiceNoteRecorderHelper.isRecording()) {
                VoiceNoteRecorderHelper.stopRecording()
            }
            VoiceNoteRecorderHelper.stopPlayback()
        }
    }

    val headerColor = if (isCredit) CrimsonLoss else EmeraldProfit
    val previewAmt = ExpressionCalculator.evaluate(amountExpr)
    val evaluatedTotal = previewAmt ?: 0.0
    val revealSecondary = shouldRevealSecondaryKhataFields(evaluatedTotal, selectedLines.isNotEmpty())
    val dynamicHeader = if (isCredit) {
        "You Gave ${if (previewAmt != null) formatCurrency(previewAmt, currencySymbol) else currencySymbol} To ${party.name}"
    } else {
        "You Got ${if (previewAmt != null) formatCurrency(previewAmt, currencySymbol) else currencySymbol} From ${party.name}"
    }

    val dismissKeypadOnScroll = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && kotlin.math.abs(available.y) > 4f && showCalculatorIme) {
                    showCalculatorIme = false
                }
                return Offset.Zero
            }
        }
    }

    fun syncAmountFromSelectedLines() {
        val total = selectedLines.sumOf { it.quantity * it.unitRate }
        if (total > 0.0) {
            amountExpr = ExpressionCalculator.formatCompact(total)
        }
    }

    fun performSave() {
        if (isRecording) {
            VoiceNoteRecorderHelper.stopRecording()?.let { voiceNotePath = it }
            isRecording = false
        }
        val finalTotal = ExpressionCalculator.evaluate(amountExpr) ?: 0.0
        if (finalTotal <= 0.0) {
            Toast.makeText(context, "Please enter an amount greater than 0", Toast.LENGTH_SHORT).show()
            return
        }
        val billPrefix = billNumberInput.trim().takeIf { it.isNotBlank() }?.let { "Bill #$it" }.orEmpty()
        val combinedNote = listOf(billPrefix, noteInput.trim()).filter { it.isNotBlank() }.joinToString(" • ")

        if (isCredit && selectedLines.isNotEmpty()) {
            val paidNow = ExpressionCalculator.evaluate(paidNowExpr) ?: 0.0
            if (onSaveCreditBillMulti != null && party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) {
                onSaveCreditBillMulti(selectedLines.toList(), paidNow, combinedNote, entryTimestamp, attachmentUri)
            } else if (selectedLines.size == 1 && party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) {
                val first = selectedLines.first()
                onSaveCreditBill(
                    first.itemName,
                    first.product,
                    first.quantity,
                    first.unitRate,
                    paidNow,
                    combinedNote,
                    entryTimestamp,
                    attachmentUri
                )
            } else {
                val itemsSummary = selectedLines.joinToString(", ") { "${it.itemName} ×${it.quantity}" }
                val noteWithItems = listOf(combinedNote, itemsSummary).filter { it.isNotBlank() }.joinToString(" • ")
                onSaveEntry(isCredit, finalTotal, noteWithItems, entryTimestamp, attachmentUri, voiceNotePath)
            }
        } else {
            val formulaSuffix = if (ExpressionCalculator.hasOperator(amountExpr) && combinedNote.isBlank()) {
                "Calc: $amountExpr"
            } else ""
            val finalNote = combinedNote.ifBlank { formulaSuffix }
            onSaveEntry(isCredit, finalTotal, finalNote, entryTimestamp, attachmentUri, voiceNotePath)
        }
        onResetAiReceipt()
        onDismiss()
        Toast.makeText(context, "Entry saved", Toast.LENGTH_SHORT).show()
    }

    Dialog(
        onDismissRequest = {
            if (showCalculatorIme) {
                showCalculatorIme = false
            } else {
                onResetAiReceipt()
                onDismiss()
            }
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .imePadding()
                .navigationBarsPadding()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    if (showCalculatorIme) {
                        showCalculatorIme = false
                        focusManager.clearFocus(force = true)
                    } else {
                        onResetAiReceipt()
                        onDismiss()
                    }
                },
            contentAlignment = Alignment.BottomCenter
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 620.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { /* prevent scrim dismiss when tapping sheet */ },
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Color-coded Header Strip (You Gave = Red, You Got = Green)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        color = headerColor
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = dynamicHeader,
                                    color = Color.White,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 15.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Enter amount on Rs. or select Stock items",
                                    color = Color.White.copy(alpha = 0.85f),
                                    fontSize = 11.sp
                                )
                            }
                            IconButton(
                                onClick = {
                                    onResetAiReceipt()
                                    onDismiss()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                            }
                        }
                    }

                    // Scrollable Form Area
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .heightIn(max = 460.dp)
                            .nestedScroll(dismissKeypadOnScroll)
                            .verticalScroll(scrollState)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {
                                if (showCalculatorIme) {
                                    showCalculatorIme = false
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        // 1. Primary Input #1: "Rs." Amount Field (opens docked IME calculator)
                        CalculatorAmountField(
                            expression = amountExpr,
                            onExpressionChange = { amountExpr = it },
                            currencySymbol = currencySymbol,
                            label = "Rs.",
                            placeholder = "0 (Tap for calculator)",
                            showKeypadInitially = true,
                            autoOpenOnTap = true,
                            showKeypadOverride = showCalculatorIme,
                            onShowKeypadChange = { open ->
                                if (open) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                }
                                showCalculatorIme = open
                            },
                            renderInlineKeypad = false,
                            onEnterPressed = { showCalculatorIme = false },
                            testTag = "entry_amount_input"
                        )

                        // 2. Primary Input #2: "Add Items" (Multi-select Stock items)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    showCalculatorIme = false
                                    keyboardController?.hide()
                                    showStockPickerModal = true
                                }
                                .testTag("entry_add_items_button"),
                            shape = RoundedCornerShape(12.dp),
                            color = adaptiveBrandContainer().copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, adaptiveBrandAccent().copy(alpha = 0.35f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Icon(
                                        imageVector = Icons.Default.AddShoppingCart,
                                        contentDescription = "Add Items",
                                        tint = adaptiveBrandAccent(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            text = if (selectedLines.isEmpty()) "Add Items" else "Add Items (${selectedLines.size} selected)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = adaptiveBrandAccent()
                                        )
                                        Text(
                                            text = if (selectedLines.isEmpty()) {
                                                "Pick multiple items from Stock • Qty & Rate synced"
                                            } else {
                                                "Tap to add or change Stock items"
                                            },
                                            fontSize = 10.5.sp,
                                            color = adaptiveSecondaryText()
                                        )
                                    }
                                }
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = "Open Stock Selector",
                                    tint = adaptiveBrandAccent()
                                )
                            }
                        }

                        // Selected Multi-Stock Lines Preview with Quantity Stepper
                        if (selectedLines.isNotEmpty()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth().testTag("selected_stock_items_summary"),
                                shape = RoundedCornerShape(10.dp),
                                color = adaptiveSuccessContainer().copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, EmeraldProfit.copy(alpha = 0.3f))
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    selectedLines.forEachIndexed { idx, line ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = line.itemName,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${formatCurrency(line.unitRate, currencySymbol)} × ${line.quantity} = ${formatCurrency(line.unitRate * line.quantity, currencySymbol)}",
                                                    fontSize = 10.5.sp,
                                                    color = adaptiveSuccessText(),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                IconButton(
                                                    onClick = {
                                                        if (line.quantity > 1) {
                                                            selectedLines[idx] = line.copy(quantity = line.quantity - 1)
                                                        } else {
                                                            selectedLines.removeAt(idx)
                                                        }
                                                        syncAmountFromSelectedLines()
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Remove, contentDescription = "Decrease Qty", modifier = Modifier.size(16.dp))
                                                }
                                                Text(
                                                    text = "${line.quantity}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp,
                                                    modifier = Modifier.padding(horizontal = 4.dp)
                                                )
                                                IconButton(
                                                    onClick = {
                                                        selectedLines[idx] = line.copy(quantity = line.quantity + 1)
                                                        syncAmountFromSelectedLines()
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Add, contentDescription = "Increase Qty", modifier = Modifier.size(16.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        selectedLines.removeAt(idx)
                                                        syncAmountFromSelectedLines()
                                                    },
                                                    modifier = Modifier.size(30.dp)
                                                ) {
                                                    Icon(Icons.Default.Close, contentDescription = "Remove Item", tint = CrimsonLoss, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Progressive Disclosure: Secondary fields appear ONLY after amount > 0 or items selected
                        AnimatedVisibility(
                            visible = revealSecondary,
                            enter = fadeIn() + expandVertically(),
                            exit = fadeOut() + shrinkVertically()
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Details Note (auto-closes calculator IME so soft keyboard can appear cleanly)
                                OutlinedTextField(
                                    value = noteInput,
                                    onValueChange = { noteInput = it },
                                    label = { Text("Enter details...") },
                                    placeholder = { Text("Enter details...") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { if (it.isFocused) showCalculatorIme = false }
                                        .testTag("entry_details_input")
                                )

                                // Bill Number & Optional Paid Now row
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedTextField(
                                        value = billNumberInput,
                                        onValueChange = { billNumberInput = it },
                                        label = { Text("Add Bill Number") },
                                        placeholder = { Text("e.g. INV-102") },
                                        leadingIcon = { Icon(Icons.Default.Receipt, contentDescription = null, modifier = Modifier.size(18.dp)) },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .onFocusChanged { if (it.isFocused) showCalculatorIme = false }
                                            .testTag("entry_bill_number_input")
                                    )
                                    if (isCredit && selectedLines.isNotEmpty() && party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) {
                                        OutlinedTextField(
                                            value = paidNowExpr,
                                            onValueChange = { paidNowExpr = it },
                                            label = { Text("Paid Now") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            singleLine = true,
                                            modifier = Modifier
                                                .weight(0.85f)
                                                .onFocusChanged { if (it.isFocused) showCalculatorIme = false }
                                                .testTag("entry_paid_now_input")
                                        )
                                    }
                                }

                                // Date & Time Picker
                                Box(
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { showCalculatorIme = false }
                                ) {
                                    EntryDateTimePickerField(
                                        timestamp = entryTimestamp,
                                        onTimestampChanged = {
                                            showCalculatorIme = false
                                            entryTimestamp = it
                                        },
                                        label = "Date & Time"
                                    )
                                }

                                // Attach Voice Note Row
                                Surface(
                                    modifier = Modifier.fillMaxWidth().testTag("attach_voice_note_card"),
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(
                                                imageVector = if (isRecording) Icons.Default.GraphicEq else Icons.Default.Mic,
                                                contentDescription = "Voice Note",
                                                tint = if (isRecording) CrimsonLoss else adaptiveBrandAccent(),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = when {
                                                    isRecording -> "Recording... ${recSeconds}s"
                                                    voiceNotePath.isNotBlank() -> "Voice Note Attached"
                                                    else -> "Attach Voice Note"
                                                },
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isRecording) CrimsonLoss else MaterialTheme.colorScheme.onSurface
                                            )
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            if (voiceNotePath.isNotBlank() && !isRecording) {
                                                IconButton(
                                                    onClick = {
                                                        showCalculatorIme = false
                                                        if (isPlayingVoice) {
                                                            VoiceNoteRecorderHelper.stopPlayback()
                                                            isPlayingVoice = false
                                                        } else {
                                                            isPlayingVoice = VoiceNoteRecorderHelper.playAudio(voiceNotePath) {
                                                                isPlayingVoice = false
                                                            }
                                                        }
                                                    },
                                                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = if (isPlayingVoice) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                        contentDescription = if (isPlayingVoice) "Stop Playback" else "Play Voice Note",
                                                        tint = EmeraldProfit
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        VoiceNoteRecorderHelper.stopPlayback()
                                                        VoiceNoteRecorderHelper.deleteFileIfExists(voiceNotePath)
                                                        voiceNotePath = ""
                                                        isPlayingVoice = false
                                                    },
                                                    modifier = Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 44.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove Voice Note", tint = CrimsonLoss)
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        showCalculatorIme = false
                                                        if (isRecording) {
                                                            VoiceNoteRecorderHelper.stopRecording()?.let { voiceNotePath = it }
                                                            isRecording = false
                                                        } else {
                                                            val granted = ContextCompat.checkSelfPermission(
                                                                context, Manifest.permission.RECORD_AUDIO
                                                            ) == PackageManager.PERMISSION_GRANTED
                                                            if (granted) {
                                                                val path = VoiceNoteRecorderHelper.startRecording(context)
                                                                isRecording = path != null
                                                            } else {
                                                                audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                                            }
                                                        }
                                                    },
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (isRecording) CrimsonLoss else NavyPrimary
                                                    ),
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                    modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("voice_record_toggle_button")
                                                ) {
                                                    Icon(
                                                        imageVector = if (isRecording) Icons.Default.Stop else Icons.Default.Mic,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (isRecording) "Stop" else "Record", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }

                                // Attach Photo / Bill Photo
                                ReceiptPhotoAttachmentField(
                                    photoPath = attachmentUri,
                                    onPhotoPathChanged = {
                                        showCalculatorIme = false
                                        attachmentUri = it
                                    },
                                    label = "Attach Bill / Receipt Photo",
                                    isAiScanning = aiReceiptScanState is AiUiState.Loading,
                                    onAiReadReceipt = if (onAiReadReceipt != null) { path ->
                                        showCalculatorIme = false
                                        onAiReadReceipt(path) { extracted ->
                                            if (extracted.amount > 0.0) {
                                                amountExpr = ExpressionCalculator.formatCompact(extracted.amount)
                                            }
                                            val combined = listOf(extracted.titleOrParty, extracted.note).filter { it.isNotBlank() }.joinToString(" — ")
                                            if (combined.isNotBlank()) noteInput = combined
                                        }
                                    } else null
                                )

                                if (aiReceiptScanState is AiUiState.Error) {
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = adaptiveDangerContainer()
                                    ) {
                                        Text(
                                            text = aiReceiptScanState.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = adaptiveDangerText(),
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Primary SAVE action bar (always reachable right above docked IME)
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        tonalElevation = 2.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    onResetAiReceipt()
                                    onDismiss()
                                },
                                modifier = Modifier.weight(0.35f).height(46.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("Cancel", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                            Button(
                                onClick = { performSave() },
                                colors = ButtonDefaults.buttonColors(containerColor = headerColor),
                                modifier = Modifier.weight(0.65f).height(46.dp).testTag("save_entry_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("SAVE", fontWeight = FontWeight.ExtraBold, fontSize = 14.sp, color = Color.White)
                            }
                        }
                    }

                    // IME-style Docked Bottom Calculator Keypad
                    AnimatedVisibility(
                        visible = showCalculatorIme,
                        enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                        exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag("khata_docked_calculator_ime")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "🧮 Calculator Keyboard",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = adaptiveSecondaryText()
                                )
                                TextButton(
                                    onClick = { showCalculatorIme = false },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp).testTag("hide_calculator_ime_button")
                                ) {
                                    Icon(Icons.Default.KeyboardHide, contentDescription = "Hide Calculator", modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Hide", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                            CalculatorKeypadPanel(
                                expression = amountExpr,
                                onExpressionChange = { amountExpr = it },
                                memoryValue = memoryValue,
                                onMemoryChange = { memoryValue = it },
                                onEnterPressed = { showCalculatorIme = false },
                                testTag = "entry_amount_input"
                            )
                        }
                    }
                }
            }
        }
    }

    // Multi-Select Stock Picker Dialog
    if (showStockPickerModal) {
        MultiStockPickerDialog(
            products = products,
            initialLines = selectedLines.toList(),
            currencySymbol = currencySymbol,
            onDismiss = { showStockPickerModal = false },
            onConfirm = { updatedLines ->
                selectedLines.clear()
                selectedLines.addAll(updatedLines)
                syncAmountFromSelectedLines()
                showStockPickerModal = false
            }
        )
    }
}

@Composable
private fun MultiStockPickerDialog(
    products: List<ProductItem>,
    initialLines: List<KhataCreditBillLineInput>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onConfirm: (List<KhataCreditBillLineInput>) -> Unit
) {
    var search by remember { mutableStateOf("") }
    val draftLines = remember {
        mutableStateListOf<KhataCreditBillLineInput>().apply { addAll(initialLines) }
    }
    var customName by remember { mutableStateOf("") }
    var customQty by remember { mutableStateOf("1") }
    var customRate by remember { mutableStateOf("") }

    val filteredProducts = remember(products, search) {
        val q = search.trim()
        if (q.isBlank()) products else products.filter {
            it.name.contains(q, ignoreCase = true) ||
                it.category.contains(q, ignoreCase = true) ||
                it.skuCode.contains(q, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Select Stock Items (${draftLines.size} selected)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Search Stock items...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("stock_picker_search_input")
                )

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false).heightIn(max = 260.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredProducts, key = { it.id }) { prod ->
                        val existingIdx = draftLines.indexOfFirst { it.product?.id == prod.id }
                        val isSelected = existingIdx >= 0
                        val qty = if (isSelected) draftLines[existingIdx].quantity else 1

                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isSelected) {
                                        draftLines.removeAt(existingIdx)
                                    } else {
                                        draftLines.add(
                                            KhataCreditBillLineInput(
                                                product = prod,
                                                itemName = prod.name,
                                                quantity = 1,
                                                unitRate = prod.salePrice
                                            )
                                        )
                                    }
                                }
                                .testTag("stock_picker_item_${prod.id}"),
                            colors = CardDefaults.outlinedCardColors(
                                containerColor = if (isSelected) adaptiveSuccessContainer() else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (checked && !isSelected) {
                                                draftLines.add(
                                                    KhataCreditBillLineInput(
                                                        product = prod,
                                                        itemName = prod.name,
                                                        quantity = 1,
                                                        unitRate = prod.salePrice
                                                    )
                                                )
                                            } else if (!checked && isSelected) {
                                                draftLines.removeAt(existingIdx)
                                            }
                                        }
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(prod.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(
                                            text = "Rate: ${formatCurrency(prod.salePrice, currencySymbol)} • Stock: ${prod.stockQuantity} ${prod.unit}",
                                            fontSize = 11.sp,
                                            color = adaptiveSecondaryText()
                                        )
                                    }
                                }
                                if (isSelected) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = {
                                                if (qty > 1) draftLines[existingIdx] = draftLines[existingIdx].copy(quantity = qty - 1)
                                                else draftLines.removeAt(existingIdx)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Remove, contentDescription = "Less", modifier = Modifier.size(16.dp))
                                        }
                                        Text("$qty", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        IconButton(
                                            onClick = {
                                                draftLines[existingIdx] = draftLines[existingIdx].copy(quantity = qty + 1)
                                            },
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = "More", modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()
                Text("Or add custom item:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveSecondaryText())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = customName,
                        onValueChange = { customName = it },
                        placeholder = { Text("Item") },
                        singleLine = true,
                        modifier = Modifier.weight(1.2f)
                    )
                    OutlinedTextField(
                        value = customQty,
                        onValueChange = { customQty = it.filter { c -> c.isDigit() } },
                        placeholder = { Text("Qty") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(0.6f)
                    )
                    OutlinedTextField(
                        value = customRate,
                        onValueChange = { customRate = it.filter { c -> c.isDigit() || c == '.' } },
                        placeholder = { Text("Rate") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(0.8f)
                    )
                    IconButton(
                        onClick = {
                            val r = customRate.toDoubleOrNull() ?: 0.0
                            val q = (customQty.toIntOrNull() ?: 1).coerceAtLeast(1)
                            if (customName.isNotBlank() && r > 0.0) {
                                draftLines.add(KhataCreditBillLineInput(product = null, itemName = customName.trim(), quantity = q, unitRate = r))
                                customName = ""
                                customQty = "1"
                                customRate = ""
                            }
                        }
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add Custom Item", tint = EmeraldProfit)
                    }
                }
            }
        },
        confirmButton = {
            val totalPreview = draftLines.sumOf { it.quantity * it.unitRate }
            Button(
                onClick = { onConfirm(draftLines.toList()) },
                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                modifier = Modifier.testTag("confirm_stock_picker_button")
            ) {
                Text(
                    if (draftLines.isEmpty()) "Done" else "Apply (${formatCurrency(totalPreview, currencySymbol)})",
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BulkPdfExportDialog(
    allParties: List<CustomerParty>,
    allTransactions: List<KhataTransaction>,
    products: List<ProductItem>,
    settings: BusinessSettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedFilter by remember { mutableStateOf(PdfExportFilter.ALL_CUSTOMERS) }
    var isExporting by remember { mutableStateOf(false) }

    val matchingParties = remember(allParties, selectedFilter) {
        CustomerPdfHelper.filterPartiesForExport(allParties, selectedFilter)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                val ok = withContext(Dispatchers.IO) {
                    CustomerPdfHelper.writeBulkFilteredPdfToUri(
                        context = context,
                        uri = uri,
                        filter = selectedFilter,
                        settings = settings,
                        allParties = allParties,
                        allTransactions = allTransactions,
                        allProducts = products
                    )
                }
                isExporting = false
                Toast.makeText(
                    context,
                    if (ok) "PDF Export saved (${selectedFilter.label})" else "Failed to export PDF",
                    Toast.LENGTH_LONG
                ).show()
                if (ok) onDismiss()
            }
        }
    }

    ResponsiveMobileFormDialog(
        title = "Bulk & Filtered PDF Export",
        subtitle = "Supports 200-1000+ pages • Customers, Rs 0, Suppliers, Stocklists & Reports",
        onDismiss = onDismiss,
        confirmText = null,
        onConfirm = null,
        dismissText = "Close"
    ) {
        Text("Select PDF Filter:", fontWeight = FontWeight.Bold, fontSize = 13.sp)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            PdfExportFilter.entries.forEach { filter ->
                FilterChip(
                    selected = selectedFilter == filter,
                    onClick = { selectedFilter = filter },
                    label = { Text(filter.label, fontSize = 11.sp) },
                    modifier = Modifier.testTag("pdf_filter_${filter.name}")
                )
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = adaptiveBrandContainer()
        ) {
            val previewText = when (selectedFilter) {
                PdfExportFilter.STOCKLIST -> "${products.count { !it.isArchived }} active stock items included"
                PdfExportFilter.REPORTS -> "Summary of ${allParties.size} parties, ${allTransactions.size} ledger entries & ${products.size} products"
                else -> "${matchingParties.size} matching parties selected (including any Rs 0 where applicable)"
            }
            Text(
                text = previewText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = adaptiveBrandAccent(),
                modifier = Modifier.padding(12.dp)
            )
        }

        if (isExporting) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Text("Generating streaming PDF...", fontSize = 12.sp)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        savePdfLauncher.launch(CustomerPdfHelper.suggestedBulkPdfFileName(selectedFilter))
                    },
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bulk_pdf_save_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Save PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        scope.launch {
                            isExporting = true
                            val ok = withContext(Dispatchers.IO) {
                                CustomerPdfHelper.shareBulkFilteredPdf(
                                    context = context,
                                    filter = selectedFilter,
                                    settings = settings,
                                    allParties = allParties,
                                    allTransactions = allTransactions,
                                    allProducts = products
                                )
                            }
                            isExporting = false
                            if (!ok) Toast.makeText(context, "Unable to share PDF", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("bulk_pdf_share_button"),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share PDF", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = Color.White)
                }
            }
        }
    }
}

@Composable
fun CollectionListDialog(
    customers: List<CustomerParty>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSelectCustomer: (CustomerParty) -> Unit,
    onSendReminder: (CustomerParty) -> Unit
) {
    val dueCustomers = remember(customers) {
        customers.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0.0 }
            .sortedByDescending { it.currentBalance }
    }
    val totalDue = remember(dueCustomers) { dueCustomers.sumOf { it.currentBalance } }

    ResponsiveMobileFormDialog(
        title = "Collection Queue (${dueCustomers.size})",
        subtitle = "Total Receivable: ${formatCurrency(totalDue, currencySymbol)}",
        onDismiss = onDismiss,
        confirmText = null,
        onConfirm = null,
        dismissText = "Close"
    ) {
        if (dueCustomers.isEmpty()) {
            Text(
                text = "All customer accounts are settled! (Rs 0 remaining)",
                style = MaterialTheme.typography.bodyMedium,
                color = adaptiveSecondaryText()
            )
        } else {
            dueCustomers.take(25).forEach { party ->
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            onSelectCustomer(party)
                        },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(party.name, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text(
                                text = formatCurrency(party.currentBalance, currencySymbol),
                                fontWeight = FontWeight.ExtraBold,
                                color = CrimsonLoss,
                                fontSize = 13.sp
                            )
                        }
                        Button(
                            onClick = { onSendReminder(party) },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.defaultMinSize(minHeight = 40.dp)
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color.White)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remind", fontSize = 11.sp, color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PaymentReminderDialog(
    party: CustomerParty,
    transactions: List<KhataTransaction>,
    partySales: List<SaleInvoice>,
    settings: BusinessSettings,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val pendingSinceTs = remember(party, transactions, partySales) {
        PaymentReminderFormatter.computePendingSinceTimestamp(party, transactions, partySales)
    }
    val formattedSinceDate = remember(pendingSinceTs) {
        PaymentReminderFormatter.formatDateDisplay(pendingSinceTs)
    }
    val formattedBalance = remember(party.currentBalance, settings.currencySymbol) {
        formatCurrency(party.currentBalance.coerceAtLeast(0.0), settings.currencySymbol)
    }
    val isSupplier = party.partyType == CustomerParty.PARTY_TYPE_SUPPLIER

    var selectedTone by remember { mutableStateOf(ReminderTone.ROMAN_URDU_ADAB) }
    var targetPhone by remember(party.id) { mutableStateOf(party.phone) }
    var customMessage by remember(party.id, selectedTone, formattedBalance, formattedSinceDate) {
        mutableStateOf(
            PaymentReminderFormatter.buildPoliteReminderMessage(
                customerName = party.name,
                shopName = settings.shopName,
                formattedBalance = formattedBalance,
                formattedSinceDate = formattedSinceDate,
                tone = selectedTone,
                isSupplier = isSupplier
            )
        )
    }

    ResponsiveMobileFormDialog(
        title = "Polite Payment Reminder",
        subtitle = "${party.name} • Balance: $formattedBalance",
        onDismiss = onDismiss,
        confirmText = null,
        onConfirm = null,
        dismissText = "Close"
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = adaptiveWarningContainer()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Due Since: $formattedSinceDate",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = adaptiveWarningText()
                )
                Text(
                    text = "Sent only when you tap WhatsApp or Device SMS",
                    style = MaterialTheme.typography.labelSmall,
                    color = adaptiveWarningText()
                )
            }
        }

        OutlinedTextField(
            value = targetPhone,
            onValueChange = { targetPhone = it },
            label = { Text("Mobile Number (WhatsApp / SMS)") },
            placeholder = { Text("0300 1234567") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reminder_phone_input")
        )

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ReminderTone.entries) { tone ->
                FilterChip(
                    selected = selectedTone == tone,
                    onClick = { selectedTone = tone },
                    label = { Text(tone.shortLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("reminder_tone_${tone.name}")
                )
            }
        }

        OutlinedTextField(
            value = customMessage,
            onValueChange = { customMessage = it },
            label = { Text("Message (Editable)") },
            minLines = 5,
            maxLines = 9,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("reminder_message_input")
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { openWhatsAppMessage(context, targetPhone, customMessage) },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A), contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("send_reminder_whatsapp_button")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("WhatsApp", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Button(
                onClick = {
                    val plainText = PaymentReminderFormatter.toPlainSmsText(customMessage)
                    openSmsMessage(context, targetPhone, plainText)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("send_reminder_sms_button")
            ) {
                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Device SMS", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(PaymentReminderFormatter.toPlainSmsText(customMessage)))
                    Toast.makeText(context, "Copied!", Toast.LENGTH_SHORT).show()
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("copy_reminder_button")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Copy", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
