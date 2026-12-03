package com.example

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.EventNote
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.cloud.AppUpdatePolicy
import com.example.data.cloud.CloudSyncState
import com.example.data.cloud.ConnectivityStatus
import com.example.data.entity.CustomerParty
import com.example.ui.VyaparTab
import com.example.ui.VyaparViewModel
import com.example.ui.components.BusinessSwitcherDialog
import com.example.ui.components.GlobalSearchBarTrigger
import com.example.ui.components.GlobalSearchOverlay
import com.example.ui.components.formatDateTime
import com.example.ui.components.formatLinkedDeviceBanner
import com.example.ui.components.switchableBusinessesForDevice
import com.example.util.NotificationDeepLink
import com.example.util.configureAppCheck
import com.example.util.SearchCategory
import com.example.ui.screens.AddExpenseDialog
import com.example.ui.screens.AddPartyDialog
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.AppLockScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.DeviceOnboardingScreen
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.InvoiceReceiptDialog
import com.example.ui.screens.KhataScreen
import com.example.ui.screens.MultiDevicesScreen
import com.example.ui.screens.ProductAddEditDialog
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SalesPosScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.StockScreen
import com.example.ui.screens.SyncBackupScreen
import com.example.ui.screens.TrashScreen
import com.example.ui.screens.authStateFlow
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.NavyPrimary
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.example.ui.screens.AuditRolesScreen
import com.example.ui.screens.CashBankScreen
import com.example.ui.screens.PurchasesScreen
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.ui.theme.adaptiveWarningContainer
import com.example.ui.theme.adaptiveWarningText
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var latestNotificationIntentState by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        latestNotificationIntentState = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestNotificationIntentState = intent
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val context = LocalContext.current
            val viewModel: VyaparViewModel = viewModel()
            val themeConfig by viewModel.themeConfig.collectAsStateWithLifecycle()
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val appLockConfig by viewModel.appLockConfig.collectAsStateWithLifecycle()
            val isAppLocked by viewModel.isAppLocked.collectAsStateWithLifecycle()
            val isRegistered by viewModel.isRegistered.collectAsStateWithLifecycle()
            val isForceUpdateBlocked by viewModel.isForceUpdateBlocked.collectAsStateWithLifecycle()
            val appUpdatePolicy by viewModel.appUpdatePolicy.collectAsStateWithLifecycle()
            val firebaseUser by remember { Firebase.auth.authStateFlow() }
                .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })
            val freeLocalModePreferred by viewModel.freeLocalModePreferred.collectAsStateWithLifecycle()
            val forceShowAuthScreen by viewModel.forceShowAuthScreen.collectAsStateWithLifecycle()
            var showSplash by rememberSaveable { mutableStateOf(true) }
            var isMainContentReady by remember { mutableStateOf(false) }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                        Lifecycle.Event.ON_START -> viewModel.onAppResumed()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            LaunchedEffect(viewModel) {
                viewModel.uiMessageEvent.collect { msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                }
            }

            LaunchedEffect(Unit) {
                withFrameNanos { }
                isMainContentReady = true
                delay(750L)
                showSplash = false
            }

            val autoDriveConsentLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartIntentSenderForResult()
            ) { result ->
                viewModel.handleDriveConsentResult(
                    data = result.data,
                    restoreInstead = false
                ) { _, _ -> }
            }

            LaunchedEffect(viewModel) {
                viewModel.driveConsentPromptEvents.collect { intentSender ->
                    viewModel.beginExternalAuthFlow()
                    runCatching {
                        autoDriveConsentLauncher.launch(
                            IntentSenderRequest.Builder(intentSender).build()
                        )
                    }.onFailure {
                        viewModel.endExternalAuthFlow()
                    }
                }
            }

            val googleSignInFallbackLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.StartActivityForResult()
            ) { result ->
                viewModel.handleGoogleSignInFallbackResult(context, result.data, result.resultCode)
            }

            LaunchedEffect(viewModel) {
                viewModel.googleSignInFallbackIntentEvents.collect { signInIntent ->
                    viewModel.beginExternalAuthFlow()
                    runCatching {
                        googleSignInFallbackLauncher.launch(signInIntent)
                    }.onFailure {
                        viewModel.handleGoogleSignInFallbackResult(
                            context,
                            null,
                            android.app.Activity.RESULT_CANCELED
                        )
                    }
                }
            }

            LaunchedEffect(firebaseUser?.uid, isRegistered) {
                val user = firebaseUser
                when {
                    user != null && isRegistered -> viewModel.startCloudSessionIfReady(user)
                    user != null && !isRegistered -> viewModel.tryAutoRecoverWorkspaceOnSignIn(user)
                    else -> viewModel.stopCloudSession()
                }
            }

            LaunchedEffect(latestNotificationIntentState, isRegistered) {
                if (isRegistered) {
                    val target = NotificationDeepLink.fromIntent(latestNotificationIntentState)
                    if (target != null) {
                        viewModel.handleNotificationTarget(target)
                        latestNotificationIntentState = null
                    }
                }
            }

            val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
            val layoutDirection = if (erpConfig.isUrdu) LayoutDirection.Rtl else LayoutDirection.Ltr

            MyApplicationTheme(themeConfig = themeConfig) {
                CompositionLocalProvider(LocalLayoutDirection provides layoutDirection) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (isMainContentReady) {
                            when {
                                isForceUpdateBlocked -> {
                                    ForceUpdateBlockerScreen(
                                        policy = appUpdatePolicy,
                                        onCheckAgain = { viewModel.checkAppUpdatePolicy() },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                firebaseUser == null && forceShowAuthScreen -> {
                                    AuthScreen(
                                        onSignedIn = { signedUser ->
                                            viewModel.onGoogleAuthCompleted(signedUser)
                                        },
                                        onContinueOfflineMode = {
                                            if (!isRegistered) {
                                                viewModel.setOnboardingInitialTab(3)
                                            }
                                            viewModel.dismissAuthScreenToOfflineMode()
                                        },
                                        onLinkExistingDevice = {
                                            viewModel.setOnboardingInitialTab(2)
                                            viewModel.dismissAuthScreenToOfflineMode()
                                        },
                                        isAlreadyRegistered = isRegistered,
                                        onExternalAuthStarted = { viewModel.beginExternalAuthFlow() },
                                        onExternalAuthEnded = { viewModel.endExternalAuthFlow() },
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                !isRegistered -> {
                                    DeviceOnboardingScreen(
                                        viewModel = viewModel,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                isAppLocked -> {
                                    AppLockScreen(
                                        businessName = settings.shopName,
                                        lockConfig = appLockConfig,
                                        viewModel = viewModel,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                else -> {
                                    key(firebaseUser?.uid ?: "offline") {
                                        VyaparApp(viewModel = viewModel)
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = showSplash,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            IsrarSplashOverlay(
                                onDismiss = {
                                    isMainContentReady = true
                                    showSplash = false
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ForceUpdateBlockerScreen(
    policy: AppUpdatePolicy,
    onCheckAgain: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    BackHandler(enabled = true) {
        // Non-dismissible: older app versions cannot bypass mandatory update lock
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F172A), NavyPrimary, Color(0xFF1E293B))
                )
            )
            .padding(24.dp)
            .testTag("force_update_blocker_screen"),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp),
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(2.dp, BrandGoldDark),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = adaptiveDangerContainer(),
                    border = BorderStroke(2.dp, adaptiveDangerText().copy(alpha = 0.4f)),
                    modifier = Modifier.size(76.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "App Update Required",
                            tint = adaptiveDangerText(),
                            modifier = Modifier.size(38.dp)
                        )
                    }
                }

                Text(
                    text = "Update Required • نیا ورژن ضروری ہے",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = adaptiveDangerText(),
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "ایپ کا نیا ورژن (v${policy.latestVersionName} • Build ${policy.minRequiredVersionCode}) دستیاب ہو چکا ہے۔ پرانا ورژن (v${BuildConfig.VERSION_NAME} • Build ${BuildConfig.VERSION_CODE}) اب بلاک کر دیا گیا ہے۔",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )

                if (policy.updateMessage.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = adaptiveWarningContainer(),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = policy.updateMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = adaptiveWarningText(),
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = adaptiveSuccessContainer(),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "✅ آپ کا تمام کاروباری ڈیٹا محفوظ ہے۔ نیا ورژن انسٹال کرتے ہی ایپ فوراً کھل جائے گی۔",
                        style = MaterialTheme.typography.labelMedium,
                        color = adaptiveSuccessText(),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(10.dp)
                    )
                }

                Button(
                    onClick = {
                        val targetUrl = policy.downloadUrl.trim().takeIf {
                            it.startsWith("https://", ignoreCase = true) ||
                                it.startsWith("http://", ignoreCase = true) ||
                                it.startsWith("market://", ignoreCase = true)
                        } ?: "https://play.google.com/store/apps/details?id=${context.packageName}"
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        } catch (_: Exception) {
                            Toast.makeText(
                                context,
                                "اپڈیٹ لنک دستیاب نہیں — ایڈمن سے نئی APK فائل حاصل کر کے انسٹال کریں",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("force_update_install_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                    border = BorderStroke(1.dp, BrandGoldDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.CloudDownload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Update App Now (اپڈیٹ کریں)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }

                OutlinedButton(
                    onClick = onCheckAgain,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("force_update_recheck_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Recheck Update Status (دوبارہ چیک کریں)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun IsrarSplashOverlay(onDismiss: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0F172A), NavyPrimary, Color(0xFF064E3B))
                )
            )
            .clickable { onDismiss() }
            .testTag("israr_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = BrandGoldDark.copy(alpha = 0.16f),
                border = BorderStroke(2.dp, BrandGoldDark),
                modifier = Modifier.size(92.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Inventory2,
                        contentDescription = "IPKbizpro",
                        tint = BrandGoldDark,
                        modifier = Modifier.size(46.dp)
                    )
                }
            }
            Text(
                text = "IPKbizpro",
                color = BrandGoldDark,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.4.sp,
                textAlign = TextAlign.Center
            )
            Text(
                text = "IPKbizpro ERP • v${BuildConfig.VERSION_NAME} Final Release",
                color = Color.White.copy(alpha = 0.9f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VyaparApp(viewModel: VyaparViewModel = viewModel()) {
    val context = LocalContext.current
    val currentTab by viewModel.currentTab.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val completedReceipt by viewModel.completedInvoiceReceipt.collectAsStateWithLifecycle()

    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val allBusinesses by viewModel.allBusinesses.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.deviceAuth.collectAsStateWithLifecycle()
    val effectiveAuth by viewModel.effectiveDeviceAuth.collectAsStateWithLifecycle()
    val pendingPairingRequest by viewModel.pendingPairingRequest.collectAsStateWithLifecycle()
    val incomingCloudRequests by viewModel.incomingCloudRequests.collectAsStateWithLifecycle()
    val approvedOtpToDisplay by viewModel.approvedOtpToDisplay.collectAsStateWithLifecycle()

    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val internetReachable by viewModel.internetReachable.collectAsStateWithLifecycle()
    val offlineFallbackBanner by viewModel.offlineFallbackBanner.collectAsStateWithLifecycle()
    val cloudSyncState by viewModel.cloudSyncState.collectAsStateWithLifecycle()
    val lastCloudSyncTime by viewModel.lastCloudSyncTime.collectAsStateWithLifecycle()
    val cloudSyncError by viewModel.cloudSyncError.collectAsStateWithLifecycle()
    val pendingSyncCount by viewModel.pendingSyncCount.collectAsStateWithLifecycle()
    val failedSyncCount by viewModel.failedSyncCount.collectAsStateWithLifecycle()
    val unresolvedConflicts by viewModel.unresolvedConflicts.collectAsStateWithLifecycle()
    val autoSyncCountdownSec by viewModel.autoSyncCountdownSec.collectAsStateWithLifecycle()
    val isDriveSyncing by viewModel.isDriveSyncing.collectAsStateWithLifecycle()
    val trashEntries by viewModel.trashEntries.collectAsStateWithLifecycle()
    val aiReceiptState by viewModel.aiReceiptScanState.collectAsStateWithLifecycle()
    val erpConfig by viewModel.erpConfig.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })
    val connectivityStatus by viewModel.connectivityStatus.collectAsStateWithLifecycle()

    val searchParties by viewModel.allParties.collectAsStateWithLifecycle()
    val searchDiaryEntries by viewModel.diaryEntries.collectAsStateWithLifecycle()
    val searchKhataTxs by viewModel.allKhataTransactions.collectAsStateWithLifecycle()
    val searchProducts by viewModel.products.collectAsStateWithLifecycle()
    val searchSales by viewModel.allSales.collectAsStateWithLifecycle()
    val searchSaleItems by viewModel.allSaleItems.collectAsStateWithLifecycle()
    val searchExpenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val searchPurchases by viewModel.allPurchases.collectAsStateWithLifecycle()
    val searchCashBankAccounts by viewModel.allCashBankAccounts.collectAsStateWithLifecycle()

    var showQuickAddProduct by remember { mutableStateOf(false) }
    var showQuickAddExpense by remember { mutableStateOf(false) }
    var showQuickAddParty by remember { mutableStateOf(false) }
    var showBusinessSwitcher by remember { mutableStateOf(false) }
    var showGlobalSearch by remember { mutableStateOf(false) }
    var searchInitialCategory by remember { mutableStateOf(SearchCategory.ALL) }

    // If on a secondary tab and system back is pressed, return to Dashboard
    if (currentTab != VyaparTab.DASHBOARD) {
        BackHandler {
            viewModel.switchTab(VyaparTab.DASHBOARD)
        }
    }

    val topBarTitle = when (currentTab) {
        VyaparTab.DASHBOARD -> settings.shopName
        VyaparTab.POS -> "POS Billing & Sales"
        VyaparTab.STOCK -> "Stock & Inventory"
        VyaparTab.PURCHASES -> "Purchases & Returns"
        VyaparTab.KHATA -> "Khata (Udhari Ledger)"
        VyaparTab.DIARY -> "Business Diary & Reminders"
        VyaparTab.CASH_BANK -> "Cash & Bank Accounts"
        VyaparTab.EXPENSES -> "Shop Expenses"
        VyaparTab.REPORTS -> "Profit & Business Reports"
        VyaparTab.AI_ASSISTANT -> "AI Business Advisor"
        VyaparTab.AUDIT_ROLES -> "Staff Roles & Audit Trail"
        VyaparTab.MULTI_DEVICE -> "Multi-Device Hub"
        VyaparTab.SYNC_BACKUP -> "Cloud Sync & Backups"
        VyaparTab.TRASH -> "Recycle Bin (حذف شدہ ریکارڈ)"
        VyaparTab.SETTINGS -> "Store Settings"
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWideScreen = maxWidth >= 700.dp

        if (isWideScreen) {
            Row(modifier = Modifier.fillMaxSize()) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    header = {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (LocalIsDarkTheme.current) Color(0xFF1E293B) else Color.Transparent,
                            border = if (LocalIsDarkTheme.current) BorderStroke(1.5.dp, BrandGoldDark) else null,
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp)
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text(
                                    text = "IPK",
                                    fontWeight = FontWeight.ExtraBold,
                                    color = adaptiveBrandAccent(),
                                    fontSize = 16.sp
                                )
                                Text(
                                    text = "bizpro",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText()
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("desktop_nav_rail")
                ) {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.DASHBOARD,
                            onClick = { viewModel.switchTab(VyaparTab.DASHBOARD) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Home") },
                            label = { Text("Home") },
                            modifier = Modifier.testTag("rail_tab_dashboard")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.POS,
                            onClick = { viewModel.switchTab(VyaparTab.POS) },
                            icon = { Icon(Icons.Default.PointOfSale, contentDescription = "Sale") },
                            label = { Text("Sale") },
                            modifier = Modifier.testTag("rail_tab_pos")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.STOCK,
                            onClick = { viewModel.switchTab(VyaparTab.STOCK) },
                            icon = { Icon(Icons.Default.Inventory2, contentDescription = "Stock") },
                            label = { Text("Stock") },
                            modifier = Modifier.testTag("rail_tab_stock")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.PURCHASES,
                            onClick = { viewModel.switchTab(VyaparTab.PURCHASES) },
                            icon = { Icon(Icons.Default.LocalShipping, contentDescription = "Purchases") },
                            label = { Text("Purchase") },
                            modifier = Modifier.testTag("rail_tab_purchases")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.KHATA,
                            onClick = { viewModel.switchTab(VyaparTab.KHATA) },
                            icon = { Icon(Icons.Default.MenuBook, contentDescription = "Khata") },
                            label = { Text("Khata") },
                            modifier = Modifier.testTag("rail_tab_khata")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.DIARY,
                            onClick = { viewModel.switchTab(VyaparTab.DIARY) },
                            icon = { Icon(Icons.Default.EventNote, contentDescription = "Diary & Reminders") },
                            label = { Text("Diary") },
                            modifier = Modifier.testTag("rail_tab_diary")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.CASH_BANK,
                            onClick = { viewModel.switchTab(VyaparTab.CASH_BANK) },
                            icon = { Icon(Icons.Default.AccountBalance, contentDescription = "Cash & Bank") },
                            label = { Text("Cash/Bank") },
                            modifier = Modifier.testTag("rail_tab_cash_bank")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.EXPENSES,
                            onClick = { viewModel.switchTab(VyaparTab.EXPENSES) },
                            icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "Expenses") },
                            label = { Text("Expense") },
                            modifier = Modifier.testTag("rail_tab_expenses")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.REPORTS,
                            onClick = { viewModel.switchTab(VyaparTab.REPORTS) },
                            icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports") },
                            label = { Text("Reports") },
                            modifier = Modifier.testTag("rail_tab_reports")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.AI_ASSISTANT,
                            onClick = { viewModel.switchTab(VyaparTab.AI_ASSISTANT) },
                            icon = { Icon(Icons.Default.AutoAwesome, contentDescription = "AI Assistant") },
                            label = { Text("AI") },
                            modifier = Modifier.testTag("rail_tab_ai_assistant")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.AUDIT_ROLES,
                            onClick = { viewModel.switchTab(VyaparTab.AUDIT_ROLES) },
                            icon = { Icon(Icons.Default.AdminPanelSettings, contentDescription = "Roles & Audit") },
                            label = { Text("Roles") },
                            modifier = Modifier.testTag("rail_tab_audit_roles")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.MULTI_DEVICE,
                            onClick = { viewModel.switchTab(VyaparTab.MULTI_DEVICE) },
                            icon = { Icon(Icons.Default.Devices, contentDescription = "Multi-Device") },
                            label = { Text("Devices") },
                            modifier = Modifier.testTag("rail_tab_multi_device")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.SYNC_BACKUP,
                            onClick = { viewModel.switchTab(VyaparTab.SYNC_BACKUP) },
                            icon = { Icon(Icons.Default.Sync, contentDescription = "Sync & Backup") },
                            label = { Text("Sync") },
                            modifier = Modifier.testTag("rail_tab_sync")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.TRASH,
                            onClick = { viewModel.switchTab(VyaparTab.TRASH) },
                            icon = { Icon(Icons.Default.DeleteSweep, contentDescription = "Recycle Bin") },
                            label = { Text("Trash") },
                            modifier = Modifier.testTag("rail_tab_trash")
                        )
                        NavigationRailItem(
                            selected = currentTab == VyaparTab.SETTINGS,
                            onClick = { viewModel.switchTab(VyaparTab.SETTINGS) },
                            icon = { Icon(Icons.Default.Settings, contentDescription = "Settings") },
                            label = { Text("Settings") },
                            modifier = Modifier.testTag("rail_tab_settings")
                        )
                    }
                }

                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                val switchableCount = remember(allBusinesses, deviceAuth) {
                                    switchableBusinessesForDevice(allBusinesses, deviceAuth).size
                                }
                                FacebookStyleProfilePill(
                                    storeName = activeBusiness.name,
                                    deviceRoleSubtitle = if (effectiveAuth.isPrimaryAdmin) "👑 Main Admin" else if (effectiveAuth.isReadOnly) "👁 Read-Only" else "📱 Counter",
                                    deviceAuth = effectiveAuth,
                                    showSwitchDropdown = switchableCount > 0,
                                    onClick = { showBusinessSwitcher = true },
                                    testTag = "top_bar_business_switcher_rail"
                                )
                            },
                            actions = {
                                TrashTopBarIconButton(
                                    count = trashEntries.size,
                                    onClick = { viewModel.switchTab(VyaparTab.TRASH) },
                                    testTag = "top_bar_trash_icon_wide"
                                )
                                Text(
                                    text = topBarTitle,
                                    color = if (LocalIsDarkTheme.current) BrandGoldDark else Color.White.copy(alpha = 0.9f),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            },
                            colors = TopAppBarDefaults.topAppBarColors(containerColor = NavyPrimary)
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                        LiveSyncStatusStrip(
                            isOnline = isOnline,
                            internetReachable = internetReachable,
                            connectivityStatus = connectivityStatus,
                            offlineFallbackBanner = offlineFallbackBanner,
                            lanPeersCount = 0,
                            syncState = cloudSyncState,
                            lastSyncTime = lastCloudSyncTime,
                            pendingCount = pendingSyncCount,
                            failedCount = failedSyncCount,
                            conflictCount = unresolvedConflicts.size,
                            syncError = cloudSyncError,
                            isReadOnly = effectiveAuth.isReadOnly,
                            autoSyncCountdownSec = autoSyncCountdownSec,
                            isDriveSyncing = isDriveSyncing,
                            isSignedIn = firebaseUser != null,
                            onOpenLogin = { viewModel.openGoogleLoginScreen() },
                            onManualSync = {
                                val hasUser = try { Firebase.auth.currentUser != null } catch (_: Exception) { false }
                                viewModel.forceManualSyncNow()
                                if (!hasUser) {
                                    viewModel.switchTab(VyaparTab.SYNC_BACKUP)
                                }
                            },
                            onOpenSyncDetails = { viewModel.switchTab(VyaparTab.SYNC_BACKUP) }
                        )
                        ScopedGlobalSearchBarForTab(
                            currentTab = currentTab,
                            onOpenSearch = { cat ->
                                searchInitialCategory = cat
                                showGlobalSearch = true
                            }
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            AppScreenContent(
                                currentTab = currentTab,
                                viewModel = viewModel,
                                onOpenAddProduct = { showQuickAddProduct = true },
                                onOpenAddExpense = { showQuickAddExpense = true },
                                onOpenAddParty = { showQuickAddParty = true }
                            )
                        }
                    }
                }
            }
        } else {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                topBar = {
                    TopAppBar(
                        title = {
                            val switchableCount = remember(allBusinesses, deviceAuth) {
                                switchableBusinessesForDevice(allBusinesses, deviceAuth).size
                            }
                            FacebookStyleProfilePill(
                                storeName = activeBusiness.name,
                                deviceRoleSubtitle = if (effectiveAuth.isPrimaryAdmin) "👑 Admin" else if (effectiveAuth.isReadOnly) "👁 Read-Only" else "📱 Counter",
                                deviceAuth = effectiveAuth,
                                showSwitchDropdown = switchableCount > 0,
                                onClick = { showBusinessSwitcher = true },
                                testTag = "top_bar_business_switcher_mobile"
                            )
                        },
                        actions = {
                            IconButton(
                                onClick = { viewModel.switchTab(VyaparTab.AI_ASSISTANT) },
                                modifier = Modifier.testTag("top_bar_ai_icon")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.AutoAwesome,
                                    contentDescription = "AI Business Advisor",
                                    tint = if (currentTab == VyaparTab.AI_ASSISTANT) BrandGoldDark else Color.White
                                )
                            }
                            TrashTopBarIconButton(
                                count = trashEntries.size,
                                onClick = { viewModel.switchTab(VyaparTab.TRASH) },
                                testTag = "top_bar_trash_icon"
                            )
                            IconButton(
                                onClick = { viewModel.switchTab(VyaparTab.SYNC_BACKUP) },
                                modifier = Modifier.testTag("top_bar_sync_icon")
                            ) {
                                Icon(Icons.Default.Sync, contentDescription = "Cloud Sync & Backups", tint = Color.White)
                            }
                            if (currentTab != VyaparTab.SETTINGS) {
                                IconButton(
                                    onClick = { viewModel.switchTab(VyaparTab.SETTINGS) },
                                    modifier = Modifier.testTag("top_bar_settings_icon")
                                ) {
                                    Icon(Icons.Default.Settings, contentDescription = "Settings", tint = Color.White)
                                }
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = NavyPrimary,
                            titleContentColor = Color.White,
                            actionIconContentColor = Color.White
                        )
                    )
                },
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 8.dp,
                        modifier = Modifier.testTag("bottom_nav_bar")
                    ) {
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.DASHBOARD,
                            onClick = { viewModel.switchTab(VyaparTab.DASHBOARD) },
                            icon = { Icon(Icons.Default.Dashboard, contentDescription = "Home", modifier = Modifier.size(22.dp)) },
                            label = { Text("Home") },
                            modifier = Modifier.testTag("nav_tab_dashboard")
                        )
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.POS,
                            onClick = { viewModel.switchTab(VyaparTab.POS) },
                            icon = { Icon(Icons.Default.PointOfSale, contentDescription = "Sale", modifier = Modifier.size(22.dp)) },
                            label = { Text("Sale") },
                            modifier = Modifier.testTag("nav_tab_pos")
                        )
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.STOCK,
                            onClick = { viewModel.switchTab(VyaparTab.STOCK) },
                            icon = { Icon(Icons.Default.Inventory2, contentDescription = "Stock", modifier = Modifier.size(22.dp)) },
                            label = { Text("Stock") },
                            modifier = Modifier.testTag("nav_tab_stock")
                        )
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.KHATA,
                            onClick = { viewModel.switchTab(VyaparTab.KHATA) },
                            icon = { Icon(Icons.Default.MenuBook, contentDescription = "Khata", modifier = Modifier.size(22.dp)) },
                            label = { Text("Khata") },
                            modifier = Modifier.testTag("nav_tab_khata")
                        )
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.REPORTS,
                            onClick = { viewModel.switchTab(VyaparTab.REPORTS) },
                            icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports", modifier = Modifier.size(22.dp)) },
                            label = { Text("Reports") },
                            modifier = Modifier.testTag("nav_tab_reports")
                        )
                        NavigationBarItem(
                            selected = currentTab == VyaparTab.MULTI_DEVICE,
                            onClick = { viewModel.switchTab(VyaparTab.MULTI_DEVICE) },
                            icon = { Icon(Icons.Default.Devices, contentDescription = "Multi-Device", modifier = Modifier.size(22.dp)) },
                            label = { Text("Devices") },
                            modifier = Modifier.testTag("nav_tab_multi_device")
                        )
                    }
                }
            ) { innerPadding ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    LiveSyncStatusStrip(
                        isOnline = isOnline,
                        internetReachable = internetReachable,
                        connectivityStatus = connectivityStatus,
                        offlineFallbackBanner = offlineFallbackBanner,
                        lanPeersCount = 0,
                        syncState = cloudSyncState,
                        lastSyncTime = lastCloudSyncTime,
                        pendingCount = pendingSyncCount,
                        failedCount = failedSyncCount,
                        conflictCount = unresolvedConflicts.size,
                        syncError = cloudSyncError,
                        isReadOnly = effectiveAuth.isReadOnly,
                        autoSyncCountdownSec = autoSyncCountdownSec,
                        isDriveSyncing = isDriveSyncing,
                        isSignedIn = firebaseUser != null,
                        onOpenLogin = { viewModel.openGoogleLoginScreen() },
                        onManualSync = {
                            val hasUser = try { Firebase.auth.currentUser != null } catch (_: Exception) { false }
                            viewModel.forceManualSyncNow()
                            if (!hasUser) {
                                viewModel.switchTab(VyaparTab.SYNC_BACKUP)
                            }
                        },
                        onOpenSyncDetails = { viewModel.switchTab(VyaparTab.SYNC_BACKUP) }
                    )
                    ScopedGlobalSearchBarForTab(
                        currentTab = currentTab,
                        onOpenSearch = { cat ->
                            searchInitialCategory = cat
                            showGlobalSearch = true
                        }
                    )
                    Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        AppScreenContent(
                            currentTab = currentTab,
                            viewModel = viewModel,
                            onOpenAddProduct = { showQuickAddProduct = true },
                            onOpenAddExpense = { showQuickAddExpense = true },
                            onOpenAddParty = { showQuickAddParty = true }
                        )
                    }
                }
            }
        }
    }

    if (completedReceipt != null) {
        val (sale, items) = completedReceipt!!
        InvoiceReceiptDialog(
            sale = sale,
            items = items,
            settings = settings,
            onDismiss = { viewModel.dismissReceiptDialog() }
        )
    }

    if (showQuickAddProduct) {
        val availableStockLists by viewModel.availableStockLists.collectAsStateWithLifecycle()
        val stockListFilter by viewModel.stockListFilter.collectAsStateWithLifecycle()
        ProductAddEditDialog(
            product = null,
            currencySymbol = settings.currencySymbol,
            availableStockLists = availableStockLists,
            defaultStockListName = stockListFilter.takeIf { it != "All" } ?: "Main Stock",
            onDismiss = { showQuickAddProduct = false },
            onSave = {
                viewModel.addProduct(it)
                showQuickAddProduct = false
            }
        )
    }

    if (showQuickAddExpense) {
        AddExpenseDialog(
            currencySymbol = settings.currencySymbol,
            aiReceiptScanState = aiReceiptState,
            onAiReadReceipt = if (erpConfig.aiPdfPhotoEntryEnabled) {
                { path, cb -> viewModel.scanReceiptWithAi(path, cb) }
            } else null,
            onDismiss = {
                viewModel.resetAiReceiptState()
                showQuickAddExpense = false
            },
            onSave = {
                viewModel.addExpense(it)
                viewModel.resetAiReceiptState()
                showQuickAddExpense = false
            }
        )
    }

    if (showQuickAddParty) {
        AddPartyDialog(
            partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
            currencySymbol = settings.currencySymbol,
            onDismiss = { showQuickAddParty = false },
            onSave = {
                viewModel.addParty(it)
                showQuickAddParty = false
            }
        )
    }

    if (showBusinessSwitcher) {
        BusinessSwitcherDialog(
            viewModel = viewModel,
            businesses = allBusinesses,
            activeBusinessId = activeBusiness.id,
            onDismiss = { showBusinessSwitcher = false }
        )
    }

    if (showGlobalSearch) {
        GlobalSearchOverlay(
            currencySymbol = settings.currencySymbol,
            parties = searchParties,
            diaryEntries = searchDiaryEntries,
            khataTransactions = searchKhataTxs,
            products = searchProducts,
            sales = searchSales,
            saleItems = searchSaleItems,
            expenses = searchExpenses,
            purchases = searchPurchases,
            cashBankAccounts = searchCashBankAccounts,
            initialCategory = searchInitialCategory,
            onDismiss = { showGlobalSearch = false },
            onResultClick = { res ->
                showGlobalSearch = false
                when {
                    res.partyId != null -> {
                        val matched = searchParties.find { it.id == res.partyId }
                        if (matched != null) {
                            viewModel.selectPartyForDetail(matched)
                        }
                        viewModel.switchTab(VyaparTab.KHATA)
                    }
                    res.category == SearchCategory.PRODUCT -> {
                        res.productName?.let { viewModel.setStockSearch(it) }
                        viewModel.switchTab(VyaparTab.STOCK)
                    }
                    else -> {
                        viewModel.switchTab(res.targetTab)
                    }
                }
            }
        )
    }

    // Remote Cloud Pairing Approval Dialog (When Admin receives live Firestore request from 2nd mobile)
    val cloudReq = incomingCloudRequests.firstOrNull()
    if (cloudReq != null && (deviceAuth.isPrimaryAdmin || deviceAuth.hasOwnMainAccount)) {
        val ownTargetBiz = remember(allBusinesses, deviceAuth, activeBusiness) {
            allBusinesses.firstOrNull {
                !it.isDeleted && com.example.data.DeviceRegistrationManager.canDeviceManageBusiness(it, deviceAuth)
            } ?: activeBusiness
        }
        var chosenPerm by remember(cloudReq.requestId) { mutableStateOf(DeviceAuthInfo.PERMISSION_READ_WRITE) }
        AlertDialog(
            onDismissRequest = { /* Require explicit Admin decision */ },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = adaptiveBrandAccent())
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("نئی ڈیوائس لنک کی درخواست (Cloud)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ایک نئی ڈیوائس نے آپ کے کاروبار '${ownTargetBiz.name}' سے انٹرنیٹ کے ذریعے لنک ہونے کی اجازت مانگی ہے:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("📱 ڈیوائس: ${cloudReq.deviceName} (${cloudReq.deviceModel})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("📞 نمبر: ${cloudReq.phoneNumber}", fontSize = 12.sp, color = adaptiveSecondaryText())
                        }
                    }
                    Text("اس ڈیوائس کو کون سا اختیار دینا ہے؟", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        FilterChip(
                            selected = chosenPerm == DeviceAuthInfo.PERMISSION_READ_WRITE,
                            onClick = { chosenPerm = DeviceAuthInfo.PERMISSION_READ_WRITE },
                            label = { Text("Read & Write", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = EmeraldProfit, selectedLabelColor = Color.White),
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = chosenPerm == DeviceAuthInfo.PERMISSION_READ_ONLY,
                            onClick = { chosenPerm = DeviceAuthInfo.PERMISSION_READ_ONLY },
                            label = { Text("Read-Only", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Color(0xFFD97706), selectedLabelColor = Color.White),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approveIncomingCloudPairing(cloudReq, chosenPerm) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit)
                ) {
                    Text("اجازت دیں & OTP دکھائیں", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.rejectIncomingCloudPairing(cloudReq) }) {
                    Text("مسترد کریں (Reject)")
                }
            }
        )
    }

    // Approved Cloud OTP Display Dialog (Admin shares this OTP with Counter phone)
    if (approvedOtpToDisplay != null) {
        val (req, otp) = approvedOtpToDisplay!!
        AlertDialog(
            onDismissRequest = { viewModel.dismissApprovedOtpDisplay() },
            title = { Text("🔐 تصدیقی پیئرنگ OTP تیار ہے", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("یہ 6 ہندسوں کا OTP '${req.deviceName}' پر درج کریں:", style = MaterialTheme.typography.bodyMedium)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = adaptiveBrandContainer(),
                        border = BorderStroke(1.5.dp, adaptiveBrandBorder())
                    ) {
                        Text(
                            text = otp,
                            fontSize = 30.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = adaptiveBrandAccent(),
                            letterSpacing = 6.sp,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp)
                        )
                    }
                    Text(
                        text = "اختیار: ${if (req.grantedPermission == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only (صرف دیکھیں)" else "Full Control (Read & Write)"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = adaptiveSuccessText(),
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.dismissApprovedOtpDisplay() },
                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                    border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null
                ) {
                    Text("ٹھیک ہے (Done)", color = Color.White)
                }
            }
        )
    }

    // Local Legacy Pairing Request Dialog (Fallback SMS mode)
    val pairingReq = pendingPairingRequest
    if (pairingReq != null && pairingReq.status == "PENDING" && cloudReq == null) {
        AlertDialog(
            onDismissRequest = { /* Require user decision */ },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Devices, contentDescription = null, tint = adaptiveBrandAccent())
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("نئی ڈیوائس پیئرنگ کی درخواست", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "ایک نئی ڈیوائس نے آپ کے کاروبار '${pairingReq.businessName}' سے منسلک ہونے کی درخواست کی ہے:",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("📱 ڈیوائس: ${pairingReq.deviceName} (${pairingReq.deviceModel})", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("🏷 رول: ${pairingReq.requestedRole}", fontSize = 12.sp, color = adaptiveSecondaryText())
                            Spacer(modifier = Modifier.height(6.dp))
                            Text("🔐 تصدیقی OTP کوڈ (Device 2 پر درج کریں):", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                            Text(
                                text = pairingReq.otpCode,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent(),
                                letterSpacing = 6.sp
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approveIncomingPairingRequest(pairingReq.requestId) },
                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit)
                ) {
                    Text("Allow & Share OTP (اجازت دیں)", color = Color.White)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { viewModel.rejectIncomingPairingRequest(pairingReq.requestId) }) {
                    Text("Reject (مسترد کریں)")
                }
            }
        )
    }
}

