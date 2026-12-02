package com.example.ui.components

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.util.ExpressionCalculator
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun formatCurrency(amount: Double, symbol: String = "Rs"): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        maximumFractionDigits = 2
        minimumFractionDigits = 0
    }
    return "$symbol ${formatter.format(amount)}"
}

fun formatDateTime(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd-MM-yyyy, hh:mm a", Locale.US)
    return sdf.format(Date(timestamp))
}

fun formatDateOnly(timestamp: Long): String {
    val sdf = SimpleDateFormat("dd-MM-yyyy", Locale.US)
    return sdf.format(Date(timestamp))
}

fun formatTimeOnly(timestamp: Long): String {
    val sdf = SimpleDateFormat("hh:mm a", Locale.US)
    return sdf.format(Date(timestamp))
}

fun openWhatsAppMessage(context: Context, phone: String, message: String) {
    val digitsOnly = phone.filter { it.isDigit() }
    val normalizedPhone = when {
        digitsOnly.startsWith("00") && digitsOnly.length > 4 -> digitsOnly.drop(2)
        digitsOnly.startsWith("03") && digitsOnly.length == 11 -> "92" + digitsOnly.drop(1)
        digitsOnly.startsWith("3") && digitsOnly.length == 10 -> "92$digitsOnly"
        else -> digitsOnly
    }
    try {
        val url = if (normalizedPhone.isNotBlank()) {
            "https://api.whatsapp.com/send?phone=$normalizedPhone&text=${Uri.encode(message)}"
        } else {
            "https://api.whatsapp.com/send?text=${Uri.encode(message)}"
        }
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
        context.startActivity(intent)
    } catch (e: Exception) {
        // Fallback to generic share intent if WhatsApp is not installed
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Bill / Khata via"))
        } catch (ex: Exception) {
            Toast.makeText(context, "Could not open WhatsApp", Toast.LENGTH_SHORT).show()
        }
    }
}

fun openSmsMessage(context: Context, phone: String, message: String) {
    val cleanTarget = phone.trim().filter { it.isDigit() || it == '+' }
    try {
        val smsUri = if (cleanTarget.isNotBlank()) {
            Uri.parse("smsto:${Uri.encode(cleanTarget)}")
        } else {
            Uri.parse("smsto:")
        }
        val intent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", message)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, message)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Send Payment Reminder SMS"))
        } catch (_: Exception) {
            Toast.makeText(context, "Device SMS app could not be opened", Toast.LENGTH_SHORT).show()
        }
    }
}

fun openDialer(context: Context, phone: String) {
    try {
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
        context.startActivity(intent)
    } catch (e: Exception) {
        Toast.makeText(context, "Unable to launch dialer", Toast.LENGTH_SHORT).show()
    }
}

/**
 * Zero-permission system contact picker (Play-policy compliant).
 * Returns a trigger lambda that launches Android's contact phone picker and invokes [onContactPicked].
 */
