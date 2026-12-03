package com.example.ui.screens

import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.LinkedDeviceInfo
import com.example.data.cloud.CloudSyncState
import com.example.data.cloud.ConnectivityStatus
import com.example.ui.PairingUiStatus
import com.example.ui.VyaparViewModel
import com.example.ui.components.BarcodeScannerModal
import com.example.ui.components.formatLinkedDeviceBanner
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.adaptiveWarningContainer
import com.example.ui.theme.adaptiveWarningText
import com.example.util.CloudConsoleNavigator
import com.example.util.GoogleAuthErrorKind
import com.example.util.InviteExpiryHelper
import com.example.util.OfflineSmsPairingCodec
import com.example.util.QrCodeGenerator
import com.example.util.SmsOtpService
import com.example.util.WifiPairingManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * MultiDevicesScreen:
 * Simplified WhatsApp-style Multi-Device Hub supporting:
 * 1. Main Admin generates a 6-digit Link OTP + QR Code with Read-Only or Full Control permission,
 *    with 2 easy sharing options:
 *    - Option 1: Share OTP via Web / App / WhatsApp Share Sheet
 *    - Option 2: Send OTP via Message (SMS / SIM / Messages App)
 * 2. 2nd Phone links easily by entering the 6-digit OTP, scanning QR, or sending phone request.
 * 3. Live Main Admin Per-Device Control: Read-Only vs Read & Write (Full Control).
 */
