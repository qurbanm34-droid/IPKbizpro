package com.example.ui.screens

import android.Manifest
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.ui.VyaparTab
import com.example.ui.VyaparViewModel
import com.example.ui.components.BusinessSwitcherDialog
import com.example.ui.components.formatLinkedDeviceBanner
import com.example.ui.components.switchableBusinessesForDevice
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material3.CircularProgressIndicator
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.THEME_PRESETS
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.resolveFontFamily
import com.example.util.AppLockConfig
import com.example.util.AppLockManager
import com.example.util.AppNotificationHelper
import com.example.util.CloudConsoleNavigator
import com.example.util.ErpConfig
import com.example.util.GoogleAuthErrorKind
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val allBusinesses by viewModel.allBusinesses.collectAsStateWithLifecycle()
    val rawDeviceAuth by viewModel.deviceAuth.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val linkedDevices by viewModel.linkedDevices.collectAsStateWithLifecycle()
    val pairingOtpResult by viewModel.pairingOtpResult.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val appUpdatePolicy by viewModel.appUpdatePolicy.collectAsStateWithLifecycle()
    val appLockConfig by viewModel.appLockConfig.collectAsStateWithLifecycle()
    val googleAuthDiagnostic by viewModel.googleAuthDiagnostic.collectAsStateWithLifecycle()
    val isGoogleSigningIn by viewModel.isGoogleSignInInProgress.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })

    val context = LocalContext.current
    var hasNotifPerm by remember { mutableStateOf(AppNotificationHelper.hasNotificationPermission(context)) }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPerm = granted || AppNotificationHelper.hasNotificationPermission(context)
    }

    var shopName by remember(settings) { mutableStateOf(settings.shopName) }
    var ownerName by remember(settings) { mutableStateOf(settings.ownerName) }
    var phone by remember(settings) { mutableStateOf(settings.phone) }
    var address by remember(settings) { mutableStateOf(settings.address) }
    var currencySymbol by remember(settings) { mutableStateOf(settings.currencySymbol) }
    var isTaxEnabled by remember(settings) { mutableStateOf(settings.isTaxEnabled) }
    var taxRateInput by remember(settings) { mutableStateOf("${settings.taxRatePercent}") }
    var invoiceFooter by remember(settings) { mutableStateOf(settings.invoiceFooter) }

    var showResetConfirm by remember { mutableStateOf(false) }
    var showBusinessSwitcher by remember { mutableStateOf(false) }
    var showLinkNewDeviceDialog by remember { mutableStateOf(false) }
    var showUnlinkConfirmDialog by remember { mutableStateOf(false) }
    var showSetPinDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Store & Bill Settings",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Customize your shop profile, Google account login, receipt branding, and tax preferences",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // ==========================================
        // 0. GOOGLE ACCOUNT & CLOUD LOGIN CARD (Always Accessible From Offline Mode)
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("settings_google_account_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (firebaseUser != null) adaptiveSuccessContainer() else adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (firebaseUser != null) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (firebaseUser != null) adaptiveSuccessText() else adaptiveBrandAccent()
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Google Account & Cloud Login",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (firebaseUser != null) {
                                    "✅ Connected: ${firebaseUser?.email ?: "Google Account"}"
                                } else {
                                    "آف لائن موڈ فعال ہے • Gmail لاگ ان اور کلاؤڈ بیک اپ کے لیے سائن ان کریں"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (firebaseUser != null) adaptiveSuccessText() else adaptiveSecondaryText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (googleAuthDiagnostic != null) {
                        val diag = googleAuthDiagnostic!!
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("settings_google_auth_error_card"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveDangerContainer()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = diag.userMessage,
                                    fontSize = 11.sp,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = true) },
                                        enabled = !isGoogleSigningIn,
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Account Picker", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(onClick = { viewModel.clearGoogleAuthDiagnostic() }) {
                                        Text("Clear Error", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            modifier = Modifier.weight(1.3f).testTag("settings_open_oauth_consent_button"),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Open OAuth Consent (PUBLISH APP)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                CloudConsoleNavigator.copyText(
                                                    context,
                                                    CloudConsoleNavigator.buildTesterSetupSummary(context),
                                                    "SHA-1 & Console Info"
                                                )
                                            },
                                            modifier = Modifier.weight(0.7f).testTag("settings_copy_sha1_button"),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("Copy SHA-1", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (firebaseUser == null) {
                        Button(
                            onClick = { viewModel.connectGoogleAccount(context) },
                            enabled = !isGoogleSigningIn,
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("settings_sign_in_google_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            if (isGoogleSigningIn) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Signing in...", fontWeight = FontWeight.Bold)
                            } else {
                                Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Sign in with Google (Gmail لاگ ان)", fontWeight = FontWeight.Bold)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = false) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("settings_google_picker_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Account Picker", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.openGoogleLoginScreen() },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("settings_open_login_screen_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Login, contentDescription = null, modifier = Modifier.size(15.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Login Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.reconnectGoogleAccount(context) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("settings_switch_google_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Switch Gmail", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.signOutGoogleAccount(context, openLoginAfter = true) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 46.dp).testTag("settings_sign_out_google_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Logout, contentDescription = null, tint = CrimsonLoss, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Sign Out", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = CrimsonLoss)
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // 1. MULTI-BUSINESS MANAGEMENT CARD
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    val switchableStores = remember(allBusinesses, rawDeviceAuth) {
                        switchableBusinessesForDevice(allBusinesses, rawDeviceAuth)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(adaptiveBrandContainer()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Store, contentDescription = null, tint = adaptiveBrandAccent())
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Active Store / Business", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (deviceAuth.isPrimaryAdmin) {
                                        "ایک سے زیادہ کاروبار سنبھالیں"
                                    } else {
                                        formatLinkedDeviceBanner(deviceAuth)
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .background(adaptiveSuccessContainer(), RoundedCornerShape(8.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = when {
                                    switchableStores.size > 1 -> "${switchableStores.size} کاروبار"
                                    deviceAuth.isPrimaryAdmin && allBusinesses.size > 1 -> "${allBusinesses.size} کاروبار"
                                    deviceAuth.isPrimaryAdmin -> "Single Profile"
                                    else -> "Linked"
                                },
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveSuccessText()
                            )
                        }
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = activeBusiness?.name ?: settings.shopName,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = adaptiveBrandAccent()
                                )
                                Text(
                                    text = "نوعیت: ${activeBusiness?.category ?: "Retail"} • کرنسی: ${activeBusiness?.currencySymbol ?: "Rs"}",
                                    fontSize = 12.sp,
                                    color = adaptiveSecondaryText()
                                )
                                Text(
                                    text = "پتہ: ${activeBusiness?.address ?: settings.address}",
                                    fontSize = 11.sp,
                                    color = adaptiveSecondaryText(),
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showBusinessSwitcher = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                            .testTag("switch_business_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                        border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Store, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = when {
                                switchableStores.isNotEmpty() -> "Switch Store / Add New Business (کاروبار تبدیل کریں)"
                                deviceAuth.isPrimaryAdmin -> "Edit Profile / + Add 2nd Business"
                                else -> "${formatLinkedDeviceBanner(deviceAuth)} • Add New Business"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // ==========================================
        // 1B. ERP PREFERENCES, LANGUAGE (RTL) & NOTIFICATIONS
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "ERP Preferences, Language (RTL) & Alerts",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    // Language Switcher (English / Urdu RTL)
                    Text("App Language / زبان:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = erpConfig.language == ErpConfig.LANG_EN,
                            onClick = { viewModel.setLanguage(ErpConfig.LANG_EN) },
                            label = { Text("English (LTR)") },
                            modifier = Modifier.weight(1f).testTag("lang_en_chip")
                        )
                        FilterChip(
                            selected = erpConfig.language == ErpConfig.LANG_UR,
                            onClick = { viewModel.setLanguage(ErpConfig.LANG_UR) },
                            label = { Text("اردو (RTL)") },
                            modifier = Modifier.weight(1f).testTag("lang_ur_chip")
                        )
                    }

                    HorizontalDivider()

                    // Inventory Costing Method
                    Text("COGS Costing Method:", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = erpConfig.costingMethod == ErpConfig.COST_WEIGHTED_AVG,
                            onClick = { viewModel.setCostingMethod(ErpConfig.COST_WEIGHTED_AVG) },
                            label = { Text("Weighted Avg") },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = erpConfig.costingMethod == ErpConfig.COST_FIFO,
                            onClick = { viewModel.setCostingMethod(ErpConfig.COST_FIFO) },
                            label = { Text("FIFO Lots") },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Negative Stock Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Allow Negative Stock", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Permit selling even when stock count reaches 0", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                        }
                        Switch(
                            checked = erpConfig.allowNegativeStock,
                            onCheckedChange = { viewModel.setAllowNegativeStock(it) },
                            modifier = Modifier.testTag("negative_stock_switch")
                        )
                    }

                    // PDF & Photo Data Entry Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("PDF & Photo Data Entry (AI)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Enable Gemini PDF Party Import & AI receipt photo auto-fill", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                        }
                        Switch(
                            checked = erpConfig.aiPdfPhotoEntryEnabled,
                            onCheckedChange = { viewModel.setAiPdfPhotoEntryEnabled(it) },
                            modifier = Modifier.testTag("ai_pdf_photo_entry_switch")
                        )
                    }

                    HorizontalDivider()

                    // Staff Role Quick Switcher
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Active Role: ${erpConfig.activeStaffRole}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        TextButton(onClick = { viewModel.switchTab(VyaparTab.AUDIT_ROLES) }) {
                            Text("Roles & Audit")
                        }
                    }
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            ErpConfig.ROLE_OWNER,
                            ErpConfig.ROLE_MANAGER,
                            ErpConfig.ROLE_SALESPERSON,
                            ErpConfig.ROLE_STOCK_MANAGER,
                            ErpConfig.ROLE_ACCOUNTANT
                        ).forEach { role ->
                            FilterChip(
                                selected = erpConfig.activeStaffRole == role,
                                onClick = { viewModel.setActiveStaffRole(role) },
                                label = { Text(role, fontSize = 11.sp) }
                            )
                        }
                    }

                    HorizontalDivider()

                    // Notifications & Permission
                    Text("Business Alert Notifications", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                        OutlinedButton(
                            onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Enable Android Notification Permission")
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Low Stock Alerts", fontSize = 12.sp)
                        Switch(checked = erpConfig.notifyLowStock, onCheckedChange = { viewModel.updateErpConfig(erpConfig.copy(notifyLowStock = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Overdue Customer Udhar Alerts", fontSize = 12.sp)
                        Switch(checked = erpConfig.notifyOverdueUdhar, onCheckedChange = { viewModel.updateErpConfig(erpConfig.copy(notifyOverdueUdhar = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Supplier Payable & Sync Alerts", fontSize = 12.sp)
                        Switch(checked = erpConfig.notifySupplierPayables, onCheckedChange = { viewModel.updateErpConfig(erpConfig.copy(notifySupplierPayables = it, notifyFailedSync = it)) })
                    }
                }
            }
        }

        // ==========================================
        // 2. THEMES, COLORS & FONTS CUSTOMIZATION
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.ColorLens, contentDescription = null, tint = adaptiveBrandAccent())
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Theme, Colors & Fonts", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("تھیم، رنگ اور فونٹ سیٹنگز", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                        }
                    }

                    // A. Theme Color Presets
                    Text("1. کلر تھیم منتخب کریں (Color Preset):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        THEME_PRESETS.forEach { preset ->
                            val isSelected = themeConfig.preset == preset.id
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updateThemePreset(preset.id) },
                                label = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Box(
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(Color(preset.primaryColor))
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("${preset.nameEn} (${preset.nameUr})", fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                        // Custom Palette Chip
                        FilterChip(
                            selected = themeConfig.preset == "CUSTOM",
                            onClick = { viewModel.updateThemePreset("CUSTOM") },
                            label = { Text("Custom Color (اپنی مرضی)", fontSize = 11.sp, fontWeight = if (themeConfig.preset == "CUSTOM") FontWeight.Bold else FontWeight.Normal) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }

                    // If Custom selected, show custom color palette swatches
                    if (themeConfig.preset == "CUSTOM") {
                        Text("اپنی مرضی کا رنگ منتخب کریں:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        val customColors = listOf(
                            0xFF1E3A8AL, 0xFF0284C7L, 0xFF0D9488L, 0xFF15803DL,
                            0xFFD97706L, 0xFFE11D48L, 0xFF7C3AEDL, 0xFF475569L
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            customColors.forEach { colorVal ->
                                val isSelected = themeConfig.customPrimaryColor == colorVal
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(colorVal))
                                        .clickable { viewModel.updateCustomColor(colorVal) }
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) Color.Black else Color.LightGray,
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(Icons.Default.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // B. Dark / Light / System Mode
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("2. ڈارک موڈ (Dark Theme)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("روشنی یا تاریک موڈ منتخب کریں", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = themeConfig.darkThemeMode == "LIGHT",
                                onClick = { viewModel.updateDarkThemeMode("LIGHT") },
                                label = { Text("Light", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = themeConfig.darkThemeMode == "DARK",
                                onClick = { viewModel.updateDarkThemeMode("DARK") },
                                label = { Text("Dark", fontSize = 11.sp) }
                            )
                            FilterChip(
                                selected = themeConfig.darkThemeMode == "SYSTEM",
                                onClick = { viewModel.updateDarkThemeMode("SYSTEM") },
                                label = { Text("Auto", fontSize = 11.sp) }
                            )
                        }
                    }

                    HorizontalDivider()

                    // C. Font Family Customization
                    Text("3. فونٹ کا انداز (Font Family):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val fontOptions = listOf(
                            Triple("DEFAULT", "Default Sans", "معیاری"),
                            Triple("URDU_SERIF", "Amiri Urdu", "خط نسخ / اردو"),
                            Triple("SANS_CLEAN", "Outfit Modern", "جدید سنس"),
                            Triple("MONO_LEDGER", "Monospace", "اکاؤنٹنگ لیجر")
                        )
                        fontOptions.forEach { (id, titleEn, titleUr) ->
                            val isSelected = themeConfig.fontStyle == id
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updateFontStyle(id) },
                                label = {
                                    Text(
                                        text = "$titleEn ($titleUr)",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    HorizontalDivider()

                    // D. Font Size Scaling
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("4. فونٹ کا سائز (Font Size):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("پڑھنے میں آسانی کے لیے سائز بڑا کریں", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val scales = listOf(
                            Pair(0.85f, "85% چھوٹا"),
                            Pair(1.0f, "100% عام"),
                            Pair(1.15f, "115% بڑا"),
                            Pair(1.30f, "130% جلی")
                        )
                        scales.forEach { (scaleVal, label) ->
                            val isSelected = kotlin.math.abs(themeConfig.fontScale - scaleVal) < 0.05f
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updateFontScale(scaleVal) },
                                label = { Text(label, fontSize = 11.sp, fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal) },
                                modifier = Modifier.weight(1f),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    HorizontalDivider()

                    // D2. Display Density & Vertical Spacing
                    Column {
                        Text("5. اسکرین کی گنجائش (Display Density):", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        Text("سرچ بار، کارڈز اور فہرست کا فاصلہ ایڈجسٹ کریں", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val densities = listOf(
                            Triple("COMPACT", "Compact", "مختصر"),
                            Triple("MEDIUM", "Medium", "درمیانہ"),
                            Triple("LARGE", "Large", "کشادہ")
                        )
                        densities.forEach { (id, en, ur) ->
                            val isSelected = themeConfig.displayDensity.equals(id, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = { viewModel.updateDisplayDensity(id) },
                                label = {
                                    Text(
                                        "$en ($ur)",
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("density_chip_$id"),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = NavyPrimary,
                                    selectedLabelColor = Color.White
                                )
                            )
                        }
                    }

                    // E. Live Interactive Font & Theme Preview Box
                    Text("💡 لائیو پیش نظارہ (Live Interactive Preview):", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = adaptiveSecondaryText())
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "IPKbizpro",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "کسٹمر: حاجی محمد عمران • بقایا کھاتہ: Rs 14,850",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = "✅ 100% محفوظ آف لائن و کلاؤڈ ریکارڈ",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSuccessText(),
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    TextButton(
                        onClick = {
                            viewModel.resetThemeToDefault()
                            Toast.makeText(context, "Theme reset to default", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset Theme & Fonts to Default", fontSize = 11.sp)
                    }
                }
            }
        }

        // ==========================================
        // 2B. APP LOCK, PIN & BIOMETRIC SECURITY
        // ==========================================
        item {
            val biometricAvailable = remember(context) { AppLockManager.canAuthenticateBiometric(context) }
            Card(
                modifier = Modifier.fillMaxWidth().testTag("settings_app_lock_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("App Lock (PIN & Biometric)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "ایپ لاک اور فگر پرنٹ سیکیورٹی",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                        Switch(
                            checked = appLockConfig.isEnabled,
                            onCheckedChange = { enabled ->
                                if (enabled) {
                                    showSetPinDialog = true
                                } else {
                                    viewModel.disableAppLock()
                                }
                            },
                            modifier = Modifier.testTag("settings_app_lock_switch")
                        )
                    }

                    if (appLockConfig.isEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showSetPinDialog = true },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("change_pin_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Change 4-Digit PIN", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (biometricAvailable) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Biometric / Fingerprint Unlock", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("فنگر پرنٹ سے فوری ان لاک", style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
                                }
                                Switch(
                                    checked = appLockConfig.biometricEnabled,
                                    onCheckedChange = { viewModel.setBiometricEnabled(it) },
                                    modifier = Modifier.testTag("settings_biometric_switch")
                                )
                            }
                        }

                        Text("Auto-Lock Timeout:", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val timeouts = listOf(
                                AppLockConfig.TIMEOUT_IMMEDIATE_MS to "Immediate",
                                AppLockConfig.TIMEOUT_30_SEC_MS to "30 sec",
                                AppLockConfig.TIMEOUT_1_MIN_MS to "1 min",
                                AppLockConfig.TIMEOUT_5_MIN_MS to "5 min"
                            )
                            timeouts.forEach { (ms, label) ->
                                FilterChip(
                                    selected = appLockConfig.autoLockTimeoutMs == ms,
                                    onClick = { viewModel.setAutoLockTimeout(ms) },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }
                }
            }

            if (showSetPinDialog) {
                var newPin by remember { mutableStateOf("") }
                var confirmPin by remember { mutableStateOf("") }
                var pinErr by remember { mutableStateOf<String?>(null) }

                AlertDialog(
                    onDismissRequest = { showSetPinDialog = false },
                    title = { Text("Set 4-Digit App PIN", fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                "ایپ کو محفوظ رکھنے کے لیے 4 ہندسوں کا PIN سیٹ کریں۔",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                            OutlinedTextField(
                                value = newPin,
                                onValueChange = { s ->
                                    newPin = s.filter { it.isDigit() }.take(4)
                                    pinErr = null
                                },
                                label = { Text("Enter 4-Digit PIN") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("set_pin_input")
                            )
                            OutlinedTextField(
                                value = confirmPin,
                                onValueChange = { s ->
                                    confirmPin = s.filter { it.isDigit() }.take(4)
                                    pinErr = null
                                },
                                label = { Text("Confirm 4-Digit PIN") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("confirm_pin_input")
                            )
                            if (!pinErr.isNullOrBlank()) {
                                Text(pinErr!!, style = MaterialTheme.typography.labelSmall, color = adaptiveDangerText())
                            }
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                when {
                                    newPin.length != 4 -> pinErr = "4 ہندسوں کا PIN درج کریں"
                                    newPin != confirmPin -> pinErr = "دونوں PIN آپس میں مطابقت نہیں رکھتے"
                                    else -> {
                                        viewModel.enablePinLock(newPin)
                                        showSetPinDialog = false
                                    }
                                }
                            },
                            modifier = Modifier.testTag("save_pin_confirm_button")
                        ) {
                            Text("Save PIN")
                        }
                    },
                    dismissButton = {
                        OutlinedButton(onClick = { showSetPinDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }

        // ==========================================
        // 3. LINKED DEVICES & MULTI-DEVICE SECURITY
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(adaptiveBrandContainer()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = adaptiveBrandAccent())
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text("Linked Devices & Security", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text("منسلک ڈیوائسز اور رجسٹریشن", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                            }
                        }
                        Box(
                            modifier = Modifier
                                .background(
                                    if (deviceAuth.isPrimary) adaptiveSuccessContainer() else adaptiveBrandContainer(),
                                    RoundedCornerShape(8.dp)
                                )
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = if (deviceAuth.isPrimary) "👑 Main Admin" else "📱 Counter (${deviceAuth.deviceRole})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (deviceAuth.isPrimary) adaptiveSuccessText() else adaptiveBrandAccent()
                            )
                        }
                    }

                    // Current Device Info + Editable User Name
                    var currentUserNameInput by remember(deviceAuth.userName, deviceAuth.deviceId) {
                        mutableStateOf(deviceAuth.effectiveUserName)
                    }
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("موجودہ موبائل (This Device):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            if (deviceAuth.shouldExposeAdminDetails() && deviceAuth.registeredPhoneNumber.isNotBlank()) {
                                Text("📞 رجسٹرڈ فون نمبر: ${deviceAuth.registeredPhoneNumber}", fontSize = 12.sp)
                            }
                            Text("📧 رجسٹرڈ Gmail: ${deviceAuth.registeredGmail.ifBlank { "Not Connected" }}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("☁️ Drive رول: ${deviceAuth.driveRoleDescription}", fontSize = 11.sp, color = adaptiveBrandAccent())
                            Text("📱 ڈیوائس کا نام: ${deviceAuth.deviceName} (${deviceAuth.effectiveModel})", fontSize = 12.sp, color = adaptiveSecondaryText())
                            Text("🆔 Device ID: ${deviceAuth.deviceId}", fontSize = 10.sp, color = adaptiveSecondaryText())
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = currentUserNameInput,
                                    onValueChange = { currentUserNameInput = it },
                                    label = { Text("صارف کا نام (User Name)") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("settings_user_name_input")
                                )
                                Button(
                                    onClick = {
                                        if (currentUserNameInput.isNotBlank()) {
                                            viewModel.updateCurrentUserName(currentUserNameInput)
                                            Toast.makeText(context, "User Name saved", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = 48.dp)
                                        .testTag("save_user_name_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Save", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Authorized Linked Devices List & Admin-Only Linking Controls
                    if (deviceAuth.shouldExposeAdminDetails()) {
                        if (linkedDevices.isNotEmpty()) {
                            Text("منسلک کاؤنٹرز اور ڈیوائسز (${linkedDevices.size}):", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                linkedDevices.forEach { dev ->
                                    val displayUser = dev.userName.ifBlank { dev.deviceName }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("$displayUser (${dev.deviceName})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                            if (dev.userGmail.isNotBlank()) {
                                                Text("📧 ${dev.userGmail}", fontSize = 11.sp, color = adaptiveBrandAccent())
                                            }
                                            Text("رول: ${dev.role} • ماڈل: ${dev.model}", fontSize = 11.sp, color = adaptiveSecondaryText())
                                        }
                                        IconButton(
                                            onClick = {
                                                viewModel.unlinkDevice(dev.deviceId)
                                                Toast.makeText(context, "Device unlinked", Toast.LENGTH_SHORT).show()
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(Icons.Default.Delete, contentDescription = "Unlink", tint = adaptiveDangerText(), modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Link Another Device Button
                            Button(
                                onClick = { showLinkNewDeviceDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 44.dp)
                                    .testTag("link_new_device_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Link 2nd Device", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("settings_secondary_privacy_notice"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveBrandContainer()
                        ) {
                            Text(
                                text = "🔒 Linked Device Mode: اس ڈیوائس کی انٹریاں آپ کے Gmail پر محفوظ ہو رہی ہیں۔ مین ایڈمن کی ذاتی تفصیل خفیہ رکھی گئی ہے۔",
                                fontSize = 11.sp,
                                color = adaptiveBrandAccent(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.switchTab(VyaparTab.MULTI_DEVICE) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("settings_open_multi_device_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Link Devices (ملٹی ڈیوائس ہب کھولیں)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.switchTab(VyaparTab.TRASH) },
                            modifier = Modifier.weight(1f).height(44.dp).testTag("settings_open_trash_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Recycle Bin", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { viewModel.signOutGoogleAccount(context, openLoginAfter = true) },
                            modifier = Modifier.weight(1f).height(44.dp).testTag("settings_sign_out_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Sign Out Google", fontSize = 11.sp, color = adaptiveDangerText(), fontWeight = FontWeight.Bold)
                        }
                    }

                    // Logout / Deregister Button
                    OutlinedButton(
                        onClick = { showUnlinkConfirmDialog = true },
                        modifier = Modifier.fillMaxWidth().height(42.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Deregister / Re-register This Device", fontSize = 11.sp, color = adaptiveDangerText())
                    }
                }
            }
        }

        // Shop Profile Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Store, contentDescription = null, tint = adaptiveBrandAccent())
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Business Information", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    OutlinedTextField(
                        value = shopName,
                        onValueChange = { shopName = it },
                        label = { Text("Shop / Store Name *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("shop_name_input")
                    )

                    val canViewAdminContact = deviceAuth.shouldExposeAdminDetails() ||
                        (deviceAuth.deviceId.isNotBlank() && activeBusiness?.createdByDeviceId == deviceAuth.deviceId)
                    if (canViewAdminContact) {
                        OutlinedTextField(
                            value = ownerName,
                            onValueChange = { ownerName = it },
                            label = { Text("Owner / Cashier Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("Contact Phone") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                        ) {
                            Text(
                                text = "🔒 مین ایڈمن کا نام اور ذاتی نمبر صرف مین ڈیوائس پر نظر آتا ہے",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText(),
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("Shop Address") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = currencySymbol,
                        onValueChange = { currencySymbol = it },
                        label = { Text("Currency Symbol (e.g. Rs, $, £)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Invoice & Tax Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Tax & Receipt Customization", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Enable GST / Sales Tax", fontWeight = FontWeight.SemiBold)
                            Text("Calculate tax on POS sale invoices", style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                        }
                        Switch(
                            checked = isTaxEnabled,
                            onCheckedChange = { isTaxEnabled = it },
                            modifier = Modifier.testTag("tax_switch")
                        )
                    }

                    if (isTaxEnabled) {
                        OutlinedTextField(
                            value = taxRateInput,
                            onValueChange = { taxRateInput = it },
                            label = { Text("Tax Rate (%)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    OutlinedTextField(
                        value = invoiceFooter,
                        onValueChange = { invoiceFooter = it },
                        label = { Text("Receipt Footer Note") },
                        placeholder = { Text("e.g. Thank you for shopping! Computerized receipt.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // Save Changes Button
        item {
            Button(
                onClick = {
                    val rate = taxRateInput.toDoubleOrNull() ?: 0.0
                    val updated = settings.copy(
                        shopName = shopName.trim().ifEmpty { "My Retail Store" },
                        ownerName = ownerName.trim(),
                        phone = phone.trim(),
                        address = address.trim(),
                        currencySymbol = currencySymbol.trim().ifEmpty { "Rs" },
                        isTaxEnabled = isTaxEnabled,
                        taxRatePercent = rate,
                        invoiceFooter = invoiceFooter.trim()
                    )
                    viewModel.updateSettings(updated)
                    Toast.makeText(context, "Settings saved successfully", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_settings_button"),
                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Save Store Settings", fontWeight = FontWeight.Bold)
            }
        }

        // Multi-Device & Laptop Sync Card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Devices, contentDescription = null, tint = adaptiveBrandAccent())
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Multi-Device & Laptop Use", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "Manage store data across Mobile, Laptop & Tablets with offline JSON backups and standalone Web Dashboard.",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.switchTab(VyaparTab.MULTI_DEVICE) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("settings_card_link_devices_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Icon(Icons.Default.Devices, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Link Devices (ملٹی ڈیوائس لنکنگ)")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { viewModel.switchTab(VyaparTab.SYNC_BACKUP) },
                        modifier = Modifier.fillMaxWidth().testTag("go_to_sync_backup_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                        border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null
                    ) {
                        Text("Open Backup & Device Tools")
                    }
                }
            }
        }

        // App Version & Mandatory Force Update Control (Production Release)
        item {
            var minCodeInput by remember(appUpdatePolicy) {
                mutableStateOf(maxOf(appUpdatePolicy.minRequiredVersionCode, BuildConfig.VERSION_CODE).toString())
            }
            var latestNameInput by remember(appUpdatePolicy) {
                mutableStateOf(appUpdatePolicy.latestVersionName.ifBlank { BuildConfig.VERSION_NAME })
            }
            var updateUrlInput by remember(appUpdatePolicy) { mutableStateOf(appUpdatePolicy.downloadUrl) }
            var updateMsgInput by remember(appUpdatePolicy) {
                mutableStateOf(
                    appUpdatePolicy.updateMessage.ifBlank {
                        "برائے مہربانی ایپ کا نیا ورژن انسٹال کریں۔ پرانا ورژن بند کر دیا گیا ہے۔"
                    }
                )
            }
            var enforceUpdateSwitch by remember(appUpdatePolicy) { mutableStateOf(true) }

            Card(
                modifier = Modifier.fillMaxWidth().testTag("app_version_update_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Security, contentDescription = null, tint = adaptiveBrandAccent())
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "App Version & Force Update",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Version ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) • Final Release",
                                style = MaterialTheme.typography.labelSmall,
                                color = adaptiveSuccessText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = "جب بھی نیا ورژن آئے گا، پرانے ورژن والی تمام ڈیوائسز خودکار طور پر بلاک ہو جائیں گی اور صرف اپڈیٹ کا آپشن نظر آئے گا۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )

                    if (deviceAuth.isPrimaryAdmin) {
                        OutlinedTextField(
                            value = minCodeInput,
                            onValueChange = { minCodeInput = it.filter { ch -> ch.isDigit() } },
                            label = { Text("Minimum Required Version Code") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("min_version_code_input")
                        )
                        OutlinedTextField(
                            value = latestNameInput,
                            onValueChange = { latestNameInput = it },
                            label = { Text("Latest Version Name (e.g. 1.4)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("latest_version_name_input")
                        )
                        OutlinedTextField(
                            value = updateUrlInput,
                            onValueChange = { updateUrlInput = it },
                            label = { Text("APK / Play Store Download URL (Optional)") },
                            placeholder = { Text("https://...") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("update_download_url_input")
                        )
                        OutlinedTextField(
                            value = updateMsgInput,
                            onValueChange = { updateMsgInput = it },
                            label = { Text("Update Message for Linked Devices") },
                            maxLines = 2,
                            modifier = Modifier.fillMaxWidth().testTag("update_message_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Block Older App Versions (پرانے ورژن بند کریں)",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = enforceUpdateSwitch,
                                onCheckedChange = { enforceUpdateSwitch = it },
                                modifier = Modifier.testTag("enforce_force_update_switch")
                            )
                        }

                        Button(
                            onClick = {
                                val minCode = minCodeInput.toIntOrNull()?.coerceAtLeast(1) ?: BuildConfig.VERSION_CODE
                                viewModel.publishForceUpdatePolicy(
                                    minRequiredVersionCode = minCode,
                                    latestVersionName = latestNameInput.ifBlank { BuildConfig.VERSION_NAME },
                                    forceUpdate = enforceUpdateSwitch,
                                    updateMessage = updateMsgInput,
                                    downloadUrl = updateUrlInput
                                )
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("publish_force_update_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Publish Force Update to All Devices", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                viewModel.checkAppUpdatePolicy()
                                Toast.makeText(context, "ورژن v${BuildConfig.VERSION_NAME} اپ ٹو ڈیٹ ہے", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("check_app_update_button")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Check for App Update")
                        }
                    }
                }
            }
        }

        // Business Data Generator & Reset
        item {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Sample Data Generator", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        "Pre-populate realistic retail grocery products, customer khata ledger entries, and sample bills.",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { showResetConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("load_demo_data_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Load / Refresh Sample Business Data")
                    }
                }
            }
        }

        item {
            Text(
                text = "IPKbizpro • v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE}) Final Release",
                style = MaterialTheme.typography.labelSmall,
                color = adaptiveSecondaryText(),
                modifier = Modifier.padding(top = 8.dp)
            )
        }
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Load Sample Demo Data") },
            text = { Text("This will add realistic retail products, customer ledgers, and sample invoices into your app.") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resetWithDemoData()
                        showResetConfirm = false
                        Toast.makeText(context, "Sample demo data loaded", Toast.LENGTH_SHORT).show()
                    }
                ) {
                    Text("Load Data")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) { Text("Cancel") }
            }
        )
    }

    // Business Switcher Modal
    if (showBusinessSwitcher) {
        BusinessSwitcherDialog(
            viewModel = viewModel,
            businesses = allBusinesses,
            activeBusinessId = activeBusiness?.id ?: 1L,
            onDismiss = { showBusinessSwitcher = false }
        )
    }

    // Link 2nd Device Dialog with OTP Generation
    if (showLinkNewDeviceDialog) {
        var secondaryPhone by remember { mutableStateOf("") }
        var selectedRole by remember { mutableStateOf("Counter 2") }

        AlertDialog(
            onDismissRequest = {
                showLinkNewDeviceDialog = false
                viewModel.clearPairingOtpResult()
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = adaptiveBrandAccent())
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Link 2nd Device (نیا کاؤنٹر جوڑیں)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "دوسرے موبائل یا کاؤنٹر کو اس کاروبار '${activeBusiness?.name ?: "Business"}' سے محفوظ طریقے سے جوڑیں۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )

                    OutlinedTextField(
                        value = secondaryPhone,
                        onValueChange = { secondaryPhone = it },
                        label = { Text("دوسری ڈیوائس کا موبائل نمبر *") },
                        placeholder = { Text("03xx xxxxxxx") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth().testTag("secondary_phone_input")
                    )

                    Text("ڈیوائس کا کردار (Role):", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("Counter 2", "Counter 3", "Manager", "Godown").forEach { role ->
                            FilterChip(
                                selected = selectedRole == role,
                                onClick = { selectedRole = role },
                                label = { Text(role, fontSize = 11.sp) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (pairingOtpResult != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer())
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("✅ تصدیقی پیئرنگ OTP کوڈ:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = adaptiveSuccessText())
                                Text(
                                    text = pairingOtpResult!!,
                                    fontSize = 28.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText(),
                                    letterSpacing = 6.sp
                                )
                                Text(
                                    text = "یہ کوڈ دوسرے موبائل پر درج کریں تاکہ دونوں ڈیوائسز آپس میں لنک ہو جائیں۔",
                                    fontSize = 11.sp,
                                    color = adaptiveSuccessText(),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (pairingOtpResult == null) {
                    Button(
                        onClick = {
                            val phoneClean = secondaryPhone.trim().ifEmpty { deviceAuth.registeredPhoneNumber }
                            viewModel.requestLinkSecondaryDevice(phoneClean, selectedRole)
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                        border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                        modifier = Modifier.testTag("generate_pairing_otp_button")
                    ) {
                        Text("Generate OTP (او ٹی پی بنائیں)")
                    }
                } else {
                    Button(
                        onClick = {
                            showLinkNewDeviceDialog = false
                            viewModel.clearPairingOtpResult()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit)
                    ) {
                        Text("Done (مکمل)")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showLinkNewDeviceDialog = false
                    viewModel.clearPairingOtpResult()
                }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Unlink / Deregister Confirm Dialog
    if (showUnlinkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirmDialog = false },
            title = { Text("Deregister Device (رجسٹریشن ختم کریں)", fontWeight = FontWeight.Bold) },
            text = {
                Text("کیا آپ واقعی اس ڈیوائس کی رجسٹریشن ختم کرنا چاہتے ہیں؟ اس کے بعد آپ نیا اکاؤنٹ بنا سکتے ہیں یا کسی دوسری ڈیوائس کے ساتھ لنک کر سکتے ہیں۔")
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.unlinkDevice()
                        showUnlinkConfirmDialog = false
                        Toast.makeText(context, "Device unlinked. Welcome to Registration.", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.Red)
                ) {
                    Text("Deregister")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }
}
