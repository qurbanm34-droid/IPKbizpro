package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.ai.AiImportedLedgerEntry
import com.example.data.ai.AiImportedPartyLedger
import com.example.data.ai.AiReceiptExtraction
import com.example.data.ai.AiUiState
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.ui.PdfImportUiState
import com.example.ui.VyaparTab
import com.example.ui.VyaparViewModel
import com.example.util.PdfLedgerImportHelper
import com.example.ui.components.CalculatorAmountField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.components.openDialer
import com.example.ui.components.openSmsMessage
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessText
import com.example.util.CustomerPdfHelper
import com.example.util.ExpressionCalculator
import com.example.util.PaymentReminderFormatter
import com.example.util.ReceiptPhotoAttachmentField
import com.example.util.ReceiptPhotoThumbnailBadge
import com.example.util.ReceiptPhotoViewerDialog
import com.example.util.ReminderTone
import com.example.util.ReportPrintHelper
import com.example.util.VoiceNoteRecorderHelper

private enum class PartyBalanceFilter(val label: String) {
    ALL("All (incl. Rs 0)"),
    YOU_WILL_GET("You'll Get"),
    YOU_WILL_GIVE("You'll Give"),
    ZERO_ONLY("Rs 0 Only")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KhataScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val selectedPartyTypeIndex by viewModel.khataSelectedPartyTypeIndex.collectAsStateWithLifecycle()
    // Tabs: 0 = Customers, 1 = Suppliers, 2 = Banks, 3 = All
    var partyTabIndex by remember(selectedPartyTypeIndex) { mutableIntStateOf(selectedPartyTypeIndex.coerceIn(0, 1)) }
    val defaultAddType = if (partyTabIndex == 1) CustomerParty.PARTY_TYPE_SUPPLIER else CustomerParty.PARTY_TYPE_CUSTOMER

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val allParties by viewModel.allParties.collectAsStateWithLifecycle()
    val allKhataTxs by viewModel.allKhataTransactions.collectAsStateWithLifecycle()
    val cashBankAccounts by viewModel.allCashBankAccounts.collectAsStateWithLifecycle()
    val selectedParty by viewModel.selectedPartyForDetail.collectAsStateWithLifecycle()
    val transactions by viewModel.partyTransactions.collectAsStateWithLifecycle()
    val products by viewModel.products.collectAsStateWithLifecycle()
    val allSales by viewModel.allSales.collectAsStateWithLifecycle()
    val allSaleItems by viewModel.allSaleItems.collectAsStateWithLifecycle()
    val aiReceiptState by viewModel.aiReceiptScanState.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val pdfImportState by viewModel.pdfImportState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var hideBalance by remember { mutableStateOf(false) }
    var showFilterStrip by remember { mutableStateOf(false) }
    var balanceFilter by remember { mutableStateOf(PartyBalanceFilter.ALL) }

    var showAddPartyDialog by remember { mutableStateOf(false) }
    var showBulkPdfDialog by remember { mutableStateOf(false) }
    var showCollectionDialog by remember { mutableStateOf(false) }
    var partyToEdit by remember { mutableStateOf<CustomerParty?>(null) }
    var partyToDeleteConfirm by remember { mutableStateOf<CustomerParty?>(null) }
    var reminderPartyTarget by remember { mutableStateOf<CustomerParty?>(null) }
    var partySelectionMode by remember { mutableStateOf(false) }
    var selectedPartyIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchPartyDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(allParties) {
        val validIds = allParties.map { it.id }.toSet()
        selectedPartyIds = selectedPartyIds.intersect(validIds)
        if (allParties.isEmpty()) partySelectionMode = false
    }