@Composable
fun rememberPhoneContactPicker(
    onContactPicked: (name: String, phone: String) -> Unit
): () -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val contactUri = result.data?.data
            if (contactUri != null) {
                try {
                    val projection = arrayOf(
                        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                        ContactsContract.CommonDataKinds.Phone.NUMBER
                    )
                    context.contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                            val phoneIdx = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                            val pickedName = if (nameIdx >= 0) cursor.getString(nameIdx).orEmpty() else ""
                            val pickedPhone = if (phoneIdx >= 0) cursor.getString(phoneIdx).orEmpty().replace("\\s+".toRegex(), " ").trim() else ""
                            onContactPicked(pickedName.trim(), pickedPhone)
                        }
                    }
                } catch (e: Exception) {
                    Toast.makeText(context, "Unable to read selected contact", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
    return {
        try {
            val intent = Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
            launcher.launch(intent)
        } catch (e: Exception) {
            Toast.makeText(context, "No Contacts app available on device", Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun MetricStatCard(
    title: String,
    value: String,
    subtitle: String? = null,
    icon: ImageVector,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(
            width = 1.25.dp,
            color = if (LocalIsDarkTheme.current) {
                adaptiveBrandBorder().copy(alpha = 0.6f)
            } else {
                accentColor.copy(alpha = 0.35f)
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accentColor,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = 20.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle != null) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = accentColor,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
fun VyaparSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search...",
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val metrics = LocalAppDisplayMetrics.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
        border = BorderStroke(
            width = 1.dp,
            color = if (isDark) BrandGoldDark.copy(alpha = 0.50f) else Color(0xFFCBD5E1)
        ),
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = metrics.searchBarHeightDp.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = "Search Icon",
                tint = adaptiveBrandAccent(),
                modifier = Modifier.size(metrics.searchBarIconDp.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        fontSize = metrics.searchBarTextSp.sp,
                        color = adaptiveSecondaryText(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = metrics.searchBarTextSp.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(adaptiveBrandAccent()),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("search_input_field")
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size((metrics.searchBarIconDp + 8f).dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear Search",
                        tint = adaptiveSecondaryText(),
                        modifier = Modifier.size(metrics.searchBarIconDp.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(36.dp),
                tint = MaterialTheme.colorScheme.primary
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
fun EntryDateTimePickerField(
    timestamp: Long,
    onTimestampChanged: (Long) -> Unit,
    label: String = "Entry Date & Time",
    modifier: Modifier = Modifier
) {
    var showDialog by remember { mutableStateOf(false) }

    val cal = remember(timestamp) {
        Calendar.getInstance().apply { timeInMillis = timestamp }
    }

    val displayString = remember(timestamp) {
        val sdf = SimpleDateFormat("dd-MM-yyyy, hh:mm a", Locale.US)
        sdf.format(Date(timestamp))
    }

    val isNow = remember(timestamp) {
        Math.abs(System.currentTimeMillis() - timestamp) < 60000L // within 1 minute
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Quick reset to current time
            if (!isNow) {
                TextButton(
                    onClick = { onTimestampChanged(System.currentTimeMillis()) },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                ) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Set to Right Now", fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // Clickable Date/Time Box
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                .clickable { showDialog = true }
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.CalendarMonth,
                    contentDescription = null,
                    tint = adaptiveBrandAccent(),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = displayString,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (isNow) "Current Time (Default)" else "Custom Date/Time Selected",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isNow) adaptiveSuccessText() else adaptiveBrandAccent()
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(adaptiveBrandContainer())
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text("Change", style = MaterialTheme.typography.labelSmall, color = adaptiveBrandAccent(), fontWeight = FontWeight.Bold)
            }
        }

        // Quick Preset Chips (FlowRow wraps cleanly across all screen widths & font scales)
        Spacer(modifier = Modifier.height(6.dp))
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = isNow,
                onClick = { onTimestampChanged(System.currentTimeMillis()) },
                label = { Text("⏱️ Right Now", fontSize = 11.sp) }
            )
            FilterChip(
                selected = false,
                onClick = {
                    val yesterday = Calendar.getInstance().apply {
                        add(Calendar.DAY_OF_YEAR, -1)
                    }.timeInMillis
                    onTimestampChanged(yesterday)
                },
                label = { Text("🗓️ Yesterday", fontSize = 11.sp) }
            )
            FilterChip(
                selected = !isNow,
                onClick = { showDialog = true },
                label = { Text("✏️ Custom Date...", fontSize = 11.sp) }
            )
        }
    }

    if (showDialog) {
        DateTimePickerCustomDialog(
            initialTimestamp = timestamp,
            onDismiss = { showDialog = false },
            onConfirm = { newTimestamp ->
                onTimestampChanged(newTimestamp)
                showDialog = false
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerCustomDialog(
    initialTimestamp: Long,
    onDismiss: () -> Unit,
    onConfirm: (Long) -> Unit
) {
    val initialCal = remember(initialTimestamp) {
        Calendar.getInstance().apply { timeInMillis = initialTimestamp }
    }
    var selectedYear by remember(initialTimestamp) { mutableStateOf(initialCal.get(Calendar.YEAR)) }
    var selectedMonth by remember(initialTimestamp) { mutableStateOf(initialCal.get(Calendar.MONTH)) }
    var selectedDay by remember(initialTimestamp) { mutableStateOf(initialCal.get(Calendar.DAY_OF_MONTH)) }
    var selectedHour by remember(initialTimestamp) { mutableStateOf(initialCal.get(Calendar.HOUR_OF_DAY)) }
    var selectedMinute by remember(initialTimestamp) { mutableStateOf(initialCal.get(Calendar.MINUTE)) }

    var showCalendarPicker by remember { mutableStateOf(true) }
    var showClockPicker by remember { mutableStateOf(false) }

    val formattedDate = remember(selectedYear, selectedMonth, selectedDay) {
        val c = Calendar.getInstance().apply {
            set(selectedYear, selectedMonth, selectedDay, 12, 0, 0)
        }
        SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(c.time)
    }
    val formattedTime = remember(selectedHour, selectedMinute) {
        val c = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, selectedHour)
            set(Calendar.MINUTE, selectedMinute)
        }
        SimpleDateFormat("hh:mm a", Locale.US).format(c.time)
    }

    if (showCalendarPicker) {
        val utcMidnightInitial = remember(selectedYear, selectedMonth, selectedDay) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(selectedYear, selectedMonth, selectedDay, 0, 0, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = utcMidnightInitial)
        DatePickerDialog(
            onDismissRequest = {
                showCalendarPicker = false
                onDismiss()
            },
            confirmButton = {
                Button(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = millis
                            }
                            selectedYear = utc.get(Calendar.YEAR)
                            selectedMonth = utc.get(Calendar.MONTH)
                            selectedDay = utc.get(Calendar.DAY_OF_MONTH)
                        }
                        showCalendarPicker = false
                        showClockPicker = true
                    },
                    modifier = Modifier.testTag("m3_date_picker_next_button")
                ) {
                    Text("Next: Select Time")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            datePickerState.selectedDateMillis?.let { millis ->
                                val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                    timeInMillis = millis
                                }
                                selectedYear = utc.get(Calendar.YEAR)
                                selectedMonth = utc.get(Calendar.MONTH)
                                selectedDay = utc.get(Calendar.DAY_OF_MONTH)
                            }
                            val resultCal = Calendar.getInstance().apply {
                                set(selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute, 0)
                                set(Calendar.MILLISECOND, 0)
                            }
                            showCalendarPicker = false
                            onConfirm(resultCal.timeInMillis)
                        }
                    ) {
                        Text("Done")
                    }
                    TextButton(onClick = {
                        showCalendarPicker = false
                        onDismiss()
                    }) {
                        Text("Cancel")
                    }
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    } else if (showClockPicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = selectedHour,
            initialMinute = selectedMinute,
            is24Hour = false
        )
        var useKeyboardInput by remember { mutableStateOf(false) }

        Dialog(
            onDismissRequest = {
                showClockPicker = false
                onDismiss()
            },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .padding(horizontal = 16.dp)
                    .widthIn(max = 380.dp)
                    .fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Select Time",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = formattedDate,
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveBrandAccent()
                            )
                        }
                        IconButton(onClick = { useKeyboardInput = !useKeyboardInput }) {
                            Icon(
                                imageVector = if (useKeyboardInput) Icons.Default.Schedule else Icons.Default.Keyboard,
                                contentDescription = if (useKeyboardInput) "Switch to Clock Dial" else "Switch to Keyboard Input"
                            )
                        }
                    }

                    if (useKeyboardInput) {
                        TimeInput(state = timePickerState)
                    } else {
                        TimePicker(state = timePickerState)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = {
                            showClockPicker = false
                            showCalendarPicker = true
                        }) {
                            Text("Change Date")
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = {
                                showClockPicker = false
                                onDismiss()
                            }) {
                                Text("Cancel")
                            }
                            Button(
                                onClick = {
                                    selectedHour = timePickerState.hour
                                    selectedMinute = timePickerState.minute
                                    val resultCal = Calendar.getInstance().apply {
                                        set(selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute, 0)
                                        set(Calendar.MILLISECOND, 0)
                                    }
                                    showClockPicker = false
                                    onConfirm(resultCal.timeInMillis)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                modifier = Modifier.testTag("m3_time_picker_confirm_button")
                            ) {
                                Text("OK", color = Color.White, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    } else {
        ResponsiveMobileFormDialog(
            title = "Entry Date & Time",
            subtitle = "$formattedDate • $formattedTime",
            onDismiss = onDismiss,
            confirmText = "Confirm",
            onConfirm = {
                val resultCal = Calendar.getInstance().apply {
                    set(selectedYear, selectedMonth, selectedDay, selectedHour, selectedMinute, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                onConfirm(resultCal.timeInMillis)
            }
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showCalendarPicker = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(formattedDate, fontSize = 12.sp)
                }
                OutlinedButton(onClick = { showClockPicker = true }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.AccessTime, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(formattedTime, fontSize = 12.sp)
                }
            }
        }
    }
}

/**
 * Mobile-native adaptive dialog frame that scales gracefully with any display width and user font size,
 * keeping its header and action buttons fixed while the form body scrolls smoothly inside the frame.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ResponsiveMobileFormDialog(
    title: String,
    subtitle: String? = null,
    onDismiss: () -> Unit,
    confirmText: String? = "Save",
    confirmEnabled: Boolean = true,
    confirmColor: Color = NavyPrimary,
    dismissText: String = "Cancel",
    confirmTestTag: String? = null,
    onConfirm: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val safeMaxHeight = (maxHeight * 0.90f).coerceAtLeast(300.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .heightIn(max = safeMaxHeight),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Fixed Header Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider()

                    // Scrollable Form Body
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    HorizontalDivider()

                    // Wrapping Action Footer (Never clips buttons at high font scales)
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(dismissText, fontWeight = FontWeight.SemiBold)
                        }
                        if (confirmText != null && onConfirm != null) {
                            Button(
                                onClick = onConfirm,
                                enabled = confirmEnabled,
                                colors = ButtonDefaults.buttonColors(containerColor = confirmColor),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 48.dp)
                                    .let { mod -> if (confirmTestTag != null) mod.testTag(confirmTestTag) else mod }
                            ) {
                                Text(confirmText, color = Color.White, fontWeight = FontWeight.Bold)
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
fun ResponsiveMobileFormDialog(
    onDismissRequest: () -> Unit,
    title: String,
    subtitle: String? = null,
    headerIcon: ImageVector? = null,
    confirmButton: (@Composable () -> Unit)? = null,
    dismissButton: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            contentAlignment = Alignment.Center
        ) {
            val safeMaxHeight = (maxHeight * 0.90f).coerceAtLeast(300.dp)
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 500.dp)
                    .heightIn(max = safeMaxHeight),
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (headerIcon != null) {
                            Icon(
                                imageVector = headerIcon,
                                contentDescription = null,
                                tint = NavyPrimary,
                                modifier = Modifier
                                    .padding(end = 10.dp)
                                    .size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!subtitle.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismissRequest,
                            modifier = Modifier.defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider()

                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        content = content
                    )

                    if (confirmButton != null || dismissButton != null) {
                        HorizontalDivider()
                        FlowRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            dismissButton?.invoke()
                            confirmButton?.invoke()
                        }
                    }
                }
            }
        }
    }
}

/**
 * IPKbizpro Built-In Calculator Amount Input:
 * - Automatically hides the Android soft text keyboard when focused/tapped and opens the built-in
 *   calculator keypad (AC, M+, M-, backspace, %, ÷, ×, -, +, =, Enter).
 * - Shows live math preview (e.g. "55x6 = Rs 330" or "100+10% = Rs 110") and Memory Recall badge.
 */
@Composable
fun CalculatorAmountField(
    expression: String,
    onExpressionChange: (String) -> Unit,
    currencySymbol: String,
    label: String = "Amount / Rs (e.g. 55x6 or 12+24)",
    placeholder: String = "Tap for calculator (e.g. 55x6)",
    showKeypadInitially: Boolean = false,
    autoOpenOnTap: Boolean = true,
    showKeypadOverride: Boolean? = null,
    onShowKeypadChange: ((Boolean) -> Unit)? = null,
    renderInlineKeypad: Boolean = true,
    onEnterPressed: (() -> Unit)? = null,
    testTag: String = "calculator_amount_input",
    modifier: Modifier = Modifier
) {
    var internalShowKeypad by remember { mutableStateOf(showKeypadInitially) }
    var internalMemoryValue by remember { mutableDoubleStateOf(0.0) }
    val showKeypad = showKeypadOverride ?: internalShowKeypad
    val setShowKeypad: (Boolean) -> Unit = { visible ->
        if (onShowKeypadChange != null) onShowKeypadChange(visible)
        else internalShowKeypad = visible
    }

    val keyboardController = LocalSoftwareKeyboardController.current
    val interactionSource = remember { MutableInteractionSource() }

    val evaluated = remember(expression) { ExpressionCalculator.evaluate(expression) }
    val qtyRate = remember(expression) { ExpressionCalculator.extractQtyAndRate(expression) }
    val hasOp = remember(expression) { ExpressionCalculator.hasOperator(expression) }

    LaunchedEffect(interactionSource, autoOpenOnTap) {
        if (!autoOpenOnTap) return@LaunchedEffect
        interactionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                keyboardController?.hide()
                setShowKeypad(true)
            }
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = expression,
            onValueChange = { next ->
                val filtered = next.filter { ch ->
                    ch in '0'..'9' || ch in listOf('.', '+', '-', '*', 'x', 'X', '×', '/', '÷', '%', '(', ')', ' ')
                }
                onExpressionChange(filtered)
            },
            readOnly = autoOpenOnTap,
            interactionSource = interactionSource,
            label = { Text(label) },
            placeholder = { Text(placeholder) },
            prefix = {
                Text(
                    text = "$currencySymbol ",
                    fontWeight = FontWeight.Bold,
                    color = adaptiveBrandAccent()
                )
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            trailingIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (expression.isNotEmpty()) {
                        IconButton(
                            onClick = { onExpressionChange("") },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                        }
                    }
                    IconButton(
                        onClick = {
                            keyboardController?.hide()
                            setShowKeypad(!showKeypad)
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("${testTag}_keypad_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Calculate,
                            contentDescription = "Toggle Calculator Keypad",
                            tint = if (showKeypad) adaptiveBrandAccent() else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focusState ->
                    if (focusState.isFocused && autoOpenOnTap) {
                        keyboardController?.hide()
                        setShowKeypad(true)
                    }
                }
                .testTag(testTag)
        )

        if (expression.isNotBlank() || internalMemoryValue != 0.0) {
            Spacer(modifier = Modifier.height(6.dp))
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                color = if (evaluated != null) adaptiveSuccessContainer() else adaptiveBrandContainer(),
                border = BorderStroke(
                    1.dp,
                    (if (evaluated != null) adaptiveSuccessText() else adaptiveBrandAccent()).copy(alpha = 0.3f)
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        if (qtyRate != null && evaluated != null) {
                            Text(
                                text = "🧮 ${qtyRate.first} qty × ${formatCurrency(qtyRate.second, currencySymbol)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSuccessText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        } else if (hasOp && evaluated != null) {
                            Text(
                                text = "🧮 $expression = ${ExpressionCalculator.formatCompact(evaluated)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSuccessText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (expression.isNotBlank()) {
                            Text(
                                text = if (evaluated != null) {
                                    "Total: = ${formatCurrency(evaluated, currencySymbol)}"
                                } else {
                                    "حساب مکمل کریں (Complete expression...)"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (evaluated != null) adaptiveSuccessText() else adaptiveBrandAccent(),
                                modifier = Modifier.testTag("${testTag}_live_total")
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (internalMemoryValue != 0.0) {
                            TextButton(
                                onClick = {
                                    val memStr = ExpressionCalculator.formatCompact(internalMemoryValue)
                                    onExpressionChange(if (expression.isBlank()) memStr else "$expression$memStr")
                                },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text("M: ${ExpressionCalculator.formatCompact(internalMemoryValue)}", fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        if (hasOp && evaluated != null) {
                            TextButton(
                                onClick = { onExpressionChange(ExpressionCalculator.formatCompact(evaluated)) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("= Set", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        if (renderInlineKeypad && showKeypad) {
            Spacer(modifier = Modifier.height(8.dp))
            CalculatorKeypadPanel(
                expression = expression,
                onExpressionChange = onExpressionChange,
                memoryValue = internalMemoryValue,
                onMemoryChange = { internalMemoryValue = it },
                onEnterPressed = {
                    setShowKeypad(false)
                    onEnterPressed?.invoke()
                },
                testTag = testTag
            )
        }
    }
}

@Composable
fun CalculatorKeypadPanel(
    expression: String,
    onExpressionChange: (String) -> Unit,
    memoryValue: Double = 0.0,
    onMemoryChange: (Double) -> Unit = {},
    onEnterPressed: () -> Unit = {},
    testTag: String = "calculator_amount_input",
    modifier: Modifier = Modifier
) {
    val evaluated = remember(expression) { ExpressionCalculator.evaluate(expression) }
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("${testTag}_keypad"),
        shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp, bottomStart = 12.dp, bottomEnd = 12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            val rows = listOf(
                listOf("AC", "M+", "M-", "⌫"),
                listOf("7", "8", "9", "÷"),
                listOf("4", "5", "6", "×"),
                listOf("1", "2", "3", "-"),
                listOf("%", "0", ".", "+"),
                listOf("=", "Enter")
            )
            rows.forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    rowKeys.forEach { key ->
                        val isEquals = key == "="
                        val isEnter = key == "Enter"
                        val isOp = key in listOf("+", "-", "×", "÷", "%")
                        val isClear = key == "AC" || key == "⌫"
                        val isMem = key == "M+" || key == "M-"
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(42.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    when (key) {
                                        "AC" -> onExpressionChange("")
                                        "⌫" -> if (expression.isNotEmpty()) onExpressionChange(expression.dropLast(1))
                                        "M+" -> evaluated?.let { onMemoryChange(memoryValue + it) }
                                        "M-" -> evaluated?.let { onMemoryChange(memoryValue - it) }
                                        "=" -> evaluated?.let { onExpressionChange(ExpressionCalculator.formatCompact(it)) }
                                        "Enter" -> {
                                            evaluated?.let { onExpressionChange(ExpressionCalculator.formatCompact(it)) }
                                            onEnterPressed()
                                        }
                                        "×" -> onExpressionChange("${expression}x")
                                        "÷" -> onExpressionChange("${expression}/")
                                        else -> onExpressionChange("$expression$key")
                                    }
                                }
                                .testTag("${testTag}_key_$key"),
                            color = when {
                                isEnter -> adaptiveBrandAccent()
                                isEquals -> EmeraldProfit
                                isClear -> adaptiveBrandContainer()
                                isMem -> MaterialTheme.colorScheme.secondaryContainer
                                isOp -> NavyPrimary
                                else -> MaterialTheme.colorScheme.surface
                            },
                            shape = RoundedCornerShape(10.dp),
                            shadowElevation = 1.dp
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (key == "Enter") "✓ Enter" else key,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    textAlign = TextAlign.Center,
                                    color = when {
                                        isEnter || isEquals || isOp -> Color.White
                                        isClear -> adaptiveBrandAccent()
                                        isMem -> MaterialTheme.colorScheme.onSecondaryContainer
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


