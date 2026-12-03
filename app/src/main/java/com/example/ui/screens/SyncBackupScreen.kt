package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Laptop
import androidx.compose.material.icons.filled.OfflinePin
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Sync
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
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.AutoBackupManager
import com.example.data.BackupContent
import com.example.data.BackupManager
import com.example.ui.VyaparViewModel
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.CloudSyncState
import com.example.data.cloud.ConnectivityStatus
import com.example.util.BackupSummaryFormatter
import com.example.util.CloudConsoleNavigator
import com.example.util.EscrowVaultHelper
import com.example.util.GoogleAuthErrorKind
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.CrimsonLoss
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalAppDisplayMetrics
import com.example.ui.theme.LocalIsDarkTheme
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
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SyncBackupScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val allBusinesses by viewModel.allBusinesses.collectAsStateWithLifecycle()

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val internetReachable by viewModel.internetReachable.collectAsStateWithLifecycle()
    val connectivityStatus by viewModel.connectivityStatus.collectAsStateWithLifecycle()
    val googleAuthDiagnostic by viewModel.googleAuthDiagnostic.collectAsStateWithLifecycle()
    val offlineFallbackBanner by viewModel.offlineFallbackBanner.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val lastCloudSyncTime by viewModel.lastCloudSyncTime.collectAsStateWithLifecycle()
    val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val failedSyncCount by viewModel.failedSyncCount.collectAsStateWithLifecycle()
    val unresolvedConflicts by viewModel.unresolvedConflicts.collectAsStateWithLifecycle()

    val deviceAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val registeredGmail by viewModel.registeredGmail.collectAsStateWithLifecycle()
    val originalAdminGmail by viewModel.originalAdminGmail.collectAsStateWithLifecycle()
    val isDriveAuthorized by viewModel.isDriveAuthorized.collectAsStateWithLifecycle()
    val driveNeedsConsent by viewModel.driveNeedsConsent.collectAsStateWithLifecycle()
    val autoDriveSyncEnabled by viewModel.autoDriveSyncEnabled.collectAsStateWithLifecycle()
    val lastDriveSyncTime by viewModel.lastDriveSyncTime.collectAsStateWithLifecycle()
    val lastCloudVaultSyncTime by viewModel.lastCloudVaultSyncTime.collectAsStateWithLifecycle()
    val cloudVaultError by viewModel.cloudVaultError.collectAsStateWithLifecycle()
    val lastDriveSyncError by viewModel.lastDriveSyncError.collectAsStateWithLifecycle()
    val isDriveSyncing by viewModel.isDriveSyncing.collectAsStateWithLifecycle()
    val lastEscrowSyncTime by viewModel.lastEscrowSyncTime.collectAsStateWithLifecycle()
    val autoSyncCountdownSec by viewModel.autoSyncCountdownSec.collectAsStateWithLifecycle()
    val isAutoSyncLoopActive by viewModel.isAutoSyncLoopActive.collectAsStateWithLifecycle()
    val isGoogleSigningIn by viewModel.isGoogleSignInInProgress.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })

    var showEmailCloudForm by rememberSaveable { mutableStateOf(false) }
    var emailCloudInput by rememberSaveable { mutableStateOf("") }
    var emailCloudPassword by remember { mutableStateOf("") }
    var showEmailCloudPassword by remember { mutableStateOf(false) }
    var showConsoleSetupCard by rememberSaveable { mutableStateOf(false) }

    var shareScope by remember { mutableStateOf("SINGLE_BUSINESS") } // "SINGLE_BUSINESS" or "ALL_BUSINESSES"

    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val autoBackupIntervalHours by viewModel.autoBackupIntervalHours.collectAsStateWithLifecycle()
    val lastAutoBackupTime by viewModel.lastAutoBackupTime.collectAsStateWithLifecycle()
    val lastAutoBackupStatus by viewModel.lastAutoBackupStatus.collectAsStateWithLifecycle()
    val autoBackupFiles by viewModel.autoBackupFiles.collectAsStateWithLifecycle()
    val publicDownloadBackups by viewModel.publicDownloadBackups.collectAsStateWithLifecycle()
    val lastBackupSizeBytes by viewModel.lastBackupSizeBytes.collectAsStateWithLifecycle()
    val isOneTapBackupInProgress by viewModel.isOneTapBackupInProgress.collectAsStateWithLifecycle()
    val metrics = LocalAppDisplayMetrics.current

    var showRestoreDialog by remember { mutableStateOf(false) }
    var restoreJsonText by remember { mutableStateOf("") }
    var isProcessing by remember { mutableStateOf(false) }

    // Confirmation for file restore from Drive / local storage
    var pendingRestoreContent by remember { mutableStateOf<String?>(null) }
    var pendingRestoreFileName by remember { mutableStateOf("") }
    var pendingDriveRestoreIntent by remember { mutableStateOf(false) }

    // Cache of exported JSON when user wants to save to Android storage
    var pendingJsonForStorage by remember { mutableStateOf<String?>(null) }

    // Helper functions for isolated single business export vs all businesses export
    suspend fun getExportJson(): String {
        return if (shareScope == "SINGLE_BUSINESS") {
            viewModel.exportSingleBusinessBackupJson()
        } else {
            viewModel.exportBackupJson()
        }
    }

    suspend fun getExportHtml(): String {
        return if (shareScope == "SINGLE_BUSINESS") {
            viewModel.exportSingleBusinessLaptopHtml()
        } else {
            viewModel.exportLaptopDashboardHtml()
        }
    }

    // List of internal local backups
    val localBackups = remember { mutableStateListOf<File>() }

    fun refreshLocalBackups() {
        localBackups.clear()
        localBackups.addAll(BackupManager.listLocalSavedBackups(context))
        viewModel.refreshAutoBackupState()
        viewModel.refreshPublicDownloadBackups()
    }

    LaunchedEffect(Unit) {
        refreshLocalBackups()
    }

    // Android Storage Access Framework (SAF) Launcher to save file to local phone storage
    val saveToDeviceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val json = pendingJsonForStorage ?: getExportJson()
                val success = BackupManager.writeToUri(context, uri, json)
                if (success) {
                    Toast.makeText(context, "✅ Backup saved successfully to phone storage!", Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(context, "❌ Error saving backup file to device.", Toast.LENGTH_LONG).show()
                }
                pendingJsonForStorage = null
            }
        }
    }

    // Zero-OAuth Cloud Vault Snapshot handles automatic cloud backup without Google verification popups
    val driveConsentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        viewModel.handleDriveConsentResult(
            data = result.data,
            restoreInstead = pendingDriveRestoreIntent
        ) { fileName, json ->
            pendingRestoreContent = json
            pendingRestoreFileName = fileName
        }
    }

    // Android SAF Launcher to open and restore backup file from Google Drive or Phone Storage
    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val fileContent = BackupManager.readFromUri(context, uri)
                if (fileContent != null && viewModel.parseBackupPreview(fileContent) != null) {
                    pendingRestoreContent = fileContent
                    pendingRestoreFileName = uri.lastPathSegment ?: "backup.json"
                } else {
                    Toast.makeText(context, "❌ Selected file is invalid or failed checksum verification.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("sync_backup_screen"),
        contentPadding = PaddingValues(metrics.screenPaddingDp.dp),
        verticalArrangement = Arrangement.spacedBy(metrics.itemSpacingDp.dp)
    ) {
        // Screen Header
        item {
            Text(
                text = "Backups & Multi-Device Sync",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Google Drive (Gmail) اور Android Phone (آف لائن) دونوں بیک اپ کے اختیارات دستیاب ہیں",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Prominent Backup Summary + One-Tap Backup Now Card
        item {
            val latestBackupTs = BackupSummaryFormatter.latestBackupTimestamp(
                lastCloudSyncTime,
                lastCloudVaultSyncTime,
                lastDriveSyncTime,
                lastEscrowSyncTime,
                lastAutoBackupTime,
                publicDownloadBackups.firstOrNull()?.lastModifiedMillis ?: 0L
            )
            val latestBackupText = if (latestBackupTs > 0L) {
                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(latestBackupTs))
            } else {
                "ابھی کوئی بیک اپ نہیں بنا"
            }
            val effectiveBytes = maxOf(
                lastBackupSizeBytes,
                publicDownloadBackups.firstOrNull()?.sizeBytes ?: 0L,
                autoBackupFiles.firstOrNull()?.length() ?: 0L
            )
            val sizeSummary = BackupSummaryFormatter.formatSizeBytes(effectiveBytes)
            val locationsSummary = BackupSummaryFormatter.resolveStorageLocations(
                hasCloudVault = lastCloudSyncTime > 0L || lastCloudVaultSyncTime > 0L || lastEscrowSyncTime > 0L || firebaseUser != null,
                hasGoogleDrive = lastDriveSyncTime > 0L || isDriveAuthorized,
                hasPublicDownloadsBackup = publicDownloadBackups.isNotEmpty() || AutoBackupManager.isAutoBackupEnabled(context)
            )
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("backup_summary_one_tap_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = "Backup Summary",
                                tint = adaptiveBrandAccent()
                            )
                            Text(
                                text = "Backup Summary • بیک اپ خلاصہ",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (latestBackupTs > 0L) adaptiveSuccessContainer() else adaptiveWarningContainer()
                        ) {
                            Text(
                                text = sizeSummary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (latestBackupTs > 0L) adaptiveSuccessText() else adaptiveWarningText(),
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                                    .testTag("backup_summary_size_badge")
                            )
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "🕒 Last Backup: $latestBackupText",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("backup_summary_timestamp")
                            )
                            Text(
                                text = "📦 Backup Size: $sizeSummary",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("backup_summary_size")
                            )
                            Text(
                                text = "📍 Locations: $locationsSummary",
                                fontSize = 11.sp,
                                color = adaptiveBrandAccent(),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag("backup_summary_locations")
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.triggerOneTapFullBackup() },
                        enabled = !isOneTapBackupInProgress,
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("one_tap_backup_now_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isOneTapBackupInProgress) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "بیک اپ بن رہا ہے...",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.SaveAlt,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "One-Tap Backup Now • ابھی مکمل بیک اپ بنائیں",
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        }

        // Live Cloud Two-Way Sync + Local Wi-Fi/LAN Fallback + Cloud Vault Auto-Sync Monitor Card
        item {
            val effectivelyOffline = !isOnline || !internetReachable ||
                connectivityStatus == ConnectivityStatus.NO_NETWORK ||
                connectivityStatus == ConnectivityStatus.NO_INTERNET_ON_NETWORK ||
                cloudSyncState == CloudSyncState.OFFLINE
            val isDriveApiDisabled = lastDriveSyncError?.contains("Google Drive API is not enabled", ignoreCase = true) == true ||
                lastDriveSyncError?.contains("Cloud Console", ignoreCase = true) == true ||
                lastDriveSyncError?.contains("accessNotConfigured", ignoreCase = true) == true
            val isDriveReconnectRequired = firebaseUser != null && !isDriveApiDisabled && (
                (lastDriveSyncError?.contains("Reconnect", ignoreCase = true) == true) ||
                    (lastDriveSyncError?.contains("Testing", ignoreCase = true) == true) ||
                    (lastDriveSyncError?.contains("403", ignoreCase = true) == true) ||
                    (lastDriveSyncError?.contains("permission expired", ignoreCase = true) == true)
                )
            val isAuthReconnectRequired = isDriveReconnectRequired || googleAuthDiagnostic != null
            val isDriveConsentPending = firebaseUser != null && !isDriveApiDisabled && !isDriveReconnectRequired && driveNeedsConsent
            val vaultHasError = !cloudVaultError.isNullOrBlank()
            val hasCloudFailure = cloudSyncState == CloudSyncState.FAILED || failedSyncCount > 0 || vaultHasError
            val containerColor = when {
                hasCloudFailure || googleAuthDiagnostic != null -> adaptiveDangerContainer()
                effectivelyOffline || connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE || pendingSyncCount > 0 || autoSyncCountdownSec > 0 || isDriveReconnectRequired || isDriveApiDisabled || isDriveConsentPending -> adaptiveWarningContainer()
                else -> adaptiveSuccessContainer()
            }
            val statusTint = when {
                hasCloudFailure || googleAuthDiagnostic != null -> adaptiveDangerText()
                effectivelyOffline || connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE || pendingSyncCount > 0 || autoSyncCountdownSec > 0 || isDriveReconnectRequired || isDriveApiDisabled || isDriveConsentPending -> adaptiveWarningText()
                else -> adaptiveSuccessText()
            }
            val syncBadge = when {
                !effectivelyOffline && (cloudSyncState == CloudSyncState.SYNCING || isDriveSyncing) -> "Syncing"
                hasCloudFailure -> "Cloud Sync / Vault Issue (${connectivityStatus.label})"
                googleAuthDiagnostic != null -> "Google Account Attention"
                connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE -> connectivityStatus.label
                !effectivelyOffline && autoSyncCountdownSec > 0 -> "Automatic Retry Scheduled (${connectivityStatus.label})"
                !effectivelyOffline && pendingSyncCount > 0 -> "Pending Sync ($pendingSyncCount) • ${connectivityStatus.label}"
                effectivelyOffline && !offlineFallbackBanner.isNullOrBlank() -> "${connectivityStatus.label} • ${offlineFallbackBanner!!}"
                effectivelyOffline -> connectivityStatus.label
                else -> connectivityStatus.label
            }
            val cloudVaultStatusLabel = when {
                firebaseUser == null -> "Sign in (Google or Email) to activate Cloud Backup"
                isDriveSyncing -> "Uploading Cloud Vault..."
                vaultHasError -> "Cloud Vault Failed — Tap Retry below"
                lastCloudVaultSyncTime > 0L || lastEscrowSyncTime > 0L -> "Cloud Vault Active (Firestore)"
                lastCloudSyncTime > 0L -> "Cloud Records Synced (Tap Backup for Vault)"
                else -> "Ready • First Cloud Backup Pending"
            }
            val driveCopyStatusLabel = when {
                isDriveSyncing -> "Uploading Drive Copy..."
                isDriveApiDisabled -> "Drive API Not Enabled (Optional)"
                isDriveReconnectRequired -> "Drive Needs Reconnect / OAuth Publish"
                isDriveConsentPending -> "Tap Allow for Google Drive Copy"
                !lastDriveSyncError.isNullOrBlank() -> "Drive Notice (Cloud Vault Independent)"
                lastDriveSyncTime > 0L -> "Synced (${SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(lastDriveSyncTime))})"
                isDriveAuthorized -> "Connected"
                else -> if (autoDriveSyncEnabled) "Optional (Tap Allow)" else "Off"
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth().testTag("cloud_sync_monitor_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = containerColor)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Box(
                                modifier = Modifier
                                    .size(46.dp)
                                    .clip(CircleShape)
                                    .background(statusTint.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (!effectivelyOffline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                    contentDescription = null,
                                    tint = statusTint,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = syncBadge,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = statusTint
                                )
                                val lastTimeText = if (lastCloudSyncTime > 0L)
                                    SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(lastCloudSyncTime))
                                else "Not synced yet"
                                val detailText = if (effectivelyOffline) {
                                    if (pendingSyncCount > 0) {
                                        "Offline – Saved Locally • $pendingSyncCount Pending • Last Cloud: $lastTimeText"
                                    } else {
                                        "Offline – Saved Locally • Last Cloud: $lastTimeText"
                                    }
                                } else {
                                    "Last Cloud Sync: $lastTimeText • Pending: $pendingSyncCount • Failed: $failedSyncCount"
                                }
                                Text(
                                    text = detailText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = statusTint
                                )
                            }
                        }
                    }

                    // 10-Second Auto-Sync Live Countdown Banner (only while internet is reachable)
                    if (!effectivelyOffline && (autoSyncCountdownSec > 0 || isDriveSyncing || cloudSyncState == CloudSyncState.SYNCING || (isAutoSyncLoopActive && pendingSyncCount > 0))) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("autosync_countdown_banner"),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Schedule, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(18.dp))
                                Text(
                                    text = when {
                                        isDriveSyncing -> "☁️ Cloud Vault بیک اپ اپ لوڈ ہو رہا ہے..."
                                        cloudSyncState == CloudSyncState.SYNCING -> "🔄 کلاؤڈ ریکارڈز سنک ہو رہے ہیں..."
                                        autoSyncCountdownSec > 0 -> "⏱️ خودکار سنک • Next retry in ${autoSyncCountdownSec}s"
                                        else -> "🔄 خودکار سنک لوپ جاری ہے (Local + Cloud + Wi-Fi/Data)"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent()
                                )
                            }
                        }
                    }

                    // Registered Gmail Identity & Drive Role Card
                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("gmail_drive_identity_box"),
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "📧 Registered Gmail: ${registeredGmail.ifBlank { "Google Account Not Connected" }}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (deviceAuth.isPrimaryAdmin)
                                            "👑 Original Master Gmail (Full Data Backup + Restore)"
                                        else
                                            "📱 Linked Device Gmail (Save-Only Copy) • مین ایڈمن کی تفصیل خفیہ ہے",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (deviceAuth.isPrimaryAdmin) adaptiveSuccessText() else adaptiveBrandAccent()
                                    )
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    val vaultTimeText = if (lastCloudVaultSyncTime > 0L)
                                        SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(lastCloudVaultSyncTime))
                                    else "Pending first cloud backup"
                                    Text(
                                        text = if (firebaseUser != null) "☁️ Cloud Vault: $cloudVaultStatusLabel" else "📱 Offline – Working Locally (Local Storage Active)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = when {
                                            firebaseUser == null -> adaptiveBrandAccent()
                                            vaultHasError -> adaptiveDangerText()
                                            isDriveSyncing -> adaptiveBrandAccent()
                                            lastCloudVaultSyncTime > 0L || lastEscrowSyncTime > 0L -> adaptiveSuccessText()
                                            else -> adaptiveWarningText()
                                        }
                                    )
                                    Text(
                                        text = "🕒 Last Cloud Vault: $vaultTimeText",
                                        fontSize = 10.5.sp,
                                        color = adaptiveSecondaryText()
                                    )
                                    Text(
                                        text = "📦 Google Drive Copy: $driveCopyStatusLabel",
                                        fontSize = 10.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = when {
                                            isDriveReconnectRequired -> adaptiveDangerText()
                                            isDriveApiDisabled || isDriveConsentPending -> adaptiveWarningText()
                                            lastDriveSyncTime > 0L -> adaptiveSuccessText()
                                            else -> adaptiveSecondaryText()
                                        }
                                    )
                                }
                                Switch(
                                    checked = autoDriveSyncEnabled,
                                    onCheckedChange = { viewModel.toggleAutoDriveSync(it) },
                                    modifier = Modifier.testTag("auto_drive_sync_switch"),
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = EmeraldProfit)
                                )
                            }

                            if (!lastDriveSyncError.isNullOrBlank() || isDriveReconnectRequired) {
                                Text(
                                    text = "Google Drive Info: ${lastDriveSyncError ?: "Google Drive Permission / OAuth Reconnect Required"}",
                                    fontSize = 11.sp,
                                    color = if (isDriveReconnectRequired) adaptiveDangerText() else adaptiveWarningText(),
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (isDriveReconnectRequired) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.reconnectGoogleDrivePermission(context) { intentSender ->
                                                    pendingDriveRestoreIntent = false
                                                    driveConsentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                                }
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .defaultMinSize(minHeight = 42.dp)
                                                .testTag("reconnect_google_drive_button"),
                                            border = BorderStroke(1.2.dp, adaptiveDangerText()),
                                            shape = RoundedCornerShape(10.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Reconnect Google Account (Drive Permission)",
                                                fontSize = 11.sp,
                                                lineHeight = 14.sp,
                                                maxLines = 2,
                                                fontWeight = FontWeight.Bold,
                                                color = adaptiveDangerText()
                                            )
                                        }
                                        TextButton(
                                            onClick = { viewModel.dismissDriveErrorNotice() },
                                            modifier = Modifier.defaultMinSize(minHeight = 42.dp).testTag("dismiss_drive_notice_button")
                                        ) {
                                            Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 38.dp).testTag("drive_open_oauth_consent_button"),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Open OAuth Console (PUBLISH APP)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = { CloudConsoleNavigator.openDriveApiLibrary(context) },
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 38.dp).testTag("drive_open_api_library_button"),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Enable Drive API", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            } else if (isDriveApiDisabled) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { CloudConsoleNavigator.openDriveApiLibrary(context) },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp).testTag("sync_enable_drive_api_console_button"),
                                        border = BorderStroke(1.dp, adaptiveBrandAccent()),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("Enable Google Drive API (1-Tap Console)", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveBrandAccent())
                                    }
                                    TextButton(
                                        onClick = { viewModel.dismissDriveErrorNotice() },
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("dismiss_drive_notice_button")
                                    ) {
                                        Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else if (isDriveConsentPending || !lastDriveSyncError.isNullOrBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.reconnectGoogleDrivePermission(context) { intentSender ->
                                                pendingDriveRestoreIntent = false
                                                driveConsentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                            }
                                        },
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 40.dp)
                                            .testTag("retry_drive_permission_button"),
                                        border = BorderStroke(1.dp, adaptiveBrandAccent()),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isDriveConsentPending) "Allow Google Drive Backup" else "Retry Drive Backup",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveBrandAccent()
                                        )
                                    }
                                    TextButton(
                                        onClick = { viewModel.dismissDriveErrorNotice() },
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("dismiss_drive_notice_button")
                                    ) {
                                        Text("Dismiss", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (!cloudSyncError.isNullOrBlank() || !cloudVaultError.isNullOrBlank() || failedSyncCount > 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f), RoundedCornerShape(10.dp))
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = cloudVaultError ?: cloudSyncError ?: "Some sync records ($failedSyncCount) failed previously.",
                                    fontSize = 11.sp,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            OutlinedButton(
                                onClick = { viewModel.clearSyncErrorsAndRetry() },
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp).testTag("clear_error_and_retry_button"),
                                border = BorderStroke(1.dp, adaptiveDangerText()),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Clear Error & Retry Sync", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                            }
                        }
                    }

                    if (googleAuthDiagnostic != null) {
                        val diag = googleAuthDiagnostic!!
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("google_auth_diagnostic_card"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveDangerContainer(),
                            border = BorderStroke(1.dp, adaptiveDangerText().copy(alpha = 0.45f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                        "⚠️ Google OAuth Testing Mode / Config Error (403 / SHA)"
                                    } else {
                                        "⚠️ Google Account Issue"
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveDangerText()
                                )
                                Text(
                                    text = diag.userMessage,
                                    fontSize = 11.sp,
                                    color = adaptiveDangerText()
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { viewModel.reconnectGoogleAccount(context) },
                                        modifier = Modifier.weight(1f).defaultMinSize(minHeight = 40.dp).testTag("sync_switch_retry_google_button"),
                                        border = BorderStroke(1.dp, adaptiveDangerText()),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Switch / Retry Google", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                                    }
                                    TextButton(
                                        onClick = { viewModel.clearGoogleAuthDiagnostic() },
                                        modifier = Modifier.defaultMinSize(minHeight = 40.dp).testTag("sync_clear_auth_diagnostic_button")
                                    ) {
                                        Text("Clear Error", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                                    }
                                }
                                if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            modifier = Modifier.weight(1.3f).defaultMinSize(minHeight = 38.dp).testTag("sync_open_oauth_consent_button"),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text("Open OAuth Console (PUBLISH APP)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                CloudConsoleNavigator.copyText(
                                                    context,
                                                    CloudConsoleNavigator.buildTesterSetupSummary(context),
                                                    "SHA-1 & Console Info"
                                                )
                                            },
                                            modifier = Modifier.weight(0.7f).defaultMinSize(minHeight = 38.dp).testTag("sync_copy_sha1_button"),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            Text("Copy SHA-1", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Primary Google Sign-In & Any-Email Tester Cloud Backup Sign-In
                    if (firebaseUser == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.connectGoogleAccount(context) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("connect_gmail_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isGoogleSigningIn) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Signing in...", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Sign in with Google (Gmail لاگ ان و آٹو بیک اپ)",
                                        fontSize = 13.sp,
                                        lineHeight = 16.sp,
                                        maxLines = 2,
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = false) },
                                    enabled = !isGoogleSigningIn,
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("sync_account_picker_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Account Picker", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.openGoogleLoginScreen() },
                                    enabled = !isGoogleSigningIn,
                                    modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("sync_open_login_screen_button"),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Open Login Screen", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }

                            // Instant Tester Cloud Backup via Email/Password (Zero 403 Testing Block)
                            OutlinedButton(
                                onClick = { showEmailCloudForm = !showEmailCloudForm },
                                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 42.dp).testTag("sync_toggle_email_cloud_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, adaptiveBrandAccent())
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (showEmailCloudForm) "Email Cloud Form بند کریں" else "Any Gmail / Email Cloud Backup (بغیر 403 Block)",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent()
                                )
                            }

                            if (showEmailCloudForm || googleAuthDiagnostic?.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                Surface(
                                    modifier = Modifier.fillMaxWidth().testTag("sync_email_cloud_card"),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                                    border = BorderStroke(1.dp, adaptiveBrandAccent().copy(alpha = 0.45f))
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "☁️ فوری کلاؤڈ بیک اپ (کوئی بھی Gmail / Email — تمام ٹیسٹرز کے لیے)",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = adaptiveBrandAccent()
                                        )
                                        Text(
                                            text = "اگر Google Testing Mode (403) آ رہا ہو تو ہر ٹیسٹر یہاں اپنا Gmail اور Password لکھ کر فوراً Cloud Sync اور Cloud Vault چلا سکتا ہے۔",
                                            fontSize = 10.5.sp,
                                            color = adaptiveSecondaryText()
                                        )
                                        OutlinedTextField(
                                            value = emailCloudInput,
                                            onValueChange = { emailCloudInput = it },
                                            label = { Text("Gmail / Email Address") },
                                            placeholder = { Text("tester@gmail.com") },
                                            leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("sync_email_cloud_input")
                                        )
                                        OutlinedTextField(
                                            value = emailCloudPassword,
                                            onValueChange = { emailCloudPassword = it },
                                            label = { Text("Password (6+ characters)") },
                                            leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                            trailingIcon = {
                                                IconButton(onClick = { showEmailCloudPassword = !showEmailCloudPassword }) {
                                                    Icon(
                                                        imageVector = if (showEmailCloudPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = "Toggle password"
                                                    )
                                                }
                                            },
                                            visualTransformation = if (showEmailCloudPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth().testTag("sync_password_cloud_input")
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Button(
                                                onClick = {
                                                    viewModel.signInWithEmailOrRegisterInCloud(
                                                        email = emailCloudInput,
                                                        password = emailCloudPassword,
                                                        createAccount = false
                                                    )
                                                },
                                                enabled = !isGoogleSigningIn,
                                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                                modifier = Modifier.weight(1f).testTag("sync_email_cloud_signin_btn"),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Sign In", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    viewModel.signInWithEmailOrRegisterInCloud(
                                                        email = emailCloudInput,
                                                        password = emailCloudPassword,
                                                        createAccount = true
                                                    )
                                                },
                                                enabled = !isGoogleSigningIn,
                                                modifier = Modifier.weight(1f).testTag("sync_email_cloud_signup_btn"),
                                                shape = RoundedCornerShape(8.dp)
                                            ) {
                                                Text("Create Account", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        TextButton(
                                            onClick = { viewModel.sendCloudPasswordResetEmail(emailCloudInput) },
                                            modifier = Modifier.align(Alignment.End).testTag("sync_email_forgot_pwd_btn"),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                        ) {
                                            Text("Forgot Password?", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    } else if (isAuthReconnectRequired || googleAuthDiagnostic != null) {
                        OutlinedButton(
                            onClick = { viewModel.reconnectGoogleAccount(context) },
                            enabled = !isGoogleSigningIn,
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 46.dp).testTag("reconnect_google_account_button"),
                            border = BorderStroke(1.2.dp, adaptiveBrandAccent()),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Reconnect Google Account (Refresh Session)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { viewModel.reconnectGoogleAccount(context) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp).testTag("sync_switch_google_account_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Switch Gmail", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { viewModel.signOutGoogleAccount(context, openLoginAfter = true) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp).testTag("sync_sign_out_google_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Sign Out", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = { viewModel.forceManualSyncNow() },
                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("sync_screen_manual_sync_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sync Now (Cloud + Vault)",
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (failedSyncCount > 0) {
                            OutlinedButton(
                                onClick = { viewModel.retryFailedSync() },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 48.dp).testTag("sync_screen_retry_failed_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, tint = adaptiveDangerText(), modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Retry Failed ($failedSyncCount)",
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                viewModel.backupToGoogleDrive { intentSender ->
                                    pendingDriveRestoreIntent = false
                                    driveConsentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 46.dp)
                                .testTag("backup_to_google_drive_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Backup to Google Drive",
                                fontSize = 11.5.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                        }
                        if (deviceAuth.isPrimaryAdmin) {
                            OutlinedButton(
                                onClick = {
                                    viewModel.restoreFromGoogleDrive(
                                        onNeedsConsent = { intentSender ->
                                            pendingDriveRestoreIntent = true
                                            driveConsentLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
                                        },
                                        onBackupDownloaded = { fileName, json ->
                                            pendingRestoreContent = json
                                            pendingRestoreFileName = fileName
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 46.dp)
                                    .testTag("restore_from_google_drive_only_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Drive Restore",
                                    fontSize = 11.5.sp,
                                    lineHeight = 14.sp,
                                    maxLines = 2,
                                    textAlign = TextAlign.Center,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (deviceAuth.isPrimaryAdmin) {
                        OutlinedButton(
                            onClick = {
                                viewModel.restoreMasterFromCloudVault { fileName, json ->
                                    pendingRestoreContent = json
                                    pendingRestoreFileName = fileName
                                }
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 48.dp).testTag("restore_from_drive_button"),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Restore from Cloud Master Backup",
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    } else {
                        Text(
                            text = "ℹ️ لنکڈ ڈیوائس پر یہ Gmail صرف سیو کاپی (Save-Only) کے لیے ہے؛ مکمل Master Restore صرف مین ایڈمن کے Original Gmail پر دستیاب ہے۔",
                            fontSize = 11.sp,
                            color = adaptiveSecondaryText()
                        )
                    }
                }
            }
        }

        // 1-Tap Google Cloud Console & OAuth Setup Card (for Owner / Testers)
        item {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cloud_console_setup_card"),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, adaptiveBrandAccent().copy(alpha = 0.35f))
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showConsoleSetupCard = !showConsoleSetupCard },
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "🛠️ 1-Tap Google Cloud Console Setup (Owner / Testers)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "OAuth Consent Screen (PUBLISH APP)، Drive API Enable اور SHA-1 براہِ راست کھولیں",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )
                        }
                        Text(
                            text = if (showConsoleSetupCard) "Hide ▲" else "Open ▼",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = adaptiveBrandAccent()
                        )
                    }

                    if (showConsoleSetupCard) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        Text(
                            text = "Project: ${CloudConsoleNavigator.resolveProjectId(context)} • آپ صرف براؤزر میں 'PUBLISH APP' یا 'ENABLE' پر کلک کریں؛ ہر یوزر کے لیے Gmail Sign-In اور Google Drive کھل جائے گا۔",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 44.dp).testTag("console_open_oauth_consent_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("1. Open OAuth Consent Screen → Click PUBLISH APP", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { CloudConsoleNavigator.openDriveApiLibrary(context) },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp).testTag("console_open_drive_api_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("2. Enable Drive API", fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = { CloudConsoleNavigator.openFirebaseAuthProviders(context) },
                                modifier = Modifier.weight(1f).defaultMinSize(minHeight = 42.dp).testTag("console_open_firebase_auth_btn"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("3. Auth Providers", fontSize = 11.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                CloudConsoleNavigator.copyText(
                                    context,
                                    CloudConsoleNavigator.buildTesterSetupSummary(context),
                                    "Cloud Setup + SHA-1 Summary"
                                )
                            },
                            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 40.dp).testTag("console_copy_summary_btn"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Package Name + SHA-1 + Console Links", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Unresolved Multi-Device Sync Conflicts Card
        if (unresolvedConflicts.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth().testTag("sync_conflicts_section"),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = adaptiveWarningContainer()),
                    border = BorderStroke(1.5.dp, adaptiveWarningText().copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = adaptiveWarningText())
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Sync Conflicts Detected (${unresolvedConflicts.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveWarningText()
                                )
                                Text(
                                    text = "Same record modified on multiple devices. Review before choosing:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = adaptiveSecondaryText()
                                )
                            }
                        }

                        unresolvedConflicts.forEach { conflict ->
                            OutlinedCard(
                                modifier = Modifier.fillMaxWidth().testTag("conflict_card_${conflict.id}"),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "${conflict.entityType} • ${conflict.recordLabel}",
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveBrandAccent()
                                    )
                                    Text(
                                        text = "Local: ${conflict.localSummary} (Rev ${conflict.localRevision})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Cloud: ${conflict.cloudSummary} (Device: ${conflict.cloudUpdatedByDevice.ifBlank { "Other" }}, Rev ${conflict.cloudRevision})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = adaptiveSecondaryText()
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { viewModel.resolveConflictKeepLocal(conflict.id) },
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("conflict_keep_local_${conflict.id}"),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                        ) {
                                            Text("Keep Local", fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
                                        }
                                        Button(
                                            onClick = { viewModel.resolveConflictUseCloud(conflict.id) },
                                            modifier = Modifier.weight(1f).defaultMinSize(minHeight = 44.dp).testTag("conflict_use_cloud_${conflict.id}"),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit)
                                        ) {
                                            Text("Use Cloud", fontSize = 11.sp, lineHeight = 14.sp, maxLines = 2, textAlign = TextAlign.Center, color = Color.White, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // FEATURE: SHARING SCOPE (شیئرنگ کا دائرہ کار)
        // ایک سے زیادہ کاروبار کے لیے الگ الگ شیئرنگ
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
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
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = adaptiveBrandAccent())
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("Scope of Sharing (شیئرنگ کا دائرہ کار)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text("منتخب کریں کہ کون سا کاروبار شیئر کرنا ہے", style = MaterialTheme.typography.labelSmall, color = adaptiveSecondaryText())
                        }
                    }

                    Text(
                        text = "اگر آپ دوسرے موبائل، لیپ ٹاپ یا کسی سیلز مین کے ساتھ ڈیٹا شیئر کر رہے ہیں، تو آپ صرف منتخب دکان شیئر کر سکتے ہیں تاکہ دیگر کاروبار مکمل محفوظ رہیں:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = shareScope == "SINGLE_BUSINESS",
                            onClick = { shareScope = "SINGLE_BUSINESS" },
                            label = {
                                Text(
                                    text = "صرف ${activeBusiness?.name ?: "موجودہ دکان"} (محفوظ)",
                                    fontSize = 11.sp,
                                    fontWeight = if (shareScope == "SINGLE_BUSINESS") FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EmeraldProfit,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1.2f).testTag("scope_single_business_chip")
                        )

                        FilterChip(
                            selected = shareScope == "ALL_BUSINESSES",
                            onClick = { shareScope = "ALL_BUSINESSES" },
                            label = {
                                Text(
                                    text = "تمام دکانیں (${allBusinesses.size})",
                                    fontSize = 11.sp,
                                    fontWeight = if (shareScope == "ALL_BUSINESSES") FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(0.9f).testTag("scope_all_businesses_chip")
                        )
                    }

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (shareScope == "SINGLE_BUSINESS") adaptiveSuccessContainer() else MaterialTheme.colorScheme.surfaceVariant
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (shareScope == "SINGLE_BUSINESS") Icons.Default.CheckCircle else Icons.Default.Sync,
                                contentDescription = null,
                                tint = if (shareScope == "SINGLE_BUSINESS") adaptiveSuccessText() else adaptiveBrandAccent(),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (shareScope == "SINGLE_BUSINESS")
                                    "دوسری ڈیوائس پر صرف '${activeBusiness?.name ?: "یہ دکان"}' کا ڈیٹا جائے گا۔ آپ کی دیگر دکانیں 100% محفوظ رہیں گی۔"
                                else
                                    "تمام ${allBusinesses.size} دکانوں اور اکاؤنٹس کا مکمل ماسٹر بیک اپ ایکسپورٹ ہو گا۔",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (shareScope == "SINGLE_BUSINESS") adaptiveSuccessText() else adaptiveSecondaryText()
                            )
                        }
                    }
                }
            }
        }

        // ==========================================
        // FEATURE: AUTOMATIC BACKUP MODE (خودکار بیک اپ)
        // 24 گھنٹے میں 2 یا 3 بار خودکار بیک اپ
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (autoBackupEnabled) adaptiveSuccessContainer() else MaterialTheme.colorScheme.surface
                ),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(if (autoBackupEnabled) adaptiveSuccessText().copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Sync,
                                contentDescription = null,
                                tint = if (autoBackupEnabled) adaptiveSuccessText() else adaptiveSecondaryText(),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Auto Backup Mode (خودکار بیک اپ)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (autoBackupEnabled) "خودکار موڈ فعال ہے (24 گھنٹے میں 2-3 بار)" else "خودکار بیک اپ بند ہے",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (autoBackupEnabled) adaptiveSuccessText() else adaptiveSecondaryText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Switch(
                            checked = autoBackupEnabled,
                            onCheckedChange = { isChecked ->
                                viewModel.toggleAutoBackup(isChecked)
                                val msg = if (isChecked) "✅ خودکار بیک اپ موڈ چالو ہو گیا!" else "خودکار بیک اپ موڈ بند کر دیا گیا"
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = EmeraldProfit,
                                checkedTrackColor = EmeraldProfit.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.testTag("auto_backup_toggle")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "ایپ خودکار طور پر تمام گاہکوں کا کھاتہ، بلز اور اسٹاک فون میموری اور کلاؤڈ میں محفوظ کرتی رہتی ہے تاکہ موبائل گم ہونے یا ایپ ڈیلیٹ ہونے پر بھی کبھی ڈیٹا ضائع نہ ہو۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    // Interval Selector: 8h (3x daily), 12h (2x daily), 24h (daily)
                    Text(
                        text = "بیک اپ شیڈول (Backup Schedule):",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = autoBackupIntervalHours == 8,
                            onClick = { viewModel.setAutoBackupIntervalHours(8) },
                            label = { Text("8 Hours (3x Daily)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1.1f).testTag("interval_8h_chip")
                        )
                        FilterChip(
                            selected = autoBackupIntervalHours == 12,
                            onClick = { viewModel.setAutoBackupIntervalHours(12) },
                            label = { Text("12 Hours (2x Daily)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(1.1f).testTag("interval_12h_chip")
                        )
                        FilterChip(
                            selected = autoBackupIntervalHours == 24,
                            onClick = { viewModel.setAutoBackupIntervalHours(24) },
                            label = { Text("Daily (24h)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = NavyPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.weight(0.9f).testTag("interval_24h_chip")
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Last Backup Status Badge
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (lastAutoBackupTime > 0) Icons.Default.CheckCircle else Icons.Default.Schedule,
                                contentDescription = null,
                                tint = if (lastAutoBackupTime > 0) EmeraldProfit else NavyPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (lastAutoBackupTime > 0)
                                        "Last Backup: ${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(lastAutoBackupTime))}"
                                    else
                                        "کوئی آٹو بیک اپ نہیں لیا گیا",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = lastAutoBackupStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.Gray,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Action buttons: Trigger Manual Now + Share Auto Backup
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                viewModel.triggerImmediateAutoBackup()
                                Toast.makeText(context, "✅ خودکار بیک اپ کامیابی سے بن گیا اور محفوظ ہو گیا!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("run_auto_backup_now_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Run Auto Backup Now",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    val json = viewModel.exportBackupJson()
                                    BackupManager.shareToDriveOrGmail(context, json, settings.shopName)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("share_backup_drive_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Sync to Drive/Gmail",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Auto Backup History / Snapshots
                    if (autoBackupFiles.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Auto-Backup Snapshots (${autoBackupFiles.size} محفوظ بیک اپ):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            autoBackupFiles.take(4).forEach { autoFile ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = autoFile.name,
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                            Text(
                                                text = "${SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault()).format(Date(autoFile.lastModified()))} • ${autoFile.length() / 1024} KB",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.Gray
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                            IconButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val json = withContext(Dispatchers.IO) {
                                                            AutoBackupManager.readPrivateBackupJson(autoFile).getOrElse { autoFile.readText() }
                                                        }
                                                        BackupManager.shareToDriveOrGmail(context, json, settings.shopName)
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Share, contentDescription = "Share", tint = NavyPrimary, modifier = Modifier.size(16.dp))
                                            }
                                            IconButton(
                                                onClick = {
                                                    coroutineScope.launch {
                                                        val readRes = withContext(Dispatchers.IO) {
                                                            AutoBackupManager.readPrivateBackupJson(autoFile)
                                                        }
                                                        readRes.onSuccess { json ->
                                                            pendingRestoreContent = json
                                                            pendingRestoreFileName = autoFile.name
                                                        }.onFailure { err ->
                                                            Toast.makeText(context, "❌ ${err.localizedMessage ?: "Backup verification failed"}", Toast.LENGTH_LONG).show()
                                                        }
                                                    }
                                                },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(Icons.Default.Restore, contentDescription = "Restore", tint = EmeraldProfit, modifier = Modifier.size(18.dp))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // OPTION 1: GOOGLE DRIVE & GMAIL CLOUD BACKUP
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = adaptiveBrandAccent(),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "1. Google Drive & Gmail Backup",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "گوگل ڈرائیو اور جی میل کلاؤڈ بیک اپ",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveBrandAccent(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "اپنے کاروبار کا مکمل ڈیٹا فائل کی صورت میں گوگل ڈرائیو (Save to Drive) پر اپ لوڈ کریں یا اپنے جی میل (Gmail) پر ای میل کر لیں۔ تاکہ موبائل تبدیل ہونے پر بھی محفوظ رہے۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            if (firebaseUser != null) {
                                viewModel.forceManualSyncNow()
                            } else {
                                coroutineScope.launch {
                                    isProcessing = true
                                    val json = getExportJson()
                                    isProcessing = false
                                    Toast.makeText(context, "Choose 'Save to Drive' or 'Gmail' in the share menu", Toast.LENGTH_LONG).show()
                                    val shareTitle = if (shareScope == "SINGLE_BUSINESS") (activeBusiness?.name ?: settings.shopName) else settings.shopName
                                    BackupManager.shareToDriveOrGmail(context, json, shareTitle)
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("auto_sync_my_drive_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Autorenew, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (firebaseUser != null) "Sync Cloud Vault Backup Now" else "Save to Drive / Gmail (Zero Verification)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                isProcessing = true
                                val json = getExportJson()
                                isProcessing = false
                                Toast.makeText(context, "Choose 'Save to Drive' or 'Gmail' in the share menu", Toast.LENGTH_LONG).show()
                                val shareTitle = if (shareScope == "SINGLE_BUSINESS") (activeBusiness?.name ?: settings.shopName) else settings.shopName
                                BackupManager.shareToDriveOrGmail(context, json, shareTitle)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("backup_to_drive_gmail_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (shareScope == "SINGLE_BUSINESS") "Share '${activeBusiness?.name ?: "Store"}' File (Gmail/Drive)" else "Share All Stores File (Gmail/Drive)",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                isProcessing = true
                                val html = getExportHtml()
                                isProcessing = false
                                Toast.makeText(context, "Sending Laptop Dashboard to Drive / Gmail...", Toast.LENGTH_SHORT).show()
                                val shareTitle = if (shareScope == "SINGLE_BUSINESS") (activeBusiness?.name ?: settings.shopName) else settings.shopName
                                BackupManager.shareLaptopHtmlToDriveOrGmail(context, html, shareTitle)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("send_dashboard_to_drive_gmail_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (shareScope == "SINGLE_BUSINESS") "Send '${activeBusiness?.name ?: "Store"}' Web Dashboard" else "Send Master Web Dashboard to Drive/Gmail",
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        // ==========================================
        // SERVER ESCROW RECOVERY VAULT (AUTOMATIC CLOUD FALLBACK)
        // ==========================================
        item {
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("escrow_recovery_vault_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderSpecial,
                                contentDescription = "Server Escrow Recovery Vault",
                                tint = adaptiveBrandAccent(),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Server Escrow Recovery Vault",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            val vaultTimeStr = if (lastEscrowSyncTime > 0L)
                                SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault()).format(Date(lastEscrowSyncTime))
                            else "Not backed up yet"
                            val maskedMail = EscrowVaultHelper.maskEmailForDisplay(
                                registeredGmail.ifBlank { firebaseUser?.email ?: "" }
                            ).ifBlank { "Sign in Gmail first" }
                            Text(
                                text = "Gmail Key: $maskedMail • Last Escrow: $vaultTimeStr",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }

                    Text(
                        text = "آپ کے کاروبار کی محفوظ انکرپٹڈ کاپی سرور Escrow Vault میں رکھی جاتی ہے تاکہ فون گم ہونے یا دوبارہ انسٹال کرنے پر اپنا Gmail لاگ ان کرتے ہی ڈیٹا خودکار واپس مل سکے۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                viewModel.backupToEscrowVaultNow { res ->
                                    res.onSuccess { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "⚠️ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("escrow_vault_backup_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Backup to Escrow",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                viewModel.restoreFromEscrowVaultNow(context) { res ->
                                    res.onSuccess { msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    }.onFailure { err ->
                                        Toast.makeText(context, "⚠️ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("escrow_vault_restore_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Restore Escrow",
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
        }

        // ==========================================
        // OPTION 2: ANDROID PHONE OFFLINE STORAGE BACKUP
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(adaptiveSuccessContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhoneAndroid,
                                contentDescription = null,
                                tint = adaptiveSuccessText(),
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "2. Android Phone Storage (Offline)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "اینڈرائڈ فون آف لائن میموری بیک اپ",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSuccessText(),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "بغیر انٹرنیٹ کے اپنے موبائل فون کے ڈاؤنلوڈز (Downloads)، ڈاکومنٹس یا میموری کارڈ میں بیک اپ محفوظ کریں۔ 100% آف لائن اور پرائیویٹ۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                val json = getExportJson()
                                pendingJsonForStorage = json
                                val dateFormat = SimpleDateFormat("yyyyMMdd_HHmm", Locale.getDefault())
                                val bizPrefix = if (shareScope == "SINGLE_BUSINESS") "biz_${activeBusiness?.id ?: 1}" else "all_stores"
                                val fileName = "israr_${bizPrefix}_backup_${dateFormat.format(Date())}.json"
                                saveToDeviceLauncher.launch(fileName)
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_android_offline_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.SaveAlt, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (shareScope == "SINGLE_BUSINESS") "Save '${activeBusiness?.name ?: "Store"}' to Phone (Offline)" else "Save All Stores to Phone Storage",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = {
                            val targetBizId = if (shareScope == "SINGLE_BUSINESS") activeBusiness.id else null
                            viewModel.exportBackupToPublicDownloads(targetBizId) { res ->
                                res.onSuccess { savedPath ->
                                    Toast.makeText(context, "✅ Saved to $savedPath", Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "⚠️ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("save_public_downloads_button"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "1-Tap Export to Download/IPKBIZPRO (JSON)",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            lineHeight = 15.sp,
                            maxLines = 2,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    val json = getExportJson()
                                    val file = BackupManager.saveBackupFileToAppStorage(context, json)
                                    refreshLocalBackups()
                                    Toast.makeText(context, "Quick backup saved inside app: ${file.name}", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("quick_save_offline_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Quick Save", fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, textAlign = TextAlign.Center)
                        }

                        OutlinedButton(
                            onClick = {
                                coroutineScope.launch {
                                    val json = getExportJson()
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    val clip = ClipData.newPlainText("Israr Business Backup", json)
                                    clipboard.setPrimaryClip(clip)
                                    Toast.makeText(context, "Backup JSON copied to clipboard!", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("copy_backup_json_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copy JSON", fontSize = 12.sp, lineHeight = 14.sp, maxLines = 2, textAlign = TextAlign.Center)
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Surface(
                        modifier = Modifier.fillMaxWidth().testTag("local_storage_uninstall_notice"),
                        shape = RoundedCornerShape(10.dp),
                        color = adaptiveWarningContainer(),
                        border = BorderStroke(1.dp, adaptiveWarningText().copy(alpha = 0.35f))
                    ) {
                        Text(
                            text = "ℹ️ اہم وضاحت: ایپ ان انسٹال یا موبائل ری سیٹ کرنے پر Android ایپ-پرائیویٹ اسٹوریج حذف کر دیتا ہے۔ مستقل حفاظت کے لیے Google Drive، Cloud Sync، یا 1-Tap Export (Download/IPKBIZPRO) ضرور استعمال کریں۔",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = adaptiveWarningText(),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }

        // ==========================================
        // PUBLIC Download/IPKBIZPRO BACKUPS (DISCOVERED)
        // ==========================================
        item {
            OutlinedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sync_downloads_backups_card"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.padding(metrics.cardPaddingDp.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "📁 Download/IPKBIZPRO Backups (${publicDownloadBackups.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ایپ ڈیلیٹ ہونے پر بھی Download/IPKBIZPRO اور Backup فولڈر محفوظ رہتے ہیں۔",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )
                        }
                        TextButton(onClick = { viewModel.refreshPublicDownloadBackups() }) {
                            Text("Refresh", fontSize = 12.sp)
                        }
                    }

                    if (publicDownloadBackups.isEmpty()) {
                        Text(
                            text = "کوئی فائل نہیں ملی — اوپر 1-Tap Export دبا کر یا Auto-Backup آن کر کے محفوظ کریں۔",
                            fontSize = 11.sp,
                            color = adaptiveSecondaryText()
                        )
                    } else {
                        publicDownloadBackups.take(6).forEachIndexed { idx, entry ->
                            val dateStr = if (entry.lastModifiedMillis > 0L) {
                                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(entry.lastModifiedMillis))
                            } else "Saved"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.displayName,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$dateStr • ${(entry.sizeBytes / 1024L).coerceAtLeast(1L)} KB • ${entry.relativePath}",
                                        fontSize = 10.5.sp,
                                        color = adaptiveSecondaryText(),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Button(
                                    onClick = {
                                        coroutineScope.launch {
                                            val json = withContext(Dispatchers.IO) {
                                                BackupManager.readPublicBackupEntry(context, entry)
                                            }
                                            if (json != null && viewModel.parseBackupPreview(json) != null) {
                                                pendingRestoreContent = json
                                                pendingRestoreFileName = entry.displayName
                                            } else {
                                                Toast.makeText(context, "❌ Could not verify backup file integrity.", Toast.LENGTH_LONG).show()
                                            }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                    shape = RoundedCornerShape(8.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                    modifier = Modifier.height(36.dp).testTag("downloads_restore_btn_$idx")
                                ) {
                                    Text("Restore", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // LOCAL BACKUPS SAVED ON DEVICE (LIST)
        // ==========================================
        if (localBackups.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "📱 Saved Offline Backups on Phone (${localBackups.size})",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            TextButton(onClick = { refreshLocalBackups() }) {
                                Text("Refresh", fontSize = 12.sp)
                            }
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        localBackups.take(5).forEach { file ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                    Text(
                                        text = "${SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(file.lastModified()))} • ${file.length() / 1024} KB",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.Gray
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                val json = file.readText()
                                                BackupManager.shareToDriveOrGmail(context, json, settings.shopName)
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = "Share to Drive/Gmail", modifier = Modifier.size(18.dp), tint = NavyPrimary)
                                    }
                                    IconButton(
                                        onClick = {
                                            coroutineScope.launch {
                                                val json = file.readText()
                                                val success = viewModel.restoreFromBackupJson(json)
                                                if (success) {
                                                    Toast.makeText(context, "✅ Data restored from ${file.name}", Toast.LENGTH_LONG).show()
                                                } else {
                                                    Toast.makeText(context, "❌ Error restoring from file", Toast.LENGTH_LONG).show()
                                                }
                                            }
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Restore, contentDescription = "Restore", modifier = Modifier.size(18.dp), tint = EmeraldProfit)
                                    }
                                    IconButton(
                                        onClick = {
                                            BackupManager.deleteLocalBackup(file)
                                            refreshLocalBackups()
                                        },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp), tint = CrimsonLoss)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // ==========================================
        // RESTORE FROM GOOGLE DRIVE OR ANDROID PHONE
        // ==========================================
        item {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, tint = NavyPrimary)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Restore Business Data",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "گوگل ڈرائیو یا موبائل اسٹوریج سے بیک اپ بحال کریں",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "اگر آپ نے نیا فون لیا ہے یا پرانا بیک اپ واپس لانا چاہتے ہیں، تو نیچے بٹن دبا کر گوگل ڈرائیو یا فون میموری سے بیک اپ فائل منتخب کریں۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = {
                                openDocumentLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("pick_backup_file_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Pick File (Drive/Phone)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipItem = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                if (clipItem.isNotBlank() && viewModel.parseBackupPreview(clipItem) != null) {
                                    restoreJsonText = clipItem
                                }
                                showRestoreDialog = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("open_paste_restore_dialog_button"),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Paste Code",
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                lineHeight = 14.sp,
                                maxLines = 2,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }

        // ==========================================
        // SECTION: USE ON LAPTOP & PC
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Laptop, contentDescription = null, tint = adaptiveBrandAccent())
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Use on Laptop & PC (Web Dashboard)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "لیپ ٹاپ اور کمپیوٹر پر دکان کا مکمل ڈیٹا دیکھیں",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = "یہ ویب ڈیش بورڈ فائل اپنے لیپ ٹاپ پر گوگل ڈرائیو، جی میل یا واٹس ایپ کے ذریعے بھیجیں اور گوگل کروم (Chrome) میں کھولیں۔ وہاں سے آپ پرنٹ بھی نکال سکتے ہیں اور مکمل اسٹاک دیکھ سکتے ہیں۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Button(
                        onClick = {
                            coroutineScope.launch {
                                isProcessing = true
                                val html = getExportHtml()
                                isProcessing = false
                                val shareTitle = if (shareScope == "SINGLE_BUSINESS") (activeBusiness?.name ?: settings.shopName) else settings.shopName
                                BackupManager.shareLaptopHtmlToDriveOrGmail(context, html, shareTitle)
                                Toast.makeText(context, "Exporting Laptop Web Dashboard...", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("export_laptop_dashboard_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Computer, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (shareScope == "SINGLE_BUSINESS") "Export '${activeBusiness?.name ?: "Store"}' Web Dashboard" else "Export Master Web Dashboard",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // ==========================================
        // GUIDE STEPS
        // ==========================================
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = "📖 بیک اپ اور ملٹی ڈیوائس رہنما (Guide)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    GuideStep(1, "Google Drive / Gmail", "کلک کریں 'Backup to Google Drive / Gmail' -> 'Save to Drive' منتخب کریں۔ کلاؤڈ میں ہمیشہ محفوظ رہے گا۔")
                    GuideStep(2, "Android Offline Storage", "کلک کریں 'Save to Phone Storage' -> اپنے فون کے Downloads یا Documents فولڈر میں محفوظ کریں۔ انٹرنیٹ کی ضرورت نہیں۔")
                    GuideStep(3, "بیک اپ بحال کرنا (Restore)", "کلک کریں 'Pick File (Drive/Phone)' -> ڈرائیو یا موبائل سے فائل منتخب کریں۔ سارا ڈیٹا فوری لوڈ ہو جائے گا۔")
                    GuideStep(4, "Laptop / PC پر کھولنا", "ڈیش بورڈ کو ای میل یا ڈرائیو پر بھیج کر لیپ ٹاپ براؤزر میں کھولیں۔")
                }
            }
        }
    }

    // Rich Confirmation dialog when user picks a file from Google Drive, Phone Storage, or Auto-Backup
    if (pendingRestoreContent != null) {
        val preview = remember(pendingRestoreContent) {
            viewModel.parseBackupPreview(pendingRestoreContent!!)
        }

        AlertDialog(
            onDismissRequest = { pendingRestoreContent = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Restore, contentDescription = null, tint = NavyPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore Backup (ڈیٹا بحال کریں)", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "کیا آپ درج ذیل بیک اپ فائل سے تمام ڈیٹا واپس لانا چاہتے ہیں؟",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "File: $pendingRestoreFileName",
                        style = MaterialTheme.typography.labelMedium,
                        color = NavyPrimary
                    )

                    if (preview != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer())
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (preview.exportScope == "SINGLE_BUSINESS") {
                                    Text(
                                        text = "🛡️ سنگل بزنس محفوظ بیک اپ: ${preview.businessProfile?.name ?: preview.settings?.shopName ?: "Store"}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = adaptiveSuccessText()
                                    )
                                    Text(
                                        text = "صرف اس دکان کا ڈیٹا بحال ہو گا، آپ کے دیگر کاروبار محفوظ رہیں گے۔",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = adaptiveSuccessText()
                                    )
                                } else {
                                    Text(
                                        text = "🏢 دکان: ${preview.settings?.shopName ?: "IPKbizpro"}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = adaptiveSuccessText()
                                    )
                                }
                                Text(
                                    text = "📦 کل پراڈکٹس (Items): ${preview.products.size} اشیاء",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                                Text(
                                    text = "👥 کسٹمرز و سپلائرز: ${preview.parties.size} پارٹیاں",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                                Text(
                                    text = "🧾 تمام سیلز انوائسز (Bills): ${preview.sales.size} بلز",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                                Text(
                                    text = "📒 کھاتہ لیجر ٹرانزیکشنز: ${preview.transactions.size} ریکارڈز",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                                Text(
                                    text = "💸 اخراجات (Expenses): ${preview.expenses.size} اندراجات",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                            }
                        }
                        Text(
                            text = if (preview.exportScope == "SINGLE_BUSINESS")
                                "✅ منتخب دکان کا تمام ریکارڈ بحال ہو جائے گا۔"
                            else
                                "✅ بحال کرنے پر تمام اشیاء، گاہک، بلز اور کھاتہ فوری لوڈ ہو جائے گا اور کوئی ڈیٹا ضائع نہیں ہو گا۔",
                            style = MaterialTheme.typography.bodySmall,
                            color = adaptiveSuccessText()
                        )
                    } else {
                        Text(
                            text = "Warning: This file will update and synchronize local database tables.",
                            style = MaterialTheme.typography.bodySmall,
                            color = adaptiveSecondaryText()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val content = pendingRestoreContent
                        if (content != null) {
                            coroutineScope.launch {
                                val success = viewModel.restoreFromBackupJson(content)
                                if (success) {
                                    Toast.makeText(context, "✅ مبارک ہو! تمام کسٹمرز، بلز اور اسٹاک ڈیٹا کامیابی سے بحال ہو گیا!", Toast.LENGTH_LONG).show()
                                    pendingRestoreContent = null
                                    refreshLocalBackups()
                                    viewModel.refreshAutoBackupState()
                                } else {
                                    Toast.makeText(context, "❌ Could not parse backup file. Please check format.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.testTag("confirm_file_restore_button")
                ) {
                    Text("مکمل بحال کریں (Restore All)")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestoreContent = null }) {
                    Text("منسوخ کریں (Cancel)")
                }
            }
        )
    }

    // Restore Dialog for Manual Paste
    if (showRestoreDialog) {
        val pastedPreview = remember(restoreJsonText) {
            if (restoreJsonText.isNotBlank()) viewModel.parseBackupPreview(restoreJsonText.trim()) else null
        }

        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Restore, contentDescription = null, tint = NavyPrimary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Restore Business Data (کوڈ سے بحالی)", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Paste your backup JSON text below. This will replace or update current records with the backup file data.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.Gray
                    )

                    OutlinedTextField(
                        value = restoreJsonText,
                        onValueChange = { restoreJsonText = it },
                        label = { Text("Backup JSON Content *") },
                        placeholder = { Text("{\"app\": \"IPKbizpro\"...}") },
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .testTag("restore_json_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                val clipText = clipboard.primaryClip?.getItemAt(0)?.text?.toString() ?: ""
                                if (clipText.isNotEmpty()) {
                                    restoreJsonText = clipText
                                }
                            }
                        ) {
                            Text("Paste from Clipboard")
                        }
                    }

                    if (pastedPreview != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer())
                        ) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Preview: ${pastedPreview.products.size} Products, ${pastedPreview.parties.size} Parties, ${pastedPreview.sales.size} Bills",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText()
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (restoreJsonText.isNotBlank()) {
                            coroutineScope.launch {
                                val success = viewModel.restoreFromBackupJson(restoreJsonText.trim())
                                if (success) {
                                    Toast.makeText(context, "✅ تمام کسٹمرز، بلز اور اسٹاک ڈیٹا کامیابی سے بحال ہو گیا!", Toast.LENGTH_LONG).show()
                                    showRestoreDialog = false
                                    refreshLocalBackups()
                                    viewModel.refreshAutoBackupState()
                                } else {
                                    Toast.makeText(context, "Invalid backup format. Please check the JSON text.", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                    modifier = Modifier.testTag("confirm_restore_button")
                ) {
                    Text("Restore Now")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun GuideStep(stepNumber: Int, title: String, description: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(NavyPrimary),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$stepNumber",
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = adaptiveSecondaryText())
        }
    }
}
