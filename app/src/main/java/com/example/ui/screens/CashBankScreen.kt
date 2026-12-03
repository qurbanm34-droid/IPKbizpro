package com.example.ui.screens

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.LockClock
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeleterAuditFormatter
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.MetricStatCard
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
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

@Composable
fun CashBankScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val accounts by viewModel.allCashBankAccounts.collectAsStateWithLifecycle()
    val transactions by viewModel.allCashBankTransactions.collectAsStateWithLifecycle()
    val isUrdu = erpConfig.isUrdu

    val cashTotal = accounts.filter { it.accountType == CashBankAccount.TYPE_CASH }.sumOf { it.currentBalance }
    val bankTotal = accounts.filter { it.accountType == CashBankAccount.TYPE_BANK }.sumOf { it.currentBalance }

    var showAddAccountDialog by remember { mutableStateOf(false) }
    var showManualTxDialog by remember { mutableStateOf<Pair<CashBankAccount, Boolean>?>(null) } // account + isDeposit
    var showTransferDialog by remember { mutableStateOf(false) }
    var showDailyClosingDialog by remember { mutableStateOf<CashBankAccount?>(null) }
    val metrics = LocalAppDisplayMetrics.current

    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("cash_bank_screen"),
        contentPadding = PaddingValues(metrics.screenPaddingDp.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        if (isUrdu) "نقد اور بینک اکاؤنٹس" else "Cash & Bank Management",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        if (isUrdu) "دکان کا نقد، بینک بیلنس اور یومیہ کلوزنگ" else "Live cash drawer, bank balances, transfers & daily closing",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                }
            }
        }

        // Summary KPIs
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                MetricStatCard(
                    title = if (isUrdu) "نقد (Cash in Hand)" else "Cash in Hand",
                    value = formatCurrency(cashTotal, settings.currencySymbol),
                    icon = Icons.Default.AttachMoney,
                    containerColor = adaptiveSuccessContainer(),
                    accentColor = adaptiveSuccessText(),
                    modifier = Modifier.weight(1f)
                )
                MetricStatCard(
                    title = if (isUrdu) "بینک بیلنس" else "Bank Balance",
                    value = formatCurrency(bankTotal, settings.currencySymbol),
                    icon = Icons.Default.AccountBalance,
                    containerColor = adaptiveBrandContainer(),
                    accentColor = adaptiveBrandAccent(),
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Quick Actions Row
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showAddAccountDialog = true },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Account", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { showTransferDialog = true },
                    enabled = accounts.size >= 2,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Transfer", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Accounts List
        item {
            Text(
                if (isUrdu) "تمام اکاؤنٹس (${accounts.size})" else "Accounts (${accounts.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        items(accounts, key = { it.id }) { acc ->
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(acc.accountName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${acc.accountType}${if (acc.bankName.isNotBlank()) " • ${acc.bankName}" else ""}${if (acc.accountNumber.isNotBlank()) " (${acc.accountNumber})" else ""}",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                        Text(
                            formatCurrency(acc.currentBalance, settings.currencySymbol),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (acc.currentBalance >= 0) adaptiveSuccessText() else adaptiveDangerText()
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showManualTxDialog = acc to true },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("+ Cash/Deposit", fontSize = 11.sp, color = adaptiveSuccessText(), fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showManualTxDialog = acc to false },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(vertical = 4.dp)
                        ) {
                            Text("- Withdraw", fontSize = 11.sp, color = adaptiveDangerText(), fontWeight = FontWeight.Bold)
                        }
                        if (acc.accountType == CashBankAccount.TYPE_CASH) {
                            OutlinedButton(
                                onClick = { showDailyClosingDialog = acc },
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.LockClock, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Closing", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Ledger History
        item {
            Text(
                if (isUrdu) "نقد و بینک ٹرانزیکشنز (${transactions.size})" else "Cash & Bank Ledger (${transactions.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }

        if (transactions.isEmpty()) {
            item {
                EmptyStateView(
                    icon = Icons.Default.AccountBalance,
                    title = "No cash/bank entries yet",
                    description = "Sales, purchases, expenses, and manual deposits appear here automatically."
                )
            }
        } else {
            items(transactions.take(60), key = { it.id }) { tx ->
                val isIn = tx.txType == CashBankTransaction.TX_CASH_IN ||
                    tx.txType == CashBankTransaction.TX_BANK_DEPOSIT ||
                    tx.referenceType == "TRANSFER_IN"
                OutlinedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(tx.accountName, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                if (tx.isInternalTransfer) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(adaptiveWarningContainer())
                                            .padding(horizontal = 6.dp, vertical = 2.dp)
                                    ) {
                                        Text("Internal Transfer", fontSize = 10.sp, color = adaptiveWarningText(), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (tx.note.isNotBlank()) {
                                Text(tx.note, style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                            }
                            val txActorIsPrimary = tx.createdByDeviceId.startsWith("dev_primary") ||
                                (tx.createdByDeviceId.isBlank() && tx.createdByDeviceName.contains("Admin", ignoreCase = true))
                            val txProv = DeleterAuditFormatter.formatProvenanceSummary(
                                userName = tx.createdByUserName,
                                gmail = tx.createdByGmail,
                                deviceModel = tx.createdByDeviceModel,
                                fallbackLabel = tx.createdByDeviceName,
                                isViewerPrimaryAdmin = deviceAuth.shouldExposeAdminDetails(),
                                actorIsPrimaryAdmin = txActorIsPrimary
                            )
                            Text(
                                "${tx.txType} • ${formatDateTime(tx.timestamp)} • 👤 $txProv",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSecondaryText(),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "${if (isIn) "+" else "-"}${formatCurrency(tx.amount, settings.currencySymbol)}",
                                fontWeight = FontWeight.Bold,
                                color = if (tx.isInternalTransfer) adaptiveBrandAccent() else if (isIn) adaptiveSuccessText() else adaptiveDangerText()
                            )
                            Text(
                                "Bal: ${formatCurrency(tx.balanceAfter, settings.currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddAccountDialog) {
        var name by remember { mutableStateOf("") }
        var accType by remember { mutableStateOf(CashBankAccount.TYPE_BANK) }
        var bankName by remember { mutableStateOf("") }
        var accNumber by remember { mutableStateOf("") }
        var openingBal by remember { mutableStateOf("0") }
        AlertDialog(
            onDismissRequest = { showAddAccountDialog = false },
            title = { Text("Add Cash / Bank Account", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = accType == CashBankAccount.TYPE_BANK, onClick = { accType = CashBankAccount.TYPE_BANK }, label = { Text("Bank Account") })
                        FilterChip(selected = accType == CashBankAccount.TYPE_CASH, onClick = { accType = CashBankAccount.TYPE_CASH }, label = { Text("Cash Till") })
                    }
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Account Label *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    if (accType == CashBankAccount.TYPE_BANK) {
                        OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name (e.g. Meezan, HBL)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = accNumber, onValueChange = { accNumber = it }, label = { Text("Account / IBAN Last 4") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(
                        value = openingBal,
                        onValueChange = { openingBal = it },
                        label = { Text("Opening Balance (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    if (name.isNotBlank()) {
                        viewModel.addCashBankAccount(name, accType, bankName, accNumber, openingBal.toDoubleOrNull() ?: 0.0)
                        showAddAccountDialog = false
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddAccountDialog = false }) { Text("Cancel") } }
        )
    }

    if (showManualTxDialog != null) {
        val (acc, isDeposit) = showManualTxDialog!!
        var amountInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showManualTxDialog = null },
            title = { Text(if (isDeposit) "Deposit to ${acc.accountName}" else "Withdraw from ${acc.accountName}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Amount (${settings.currencySymbol}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Note / Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountInput.toDoubleOrNull() ?: 0.0
                    if (amt > 0) {
                        viewModel.recordCashBankTx(acc.id, isDeposit, amt, noteInput.trim())
                        showManualTxDialog = null
                    }
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showManualTxDialog = null }) { Text("Cancel") } }
        )
    }

    if (showTransferDialog && accounts.size >= 2) {
        var fromAcc by remember { mutableStateOf(accounts.first()) }
        var toAcc by remember { mutableStateOf(accounts[1]) }
        var amountInput by remember { mutableStateOf("") }
        var noteInput by remember { mutableStateOf("Bank Deposit / Drawer Transfer") }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Internal Cash/Bank Transfer", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Internal transfers adjust account balances without inflating P&L revenue.", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                    Text("From Account:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    accounts.forEach { a ->
                        FilterChip(selected = fromAcc.id == a.id, onClick = { fromAcc = a }, label = { Text("${a.accountName} (${formatCurrency(a.currentBalance, settings.currencySymbol)})", fontSize = 11.sp) })
                    }
                    Text("To Account:", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    accounts.forEach { a ->
                        FilterChip(selected = toAcc.id == a.id, onClick = { toAcc = a }, label = { Text("${a.accountName} (${formatCurrency(a.currentBalance, settings.currencySymbol)})", fontSize = 11.sp) })
                    }
                    OutlinedTextField(
                        value = amountInput,
                        onValueChange = { amountInput = it },
                        label = { Text("Amount (${settings.currencySymbol}) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteInput,
                        onValueChange = { noteInput = it },
                        label = { Text("Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amt = amountInput.toDoubleOrNull() ?: 0.0
                    if (amt > 0 && fromAcc.id != toAcc.id) {
                        viewModel.transferBetweenAccounts(fromAcc.id, toAcc.id, amt, noteInput.trim())
                        showTransferDialog = false
                    }
                }) { Text("Transfer") }
            },
            dismissButton = { TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") } }
        )
    }

    if (showDailyClosingDialog != null) {
        val acc = showDailyClosingDialog!!
        var countedCash by remember(acc) { mutableStateOf("${acc.currentBalance}") }
        val countedVal = countedCash.toDoubleOrNull() ?: acc.currentBalance
        val diff = countedVal - acc.currentBalance
        AlertDialog(
            onDismissRequest = { showDailyClosingDialog = null },
            title = { Text("Daily Cash Closing (${acc.accountName})", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("System Expected Balance: ${formatCurrency(acc.currentBalance, settings.currencySymbol)}", fontWeight = FontWeight.Bold)
                    OutlinedTextField(
                        value = countedCash,
                        onValueChange = { countedCash = it },
                        label = { Text("Actual Counted Cash (${settings.currencySymbol})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = if (diff == 0.0) "✅ Balanced (No Variance)" else if (diff > 0) "Excess: +${formatCurrency(diff, settings.currencySymbol)}" else "Shortage: ${formatCurrency(diff, settings.currencySymbol)}",
                        color = if (diff == 0.0) adaptiveSuccessText() else adaptiveDangerText(),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val absDiff = kotlin.math.abs(diff)
                    viewModel.recordCashBankTx(
                        accountId = acc.id,
                        isDeposit = diff >= 0.0,
                        amount = absDiff,
                        note = "Daily Closing (Expected ${acc.currentBalance}, Counted $countedVal)",
                        isDailyClosing = true
                    )
                    showDailyClosingDialog = null
                }) { Text("Close Day") }
            },
            dismissButton = { TextButton(onClick = { showDailyClosingDialog = null }) { Text("Cancel") } }
        )
    }
}