@Composable
fun MultiDevicesScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()

    val rawDeviceAuth by viewModel.deviceAuth.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val linkedDevices by viewModel.linkedDevices.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val internetReachable by viewModel.internetReachable.collectAsStateWithLifecycle()
    val connectivityStatus by viewModel.connectivityStatus.collectAsStateWithLifecycle()
    val offlineFallbackBanner by viewModel.offlineFallbackBanner.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val activeQrInviteToken by viewModel.activeQrInviteToken.collectAsStateWithLifecycle()
    val activeShareableOtp by viewModel.activeShareableOtp.collectAsStateWithLifecycle()
    val isGeneratingOnlineInvite by viewModel.isGeneratingOnlineInvite.collectAsStateWithLifecycle()
    val isOnlineInviteCloudVerified by viewModel.isOnlineInviteCloudVerified.collectAsStateWithLifecycle()
    val onlineInviteError by viewModel.onlineInviteError.collectAsStateWithLifecycle()
    val pairingUiStatus by viewModel.pairingUiStatus.collectAsStateWithLifecycle()
    val remotePairingSession by viewModel.remotePairingSession.collectAsStateWithLifecycle()
    val googleAuthDiagnostic by viewModel.googleAuthDiagnostic.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })

    val canManageActiveBusiness = remember(activeBusiness, rawDeviceAuth) {
        DeviceRegistrationManager.canDeviceManageBusiness(activeBusiness, rawDeviceAuth)
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Main Phone: Share OTP & Devices, 1 = 2nd Phone: Link Here, 2 = Guide

    // QR/OTP permission chooser (Read-Only vs Full Control)
    var selectedInvitePerm by remember { mutableStateOf(DeviceAuthInfo.PERMISSION_READ_WRITE) }
    var targetSmsPhone by remember { mutableStateOf("") }
    var isSendingSmsOtp by remember { mutableStateOf(false) }

    // QR Scanner Modal state for linking secondary mobile & Main Phone scanner
    var showQrScannerModal by remember { mutableStateOf(false) }
    var showMainScannerModal by remember { mutableStateOf(false) }
    var mainPhoneScannerMode by remember { mutableStateOf(false) } // false = Show Barcode/OTP, true = Camera Scanner
    var preferWifiQrOnMain by remember { mutableStateOf(false) }
    val lanHostPin = remember { WifiPairingManager.generateSixDigitPin() }
    var lanHostPort by remember { mutableIntStateOf(0) }
    var isConnectingWifiLan by remember { mutableStateOf(false) }

    // Dialog state for Admin adding other device manually (fallback / local labeling)
    var showAddOtherDeviceDialog by remember { mutableStateOf(false) }
    var newDeviceNameInput by remember { mutableStateOf("") }
    var newDeviceRoleInput by remember { mutableStateOf("Cashier / کاؤنٹر 2") }
    var newDevicePhoneInput by remember { mutableStateOf("") }
    var newDevicePermMode by remember { mutableStateOf(DeviceAuthInfo.PERMISSION_READ_WRITE) }

    // Dialog state for Unlink device confirmation
    var deviceToUnlink by remember { mutableStateOf<LinkedDeviceInfo?>(null) }

    // Offline SMS Approval state (Main Admin Tab 0)
    var offlineReqCodeInput by remember { mutableStateOf("") }
    var offlineApprovePerm by remember { mutableStateOf(DeviceAuthInfo.PERMISSION_READ_WRITE) }
    var offlineReplyPhoneInput by remember { mutableStateOf("") }

    // State for Tab 1 (Link another business as a separate profile or link this 2nd phone)
    var secondPhoneShowBarcodeMode by remember { mutableStateOf(false) } // false = Camera Scanner, true = Show My Barcode
    val secondPhoneLanPin = remember { WifiPairingManager.generateSixDigitPin() }
    var secondPhoneLanPort by remember { mutableIntStateOf(0) }
    var directOtpInput by remember { mutableStateOf("") }
    var isLinkingDirectOtp by remember { mutableStateOf(false) }
    var mainAdminPhoneInput by remember { mutableStateOf("") }
    var thisDeviceNameInput by remember { mutableStateOf("Counter 2 (کاؤنٹر فون)") }
    var thisUserNameInput by remember { mutableStateOf("") }
    var offlineLinkRequestCode by remember {
        mutableStateOf(
            OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(context, mainAdminPhoneInput, thisDeviceNameInput).requestCode
        )
    }
    var isOfflineSmsSent by remember { mutableStateOf(false) }
    var offlineApprovalOtpInput by remember { mutableStateOf("") }
    var enteredPairingOtp by remember { mutableStateOf("") }
    var isLinkOtpRequested by remember { mutableStateOf(false) }
    var isSendingOtp by remember { mutableStateOf(false) }

    LaunchedEffect(mainAdminPhoneInput, thisDeviceNameInput) {
        offlineLinkRequestCode = OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(
            context, mainAdminPhoneInput, thisDeviceNameInput
        ).requestCode
    }

    LaunchedEffect(canManageActiveBusiness, selectedTab, selectedInvitePerm, firebaseUser?.uid, isOnline) {
        if (canManageActiveBusiness && selectedTab == 0) {
            viewModel.ensureMultiDeviceInviteReady(selectedInvitePerm)
        }
    }

    val mainLocalWifiIp = remember(selectedTab, mainPhoneScannerMode) { WifiPairingManager.getLocalWifiIpv4Address() }
    val effectiveMainLanPin = activeShareableOtp?.otpCode ?: lanHostPin

    // Main Phone Wi-Fi / LAN Host listener (accepts 2nd Phone scanning Main Phone's Wi-Fi QR)
    DisposableEffect(canManageActiveBusiness, selectedTab, mainPhoneScannerMode, effectiveMainLanPin, selectedInvitePerm, activeBusiness.name, activeBusiness.syncId, deviceAuth.deviceId) {
        var handle: WifiPairingManager.HostServerHandle? = null
        if (canManageActiveBusiness && selectedTab == 0 && !mainPhoneScannerMode) {
            val mainHandler = Handler(Looper.getMainLooper())
            val grant = WifiPairingManager.LinkGrantPayload(
                workspaceId = deviceAuth.ownWorkspaceId.ifBlank { deviceAuth.workspaceId.ifBlank { "ws_${activeBusiness.id}" } },
                businessName = activeBusiness.name,
                ownerName = activeBusiness.ownerName,
                ownerPhone = deviceAuth.registeredPhoneNumber,
                permissionMode = selectedInvitePerm,
                cloudInviteToken = activeQrInviteToken.orEmpty(),
                mainDeviceName = deviceAuth.deviceName,
                businessSyncId = activeBusiness.syncId,
                senderDeviceId = rawDeviceAuth.ownDeviceId.ifBlank { rawDeviceAuth.deviceId }
            )
            handle = WifiPairingManager.startMainHostServer(effectiveMainLanPin, grant) { linkedDevName, perm ->
                mainHandler.post {
                    viewModel.recordScannedLanDevice(linkedDevName, perm)
                    Toast.makeText(context, "🎉 '$linkedDevName' Wi-Fi بارکوڈ سے لنک ہو گیا!", Toast.LENGTH_LONG).show()
                }
            }
            lanHostPort = handle?.port ?: 0
        } else {
            lanHostPort = 0
        }
        onDispose {
            handle?.stop()
            lanHostPort = 0
        }
    }

    val latestThisDeviceName by rememberUpdatedState(thisDeviceNameInput)
    val latestThisUserName by rememberUpdatedState(thisUserNameInput)

    // 2nd Phone Wi-Fi / LAN Receiver listener (when 2nd Phone switches to Show My Barcode mode)
    DisposableEffect(selectedTab, secondPhoneShowBarcodeMode, secondPhoneLanPin) {
        var handle: WifiPairingManager.HostServerHandle? = null
        if (selectedTab == 1 && secondPhoneShowBarcodeMode) {
            val mainHandler = Handler(Looper.getMainLooper())
            handle = WifiPairingManager.startNewDeviceReceiverServer(secondPhoneLanPin) { grant ->
                mainHandler.post {
                    viewModel.completeWifiLanLink(grant, latestThisDeviceName, latestThisUserName) { res ->
                        res.onSuccess { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            selectedTab = 0
                        }.onFailure { err ->
                            Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
            secondPhoneLanPort = handle?.port ?: 0
        } else {
            secondPhoneLanPort = 0
        }
        onDispose {
            handle?.stop()
            secondPhoneLanPort = 0
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("multi_devices_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ==========================================
        // 1. HEADER BANNER WITH LIVE SYNC STATUS
        // ==========================================
        item {
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = NavyPrimary)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Devices,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "ملٹی ڈیوائس لنکنگ (Easy Multi-Device)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Text(
                                    text = "ایک کلک پر OTP شیئر کریں، SMS بھیجیں یا QR اسکین کریں",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        val badgeColor = when {
                            deviceAuth.isPrimaryAdmin -> EmeraldProfit
                            deviceAuth.isReadOnly -> Color(0xFFF59E0B)
                            else -> Color(0xFF0284C7)
                        }
                        val badgeText = when {
                            deviceAuth.isPrimaryAdmin -> "👑 مین ایڈمن"
                            deviceAuth.isReadOnly -> "👁 Read-Only"
                            else -> "✍️ Full Control"
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(badgeColor)
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = badgeText,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = if (deviceAuth.shouldExposeAdminDetails()) {
                            "کاروبار: ${activeBusiness.name} • مالک: ${activeBusiness.ownerName}"
                        } else {
                            "کاروبار: ${activeBusiness.name} • ${formatLinkedDeviceBanner(deviceAuth)}"
                        },
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    val effectivelyOffline = !isOnline || !internetReachable || cloudSyncState == CloudSyncState.OFFLINE
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.14f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = if (!effectivelyOffline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                contentDescription = null,
                                tint = if (!effectivelyOffline) Color(0xFF6EE7B7) else Color(0xFFFCA5A5),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val statusText = when {
                                !effectivelyOffline && cloudSyncState == CloudSyncState.SYNCING -> "Syncing – Please Wait"
                                effectivelyOffline && !offlineFallbackBanner.isNullOrBlank() -> offlineFallbackBanner!!
                                effectivelyOffline -> if (pendingSyncCount > 0) {
                                    "Offline – Saved Locally ($pendingSyncCount Pending • Auto-Syncs When Online)"
                                } else {
                                    "Offline – Saved Locally (Auto-Syncs When Online)"
                                }
                                cloudSyncState == CloudSyncState.FAILED -> "Sync Failed – Retry Available"
                                pendingSyncCount > 0 -> "Online • $pendingSyncCount Pending Sync"
                                else -> "Online – All Data Synced"
                            }
                            Text(
                                text = statusText,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        TextButton(
                            onClick = {
                                viewModel.forceManualSyncNow()
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sync", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // ==========================================
        // 2. SIMPLE 3-TAB SWITCHER
        // ==========================================
        item {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            text = "1. مین فون (OTP/QR)",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier.testTag("tab_linked_devices")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            text = "2. 2nd فون جوڑیں",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier.testTag("tab_link_device_option")
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = {
                        Text(
                            text = "3. آسان گائیڈ",
                            fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal,
                            fontSize = 11.sp
                        )
                    },
                    modifier = Modifier.testTag("tab_guide")
                )
            }
        }

        if (googleAuthDiagnostic != null) {
            val diag = googleAuthDiagnostic!!
            val isTestingBlock = diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK
            item {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("multi_device_google_auth_diagnostic_card"),
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isTestingBlock) adaptiveDangerContainer() else adaptiveWarningContainer()
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (isTestingBlock) CrimsonLoss.copy(alpha = 0.45f) else adaptiveWarningText().copy(alpha = 0.35f)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = if (isTestingBlock) {
                                "Google Sign-In Restricted (403 / Testing Mode)"
                            } else {
                                "Google Sign-In Attention"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isTestingBlock) adaptiveDangerText() else adaptiveWarningText()
                        )
                        Text(
                            text = diag.userMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = if (isTestingBlock) adaptiveDangerText() else adaptiveWarningText()
                        )
                        Text(
                            text = "Offline mode, local backups, and Same Wi-Fi / LAN or SMS linking remain active without data loss.",
                            style = MaterialTheme.typography.labelSmall,
                            color = adaptiveSecondaryText()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { viewModel.reconnectGoogleAccount(context) },
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("multi_device_switch_retry_google_button"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Switch / Retry Google", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearGoogleAuthDiagnostic() },
                                modifier = Modifier
                                    .weight(0.75f)
                                    .testTag("multi_device_clear_auth_diagnostic_button"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Clear Error", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (isTestingBlock) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .testTag("multi_device_open_oauth_consent_button"),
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
                                    modifier = Modifier
                                        .weight(0.7f)
                                        .testTag("multi_device_copy_sha1_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Copy SHA-1", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // TAB 0: MAIN PHONE -> GENERATE OTP/QR + WEB/SHARE OTP + SMS OTP + DEVICES
        // =========================================================================
        if (selectedTab == 0) {
            if (!canManageActiveBusiness) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("linked_secondary_status_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = adaptiveBrandContainer()),
                        border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = formatLinkedDeviceBanner(deviceAuth),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "صرف اس کاروبار کا مین ایڈمن / بنانے والا ہی مزید ڈیوائسز لنک یا کنٹرول کر سکتا ہے۔ اس ڈیوائس سے آپ صرف اپنے ذاتی بنائے ہوئے کاروبار کے لیے دیگر ڈیوائسز لنک کر سکتے ہیں۔",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }
                }
            }
            if (canManageActiveBusiness) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(adaptiveBrandContainer()),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.Key, contentDescription = null, tint = adaptiveBrandAccent())
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "10+ ڈیوائسز کو لنک کریں (Share OTP or QR)",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Mobile Data، Same Wi-Fi یا Different Wi-Fi — ایک ہی OTP/QR سے متعدد فون جوڑیں",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                            }

                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("multi_device_capacity_banner"),
                                shape = RoundedCornerShape(10.dp),
                                color = if (firebaseUser != null) adaptiveSuccessContainer() else adaptiveWarningContainer()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    val usedCount = activeShareableOtp?.useCount ?: 0
                                    val maxUses = activeShareableOtp?.maxUses ?: 50
                                    Text(
                                        text = "📱 Connected: ${linkedDevices.size} Devices • Invite Uses: $usedCount / $maxUses (Multi-Device Active)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (firebaseUser != null) adaptiveSuccessText() else adaptiveWarningText()
                                    )
                                    if (firebaseUser != null) {
                                        Text(
                                            text = "🌐 Cloud Ready (${firebaseUser?.email ?: "Connected"}) — Mobile Data، Same Wi-Fi اور Different Wi-Fi تینوں پر چلے گا",
                                            fontSize = 10.sp,
                                            color = adaptiveSuccessText()
                                        )
                                    } else {
                                        Text(
                                            text = "⚠️ Mobile Data یا الگ Wi-Fi پر جوڑنے کے لیے Google Sign-In کریں:",
                                            fontSize = 10.sp,
                                            color = adaptiveWarningText()
                                        )
                                        OutlinedButton(
                                            onClick = { viewModel.connectGoogleAccount(context) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("main_tab_connect_google_button"),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("☁️ Sign in with Google (Mobile Data / Any Wi-Fi)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            OutlinedButton(
                                                onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = false) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("main_tab_google_picker_button"),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Account Picker", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = { viewModel.openGoogleLoginScreen() },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("main_tab_open_login_screen_button"),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Open Login Screen", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = selectedInvitePerm == DeviceAuthInfo.PERMISSION_READ_WRITE,
                                    onClick = { selectedInvitePerm = DeviceAuthInfo.PERMISSION_READ_WRITE },
                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Read & Write (Full)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldProfit,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                                FilterChip(
                                    selected = selectedInvitePerm == DeviceAuthInfo.PERMISSION_READ_ONLY,
                                    onClick = { selectedInvitePerm = DeviceAuthInfo.PERMISSION_READ_ONLY },
                                    leadingIcon = { Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("Read-Only (صرف دیکھیں)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Color(0xFFD97706),
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                            }

                            // Bidirectional Barcode <-> Camera Switch on Main Phone
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("main_phone_barcode_camera_switch"),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !mainPhoneScannerMode,
                                    onClick = { mainPhoneScannerMode = false },
                                    leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("📲 میرا بارکوڈ / OTP", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NavyPrimary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                                FilterChip(
                                    selected = mainPhoneScannerMode,
                                    onClick = { mainPhoneScannerMode = true },
                                    leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("📷 کیمرہ اسکینر (2nd فون)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f).testTag("main_phone_switch_camera_chip"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldProfit,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                            }

                            if (mainPhoneScannerMode) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = adaptiveSuccessContainer(),
                                    border = BorderStroke(1.25.dp, EmeraldProfit.copy(alpha = 0.5f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = "📷 2nd فون کا بارکوڈ اسکین کریں",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = adaptiveSuccessText()
                                        )
                                        Text(
                                            text = "اگر 2nd فون نے 'Show My Barcode' آن کیا ہے تو کیمرے سے اسکین کر کے فوراً Wi-Fi پر لنک کریں۔",
                                            fontSize = 11.sp,
                                            color = adaptiveSuccessText(),
                                            textAlign = TextAlign.Center
                                        )
                                        Button(
                                            onClick = { showMainScannerModal = true },
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("main_phone_open_scanner_button"),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("کیمرہ کھول کر 2nd فون اسکین کریں", fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            } else {
                                Button(
                                    onClick = { viewModel.generateShareableLinkOtp(selectedInvitePerm) },
                                    enabled = !isGeneratingOnlineInvite,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("generate_qr_invite_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    if (isGeneratingOnlineInvite) {
                                        CircularProgressIndicator(
                                            color = Color.White,
                                            modifier = Modifier.size(18.dp),
                                            strokeWidth = 2.dp
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "آن لائن OTP بنایا جا رہا ہے...",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(Icons.Default.QrCode, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = if (activeShareableOtp != null) {
                                                "نیا OTP / QR بنائیں (Regenerate)"
                                            } else {
                                                "6 ہندسوں کا لنک OTP اور QR بنائیں"
                                            },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = Color.White
                                        )
                                    }
                                }

                                if (pairingUiStatus !is PairingUiStatus.Idle) {
                                    val pairingBannerMsg = when (val st = pairingUiStatus) {
                                        PairingUiStatus.Generating -> "🔄 کلاؤڈ سرور پر آن لائن OTP تصدیق ہو رہی ہے..."
                                        is PairingUiStatus.OnlineVerified -> "✅ ${st.message}"
                                        is PairingUiStatus.InternetRequired -> "⚠️ ${st.message}"
                                        is PairingUiStatus.ApprovedOfflineAwaitingVerification -> "ℹ️ ${st.message}"
                                        is PairingUiStatus.Error -> "⚠️ ${st.message}"
                                        PairingUiStatus.Idle -> ""
                                    }
                                    if (pairingBannerMsg.isNotBlank()) {
                                        val isErr = pairingUiStatus is PairingUiStatus.Error
                                        val isOk = pairingUiStatus is PairingUiStatus.OnlineVerified
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("pairing_ui_status_banner"),
                                            shape = RoundedCornerShape(10.dp),
                                            color = when {
                                                isOk -> adaptiveSuccessContainer()
                                                isErr -> CrimsonLoss.copy(alpha = 0.12f)
                                                else -> adaptiveWarningContainer()
                                            },
                                            border = BorderStroke(
                                                1.dp,
                                                when {
                                                    isOk -> EmeraldProfit.copy(alpha = 0.4f)
                                                    isErr -> CrimsonLoss.copy(alpha = 0.45f)
                                                    else -> adaptiveWarningText().copy(alpha = 0.4f)
                                                }
                                            )
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = pairingBannerMsg,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = when {
                                                        isOk -> adaptiveSuccessText()
                                                        isErr -> CrimsonLoss
                                                        else -> adaptiveWarningText()
                                                    },
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if ((isErr || pairingUiStatus is PairingUiStatus.InternetRequired) &&
                                                    firebaseUser != null && !isGeneratingOnlineInvite
                                                ) {
                                                    TextButton(
                                                        onClick = { viewModel.generateShareableLinkOtp(selectedInvitePerm) },
                                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                                        modifier = Modifier
                                                            .defaultMinSize(minWidth = 48.dp, minHeight = 40.dp)
                                                            .testTag("retry_online_pairing_banner_button")
                                                    ) {
                                                        Text("Retry", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                // Instant Same-Wi-Fi / Hotspot LAN QR Code (works even before generating Cloud OTP!)
                                val wifiPayload = remember(mainLocalWifiIp, lanHostPort, effectiveMainLanPin, selectedInvitePerm, activeBusiness.name, activeBusiness.syncId, deviceAuth.workspaceId, deviceAuth.deviceId) {
                                    if (!mainLocalWifiIp.isNullOrBlank() && lanHostPort > 0) {
                                        WifiPairingManager.buildMainBarcodePayload(
                                            WifiPairingManager.MainLanInvite(
                                                ip = mainLocalWifiIp,
                                                port = lanHostPort,
                                                pin = effectiveMainLanPin,
                                                permissionMode = selectedInvitePerm,
                                                workspaceId = deviceAuth.ownWorkspaceId.ifBlank { deviceAuth.workspaceId.ifBlank { "ws_${activeBusiness.id}" } },
                                                businessName = activeBusiness.name,
                                                ownerName = activeBusiness.ownerName,
                                                ownerPhone = deviceAuth.registeredPhoneNumber,
                                                businessSyncId = activeBusiness.syncId,
                                                senderDeviceId = rawDeviceAuth.ownDeviceId.ifBlank { rawDeviceAuth.deviceId }
                                            )
                                        )
                                    } else ""
                                }

                                val shareOtpInfo = activeShareableOtp
                                val qrToken = activeQrInviteToken
                                if (wifiPayload.isNotBlank() && (shareOtpInfo != null || !qrToken.isNullOrBlank())) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        FilterChip(
                                            selected = preferWifiQrOnMain,
                                            onClick = { preferWifiQrOnMain = true },
                                            leadingIcon = { Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text("📡 Wi-Fi / Hotspot QR", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(
                                            selected = !preferWifiQrOnMain,
                                            onClick = { preferWifiQrOnMain = false },
                                            leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                            label = { Text("☁️ Internet / Cloud QR", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                val selectedQrString = when {
                                    preferWifiQrOnMain && wifiPayload.isNotBlank() -> wifiPayload
                                    !qrToken.isNullOrBlank() -> qrToken
                                    shareOtpInfo != null -> shareOtpInfo.qrPayload
                                    else -> wifiPayload
                                }
                                val quickQrBitmap = remember(selectedQrString) {
                                    if (selectedQrString.isNotBlank()) QrCodeGenerator.generateQrBitmap(selectedQrString, 420) else null
                                }
                                if (quickQrBitmap != null && shareOtpInfo == null && qrToken.isNullOrBlank()) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        modifier = Modifier.border(2.dp, EmeraldProfit.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "📡 Wi-Fi لائیو بارکوڈ تیار ہے ($mainLocalWifiIp)",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = EmeraldProfit
                                            )
                                            Image(
                                                bitmap = quickQrBitmap.asImageBitmap(),
                                                contentDescription = "Main Phone Wi-Fi Barcode",
                                                modifier = Modifier
                                                    .size(185.dp)
                                                    .testTag("admin_qr_code_image")
                                            )
                                            Text(
                                                text = "2nd فون سے کیمرہ کھول کر یہ QR اسکین کریں (PIN: $effectiveMainLanPin)",
                                                fontSize = 11.sp,
                                                color = Color.DarkGray,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }

                                if (shareOtpInfo != null || !qrToken.isNullOrBlank()) {
                                val otpDigits = shareOtpInfo?.otpCode
                                    ?: qrToken.orEmpty().removePrefix("IPKQR|link_").take(6)
                                var inviteNowMillis by remember(shareOtpInfo?.expiresAtMillis) {
                                    mutableLongStateOf(System.currentTimeMillis())
                                }
                                LaunchedEffect(shareOtpInfo?.expiresAtMillis) {
                                    val exp = shareOtpInfo?.expiresAtMillis ?: 0L
                                    while (exp > 0L) {
                                        inviteNowMillis = System.currentTimeMillis()
                                        if (InviteExpiryHelper.isInviteExpired(exp, inviteNowMillis)) break
                                        delay(1000L)
                                    }
                                }
                                val isOtpExpired = shareOtpInfo != null &&
                                    InviteExpiryHelper.isInviteExpired(shareOtpInfo.expiresAtMillis, inviteNowMillis)
                                val ttlLabel = shareOtpInfo?.let {
                                    InviteExpiryHelper.remainingMinutesSecondsLabel(it.expiresAtMillis, inviteNowMillis)
                                } ?: "5:00"

                                // Huge readable 6-digit OTP box + 2 explicit share options
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isOtpExpired) adaptiveDangerContainer() else adaptiveBrandContainer(),
                                    border = BorderStroke(1.5.dp, if (isOtpExpired) CrimsonLoss else adaptiveBrandBorder())
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = if (isOnlineInviteCloudVerified) {
                                                "🌐 آن لائن لنکنگ OTP کوڈ (5 منٹ تک کارآمد)"
                                            } else {
                                                "🔑 لنکنگ OTP کوڈ (Same Wi-Fi / SMS)"
                                            },
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOtpExpired) adaptiveDangerText() else adaptiveBrandAccent()
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isOtpExpired) adaptiveDangerContainer() else adaptiveSuccessContainer(),
                                            modifier = Modifier.testTag("online_invite_expiry_badge")
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = if (isOtpExpired) {
                                                        "⛔ کوڈ کی میعاد (5 منٹ) ختم ہو گئی"
                                                    } else {
                                                        "⏱️ باقی وقت: $ttlLabel (5 min TTL)"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (isOtpExpired) adaptiveDangerText() else adaptiveSuccessText()
                                                )
                                                if (isOtpExpired) {
                                                    TextButton(
                                                        onClick = { viewModel.generateShareableLinkOtp(selectedInvitePerm) },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                        modifier = Modifier.height(26.dp).testTag("regenerate_expired_otp_button")
                                                    ) {
                                                        Text("نیا کوڈ بنائیں", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                        Surface(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("online_invite_verification_banner"),
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (isOnlineInviteCloudVerified) adaptiveSuccessContainer() else adaptiveWarningContainer()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = if (isOnlineInviteCloudVerified) {
                                                        "✅ کلاؤڈ سرور پر تصدیق شدہ — Mobile Data یا کسی بھی Wi-Fi پر کام کرے گا"
                                                    } else {
                                                        "⚠️ ${onlineInviteError ?: "صرف مقامی Wi-Fi / SMS موڈ"}"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = if (isOnlineInviteCloudVerified) adaptiveSuccessText() else adaptiveWarningText(),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (!isOnlineInviteCloudVerified && firebaseUser != null && isOnline && !isGeneratingOnlineInvite) {
                                                    TextButton(
                                                        onClick = { viewModel.generateShareableLinkOtp(selectedInvitePerm) },
                                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                        modifier = Modifier.height(28.dp).testTag("retry_online_invite_button")
                                                    ) {
                                                        Text("Retry Online", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                            }
                                        }
                                        Text(
                                            text = otpDigits,
                                            fontSize = 32.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 8.sp,
                                            color = adaptiveBrandAccent(),
                                            modifier = Modifier.testTag("generated_shareable_otp_text")
                                        )

                                        // Option 1: Share OTP via Web / App / WhatsApp + Copy
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    val permLabel = if (selectedInvitePerm == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only" else "Full Control"
                                                    val shareMsg = "📱 ${activeBusiness.name} - Multi-Device Link OTP\n\n" +
                                                        "2nd موبائل میں 'Devices -> 2. 2nd فون جوڑیں' کھولیں اور یہ 6 ہندسوں کا کوڈ درج کریں:\n" +
                                                        "🔐 OTP Code: $otpDigits\n" +
                                                        "🏷 Permission: $permLabel"
                                                    val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                                        type = "text/plain"
                                                        putExtra(Intent.EXTRA_TEXT, shareMsg)
                                                    }
                                                    context.startActivity(Intent.createChooser(sendIntent, "Share Link OTP (Web / WhatsApp)"))
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                                modifier = Modifier
                                                    .weight(1.3f)
                                                    .defaultMinSize(minHeight = 44.dp)
                                                    .testTag("share_otp_web_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "Web/App پر OTP شیئر کریں",
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.sp,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    clipboard.setText(AnnotatedString(otpDigits))
                                                    Toast.makeText(context, "✅ OTP '$otpDigits' کاپی ہو گیا!", Toast.LENGTH_SHORT).show()
                                                },
                                                modifier = Modifier
                                                    .weight(0.7f)
                                                    .defaultMinSize(minHeight = 44.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Copy", fontSize = 11.sp, lineHeight = 14.sp, maxLines = 1, fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                                        // Option 2: Send OTP via Message (SMS)
                                        Text(
                                            text = "💬 میسج (SMS) کے ذریعے OTP بھیجیں:",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        OutlinedTextField(
                                            value = targetSmsPhone,
                                            onValueChange = { targetSmsPhone = it },
                                            label = { Text("2nd موبائل کا نمبر (e.g. 0300 1234567)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("share_otp_sms_phone_input")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    val cleanPhone = targetSmsPhone.trim()
                                                    if (cleanPhone.length < 10) {
                                                        Toast.makeText(context, "پہلے درست موبائل نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                                        return@Button
                                                    }
                                                    isSendingSmsOtp = true
                                                    coroutineScope.launch {
                                                        val res = SmsOtpService.dispatchOtpToSim(context, cleanPhone, otpDigits)
                                                        isSendingSmsOtp = false
                                                        Toast.makeText(
                                                            context,
                                                            if (res.isSuccess) "📲 OTP '$otpDigits' میسج/SIM پر بھیج دیا گیا!" else "میسج ایپ کھول کر بھیجیں",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                },
                                                enabled = !isSendingSmsOtp,
                                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 44.dp)
                                                    .testTag("send_otp_sms_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "OTP میسج بھیجیں",
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.sp,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White
                                                )
                                            }

                                            OutlinedButton(
                                                onClick = {
                                                    val cleanPhone = targetSmsPhone.trim()
                                                    if (cleanPhone.length >= 10) {
                                                        SmsOtpService.openSmsMessenger(context, cleanPhone, otpDigits)
                                                    } else {
                                                        val smsIntent = Intent(Intent.ACTION_SENDTO, android.net.Uri.parse("smsto:")).apply {
                                                            putExtra("sms_body", "${activeBusiness.name} Device Link OTP: $otpDigits")
                                                        }
                                                        context.startActivity(smsIntent)
                                                    }
                                                },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .defaultMinSize(minHeight = 44.dp)
                                                    .testTag("open_messages_otp_button"),
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                                            ) {
                                                Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Messages ایپ کھولیں",
                                                    fontSize = 11.sp,
                                                    lineHeight = 14.sp,
                                                    maxLines = 2,
                                                    textAlign = TextAlign.Center,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                }

                                val qrString = selectedQrString.ifBlank { qrToken ?: shareOtpInfo?.qrPayload ?: "" }
                                val qrBitmap = remember(qrString) {
                                    if (qrString.isNotBlank()) QrCodeGenerator.generateQrBitmap(qrString, 420) else null
                                }
                                if (qrBitmap != null) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        modifier = Modifier.border(2.dp, NavyPrimary.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Image(
                                                bitmap = qrBitmap.asImageBitmap(),
                                                contentDescription = "Main Admin Device Link QR Code",
                                                modifier = Modifier
                                                    .size(185.dp)
                                                    .testTag("admin_qr_code_image")
                                            )
                                            Text(
                                                text = if (preferWifiQrOnMain && wifiPayload.isNotBlank()) {
                                                    "📡 Wi-Fi QR ($mainLocalWifiIp): 2nd فون سے اسکین کریں"
                                                } else {
                                                    "قریب ہوں تو 2nd موبائل سے یہ QR اسکین کریں"
                                                },
                                                fontSize = 11.sp,
                                                color = Color.DarkGray,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                            }
                        }
                    }
                }
                // Offline SIM SMS Approval Generator (Main Admin when offline)
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_offline_sms_approval_card"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Sms, contentDescription = null, tint = adaptiveBrandAccent())
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "بغیر انٹرنیٹ SMS لنک منظوری (Offline Approval)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "2nd فون سے موصول Request Code درج کریں — نیٹ کے بغیر 6 ہندسوں کا Approval OTP بنے گا",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = offlineReqCodeInput,
                                onValueChange = { offlineReqCodeInput = it.uppercase().take(8) },
                                label = { Text("2nd فون سے موصول Request Code (مثلاً 7K9P2M)") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("admin_offline_request_code_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = offlineApprovePerm == DeviceAuthInfo.PERMISSION_READ_WRITE,
                                    onClick = { offlineApprovePerm = DeviceAuthInfo.PERMISSION_READ_WRITE },
                                    label = { Text("Read & Write", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                                FilterChip(
                                    selected = offlineApprovePerm == DeviceAuthInfo.PERMISSION_READ_ONLY,
                                    onClick = { offlineApprovePerm = DeviceAuthInfo.PERMISSION_READ_ONLY },
                                    label = { Text("Read-Only", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            val cleanCode = OfflineSmsPairingCodec.normalizeRequestCode(offlineReqCodeInput)
                            val mainPhoneForCodec = deviceAuth.phoneNumber.trim()
                            if (cleanCode.length >= 4 && mainPhoneForCodec.filter { it.isDigit() }.length >= 7) {
                                val approvalOtp = remember(mainPhoneForCodec, cleanCode, offlineApprovePerm) {
                                    OfflineSmsPairingCodec.deriveOfflineApprovalOtp(mainPhoneForCodec, cleanCode, offlineApprovePerm)
                                }
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    color = adaptiveSuccessContainer(),
                                    border = BorderStroke(1.dp, EmeraldProfit.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "Approval OTP: $approvalOtp",
                                            fontSize = 24.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = 3.sp,
                                            color = adaptiveSuccessText(),
                                            modifier = Modifier.testTag("admin_offline_approval_otp_text")
                                        )
                                        OutlinedTextField(
                                            value = offlineReplyPhoneInput,
                                            onValueChange = { offlineReplyPhoneInput = it },
                                            label = { Text("2nd فون کا نمبر (اختیاری)") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Button(
                                            onClick = {
                                                val replyBody = OfflineSmsPairingCodec.buildOfflineApprovalReplySmsBody(
                                                    requestCode = cleanCode,
                                                    approvalOtp = approvalOtp,
                                                    permissionMode = offlineApprovePerm
                                                )
                                                SmsOtpService.openSmsMessengerWithBody(
                                                    context = context,
                                                    phoneNumber = offlineReplyPhoneInput.trim(),
                                                    messageBody = replyBody
                                                )
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                            modifier = Modifier.fillMaxWidth().height(44.dp).testTag("admin_send_offline_otp_sms_button"),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp), tint = Color.White)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Messages ایپ سے Approval OTP بھیجیں", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Authorized Devices Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column {
                            Text(
                                text = if (canManageActiveBusiness) "منسلک موبائلز اور کنٹرول (Authorized Devices)" else "موجودہ ڈیوائس کی تفصیل (This Device)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (canManageActiveBusiness) {
                                    "کاروبار کا ایڈمن ہر منسلک ڈیوائس کا نام، Gmail، موبائل ماڈل اور لائیو Read-Only / Full Control دیکھ اور بدل سکتا ہے"
                                } else {
                                    "یہ منسلک کاؤنٹر موبائل ہے — مین اکاؤنٹ کی ذاتی تفصیلات اس ڈیوائس پر ظاہر نہیں کی جاتیں"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer())
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(EmeraldProfit),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Default.PhoneAndroid, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "${deviceAuth.deviceName} (یہ موبائل)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(EmeraldProfit)
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        ) {
                                            Text("Active", color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                    val phonePart = if (deviceAuth.shouldExposeAdminDetails() && deviceAuth.registeredPhoneNumber.isNotBlank()) {
                                        "📞 ${deviceAuth.registeredPhoneNumber} • "
                                    } else {
                                        ""
                                    }
                                    Text(
                                        text = "${phonePart}صارف: ${deviceAuth.effectiveUserName} • ماڈل: ${deviceAuth.effectiveModel}",
                                        fontSize = 11.sp,
                                        color = adaptiveSuccessText()
                                    )
                                    Text(
                                        text = "📧 ${deviceAuth.registeredGmail.ifBlank { "Gmail Not Connected" }} • رول: ${deviceAuth.roleDisplayLabel}",
                                        fontSize = 10.sp,
                                        color = adaptiveSuccessText()
                                    )
                                    if (deviceAuth.pendingCloudVerification) {
                                        Text(
                                            text = "⏳ Approved Offline – Awaiting Online Verification",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveWarningText(),
                                            modifier = Modifier.testTag("pending_cloud_verification_badge")
                                        )
                                    }
                                }
                            }
                        }

                        val otherDevices = if (canManageActiveBusiness) linkedDevices.filterNot { it.isCurrentDevice } else emptyList()
                        if (canManageActiveBusiness && otherDevices.isNotEmpty()) {
                            Text(
                                text = "دیگر منسلک موبائلز (${otherDevices.size}):",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = adaptiveBrandAccent()
                            )

                            otherDevices.forEachIndexed { idx, dev ->
                                val isRo = dev.isReadOnly
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("linked_device_card_${dev.deviceId}"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(34.dp)
                                                        .clip(CircleShape)
                                                        .background(adaptiveBrandContainer()),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "${idx + 1}",
                                                        fontWeight = FontWeight.Bold,
                                                        color = adaptiveBrandAccent(),
                                                        fontSize = 13.sp
                                                    )
                                                }
                                                Spacer(modifier = Modifier.width(10.dp))
                                                Column {
                                                    Text(
                                                        text = "${dev.deviceName} (${dev.userName.ifBlank { dev.deviceRole }})",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp
                                                    )
                                                    Text(
                                                        text = buildString {
                                                            append("📱 ${dev.model} • ")
                                                            append(if (isRo) "👁 Read-Only" else "✍️ Full Control")
                                                            if (!isRo && dev.canRestoreDeleted) {
                                                                append(" • ♻️ Restore Allowed")
                                                            }
                                                        },
                                                        fontSize = 11.sp,
                                                        color = if (isRo) adaptiveWarningText() else adaptiveSuccessText(),
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    if (dev.userGmail.isNotBlank() || dev.phoneNumber.isNotBlank()) {
                                                        Text(
                                                            text = listOfNotNull(
                                                                dev.userGmail.takeIf { it.isNotBlank() }?.let { "📧 $it" },
                                                                dev.phoneNumber.takeIf { it.isNotBlank() }?.let { "📞 $it" }
                                                            ).joinToString(" • "),
                                                            fontSize = 10.sp,
                                                            color = adaptiveSecondaryText()
                                                        )
                                                    }
                                                }
                                            }

                                            if (canManageActiveBusiness) {
                                                IconButton(
                                                    onClick = { deviceToUnlink = dev },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(
                                                        Icons.Default.Delete,
                                                        contentDescription = "Unlink Device",
                                                        tint = CrimsonLoss,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (canManageActiveBusiness) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                FilterChip(
                                                    selected = !isRo,
                                                    onClick = {
                                                        viewModel.toggleLinkedDevicePermission(dev, DeviceAuthInfo.PERMISSION_READ_WRITE)
                                                    },
                                                    label = { Text("Read & Write (مکمل)", fontSize = 10.sp) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("perm_rw_${dev.deviceId}"),
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = EmeraldProfit,
                                                        selectedLabelColor = Color.White
                                                    )
                                                )
                                                FilterChip(
                                                    selected = isRo,
                                                    onClick = {
                                                        viewModel.toggleLinkedDevicePermission(dev, DeviceAuthInfo.PERMISSION_READ_ONLY)
                                                    },
                                                    label = { Text("Read-Only (صرف دیکھیں)", fontSize = 10.sp) },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .testTag("perm_ro_${dev.deviceId}"),
                                                    colors = FilterChipDefaults.filterChipColors(
                                                        selectedContainerColor = Color(0xFFD97706),
                                                        selectedLabelColor = Color.White
                                                    )
                                                )
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Can Restore Deleted Items",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = when {
                                                            isRo -> "Requires Read & Write access"
                                                            dev.canRestoreDeleted -> "ری سائیکل بن سے ریکارڈ واپس لا سکتا ہے"
                                                            else -> "صرف مین ایڈمن ریکارڈ واپس لا سکتا ہے"
                                                        },
                                                        fontSize = 10.sp,
                                                        color = adaptiveSecondaryText()
                                                    )
                                                }
                                                Switch(
                                                    checked = !isRo && dev.canRestoreDeleted,
                                                    enabled = !isRo,
                                                    onCheckedChange = { allow ->
                                                        viewModel.toggleLinkedDeviceRestorePermission(dev, allow)
                                                    },
                                                    modifier = Modifier.testTag("perm_restore_${dev.deviceId}")
                                                )
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Can Permanently Delete Items",
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                    Text(
                                                        text = when {
                                                            isRo -> "Requires Read & Write access"
                                                            dev.canPermanentDelete -> "ری سائیکل بن سے مستقل ڈیلیٹ کی اجازت ہے"
                                                            else -> "صرف مین ایڈمن مستقل ڈیلیٹ کر سکتا ہے"
                                                        },
                                                        fontSize = 10.sp,
                                                        color = adaptiveSecondaryText()
                                                    )
                                                }
                                                Switch(
                                                    checked = !isRo && dev.canPermanentDelete,
                                                    enabled = !isRo,
                                                    onCheckedChange = { allow ->
                                                        viewModel.toggleLinkedDevicePermanentDeletePermission(dev, allow)
                                                    },
                                                    modifier = Modifier.testTag("perm_permanent_delete_${dev.deviceId}")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else if (canManageActiveBusiness) {
                            Text(
                                text = "ابھی کوئی اضافی کاؤنٹر موبائل منسلک نہیں ہے۔ اوپر OTP بنا کر شیئر/میسج کریں۔",
                                fontSize = 12.sp,
                                color = Color.Gray
                            )
                        }

                        if (canManageActiveBusiness) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Button(
                                onClick = {
                                    newDeviceNameInput = "کاؤنٹر ${linkedDevices.size + 1} (Counter Phone)"
                                    newDevicePhoneInput = deviceAuth.registeredPhoneNumber
                                    showAddOtherDeviceDialog = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("add_other_device_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Add Counter Device Profile", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // TAB 1: LINK 2ND PHONE (FASTEST: ENTER 6-DIGIT OTP | OR QR | OR PHONE REQ)
        // =========================================================================
        if (selectedTab == 1) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(adaptiveSuccessContainer()),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Default.Link, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(22.dp))
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "نئے / 2nd موبائل کو مین اکاؤنٹ سے جوڑیں",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Mobile Data، Same Wi-Fi یا Different Wi-Fi پر OTP یا QR سے جوڑیں",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                        }

                        if (rawDeviceAuth.isPrimaryAdmin || rawDeviceAuth.hasOwnMainAccount) {
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_tab1_dual_profile_info_card"),
                                shape = RoundedCornerShape(12.dp),
                                color = adaptiveBrandContainer(),
                                border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "👑 ڈوئل پروفائل موڈ: اپنی دکان برقرار رکھتے ہوئے نیا کاروبار لنک کریں",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = adaptiveBrandAccent()
                                    )
                                    Text(
                                        text = "کسی دوسرے مین موبائل کا 6 ہندسوں کا OTP یا QR درج کرنے سے وہ کاروبار ایک الگ 2nd Profile کے طور پر جڑ جائے گا، جبکہ آپ اپنی دکان کے مین ایڈمن رہیں گے اور خود بھی دوسرے موبائلز لنک کر سکیں گے۔",
                                        fontSize = 11.sp,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                            }
                        }

                        run {
                            if (firebaseUser == null) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(10.dp),
                                    color = adaptiveWarningContainer()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "🌐 Mobile Data یا الگ Wi-Fi پر لنک کرنے کے لیے پہلے Google Sign-In کریں:",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveWarningText()
                                        )
                                        Button(
                                            onClick = { viewModel.connectGoogleAccount(context) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("tab1_connect_google_button"),
                                            shape = RoundedCornerShape(8.dp)
                                        ) {
                                            Text("☁️ Connect Google Account (Any Network)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = thisDeviceNameInput,
                                onValueChange = { thisDeviceNameInput = it },
                                label = { Text("اس موبائل کا نام (Device Label) *") },
                                placeholder = { Text("e.g. کاؤنٹر 2 / کیشئر علی") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("this_device_name_input")
                            )

                            OutlinedTextField(
                                value = thisUserNameInput,
                                onValueChange = { thisUserNameInput = it },
                                label = { Text("صارف کا نام (User Name)") },
                                placeholder = { Text("e.g. Ali / Cashier") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("this_user_name_input")
                            )

                        // FASTEST PATH: Direct 6-digit OTP received via Web/WhatsApp/Message
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = adaptiveBrandContainer(),
                            border = BorderStroke(1.dp, adaptiveBrandBorder())
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "✨ آسان طریقہ 1: شیئر / میسج والا 6 ہندسوں کا OTP درج کریں",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = adaptiveBrandAccent()
                                )
                                OutlinedTextField(
                                    value = directOtpInput,
                                    onValueChange = { if (it.length <= 24) directOtpInput = it },
                                    label = { Text("6-Digit OTP Code (مثلاً 482910) *") },
                                    leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                    singleLine = true,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("direct_otp_link_input")
                                )
                                Button(
                                    onClick = {
                                        isLinkingDirectOtp = true
                                        viewModel.linkDeviceWithDirectOtp(
                                            enteredOtpOrToken = directOtpInput.trim(),
                                            deviceName = thisDeviceNameInput.trim(),
                                            staffUserName = thisUserNameInput.trim()
                                        ) { res ->
                                            isLinkingDirectOtp = false
                                            res.onSuccess { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                directOtpInput = ""
                                                selectedTab = 0
                                            }.onFailure { err ->
                                                Toast.makeText(context, "❌ ${err.localizedMessage ?: "لنکنگ ناکام"}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    enabled = !isLinkingDirectOtp,
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("complete_direct_otp_link_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isLinkingDirectOtp) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                    } else {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(8.dp))
                                    }
                                    Text("OTP تصدیق کر کے لنک کریں (Connect Now)", fontWeight = FontWeight.Bold, color = Color.White)
                                }
                            }
                        }

                        // OPTION 2: Bidirectional QR / Wi-Fi Barcode (Camera <-> Show My Barcode)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = adaptiveSuccessContainer(),
                            border = BorderStroke(1.25.dp, EmeraldProfit.copy(alpha = 0.45f))
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "📷 طریقہ 2: Wi-Fi / QR بارکوڈ (کیمرہ ↔ بارکوڈ سوئچ)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = adaptiveSuccessText()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    FilterChip(
                                        selected = !secondPhoneShowBarcodeMode,
                                        onClick = { secondPhoneShowBarcodeMode = false },
                                        leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("📷 Scan Main Barcode", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.weight(1f),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = EmeraldProfit,
                                            selectedLabelColor = Color.White,
                                            selectedLeadingIconColor = Color.White
                                        )
                                    )
                                    FilterChip(
                                        selected = secondPhoneShowBarcodeMode,
                                        onClick = { secondPhoneShowBarcodeMode = true },
                                        leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                        label = { Text("📱 Show My Barcode", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                        modifier = Modifier.weight(1f).testTag("second_phone_show_barcode_chip"),
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = NavyPrimary,
                                            selectedLabelColor = Color.White,
                                            selectedLeadingIconColor = Color.White
                                        )
                                    )
                                }

                                if (!secondPhoneShowBarcodeMode) {
                                    Button(
                                        onClick = { showQrScannerModal = true },
                                        enabled = !isConnectingWifiLan,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("scan_qr_to_link_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        if (isConnectingWifiLan) {
                                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Wi-Fi رابطہ ہو رہا ہے...", color = Color.White, fontWeight = FontWeight.Bold)
                                        } else {
                                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("کیمرہ کھول کر مین فون اسکین کریں", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = Color.White)
                                        }
                                    }
                                } else {
                                    val secondLocalIp = remember(secondPhoneShowBarcodeMode) { WifiPairingManager.getLocalWifiIpv4Address() }
                                    val mySenderDevId = rawDeviceAuth.ownDeviceId.ifBlank { rawDeviceAuth.deviceId }
                                    val myPayload = remember(secondLocalIp, secondPhoneLanPort, secondPhoneLanPin, thisDeviceNameInput, mySenderDevId) {
                                        WifiPairingManager.buildNewDeviceBarcodePayload(
                                            ip = secondLocalIp,
                                            port = secondPhoneLanPort,
                                            pin = secondPhoneLanPin,
                                            deviceName = thisDeviceNameInput,
                                            senderDeviceId = mySenderDevId
                                        )
                                    }
                                    val myBmp = remember(myPayload) { QrCodeGenerator.generateQrBitmap(myPayload, 360) }
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (!secondLocalIp.isNullOrBlank() && secondPhoneLanPort > 0) {
                                                "🟢 مین فون کے '1. مین فون -> کیمرہ اسکینر' سے یہ بارکوڈ اسکین کریں"
                                            } else {
                                                "🟡 دونوں فون ایک ہی Wi-Fi / Hotspot پر رکھیں"
                                            },
                                            fontSize = 11.sp,
                                            color = adaptiveSuccessText(),
                                            textAlign = TextAlign.Center
                                        )
                                        if (myBmp != null) {
                                            Card(
                                                shape = RoundedCornerShape(12.dp),
                                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                                modifier = Modifier.border(2.dp, NavyPrimary.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(10.dp),
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Image(
                                                        bitmap = myBmp.asImageBitmap(),
                                                        contentDescription = "2nd Phone Barcode for Main Phone Scanner",
                                                        modifier = Modifier.size(165.dp).testTag("second_phone_barcode_image")
                                                    )
                                                    Text("PIN: $secondPhoneLanPin", fontSize = 11.sp, color = Color.DarkGray, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // OPTION 3B: Offline SIM SMS Link (via 2nd device's own Messages app)
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = adaptiveWarningContainer(),
                            border = BorderStroke(1.dp, adaptiveBrandBorder())
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "💬 طریقہ 4: بغیر انٹرنیٹ سم SMS لنک (اپنے Messages ایپ سے)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = adaptiveWarningText()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Request Code: $offlineLinkRequestCode",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent(),
                                        modifier = Modifier.weight(1f).testTag("multi_device_offline_request_code")
                                    )
                                    TextButton(
                                        onClick = {
                                            offlineLinkRequestCode = OfflineSmsPairingCodec.rotateRequestCode(
                                                context, mainAdminPhoneInput, thisDeviceNameInput
                                            ).requestCode
                                            isOfflineSmsSent = false
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp).testTag("rotate_offline_request_code_button")
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = "New Code", modifier = Modifier.size(14.dp))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("نیا کوڈ", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedTextField(
                                    value = mainAdminPhoneInput,
                                    onValueChange = { mainAdminPhoneInput = it },
                                    label = { Text("مین اکاؤنٹ کا موبائل نمبر (SIM) *") },
                                    placeholder = { Text("0300 1234567") },
                                    leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("main_admin_phone_input")
                                )
                                OutlinedButton(
                                    onClick = {
                                        if (mainAdminPhoneInput.trim().length >= 7) {
                                            val smsBody = OfflineSmsPairingCodec.buildOfflineLinkRequestSmsBody(
                                                requestCode = offlineLinkRequestCode,
                                                userName = thisUserNameInput.ifBlank { thisDeviceNameInput },
                                                gmail = firebaseUser?.email ?: "",
                                                deviceModel = DeviceRegistrationManager.getDeviceHardwareModel(),
                                                requestedDeviceName = thisDeviceNameInput
                                            )
                                            SmsOtpService.openSmsMessengerWithBody(context, mainAdminPhoneInput.trim(), smsBody)
                                            isOfflineSmsSent = true
                                        } else {
                                            Toast.makeText(context, "درست فون نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth().height(44.dp).testTag("send_offline_sms_request_tab1_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Messages ایپ سے لنک SMS بھیجیں", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (isOfflineSmsSent) {
                                    OutlinedTextField(
                                        value = offlineApprovalOtpInput,
                                        onValueChange = { if (it.length <= 6) offlineApprovalOtpInput = it },
                                        label = { Text("مین فون سے ملا 6 ہندسوں کا Approval OTP *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("offline_approval_otp_tab1_input")
                                    )
                                    Button(
                                        onClick = {
                                            val res = viewModel.verifyOfflineSmsOtpAndLink(
                                                mainPhone = mainAdminPhoneInput.trim(),
                                                reqCode = offlineLinkRequestCode,
                                                enteredOtp = offlineApprovalOtpInput.trim(),
                                                deviceName = thisDeviceNameInput.trim(),
                                                staffUserName = thisUserNameInput.trim().ifBlank { thisDeviceNameInput.trim() }
                                            )
                                            res.onSuccess { msg ->
                                                Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                                selectedTab = 0
                                            }.onFailure { err ->
                                                Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                            }
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                        modifier = Modifier.fillMaxWidth().height(46.dp).testTag("verify_offline_sms_tab1_button"),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("آف لائن SMS OTP تصدیق کر کے لنک کریں", fontWeight = FontWeight.Bold, color = Color.White, fontSize = 12.sp)
                                    }
                                }
                            }
                        }

                        HorizontalDivider()

                        // OPTION 3: Request Approval by Admin Phone Number (Cloud)
                        Text(
                            text = "طریقہ 3: مین ایڈمن کے موبائل نمبر پر آن لائن درخواست بھیجیں:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = adaptiveBrandAccent()
                        )

                        if (!isLinkOtpRequested) {
                            OutlinedButton(
                                onClick = {
                                    if (mainAdminPhoneInput.trim().length >= 10) {
                                        isSendingOtp = true
                                        viewModel.requestRemoteOtpPairing(
                                            adminPhone = mainAdminPhoneInput.trim(),
                                            deviceName = thisDeviceNameInput.trim()
                                        ) { res ->
                                            isSendingOtp = false
                                            res.onSuccess {
                                                isLinkOtpRequested = true
                                                Toast.makeText(
                                                    context,
                                                    "📲 مین ایڈمن کے موبائل ایپ پر درخواست بھیج دی گئی ہے!",
                                                    Toast.LENGTH_LONG
                                                ).show()
                                            }.onFailure { err ->
                                                val localReq = viewModel.requestLinkSecondaryDevice(
                                                    phoneNumber = mainAdminPhoneInput.trim(),
                                                    deviceName = thisDeviceNameInput.trim()
                                                )
                                                if (localReq != null) {
                                                    coroutineScope.launch {
                                                        SmsOtpService.dispatchOtpToSim(context, mainAdminPhoneInput.trim(), localReq.otpCode)
                                                        isLinkOtpRequested = true
                                                        Toast.makeText(
                                                            context,
                                                            "📲 درخواست بھیج دی گئی (${err.localizedMessage ?: "SMS Fallback"})",
                                                            Toast.LENGTH_LONG
                                                        ).show()
                                                    }
                                                } else {
                                                    Toast.makeText(
                                                        context,
                                                        "⛔ Self-pairing blocked: اپنے ہی Main Admin نمبر پر لنک نہیں ہو سکتا۔",
                                                        Toast.LENGTH_LONG
                                                    ).show()
                                                }
                                            }
                                        }
                                    } else {
                                        Toast.makeText(context, "درست 11 ہندسوں کا موبائل نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                enabled = !isSendingOtp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("request_link_otp_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (isSendingOtp) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Default.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("مین موبائل پر آن لائن درخواست بھیجیں", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        } else {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(containerColor = adaptiveWarningContainer())
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = adaptiveWarningText())
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "مین ایڈمن کے موبائل پر منظوری کی اسکرین آ گئی ہے۔ ان کے Allow کرنے پر ملا 6 ہندسوں کا OTP درج کریں:",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = adaptiveWarningText()
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = enteredPairingOtp,
                                onValueChange = { if (it.length <= 6) enteredPairingOtp = it },
                                label = { Text("6 ہندسوں کا پیئرنگ OTP درج کریں *") },
                                leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pairing_otp_screen_input")
                            )

                            Button(
                                onClick = {
                                    val cloudReq = remotePairingSession
                                    if (cloudReq != null) {
                                        viewModel.verifyRemoteOtpAndLink(
                                            requestId = cloudReq.requestId,
                                            enteredOtp = enteredPairingOtp.trim(),
                                            deviceName = thisDeviceNameInput.trim()
                                        ) { res ->
                                            res.onSuccess {
                                                if (thisUserNameInput.isNotBlank()) {
                                                    DeviceRegistrationManager.setRegisteredUserName(context, thisUserNameInput.trim())
                                                    viewModel.refreshDeviceAuthState()
                                                }
                                                Toast.makeText(context, "🎉 مبارک ہو! ڈیوائس کامیابی سے لنک ہو گئی!", Toast.LENGTH_LONG).show()
                                                selectedTab = 0
                                            }.onFailure { err ->
                                                Toast.makeText(context, "❌ ${err.localizedMessage ?: "غلط OTP کوڈ"}", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    } else {
                                        val success = viewModel.verifyAndLinkSecondaryDevice(
                                            phoneNumber = mainAdminPhoneInput.trim(),
                                            enteredOtp = enteredPairingOtp.trim(),
                                            deviceName = thisDeviceNameInput.trim()
                                        )
                                        if (success) {
                                            if (thisUserNameInput.isNotBlank()) {
                                                DeviceRegistrationManager.setRegisteredUserName(context, thisUserNameInput.trim())
                                                viewModel.refreshDeviceAuthState()
                                            }
                                            Toast.makeText(context, "🎉 ڈیوائس کامیابی سے لنک ہو گئی!", Toast.LENGTH_LONG).show()
                                            selectedTab = 0
                                        } else {
                                            Toast.makeText(context, "❌ غلط OTP کوڈ۔ دوبارہ چیک کریں۔", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("verify_link_screen_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("لنکنگ مکمل کریں (Complete Linking)", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            TextButton(
                                onClick = { isLinkOtpRequested = false },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text("فون نمبر تبدیل کریں")
                            }
                        }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // TAB 2: EASY 3-STEP GUIDE
        // =========================================================================
        if (selectedTab == 2) {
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
                        Text(
                            text = "📱 ایک اکاؤنٹ کو 2 موبائل میں چلانے کا آسان طریقہ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = adaptiveBrandAccent()
                        )
                        HorizontalDivider()
                        StepItem(
                            num = "1",
                            title = "مین موبائل پر OTP یا QR بنائیں",
                            desc = "پہلے ٹیب میں جائیں، 'Read & Write' یا 'Read-Only' منتخب کر کے '6 ہندسوں کا لنک OTP بنائیں' دبائیں۔"
                        )
                        StepItem(
                            num = "2",
                            title = "ویب/شیئر یا SMS میسج سے OTP بھیجیں",
                            desc = "آپ کو 2 آسان بٹن ملیں گے: (1) 'Web/App پر OTP شیئر کریں' (WhatsApp/ویب)، (2) 'OTP میسج بھیجیں / Messages ایپ کھولیں'۔ قریب ہوں تو QR اسکین بھی ہو جاتا ہے۔"
                        )
                        StepItem(
                            num = "3",
                            title = "2nd موبائل میں 6 ہندسوں کا OTP درج کریں",
                            desc = "دوسرے موبائل میں '2. 2nd فون جوڑیں' کھولیں، وہی 6 ہندسوں کا OTP درج کریں اور فوراً 'Connect Now' دبائیں۔ اب دونوں موبائلز آٹو سنک رہیں گے!"
                        )
                        StepItem(
                            num = "4",
                            title = "آف لائن + آن لائن آٹو سنک",
                            desc = "اگر انٹرنیٹ نہ ہو تب بھی دونوں موبائل کام کرتے رہیں گے۔ انٹرنیٹ آتے ہی سارا کھاتہ، بلز اور ڈائری خودکار اپڈیٹ ہو جائیں گے۔"
                        )
                    }
                }
            }
        }
    }

    if (showQrScannerModal) {
        BarcodeScannerModal(
            viewModel = viewModel,
            onDismiss = { showQrScannerModal = false },
            customTitle = "Scan Main Phone Barcode",
            customSubtitle = "مین فون پر نظر آنے والا QR بارکوڈ اسکین کریں",
            onQrCodeScanned = { scannedCode ->
                val lanInvite = WifiPairingManager.parseMainBarcodePayload(scannedCode)
                if (lanInvite != null) {
                    val isSelfQr = lanInvite.senderDeviceId.isNotBlank() && (
                        lanInvite.senderDeviceId == rawDeviceAuth.deviceId ||
                            (rawDeviceAuth.ownDeviceId.isNotBlank() && lanInvite.senderDeviceId == rawDeviceAuth.ownDeviceId)
                        )
                    if (isSelfQr) {
                        Toast.makeText(context, "❌ آپ اپنی ہی ڈیوائس کا QR کوڈ اسکین نہیں کر سکتے۔", Toast.LENGTH_LONG).show()
                        return@BarcodeScannerModal
                    }
                    isConnectingWifiLan = true
                    coroutineScope.launch {
                        val connRes = WifiPairingManager.connectToMainHost(lanInvite, thisDeviceNameInput)
                        connRes.onSuccess { grant ->
                            viewModel.completeWifiLanLink(grant, thisDeviceNameInput, thisUserNameInput) { res ->
                                isConnectingWifiLan = false
                                res.onSuccess { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    selectedTab = 0
                                }.onFailure { err ->
                                    Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }.onFailure { err ->
                            isConnectingWifiLan = false
                            Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }
                } else {
                    viewModel.linkDeviceWithDirectOtp(
                        enteredOtpOrToken = scannedCode,
                        deviceName = thisDeviceNameInput.trim().ifBlank { "Counter Phone" },
                        staffUserName = thisUserNameInput.trim()
                    ) { res ->
                        res.onSuccess { msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            selectedTab = 0
                        }.onFailure { err ->
                            Toast.makeText(context, "❌ QR لنکنگ ناکام: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        )
    }

    if (showMainScannerModal) {
        BarcodeScannerModal(
            viewModel = viewModel,
            onDismiss = { showMainScannerModal = false },
            customTitle = "Scan 2nd Phone Barcode",
            customSubtitle = "2nd فون پر نظر آنے والا QR بارکوڈ اسکین کریں",
            onQrCodeScanned = { scannedCode ->
                val req = WifiPairingManager.parseNewDeviceBarcodePayload(scannedCode)
                if (req == null) {
                    Toast.makeText(context, "❌ یہ 2nd فون کا لنک بارکوڈ نہیں ہے۔ 2nd فون پر 'Show My Barcode' آن کریں۔", Toast.LENGTH_LONG).show()
                    return@BarcodeScannerModal
                }
                val isSelfReqQr = req.senderDeviceId.isNotBlank() && (
                    req.senderDeviceId == rawDeviceAuth.deviceId ||
                        (rawDeviceAuth.ownDeviceId.isNotBlank() && req.senderDeviceId == rawDeviceAuth.ownDeviceId)
                    )
                if (isSelfReqQr) {
                    Toast.makeText(context, "❌ یہ اسی ڈیوائس کا بارکوڈ ہے۔ براہِ کرم 2nd فون کا بارکوڈ اسکین کریں۔", Toast.LENGTH_LONG).show()
                    return@BarcodeScannerModal
                }
                val grant = WifiPairingManager.LinkGrantPayload(
                    workspaceId = deviceAuth.ownWorkspaceId.ifBlank { deviceAuth.workspaceId.ifBlank { "ws_${activeBusiness.id}" } },
                    businessName = activeBusiness.name,
                    ownerName = activeBusiness.ownerName,
                    ownerPhone = deviceAuth.registeredPhoneNumber,
                    permissionMode = selectedInvitePerm,
                    cloudInviteToken = activeQrInviteToken.orEmpty(),
                    mainDeviceName = deviceAuth.deviceName,
                    businessSyncId = activeBusiness.syncId,
                    senderDeviceId = rawDeviceAuth.ownDeviceId.ifBlank { rawDeviceAuth.deviceId }
                )
                coroutineScope.launch {
                    val pushRes = WifiPairingManager.pushGrantToNewDevice(req, grant)
                    pushRes.onSuccess {
                        viewModel.recordScannedLanDevice(req.deviceName, selectedInvitePerm)
                        Toast.makeText(context, "🎉 '${req.deviceName}' بارکوڈ اسکین کر کے لنک ہو گیا!", Toast.LENGTH_LONG).show()
                    }.onFailure { err ->
                        Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                }
            }
        )
    }

    if (showAddOtherDeviceDialog) {
        AlertDialog(
            onDismissRequest = { showAddOtherDeviceDialog = false },
            title = { Text("📱 نیا کاؤنٹر موبائل شامل کریں", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ہر انٹری اور ڈیلیٹ کے ساتھ اس ڈیوائس کا نام ریکارڈ ہو گا:",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                    OutlinedTextField(
                        value = newDeviceNameInput,
                        onValueChange = { newDeviceNameInput = it },
                        label = { Text("Device Label (e.g. کاؤنٹر 2) *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("new_device_name_input")
                    )
                    OutlinedTextField(
                        value = newDeviceRoleInput,
                        onValueChange = { newDeviceRoleInput = it },
                        label = { Text("User Role") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newDevicePhoneInput,
                        onValueChange = { newDevicePhoneInput = it },
                        label = { Text("Phone Number") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = newDevicePermMode == DeviceAuthInfo.PERMISSION_READ_WRITE,
                            onClick = { newDevicePermMode = DeviceAuthInfo.PERMISSION_READ_WRITE },
                            label = { Text("Read & Write", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = newDevicePermMode == DeviceAuthInfo.PERMISSION_READ_ONLY,
                            onClick = { newDevicePermMode = DeviceAuthInfo.PERMISSION_READ_ONLY },
                            label = { Text("Read-Only", fontSize = 11.sp) }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newDeviceNameInput.isNotBlank()) {
                            viewModel.addLinkedDeviceDirectly(
                                name = newDeviceNameInput,
                                role = newDeviceRoleInput,
                                phone = newDevicePhoneInput,
                                permissionMode = newDevicePermMode
                            )
                            showAddOtherDeviceDialog = false
                            Toast.makeText(context, "✅ '${newDeviceNameInput}' شامل کر دیا گیا!", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.testTag("save_new_device_button")
                ) {
                    Text("Save Device")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddOtherDeviceDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (deviceToUnlink != null) {
        AlertDialog(
            onDismissRequest = { deviceToUnlink = null },
            title = { Text("ڈیوائس منقطع کریں؟ (Unlink Device)") },
            text = { Text("کیا آپ '${deviceToUnlink!!.deviceName}' کی رسائی ختم کرنا چاہتے ہیں؟") },
            confirmButton = {
                Button(
                    onClick = {
                        val id = deviceToUnlink!!.deviceId
                        deviceToUnlink = null
                        viewModel.unlinkDevice(id)
                        Toast.makeText(context, "ڈیوائس منقطع کر دی گئی", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonLoss)
                ) {
                    Text("Unlink")
                }
            },
            dismissButton = {
                TextButton(onClick = { deviceToUnlink = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun StepItem(num: String, title: String, desc: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(NavyPrimary),
            contentAlignment = Alignment.Center
        ) {
            Text(num, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(desc, style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
        }
    }
}
