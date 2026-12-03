package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BusinessStockCatalog
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.entity.BusinessProfile
import com.example.ui.VyaparViewModel
import androidx.compose.foundation.BorderStroke
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText

fun switchableBusinessesForDevice(
    businesses: List<BusinessProfile>,
    deviceAuth: DeviceAuthInfo
): List<BusinessProfile> {
    val activeList = businesses.filter { !it.isDeleted && !it.isArchived }
    if (deviceAuth.isPrimaryAdmin && deviceAuth.linkedBusinessSyncIds.isEmpty()) {
        // Case 3: Pure Admin (without linked external shops) NEVER displays or imports a 2nd device's private profiles
        val adminOwn = activeList.filter { biz ->
            val creator = biz.createdByDeviceId.trim()
            val isLinkedExternal = biz.syncId.isNotBlank() && biz.syncId in deviceAuth.linkedBusinessSyncIds
            val isCounterPrivate = creator.startsWith("dev_counter") && creator != deviceAuth.deviceId.trim()
            !isLinkedExternal && !isCounterPrivate
        }
        return if (adminOwn.size > 1) adminOwn else emptyList()
    }

    val myDevId = deviceAuth.deviceId.trim()
    val ownDevId = deviceAuth.ownDeviceId.trim()
    val ownBusinesses = activeList.filter { biz ->
        val creator = biz.createdByDeviceId.trim()
        val isLinkedExternal = biz.syncId.isNotBlank() && biz.syncId in deviceAuth.linkedBusinessSyncIds
        !isLinkedExternal && (
            (ownDevId.isNotBlank() && creator == ownDevId) ||
                (myDevId.isNotBlank() && creator == myDevId) ||
                (deviceAuth.hasOwnMainAccount && creator.isBlank())
            )
    }
    val linkedBusinesses = if (deviceAuth.linkedBusinessSyncIds.isNotEmpty()) {
        activeList.filter { it.syncId in deviceAuth.linkedBusinessSyncIds }
    } else {
        activeList.filter { it !in ownBusinesses }
    }

    // Case 2: Linked WITHOUT own account first and no manually created business -> keep single shared profile only
    if (!deviceAuth.hasOwnMainAccount && ownBusinesses.isEmpty()) {
        return emptyList()
    }

    // Case 1 (hasOwnMainAccount == true) or Case 2 where user manually added own business
    val combined = (ownBusinesses + linkedBusinesses).distinctBy { it.id }
    return if (combined.size > 1) combined else emptyList()
}

fun formatLinkedDeviceBanner(deviceAuth: DeviceAuthInfo): String {
    val label = deviceAuth.ownerName.trim().takeIf {
        it.isNotBlank() &&
            !it.equals("Counter Staff", ignoreCase = true) &&
            !it.equals("Staff", ignoreCase = true)
    } ?: deviceAuth.deviceName.trim().takeIf { it.isNotBlank() } ?: "a device"
    return "🔗 Linked with $label"
}

/**
 * Facebook-style Business Profile Hub:
 * Displays active business profile with avatar, details, edit button,
 * and Facebook-like profile switcher to switch between multiple business accounts.
 */