@Composable
fun LiveSyncStatusStrip(
    isOnline: Boolean,
    internetReachable: Boolean = isOnline,
    connectivityStatus: ConnectivityStatus = ConnectivityStatus.WIFI_CONNECTED,
    offlineFallbackBanner: String? = null,
    lanPeersCount: Int = 0,
    syncState: CloudSyncState,
    lastSyncTime: Long,
    pendingCount: Int,
    failedCount: Int,
    conflictCount: Int,
    syncError: String?,
    isReadOnly: Boolean,
    autoSyncCountdownSec: Int = 0,
    isDriveSyncing: Boolean = false,
    isSignedIn: Boolean = true,
    onOpenLogin: (() -> Unit)? = null,
    onManualSync: () -> Unit,
    onOpenSyncDetails: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        val effectivelyOffline = !isOnline || !internetReachable ||
            connectivityStatus == ConnectivityStatus.NO_NETWORK ||
            connectivityStatus == ConnectivityStatus.NO_INTERNET_ON_NETWORK ||
            syncState == CloudSyncState.OFFLINE
        val bgColor = when {
            conflictCount > 0 || syncState == CloudSyncState.FAILED || failedCount > 0 -> adaptiveDangerContainer()
            effectivelyOffline && lanPeersCount > 0 -> adaptiveSuccessContainer()
            effectivelyOffline || connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE -> adaptiveWarningContainer()
            syncState == CloudSyncState.SYNCING || isDriveSyncing -> adaptiveBrandContainer()
            pendingCount > 0 -> adaptiveWarningContainer()
            else -> adaptiveSuccessContainer()
        }
        val fgColor = when {
            conflictCount > 0 || syncState == CloudSyncState.FAILED || failedCount > 0 -> adaptiveDangerText()
            effectivelyOffline && lanPeersCount > 0 -> adaptiveSuccessText()
            effectivelyOffline || connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE -> adaptiveWarningText()
            syncState == CloudSyncState.SYNCING || isDriveSyncing -> adaptiveBrandAccent()
            pendingCount > 0 -> adaptiveWarningText()
            else -> adaptiveSuccessText()
        }

        val statusLabel = when {
            conflictCount > 0 -> "⚠️ $conflictCount تنازعہ (Conflict) • حل کریں"
            !effectivelyOffline && (syncState == CloudSyncState.SYNCING || isDriveSyncing) -> "Syncing – Please Wait"
            effectivelyOffline && !offlineFallbackBanner.isNullOrBlank() -> offlineFallbackBanner
            connectivityStatus == ConnectivityStatus.NO_NETWORK -> connectivityStatus.label
            connectivityStatus == ConnectivityStatus.NO_INTERNET_ON_NETWORK -> connectivityStatus.label
            connectivityStatus == ConnectivityStatus.SERVER_UNREACHABLE -> connectivityStatus.label
            effectivelyOffline -> if (pendingCount > 0) "Offline – Saved Locally ($pendingCount Pending)" else "Offline – Saved Locally"
            failedCount > 0 || syncState == CloudSyncState.FAILED ->
                if (!syncError.isNullOrBlank()) "⚠️ $syncError" else "Sync Failed – Tap Retry"
            pendingCount > 0 && autoSyncCountdownSec > 0 -> "${connectivityStatus.label} • $pendingCount Pending • Auto Sync ${autoSyncCountdownSec}s"
            pendingCount > 0 -> "${connectivityStatus.label} • $pendingCount Pending Sync"
            autoSyncCountdownSec > 0 -> "${connectivityStatus.label} • Vault ${autoSyncCountdownSec}s"
            else -> connectivityStatus.label
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(bgColor)
                .clickable { onOpenSyncDetails() }
                .padding(horizontal = 12.dp, vertical = 5.dp)
                .testTag("live_sync_status_strip"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = when {
                        conflictCount > 0 || syncState == CloudSyncState.FAILED -> Icons.Default.Warning
                        effectivelyOffline -> Icons.Default.CloudOff
                        else -> Icons.Default.CloudDone
                    },
                    contentDescription = "Sync status",
                    tint = fgColor,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = statusLabel,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (conflictCount > 0) {
                    Surface(
                        color = fgColor,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier.clickable { onOpenSyncDetails() }
                    ) {
                        Text(
                            text = "Resolve",
                            color = MaterialTheme.colorScheme.surface,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                if (!isSignedIn && onOpenLogin != null) {
                    Surface(
                        color = fgColor,
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clickable { onOpenLogin() }
                            .testTag("strip_gmail_login_button")
                    ) {
                        Text(
                            text = "Gmail Login",
                            color = MaterialTheme.colorScheme.surface,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onManualSync,
                    modifier = Modifier.size(28.dp).testTag("strip_manual_sync_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Sync,
                        contentDescription = "Sync Now",
                        tint = fgColor,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }

        if (isReadOnly) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(adaptiveWarningContainer().copy(alpha = 0.85f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = adaptiveWarningText(), modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "👁 Read-Only Mode: آپ صرف ڈیٹا دیکھ سکتے ہیں (تبدیلی کی اجازت مین ایڈمن کے پاس ہے)",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = adaptiveWarningText(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun AppScreenContent(
    currentTab: VyaparTab,
    viewModel: VyaparViewModel,
    onOpenAddProduct: () -> Unit,
    onOpenAddExpense: () -> Unit,
    onOpenAddParty: () -> Unit
) {
    when (currentTab) {
        VyaparTab.DASHBOARD -> DashboardScreen(
            viewModel = viewModel,
            onNavigateTab = { viewModel.switchTab(it) },
            onOpenAddProductDialog = onOpenAddProduct,
            onOpenAddExpenseDialog = onOpenAddExpense,
            onOpenAddPartyDialog = onOpenAddParty
        )
        VyaparTab.POS -> SalesPosScreen(viewModel = viewModel)
        VyaparTab.STOCK -> StockScreen(viewModel = viewModel)
        VyaparTab.PURCHASES -> PurchasesScreen(viewModel = viewModel)
        VyaparTab.KHATA -> KhataScreen(viewModel = viewModel)
        VyaparTab.DIARY -> com.example.ui.screens.DiaryScreen(viewModel = viewModel)
        VyaparTab.CASH_BANK -> CashBankScreen(viewModel = viewModel)
        VyaparTab.EXPENSES -> ExpensesScreen(viewModel = viewModel)
        VyaparTab.REPORTS -> ReportsScreen(viewModel = viewModel)
        VyaparTab.AI_ASSISTANT -> AiAssistantScreen(viewModel = viewModel)
        VyaparTab.AUDIT_ROLES -> AuditRolesScreen(viewModel = viewModel)
        VyaparTab.MULTI_DEVICE -> MultiDevicesScreen(viewModel = viewModel)
        VyaparTab.SYNC_BACKUP -> SyncBackupScreen(viewModel = viewModel)
        VyaparTab.TRASH -> TrashScreen(viewModel = viewModel)
        VyaparTab.SETTINGS -> SettingsScreen(viewModel = viewModel)
    }
}

@Composable
private fun ScopedGlobalSearchBarForTab(
    currentTab: VyaparTab,
    onOpenSearch: (SearchCategory) -> Unit
) {
    when (currentTab) {
        VyaparTab.DASHBOARD -> GlobalSearchBarTrigger(
            onClick = { onOpenSearch(SearchCategory.ALL) },
            placeholder = "تلاش کریں: گاہک، رقم، ڈائری نوٹس، کھاتہ، اسٹاک، بل...",
            badgeText = "Search All"
        )
        VyaparTab.EXPENSES -> GlobalSearchBarTrigger(
            onClick = { onOpenSearch(SearchCategory.EXPENSE) },
            placeholder = "اخراجات تلاش کریں (کیٹیگری، نوٹ یا رقم)...",
            badgeText = "Search Expenses"
        )
        VyaparTab.CASH_BANK -> GlobalSearchBarTrigger(
            onClick = { onOpenSearch(SearchCategory.CASH_BANK) },
            placeholder = "کیش و بینک اکاؤنٹس تلاش کریں...",
            badgeText = "Search Cash/Bank"
        )
        VyaparTab.REPORTS -> GlobalSearchBarTrigger(
            onClick = { onOpenSearch(SearchCategory.SALE) },
            placeholder = "بلز، سیلز اور رپورٹس تلاش کریں...",
            badgeText = "Search Bills"
        )
        // Tabs with their own dedicated inline VyaparSearchBar (KHATA, DIARY, STOCK, POS, PURCHASES,
        // AUDIT_ROLES, TRASH) or utility hubs (MULTI_DEVICE, SYNC_BACKUP, SETTINGS) show zero extra bars.
        else -> Unit
    }
}

@Composable
fun FacebookStyleProfilePill(
    storeName: String,
    deviceRoleSubtitle: String,
    deviceAuth: DeviceAuthInfo = DeviceAuthInfo(),
    showSwitchDropdown: Boolean = true,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val initial = storeName.trim().firstOrNull()?.uppercase() ?: "B"
    val isDark = LocalIsDarkTheme.current
    val pillSubtitle = when {
        !deviceAuth.isPrimaryAdmin && deviceAuth.isRegistered -> "${formatLinkedDeviceBanner(deviceAuth)} • $deviceRoleSubtitle"
        showSwitchDropdown -> "پروفائل تبدیل کریں • $deviceRoleSubtitle"
        else -> deviceRoleSubtitle
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clickable(onClick = onClick)
            .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
            .border(1.dp, if (isDark) BrandGoldDark else Color.White.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier.size(34.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E3A8A)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = initial,
                    color = if (isDark) BrandGoldDark else Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 15.sp
                )
            }
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .align(Alignment.BottomEnd)
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(EmeraldProfit)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = storeName,
                    fontWeight = FontWeight.Bold,
                    color = if (isDark) BrandGoldDark else Color.White,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 160.dp)
                )
                if (showSwitchDropdown) {
                    Spacer(modifier = Modifier.width(2.dp))
                    Icon(
                        imageVector = Icons.Default.ArrowDropDown,
                        contentDescription = "Switch Profile",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Text(
                text = pillSubtitle,
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrashTopBarIconButton(
    count: Int,
    onClick: () -> Unit,
    testTag: String
) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.TopEnd) {
            Icon(
                imageVector = Icons.Default.DeleteSweep,
                contentDescription = "Recycle Bin ($count)",
                tint = Color.White,
                modifier = Modifier.padding(4.dp)
            )
            if (count > 0) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color(0xFFDC2626))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (count > 99) "99+" else "$count",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }
        }
    }
}


