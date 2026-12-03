package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeleterAuditFormatter
import com.example.data.ai.AiReceiptExtraction
import com.example.data.ai.AiUiState
import com.example.data.entity.BusinessExpense
import com.example.ui.ReportPeriod
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.util.ExpressionCalculator
import com.example.util.ReceiptPhotoAttachmentField
import com.example.util.ReceiptPhotoThumbnailBadge
import com.example.util.ReceiptPhotoViewerDialog

@Composable
fun ExpensesScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val allExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val aiReceiptState by viewModel.aiReceiptScanState.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()

    var selectedCategoryFilter by remember { mutableStateOf("All") }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var editingExpense by remember { mutableStateOf<BusinessExpense?>(null) }
    var expenseToDelete by remember { mutableStateOf<BusinessExpense?>(null) }
    var viewingReceiptExpense by remember { mutableStateOf<BusinessExpense?>(null) }

    val context = LocalContext.current
    val metrics = LocalAppDisplayMetrics.current

    val expenseCategories = listOf("All", "Shop Rent", "Electricity Bill", "Salaries", "Transport", "Tea & Refreshment", "Packaging & Bags", "Maintenance", "Misc")

    val todayExpenses = allExpenses.filter { viewModel.isTimestampInPeriod(it.timestamp, ReportPeriod.TODAY) }
    val thisMonthExpenses = allExpenses.filter { viewModel.isTimestampInPeriod(it.timestamp, ReportPeriod.THIS_MONTH) }

    val filteredExpenses = allExpenses.filter {
        selectedCategoryFilter == "All" || it.category == selectedCategoryFilter
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddExpenseDialog = true },
                containerColor = CrimsonLoss,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_expense_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Expense")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("expenses_screen")
        ) {
            // Category Filter Chips pinned cleanly at top
            LazyRow(
                modifier = Modifier.padding(horizontal = metrics.screenPaddingDp.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
            ) {
                items(expenseCategories) { cat ->
                    FilterChip(
                        selected = selectedCategoryFilter == cat,
                        onClick = { selectedCategoryFilter = cat },
                        label = { Text(cat) }
                    )
                }
            }

            // Scrollable Content: Monthly Summary Banner + Expenses List
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = metrics.screenPaddingDp.dp, end = metrics.screenPaddingDp.dp, bottom = 80.dp),
                verticalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
            ) {
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = adaptiveDangerContainer())
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(metrics.cardPaddingDp.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("This Month's Expenses", style = MaterialTheme.typography.labelMedium, color = adaptiveDangerText(), fontWeight = FontWeight.SemiBold)
                                val monthTotal = thisMonthExpenses.sumOf { it.amount }
                                Text(
                                    text = formatCurrency(monthTotal, settings.currencySymbol),
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveDangerText(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text("Today's Expenses", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                                val todayTotal = todayExpenses.sumOf { it.amount }
                                Text(
                                    text = formatCurrency(todayTotal, settings.currencySymbol),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveDangerText()
                                )
                                Text("${todayExpenses.size} entries", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                            }
                        }
                    }
                }

                if (filteredExpenses.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.MoneyOff,
                            title = "No expenses recorded",
                            description = "Tap the + button to record shop rent, electricity, tea, or salary expenses."
                        )
                    }
                } else {
                    items(filteredExpenses, key = { it.id }) { expense ->
                        val actorIsPrimary = expense.createdByDeviceId.startsWith("dev_primary") ||
                            (expense.createdByDeviceId.isBlank() && expense.createdByDeviceName.contains("Admin", ignoreCase = true))
                        val provSummary = if (
                            expense.createdByUserName.isNotBlank() || expense.createdByGmail.isNotBlank() ||
                            expense.createdByDeviceModel.isNotBlank() || expense.createdByDeviceName.isNotBlank()
                        ) {
                            DeleterAuditFormatter.formatProvenanceSummary(
                                userName = expense.createdByUserName,
                                gmail = expense.createdByGmail,
                                deviceModel = expense.createdByDeviceModel,
                                fallbackLabel = expense.createdByDeviceName,
                                isViewerPrimaryAdmin = deviceAuth.shouldExposeAdminDetails(),
                                actorIsPrimaryAdmin = actorIsPrimary
                            )
                        } else ""

                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("expense_item_${expense.id}"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .background(adaptiveDangerContainer()),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.ReceiptLong,
                                            contentDescription = null,
                                            tint = adaptiveDangerText(),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Text(
                                            text = "${expense.category} • ${expense.paymentMethod}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (expense.note.isNotEmpty() || expense.referenceNote.isNotEmpty()) {
                                            Text(
                                                text = listOf(expense.note, expense.referenceNote).filter { it.isNotBlank() }.joinToString(" • "),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = formatDateTime(expense.timestamp),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = adaptiveSecondaryText()
                                        )
                                        if (provSummary.isNotBlank()) {
                                            Text(
                                                text = "👤 $provSummary",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = adaptiveSecondaryText(),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (expense.attachmentUri.isNotBlank()) {
                                            ReceiptPhotoThumbnailBadge(
                                                photoPath = expense.attachmentUri,
                                                onClick = { viewingReceiptExpense = expense }
                                            )
                                        }
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatCurrency(expense.amount, settings.currencySymbol),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveDangerText()
                                    )
                                    IconButton(onClick = { editingExpense = expense }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Edit, contentDescription = "Edit", tint = adaptiveSecondaryText(), modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(onClick = { expenseToDelete = expense }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = adaptiveSecondaryText(), modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (viewingReceiptExpense != null) {
        val target = viewingReceiptExpense!!
        ReceiptPhotoViewerDialog(
            photoPath = target.attachmentUri,
            title = "${target.category} (${formatCurrency(target.amount, settings.currencySymbol)})",
            onDismiss = { viewingReceiptExpense = null }
        )
    }

    // Add / Edit Expense Dialog
    if (showAddExpenseDialog || editingExpense != null) {
        AddExpenseDialog(
            initialExpense = editingExpense,
            currencySymbol = settings.currencySymbol,
            aiReceiptScanState = aiReceiptState,
            onAiReadReceipt = if (erpConfig.aiPdfPhotoEntryEnabled) {
                { path, onExtracted -> viewModel.scanReceiptWithAi(path, onExtracted) }
            } else null,
            onDismiss = {
                viewModel.resetAiReceiptState()
                showAddExpenseDialog = false
                editingExpense = null
            },
            onSave = { savedExpense ->
                if (editingExpense != null) {
                    viewModel.updateExpense(savedExpense)
                } else {
                    viewModel.addExpense(savedExpense)
                }
                viewModel.resetAiReceiptState()
                showAddExpenseDialog = false
                editingExpense = null
                Toast.makeText(context, "Expense saved", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // Confirm Delete Expense Dialog
    if (expenseToDelete != null) {
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = { Text("Delete Expense") },
            text = { Text("Are you sure you want to delete this expense of ${formatCurrency(expenseToDelete!!.amount, settings.currencySymbol)}?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteExpense(expenseToDelete!!)
                        expenseToDelete = null
                        Toast.makeText(context, "Expense deleted", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddExpenseDialog(
    initialExpense: BusinessExpense? = null,
    currencySymbol: String,
    aiReceiptScanState: AiUiState = AiUiState.Idle,
    onAiReadReceipt: ((String, (AiReceiptExtraction) -> Unit) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSave: (BusinessExpense) -> Unit
) {
    val categories = listOf("Shop Rent", "Electricity Bill", "Salaries", "Transport", "Tea & Refreshment", "Packaging & Bags", "Maintenance", "Misc")
    var selectedCategory by remember(initialExpense) { mutableStateOf(initialExpense?.category ?: categories[0]) }
    var expanded by remember { mutableStateOf(false) }
    var amountInput by remember(initialExpense) { mutableStateOf(initialExpense?.amount?.let { ExpressionCalculator.formatCompact(it) } ?: "") }
    var noteInput by remember(initialExpense) { mutableStateOf(initialExpense?.note ?: "") }
    var referenceNote by remember(initialExpense) { mutableStateOf(initialExpense?.referenceNote ?: "") }
    var paymentMethod by remember(initialExpense) { mutableStateOf(initialExpense?.paymentMethod ?: "Cash") }
    var expenseTimestamp by remember(initialExpense) { mutableStateOf(initialExpense?.timestamp ?: System.currentTimeMillis()) }
    var attachmentUri by remember(initialExpense) { mutableStateOf(initialExpense?.attachmentUri ?: "") }

    ResponsiveMobileFormDialog(
        title = if (initialExpense == null) "Add Shop Expense" else "Edit Shop Expense",
        subtitle = "Record expense, attach receipt photo, or read total with AI",
        onDismiss = onDismiss,
        confirmText = if (initialExpense == null) "Save Expense" else "Update Expense",
        confirmColor = CrimsonLoss,
        confirmTestTag = "save_expense_button",
        onConfirm = {
            val amount = amountInput.toDoubleOrNull() ?: 0.0
            if (amount > 0) {
                val base = initialExpense ?: BusinessExpense(amount = amount, category = selectedCategory)
                onSave(
                    base.copy(
                        amount = amount,
                        category = selectedCategory,
                        note = noteInput.trim(),
                        paymentMethod = paymentMethod,
                        referenceNote = referenceNote.trim(),
                        timestamp = expenseTimestamp,
                        attachmentUri = attachmentUri
                    )
                )
            }
        }
    ) {
        EntryDateTimePickerField(
            timestamp = expenseTimestamp,
            onTimestampChanged = { expenseTimestamp = it },
            label = "Expense Date & Time"
        )

        OutlinedTextField(
            value = amountInput,
            onValueChange = { amountInput = it },
            label = { Text("Amount ($currencySymbol) *") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("expense_amount_input")
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            listOf("Cash", "Bank").forEach { mode ->
                FilterChip(
                    selected = paymentMethod == mode,
                    onClick = { paymentMethod = mode },
                    label = { Text("Paid via $mode", fontSize = 11.sp) }
                )
            }
        }

        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = selectedCategory,
                onValueChange = {},
                readOnly = true,
                label = { Text("Expense Category") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier
                    .menuAnchor()
                    .fillMaxWidth()
            )
            ExposedDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                categories.forEach { cat ->
                    DropdownMenuItem(
                        text = { Text(cat) },
                        onClick = {
                            selectedCategory = cat
                            expanded = false
                        }
                    )
                }
            }
        }

        OutlinedTextField(
            value = noteInput,
            onValueChange = { noteInput = it },
            label = { Text("Note / Description (Optional)") },
            placeholder = { Text("e.g. Paid electric bill") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = referenceNote,
            onValueChange = { referenceNote = it },
            label = { Text("Receipt / Reference # (Optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        ReceiptPhotoAttachmentField(
            photoPath = attachmentUri,
            onPhotoPathChanged = { attachmentUri = it },
            label = "Expense Receipt / Bill Photo (رسید فوٹو)",
            isAiScanning = aiReceiptScanState is AiUiState.Loading,
            onAiReadReceipt = if (onAiReadReceipt != null) { path ->
                onAiReadReceipt(path) { extracted ->
                    if (extracted.amount > 0.0) {
                        amountInput = ExpressionCalculator.formatCompact(extracted.amount)
                    }
                    val matchedCat = categories.firstOrNull {
                        it.contains(extracted.category, ignoreCase = true) ||
                            extracted.category.contains(it.split(" ").first(), ignoreCase = true)
                    }
                    if (matchedCat != null) selectedCategory = matchedCat
                    val combinedNote = listOf(extracted.titleOrParty, extracted.note)
                        .filter { it.isNotBlank() }
                        .joinToString(" — ")
                    if (combinedNote.isNotBlank()) noteInput = combinedNote
                }
            } else null
        )

        when (aiReceiptScanState) {
            is AiUiState.Success -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = adaptiveSuccessContainer(),
                    border = BorderStroke(1.dp, adaptiveBrandBorder())
                ) {
                    Text(
                        text = "✨ ${aiReceiptScanState.text}",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSuccessText(),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            is AiUiState.Error -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = adaptiveDangerContainer()
                ) {
                    Text(
                        text = "⚠️ ${aiReceiptScanState.message}",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveDangerText(),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
            else -> Unit
        }
    }
}