@Composable
fun BusinessSwitcherDialog(
    viewModel: VyaparViewModel,
    businesses: List<BusinessProfile>,
    activeBusinessId: Long,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val deviceAuth by viewModel.deviceAuth.collectAsStateWithLifecycle()
    val effectiveAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    var showCreateDialog by remember { mutableStateOf(false) }
    var editingBusiness by remember { mutableStateOf<BusinessProfile?>(null) }
    var deletingBusinessId by remember { mutableStateOf<Long?>(null) }

    val switchableList = remember(businesses, deviceAuth) {
        switchableBusinessesForDevice(businesses, deviceAuth)
    }
    val activeBiz = businesses.find { it.id == activeBusinessId } ?: businesses.firstOrNull()

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp)
                .testTag("facebook_style_business_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // ==========================================
                // 1. FACEBOOK-STYLE COVER & PROFILE HEADER
                // ==========================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(80.dp)
                        .background(
                            Brush.horizontalGradient(
                                colors = listOf(NavyPrimary, Color(0xFF1E40AF), Color(0xFF0F766E))
                            )
                        )
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "IPKbizpro ERP",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Box(
                                modifier = Modifier
                                    .background(Color.White.copy(alpha = 0.2f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    text = when {
                                        effectiveAuth.isPrimaryAdmin && deviceAuth.linkedBusinessSyncIds.isNotEmpty() -> "My Profile (Main Admin)"
                                        effectiveAuth.isPrimaryAdmin && switchableList.size > 1 -> "Multi-Store Profiles"
                                        effectiveAuth.isPrimaryAdmin -> "Primary Profile"
                                        else -> formatLinkedDeviceBanner(effectiveAuth)
                                    },
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(32.dp)
                                .background(Color.Black.copy(alpha = 0.25f), CircleShape)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Profile Avatar & Identity Card
                if (activeBiz != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 10.dp)
                        ) {
                            // Avatar Circle with Business Initial
                            val initial = activeBiz.name.trim().take(1).uppercase()
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(NavyPrimary)
                                    .border(2.5.dp, Color(0xFFFBBF24), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = initial.ifEmpty { "B" },
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 24.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = activeBiz.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Icon(
                                        Icons.Default.Verified,
                                        contentDescription = "Active Profile",
                                        tint = adaptiveSuccessText(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                val canExposeActiveBizAdmin = DeviceRegistrationManager.canDeviceManageBusiness(activeBiz, deviceAuth)
                                if (canExposeActiveBizAdmin) {
                                    Text(
                                        text = "${activeBiz.businessType} • مالک: ${activeBiz.ownerName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                    Text(
                                        text = "📞 ${activeBiz.phone.ifEmpty { "رابطہ نمبر درج نہیں" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = adaptiveSecondaryText()
                                    )
                                } else {
                                    Text(
                                        text = "${activeBiz.businessType} • ${formatLinkedDeviceBanner(effectiveAuth)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                    Text(
                                        text = "🔒 مین ایڈمن کا نام اور ذاتی نمبر خفیہ ہے",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Active Business Specs Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer())
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("📍 پتہ: ${activeBiz.address}", fontSize = 11.sp, color = adaptiveSuccessText(), maxLines = 1)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("💰 کرنسی: ${activeBiz.currencySymbol}", fontSize = 11.sp, color = adaptiveSuccessText(), fontWeight = FontWeight.Bold)
                                    Text("🧾 ٹیکس: ${if (activeBiz.isTaxEnabled) "${activeBiz.taxRatePercent}% GST" else "کوئی ٹیکس نہیں"}", fontSize = 11.sp, color = adaptiveSuccessText())
                                }
                                if (activeBiz.invoiceFooter.isNotEmpty()) {
                                    Text("📄 رسید فوٹر: ${activeBiz.invoiceFooter}", fontSize = 10.sp, color = adaptiveSecondaryText(), maxLines = 1)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Action Buttons: Edit This Profile & Add New Business
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (DeviceRegistrationManager.canDeviceManageBusiness(activeBiz, deviceAuth)) {
                                Button(
                                    onClick = { editingBusiness = activeBiz },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("edit_active_business_profile_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("پروفائل تبدیل کریں", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            if (effectiveAuth.canWriteData || deviceAuth.hasOwnMainAccount || deviceAuth.isPrimaryAdmin) {
                                OutlinedButton(
                                    onClick = { showCreateDialog = true },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(42.dp)
                                        .testTag("add_another_business_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("+ نیا کاروبار", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        if (!effectiveAuth.isPrimaryAdmin) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("linked_device_info_banner"),
                                shape = RoundedCornerShape(10.dp),
                                color = adaptiveBrandContainer(),
                                border = BorderStroke(1.dp, adaptiveBrandBorder())
                            ) {
                                Text(
                                    text = "${formatLinkedDeviceBanner(effectiveAuth)} • یہ منسلک بزنس پروفائل ہے؛ اس کا کھاتہ اور سیٹنگز آپ کی اپنی دکان سے مکمل الگ رہتی ہیں۔",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = adaptiveBrandAccent(),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }

                // ==========================================
                // 2. FACEBOOK-STYLE PROFILE SWITCHER SECTION
                // On linked secondary devices, only show if user added their own extra business(es),
                // and NEVER include Main Account synced businesses inside Switch Profile.
                // ==========================================
                if (switchableList.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                    Spacer(modifier = Modifier.height(10.dp))

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = adaptiveBrandAccent())
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Switch Profile (فیس بک کی طرح سوئچ کریں)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                            }
                            val hasDual = deviceAuth.hasOwnMainAccount && deviceAuth.linkedBusinessSyncIds.isNotEmpty()
                            Text(
                                text = if (hasDual) "${switchableList.size} Profiles (Own + Linked)" else "${switchableList.size} Profiles",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSecondaryText()
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            switchableList.forEach { biz ->
                            val isSelected = biz.id == activeBusinessId
                            val canManageCard = DeviceRegistrationManager.canDeviceManageBusiness(biz, deviceAuth)
                            val initial = biz.name.trim().take(1).uppercase().ifEmpty { "B" }

                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.switchBusiness(biz.id)
                                        Toast.makeText(context, "✅ Switched to profile: ${biz.name}", Toast.LENGTH_SHORT).show()
                                        onDismiss()
                                    }
                                    .testTag("switch_to_biz_${biz.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.outlinedCardColors(
                                    containerColor = if (isSelected) adaptiveSuccessContainer() else MaterialTheme.colorScheme.surface
                                ),
                                border = if (isSelected) BorderStroke(2.dp, EmeraldProfit) else BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                                .background(if (isSelected) EmeraldProfit else adaptiveBrandContainer()),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = initial,
                                                color = if (isSelected) Color.White else adaptiveBrandAccent(),
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 16.sp
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = biz.name,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp
                                                )
                                                Spacer(modifier = Modifier.width(5.dp))
                                                Box(
                                                    modifier = Modifier
                                                        .background(
                                                            if (canManageCard) adaptiveSuccessContainer() else adaptiveBrandContainer(),
                                                            RoundedCornerShape(4.dp)
                                                        )
                                                        .padding(horizontal = 5.dp, vertical = 1.dp)
                                                ) {
                                                    Text(
                                                        text = if (canManageCard) "👑 My Profile" else "🔗 Linked",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (canManageCard) adaptiveSuccessText() else adaptiveBrandAccent()
                                                    )
                                                }
                                                if (isSelected) {
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = "• Active",
                                                        fontSize = 10.sp,
                                                        color = adaptiveSuccessText(),
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            }
                                            Text(
                                                text = if (canManageCard) {
                                                    "${biz.businessType} • ${biz.phone.ifEmpty { "My Main Admin Shop" }}"
                                                } else {
                                                    "${biz.businessType} • منسلک کاروبار (Separate Workspace)"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = adaptiveSecondaryText()
                                            )
                                        }
                                    }

                                    if (canManageCard) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { editingBusiness = biz },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = "Edit Profile", tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                                            }
                                            if (switchableList.size > 1 && !isSelected) {
                                                IconButton(
                                                    onClick = { deletingBusinessId = biz.id },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Delete Profile", tint = CrimsonLoss, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    }
                }
            }
        }
    }

    // ==========================================
    // 3. EDIT BUSINESS PROFILE DIALOG
    // ==========================================
    if (editingBusiness != null) {
        EditBusinessProfileDialog(
            business = editingBusiness!!,
            onDismiss = { editingBusiness = null },
            onSave = { updated ->
                viewModel.updateBusiness(updated)
                // If the updated business was active, also refresh settings
                if (updated.id == activeBusinessId) {
                    val s = viewModel.settings.value.copy(
                        shopName = updated.name,
                        ownerName = updated.ownerName,
                        phone = updated.phone,
                        address = updated.address,
                        currencySymbol = updated.currencySymbol,
                        isTaxEnabled = updated.isTaxEnabled,
                        taxRatePercent = updated.taxRatePercent,
                        invoiceFooter = updated.invoiceFooter
                    )
                    viewModel.updateSettings(s)
                }
                editingBusiness = null
                Toast.makeText(context, "✅ کاروباری پروفائل کامیابی سے محفوظ ہو گئی!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ==========================================
    // 4. CREATE NEW BUSINESS PROFILE DIALOG
    // ==========================================
    if (showCreateDialog) {
        CreateNewBusinessDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { name, owner, phone, address, type, currency ->
                viewModel.createNewBusiness(name, owner, phone, address, type, currency)
                showCreateDialog = false
                Toast.makeText(context, "✅ نیا کاروبار کامیابی سے شامل ہو گیا!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // ==========================================
    // 5. DELETE BUSINESS CONFIRMATION
    // ==========================================
    if (deletingBusinessId != null) {
        val bizToDelete = businesses.find { it.id == deletingBusinessId }
        AlertDialog(
            onDismissRequest = { deletingBusinessId = null },
            title = { Text("کاروبار حذف کریں (Delete Business)", fontWeight = FontWeight.Bold) },
            text = {
                Text("کیا آپ واقعی '${bizToDelete?.name}' کو حذف کرنا چاہتے ہیں؟ اس سے اس دکان کا تمام اسٹاک اور کھاتہ حذف ہو جائے گا۔")
            },
            confirmButton = {
                Button(
                    onClick = {
                        deletingBusinessId?.let { viewModel.deleteBusiness(it) }
                        deletingBusinessId = null
                        Toast.makeText(context, "کاروبار حذف کر دیا گیا", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("حذف کریں (Delete)")
                }
            },
            dismissButton = {
                TextButton(onClick = { deletingBusinessId = null }) {
                    Text("منسوخ کریں")
                }
            }
        )
    }
}

private val QUICK_TRADE_PRESETS = listOf(
    "Crockery / Bartan",
    "Mobile Repairing",
    "Mobile Shop",
    "Photostate & Printing",
    "Hardware & Paints",
    "Cloth / Garments",
    "Medical / Pharmacy",
    "Grocery / Karyana"
)

/**
 * Edit Business Profile Dialog
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EditBusinessProfileDialog(
    business: BusinessProfile,
    onDismiss: () -> Unit,
    onSave: (BusinessProfile) -> Unit
) {
    var name by remember(business) { mutableStateOf(business.name) }
    var ownerName by remember(business) { mutableStateOf(business.ownerName) }
    var phone by remember(business) { mutableStateOf(business.phone) }
    var address by remember(business) { mutableStateOf(business.address) }
    var businessType by remember(business) { mutableStateOf(business.businessType) }
    var currencySymbol by remember(business) { mutableStateOf(business.currencySymbol) }
    var isTaxEnabled by remember(business) { mutableStateOf(business.isTaxEnabled) }
    var taxRateInput by remember(business) { mutableStateOf("${business.taxRatePercent}") }
    var invoiceFooter by remember(business) { mutableStateOf(business.invoiceFooter) }

    val detectedTrade = remember(name, businessType) {
        BusinessStockCatalog.detectBusinessTrade(name, businessType)
    }

    ResponsiveMobileFormDialog(
        onDismissRequest = onDismiss,
        title = "کاروباری پروفائل میں ترمیم",
        subtitle = "انوائس، بل اور آٹو اسٹاک اسی کاروبار کے مطابق سیٹ ہوگا",
        headerIcon = Icons.Default.Edit,
        confirmButton = {
            Button(
                onClick = {
                    val rate = taxRateInput.toDoubleOrNull() ?: 0.0
                    val updated = business.copy(
                        name = name.trim().ifEmpty { business.name },
                        ownerName = ownerName.trim(),
                        phone = phone.trim(),
                        address = address.trim(),
                        businessType = businessType.trim().ifEmpty { "General Store" },
                        currencySymbol = currencySymbol.trim().ifEmpty { "Rs" },
                        isTaxEnabled = isTaxEnabled,
                        taxRatePercent = rate,
                        invoiceFooter = invoiceFooter.trim()
                    )
                    onSave(updated)
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("save_edit_biz_profile_button")
            ) {
                Text("محفوظ کریں (Save Changes)")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text("منسوخ کریں (Cancel)") }
        }
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = adaptiveSuccessContainer(),
            border = BorderStroke(1.dp, adaptiveBrandBorder())
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📦 Auto Stock Match: ${detectedTrade.displayTitle} (${detectedTrade.urduTitle})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = adaptiveSuccessText()
                    )
                    Text(
                        text = "اس کاروبار سے متعلق تمام ضروری اسٹاک آئٹمز خودکار شامل ہو جائیں گے۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                }
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("دکان / کاروبار کا نام (Business Name) *") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_biz_name_input")
        )

        OutlinedTextField(
            value = businessType,
            onValueChange = { businessType = it },
            label = { Text("کاروبار کی قسم (Category / Trade)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("edit_biz_type_input")
        )

        Text(
            text = "فوری کاروباری اقسام (1-Tap Presets):",
            style = MaterialTheme.typography.labelSmall,
            color = adaptiveSecondaryText()
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QUICK_TRADE_PRESETS.forEach { preset ->
                FilterChip(
                    selected = businessType.equals(preset, ignoreCase = true),
                    onClick = { businessType = preset },
                    label = { Text(preset, fontSize = 11.sp) }
                )
            }
        }

        OutlinedTextField(
            value = ownerName,
            onValueChange = { ownerName = it },
            label = { Text("مالک / کیشیئر کا نام (Owner Name)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("رابطہ فون نمبر (Contact Phone)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("دکان کا پتہ (Shop Address)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = currencySymbol,
            onValueChange = { currencySymbol = it },
            label = { Text("کرنسی سمبل (e.g. Rs, $, AED, SAR)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("سیلز ٹیکس (GST / Sales Tax)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("بل پر خودکار ٹیکس کیلکولیشن", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
            }
            Switch(
                checked = isTaxEnabled,
                onCheckedChange = { isTaxEnabled = it }
            )
        }

        if (isTaxEnabled) {
            OutlinedTextField(
                value = taxRateInput,
                onValueChange = { taxRateInput = it },
                label = { Text("ٹیکس کی شرح (%)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        OutlinedTextField(
            value = invoiceFooter,
            onValueChange = { invoiceFooter = it },
            label = { Text("رسید کے نیچے کا پیغام (Bill Footer)") },
            placeholder = { Text("e.g. خریدے گئے مال کی واپسی بل کے ساتھ ممکن ہے۔") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * Create New Business Dialog
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateNewBusinessDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, owner: String, phone: String, address: String, type: String, currency: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var owner by remember { mutableStateOf("Israr") }
    var phone by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("General Store") }
    var currency by remember { mutableStateOf("Rs") }

    val detectedTrade = remember(name, type) {
        BusinessStockCatalog.detectBusinessTrade(name, type)
    }

    ResponsiveMobileFormDialog(
        onDismissRequest = onDismiss,
        title = "نیا کاروبار شامل کریں",
        subtitle = "کراکری، موبائل ریپئرنگ، فوٹو اسٹیٹ یا ہارڈویئر — نام کے مطابق آٹو اسٹاک خود آئے گا",
        headerIcon = Icons.Default.Add,
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank()) {
                        onCreate(name, owner, phone, address, type, currency)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("confirm_create_business_button")
            ) {
                Text("شامل کریں (Create Profile)")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp)
            ) { Text("منسوخ کریں") }
        }
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(10.dp),
            color = adaptiveSuccessContainer(),
            border = BorderStroke(1.dp, adaptiveBrandBorder())
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(18.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "📦 Auto Stock Match: ${detectedTrade.displayTitle} (${detectedTrade.urduTitle})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = adaptiveSuccessText()
                    )
                    Text(
                        text = "کاروبار بنتے ہی اس فیلڈ کے متعلق تمام ابتدائی اشیاء اسٹاک میں شامل ہو جائیں گی۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                }
            }
        }

        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("دکان / کاروبار کا نام (Business Name) *") },
            placeholder = { Text("e.g. النور کراکری / بلال موبائل ریپئرنگ / سٹار فوٹو اسٹیٹ") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("new_business_name_input")
        )
        OutlinedTextField(
            value = type,
            onValueChange = { type = it },
            label = { Text("کاروبار کی نوعیت (Category / Trade)") },
            placeholder = { Text("e.g. Crockery, Mobile Repairing, Photostate, Hardware") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            QUICK_TRADE_PRESETS.forEach { preset ->
                FilterChip(
                    selected = type.equals(preset, ignoreCase = true),
                    onClick = { type = preset },
                    label = { Text(preset, fontSize = 11.sp) }
                )
            }
        }
        OutlinedTextField(
            value = owner,
            onValueChange = { owner = it },
            label = { Text("مالک کا نام (Owner Name)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("رابطہ فون نمبر (Phone)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = address,
            onValueChange = { address = it },
            label = { Text("دکان کا پتہ (Address)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = currency,
            onValueChange = { currency = it },
            label = { Text("کرنسی (Currency e.g. Rs, $, AED)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
