package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.ui.VyaparViewModel
import com.example.ui.components.CalculatorAmountField
import com.example.ui.components.EmptyStateView
import com.example.ui.components.EntryDateTimePickerField
import com.example.ui.components.ResponsiveMobileFormDialog
import com.example.ui.components.VyaparSearchBar
import com.example.ui.components.formatCurrency
import com.example.ui.components.formatDateTime
import com.example.util.ReceiptPhotoAttachmentField
import com.example.util.ReceiptPhotoThumbnailBadge
import com.example.util.ReceiptPhotoViewerDialog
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
import com.example.util.AppNotificationHelper
import com.example.util.ExpressionCalculator
import java.util.Calendar

@Composable
fun DiaryScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val diaryEntries by viewModel.diaryEntries.collectAsStateWithLifecycle()
    val allParties by viewModel.allParties.collectAsStateWithLifecycle()
    val focusedDiaryEntryId by viewModel.focusedDiaryEntryId.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }
    var filterTab by remember { mutableStateOf("ALL") } // ALL, REMINDERS, DUE, COMPLETED
    var showAddEditDialog by remember { mutableStateOf(false) }
    var editingEntry by remember { mutableStateOf<DiaryEntry?>(null) }
    var entryToDelete by remember { mutableStateOf<DiaryEntry?>(null) }
    var viewingPhotoEntry by remember { mutableStateOf<DiaryEntry?>(null) }
    var highlightedEntryId by remember { mutableStateOf<Long?>(null) }
    val listState = rememberLazyListState()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, "نوٹیفکیشن اجازت کے بغیر ریمائنڈر صرف ایپ کے اندر دکھے گا۔", Toast.LENGTH_LONG).show()
        }
    }

    val now = System.currentTimeMillis()
    val dueOrOverdueCount = diaryEntries.count {
        !it.isCompleted && it.isReminderEnabled && (it.reminderTimestamp ?: Long.MAX_VALUE) <= now + 24 * 60 * 60 * 1000L
    }
    val activeRemindersCount = diaryEntries.count { !it.isCompleted && it.isReminderEnabled }

    val cleanSearch = searchQuery.trim()
    val filtered = diaryEntries.filter { entry ->
        val matchesSearch = cleanSearch.isBlank() ||
            entry.title.contains(cleanSearch, ignoreCase = true) ||
            entry.content.contains(cleanSearch, ignoreCase = true) ||
            entry.partyName.contains(cleanSearch, ignoreCase = true) ||
            entry.category.contains(cleanSearch, ignoreCase = true) ||
            (entry.amount > 0.0 && ExpressionCalculator.formatCompact(entry.amount).contains(cleanSearch, ignoreCase = true)) ||
            (entry.amount > 0.0 && entry.amount.toString().contains(cleanSearch, ignoreCase = true))
        val matchesFilter = when (filterTab) {
            "REMINDERS" -> !entry.isCompleted && entry.isReminderEnabled
            "DUE" -> !entry.isCompleted && entry.isReminderEnabled && (entry.reminderTimestamp ?: Long.MAX_VALUE) <= now + 24 * 60 * 60 * 1000L
            "COMPLETED" -> entry.isCompleted
            else -> true
        }
        matchesSearch && matchesFilter
    }

    LaunchedEffect(focusedDiaryEntryId, diaryEntries) {
        val targetId = focusedDiaryEntryId ?: return@LaunchedEffect
        val existsInAll = diaryEntries.any { it.id == targetId }
        if (existsInAll) {
            filterTab = "ALL"
            searchQuery = ""
            highlightedEntryId = targetId
        }
    }

    LaunchedEffect(highlightedEntryId, filtered) {
        val targetId = highlightedEntryId ?: return@LaunchedEffect
        val index = filtered.indexOfFirst { it.id == targetId }
        if (index >= 0) {
            // Item 0 inside LazyColumn is the Diary Summary Card
            listState.animateScrollToItem(index + 1)
            viewModel.clearFocusedDiaryEntry()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingEntry = null
                    showAddEditDialog = true
                },
                containerColor = NavyPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("add_diary_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Diary Note / Reminder")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .testTag("diary_screen")
        ) {
            // TOP SEARCH BAR & FILTER CHIPS (Pinned cleanly at top above lists!)
            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
                VyaparSearchBar(
                    query = searchQuery,
                    onQueryChange = { searchQuery = it },
                    placeholder = "Search diary notes, customer, or amount..."
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val tabs = listOf(
                    "ALL" to "All (${diaryEntries.size})",
                    "DUE" to "🔔 Due ($dueOrOverdueCount)",
                    "REMINDERS" to "⏰ Scheduled ($activeRemindersCount)",
                    "COMPLETED" to "✅ Done (${diaryEntries.count { it.isCompleted }})"
                )
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = filterTab == key,
                        onClick = { filterTab = key },
                        label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 84.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Summary Header Card inside LazyColumn so search stays at top
                item {
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.elevatedCardColors(containerColor = NavyPrimary)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.EventNote, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column {
                                        Text(
                                            text = "کاروباری ڈائری و ریمائنڈر (Diary)",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "اہم نوٹس، ادائیگیوں کی یاددہانی اور آرڈرز محفوظ رکھیں",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = Color.White.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Total Notes", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                                        Text("${diaryEntries.size}", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color.White.copy(alpha = 0.16f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Reminders", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
                                        Text("$activeRemindersCount", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
                                    }
                                }
                                Surface(
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (dueOrOverdueCount > 0) Color(0xFFDC2626) else Color.White.copy(alpha = 0.16f)
                                ) {
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text("Due Today", fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
                                        Text("$dueOrOverdueCount", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp, color = Color.White)
                                    }
                                }
                            }
                        }
                    }
                }

                if (filtered.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Default.EventNote,
                            title = "کوئی ڈائری نوٹ موجود نہیں (No Diary Notes)",
                            description = "Tap + below to save a reminder, payment follow-up, supplier order, or daily business note."
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { entry ->
                        val isOverdue = !entry.isCompleted && entry.isReminderEnabled &&
                            entry.reminderTimestamp != null && entry.reminderTimestamp <= now
                        val isFocused = highlightedEntryId == entry.id
                        DiaryEntryCard(
                            entry = entry,
                            isOverdue = isOverdue,
                            isFocused = isFocused,
                            currencySymbol = settings.currencySymbol,
                            viewerDeviceAuth = deviceAuth,
                            onToggleComplete = {
                                if (isFocused) highlightedEntryId = null
                                viewModel.toggleDiaryCompleted(entry)
                            },
                            onEdit = {
                                if (isFocused) highlightedEntryId = null
                                editingEntry = entry
                                showAddEditDialog = true
                            },
                            onDelete = {
                                if (isFocused) highlightedEntryId = null
                                entryToDelete = entry
                            },
                            onViewPhoto = { viewingPhotoEntry = entry }
                        )
                    }
                }
            }
        }
    }

    var viewingPhotoEntryLocal = viewingPhotoEntry
    if (viewingPhotoEntryLocal != null) {
        ReceiptPhotoViewerDialog(
            photoPath = viewingPhotoEntryLocal.attachmentUri,
            title = viewingPhotoEntryLocal.title,
            onDismiss = { viewingPhotoEntry = null }
        )
    }

    if (showAddEditDialog) {
        AddEditDiaryDialog(
            initialEntry = editingEntry,
            parties = allParties,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showAddEditDialog = false },
            onSave = { title, content, category, amount, party, entryTs, remEnabled, remTs, priority, attachmentUri ->
                if (remEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !AppNotificationHelper.hasNotificationPermission(context)
                ) {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                val ex = editingEntry
                if (ex == null) {
                    viewModel.addDiaryEntry(
                        title = title,
                        content = content,
                        category = category,
                        amount = amount,
                        party = party,
                        entryTimestamp = entryTs,
                        isReminderEnabled = remEnabled,
                        reminderTimestamp = remTs,
                        priority = priority,
                        attachmentUri = attachmentUri
                    )
                } else {
                    viewModel.updateDiaryEntry(
                        ex.copy(
                            title = title.trim(),
                            content = content.trim(),
                            category = category,
                            partyId = party?.id,
                            partyName = party?.name ?: "",
                            amount = amount,
                            entryTimestamp = entryTs,
                            isReminderEnabled = remEnabled && remTs != null,
                            reminderTimestamp = if (remEnabled) remTs else null,
                            priority = priority,
                            attachmentUri = attachmentUri
                        )
                    )
                }
                showAddEditDialog = false
            }
        )
    }

    if (entryToDelete != null) {
        val target = entryToDelete!!
        AlertDialog(
            onDismissRequest = { entryToDelete = null },
            title = { Text("Delete Diary Note") },
            text = { Text("Move '${target.title}' to Recycle Bin? Main Admin can recover it later.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteDiaryEntry(target)
                        entryToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { entryToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DiaryEntryCard(
    entry: DiaryEntry,
    isOverdue: Boolean,
    isFocused: Boolean = false,
    currencySymbol: String,
    viewerDeviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    onToggleComplete: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onViewPhoto: () -> Unit = {}
) {
    val bgColor = when {
        isFocused -> adaptiveBrandContainer()
        entry.isCompleted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
        isOverdue -> adaptiveDangerContainer()
        entry.isReminderEnabled -> adaptiveWarningContainer().copy(alpha = 0.55f)
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("diary_card_${entry.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(
            width = if (isFocused) 2.25.dp else 1.dp,
            color = when {
                isFocused -> EmeraldProfit
                isOverdue -> CrimsonLoss.copy(alpha = 0.5f)
                entry.priority == DiaryEntry.PRIORITY_HIGH && !entry.isCompleted -> adaptiveBrandAccent().copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = if (isFocused) 4.dp else if (entry.isCompleted) 0.dp else 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    IconButton(
                        onClick = onToggleComplete,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("diary_toggle_${entry.id}")
                    ) {
                        Icon(
                            imageVector = if (entry.isCompleted) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = "Mark Complete",
                            tint = if (entry.isCompleted) EmeraldProfit else adaptiveBrandAccent()
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            textDecoration = if (entry.isCompleted) TextDecoration.LineThrough else TextDecoration.None
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = adaptiveBrandContainer()
                            ) {
                                Text(
                                    text = entry.category,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent(),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (entry.priority == DiaryEntry.PRIORITY_HIGH && !entry.isCompleted) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = adaptiveDangerContainer()
                                ) {
                                    Text(
                                        text = "⚡ Urgent",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveDangerText(),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (entry.amount > 0.0) {
                        Text(
                            text = formatCurrency(entry.amount, currencySymbol),
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 14.sp,
                            color = adaptiveBrandAccent(),
                            modifier = Modifier.padding(end = 4.dp)
                        )
                    }
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("diary_edit_${entry.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Note", tint = adaptiveBrandAccent(), modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(36.dp)
                            .testTag("diary_delete_${entry.id}")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Note", tint = CrimsonLoss, modifier = Modifier.size(18.dp))
                    }
                }
            }

            if (entry.content.isNotBlank()) {
                Text(
                    text = entry.content,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (entry.partyName.isNotBlank()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(14.dp), tint = adaptiveSecondaryText())
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Party: ${entry.partyName}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = adaptiveSecondaryText()
                    )
                }
            }

            if (entry.attachmentUri.isNotBlank()) {
                ReceiptPhotoThumbnailBadge(
                    photoPath = entry.attachmentUri,
                    onClick = onViewPhoto
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (entry.isReminderEnabled && entry.reminderTimestamp != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isOverdue) Icons.Default.NotificationsActive else Icons.Default.Alarm,
                            contentDescription = null,
                            modifier = Modifier.size(14.dp),
                            tint = if (isOverdue) adaptiveDangerText() else adaptiveWarningText()
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = (if (isOverdue) "🔔 Reminder Due: " else "⏰ Remind: ") + formatDateTime(entry.reminderTimestamp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isOverdue) adaptiveDangerText() else adaptiveWarningText()
                        )
                    }
                } else {
                    Text(
                        text = "📝 Noted: ${formatDateTime(entry.entryTimestamp)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = adaptiveSecondaryText()
                    )
                }
            }
            if (entry.createdByUserName.isNotBlank() || entry.createdByGmail.isNotBlank() || entry.createdByDeviceModel.isNotBlank() || entry.createdByDeviceName.isNotBlank()) {
                val actorIsPrimary = entry.createdByDeviceId.startsWith("dev_primary") ||
                    (entry.createdByDeviceId.isBlank() && entry.createdByDeviceName.contains("Admin", ignoreCase = true))
                val prov = DeleterAuditFormatter.formatProvenanceSummary(
                    userName = entry.createdByUserName,
                    gmail = entry.createdByGmail,
                    deviceModel = entry.createdByDeviceModel,
                    fallbackLabel = entry.createdByDeviceName,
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
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddEditDiaryDialog(
    initialEntry: DiaryEntry?,
    parties: List<CustomerParty>,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (
        title: String,
        content: String,
        category: String,
        amount: Double,
        party: CustomerParty?,
        entryTs: Long,
        reminderEnabled: Boolean,
        reminderTs: Long?,
        priority: String,
        attachmentUri: String
    ) -> Unit
) {
    val defaultRemTime = remember {
        Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 2) }.timeInMillis
    }

    var title by remember(initialEntry) { mutableStateOf(initialEntry?.title ?: "") }
    var content by remember(initialEntry) { mutableStateOf(initialEntry?.content ?: "") }
    var category by remember(initialEntry) { mutableStateOf(initialEntry?.category ?: DiaryEntry.CATEGORY_REMINDER) }
    var amountExpr by remember(initialEntry) {
        mutableStateOf(
            if (initialEntry != null && initialEntry.amount > 0.0) ExpressionCalculator.formatCompact(initialEntry.amount)
            else ""
        )
    }
    var selectedParty by remember(initialEntry, parties) {
        mutableStateOf(parties.find { it.id == initialEntry?.partyId })
    }
    var showPartySelector by remember { mutableStateOf(false) }
    var entryTimestamp by remember(initialEntry) { mutableStateOf(initialEntry?.entryTimestamp ?: System.currentTimeMillis()) }
    var isReminderEnabled by remember(initialEntry) { mutableStateOf(initialEntry?.isReminderEnabled ?: true) }
    var reminderTimestamp by remember(initialEntry) {
        mutableStateOf(initialEntry?.reminderTimestamp ?: defaultRemTime)
    }
    var priority by remember(initialEntry) { mutableStateOf(initialEntry?.priority ?: DiaryEntry.PRIORITY_NORMAL) }
    var attachmentUri by remember(initialEntry) { mutableStateOf(initialEntry?.attachmentUri ?: "") }

    ResponsiveMobileFormDialog(
        title = if (initialEntry == null) "📓 نیا ڈائری نوٹ / ریمائنڈر" else "✏️ ڈائری نوٹ میں ترمیم",
        subtitle = "Notes, payment follow-ups, reminder alerts & photos",
        onDismiss = onDismiss,
        confirmText = if (initialEntry == null) "Save Note" else "Update Note",
        confirmColor = NavyPrimary,
        confirmTestTag = "save_diary_button",
        onConfirm = {
            if (title.isNotBlank()) {
                val amt = ExpressionCalculator.evaluate(amountExpr) ?: 0.0
                onSave(
                    title,
                    content,
                    category,
                    amt,
                    selectedParty,
                    entryTimestamp,
                    isReminderEnabled,
                    if (isReminderEnabled) reminderTimestamp else null,
                    priority,
                    attachmentUri
                )
            }
        }
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title / عنوان (e.g. Call Ali for payment) *") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("diary_title_input")
        )

        OutlinedTextField(
            value = content,
            onValueChange = { content = it },
            label = { Text("Details / نوٹ (Optional)") },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        Text("Category:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val cats = listOf(
                DiaryEntry.CATEGORY_REMINDER to "⏰ Reminder",
                DiaryEntry.CATEGORY_RECOVERY to "💰 Payment Recovery",
                DiaryEntry.CATEGORY_ORDER to "📦 Supplier Order",
                DiaryEntry.CATEGORY_NOTE to "📝 General Note"
            )
            cats.forEach { (key, lbl) ->
                FilterChip(
                    selected = category == key,
                    onClick = { category = key },
                    label = { Text(lbl, fontSize = 11.sp) }
                )
            }
        }

        CalculatorAmountField(
            expression = amountExpr,
            onExpressionChange = { amountExpr = it },
            currencySymbol = currencySymbol,
            label = "Optional Amount ($currencySymbol) e.g. 12+24",
            placeholder = "0",
            testTag = "diary_amount_calc"
        )

        // Link Party
        OutlinedButton(
            onClick = { showPartySelector = !showPartySelector },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(selectedParty?.let { "Linked Party: ${it.name}" } ?: "Link Customer / Supplier (Optional)")
        }

        if (showPartySelector && parties.isNotEmpty()) {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(8.dp)) {
                    TextButton(
                        onClick = { selectedParty = null; showPartySelector = false },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("No Party / Clear", color = CrimsonLoss)
                    }
                    parties.take(8).forEach { p ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedParty = p; showPartySelector = false }
                                .padding(vertical = 6.dp, horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(p.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(formatCurrency(p.currentBalance, currencySymbol), fontSize = 12.sp, color = adaptiveSecondaryText())
                        }
                    }
                }
            }
        }

        HorizontalDivider()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("🔔 Set Reminder Alert", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Notification will pop up at selected time", fontSize = 11.sp, color = adaptiveSecondaryText())
            }
            Switch(
                checked = isReminderEnabled,
                onCheckedChange = { isReminderEnabled = it }
            )
        }

        if (isReminderEnabled) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                FilterChip(
                    selected = false,
                    onClick = {
                        reminderTimestamp = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 2) }.timeInMillis
                    },
                    label = { Text("+2 Hours", fontSize = 11.sp) }
                )
                FilterChip(
                    selected = false,
                    onClick = {
                        reminderTimestamp = Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 10)
                            set(Calendar.MINUTE, 0)
                        }.timeInMillis
                    },
                    label = { Text("Tomorrow 10 AM", fontSize = 11.sp) }
                )
            }
            EntryDateTimePickerField(
                timestamp = reminderTimestamp,
                onTimestampChanged = { reminderTimestamp = it },
                label = "Reminder Date & Time"
            )
        } else {
            EntryDateTimePickerField(
                timestamp = entryTimestamp,
                onTimestampChanged = { entryTimestamp = it },
                label = "Note Date & Time"
            )
        }

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = priority == DiaryEntry.PRIORITY_NORMAL,
                onClick = { priority = DiaryEntry.PRIORITY_NORMAL },
                label = { Text("Normal", fontSize = 11.sp) }
            )
            FilterChip(
                selected = priority == DiaryEntry.PRIORITY_HIGH,
                onClick = { priority = DiaryEntry.PRIORITY_HIGH },
                label = { Text("⚡ High Priority", fontSize = 11.sp) }
            )
        }

        ReceiptPhotoAttachmentField(
            photoPath = attachmentUri,
            onPhotoPathChanged = { attachmentUri = it },
            label = "Attach Parchi / Photo Note (تصویر منسلک کریں)"
        )
    }
}
