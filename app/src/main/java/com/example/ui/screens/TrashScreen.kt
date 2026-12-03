package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import com.example.data.DeleterAuditFormatter
import com.example.data.TrashEntry
import com.example.data.TrashItemType
import com.example.ui.VyaparViewModel
import com.example.ui.components.EmptyStateView
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatDateOnly
import com.example.ui.components.formatTimeOnly
import com.example.ui.theme.AmberContainer
import com.example.ui.theme.AmberWarning
import com.example.ui.theme.CrimsonContainer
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

private fun TrashEntry.selectionKey(): String = "${type.name}_${localId}"

@Composable
fun TrashScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val trashEntries by viewModel.trashEntries.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()

    var selectedTypeFilter by remember { mutableStateOf<TrashItemType?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var entryToPurge by remember { mutableStateOf<TrashEntry?>(null) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf(setOf<String>()) }
    var showBatchPurgeConfirm by remember { mutableStateOf(false) }
    var showEmptyBinConfirm by remember { mutableStateOf(false) }

    LaunchedEffect(trashEntries) {
        val valid = trashEntries.map { it.selectionKey() }.toSet()
        selectedKeys = selectedKeys.intersect(valid)
        if (trashEntries.isEmpty()) selectionMode = false
    }

    val filtered = remember(trashEntries, selectedTypeFilter, searchQuery, deviceAuth) {
        val q = searchQuery.trim()
        val exposeAdmin = deviceAuth.shouldExposeAdminDetails()
        trashEntries.filter { entry ->
            (selectedTypeFilter == null || entry.type == selectedTypeFilter) &&
                (q.isEmpty() ||
                    entry.title.contains(q, ignoreCase = true) ||
                    entry.subtitle.contains(q, ignoreCase = true) ||
                    entry.deletedByDeviceName.contains(q, ignoreCase = true) ||
                    entry.deletedByUserName.contains(q, ignoreCase = true) ||
                    entry.deletedByDeviceModel.contains(q, ignoreCase = true) ||
                    ((exposeAdmin || !entry.isDeletedByPrimaryAdmin) && entry.deletedByGmail.contains(q, ignoreCase = true)) ||
                    entry.createdByUserName.contains(q, ignoreCase = true) ||
                    entry.createdByDeviceModel.contains(q, ignoreCase = true) ||
                    entry.deletedByRole.contains(q, ignoreCase = true))
        }
    }

    val selectedEntries = remember(trashEntries, selectedKeys) {
        trashEntries.filter { it.selectionKey() in selectedKeys }
    }

    val metrics = LocalAppDisplayMetrics.current

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("trash_screen"),
        bottomBar = {
            if (selectionMode && selectedEntries.isNotEmpty() && deviceAuth.canRecoverDeleted) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shadowElevation = 8.dp,
                    tonalElevation = 4.dp,
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                viewModel.restoreTrashEntries(selectedEntries)
                                selectedKeys = emptySet()
                                selectionMode = false
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp)
                                .testTag("trash_batch_recover_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Recover (${selectedEntries.size})",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (deviceAuth.canPermanentDeleteItems) {
                            Button(
                                onClick = { showBatchPurgeConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                                    .testTag("trash_batch_purge_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Delete (${selectedEntries.size})",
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
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // TOP SEARCH BAR & FILTER CHIPS (Always at top so lists stay visible)
            VyaparSearchBar(
                query = searchQuery,
                onQueryChange = { searchQuery = it },
                placeholder = "نام، رقم یا ڈیلیٹ کرنے والا یوزر تلاش کریں...",
                modifier = Modifier.padding(
                    start = metrics.screenPaddingDp.dp,
                    end = metrics.screenPaddingDp.dp,
                    top = metrics.searchBarVerticalPaddingDp.dp
                )
            )
            Spacer(modifier = Modifier.height(6.dp))

            LazyRow(
                modifier = Modifier.padding(horizontal = metrics.screenPaddingDp.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    FilterChip(
                        selected = selectedTypeFilter == null,
                        onClick = { selectedTypeFilter = null },
                        label = { Text("All (${trashEntries.size})") }
                    )
                }
                items(TrashItemType.entries) { type ->
                    val count = trashEntries.count { it.type == type }
                    if (count > 0) {
                        FilterChip(
                            selected = selectedTypeFilter == type,
                            onClick = { selectedTypeFilter = type },
                            label = { Text("${type.label} ($count)") }
                        )
                    }
                }
            }

            if (filtered.isNotEmpty() && deviceAuth.canRecoverDeleted) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = metrics.screenPaddingDp.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = selectionMode,
                        onClick = {
                            selectionMode = !selectionMode
                            if (!selectionMode) selectedKeys = emptySet()
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = if (selectionMode) Icons.Default.CheckBox else Icons.Default.CheckBoxOutlineBlank,
                                contentDescription = "Mark items",
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                text = if (selectionMode) "Marking (${selectedEntries.size})" else "Mark Multiple (نشان لگائیں)",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        modifier = Modifier.testTag("trash_mark_mode_toggle")
                    )

                    if (selectionMode) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val filteredKeys = filtered.map { it.selectionKey() }.toSet()
                            val allSelected = filteredKeys.isNotEmpty() && filteredKeys.all { it in selectedKeys }
                            TextButton(
                                onClick = {
                                    selectedKeys = if (allSelected) {
                                        selectedKeys - filteredKeys
                                    } else {
                                        selectedKeys + filteredKeys
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.testTag("trash_select_all_button")
                            ) {
                                Text(
                                    text = if (allSelected) "Deselect All" else "Select All (${filtered.size})",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent()
                                )
                            }
                            if (selectedKeys.isNotEmpty()) {
                                TextButton(
                                    onClick = { selectedKeys = emptySet() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text("Clear", fontSize = 11.sp, color = CrimsonLoss)
                                }
                            }
                        }
                    }
                    if (!selectionMode && deviceAuth.canPermanentDeleteItems && trashEntries.isNotEmpty()) {
                        OutlinedButton(
                            onClick = { showEmptyBinConfirm = true },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("empty_recycle_bin_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLoss),
                            border = BorderStroke(1.dp, CrimsonLoss.copy(alpha = 0.6f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.DeleteForever, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Empty Recycle Bin",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = metrics.screenPaddingDp.dp,
                    end = metrics.screenPaddingDp.dp,
                    bottom = if (selectionMode && selectedEntries.isNotEmpty()) 84.dp else 32.dp
                ),
                verticalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
            ) {
            // Header Card inside LazyColumn
            item {
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.elevatedCardColors(containerColor = NavyPrimary)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.2f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = Color.White)
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "Recycle Bin (حذف شدہ ریکارڈ)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "کس صارف/ڈیوائس نے کیا ڈیلیٹ کیا، سب ریکارڈ محفوظ ہے",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.85f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.2f))
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${trashEntries.size} آئٹمز",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Permanent Retention Guarantee Banner (3+ Years)
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("trash_permanent_retention_banner"),
                    shape = RoundedCornerShape(12.dp),
                    color = adaptiveSuccessContainer(),
                    border = BorderStroke(1.25.dp, adaptiveSuccessText().copy(alpha = 0.45f))
                ) {
                    Text(
                        text = "🛡️ مستقل ری سائیکل بن: حذف شدہ تمام ریکارڈز 3+ سال (ہمیشہ) محفوظ رہتے ہیں اور کبھی خودکار ڈیلیٹ نہیں ہوتے۔",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = adaptiveSuccessText(),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            }

            if (!deviceAuth.canRecoverDeleted) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = adaptiveWarningContainer())
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, tint = adaptiveWarningText())
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "ریکارڈ واپس (Recover) لانے کے لیے مین ایڈمن کی اجازت درکار ہے۔ مین ایڈمن Multi-Devices میں 'Can Restore Deleted Items' آن کر کے آپ کو اجازت دے سکتا ہے۔",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = adaptiveWarningText()
                            )
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Default.DeleteSweep,
                        title = "Recycle Bin خالی ہے",
                        description = "جب کوئی صارف یا لنکڈ ڈیوائس کسی کسٹمر، کھاتہ انٹری، بل یا اسٹاک کو ڈیلیٹ کرے گا تو وہ یہاں محفوظ ہو جائے گا۔"
                    )
                }
            } else {
                items(filtered, key = { "${it.type.name}_${it.localId}" }) { entry ->
                    val deleterSummary = DeleterAuditFormatter.formatProvenanceSummary(
                        userName = entry.deletedByUserName,
                        gmail = entry.deletedByGmail,
                        deviceModel = entry.deletedByDeviceModel,
                        fallbackLabel = entry.deletedByDeviceName,
                        isViewerPrimaryAdmin = deviceAuth.shouldExposeAdminDetails(),
                        actorIsPrimaryAdmin = entry.isDeletedByPrimaryAdmin
                    )
                    val hasCreatorInfo = entry.createdByUserName.isNotBlank() ||
                        entry.createdByGmail.isNotBlank() ||
                        entry.createdByDeviceModel.isNotBlank()
                    val creatorIsPrimary = (entry.isDeletedByPrimaryAdmin && entry.createdByGmail.isNotBlank() &&
                        entry.createdByGmail.equals(entry.deletedByGmail, ignoreCase = true)) ||
                        entry.createdByUserName.contains("Main Admin", ignoreCase = true)
                    val creatorSummary = if (hasCreatorInfo) {
                        DeleterAuditFormatter.formatProvenanceSummary(
                            userName = entry.createdByUserName,
                            gmail = entry.createdByGmail,
                            deviceModel = entry.createdByDeviceModel,
                            fallbackLabel = "",
                            isViewerPrimaryAdmin = deviceAuth.shouldExposeAdminDetails(),
                            actorIsPrimaryAdmin = creatorIsPrimary
                        )
                    } else ""

                    val entryKey = entry.selectionKey()
                    val isSelected = entryKey in selectedKeys
                    val toggleSelection = {
                        selectedKeys = if (isSelected) selectedKeys - entryKey else selectedKeys + entryKey
                    }

                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(
                                if (selectionMode) Modifier.clickable { toggleSelection() }
                                else Modifier
                            )
                            .testTag("trash_item_${entry.syncId}"),
                        shape = RoundedCornerShape(14.dp),
                        border = if (isSelected) {
                            BorderStroke(1.5.dp, adaptiveBrandAccent())
                        } else {
                            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                        }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                if (selectionMode) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { toggleSelection() },
                                        modifier = Modifier
                                            .padding(end = 6.dp)
                                            .testTag("trash_select_${entry.syncId}")
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(adaptiveDangerContainer())
                                            .padding(horizontal = 8.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = entry.type.label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveDangerText()
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (entry.subtitle.isNotBlank()) {
                                        Text(
                                            text = entry.subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Text(
                                    text = entry.amountDisplay,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveDangerText()
                                )
                            }

                            // Audit label showing WHO (User Name, Gmail, Mobile Model) deleted & created this + WHEN
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = adaptiveWarningContainer(),
                                border = BorderStroke(1.dp, adaptiveWarningText().copy(alpha = 0.35f))
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text(
                                        text = "🗑️ ڈیلیٹ کرنے والا: $deleterSummary",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveWarningText()
                                    )
                                    if (creatorSummary.isNotBlank()) {
                                        Text(
                                            text = "✍️ انٹری کرنے والا: $creatorSummary",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = adaptiveSecondaryText()
                                        )
                                    }
                                    if (entry.deletedByRole.isNotBlank()) {
                                        Text(
                                            text = "🏷 رول / ڈیوائس: ${entry.deletedByRole}",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = adaptiveSecondaryText()
                                        )
                                    }
                                    if (entry.deletedAt > 0L) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "📅 تاریخ: ${formatDateOnly(entry.deletedAt)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = adaptiveSecondaryText()
                                            )
                                            Text(
                                                text = "⏰ وقت: ${formatTimeOnly(entry.deletedAt)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = adaptiveSecondaryText()
                                            )
                                        }
                                    }
                                }
                            }

                            if (deviceAuth.canRecoverDeleted && !selectionMode) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            viewModel.restoreTrashEntry(entry)
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 44.dp)
                                            .testTag("recover_trash_${entry.syncId}"),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Recover (واپس لائیں)", fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }

                                    if (deviceAuth.canPermanentDeleteItems) {
                                        OutlinedButton(
                                            onClick = { entryToPurge = entry },
                                            modifier = Modifier
                                                .defaultMinSize(minHeight = 44.dp)
                                                .testTag("purge_trash_${entry.syncId}"),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonLoss),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.DeleteForever, contentDescription = "Delete Forever", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                                if (!deviceAuth.canPermanentDeleteItems) {
                                    Text(
                                        text = "🔒 مستقل ختم (Delete Forever) کے لیے مین ایڈمن کی اجازت ('Can Permanently Delete Items') درکار ہے",
                                        fontSize = 11.sp,
                                        color = adaptiveSecondaryText(),
                                        fontWeight = FontWeight.Medium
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

    if (showBatchPurgeConfirm && selectedEntries.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { showBatchPurgeConfirm = false },
            title = { Text("منتخب ریکارڈ ہمیشہ کے لیے ختم کریں؟", fontWeight = FontWeight.Bold) },
            text = { Text("کیا آپ ${selectedEntries.size} منتخب ریکارڈز کو مستقل طور پر ڈیلیٹ کرنا چاہتے ہیں؟ اس کے بعد انہیں واپس نہیں لایا جا سکے گا۔") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.purgeTrashEntries(selectedEntries)
                        selectedKeys = emptySet()
                        selectionMode = false
                        showBatchPurgeConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Delete Forever (${selectedEntries.size})")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBatchPurgeConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (entryToPurge != null) {
        val target = entryToPurge!!
        AlertDialog(
            onDismissRequest = { entryToPurge = null },
            title = { Text("ہمیشہ کے لیے ختم کریں؟", fontWeight = FontWeight.Bold) },
            text = { Text("کیا آپ '${target.title}' کو مستقل طور پر ڈیلیٹ کرنا چاہتے ہیں؟ اس کے بعد اسے واپس نہیں لایا جا سکے گا۔") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.purgeTrashEntry(target)
                        entryToPurge = null
                        Toast.makeText(context, "ریکارڈ مستقل طور پر ختم ہو گیا", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { entryToPurge = null }) { Text("Cancel") }
            }
        )
    }

    if (showEmptyBinConfirm) {
        AlertDialog(
            onDismissRequest = { showEmptyBinConfirm = false },
            title = { Text("پورا Recycle Bin خالی کریں؟", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "کیا آپ Recycle Bin میں موجود تمام ${trashEntries.size} ریکارڈز کو ہمیشہ کے لیے مستقل ڈیلیٹ کرنا چاہتے ہیں؟ یہ عمل تمام منسلک ڈیوائسز پر لاگو ہوگا اور واپس نہیں لیا جا سکے گا۔"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.emptyRecycleBin()
                        selectedKeys = emptySet()
                        selectionMode = false
                        showEmptyBinConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss),
                    modifier = Modifier.testTag("confirm_empty_recycle_bin_button")
                ) {
                    Text("Empty Recycle Bin")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyBinConfirm = false }) { Text("Cancel") }
            }
        )
    }
}