    val context = LocalContext.current
    val importPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPartyLedgerFromPdfUri(uri)
        }
    }

    if (selectedParty != null) {
        BackHandler {
            viewModel.selectPartyForDetail(null)
        }
        val party = selectedParty!!
        val partySales = remember(allSales, party.id) {
            allSales.filter { it.customerId == party.id }.sortedByDescending { it.timestamp }
        }
        val partySaleIds = remember(partySales) { partySales.map { it.id }.toSet() }
        val partySaleItems = remember(allSaleItems, partySaleIds) {
            allSaleItems.filter { it.saleId in partySaleIds }
        }

        PartyDetailStatementView(
            party = party,
            transactions = transactions,
            partySales = partySales,
            partySaleItems = partySaleItems,
            products = products,
            settings = settings,
            viewerDeviceAuth = deviceAuth,
            aiReceiptScanState = aiReceiptState,
            onAiReadReceipt = if (erpConfig.aiPdfPhotoEntryEnabled) {
                { path, onExtracted -> viewModel.scanReceiptWithAi(path, onExtracted) }
            } else null,
            onResetAiReceipt = { viewModel.resetAiReceiptState() },
            onBack = { viewModel.selectPartyForDetail(null) },
            onEditParty = { partyToEdit = party },
            onOpenReminder = { reminderPartyTarget = party },
            onSetDueDateReminder = { dueDateMs ->
                viewModel.addDiaryEntry(
                    title = "Payment Due: ${party.name}",
                    content = "Expected collection of ${formatCurrency(party.currentBalance, settings.currencySymbol)} from ${party.name}",
                    category = DiaryEntry.CATEGORY_REMINDER,
                    amount = party.currentBalance.coerceAtLeast(0.0),
                    party = party,
                    entryTimestamp = System.currentTimeMillis(),
                    isReminderEnabled = true,
                    reminderTimestamp = dueDateMs
                )
                Toast.makeText(context, "Collection reminder scheduled", Toast.LENGTH_SHORT).show()
            },
            onDeleteParty = {
                viewModel.deleteParty(party)
                Toast.makeText(context, "Party moved to Recycle Bin", Toast.LENGTH_SHORT).show()
            },
            onRecordEntry = { isCredit, amount, note, timestamp, attachmentUri, voiceNoteUri ->
                viewModel.recordKhataEntry(
                    partyId = party.id,
                    isCreditGiven = isCredit,
                    amount = amount,
                    note = note,
                    timestamp = timestamp,
                    attachmentUri = attachmentUri,
                    voiceNoteUri = voiceNoteUri
                )
            },
            onRecordCreditBill = { itemName, prod, qty, rate, paidNow, note, timestamp, attachmentUri ->
                viewModel.createKhataCreditBill(
                    party = party,
                    itemName = itemName,
                    product = prod,
                    quantity = qty,
                    unitRate = rate,
                    paidNow = paidNow,
                    note = note,
                    timestamp = timestamp,
                    attachmentUri = attachmentUri
                )
            },
            onRecordCreditBillMulti = { lines, paidNow, note, timestamp, attachmentUri ->
                viewModel.createKhataCreditBillMulti(
                    party = party,
                    lines = lines,
                    paidNow = paidNow,
                    note = note,
                    timestamp = timestamp,
                    attachmentUri = attachmentUri
                )
            },
            onUpdateTransaction = { tx, isCredit, amount, note, timestamp, attachmentUri, voiceNoteUri ->
                viewModel.updateKhataTransaction(
                    tx = tx,
                    isCreditGiven = isCredit,
                    amount = amount,
                    note = note,
                    timestamp = timestamp,
                    attachmentUri = attachmentUri,
                    voiceNoteUri = voiceNoteUri
                )
            },
            onDeleteTransaction = { tx ->
                viewModel.deleteKhataTransaction(tx)
            },
            onDeleteTransactionsBatch = { txs ->
                viewModel.deleteKhataTransactionsBatch(txs)
            }
        )
    } else {
        val cleanQuery = searchQuery.trim()
        val txsByParty = remember(allKhataTxs) {
            allKhataTxs.filter { !it.isDeleted }.groupBy { it.partyId }
        }
        val baseScopeParties = remember(allParties, partyTabIndex) {
            when (partyTabIndex) {
                0 -> allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER }
                1 -> allParties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER }
                else -> allParties
            }
        }
        val filteredParties = remember(baseScopeParties, cleanQuery, balanceFilter, txsByParty) {
            baseScopeParties.filter { party ->
                val balanceOk = when (balanceFilter) {
                    PartyBalanceFilter.ALL -> true
                    PartyBalanceFilter.YOU_WILL_GET -> {
                        if (party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) party.currentBalance > 0.0
                        else party.currentBalance < 0.0
                    }
                    PartyBalanceFilter.YOU_WILL_GIVE -> {
                        if (party.partyType == CustomerParty.PARTY_TYPE_SUPPLIER) party.currentBalance > 0.0
                        else party.currentBalance < 0.0
                    }
                    PartyBalanceFilter.ZERO_ONLY -> kotlin.math.abs(party.currentBalance) < 0.01
                }
                if (!balanceOk) return@filter false
                if (cleanQuery.isEmpty()) return@filter true

                val directMatch = party.name.contains(cleanQuery, ignoreCase = true) ||
                    party.phone.contains(cleanQuery, ignoreCase = true) ||
                    party.address.contains(cleanQuery, ignoreCase = true) ||
                    ExpressionCalculator.formatCompact(party.currentBalance).contains(cleanQuery, ignoreCase = true)
                if (directMatch) true
                else txsByParty[party.id].orEmpty().any { tx ->
                    tx.note.contains(cleanQuery, ignoreCase = true) ||
                        ExpressionCalculator.formatCompact(tx.amount).contains(cleanQuery, ignoreCase = true)
                }
            }
        }

        val totalYouWillGet = remember(baseScopeParties) {
            baseScopeParties.sumOf { p ->
                when {
                    p.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && p.currentBalance > 0.0 -> p.currentBalance
                    p.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && p.currentBalance < 0.0 -> -p.currentBalance
                    else -> 0.0
                }
            }
        }
        val totalYouWillGive = remember(baseScopeParties) {
            baseScopeParties.sumOf { p ->
                when {
                    p.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && p.currentBalance > 0.0 -> p.currentBalance
                    p.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && p.currentBalance < 0.0 -> -p.currentBalance
                    else -> 0.0
                }
            }
        }

        val selectedParties = remember(filteredParties, selectedPartyIds) {
            filteredParties.filter { it.id in selectedPartyIds }
        }
        val metrics = LocalAppDisplayMetrics.current
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            floatingActionButton = {
                if (partyTabIndex != 2 && !partySelectionMode) {
                    ExtendedFloatingActionButton(
                        onClick = { showAddPartyDialog = true },
                        containerColor = NavyPrimary,
                        contentColor = Color.White,
                        modifier = Modifier.testTag("add_party_fab")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = "Add Party")
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (partyTabIndex == 1) "+ ADD SUPPLIER" else "+ ADD CUSTOMER",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            },
            bottomBar = {
                if (partyTabIndex != 2 && partySelectionMode && selectedParties.isNotEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shadowElevation = 8.dp,
                        tonalElevation = 4.dp,
                        color = MaterialTheme.colorScheme.surface
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = {
                                    selectedPartyIds = emptySet()
                                    partySelectionMode = false
                                },
                                modifier = Modifier.defaultMinSize(minHeight = 44.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp)
                            }
                            Button(
                                onClick = { showBatchPartyDeleteConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("khata_batch_delete_parties_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Delete Marked (${selectedParties.size})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("khata_screen")
            ) {
                // Compact Raised Top Header: Khata Book + Hide + Mark + Import PDF + COLLECTION
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 1.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Khata Book",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        if (partyTabIndex != 2) {
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (hideBalance) adaptiveBrandContainer() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable { hideBalance = !hideBalance }
                                    .testTag("hide_balance_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (hideBalance) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                                        contentDescription = if (hideBalance) "Show Balance" else "Hide Balance",
                                        modifier = Modifier.size(13.dp),
                                        tint = adaptiveBrandAccent()
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = if (hideBalance) "Show" else "Hide",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(7.dp),
                                color = if (partySelectionMode) adaptiveBrandContainer() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        partySelectionMode = !partySelectionMode
                                        if (!partySelectionMode) selectedPartyIds = emptySet()
                                    }
                                    .testTag("khata_party_mark_toggle")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (partySelectionMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                        contentDescription = "Mark Customers",
                                        modifier = Modifier.size(13.dp),
                                        tint = adaptiveBrandAccent()
                                    )
                                    Spacer(modifier = Modifier.width(2.dp))
                                    Text(
                                        text = if (partySelectionMode) "Mark(${selectedParties.size})" else "Mark",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                }
                            }
                            if (erpConfig.aiPdfPhotoEntryEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = adaptiveBrandContainer(),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .clickable { importPdfLauncher.launch(arrayOf("application/pdf")) }
                                        .testTag("khata_import_pdf_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.UploadFile,
                                            contentDescription = "Import Party from PDF",
                                            modifier = Modifier.size(13.dp),
                                            tint = adaptiveBrandAccent()
                                        )
                                        Spacer(modifier = Modifier.width(2.dp))
                                        Text(
                                            text = "PDF Import",
                                            fontSize = 9.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveBrandAccent()
                                        )
                                    }
                                }
                            }
                        }
                        Button(
                            onClick = { showCollectionDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                            contentPadding = PaddingValues(horizontal = 7.dp, vertical = 1.dp),
                            shape = RoundedCornerShape(7.dp),
                            modifier = Modifier.height(27.dp).testTag("collection_button")
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(12.dp))
                            Spacer(modifier = Modifier.width(3.dp))
                            Text("COLLECTION", fontWeight = FontWeight.ExtraBold, fontSize = 9.5.sp)
                        }
                    }
                }

                TabRow(selectedTabIndex = partyTabIndex) {
                    Tab(
                        selected = partyTabIndex == 0,
                        onClick = {
                            partyTabIndex = 0
                            viewModel.setKhataPartyTypeIndex(0)
                        },
                        modifier = Modifier.height(32.dp),
                        text = { Text("Customers", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = partyTabIndex == 1,
                        onClick = {
                            partyTabIndex = 1
                            viewModel.setKhataPartyTypeIndex(1)
                        },
                        modifier = Modifier.height(32.dp),
                        text = { Text("Suppliers", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = partyTabIndex == 2,
                        onClick = { partyTabIndex = 2 },
                        modifier = Modifier.height(32.dp),
                        text = { Text("Banks", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1) }
                    )
                    Tab(
                        selected = partyTabIndex == 3,
                        onClick = { partyTabIndex = 3 },
                        modifier = Modifier.height(32.dp),
                        text = { Text("All", fontWeight = FontWeight.Bold, fontSize = 11.sp, maxLines = 1) }
                    )
                }

                if (partyTabIndex == 2) {
                    BanksSummaryPane(
                        accounts = cashBankAccounts,
                        currencySymbol = settings.currencySymbol,
                        onOpenCashBankModule = { viewModel.switchTab(VyaparTab.CASH_BANK) }
                    )
                } else {
                    if (partySelectionMode && filteredParties.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 1.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val visibleIds = filteredParties.map { it.id }.toSet()
                            val allSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedPartyIds }
                            Text(
                                text = "${selectedParties.size} selected",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = adaptiveBrandAccent()
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (allSelected) "Deselect All" else "Select All (${filteredParties.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent(),
                                    modifier = Modifier
                                        .clickable {
                                            selectedPartyIds = if (allSelected) selectedPartyIds - visibleIds else selectedPartyIds + visibleIds
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("khata_select_all_parties")
                                )
                                if (selectedPartyIds.isNotEmpty()) {
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CrimsonLoss,
                                        modifier = Modifier
                                            .clickable { selectedPartyIds = emptySet() }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Compact Search Bar Row with Live Count, Filter Icon, and Bulk PDF Icon
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val countLabel = when (partyTabIndex) {
                            1 -> "${filteredParties.size} Suppliers"
                            3 -> "${filteredParties.size} Parties"
                            else -> "${filteredParties.size} Customers"
                        }
                        VyaparSearchBar(
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            placeholder = countLabel,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = if (showFilterStrip || balanceFilter != PartyBalanceFilter.ALL) adaptiveBrandContainer()
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            IconButton(
                                onClick = { showFilterStrip = !showFilterStrip },
                                modifier = Modifier.size(40.dp).testTag("khata_filter_icon")
                            ) {
                                Icon(
                                    Icons.Default.FilterList,
                                    contentDescription = "Filter Parties",
                                    modifier = Modifier.size(18.dp),
                                    tint = if (balanceFilter != PartyBalanceFilter.ALL) adaptiveBrandAccent() else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(9.dp),
                            color = adaptiveBrandContainer()
                        ) {
                            IconButton(
                                onClick = { showBulkPdfDialog = true },
                                modifier = Modifier.size(40.dp).testTag("khata_bulk_pdf_icon")
                            ) {
                                Icon(
                                    Icons.Default.PictureAsPdf,
                                    contentDescription = "Bulk & Filtered PDF Export",
                                    modifier = Modifier.size(18.dp),
                                    tint = adaptiveBrandAccent()
                                )
                            }
                        }
                    }

                    if (showFilterStrip) {
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            PartyBalanceFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = balanceFilter == f,
                                    onClick = { balanceFilter = f },
                                    label = { Text(f.label, fontSize = 10.5.sp) }
                                )
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 4.dp, bottom = 84.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Compact single-row Net Summary + Give/Get inside LazyColumn so customer list maximizes vertical screen space
                        item(key = "net_summary_strip") {
                            val netSummary = totalYouWillGet - totalYouWillGive
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 1.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    modifier = Modifier.weight(0.95f),
                                    shape = RoundedCornerShape(7.dp),
                                    color = adaptiveBrandContainer(),
                                    border = BorderStroke(0.6.dp, adaptiveBrandAccent().copy(alpha = 0.25f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        Text("Net", fontSize = 9.sp, color = adaptiveSecondaryText(), fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            text = if (hideBalance) "••••" else formatCurrency(netSummary, settings.currencySymbol),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (netSummary >= 0) adaptiveDangerText() else adaptiveSuccessText(),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(7.dp),
                                    color = EmeraldProfit.copy(alpha = 0.1f),
                                    border = BorderStroke(0.6.dp, EmeraldProfit.copy(alpha = 0.25f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        Text("You'll give", fontSize = 9.sp, color = adaptiveSuccessText(), fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            text = if (hideBalance) "••••" else formatCurrency(totalYouWillGive, settings.currencySymbol),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = adaptiveSuccessText(),
                                            maxLines = 1
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(7.dp),
                                    color = CrimsonLoss.copy(alpha = 0.1f),
                                    border = BorderStroke(0.6.dp, CrimsonLoss.copy(alpha = 0.25f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                        horizontalAlignment = Alignment.Start
                                    ) {
                                        Text("You'll get", fontSize = 9.sp, color = adaptiveDangerText(), fontWeight = FontWeight.SemiBold, maxLines = 1)
                                        Text(
                                            text = if (hideBalance) "••••" else formatCurrency(totalYouWillGet, settings.currencySymbol),
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = adaptiveDangerText(),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (filteredParties.isEmpty()) {
                            item {
                                EmptyStateView(
                                    icon = Icons.Default.MenuBook,
                                    title = "No matching entries",
                                    description = "Tap + ADD CUSTOMER below to add from contacts or create a new ledger."
                                )
                            }
                        } else {
                            items(filteredParties, key = { it.id }) { party ->
                                val isSelected = party.id in selectedPartyIds
                                PartyCardItem(
                                    party = party,
                                    currencySymbol = settings.currencySymbol,
                                    hideBalance = hideBalance,
                                    viewerDeviceAuth = deviceAuth,
                                    selectionMode = partySelectionMode,
                                    isSelected = isSelected,
                                    onToggleSelect = {
                                        selectedPartyIds = if (isSelected) selectedPartyIds - party.id else selectedPartyIds + party.id
                                    },
                                    onClick = {
                                        if (partySelectionMode) {
                                            selectedPartyIds = if (isSelected) selectedPartyIds - party.id else selectedPartyIds + party.id
                                        } else {
                                            viewModel.selectPartyForDetail(party)
                                        }
                                    },
                                    onEdit = { partyToEdit = party },
                                    onDelete = { partyToDeleteConfirm = party },
                                    onSendReminder = if (party.currentBalance > 0.0) {
                                        { reminderPartyTarget = party }
                                    } else null
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddPartyDialog) {
        AddPartyDialog(
            partyType = defaultAddType,
            existingParties = allParties,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showAddPartyDialog = false },
            onSelectExistingParty = { existing ->
                showAddPartyDialog = false
                viewModel.selectPartyForDetail(existing)
            },
            onSave = { newParty ->
                viewModel.addParty(newParty)
                showAddPartyDialog = false
                Toast.makeText(context, "${newParty.name} added", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (showBulkPdfDialog) {
        BulkPdfExportDialog(
            allParties = allParties,
            allTransactions = allKhataTxs,
            products = products,
            settings = settings,
            onDismiss = { showBulkPdfDialog = false }
        )
    }

    if (showCollectionDialog) {
        CollectionListDialog(
            customers = allParties,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showCollectionDialog = false },
            onSelectCustomer = { viewModel.selectPartyForDetail(it) },
            onSendReminder = { reminderPartyTarget = it }
        )
    }

    if (partyToEdit != null) {
        EditPartyDialog(
            party = partyToEdit!!,
            onDismiss = { partyToEdit = null },
            onSave = { updatedParty ->
                viewModel.updateParty(updatedParty)
                partyToEdit = null
                Toast.makeText(context, "${updatedParty.name} updated", Toast.LENGTH_SHORT).show()
            }
        )
    }

    if (partyToDeleteConfirm != null) {
        val target = partyToDeleteConfirm!!
        AlertDialog(
            onDismissRequest = { partyToDeleteConfirm = null },
            title = { Text("Delete Party") },
            text = { Text("Move '${target.name}' to Recycle Bin? Main Admin can recover it later.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteParty(target)
                        partyToDeleteConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { partyToDeleteConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showBatchPartyDeleteConfirm && selectedPartyIds.isNotEmpty()) {
        val batchParties = allParties.filter { it.id in selectedPartyIds }
        AlertDialog(
            onDismissRequest = { showBatchPartyDeleteConfirm = false },
            title = { Text("Delete Selected Parties") },
            text = { Text("Move ${batchParties.size} marked customers/suppliers to Recycle Bin? Main Admin can recover them later.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deletePartiesBatch(batchParties)
                        selectedPartyIds = emptySet()
                        partySelectionMode = false
                        showBatchPartyDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) { Text("Delete (${batchParties.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchPartyDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (reminderPartyTarget != null) {
        val target = reminderPartyTarget!!
        val targetTxs = remember(allKhataTxs, target.id) {
            allKhataTxs.filter { it.partyId == target.id && !it.isDeleted }
        }
        val targetSales = remember(allSales, target.id) {
            allSales.filter { it.customerId == target.id && !it.isDeleted }
        }
        PaymentReminderDialog(
            party = target,
            transactions = targetTxs,
            partySales = targetSales,
            settings = settings,
            onDismiss = { reminderPartyTarget = null }
        )
    }

    when (val pdfSt = pdfImportState) {
        is PdfImportUiState.Reading -> {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("PDF کھاتہ پڑھا جا رہا ہے...", fontWeight = FontWeight.Bold) },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Text(pdfSt.statusText, style = MaterialTheme.typography.bodyMedium)
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.clearPdfImportState() }) { Text("Cancel") }
                }
            )
        }
        is PdfImportUiState.Error -> {
            AlertDialog(
                onDismissRequest = { viewModel.clearPdfImportState() },
                title = { Text("PDF Import Failed", fontWeight = FontWeight.Bold, color = CrimsonLoss) },
                text = { Text(pdfSt.message, style = MaterialTheme.typography.bodyMedium) },
                confirmButton = {
                    TextButton(onClick = { viewModel.clearPdfImportState() }) { Text("OK") }
                }
            )
        }
        is PdfImportUiState.PreviewReady -> {
            PdfPartyLedgerPreviewDialog(
                initialDraft = pdfSt.ledger,
                currencySymbol = settings.currencySymbol,
                onDismiss = { viewModel.clearPdfImportState() },
                onSaveDraft = { editedDraft -> viewModel.confirmSavePdfImportedParty(editedDraft) }
            )
        }
        PdfImportUiState.Idle -> Unit
    }
}

@Composable
private fun BanksSummaryPane(
    accounts: List<CashBankAccount>,
    currencySymbol: String,
    onOpenCashBankModule: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("khata_banks_pane"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cash & Bank Accounts", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Total: ${formatCurrency(accounts.sumOf { it.currentBalance }, currencySymbol)}",
                            color = EmeraldProfit,
                            fontWeight = FontWeight.ExtraBold,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Button(
                        onClick = onOpenCashBankModule,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                    ) {
                        Text("Manage Banks", fontSize = 12.sp)
                    }
                }
            }
        }
        items(accounts, key = { it.id }) { acc ->
            OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.AccountBalance, contentDescription = null, tint = adaptiveBrandAccent())
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(acc.accountName, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            Text(acc.bankName.ifBlank { acc.accountType }, fontSize = 11.sp, color = adaptiveSecondaryText())
                        }
                    }
                    Text(
                        text = formatCurrency(acc.currentBalance, currencySymbol),
                        fontWeight = FontWeight.ExtraBold,
                        color = EmeraldProfit
                    )
                }
            }
        }
    }
}

@Composable
fun PartyCardItem(
    party: CustomerParty,
    currencySymbol: String,
    hideBalance: Boolean = false,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    selectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onClick: () -> Unit,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onSendReminder: (() -> Unit)? = null
) {
    val isZero = kotlin.math.abs(party.currentBalance) < 0.01
    val isYouWillGet = if (party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) {
        party.currentBalance > 0.0
    } else {
        party.currentBalance < 0.0
    }
    val statusText = when {
        isZero -> "Rs 0"
        isYouWillGet -> "You'll Get"
        else -> "You'll Give"
    }
    val amountColor = when {
        isZero -> adaptiveSecondaryText()
        isYouWillGet -> CrimsonLoss
        else -> EmeraldProfit
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .testTag("party_item_${party.id}"),
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (isSelected) BorderStroke(1.5.dp, adaptiveBrandAccent()) else null,
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            // Row 1: Full customer/supplier name never clipped with ellipsis; compact Rs. balance on right
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    if (selectionMode) {
                        Checkbox(
                            checked = isSelected,
                            onCheckedChange = { onToggleSelect() },
                            modifier = Modifier
                                .size(22.dp)
                                .padding(end = 4.dp)
                                .testTag("select_party_${party.id}")
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(adaptiveBrandContainer()),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = party.name.take(1).uppercase(),
                            fontWeight = FontWeight.Bold,
                            color = adaptiveBrandAccent(),
                            fontSize = 11.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = party.name,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 16.sp,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (hideBalance) "••••" else formatCurrency(kotlin.math.abs(party.currentBalance), currencySymbol),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = amountColor,
                        maxLines = 1
                    )
                    Text(
                        text = statusText,
                        fontSize = 8.5.sp,
                        color = amountColor,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }

            // Row 2: Compact date/phone + smaller Reminder / Edit / Delete symbols
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (party.lastTransactionDate > 0L) formatDateTime(party.lastTransactionDate) else party.phone.ifBlank { "No recent activity" },
                    fontSize = 10.sp,
                    color = adaptiveSecondaryText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(start = 32.dp)
                )
                if (!selectionMode) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (onSendReminder != null) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onSendReminder() }
                                    .testTag("remind_party_${party.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Sms, contentDescription = "Send Payment Reminder", tint = EmeraldProfit, modifier = Modifier.size(13.dp))
                            }
                        }
                        if (onEdit != null) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onEdit() }
                                    .testTag("edit_party_${party.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit Party", tint = adaptiveBrandAccent(), modifier = Modifier.size(13.dp))
                            }
                        }
                        if (onDelete != null) {
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onDelete() }
                                    .testTag("delete_party_${party.id}"),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete Party", tint = CrimsonLoss, modifier = Modifier.size(13.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartyDetailStatementView(
    party: CustomerParty,
    transactions: List<KhataTransaction>,
    partySales: List<SaleInvoice>,
    partySaleItems: List<SaleInvoiceItem>,
    products: List<ProductItem>,
    settings: BusinessSettings,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    aiReceiptScanState: AiUiState = AiUiState.Idle,
    onAiReadReceipt: ((String, (AiReceiptExtraction) -> Unit) -> Unit)? = null,
    onResetAiReceipt: () -> Unit = {},
    onBack: () -> Unit,
    onEditParty: () -> Unit,
    onOpenReminder: () -> Unit = {},
    onSetDueDateReminder: (Long) -> Unit = {},
    onDeleteParty: () -> Unit,
    onRecordEntry: (isCredit: Boolean, amount: Double, note: String, timestamp: Long, attachmentUri: String, voiceNoteUri: String) -> Unit,
    onRecordCreditBill: (itemName: String, product: ProductItem?, qty: Int, rate: Double, paidNow: Double, note: String, timestamp: Long, attachmentUri: String) -> Unit,
    onRecordCreditBillMulti: ((lines: List<com.example.ui.KhataCreditBillLineInput>, paidNow: Double, note: String, timestamp: Long, attachmentUri: String) -> Unit)? = null,
    onUpdateTransaction: (tx: KhataTransaction, isCredit: Boolean, amount: Double, note: String, timestamp: Long, attachmentUri: String, voiceNoteUri: String) -> Unit,
    onDeleteTransaction: (KhataTransaction) -> Unit,
    onDeleteTransactionsBatch: (List<KhataTransaction>) -> Unit = {}
) {
    val context = LocalContext.current
    val currencySymbol = settings.currencySymbol

    var showRecordDialog by remember { mutableStateOf<Boolean?>(null) }
    var editingTransaction by remember { mutableStateOf<KhataTransaction?>(null) }
    var txToDeleteConfirm by remember { mutableStateOf<KhataTransaction?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSetDateDialog by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var viewingPhotoPair by remember { mutableStateOf<Pair<String, String>?>(null) }
    var playingVoiceTxId by remember { mutableStateOf<Long?>(null) }
    var ledgerSearchQuery by remember { mutableStateOf("") }
    var statementTab by remember { mutableIntStateOf(0) }
    var entrySelectionMode by remember { mutableStateOf(false) }
    var selectedTxIds by remember { mutableStateOf(setOf<Long>()) }
    var showBatchTxDeleteConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(transactions) {
        val validIds = transactions.map { it.id }.toSet()
        selectedTxIds = selectedTxIds.intersect(validIds)
        if (transactions.isEmpty()) entrySelectionMode = false
    }

    DisposableEffect(Unit) {
        onDispose { VoiceNoteRecorderHelper.stopPlayback() }
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            val ok = CustomerPdfHelper.writeCustomerPdfToUri(
                context = context,
                uri = uri,
                settings = settings,
                party = party,
                partySales = partySales,
                saleItemsBySaleId = partySaleItems.groupBy { it.saleId },
                transactions = transactions
            )
            Toast.makeText(
                context,
                if (ok) "Customer PDF Saved" else "Failed to save PDF",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val filteredTransactions = remember(transactions, ledgerSearchQuery) {
        val q = ledgerSearchQuery.trim()
        if (q.isEmpty()) transactions
        else transactions.filter { tx ->
            tx.note.contains(q, ignoreCase = true) ||
                ExpressionCalculator.formatCompact(tx.amount).contains(q, ignoreCase = true) ||
                formatDateTime(tx.timestamp).contains(q, ignoreCase = true)
        }
    }

    val selectedTransactions = remember(filteredTransactions, selectedTxIds) {
        filteredTransactions.filter { it.id in selectedTxIds }
    }

    Scaffold(
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                if (statementTab == 0 && entrySelectionMode && selectedTransactions.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedTxIds = emptySet()
                                entrySelectionMode = false
                            },
                            modifier = Modifier.defaultMinSize(minHeight = 46.dp)
                        ) { Text("Cancel", fontSize = 12.sp) }
                        Button(
                            onClick = { showBatchTxDeleteConfirm = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp)
                                .testTag("ledger_batch_delete_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Marked (${selectedTransactions.size})", fontWeight = FontWeight.ExtraBold, fontSize = 12.sp, color = Color.White)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Button(
                            onClick = { showRecordDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("gave_credit_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("YOU GAVE $currencySymbol", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
                        }
                        Button(
                            onClick = { showRecordDialog = false },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("received_payment_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("YOU GOT $currencySymbol", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("party_statement_view")
        ) {
            // Compact Header: Back, Name, Call Button, Overflow Menu
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    IconButton(onClick = onBack, modifier = Modifier.size(38.dp).testTag("back_to_parties_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(20.dp))
                    }
                    Spacer(modifier = Modifier.width(2.dp))
                    Column {
                        Text(party.name, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(party.phone.ifEmpty { "No phone" }, fontSize = 11.sp, color = adaptiveSecondaryText())
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (party.phone.isNotEmpty()) {
                        IconButton(onClick = { openDialer(context, party.phone) }, modifier = Modifier.size(38.dp).testTag("ledger_call_button")) {
                            Icon(Icons.Default.Call, contentDescription = "Call", tint = adaptiveBrandAccent(), modifier = Modifier.size(18.dp))
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }, modifier = Modifier.size(38.dp).testTag("ledger_overflow_menu")) {
                            Icon(Icons.Default.MoreVert, contentDescription = "More Options", modifier = Modifier.size(19.dp))
                        }
                        DropdownMenu(expanded = showOverflowMenu, onDismissRequest = { showOverflowMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Edit Customer") },
                                onClick = { showOverflowMenu = false; onEditParty() }
                            )
                            DropdownMenuItem(
                                text = { Text("Save PDF") },
                                onClick = {
                                    showOverflowMenu = false
                                    savePdfLauncher.launch(CustomerPdfHelper.suggestedPdfFileName(party))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Share PDF") },
                                onClick = {
                                    showOverflowMenu = false
                                    CustomerPdfHelper.shareCustomerPdf(
                                        context, settings, party, partySales,
                                        partySaleItems.groupBy { it.saleId }, transactions
                                    )
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Print Statement") },
                                onClick = {
                                    showOverflowMenu = false
                                    val html = ReportPrintHelper.buildCustomerStatementHtml(
                                        settings, party, partySales,
                                        partySaleItems.groupBy { it.saleId }, transactions
                                    )
                                    ReportPrintHelper.printHtml(context, "Khata_${party.name}", html)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Delete Customer", color = CrimsonLoss) },
                                onClick = { showOverflowMenu = false; showDeleteConfirm = true }
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            val isGet = if (party.partyType == CustomerParty.PARTY_TYPE_CUSTOMER) party.currentBalance > 0.0 else party.currentBalance < 0.0
            val absBal = kotlin.math.abs(party.currentBalance)

            // Compact Balance Card + 4 Action Buttons (Report, Set Date, Reminder, SMS)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)),
                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = when {
                                absBal < 0.01 -> "Settled Balance"
                                isGet -> "You will get"
                                else -> "You will give"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = formatCurrency(absBal, currencySymbol),
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (absBal < 0.01) adaptiveSecondaryText() else if (isGet) CrimsonLoss else EmeraldProfit
                        )
                    }

                    HorizontalDivider()

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        LedgerActionButton(
                            icon = Icons.Default.PictureAsPdf,
                            label = "Report",
                            testTag = "download_customer_pdf_button",
                            onClick = {
                                CustomerPdfHelper.shareCustomerPdf(
                                    context, settings, party, partySales,
                                    partySaleItems.groupBy { it.saleId }, transactions
                                )
                            }
                        )
                        LedgerActionButton(
                            icon = Icons.Default.CalendarMonth,
                            label = "Set Date",
                            testTag = "ledger_set_date_button",
                            onClick = { showSetDateDialog = true }
                        )
                        LedgerActionButton(
                            icon = Icons.Default.NotificationsActive,
                            label = "Reminder",
                            testTag = "open_payment_reminder_button",
                            onClick = onOpenReminder
                        )
                        LedgerActionButton(
                            icon = Icons.Default.Sms,
                            label = "SMS",
                            testTag = "ledger_sms_button",
                            onClick = {
                                val msg = PaymentReminderFormatter.buildPoliteReminderMessage(
                                    customerName = party.name,
                                    shopName = settings.shopName,
                                    formattedBalance = formatCurrency(absBal, currencySymbol),
                                    formattedSinceDate = PaymentReminderFormatter.formatDateDisplay(
                                        PaymentReminderFormatter.computePendingSinceTimestamp(party, transactions, partySales)
                                    ),
                                    tone = ReminderTone.ROMAN_URDU_ADAB,
                                    isSupplier = party.partyType == CustomerParty.PARTY_TYPE_SUPPLIER
                                )
                                openSmsMessage(context, party.phone, PaymentReminderFormatter.toPlainSmsText(msg))
                            }
                        )
                    }
                }
            }

            // Search Bar inside Ledger
            Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                VyaparSearchBar(
                    query = ledgerSearchQuery,
                    onQueryChange = { ledgerSearchQuery = it },
                    placeholder = "Search entries by amount, note, or date..."
                )
            }

            TabRow(selectedTabIndex = statementTab) {
                Tab(
                    selected = statementTab == 0,
                    onClick = { statementTab = 0 },
                    text = { Text("Ledger (${filteredTransactions.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                )
                Tab(
                    selected = statementTab == 1,
                    onClick = { statementTab = 1 },
                    text = { Text("Bills (${partySales.size})", fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                )
            }

            if (statementTab == 0) {
                if (filteredTransactions.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.Receipt,
                        title = "No entries yet",
                        description = "Tap YOU GAVE or YOU GOT below to record transactions."
                    )
                } else {
                    // Mark & Select All bar + Tabular Header: Entries | You Gave | You Got
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 3.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = entrySelectionMode,
                            onClick = {
                                entrySelectionMode = !entrySelectionMode
                                if (!entrySelectionMode) selectedTxIds = emptySet()
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (entrySelectionMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                    contentDescription = "Mark Entries",
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = {
                                Text(
                                    text = if (entrySelectionMode) "Marking (${selectedTransactions.size})" else "Mark Entries",
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            modifier = Modifier.testTag("ledger_mark_mode_toggle")
                        )
                        if (entrySelectionMode) {
                            val visIds = filteredTransactions.map { it.id }.toSet()
                            val allSel = visIds.isNotEmpty() && visIds.all { it in selectedTxIds }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = if (allSel) "Deselect All" else "Select All (${filteredTransactions.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent(),
                                    modifier = Modifier
                                        .clickable {
                                            selectedTxIds = if (allSel) selectedTxIds - visIds else selectedTxIds + visIds
                                        }
                                        .padding(horizontal = 4.dp, vertical = 2.dp)
                                        .testTag("ledger_select_all_button")
                                )
                                if (selectedTxIds.isNotEmpty()) {
                                    Text(
                                        text = "Clear",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = CrimsonLoss,
                                        modifier = Modifier
                                            .clickable { selectedTxIds = emptySet() }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text("ENTRIES", modifier = Modifier.weight(1.45f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveSecondaryText())
                        Text("YOU GAVE", modifier = Modifier.weight(0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = CrimsonLoss, textAlign = TextAlign.End)
                        Text("YOU GOT", modifier = Modifier.weight(0.75f), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = EmeraldProfit, textAlign = TextAlign.End)
                    }
                    HorizontalDivider()

                    LazyColumn(
                        modifier = Modifier.fillMaxSize().testTag("ledger_table_list"),
                        contentPadding = PaddingValues(bottom = 16.dp)
                    ) {
                        items(filteredTransactions, key = { it.id }) { tx ->
                            val isGave = tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT
                            val isTxSelected = tx.id in selectedTxIds
                            val actorIsPrimary = tx.createdByDeviceId.startsWith("dev_primary") ||
                                (tx.createdByDeviceId.isBlank() && tx.createdByDeviceName.contains("Admin", ignoreCase = true))
                            val provText = DeleterAuditFormatter.formatProvenanceSummary(
                                userName = tx.createdByUserName,
                                gmail = tx.createdByGmail,
                                deviceModel = tx.createdByDeviceModel,
                                fallbackLabel = tx.collectedByLabel.ifBlank { tx.createdByDeviceName.ifBlank { "Admin" } },
                                isViewerPrimaryAdmin = viewerDeviceAuth.shouldExposeAdminDetails(),
                                actorIsPrimaryAdmin = actorIsPrimary
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(IntrinsicSize.Min)
                                    .then(
                                        if (isTxSelected) Modifier.background(adaptiveBrandContainer().copy(alpha = 0.35f))
                                        else Modifier
                                    )
                                    .clickable {
                                        if (entrySelectionMode) {
                                            selectedTxIds = if (isTxSelected) selectedTxIds - tx.id else selectedTxIds + tx.id
                                        } else {
                                            editingTransaction = tx
                                        }
                                    }
                                    .testTag("khata_tx_${tx.id}")
                            ) {
                                // Column 1: Entries
                                Row(
                                    modifier = Modifier
                                        .weight(1.45f)
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (entrySelectionMode) {
                                        Checkbox(
                                            checked = isTxSelected,
                                            onCheckedChange = {
                                                selectedTxIds = if (isTxSelected) selectedTxIds - tx.id else selectedTxIds + tx.id
                                            },
                                            modifier = Modifier
                                                .size(22.dp)
                                                .padding(end = 6.dp)
                                                .testTag("khata_tx_select_${tx.id}")
                                        )
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = formatDateTime(tx.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = adaptiveSecondaryText()
                                    )
                                    Text(
                                        text = "Bal. ${formatCurrency(tx.balanceAfter, currencySymbol)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                    if (tx.note.isNotBlank()) {
                                        Text(
                                            text = tx.note,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = provText,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        color = adaptiveSecondaryText(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (tx.attachmentUri.isNotBlank()) {
                                            ReceiptPhotoThumbnailBadge(
                                                photoPath = tx.attachmentUri,
                                                onClick = { viewingPhotoPair = tx.attachmentUri to formatCurrency(tx.amount, currencySymbol) }
                                            )
                                        }
                                        if (tx.voiceNoteUri.isNotBlank()) {
                                            val isThisPlaying = playingVoiceTxId == tx.id
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = adaptiveBrandContainer(),
                                                modifier = Modifier.clickable {
                                                    if (isThisPlaying) {
                                                        VoiceNoteRecorderHelper.stopPlayback()
                                                        playingVoiceTxId = null
                                                    } else {
                                                        val started = VoiceNoteRecorderHelper.playAudio(tx.voiceNoteUri) {
                                                            playingVoiceTxId = null
                                                        }
                                                        if (started) playingVoiceTxId = tx.id
                                                    }
                                                }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Icon(
                                                        imageVector = if (isThisPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                                        contentDescription = "Play Voice Note",
                                                        modifier = Modifier.size(14.dp),
                                                        tint = adaptiveBrandAccent()
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(if (isThisPlaying) "Stop" else "Voice", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                                                }
                                            }
                                        }
                                    }
                                }
                                }

                                // Column 2: You Gave (Red-tinted column)
                                Box(
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .fillMaxHeight()
                                        .background(CrimsonLoss.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    if (isGave) {
                                        Text(
                                            text = formatCurrency(tx.amount, currencySymbol),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = adaptiveDangerText()
                                        )
                                    }
                                }

                                // Column 3: You Got (Green-tinted column)
                                Box(
                                    modifier = Modifier
                                        .weight(0.75f)
                                        .fillMaxHeight()
                                        .background(EmeraldProfit.copy(alpha = 0.08f))
                                        .padding(horizontal = 8.dp, vertical = 10.dp),
                                    contentAlignment = Alignment.CenterEnd
                                ) {
                                    if (!isGave) {
                                        Text(
                                            text = formatCurrency(tx.amount, currencySymbol),
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = adaptiveSuccessText()
                                        )
                                    }
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            } else {
                if (partySales.isEmpty()) {
                    EmptyStateView(
                        icon = Icons.Default.Receipt,
                        title = "No bills found for ${party.name}",
                        description = "Create a bill from POS Billing or toggle Add Items in Khata entry."
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(partySales, key = { it.id }) { sale ->
                            val itemsOfSale = partySaleItems.filter { it.saleId == sale.id }
                            OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Text("Bill #${sale.invoiceNumber}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                        Text(formatCurrency(sale.grandTotal, currencySymbol), fontWeight = FontWeight.ExtraBold, color = adaptiveBrandAccent())
                                    }
                                    Text(formatDateTime(sale.timestamp), style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                    itemsOfSale.forEach { itRow ->
                                        Text(
                                            "• ${itRow.productName} (${itRow.quantity} × ${formatCurrency(itRow.salePrice, currencySymbol)})",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (viewingPhotoPair != null) {
        ReceiptPhotoViewerDialog(
            photoPath = viewingPhotoPair!!.first,
            title = viewingPhotoPair!!.second,
            onDismiss = { viewingPhotoPair = null }
        )
    }

    if (showSetDateDialog) {
        var dueTimestamp by remember { mutableStateOf(System.currentTimeMillis() + 3L * 24L * 60L * 60L * 1000L) }
        ResponsiveMobileFormDialog(
            title = "Set Collection Due Date",
            subtitle = "Schedule reminder for ${party.name}",
            onDismiss = { showSetDateDialog = false },
            confirmText = "Save Date",
            confirmColor = NavyPrimary,
            onConfirm = {
                onSetDueDateReminder(dueTimestamp)
                showSetDateDialog = false
            }
        ) {
            EntryDateTimePickerField(
                timestamp = dueTimestamp,
                onTimestampChanged = { dueTimestamp = it },
                label = "Collection Due Date & Time"
            )
        }
    }

    if (showRecordDialog != null) {
        KhataEntryDialog(
            party = party,
            isCredit = showRecordDialog == true,
            products = products,
            currencySymbol = currencySymbol,
            aiReceiptScanState = aiReceiptScanState,
            onAiReadReceipt = onAiReadReceipt,
            onResetAiReceipt = onResetAiReceipt,
            onDismiss = { showRecordDialog = null },
            onSaveEntry = onRecordEntry,
            onSaveCreditBill = onRecordCreditBill,
            onSaveCreditBillMulti = onRecordCreditBillMulti
        )
    }

    if (editingTransaction != null) {
        val tx = editingTransaction!!
        var isCredit by remember(tx) { mutableStateOf(tx.transactionType == KhataTransaction.TYPE_GAVE_CREDIT) }
        var amountExpr by remember(tx) { mutableStateOf(ExpressionCalculator.formatCompact(tx.amount)) }
        var noteInput by remember(tx) { mutableStateOf(tx.note) }
        var entryTimestamp by remember(tx) { mutableStateOf(tx.timestamp) }
        var attachmentUri by remember(tx) { mutableStateOf(tx.attachmentUri) }

        ResponsiveMobileFormDialog(
            title = "Edit Khata Entry",
            subtitle = "Party: ${party.name}",
            onDismiss = {
                onResetAiReceipt()
                editingTransaction = null
            },
            confirmText = "Update Entry",
            confirmColor = NavyPrimary,
            confirmTestTag = "update_entry_confirm_button",
            onConfirm = {
                val amt = ExpressionCalculator.evaluate(amountExpr) ?: 0.0
                if (amt > 0.0) {
                    onUpdateTransaction(tx, isCredit, amt, noteInput.trim(), entryTimestamp, attachmentUri, tx.voiceNoteUri)
                    onResetAiReceipt()
                    editingTransaction = null
                }
            }
        ) {
            FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = isCredit, onClick = { isCredit = true }, label = { Text("You Gave", fontSize = 11.sp) })
                FilterChip(selected = !isCredit, onClick = { isCredit = false }, label = { Text("You Got", fontSize = 11.sp) })
            }
            EntryDateTimePickerField(timestamp = entryTimestamp, onTimestampChanged = { entryTimestamp = it }, label = "Date & Time")
            CalculatorAmountField(
                expression = amountExpr,
                onExpressionChange = { amountExpr = it },
                currencySymbol = currencySymbol,
                label = "Amount",
                testTag = "edit_entry_amount_input"
            )
            OutlinedTextField(value = noteInput, onValueChange = { noteInput = it }, label = { Text("Enter details...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            ReceiptPhotoAttachmentField(
                photoPath = attachmentUri,
                onPhotoPathChanged = { attachmentUri = it },
                label = "Receipt Photo",
                isAiScanning = aiReceiptScanState is AiUiState.Loading,
                onAiReadReceipt = if (onAiReadReceipt != null) { path ->
                    onAiReadReceipt(path) { extracted ->
                        if (extracted.amount > 0.0) amountExpr = ExpressionCalculator.formatCompact(extracted.amount)
                        val combined = listOf(extracted.titleOrParty, extracted.note).filter { it.isNotBlank() }.joinToString(" — ")
                        if (combined.isNotBlank()) noteInput = combined
                    }
                } else null
            )
            OutlinedButton(
                onClick = {
                    val deleting = tx
                    editingTransaction = null
                    txToDeleteConfirm = deleting
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLoss),
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp).testTag("delete_khata_tx_${tx.id}")
            ) {
                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Delete Entry (Move to Recycle Bin)")
            }
        }
    }

    if (txToDeleteConfirm != null) {
        val tx = txToDeleteConfirm!!
        AlertDialog(
            onDismissRequest = { txToDeleteConfirm = null },
            title = { Text("Delete Entry") },
            text = { Text("Move ${formatCurrency(tx.amount, currencySymbol)} entry to Recycle Bin?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransaction(tx)
                        txToDeleteConfirm = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { txToDeleteConfirm = null }) { Text("Cancel") }
            }
        )
    }

    if (showBatchTxDeleteConfirm && selectedTransactions.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchTxDeleteConfirm = false },
            title = { Text("Delete Selected Entries") },
            text = { Text("Move ${selectedTransactions.size} marked ledger entries to Recycle Bin?") },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTransactionsBatch(selectedTransactions)
                        selectedTxIds = emptySet()
                        entrySelectionMode = false
                        showBatchTxDeleteConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) { Text("Delete (${selectedTransactions.size})") }
            },
            dismissButton = {
                TextButton(onClick = { showBatchTxDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Party") },
            text = { Text("Move '${party.name}' to Recycle Bin?") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteParty()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun LedgerActionButton(
    icon: ImageVector,
    label: String,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp)
            .defaultMinSize(minWidth = 44.dp, minHeight = 40.dp)
            .testTag(testTag)
    ) {
        Icon(icon, contentDescription = label, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(label, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PdfPartyLedgerPreviewDialog(
    initialDraft: AiImportedPartyLedger,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSaveDraft: (AiImportedPartyLedger) -> Unit
) {
    var partyName by remember(initialDraft) { mutableStateOf(initialDraft.partyName) }
    var partyType by remember(initialDraft) { mutableStateOf(initialDraft.partyType) }
    var phone by remember(initialDraft) { mutableStateOf(initialDraft.phoneNumber) }
    var address by remember(initialDraft) { mutableStateOf(initialDraft.address) }
    var entries by remember(initialDraft) { mutableStateOf(initialDraft.entries) }

    ResponsiveMobileFormDialog(
        title = "PDF Import Preview (تاریخ و وقت چیک کریں)",
        subtitle = "Save کرنے سے پہلے پارٹی اور کھاتہ انٹریوں کی تاریخ/وقت اور رقم چیک کر لیں",
        onDismiss = onDismiss,
        confirmText = "Save Party & ${entries.size} Entries",
        confirmColor = EmeraldProfit,
        confirmTestTag = "confirm_save_pdf_imported_party",
        onConfirm = {
            if (partyName.trim().isNotBlank()) {
                onSaveDraft(
                    initialDraft.copy(
                        partyName = partyName.trim(),
                        partyType = partyType,
                        phoneNumber = phone.trim(),
                        address = address.trim(),
                        entries = entries
                    )
                )
            }
        }
    ) {
        OutlinedTextField(
            value = partyName,
            onValueChange = { partyName = it },
            label = { Text("Party / Customer Name *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("pdf_import_party_name_input")
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = partyType == CustomerParty.PARTY_TYPE_CUSTOMER,
                onClick = { partyType = CustomerParty.PARTY_TYPE_CUSTOMER },
                label = { Text("Customer") }
            )
            FilterChip(
                selected = partyType == CustomerParty.PARTY_TYPE_SUPPLIER,
                onClick = { partyType = CustomerParty.PARTY_TYPE_SUPPLIER },
                label = { Text("Supplier") }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it },
                label = { Text("Phone") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text("Address") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        HorizontalDivider()
        Text(
            text = "Extracted Ledger Entries (${entries.size})",
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = adaptiveBrandAccent()
        )
        entries.forEachIndexed { idx, row ->
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = row.type.uppercase() == "GAVE",
                                onClick = {
                                    entries = entries.toMutableList().also { it[idx] = row.copy(type = "GAVE") }
                                },
                                label = { Text("You Gave", fontSize = 10.sp) }
                            )
                            FilterChip(
                                selected = row.type.uppercase() == "RECEIVED",
                                onClick = {
                                    entries = entries.toMutableList().also { it[idx] = row.copy(type = "RECEIVED") }
                                },
                                label = { Text("You Got", fontSize = 10.sp) }
                            )
                        }
                        IconButton(
                            onClick = { entries = entries.toMutableList().also { it.removeAt(idx) } },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove Row", tint = CrimsonLoss, modifier = Modifier.size(16.dp))
                        }
                    }
                    EntryDateTimePickerField(
                        timestamp = row.timestampMillis,
                        onTimestampChanged = { newTs ->
                            entries = entries.toMutableList().also {
                                it[idx] = row.copy(
                                    timestampMillis = newTs,
                                    dateText = PdfLedgerImportHelper.formatDate(newTs),
                                    timeText = PdfLedgerImportHelper.formatTime(newTs)
                                )
                            }
                        },
                        label = "Entry Date & Time"
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var amtText by remember(row) { mutableStateOf(ExpressionCalculator.formatCompact(row.amount)) }
                        OutlinedTextField(
                            value = amtText,
                            onValueChange = { txt ->
                                amtText = txt
                                val parsed = txt.toDoubleOrNull()
                                if (parsed != null) {
                                    entries = entries.toMutableList().also { it[idx] = row.copy(amount = parsed) }
                                }
                            },
                            label = { Text("Amount ($currencySymbol)") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                        OutlinedTextField(
                            value = row.note,
                            onValueChange = { newNote ->
                                entries = entries.toMutableList().also { it[idx] = row.copy(note = newNote) }
                            },
                            label = { Text("Note / Bill #") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f)
                        )
                    }
                }
            }
        }
    }
}
