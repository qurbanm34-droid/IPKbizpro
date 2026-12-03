package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.data.AppDatabase
import com.example.data.AutoBackupManager
import com.example.data.BackupContent
import com.example.data.BackupIntegrityException
import com.example.data.BackupIntegrityHelper
import com.example.data.BackupManager
import com.example.data.BusinessStockCatalog
import com.example.data.BusinessTrade
import com.example.data.DeleterAuditFormatter
import com.example.data.DeviceAuthInfo
import com.example.data.DeviceRegistrationManager
import com.example.data.LinkedDeviceInfo
import com.example.data.PairingRequest
import com.example.data.PublicBackupFileEntry
import com.example.data.StarterCatalogEntry
import com.example.data.TrashEntry
import com.example.data.TrashItemType
import com.example.data.VyaparRepository
import com.example.data.ai.AiChatMessage
import com.example.data.ai.AiImportedPartyLedger
import com.example.data.ai.AiReceiptExtraction
import com.example.data.ai.AiUiState
import com.example.data.ai.BusinessInsightCard
import com.example.data.ai.FirebaseAiBusinessService
import com.example.data.ai.PendingAiAction
import com.example.data.cloud.AppUpdateEvaluator
import com.example.data.cloud.AppUpdateManager
import com.example.data.cloud.AppUpdatePolicy
import com.example.data.cloud.AutoSyncPolicy
import com.example.data.cloud.CloudSyncErrorClassifier
import com.example.data.cloud.CloudSyncRepository
import com.example.data.cloud.CloudSyncState
import com.example.data.cloud.CloudSyncWorker
import com.example.data.cloud.ConnectivityStatus
import com.example.data.cloud.DriveApiDisabledException
import com.example.data.cloud.DriveAuthExpiredException
import com.example.data.cloud.DriveTokenResult
import com.example.data.cloud.GoogleDriveSyncManager
import com.example.data.cloud.RedeemedInviteInfo
import com.example.data.entity.AuditLog
import com.example.data.entity.BusinessExpense
import com.example.data.entity.BusinessProfile
import com.example.data.entity.BusinessSettings
import com.example.data.entity.CashBankAccount
import com.example.data.entity.CashBankTransaction
import com.example.data.entity.CustomerParty
import com.example.data.entity.DiaryEntry
import com.example.data.entity.KhataTransaction
import com.example.data.entity.ProductItem
import com.example.data.entity.PurchaseInvoice
import com.example.data.entity.PurchaseInvoiceItem
import com.example.data.entity.PurchaseReturn
import com.example.data.entity.SaleInvoice
import com.example.data.entity.SaleInvoiceItem
import com.example.data.entity.SaleReturn
import com.example.data.entity.StaffRoleProfile
import com.example.data.entity.StockMovement
import com.example.data.entity.SyncConflict
import com.example.data.entity.SyncStatus
import com.example.ui.theme.AppThemeConfig
import com.example.ui.theme.ThemePreferencesManager
import com.example.util.AccountLookupValidator
import com.example.util.AppLockConfig
import com.example.util.AppLockManager
import com.example.util.BackupSummaryFormatter
import com.example.util.AppNotificationHelper
import com.example.util.AppUpgradeStateSanitizer
import com.example.util.BarcodePriceHelper
import com.example.util.DiaryReminderScheduler
import com.example.util.ErpConfig
import com.example.util.ErpConfigManager
import com.example.util.EscrowVaultHelper
import com.example.util.GoogleAuthDiagnostic
import com.example.util.GoogleAuthHelper
import com.example.util.GoogleInteractiveSignInResult
import com.example.util.LanAutoSyncManager
import com.example.util.LanSyncUiState
import com.example.util.MoneyMath
import com.example.util.NotificationRouteTarget
import com.example.util.OfflineSmsPairingCodec
import com.example.util.OfflineVerificationOutcome
import com.example.util.PdfLedgerImportHelper
import com.example.util.ReceiptPhotoStorage
import com.example.util.WifiPairingManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class VyaparTab(val label: String) {
    DASHBOARD("Dashboard"),
    POS("Billing / Sale"),
    STOCK("Stock"),
    PURCHASES("Purchases"),
    KHATA("Khata (Udhari)"),
    DIARY("Diary & Reminders"),
    CASH_BANK("Cash & Bank"),
    EXPENSES("Expenses"),
    REPORTS("Reports"),
    AI_ASSISTANT("AI Assistant"),
    AUDIT_ROLES("Roles & Audit"),
    MULTI_DEVICE("Multi-Device"),
    SYNC_BACKUP("Sync & Backup"),
    TRASH("Recycle Bin"),
    SETTINGS("Settings")
}

data class CartItem(
    val product: ProductItem,
    val quantity: Int,
    val unitPrice: Double
) {
    val total: Double get() = MoneyMath.lineTotal(quantity, unitPrice)
    val profit: Double get() = MoneyMath.multiply(MoneyMath.subtract(unitPrice, product.purchasePrice), quantity.toDouble())
}

data class KhataCreditBillLineInput(
    val product: ProductItem? = null,
    val itemName: String = "",
    val quantity: Int = 1,
    val unitRate: Double = 0.0
)

enum class ReportPeriod {
    TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, CUSTOM, ALL_TIME
}

data class ReportsSummary(
    val totalRevenue: Double = 0.0,
    val totalCostOfGoods: Double = 0.0,
    val grossProfit: Double = 0.0,
    val totalExpenses: Double = 0.0,
    val netProfit: Double = 0.0,
    val totalSalesCount: Int = 0,
    val topSellingProducts: List<TopProductSummary> = emptyList()
)

data class TopProductSummary(
    val productName: String,
    val quantitySold: Int,
    val revenue: Double
)

sealed interface PairingUiStatus {
    data object Idle : PairingUiStatus
    data object Generating : PairingUiStatus
    data class OnlineVerified(val message: String) : PairingUiStatus
    data class InternetRequired(val message: String) : PairingUiStatus
    data class ApprovedOfflineAwaitingVerification(val message: String) : PairingUiStatus
    data class Error(val message: String) : PairingUiStatus
}

sealed interface PdfImportUiState {
    data object Idle : PdfImportUiState
    data class Reading(val statusText: String = "Reading PDF statement with AI...") : PdfImportUiState
    data class PreviewReady(val ledger: AiImportedPartyLedger) : PdfImportUiState
    data class Error(val message: String) : PdfImportUiState
}

class VyaparViewModel(application: Application) : AndroidViewModel(application) {

    private val database: AppDatabase = AppDatabase.getDatabase(application)
    private val repository: VyaparRepository = VyaparRepository(database.vyaparDao(), database)
    private val cloudSyncRepository: CloudSyncRepository = CloudSyncRepository(application, repository)
    private val googleDriveSyncManager: GoogleDriveSyncManager = GoogleDriveSyncManager()
    private val syncMutex = Mutex()
    private val autoSyncWakeChannel = Channel<Unit>(Channel.CONFLATED)
    @Volatile
    private var autoRecoveryAttemptedUid: String? = null
    private val bizPrefs = application.getSharedPreferences("israr_business_prefs", Context.MODE_PRIVATE)
    private val syncMetaPrefs = application.getSharedPreferences("ipk_sync_meta_prefs", Context.MODE_PRIVATE)
    private val aiService = FirebaseAiBusinessService()

    // Firebase AI Logic UI States
    private val _aiStockState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiStockState: StateFlow<AiUiState> = _aiStockState.asStateFlow()

    private val _aiReceiptScanState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiReceiptScanState: StateFlow<AiUiState> = _aiReceiptScanState.asStateFlow()

    private val _aiAssistantState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    val aiAssistantState: StateFlow<AiUiState> = _aiAssistantState.asStateFlow()

    // Dedicated Gemini AI Assistant Conversational States & Offline Queue
    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _aiBusinessInsights = MutableStateFlow<List<BusinessInsightCard>>(emptyList())
    val aiBusinessInsights: StateFlow<List<BusinessInsightCard>> = _aiBusinessInsights.asStateFlow()

    private val _aiPendingAction = MutableStateFlow<PendingAiAction?>(null)
    val aiPendingAction: StateFlow<PendingAiAction?> = _aiPendingAction.asStateFlow()

    private val _aiQueuedQuestions = MutableStateFlow<List<String>>(emptyList())
    val aiQueuedQuestionsCount: StateFlow<Int> = _aiQueuedQuestions.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    private val _isAiResponding = MutableStateFlow(false)
    val isAiResponding: StateFlow<Boolean> = _isAiResponding.asStateFlow()

    // App Lock (PIN / Biometric) States
    private val _appLockConfig = MutableStateFlow(AppLockManager.getConfig(application))
    val appLockConfig: StateFlow<AppLockConfig> = _appLockConfig.asStateFlow()

    private val _isAppLocked = MutableStateFlow(AppLockManager.shouldRequireLockOnLaunch(application))
    val isAppLocked: StateFlow<Boolean> = _isAppLocked.asStateFlow()

    private val _lastEscrowSyncTime = MutableStateFlow(syncMetaPrefs.getLong("escrow_vault_ts", 0L))
    val lastEscrowSyncTime: StateFlow<Long> = _lastEscrowSyncTime.asStateFlow()

    private val _publicDownloadBackups = MutableStateFlow<List<PublicBackupFileEntry>>(emptyList())
    val publicDownloadBackups: StateFlow<List<PublicBackupFileEntry>> = _publicDownloadBackups.asStateFlow()

    private val _lastBackupSizeBytes = MutableStateFlow(syncMetaPrefs.getLong("last_backup_size_bytes", 0L))
    val lastBackupSizeBytes: StateFlow<Long> = _lastBackupSizeBytes.asStateFlow()

    private val _isOneTapBackupInProgress = MutableStateFlow(false)
    val isOneTapBackupInProgress: StateFlow<Boolean> = _isOneTapBackupInProgress.asStateFlow()

    @Volatile
    private var lastPublicRollingBackupAt = 0L
    private var rollingBackupJob: kotlinx.coroutines.Job? = null

    // Auto Backup State (declared before init to guarantee non-null during startup)
    private val _autoBackupEnabled = MutableStateFlow(AutoBackupManager.isAutoBackupEnabled(application))
    val autoBackupEnabled: StateFlow<Boolean> = _autoBackupEnabled.asStateFlow()

    private val _autoBackupIntervalHours = MutableStateFlow(AutoBackupManager.getIntervalHours(application))
    val autoBackupIntervalHours: StateFlow<Int> = _autoBackupIntervalHours.asStateFlow()

    private val _lastAutoBackupTime = MutableStateFlow(AutoBackupManager.getLastBackupTimestamp(application))
    val lastAutoBackupTime: StateFlow<Long> = _lastAutoBackupTime.asStateFlow()

    private val _lastAutoBackupStatus = MutableStateFlow(AutoBackupManager.getLastBackupStatus(application))
    val lastAutoBackupStatus: StateFlow<String> = _lastAutoBackupStatus.asStateFlow()

    private val _autoBackupFiles = MutableStateFlow<List<File>>(emptyList())
    val autoBackupFiles: StateFlow<List<File>> = _autoBackupFiles.asStateFlow()

    // Device Auth, Pairing & LAN Sync States (declared before init to avoid startup/callback NPEs)
    // Tabs: 0 = Sign Up, 1 = Sign In, 2 = Link Existing Device, 3 = Use Free Offline
    private val _onboardingInitialTab = MutableStateFlow(0)
    val onboardingInitialTab: StateFlow<Int> = _onboardingInitialTab.asStateFlow()

    private val initialAuthInfo: DeviceAuthInfo = DeviceRegistrationManager.getAuthInfo(application)
    private val _deviceAuthInfo = MutableStateFlow(initialAuthInfo)
    val deviceAuthInfo: StateFlow<DeviceAuthInfo> = _deviceAuthInfo.asStateFlow()
    val deviceAuth: StateFlow<DeviceAuthInfo> = _deviceAuthInfo.asStateFlow()

    val isRegistered: StateFlow<Boolean> = _deviceAuthInfo.map { it.isRegistered }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initialAuthInfo.isRegistered)

    private val _linkedDevices = MutableStateFlow(
        if (initialAuthInfo.workspaceId.isNotBlank()) {
            DeviceRegistrationManager.getLinkedDevicesForWorkspace(application, initialAuthInfo.workspaceId)
        } else {
            DeviceRegistrationManager.getLinkedDevices(application)
        }
    )
    val linkedDevices: StateFlow<List<LinkedDeviceInfo>> = _linkedDevices.asStateFlow()

    private val _pendingPairingRequest = MutableStateFlow(DeviceRegistrationManager.getPendingPairingRequest(application))
    val pendingPairingRequest: StateFlow<PairingRequest?> = _pendingPairingRequest.asStateFlow()

    private val _incomingCloudRequests = MutableStateFlow<List<PairingRequest>>(emptyList())
    val incomingCloudRequests: StateFlow<List<PairingRequest>> = _incomingCloudRequests.asStateFlow()

    private val _remotePairingSession = MutableStateFlow<PairingRequest?>(null)
    val remotePairingSession: StateFlow<PairingRequest?> = _remotePairingSession.asStateFlow()

    private val _activeQrInviteToken = MutableStateFlow<String?>(null)
    val activeQrInviteToken: StateFlow<String?> = _activeQrInviteToken.asStateFlow()

    private val _activeQrPermission = MutableStateFlow(DeviceAuthInfo.PERMISSION_READ_WRITE)
    val activeQrPermission: StateFlow<String> = _activeQrPermission.asStateFlow()

    private val _pairingOtpResult = MutableStateFlow<String?>(null)
    val pairingOtpResult: StateFlow<String?> = _pairingOtpResult.asStateFlow()

    private val _approvedOtpToDisplay = MutableStateFlow<Pair<PairingRequest, String>?>(null)
    val approvedOtpToDisplay: StateFlow<Pair<PairingRequest, String>?> = _approvedOtpToDisplay.asStateFlow()

    private val lanAutoSyncManager: LanAutoSyncManager = LanAutoSyncManager(
        context = application,
        repository = repository,
        authProvider = { _deviceAuthInfo.value },
        scope = viewModelScope,
        onRemoteMerged = { triggerCloudPush(notifyLan = false) }
    )
    val lanSyncState: StateFlow<LanSyncUiState> = lanAutoSyncManager.state

    // Toast / UI Feedback Events (especially for Read-Only enforcement & Cloud actions)
    private val _uiMessageEvent = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val uiMessageEvent: SharedFlow<String> = _uiMessageEvent.asSharedFlow()

    private fun emitMessage(msg: String) {
        _uiMessageEvent.tryEmit(msg)
    }

    // Network & Cloud Sync States
    private val initialOnline = checkCurrentConnectivity(application)
    private val _isOnline = MutableStateFlow(initialOnline)
    val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _internetReachable = MutableStateFlow(initialOnline)
    val internetReachable: StateFlow<Boolean> = _internetReachable.asStateFlow()

    private val _connectivityStatus = MutableStateFlow(
        if (initialOnline) ConnectivityStatus.WIFI_CONNECTED else ConnectivityStatus.NO_NETWORK
    )
    val connectivityStatus: StateFlow<ConnectivityStatus> = _connectivityStatus.asStateFlow()

    private val _googleAuthDiagnostic = MutableStateFlow<GoogleAuthDiagnostic?>(null)
    val googleAuthDiagnostic: StateFlow<GoogleAuthDiagnostic?> = _googleAuthDiagnostic.asStateFlow()

    private val _pdfImportState = MutableStateFlow<PdfImportUiState>(PdfImportUiState.Idle)
    val pdfImportState: StateFlow<PdfImportUiState> = _pdfImportState.asStateFlow()

    private val _offlineFallbackBanner = MutableStateFlow<String?>(null)
    val offlineFallbackBanner: StateFlow<String?> = _offlineFallbackBanner.asStateFlow()

    val cloudSyncState: StateFlow<CloudSyncState> = cloudSyncRepository.syncState
    val lastCloudSyncTime: StateFlow<Long> = cloudSyncRepository.lastSyncTimestamp
    val cloudSyncError: StateFlow<String?> = cloudSyncRepository.syncError

    val pendingSyncCount: StateFlow<Int> = repository.pendingSyncCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val failedSyncCount: StateFlow<Int> = repository.failedSyncCount
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    val unresolvedConflicts: StateFlow<List<SyncConflict>> = repository.unresolvedConflicts
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Google Drive & Gmail Identity States (Role-Separated: Original Master vs Linked Save-Only)
    private val _registeredGmail = MutableStateFlow(
        initialAuthInfo.registeredGmail
            .ifBlank { try { Firebase.auth.currentUser?.email ?: "" } catch (_: Exception) { "" } }
    )
    val registeredGmail: StateFlow<String> = _registeredGmail.asStateFlow()

    private val _originalAdminGmail = MutableStateFlow(initialAuthInfo.originalAdminGmail)
    val originalAdminGmail: StateFlow<String> = _originalAdminGmail.asStateFlow()

    private val _isDriveAuthorized = MutableStateFlow(DeviceRegistrationManager.isDriveAuthorized(application))
    val isDriveAuthorized: StateFlow<Boolean> = _isDriveAuthorized.asStateFlow()

    private val _autoDriveSyncEnabled = MutableStateFlow(DeviceRegistrationManager.isAutoDriveSyncEnabled(application))
    val autoDriveSyncEnabled: StateFlow<Boolean> = _autoDriveSyncEnabled.asStateFlow()

    private val _lastCloudVaultSyncTime = MutableStateFlow(syncMetaPrefs.getLong("vault_backup_ts", 0L))
    val lastCloudVaultSyncTime: StateFlow<Long> = _lastCloudVaultSyncTime.asStateFlow()

    private val _cloudVaultError = MutableStateFlow<String?>(null)
    val cloudVaultError: StateFlow<String?> = _cloudVaultError.asStateFlow()

    private val _lastDriveSyncTime = MutableStateFlow(
        DeviceRegistrationManager.getLastDriveSyncTime(application)
    )
    val lastDriveSyncTime: StateFlow<Long> = _lastDriveSyncTime.asStateFlow()

    private val initialDriveError = DeviceRegistrationManager.getLastDriveSyncError(application)?.let { err ->
        if (err.contains("{\"error\"")) GoogleDriveSyncManager.parseDriveHttpError(403, err.substringAfter(":", err)).message else err
    }
    private val _lastDriveSyncError = MutableStateFlow(initialDriveError)
    val lastDriveSyncError: StateFlow<String?> = _lastDriveSyncError.asStateFlow()

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _driveNeedsConsent = MutableStateFlow(
        initialDriveError?.contains("Reconnect", ignoreCase = true) == true ||
            initialDriveError?.contains("permission needed", ignoreCase = true) == true ||
            initialDriveError?.contains("permission expired", ignoreCase = true) == true
    )
    val driveNeedsConsent: StateFlow<Boolean> = _driveNeedsConsent.asStateFlow()

    private val _driveConsentPromptEvents = MutableSharedFlow<IntentSender>(extraBufferCapacity = 1)
    val driveConsentPromptEvents: SharedFlow<IntentSender> = _driveConsentPromptEvents.asSharedFlow()

    private val _googleSignInFallbackIntentEvents = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
    val googleSignInFallbackIntentEvents: SharedFlow<Intent> = _googleSignInFallbackIntentEvents.asSharedFlow()

    private val _isGoogleSignInInProgress = MutableStateFlow(false)
    val isGoogleSignInInProgress: StateFlow<Boolean> = _isGoogleSignInInProgress.asStateFlow()

    private val _freeLocalModePreferred = MutableStateFlow(
        DeviceRegistrationManager.isFreeLocalModePreferred(application)
    )
    val freeLocalModePreferred: StateFlow<Boolean> = _freeLocalModePreferred.asStateFlow()

    private val _forceShowAuthScreen = MutableStateFlow(false)
    val forceShowAuthScreen: StateFlow<Boolean> = _forceShowAuthScreen.asStateFlow()

    private var pendingGoogleAuthSuccessCallback: ((FirebaseUser) -> Unit)? = null
    private var pendingGoogleAuthErrorCallback: ((String) -> Unit)? = null

    private val _currentOnboardingTab = MutableStateFlow(0)
    val currentOnboardingTab: StateFlow<Int> = _currentOnboardingTab.asStateFlow()

    @Volatile
    private var externalAuthFlowStartedAtMs: Long = 0L

    @Volatile
    private var hasAutoPromptedDriveThisSession = false

    private val _autoSyncCountdownSec = MutableStateFlow(0)
    val autoSyncCountdownSec: StateFlow<Int> = _autoSyncCountdownSec.asStateFlow()

    private val _isAutoSyncLoopActive = MutableStateFlow(false)
    val isAutoSyncLoopActive: StateFlow<Boolean> = _isAutoSyncLoopActive.asStateFlow()

    // App Version & Mandatory Force-Update Policy States
    private val _appUpdatePolicy = MutableStateFlow(
        AppUpdateManager.getEffectivePolicy(application, BuildConfig.VERSION_CODE)
    )
    val appUpdatePolicy: StateFlow<AppUpdatePolicy> = _appUpdatePolicy.asStateFlow()

    private val _isForceUpdateBlocked = MutableStateFlow(
        AppUpdateEvaluator.isUpdateRequired(BuildConfig.VERSION_CODE, _appUpdatePolicy.value)
    )
    val isForceUpdateBlocked: StateFlow<Boolean> = _isForceUpdateBlocked.asStateFlow()

    private fun currentFirebaseUid(): String = try {
        Firebase.auth.currentUser?.uid ?: ""
    } catch (_: Exception) {
        ""
    }

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private fun checkCurrentConnectivity(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun checkValidatedInternet(ctx: Context): Boolean {
        return try {
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
            val net = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(net) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        } catch (_: Exception) {
            false
        }
    }

    private fun updateConnectivityStatusFromState(caps: NetworkCapabilities? = null) {
        val app = getApplication<Application>()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val resolvedCaps = caps ?: cm?.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val hasTransport = resolvedCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val isWifi = resolvedCaps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true ||
            resolvedCaps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
        val isCell = resolvedCaps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val syncErr = cloudSyncRepository.syncError.value
        val syncSt = cloudSyncRepository.syncState.value

        _connectivityStatus.value = when {
            !_isOnline.value || !hasTransport -> ConnectivityStatus.NO_NETWORK
            !_internetReachable.value -> ConnectivityStatus.NO_INTERNET_ON_NETWORK
            syncSt == CloudSyncState.FAILED && !syncErr.isNullOrBlank() -> ConnectivityStatus.SERVER_UNREACHABLE
            syncSt == CloudSyncState.SYNCED -> ConnectivityStatus.ONLINE_SYNCED
            isWifi -> ConnectivityStatus.WIFI_CONNECTED
            isCell -> ConnectivityStatus.MOBILE_DATA
            else -> ConnectivityStatus.ONLINE_SYNCED
        }
    }

    private suspend fun probeActualInternetReachability(): Boolean = withContext(Dispatchers.IO) {
        if (!checkCurrentConnectivity(getApplication())) return@withContext false
        if (checkValidatedInternet(getApplication())) return@withContext true
        // Fallback live HTTP 204 probe + DNS socket probe for hotspots/networks missing NET_CAPABILITY_VALIDATED
        val httpOk = try {
            val url = java.net.URL("https://clients3.google.com/generate_204")
            val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                connectTimeout = 3_500
                readTimeout = 3_500
                useCaches = false
                instanceFollowRedirects = false
                requestMethod = "HEAD"
            }
            val code = conn.responseCode
            conn.disconnect()
            code in 200..399
        } catch (_: Exception) {
            false
        }
        if (httpOk) return@withContext true
        try {
            java.net.Socket().use { sock ->
                sock.connect(java.net.InetSocketAddress("8.8.8.8", 53), 2_500)
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    // Multi-Business State
    private val _activeBusinessId = MutableStateFlow(bizPrefs.getLong("active_business_id", 1L))
    val activeBusinessId: StateFlow<Long> = _activeBusinessId.asStateFlow()

    val allBusinesses: StateFlow<List<BusinessProfile>> = repository.allBusinesses
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeBusiness: StateFlow<BusinessProfile> = combine(allBusinesses, _activeBusinessId) { list, id ->
        list.find { it.id == id } ?: list.firstOrNull() ?: BusinessProfile(id = 1L, name = "IPKbizpro")
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessProfile(id = 1L, name = "IPKbizpro"))

    val effectiveDeviceAuth: StateFlow<DeviceAuthInfo> = combine(_deviceAuthInfo, activeBusiness) { raw, biz ->
        DeviceRegistrationManager.effectiveAuthForBusiness(biz, raw, getApplication())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), initialAuthInfo)

    private fun currentEffectiveAuth(biz: BusinessProfile? = activeBusiness.value): DeviceAuthInfo =
        DeviceRegistrationManager.effectiveAuthForBusiness(biz, _deviceAuthInfo.value, getApplication())

    // ERP Configuration (Language/RTL, Costing Method, Negative Stock, Staff Role, Notifications)
    private val _erpConfig = MutableStateFlow(ErpConfigManager.getConfig(application))
    val erpConfig: StateFlow<ErpConfig> = _erpConfig.asStateFlow()

    val allStaffRoles: StateFlow<List<StaffRoleProfile>> = repository.allStaffRoles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val currentRoleProfile: StateFlow<StaffRoleProfile> = combine(allStaffRoles, _erpConfig) { roles, cfg ->
        roles.find { it.roleName == cfg.activeStaffRole } ?: StaffRoleProfile(roleName = cfg.activeStaffRole)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), StaffRoleProfile(roleName = ErpConfig.ROLE_OWNER))

    fun updateErpConfig(newConfig: ErpConfig) {
        _erpConfig.value = newConfig
        ErpConfigManager.saveConfig(getApplication(), newConfig)
    }

    fun setLanguage(lang: String) = updateErpConfig(_erpConfig.value.copy(language = lang))
    fun setAllowNegativeStock(allow: Boolean) = updateErpConfig(_erpConfig.value.copy(allowNegativeStock = allow))
    fun setCostingMethod(method: String) = updateErpConfig(_erpConfig.value.copy(costingMethod = method))
    fun setAiPdfPhotoEntryEnabled(enabled: Boolean) {
        updateErpConfig(_erpConfig.value.copy(aiPdfPhotoEntryEnabled = enabled))
        emitMessage(
            if (enabled) "📄 PDF & Photo Data Entry فعال کر دیا گیا ہے"
            else "📄 PDF & Photo Data Entry بند کر دیا گیا ہے"
        )
    }
    fun setActiveStaffRole(roleName: String) {
        updateErpConfig(_erpConfig.value.copy(activeStaffRole = roleName))
        emitMessage("👤 Active Role switched to: $roleName")
    }

    fun switchBusiness(id: Long) {
        _activeBusinessId.value = id
        bizPrefs.edit().putLong("active_business_id", id).apply()
        _cartItems.value = emptyList()
        _selectedCustomerForSale.value = null
        _selectedPartyIdForDetail.value = null
        _activeShareableOtp.value = null
        _activeQrInviteToken.value = null
        _onlineInviteError.value = null
        _pairingUiStatus.value = PairingUiStatus.Idle
        activeOtpWasCloudBacked = false
        viewModelScope.launch {
            val biz = repository.getBusinessById(id)
            val effAuth = currentEffectiveAuth(biz)
            _linkedDevices.value = if (effAuth.workspaceId.isNotBlank()) {
                DeviceRegistrationManager.getLinkedDevicesForWorkspace(getApplication(), effAuth.workspaceId)
            } else {
                DeviceRegistrationManager.getLinkedDevices(getApplication())
            }
            repository.erpHelper.ensureDefaultCashBankAccounts(id, effAuth, currentFirebaseUid())
            if (biz != null) {
                autoPopulateTradeStockIfNeeded(biz, forceAddMissing = false, showToast = true)
            }
        }
    }

    private fun ensureCanWrite(): Boolean {
        val auth = currentEffectiveAuth()
        if (!auth.canWriteData) {
            emitMessage("⛔ Read-Only Mode: مین ایڈمن نے اس موبائل کو صرف دیکھنے (View Only) کی اجازت دی ہے۔")
            return false
        }
        return true
    }

    private fun ensurePermission(allowed: Boolean, actionName: String): Boolean {
        if (!ensureCanWrite()) return false
        if (!allowed) {
            emitMessage("🔐 Permission Denied: '${_erpConfig.value.activeStaffRole}' role cannot $actionName.")
            return false
        }
        return true
    }

    fun createNewBusiness(
        name: String,
        ownerName: String,
        phone: String,
        address: String,
        businessType: String,
        currencySymbol: String
    ) {
        if (!ensurePermission(currentRoleProfile.value.canManageSettings, "create businesses")) return
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val uid = currentFirebaseUid()
            val rawAuth = _deviceAuthInfo.value
            val effAuth = currentEffectiveAuth()
            val creatorDevId = rawAuth.ownDeviceId.ifBlank { rawAuth.deviceId }
            val profile = BusinessProfile(
                name = name.trim().ifEmpty { "New Business" },
                ownerName = ownerName.trim(),
                phone = phone.trim(),
                address = address.trim(),
                businessType = businessType.trim().ifEmpty { "General Store" },
                currencySymbol = currencySymbol.trim().ifEmpty { "Rs" },
                openingDate = now,
                createdByDeviceId = creatorDevId,
                createdByUserId = uid
            )
            val newId = repository.insertBusiness(profile, effAuth, uid)
            val createdBiz = repository.getBusinessById(newId) ?: profile.copy(id = newId)
            val createdAuth = currentEffectiveAuth(createdBiz)
            repository.erpHelper.ensureDefaultCashBankAccounts(newId, createdAuth, uid)
            val addedCount = autoPopulateTradeStockIfNeeded(createdBiz, forceAddMissing = true, showToast = false)
            repository.erpHelper.recordAudit(newId, "CREATE_BUSINESS", "BUSINESS", newId, "", profile.name, createdAuth, _erpConfig.value.activeStaffRole, uid)
            switchBusiness(newId)
            if (addedCount > 0) {
                emitMessage("✨ '${createdBiz.name}' کے لیے $addedCount کاروباری آئٹمز خودکار شامل ہو گئے!")
            }
            triggerCloudPush()
        }
    }

    fun updateBusiness(business: BusinessProfile) {
        val effAuth = currentEffectiveAuth(business)
        if (!DeviceRegistrationManager.canDeviceManageBusiness(business, effAuth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن / بنانے والا ہی پروفائل تبدیل کر سکتا ہے")
            return
        }
        if (!ensurePermission(currentRoleProfile.value.canManageSettings, "update business profile")) return
        viewModelScope.launch {
            val uid = currentFirebaseUid()
            repository.updateBusiness(business, effAuth, uid)
            repository.erpHelper.recordAudit(business.id, "UPDATE_BUSINESS", "BUSINESS", business.id, "", business.name, effAuth, _erpConfig.value.activeStaffRole, uid)
            autoPopulateTradeStockIfNeeded(business, forceAddMissing = false, showToast = true)
            triggerCloudPush()
        }
    }

    fun deleteBusiness(id: Long) {
        val targetBiz = allBusinesses.value.find { it.id == id }
        val effAuth = currentEffectiveAuth(targetBiz)
        if (!DeviceRegistrationManager.canDeviceManageBusiness(targetBiz, effAuth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن / بنانے والا ہی کاروبار حذف کر سکتا ہے")
            return
        }
        if (!ensurePermission(currentRoleProfile.value.canManageSettings, "delete business")) return
        viewModelScope.launch {
            repository.softDeleteBusiness(id, effAuth, currentFirebaseUid(), _erpConfig.value.activeStaffRole)
            val remaining = repository.allBusinesses.first()
            val next = remaining.firstOrNull()?.id ?: 1L
            switchBusiness(next)
            triggerCloudPush()
        }
    }

    private suspend fun autoPopulateTradeStockIfNeeded(
        business: BusinessProfile,
        forceAddMissing: Boolean,
        showToast: Boolean
    ): Int {
        // Linked secondary/counter devices must NEVER auto-insert starter stock on the workspace;
        // they receive the primary admin's exact catalog via Cloud Sync unless the user explicitly taps Apply.
        val effAuth = currentEffectiveAuth(business)
        if (effAuth.isRegistered && !effAuth.isPrimaryAdmin && !forceAddMissing) {
            return 0
        }
        val trade = BusinessStockCatalog.detectBusinessTrade(business.name, business.businessType)
        val sigKey = "trade_stock_sig_${business.id}"
        val appliedSig = bizPrefs.getString(sigKey, null)
        val existingInBiz = repository.getProductsIncludingDeletedForBusiness(business.id)

        val shouldRun = when {
            forceAddMissing -> true
            existingInBiz.isEmpty() -> true
            trade != BusinessTrade.GENERAL && appliedSig != trade.name -> true
            else -> false
        }
        if (!shouldRun) return 0

        val starterItems = BusinessStockCatalog.buildMissingStarterProducts(
            businessId = business.id,
            businessSyncId = business.syncId,
            businessName = business.name,
            businessType = business.businessType,
            existingProductNames = existingInBiz.map { it.name }.toSet()
        )
        if (starterItems.isEmpty()) {
            bizPrefs.edit().putString(sigKey, trade.name).apply()
            return 0
        }

        val uid = currentFirebaseUid()
        starterItems.forEach { prod ->
            repository.insertProduct(prod, effAuth, uid)
        }
        bizPrefs.edit().putString(sigKey, trade.name).apply()
        if (showToast) {
            emitMessage("📦 '${business.name}' (${trade.displayTitle}) کے ${starterItems.size} اسٹاک آئٹمز خودکار شامل ہو گئے!")
        }
        return starterItems.size
    }

    fun applyTradeStarterStockNow() {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "auto-populate trade stock")) return
        viewModelScope.launch {
            val biz = activeBusiness.value
            val count = autoPopulateTradeStockIfNeeded(biz, forceAddMissing = true, showToast = false)
            if (count > 0) {
                emitMessage("✅ $count نئے '${BusinessStockCatalog.detectBusinessTrade(biz.name, biz.businessType).displayTitle}' آئٹمز شامل ہو گئے!")
                triggerCloudPush()
            } else {
                emitMessage("ℹ️ اس کاروبار کے بنیادی اسٹاک آئٹمز پہلے سے موجود ہیں۔")
            }
        }
    }

    fun addSelectedStarterProducts(
        trade: BusinessTrade,
        selectedEntries: List<StarterCatalogEntry>,
        alsoUpdateBusinessType: Boolean
    ) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "add selected trade stock")) return
        if (selectedEntries.isEmpty()) {
            emitMessage("⚠️ کم از کم 1 اسٹاک آئٹم منتخب کریں")
            return
        }
        viewModelScope.launch {
            val biz = activeBusiness.value
            val auth = currentEffectiveAuth(biz)
            val uid = currentFirebaseUid()

            if (alsoUpdateBusinessType) {
                val updatedBiz = biz.copy(businessType = trade.displayTitle)
                repository.updateBusiness(updatedBiz, auth, uid)
                bizPrefs.edit().putString("trade_stock_sig_${biz.id}", trade.name).apply()
            }

            val existingInBiz = repository.getProductsIncludingDeletedForBusiness(biz.id)
            val productsToAdd = BusinessStockCatalog.buildStarterProductsForTrade(
                trade = trade,
                businessId = biz.id,
                businessSyncId = biz.syncId,
                existingProductNames = existingInBiz.map { it.name }.toSet(),
                selectedEntryNames = selectedEntries.map { it.name }.toSet()
            )
            productsToAdd.forEach { prod ->
                repository.insertProduct(prod, auth, uid)
            }
            if (productsToAdd.isNotEmpty()) {
                repository.erpHelper.recordAudit(
                    biz.id,
                    "ADD_TRADE_STOCK",
                    "PRODUCT",
                    biz.id,
                    "",
                    "${trade.displayTitle}: ${productsToAdd.size} items",
                    auth,
                    _erpConfig.value.activeStaffRole,
                    uid
                )
                emitMessage("✅ ${productsToAdd.size} منتخب اسٹاک آئٹمز (${trade.displayTitle}) شامل ہو گئے!")
                triggerCloudPush()
            } else {
                emitMessage(
                    if (alsoUpdateBusinessType) "✅ کاروبار کی قسم '${trade.displayTitle}' اپڈیٹ ہو گئی (منتخب آئٹمز پہلے سے موجود ہیں)۔"
                    else "ℹ️ منتخب کردہ آئٹمز پہلے سے اسٹاک میں موجود ہیں۔"
                )
            }
        }
    }

    fun addProductsFromSelectedTrades(
        trades: List<BusinessTrade>,
        selectedEntries: List<StarterCatalogEntry>,
        targetStockListName: String = "Main Stock",
        applyPrimaryTrade: Boolean = false
    ) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "add multi-trade stock")) return
        if (selectedEntries.isEmpty()) {
            emitMessage("⚠️ کم از کم 1 اسٹاک آئٹم منتخب کریں")
            return
        }
        viewModelScope.launch {
            val biz = activeBusiness.value
            val auth = currentEffectiveAuth(biz)
            val uid = currentFirebaseUid()
            val cleanListName = targetStockListName.trim().ifBlank { "Main Stock" }

            if (applyPrimaryTrade && trades.isNotEmpty()) {
                val primaryTrade = trades.first()
                val updatedBiz = biz.copy(businessType = primaryTrade.displayTitle)
                repository.updateBusiness(updatedBiz, auth, uid)
                bizPrefs.edit().putString("trade_stock_sig_${biz.id}", primaryTrade.name).apply()
            }

            val existingInBiz = repository.getProductsIncludingDeletedForBusiness(biz.id)
            val toInsert = BusinessStockCatalog.buildStarterProductsForTrades(
                trades = trades.ifEmpty { listOf(BusinessTrade.GENERAL) }.toSet(),
                businessId = biz.id,
                businessSyncId = biz.syncId,
                existingProductNames = existingInBiz.map { it.name }.toSet(),
                selectedEntryNames = selectedEntries.map { it.name }.toSet(),
                stockListName = cleanListName
            ).map { prod ->
                if (prod.barcode.isBlank() && prod.salePrice > 0.0) {
                    prod.copy(barcode = BarcodePriceHelper.generatePriceEncodedBarcode(prod.salePrice, prod.name))
                } else prod
            }

            toInsert.forEach { prod ->
                repository.insertProduct(prod, auth, uid)
            }
            if (toInsert.isNotEmpty()) {
                repository.erpHelper.recordAudit(
                    biz.id,
                    "ADD_MULTI_TRADE_STOCK",
                    "PRODUCT",
                    biz.id,
                    "",
                    "$cleanListName: ${toInsert.size} items (${trades.joinToString { it.displayTitle }})",
                    auth,
                    _erpConfig.value.activeStaffRole,
                    uid
                )
                emitMessage("✅ ${toInsert.size} آئٹمز '$cleanListName' اسٹاک لسٹ میں شامل ہو گئے!")
                triggerCloudPush()
            } else {
                emitMessage("ℹ️ منتخب کردہ تمام آئٹمز پہلے سے اسٹاک میں موجود ہیں۔")
            }
        }
    }

    fun generateAiStockForTrade(trade: BusinessTrade) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "generate AI stock items")) return
        viewModelScope.launch {
            _aiStockState.value = AiUiState.Loading
            val biz = activeBusiness.value
            val existingNames = products.value.map { it.name }
            val result = aiService.generateStructuredStock(
                businessName = biz.name,
                businessType = trade.displayTitle,
                currencySymbol = biz.currencySymbol,
                existingItemNames = existingNames
            )
            result.onSuccess { suggestions ->
                val normalizedExisting = existingNames.map { it.trim().lowercase() }.toMutableSet()
                var insertedCount = 0
                val auth = currentEffectiveAuth(biz)
                val uid = currentFirebaseUid()
                suggestions.forEach { s ->
                    val norm = s.name.trim().lowercase()
                    if (norm.isNotEmpty() && normalizedExisting.add(norm)) {
                        val barcode = if (s.salePrice > 0.0) BarcodePriceHelper.generatePriceEncodedBarcode(s.salePrice, s.name) else ""
                        val item = ProductItem(
                            businessId = biz.id,
                            businessSyncId = biz.syncId,
                            name = s.name,
                            category = s.category,
                            purchasePrice = s.purchasePrice,
                            salePrice = s.salePrice,
                            stockQuantity = s.stockQuantity,
                            lowStockAlert = s.lowStockAlert,
                            unit = s.unit,
                            barcode = barcode,
                            stockListName = _stockListFilter.value.takeIf { it != "All" } ?: "Main Stock",
                            description = "AI Generated (${trade.displayTitle})"
                        )
                        repository.insertProduct(item, auth, uid)
                        insertedCount++
                    }
                }
                _aiStockState.value = AiUiState.Success(
                    "✨ AI نے '${trade.displayTitle}' کے لیے $insertedCount نئے اسٹاک آئٹمز شامل کر دیے!"
                )
                triggerCloudPush()
            }.onFailure { err ->
                _aiStockState.value = AiUiState.Error(err.localizedMessage ?: "AI stock generation failed.")
            }
        }
    }

    fun generateAiStockForActiveBusiness() {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "generate AI stock items")) return
        viewModelScope.launch {
            _aiStockState.value = AiUiState.Loading
            val biz = activeBusiness.value
            val existingNames = products.value.map { it.name }
            val result = aiService.generateStructuredStock(
                businessName = biz.name,
                businessType = biz.businessType,
                currencySymbol = biz.currencySymbol,
                existingItemNames = existingNames
            )
            result.onSuccess { suggestions ->
                val normalizedExisting = existingNames.map { it.trim().lowercase() }.toMutableSet()
                var insertedCount = 0
                val auth = currentEffectiveAuth(biz)
                val uid = currentFirebaseUid()
                suggestions.forEach { s ->
                    val norm = s.name.trim().lowercase()
                    if (norm.isNotEmpty() && normalizedExisting.add(norm)) {
                        val barcode = if (s.salePrice > 0.0) BarcodePriceHelper.generatePriceEncodedBarcode(s.salePrice, s.name) else ""
                        val item = ProductItem(
                            businessId = biz.id,
                            businessSyncId = biz.syncId,
                            name = s.name,
                            category = s.category,
                            purchasePrice = s.purchasePrice,
                            salePrice = s.salePrice,
                            stockQuantity = s.stockQuantity,
                            lowStockAlert = s.lowStockAlert,
                            unit = s.unit,
                            barcode = barcode,
                            stockListName = _stockListFilter.value.takeIf { it != "All" } ?: "Main Stock",
                            description = "AI Generated for ${biz.name}"
                        )
                        repository.insertProduct(item, auth, uid)
                        insertedCount++
                    }
                }
                _aiStockState.value = AiUiState.Success(
                    "✨ AI نے '${biz.name}' کے لیے $insertedCount نئے اسٹاک آئٹمز شامل کر دیے!"
                )
                triggerCloudPush()
            }.onFailure { err ->
                _aiStockState.value = AiUiState.Error(err.localizedMessage ?: "AI stock generation failed.")
            }
        }
    }

    fun resetAiStockState() {
        _aiStockState.value = AiUiState.Idle
    }

    fun scanReceiptWithAi(
        photoPath: String,
        onExtracted: (AiReceiptExtraction) -> Unit
    ) {
        if (photoPath.isBlank()) {
            _aiReceiptScanState.value = AiUiState.Error("Please attach a receipt photo first.")
            return
        }
        viewModelScope.launch {
            _aiReceiptScanState.value = AiUiState.Loading
            try {
                val bmp = withContext(Dispatchers.IO) {
                    ReceiptPhotoStorage.loadScaledBitmap(photoPath, 1024)
                } ?: run {
                    _aiReceiptScanState.value = AiUiState.Error("Could not decode receipt image.")
                    return@launch
                }
                val result = try {
                    aiService.extractReceiptFromBitmap(bmp, settings.value.currencySymbol)
                } finally {
                    bmp.recycle()
                }
                result.onSuccess { extracted ->
                    _aiReceiptScanState.value = AiUiState.Success(
                        "AI read receipt: ${settings.value.currencySymbol} ${MoneyMath.round2(extracted.amount)}"
                    )
                    onExtracted(extracted)
                }.onFailure { err ->
                    _aiReceiptScanState.value = AiUiState.Error(err.localizedMessage ?: "AI could not read receipt.")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiReceiptScanState.value = AiUiState.Error(e.localizedMessage ?: "AI scan error.")
            }
        }
    }

    fun resetAiReceiptState() {
        _aiReceiptScanState.value = AiUiState.Idle
    }

    private fun buildSanitizedBusinessSummary(): String {
        val biz = activeBusiness.value
        val prods = products.value.filter { !it.isArchived }
        val parties = allParties.value
        val sales = allSales.value
        val expenses = allExpenses.value
        val diary = diaryEntries.value
        val lowStock = prods.filter { it.isLowStock }
        val customerReceivable = parties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0 }.sumOf { it.currentBalance }
        val supplierPayable = parties.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && it.currentBalance > 0 }.sumOf { it.currentBalance }
        val totalSales = sales.sumOf { it.grandTotal }
        val totalExpenses = expenses.sumOf { it.amount }
        val pendingDiary = diary.count { !it.isCompleted }
        val cashTotal = allCashBankAccounts.value.sumOf { it.currentBalance }
        val topProducts = prods.sortedByDescending { it.stockQuantity * it.salePrice }.take(12)
        val topDueCustomers = parties.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0 }
            .sortedByDescending { it.currentBalance }.take(8)

        val raw = buildString {
            appendLine("Business Name: ${biz.name}, Type: ${biz.businessType}, Currency: ${biz.currencySymbol}")
            appendLine("Detected Trade: ${BusinessStockCatalog.detectBusinessTrade(biz.name, biz.businessType).displayTitle}")
            appendLine("Active Products: ${prods.size} (Low Stock: ${lowStock.size} -> ${lowStock.take(8).joinToString { "${it.name} (${it.stockQuantity} ${it.unit})" }})")
            appendLine("Top Inventory: ${topProducts.joinToString { "${it.name} @ ${biz.currencySymbol} ${it.salePrice} (Qty ${it.stockQuantity})" }}")
            appendLine("Customers Count: ${parties.count { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER }}, Receivable (Lena Hai): ${biz.currencySymbol} ${MoneyMath.round2(customerReceivable)}")
            appendLine("Top Due Customers: ${topDueCustomers.joinToString { "${it.name} (${biz.currencySymbol} ${MoneyMath.round2(it.currentBalance)})" }}")
            appendLine("Suppliers Count: ${parties.count { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER }}, Payable (Dena Hai): ${biz.currencySymbol} ${MoneyMath.round2(supplierPayable)}")
            appendLine("Cash & Bank Total: ${biz.currencySymbol} ${MoneyMath.round2(cashTotal)}")
            appendLine("Total Sales Count: ${sales.size}, Total Sales Revenue: ${biz.currencySymbol} ${MoneyMath.round2(totalSales)}")
            appendLine("Total Expenses: ${biz.currencySymbol} ${MoneyMath.round2(totalExpenses)}")
            appendLine("Pending Diary Reminders/Notes: $pendingDiary")
        }
        return FirebaseAiBusinessService.sanitizeBusinessContextForAi(raw)
    }

    private fun localAiFallbackText(question: String): String {
        val biz = activeBusiness.value
        val prods = products.value.filter { !it.isArchived }
        val parties = allParties.value
        val todayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todaySalesTotal = allSales.value.filter { it.timestamp >= todayStart }.sumOf { it.grandTotal }
        val todayExpensesTotal = allExpenses.value.filter { it.timestamp >= todayStart }.sumOf { it.amount }
        val estimatedProfit = todaySalesTotal - todayExpensesTotal
        val lowStockNames = prods.filter { it.isLowStock }.map { it.name }
        val topDueCustomers = parties
            .filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0.0 }
            .sortedByDescending { it.currentBalance }
            .take(8)
            .map { it.name to it.currentBalance }
        return FirebaseAiBusinessService.answerOfflineFallback(
            question = question,
            todaySalesTotal = todaySalesTotal,
            todayExpensesTotal = todayExpensesTotal,
            estimatedProfit = estimatedProfit,
            lowStockNames = lowStockNames,
            topDueCustomers = topDueCustomers,
            currencySymbol = biz.currencySymbol
        )
    }

    fun refreshAiBusinessInsights() {
        val biz = activeBusiness.value
        val prods = products.value.filter { !it.isArchived }
        val parties = allParties.value
        val todayStart = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val todaySalesTotal = allSales.value.filter { it.timestamp >= todayStart }.sumOf { it.grandTotal }
        val todayExpensesTotal = allExpenses.value.filter { it.timestamp >= todayStart }.sumOf { it.amount }
        val estimatedProfit = todaySalesTotal - todayExpensesTotal
        val lowStockNames = prods.filter { it.isLowStock }.map { it.name }
        val topDueCustomers = parties
            .filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0.0 }
            .sortedByDescending { it.currentBalance }
            .take(8)
            .map { it.name to it.currentBalance }
        val pendingDiary = diaryEntries.value.count { !it.isCompleted }

        _aiBusinessInsights.value = FirebaseAiBusinessService.generateLocalBusinessInsights(
            todaySalesTotal = todaySalesTotal,
            todayExpensesTotal = todayExpensesTotal,
            estimatedProfit = estimatedProfit,
            lowStockNames = lowStockNames,
            topDueCustomers = topDueCustomers,
            dueRemindersCount = pendingDiary,
            currencySymbol = biz.currencySymbol
        )
    }

    fun askAiAssistant(question: String) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            _aiAssistantState.value = AiUiState.Loading
            val contextSummary = buildSanitizedBusinessSummary()
            if (!_isOnline.value) {
                val offlineReply = localAiFallbackText(clean)
                _aiAssistantState.value = AiUiState.Success(offlineReply)
                return@launch
            }

            val acc = StringBuilder()
            try {
                withTimeout(60_000L) {
                    aiService.askAssistantStream(clean, contextSummary).collect { chunk ->
                        acc.append(chunk)
                        _aiAssistantState.value = AiUiState.Streaming(acc.toString())
                    }
                }
                if (acc.isNotBlank()) {
                    _aiAssistantState.value = AiUiState.Success(acc.toString())
                } else {
                    _aiAssistantState.value = AiUiState.Error("AI returned an empty response.")
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                _aiAssistantState.value = AiUiState.Error("AI assistant timed out after 60 seconds.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _aiAssistantState.value = AiUiState.Error(e.localizedMessage ?: "AI assistant failed.")
            }
        }
    }

    fun sendAiAssistantMessage(question: String, isQueuedRetry: Boolean = false) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        refreshAiBusinessInsights()

        val historySnapshot = _aiChatMessages.value
        val userMsg = AiChatMessage(
            id = "u_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
            text = clean,
            isFromUser = true,
            isOfflineFallback = !_isOnline.value,
            isQueuedForOnline = !_isOnline.value
        )
        if (!isQueuedRetry) {
            _aiChatMessages.value = historySnapshot + userMsg
        }

        val contextSummary = buildSanitizedBusinessSummary()
        if (!_isOnline.value) {
            _aiQueuedQuestions.value = (_aiQueuedQuestions.value + clean).distinct()
            val offlineReply = localAiFallbackText(clean) +
                "\n\n📌 آپ کا سوال محفوظ کر لیا گیا ہے — انٹرنیٹ آتے ہی Gemini AI اس کا مکمل تفصیلی جواب خود بخود دے گا۔"
            val botMsg = AiChatMessage(
                id = "a_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}",
                text = offlineReply,
                isFromUser = false,
                isOfflineFallback = true
            )
            _aiChatMessages.value = _aiChatMessages.value + botMsg
            return
        }

        viewModelScope.launch {
            _isAiResponding.value = true
            val streamId = "a_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(4)}"
            val placeholder = AiChatMessage(id = streamId, text = "", isFromUser = false)
            _aiChatMessages.value = _aiChatMessages.value + placeholder

            val acc = StringBuilder()
            try {
                withTimeout(60_000L) {
                    aiService.askAssistantStream(
                        question = clean,
                        businessContextSummary = contextSummary,
                        chatHistory = historySnapshot.takeLast(8)
                    ).collect { chunk ->
                        acc.append(chunk)
                        val (displayText, _) = FirebaseAiBusinessService.extractPendingAction(acc.toString())
                        _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                            if (msg.id == streamId) msg.copy(text = displayText) else msg
                        }
                    }
                }
                val rawFull = acc.toString()
                val (cleanText, pendingAct) = FirebaseAiBusinessService.extractPendingAction(rawFull)
                _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                    if (msg.id == streamId) {
                        msg.copy(
                            text = cleanText.ifBlank { "جواب تیار نہیں ہو سکا، براہ کرم دوبارہ کوشش کریں۔" }
                        )
                    } else msg
                }
                if (pendingAct != null) {
                    _aiPendingAction.value = pendingAct
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                val fallback = localAiFallbackText(clean)
                _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                    if (msg.id == streamId) msg.copy(text = "⏱ AI ٹائم آؤٹ — مقامی خلاصہ:\n$fallback", isOfflineFallback = true) else msg
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val fallback = localAiFallbackText(clean)
                _aiChatMessages.value = _aiChatMessages.value.map { msg ->
                    if (msg.id == streamId) {
                        msg.copy(
                            text = "⚠️ کلاؤڈ AI دستیاب نہیں (${e.localizedMessage ?: "Error"})\n\n$fallback",
                            isOfflineFallback = true
                        )
                    } else msg
                }
            } finally {
                _isAiResponding.value = false
            }
        }
    }

    private fun flushQueuedAiQuestionsIfOnline() {
        val pending = _aiQueuedQuestions.value
        if (pending.isEmpty() || !_isOnline.value) return
        _aiQueuedQuestions.value = emptyList()
        viewModelScope.launch {
            delay(1200L)
            pending.forEach { q ->
                sendAiAssistantMessage(q, isQueuedRetry = true)
            }
        }
    }

    fun clearAiConversation() {
        _aiChatMessages.value = emptyList()
        _aiPendingAction.value = null
        _aiQueuedQuestions.value = emptyList()
        refreshAiBusinessInsights()
    }

    fun dismissPendingAiAction() {
        _aiPendingAction.value = null
    }

    fun confirmPendingAiAction() {
        val action = _aiPendingAction.value ?: return
        _aiPendingAction.value = null
        when (action.type.uppercase()) {
            "GENERATE_STOCK" -> {
                generateAiStockForActiveBusiness()
                emitMessage("✨ AI اسٹاک تجاویز شامل کی جا رہی ہیں...")
            }
            "DIARY", "CREATE_REMINDER" -> {
                addDiaryEntry(
                    title = action.title,
                    content = "Created by AI Assistant (${action.category})",
                    category = DiaryEntry.CATEGORY_REMINDER,
                    amount = action.amount,
                    party = null,
                    entryTimestamp = System.currentTimeMillis(),
                    isReminderEnabled = true,
                    reminderTimestamp = System.currentTimeMillis() + 24L * 60L * 60L * 1000L
                )
                emitMessage("🗓 ڈائری ریمائنڈر '${action.title}' محفوظ ہو گیا!")
            }
            "EXPENSE", "ADD_EXPENSE" -> {
                if (action.amount > 0.0) {
                    addExpense(
                        BusinessExpense(
                            businessId = _activeBusinessId.value,
                            businessSyncId = activeBusiness.value.syncId,
                            amount = MoneyMath.round2(action.amount),
                            category = action.category.ifBlank { "Misc" },
                            note = action.title.ifBlank { "AI Logged Expense" },
                            paymentMethod = "Cash"
                        )
                    )
                } else {
                    switchTab(VyaparTab.EXPENSES)
                }
            }
            "OPEN_REPORT" -> {
                switchTab(VyaparTab.REPORTS)
            }
            else -> emitMessage("✅ AI ایکشن مکمل ہو گیا")
        }
    }

    fun resetAiAssistantState() {
        _aiAssistantState.value = AiUiState.Idle
    }

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // Yield briefly so MainActivity's initial SurfaceSyncGroup frame renders without Main-Thread contention
            delay(120L)
            // Schedule resilient background WorkManager periodic sync off Main Thread
            CloudSyncWorker.schedulePeriodicSync(application)
            if (_autoDriveSyncEnabled.value) {
                CloudSyncWorker.schedulePeriodicDriveBackup(application)
            }
            // Clean stale upgrade/error/cache flags safely while preserving Room DB, profiles, and linked devices
            val upgradeDecision = AppUpgradeStateSanitizer.sanitizeOnAppStart(application)
            if (upgradeDecision.shouldClearStaleCaches) {
                cloudSyncRepository.clearStaleCache()
            }
            // CRITICAL: Backfill syncId on v2 -> v3 upgraded rows BEFORE any seeding or sync
            repository.backfillMissingSyncIds()
            repository.autoResolveSafeConflicts(currentEffectiveAuth().isPrimaryAdmin)
            repository.resetAllFailedToPending()
            // Scrub any legacy pre-bundled seed_* test customers/suppliers/txs/products & untouched placeholder banks on every update
            repository.cleanupLegacySeedTestData()
            val defBiz = repository.ensureDefaultBusiness()
            repository.erpHelper.ensureDefaultStaffRoles()
            repository.erpHelper.ensureDefaultCashBankAccounts(defBiz.id, currentEffectiveAuth(defBiz), currentFirebaseUid())
            val existing = repository.allProducts.first()
            val initialSeedDone = bizPrefs.getBoolean("initial_seed_done", false)
            if (existing.isNotEmpty()) {
                repository.ensureBarcodesForProducts()
            }
            if (!initialSeedDone) {
                bizPrefs.edit().putBoolean("initial_seed_done", true).apply()
            }
            val currentBiz = repository.getBusinessById(_activeBusinessId.value) ?: defBiz
            autoPopulateTradeStockIfNeeded(currentBiz, forceAddMissing = false, showToast = false)
            repository.erpHelper.ensureDefaultCashBankAccounts(_activeBusinessId.value, currentEffectiveAuth(currentBiz), currentFirebaseUid())
            refreshDeviceAuthState()
            AutoBackupManager.checkAndPerformScheduledBackup(application, repository)
            refreshAutoBackupState()
            refreshPublicDownloadBackups()
            checkErpNotifications()
            checkAppUpdatePolicy()
            val signedInUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
            if (signedInUser != null) {
                if (_deviceAuthInfo.value.isRegistered) {
                    startCloudSessionIfReady(signedInUser)
                } else if (_isOnline.value) {
                    tryAutoRecoverWorkspaceOnSignIn(signedInUser)
                }
            }
            if (!_isOnline.value) {
                _internetReachable.value = false
                cloudSyncRepository.markOffline()
                runOfflineLanFallbackAndUpdateStatus(isManual = false)
            }
        }

        // Case 2: Keep linked secondary devices focused on Main Device's single shared profile
        // ONLY when they did not already create their own Main Account before linking
        // and have not manually created a separate business there.
        viewModelScope.launch {
            allBusinesses.collect { list ->
                val auth = _deviceAuthInfo.value
                if (!auth.isRegistered || auth.isPrimaryAdmin || auth.hasOwnMainAccount) return@collect
                val activeList = list.filter { !it.isDeleted && !it.isArchived }
                if (activeList.isEmpty()) return@collect
                val current = activeList.find { it.id == _activeBusinessId.value }
                val myDevId = auth.deviceId.trim()
                val userOwnSelected = current != null && myDevId.isNotBlank() && current.createdByDeviceId == myDevId
                if (!userOwnSelected) {
                    val cloudMainTarget = activeList.firstOrNull {
                        it.createdByDeviceId.isNotBlank() && it.createdByDeviceId != myDevId
                    } ?: activeList.firstOrNull { !it.isDeleted }
                    if (cloudMainTarget != null && cloudMainTarget.id != _activeBusinessId.value) {
                        _activeBusinessId.value = cloudMainTarget.id
                        bizPrefs.edit().putLong("active_business_id", cloudMainTarget.id).apply()
                    }
                }
            }
        }

        // Network monitor for automatic online sync across Wi-Fi, Mobile Data, LAN & Cloud Vault
        try {
            val cm = application.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                private var lastTransportSignature: String = ""

                private fun handleOnlineTransport(caps: NetworkCapabilities?) {
                    val hasWifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
                    val hasCell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
                    val hasEth = caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true
                    val hasValidated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
                    val sig = "$hasWifi|$hasCell|$hasEth|$hasValidated"
                    val wasOffline = !_isOnline.value
                    val wasUnreachable = !_internetReachable.value
                    val transportChanged = sig != lastTransportSignature
                    lastTransportSignature = sig
                    _isOnline.value = true

                    if (hasValidated) {
                        _internetReachable.value = true
                        _offlineFallbackBanner.value = null
                    }
                    updateConnectivityStatusFromState(caps)

                    if (wasOffline || transportChanged || (hasValidated && wasUnreachable)) {
                        viewModelScope.launch(Dispatchers.IO) {
                            val reachable = if (hasValidated) true else probeActualInternetReachability()
                            _internetReachable.value = reachable
                            updateConnectivityStatusFromState(caps)
                            if (!reachable) {
                                cloudSyncRepository.markOffline()
                                updateConnectivityStatusFromState(caps)
                                runOfflineLanFallbackAndUpdateStatus(isManual = false)
                                return@launch
                            }
                            _offlineFallbackBanner.value = null
                            repository.autoResolveSafeConflicts(currentEffectiveAuth().isPrimaryAdmin)
                            repository.resetAllFailedToPending()
                            val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                            val rawCurAuth = _deviceAuthInfo.value
                            if (currentUser != null && rawCurAuth.isRegistered &&
                                (rawCurAuth.workspaceId.isBlank() ||
                                    ((rawCurAuth.isPrimaryAdmin || rawCurAuth.hasOwnMainAccount) && rawCurAuth.ownWorkspaceId.isBlank()))
                            ) {
                                startCloudSessionIfReady(currentUser)
                            }
                            triggerCloudPush()
                            checkAppUpdatePolicy()
                            flushQueuedAiQuestionsIfOnline()
                        }
                    }
                }

                override fun onAvailable(network: Network) {
                    val caps = cm?.getNetworkCapabilities(network)
                    handleOnlineTransport(caps)
                }

                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    if (networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                        handleOnlineTransport(networkCapabilities)
                    }
                }

                override fun onLost(network: Network) {
                    val online = checkCurrentConnectivity(application)
                    _isOnline.value = online
                    if (!online) {
                        lastTransportSignature = ""
                        _internetReachable.value = false
                        updateConnectivityStatusFromState()
                        cloudSyncRepository.markOffline()
                        viewModelScope.launch(Dispatchers.IO) {
                            runOfflineLanFallbackAndUpdateStatus(isManual = false)
                        }
                    } else {
                        _internetReachable.value = checkValidatedInternet(application)
                        updateConnectivityStatusFromState()
                        triggerCloudPush()
                    }
                }
            }
            cm?.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        } catch (_: Exception) {
        }

        // Periodic local snapshot backup loop
        viewModelScope.launch(Dispatchers.IO) {
            while (true) {
                delay(30 * 60 * 1000L)
                AutoBackupManager.checkAndPerformScheduledBackup(application, repository)
                refreshAutoBackupState()
                triggerCloudPush()
            }
        }

        // Wake auto-sync loop whenever pending items arrive while online
        viewModelScope.launch {
            combine(pendingSyncCount, failedSyncCount) { pending, failed ->
                pending > 0 || failed > 0
            }.collect { hasWork ->
                if (hasWork && _isOnline.value) {
                    autoSyncWakeChannel.trySend(Unit)
                }
            }
        }

        // Continuous Auto-Retry Sync Loop (Local DB Queue + Firestore + Cloud Vault + Wi-Fi/LAN/Mobile Data)
        // Stops cleanly when non-retryable errors occur or after capped retries so errors never loop infinitely.
        viewModelScope.launch(Dispatchers.IO) {
            delay(1500L)
            var consecutiveFailures = 0
            while (true) {
                val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                val auth = _deviceAuthInfo.value
                val vaultDirty = isCloudVaultUploadNeeded()
                val cloudErr = cloudSyncRepository.syncError.value
                val vaultErr = _cloudVaultError.value
                val shouldRun = consecutiveFailures < 5 && AutoSyncPolicy.hasMoreSyncWork(
                    isOnline = _isOnline.value,
                    pendingFirestoreCount = pendingSyncCount.value,
                    canWriteToCloud = auth.canWriteData || auth.hasOwnMainAccount,
                    hasFirebaseUser = user != null,
                    hasPendingCloudVaultChanges = vaultDirty,
                    failedFirestoreCount = failedSyncCount.value,
                    hasCloudSyncError = !cloudErr.isNullOrBlank(),
                    hasVaultSyncError = !vaultErr.isNullOrBlank(),
                    isCloudErrorRetryable = !CloudSyncErrorClassifier.isNonRetryableErrorMessage(cloudErr),
                    isVaultErrorRetryable = !CloudSyncErrorClassifier.isNonRetryableErrorMessage(vaultErr)
                )

                if (shouldRun) {
                    _isAutoSyncLoopActive.value = true
                    _autoSyncCountdownSec.value = 0
                    val stepOk = performUnifiedSyncStep(forceCloudVaultUpload = false, isManual = false)
                    updateConnectivityStatusFromState()
                    consecutiveFailures = if (stepOk) 0 else (consecutiveFailures + 1).coerceAtMost(6)

                    val postUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                    val postAuth = _deviceAuthInfo.value
                    val postVaultDirty = isCloudVaultUploadNeeded()
                    val postCloudErr = cloudSyncRepository.syncError.value
                    val postVaultErr = _cloudVaultError.value
                    val keepLooping = consecutiveFailures < 5 && AutoSyncPolicy.hasMoreSyncWork(
                        isOnline = _isOnline.value,
                        pendingFirestoreCount = pendingSyncCount.value,
                        canWriteToCloud = postAuth.canWriteData || postAuth.hasOwnMainAccount,
                        hasFirebaseUser = postUser != null,
                        hasPendingCloudVaultChanges = postVaultDirty,
                        failedFirestoreCount = failedSyncCount.value,
                        hasCloudSyncError = !postCloudErr.isNullOrBlank(),
                        hasVaultSyncError = !postVaultErr.isNullOrBlank(),
                        isCloudErrorRetryable = !CloudSyncErrorClassifier.isNonRetryableErrorMessage(postCloudErr),
                        isVaultErrorRetryable = !CloudSyncErrorClassifier.isNonRetryableErrorMessage(postVaultErr)
                    )

                    if (keepLooping) {
                        val baseWait = AutoSyncPolicy.backoffDelaySeconds(consecutiveFailures)
                        val waitSeconds = if (!_internetReachable.value) maxOf(baseWait, 30) else baseWait
                        for (sec in waitSeconds downTo 1) {
                            if (!_isOnline.value) break
                            _autoSyncCountdownSec.value = sec
                            val wokenEarly = withTimeoutOrNull(1000L) {
                                autoSyncWakeChannel.receive()
                                true
                            } == true
                            if (wokenEarly) {
                                consecutiveFailures = 0
                                break
                            }
                        }
                        _autoSyncCountdownSec.value = 0
                    } else {
                        _isAutoSyncLoopActive.value = false
                        _autoSyncCountdownSec.value = 0
                        autoSyncWakeChannel.receive()
                        consecutiveFailures = 0
                    }
                } else {
                    _isAutoSyncLoopActive.value = false
                    _autoSyncCountdownSec.value = 0
                    autoSyncWakeChannel.receive()
                    consecutiveFailures = 0
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        cloudSyncRepository.stopAllListeners()
        lanAutoSyncManager.stop()
        try {
            val cm = getApplication<Application>().getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            networkCallback?.let { cm?.unregisterNetworkCallback(it) }
        } catch (_: Exception) {
        }
    }

    // Active Tab Navigation
    private val _currentTab = MutableStateFlow(VyaparTab.DASHBOARD)
    val currentTab: StateFlow<VyaparTab> = _currentTab.asStateFlow()

    fun switchTab(tab: VyaparTab) {
        _currentTab.value = tab
    }

    fun handleNotificationTarget(target: NotificationRouteTarget) {
        _currentTab.value = target.tab
        when (target.tab) {
            VyaparTab.KHATA -> {
                target.khataPartyTypeIndex?.let { _khataSelectedPartyTypeIndex.value = it }
            }
            VyaparTab.STOCK -> {
                _stockOnlyLowStock.value = target.stockLowOnly
            }
            VyaparTab.DIARY -> {
                target.diaryEntryId?.let { _focusedDiaryEntryId.value = it }
            }
            else -> Unit
        }
    }

    // Settings (derived from activeBusiness profile)
    val settings: StateFlow<BusinessSettings> = activeBusiness.map { biz ->
        BusinessSettings(
            id = 1,
            shopName = biz.name,
            ownerName = biz.ownerName,
            phone = biz.phone,
            address = biz.address,
            currencySymbol = biz.currencySymbol,
            isTaxEnabled = biz.isTaxEnabled,
            taxRatePercent = biz.taxRatePercent,
            invoiceFooter = biz.invoiceFooter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BusinessSettings())

    fun updateSettings(newSettings: BusinessSettings) {
        if (!ensureCanWrite()) return
        viewModelScope.launch {
            val curr = activeBusiness.value
            val updated = curr.copy(
                name = newSettings.shopName,
                ownerName = newSettings.ownerName,
                phone = newSettings.phone,
                address = newSettings.address,
                currencySymbol = newSettings.currencySymbol,
                isTaxEnabled = newSettings.isTaxEnabled,
                taxRatePercent = newSettings.taxRatePercent,
                invoiceFooter = newSettings.invoiceFooter
            )
            repository.updateBusiness(updated, currentEffectiveAuth(curr), currentFirebaseUid())
            repository.saveSettings(newSettings)
            triggerCloudPush()
        }
    }

    // =========================================================================
    // RECYCLE BIN / TRASH (MAIN ADMIN RECOVERY)
    // =========================================================================
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val trashEntries: StateFlow<List<TrashEntry>> = settings
        .flatMapLatest { s -> repository.observeAllTrashItems(s.currencySymbol) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun restoreTrashEntry(entry: TrashEntry) {
        val auth = currentEffectiveAuth()
        val allowed = if (auth.isPrimaryAdmin) {
            currentRoleProfile.value.canRecoverDeleted
        } else {
            auth.canRecoverDeleted
        }
        if (!allowed) {
            emitMessage("⛔ صرف مین ایڈمن یا اجازت یافتہ ڈیوائس ہی ڈیلیٹ شدہ ریکارڈ واپس (Recover) کر سکتی ہے۔")
            return
        }
        viewModelScope.launch {
            when (entry.type) {
                TrashItemType.PARTY -> repository.restoreParty(entry.localId)
                TrashItemType.KHATA_TX -> repository.restoreKhataTransaction(entry.localId)
                TrashItemType.SALE -> repository.restoreSale(entry.localId)
                TrashItemType.PRODUCT -> repository.restoreProduct(entry.localId)
                TrashItemType.EXPENSE -> repository.restoreExpense(entry.localId)
                TrashItemType.BUSINESS -> repository.restoreBusiness(entry.localId)
                TrashItemType.DIARY -> repository.restoreDiaryEntry(entry.localId)
            }
            repository.erpHelper.recordAudit(
                _activeBusinessId.value, "RESTORE_TRASH", entry.type.name, entry.localId,
                "", entry.title, auth, _erpConfig.value.activeStaffRole, currentFirebaseUid()
            )
            emitMessage("✅ '${entry.title}' کامیابی سے واپس (Recover) کر لیا گیا!")
            triggerCloudPush()
        }
    }

    fun purgeTrashEntry(entry: TrashEntry) {
        val auth = currentEffectiveAuth()
        val allowed = if (auth.isPrimaryAdmin) {
            currentRoleProfile.value.canRecoverDeleted
        } else {
            auth.canPermanentDeleteItems
        }
        if (!allowed) {
            emitMessage("⛔ صرف مین ایڈمن یا اجازت یافتہ ڈیوائس ہی مستقل ڈیلیٹ کر سکتی ہے۔")
            return
        }
        viewModelScope.launch {
            val uid = currentFirebaseUid()
            when (entry.type) {
                TrashItemType.PARTY -> repository.purgeParty(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.KHATA_TX -> repository.purgeKhataTransaction(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.SALE -> repository.purgeSale(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.PRODUCT -> repository.purgeProduct(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.EXPENSE -> repository.purgeExpense(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.BUSINESS -> repository.deleteBusiness(entry.localId, auth = auth, userId = uid, emitTombstone = true)
                TrashItemType.DIARY -> repository.purgeDiaryEntry(entry.localId, auth = auth, userId = uid, emitTombstone = true)
            }
            scheduleRollingPublicBackup()
            triggerCloudPush()
            emitMessage("🗑 '${entry.title}' مستقل طور پر حذف ہو گیا۔")
        }
    }

    fun restoreTrashEntries(entries: List<TrashEntry>) {
        if (entries.isEmpty()) return
        val auth = currentEffectiveAuth()
        val allowed = if (auth.isPrimaryAdmin) {
            currentRoleProfile.value.canRecoverDeleted
        } else {
            auth.canRecoverDeleted
        }
        if (!allowed) {
            emitMessage("⛔ صرف مین ایڈمن یا اجازت یافتہ ڈیوائس ہی ڈیلیٹ شدہ ریکارڈ واپس (Recover) کر سکتی ہے۔")
            return
        }
        viewModelScope.launch {
            val restored = repository.restoreTrashEntriesBatch(entries)
            repository.erpHelper.recordAudit(
                _activeBusinessId.value, "RESTORE_TRASH_BATCH", "TRASH", 0L,
                "", "$restored entries restored", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid()
            )
            emitMessage("✅ $restored منتخب ریکارڈز کامیابی سے واپس (Recover) ہو گئے!")
            triggerCloudPush()
        }
    }

    fun purgeTrashEntries(entries: List<TrashEntry>) {
        if (entries.isEmpty()) return
        val auth = currentEffectiveAuth()
        val allowed = if (auth.isPrimaryAdmin) {
            currentRoleProfile.value.canRecoverDeleted
        } else {
            auth.canPermanentDeleteItems
        }
        if (!allowed) {
            emitMessage("⛔ صرف مین ایڈمن یا اجازت یافتہ ڈیوائس ہی مستقل ڈیلیٹ کر سکتی ہے۔")
            return
        }
        viewModelScope.launch {
            val purged = repository.purgeTrashEntriesBatch(
                entries = entries,
                auth = auth,
                userId = currentFirebaseUid()
            )
            scheduleRollingPublicBackup()
            triggerCloudPush()
            emitMessage("🗑 $purged منتخب ریکارڈز مستقل طور پر حذف ہو گئے۔")
        }
    }

    fun emptyRecycleBin() {
        val auth = currentEffectiveAuth()
        val allowed = if (auth.isPrimaryAdmin) {
            currentRoleProfile.value.canRecoverDeleted
        } else {
            auth.canPermanentDeleteItems
        }
        if (!allowed) {
            emitMessage("⛔ صرف مین ایڈمن یا اجازت یافتہ ڈیوائس ہی پورا Recycle Bin خالی کر سکتی ہے۔")
            return
        }
        viewModelScope.launch {
            val purged = repository.emptyRecycleBin(
                auth = auth,
                userId = currentFirebaseUid(),
                actorRole = _erpConfig.value.activeStaffRole
            )
            scheduleRollingPublicBackup()
            triggerCloudPush()
            if (purged > 0) {
                emitMessage("🗑 Recycle Bin مکمل خالی کر دیا گیا ($purged ریکارڈز مستقل حذف ہو گئے)۔")
            } else {
                emitMessage("ℹ️ Recycle Bin پہلے ہی خالی ہے۔")
            }
        }
    }

    // Products / Stock (reactive to activeBusinessId)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val products: StateFlow<List<ProductItem>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getProductsByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _stockSearchQuery = MutableStateFlow("")
    val stockSearchQuery = _stockSearchQuery.asStateFlow()

    private val _stockCategoryFilter = MutableStateFlow("All")
    val stockCategoryFilter = _stockCategoryFilter.asStateFlow()

    private val _stockListFilter = MutableStateFlow("All")
    val stockListFilter: StateFlow<String> = _stockListFilter.asStateFlow()

    val availableStockLists: StateFlow<List<String>> = products.map { list ->
        val names = list.map { it.stockListName.ifBlank { "Main Stock" } }.distinct().sorted()
        if (names.isEmpty()) listOf("Main Stock") else names
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), listOf("Main Stock"))

    private val _stockOnlyLowStock = MutableStateFlow(false)
    val stockOnlyLowStock = _stockOnlyLowStock.asStateFlow()

    fun setStockSearch(query: String) { _stockSearchQuery.value = query }
    fun setStockCategory(category: String) { _stockCategoryFilter.value = category }
    fun setStockListFilter(listName: String) { _stockListFilter.value = listName }
    fun toggleStockLowStockOnly() { _stockOnlyLowStock.value = !_stockOnlyLowStock.value }
    fun setStockLowStockOnly(enabled: Boolean) { _stockOnlyLowStock.value = enabled }

    fun addProduct(item: ProductItem) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "add products")) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val preparedBarcode = if (item.barcode.isBlank() && item.salePrice > 0.0) {
                BarcodePriceHelper.generatePriceEncodedBarcode(item.salePrice, item.name)
            } else {
                item.barcode.trim()
            }
            val normalizedItem = item.copy(
                businessId = bizId,
                barcode = preparedBarcode,
                stockListName = item.stockListName.trim().ifBlank { "Main Stock" }
            )
            val dupError = repository.erpHelper.validateProductSkuAndBarcode(bizId, normalizedItem.skuCode, normalizedItem.barcode, 0L)
            if (dupError != null) {
                emitMessage("⚠️ $dupError")
                return@launch
            }
            val uid = currentFirebaseUid()
            val auth = currentEffectiveAuth()
            val newId = repository.insertProduct(normalizedItem, auth, uid)
            if (normalizedItem.stockQuantity > 0) {
                val bizSyncId = repository.getBusinessById(bizId)?.syncId ?: activeBusiness.value.syncId
                database.vyaparDao().insertStockMovement(
                    StockMovement(
                        businessId = bizId,
                        businessSyncId = bizSyncId,
                        productId = newId,
                        productName = normalizedItem.name,
                        movementType = StockMovement.TYPE_OPENING,
                        previousQty = 0,
                        addedQty = normalizedItem.stockQuantity,
                        deductedQty = 0,
                        newQty = normalizedItem.stockQuantity,
                        unitCost = normalizedItem.purchasePrice,
                        referenceType = "OPENING",
                        referenceId = newId,
                        note = "Initial stock on product creation",
                        createdByDeviceId = auth.deviceId,
                        createdByDeviceName = auth.deviceName,
                        createdByRole = _erpConfig.value.activeStaffRole,
                        createdByUserId = uid
                    )
                )
            }
            repository.erpHelper.recordAudit(bizId, "ADD_PRODUCT", "PRODUCT", newId, "", "${normalizedItem.name} (${normalizedItem.stockQuantity} ${normalizedItem.unit})", auth, _erpConfig.value.activeStaffRole, uid)
            emitMessage("✅ Product '${normalizedItem.name}' saved.")
            triggerCloudPush()
        }
    }

    fun updateProduct(item: ProductItem) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "update products")) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val preparedBarcode = if (item.barcode.isBlank() && item.salePrice > 0.0) {
                BarcodePriceHelper.generatePriceEncodedBarcode(item.salePrice, item.name)
            } else {
                item.barcode.trim()
            }
            val normalizedItem = item.copy(
                businessId = bizId,
                barcode = preparedBarcode,
                stockListName = item.stockListName.trim().ifBlank { "Main Stock" }
            )
            val dupError = repository.erpHelper.validateProductSkuAndBarcode(bizId, normalizedItem.skuCode, normalizedItem.barcode, normalizedItem.id)
            if (dupError != null) {
                emitMessage("⚠️ $dupError")
                return@launch
            }
            val uid = currentFirebaseUid()
            val auth = currentEffectiveAuth()
            repository.updateProduct(normalizedItem, auth, uid)
            repository.erpHelper.recordAudit(bizId, "UPDATE_PRODUCT", "PRODUCT", normalizedItem.id, "", normalizedItem.name, auth, _erpConfig.value.activeStaffRole, uid)
            emitMessage("✅ Product '${normalizedItem.name}' updated.")
            triggerCloudPush()
        }
    }

    fun toggleProductArchive(item: ProductItem) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "archive products")) return
        viewModelScope.launch {
            val updated = item.copy(isArchived = !item.isArchived)
            repository.updateProduct(updated, currentEffectiveAuth(), currentFirebaseUid())
            emitMessage(if (updated.isArchived) "📦 '${item.name}' archived" else "✅ '${item.name}' unarchived")
            triggerCloudPush()
        }
    }

    fun deleteProduct(item: ProductItem) {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "delete products")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            repository.softDeleteProduct(item, auth, _erpConfig.value.activeStaffRole)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_PRODUCT", "PRODUCT", item.id, item.name, "Moved to Recycle Bin", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 پروڈکٹ کو Recycle Bin میں منتقل کر دیا گیا")
            triggerCloudPush()
        }
    }

    fun adjustProductStock(productId: Long, diff: Int, movementType: String = if (diff >= 0) StockMovement.TYPE_ADJUSTMENT_IN else StockMovement.TYPE_ADJUSTMENT_OUT, note: String = "Manual Stock Adjustment") {
        if (!ensurePermission(currentRoleProfile.value.canEditStock, "adjust stock")) return
        viewModelScope.launch {
            try {
                repository.erpHelper.adjustStockWithMovement(
                    productId = productId,
                    deltaQty = diff,
                    movementType = movementType,
                    note = note,
                    allowNegativeStock = _erpConfig.value.allowNegativeStock,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Stock adjustment failed"}")
            }
        }
    }

    fun transferStockToBusiness(sourceProductId: Long, targetBusinessId: Long, qty: Int, note: String) {
        if (!ensurePermission(currentRoleProfile.value.canTransferBusinessStock, "transfer stock across businesses")) return
        viewModelScope.launch {
            try {
                repository.erpHelper.transferStockBetweenBusinesses(
                    sourceProductId = sourceProductId,
                    targetBusinessId = targetBusinessId,
                    qty = qty,
                    note = note,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                emitMessage("✅ $qty units transferred cleanly to selected business.")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Transfer failed"}")
            }
        }
    }

    // Active POS Cart
    private val _cartItems = MutableStateFlow<List<CartItem>>(emptyList())
    val cartItems: StateFlow<List<CartItem>> = _cartItems.asStateFlow()

    private val _selectedCustomerForSale = MutableStateFlow<CustomerParty?>(null)
    val selectedCustomerForSale: StateFlow<CustomerParty?> = _selectedCustomerForSale.asStateFlow()

    private val _posCustomerName = MutableStateFlow("")
    val posCustomerName: StateFlow<String> = _posCustomerName.asStateFlow()

    private val _posCustomerPhone = MutableStateFlow("")
    val posCustomerPhone: StateFlow<String> = _posCustomerPhone.asStateFlow()

    fun setPosCustomerName(name: String) { _posCustomerName.value = name }
    fun setPosCustomerPhone(phone: String) { _posCustomerPhone.value = phone }

    private val _posPaymentMethod = MutableStateFlow(SaleInvoice.STATUS_PAID_CASH)
    val posPaymentMethod: StateFlow<String> = _posPaymentMethod.asStateFlow()

    private val _posDiscountAmount = MutableStateFlow(0.0)
    val posDiscountAmount: StateFlow<Double> = _posDiscountAmount.asStateFlow()

    private val _posSaleNote = MutableStateFlow("")
    val posSaleNote: StateFlow<String> = _posSaleNote.asStateFlow()

    private val _posSaleTimestamp = MutableStateFlow<Long?>(null)
    val posSaleTimestamp: StateFlow<Long?> = _posSaleTimestamp.asStateFlow()

    fun setPosSaleTimestamp(ts: Long?) { _posSaleTimestamp.value = ts }

    fun addToCart(product: ProductItem) {
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == product.id }
        if (index >= 0) {
            val existing = current[index]
            current[index] = existing.copy(quantity = existing.quantity + 1)
        } else {
            current.add(CartItem(product = product, quantity = 1, unitPrice = product.salePrice))
        }
        _cartItems.value = current
    }

    /**
     * Adds an unlisted/custom item to the POS bill.
     * Uses a negative temporary id; on checkout completeSaleWithErp automatically registers
     * this item in the Stock List (items table).
     */
    fun addCustomItemToCart(name: String, quantity: Int, unitPrice: Double) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || quantity <= 0 || unitPrice <= 0.0) return
        val existingInCatalog = products.value.firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
        if (existingInCatalog != null) {
            val current = _cartItems.value.toMutableList()
            val idx = current.indexOfFirst { it.product.id == existingInCatalog.id }
            if (idx >= 0) {
                current[idx] = current[idx].copy(quantity = current[idx].quantity + quantity, unitPrice = MoneyMath.round2(unitPrice))
            } else {
                current.add(CartItem(product = existingInCatalog, quantity = quantity, unitPrice = MoneyMath.round2(unitPrice)))
            }
            _cartItems.value = current
            return
        }
        val current = _cartItems.value.toMutableList()
        val existingTempIdx = current.indexOfFirst { it.product.id < 0L && it.product.name.equals(cleanName, ignoreCase = true) }
        if (existingTempIdx >= 0) {
            val ex = current[existingTempIdx]
            current[existingTempIdx] = ex.copy(quantity = ex.quantity + quantity, unitPrice = MoneyMath.round2(unitPrice))
        } else {
            val tempId = -((System.currentTimeMillis() % 900_000L) + current.size + 1L)
            val virtualProduct = ProductItem(
                id = tempId,
                businessId = _activeBusinessId.value,
                name = cleanName,
                category = "Auto-Added",
                purchasePrice = 0.0,
                salePrice = MoneyMath.round2(unitPrice),
                stockQuantity = 0,
                unit = "pcs"
            )
            current.add(CartItem(product = virtualProduct, quantity = quantity, unitPrice = MoneyMath.round2(unitPrice)))
        }
        _cartItems.value = current
    }

    sealed class BarcodeScanResult {
        data class Success(val product: ProductItem, val countInCart: Int) : BarcodeScanResult()
        data class NotFound(val barcode: String) : BarcodeScanResult()
    }

    fun scanBarcode(rawCode: String): BarcodeScanResult {
        val clean = rawCode.trim()
        if (clean.isEmpty()) return BarcodeScanResult.NotFound(rawCode)
        val product = products.value.firstOrNull {
            it.barcode.trim().equals(clean, ignoreCase = true) ||
                it.name.trim().equals(clean, ignoreCase = true)
        }
        return if (product != null) {
            addToCart(product)
            val count = _cartItems.value.firstOrNull { it.product.id == product.id }?.quantity ?: 1
            BarcodeScanResult.Success(product, count)
        } else {
            BarcodeScanResult.NotFound(clean)
        }
    }

    fun updateCartItemQuantity(productId: Long, newQuantity: Int) {
        val current = _cartItems.value.toMutableList()
        val index = current.indexOfFirst { it.product.id == productId }
        if (index >= 0) {
            if (newQuantity <= 0) {
                current.removeAt(index)
            } else {
                current[index] = current[index].copy(quantity = newQuantity)
            }
            _cartItems.value = current
        }
    }

    fun removeFromCart(productId: Long) {
        _cartItems.value = _cartItems.value.filterNot { it.product.id == productId }
    }

    fun clearCart() {
        _cartItems.value = emptyList()
        _posDiscountAmount.value = 0.0
        _posSaleNote.value = ""
        _selectedCustomerForSale.value = null
        _posCustomerName.value = ""
        _posCustomerPhone.value = ""
        _posPaymentMethod.value = SaleInvoice.STATUS_PAID_CASH
        _posSaleTimestamp.value = null
    }

    fun setSelectedCustomerForSale(customer: CustomerParty?) {
        _selectedCustomerForSale.value = customer
        if (customer != null) {
            _posCustomerName.value = customer.name
            _posCustomerPhone.value = customer.phone
            if (_posPaymentMethod.value == SaleInvoice.STATUS_PAID_CASH) {
                _posPaymentMethod.value = SaleInvoice.STATUS_UDHARI_CREDIT
            }
        }
    }

    fun setPosPaymentMethod(method: String) { _posPaymentMethod.value = method }
    fun setPosDiscount(discount: Double) { _posDiscountAmount.value = discount.coerceAtLeast(0.0) }
    fun setPosSaleNote(note: String) { _posSaleNote.value = note }

    // Last completed invoice for receipt dialog
    private val _completedInvoiceReceipt = MutableStateFlow<Pair<SaleInvoice, List<SaleInvoiceItem>>?>(null)
    val completedInvoiceReceipt: StateFlow<Pair<SaleInvoice, List<SaleInvoiceItem>>?> = _completedInvoiceReceipt.asStateFlow()

    fun dismissReceiptDialog() { _completedInvoiceReceipt.value = null }

    fun checkoutSale(
        customPaidAmount: Double? = null,
        idempotencyKey: String = "pos_" + UUID.randomUUID().toString().replace("-", "").take(14)
    ) {
        if (!ensurePermission(currentRoleProfile.value.canSell, "create sales")) return
        val items = _cartItems.value
        if (items.isEmpty()) return

        val currentSettings = settings.value
        val subtotal = MoneyMath.round2(items.sumOf { it.total })
        val discount = MoneyMath.round2(_posDiscountAmount.value)
        val taxableSubtotal = MoneyMath.subtract(subtotal, discount).coerceAtLeast(0.0)
        val taxAmount = if (currentSettings.isTaxEnabled) MoneyMath.computeTax(taxableSubtotal, currentSettings.taxRatePercent) else 0.0
        val grandTotal = MoneyMath.add(taxableSubtotal, taxAmount)

        val paymentMethod = _posPaymentMethod.value
        val isCredit = paymentMethod == SaleInvoice.STATUS_UDHARI_CREDIT
        val isPartial = paymentMethod == SaleInvoice.STATUS_PARTIAL
        val paidAmount = when {
            isCredit -> 0.0
            isPartial -> MoneyMath.round2((customPaidAmount ?: 0.0).coerceIn(0.0, grandTotal))
            else -> grandTotal
        }
        val dueAmount = MoneyMath.subtract(grandTotal, paidAmount).coerceAtLeast(0.0)

        val saleTimestamp = _posSaleTimestamp.value ?: System.currentTimeMillis()
        val dateFormat = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault())
        val invoiceNo = "INV-${dateFormat.format(Date(saleTimestamp))}"

        val customer = _selectedCustomerForSale.value
        val typedName = _posCustomerName.value.trim()
        val typedPhone = _posCustomerPhone.value.trim()
        val finalCustomerName = when {
            typedName.isNotEmpty() -> typedName
            customer != null -> customer.name
            else -> "Walk-in Customer"
        }

        val auth = currentEffectiveAuth()
        val bizId = _activeBusinessId.value
        val roleName = _erpConfig.value.activeStaffRole
        val allowNeg = _erpConfig.value.allowNegativeStock
        val costing = _erpConfig.value.costingMethod

        viewModelScope.launch {
            try {
                var effectiveCustomerId = customer?.id
                if (dueAmount > 0.0 && effectiveCustomerId == null && typedName.isNotEmpty()) {
                    val newParty = CustomerParty(
                        businessId = bizId,
                        name = typedName,
                        phone = typedPhone,
                        partyType = CustomerParty.PARTY_TYPE_CUSTOMER,
                        currentBalance = 0.0
                    )
                    effectiveCustomerId = repository.insertParty(newParty, auth, currentFirebaseUid())
                }

                val sale = SaleInvoice(
                    businessId = bizId,
                    invoiceNumber = invoiceNo,
                    customerId = effectiveCustomerId,
                    customerName = finalCustomerName,
                    subtotal = subtotal,
                    discountAmount = discount,
                    taxAmount = taxAmount,
                    grandTotal = grandTotal,
                    paymentStatus = paymentMethod,
                    paidAmount = paidAmount,
                    dueAmount = dueAmount,
                    timestamp = saleTimestamp,
                    note = _posSaleNote.value,
                    idempotencyKey = idempotencyKey,
                    cogsMethod = costing
                )

                val invoiceItems = items.map {
                    SaleInvoiceItem(
                        saleId = 0,
                        productId = if (it.product.id > 0L) it.product.id else null,
                        productName = it.product.name,
                        quantity = it.quantity,
                        purchasePrice = it.product.purchasePrice,
                        salePrice = it.unitPrice,
                        totalPrice = it.total
                    )
                }

                val uid = currentFirebaseUid()
                val saleId = repository.erpHelper.completeSaleWithErp(
                    sale = sale,
                    items = invoiceItems,
                    allowNegativeStock = allowNeg,
                    costingMethod = costing,
                    auth = auth,
                    actorRole = roleName,
                    userId = uid
                )
                val completeSaleObj = sale.copy(
                    id = saleId,
                    createdByDeviceId = auth.deviceId,
                    createdByDeviceName = auth.deviceName,
                    createdByRole = roleName,
                    createdByUserId = uid
                )
                val completeItemsList = database.vyaparDao().getSaleItemsSync(saleId).ifEmpty {
                    invoiceItems.map { it.copy(saleId = saleId) }
                }

                _completedInvoiceReceipt.value = Pair(completeSaleObj, completeItemsList)
                clearCart()
                checkErpNotifications()
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Unable to complete sale"}")
            }
        }
    }

    // Per-Business Reactive Sales, Parties, Expenses & ERP Flows
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val allSales: StateFlow<List<SaleInvoice>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getSalesByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSaleItems: StateFlow<List<SaleInvoiceItem>> = repository.allSaleItems
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun processSaleReturn(
        saleId: Long,
        refundMode: String = "Cash",
        reason: String = "Customer Return"
    ) {
        if (!ensurePermission(currentRoleProfile.value.canSell, "process sale returns")) return
        viewModelScope.launch {
            try {
                repository.erpHelper.processSaleReturnErp(
                    saleId = saleId,
                    refundMode = refundMode,
                    reason = reason,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                emitMessage("↩️ بل واپسی محفوظ ہو گئی، اسٹاک بحال اور اصل بل محفوظ ہے")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Sale return failed"}")
            }
        }
    }

    fun deleteSaleInvoice(sale: SaleInvoice) {
        if (!ensurePermission(currentRoleProfile.value.canSell, "delete bills")) return
        viewModelScope.launch {
            try {
                val auth = currentEffectiveAuth()
                repository.softDeleteSale(sale.id, auth, _erpConfig.value.activeStaffRole)
                repository.erpHelper.recordAudit(
                    _activeBusinessId.value,
                    "DELETE_SALE",
                    "SALE",
                    sale.id,
                    "${sale.invoiceNumber}: ${sale.grandTotal}",
                    "Moved to Recycle Bin",
                    auth,
                    _erpConfig.value.activeStaffRole,
                    currentFirebaseUid()
                )
                emitMessage("🗑 بل #${sale.invoiceNumber} کو Recycle Bin میں منتقل کر دیا گیا")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Failed to delete bill"}")
            }
        }
    }

    // Customers & Suppliers Khata (Per Active Business)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val allParties: StateFlow<List<CustomerParty>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getPartiesByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val allKhataTransactions: StateFlow<List<KhataTransaction>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getTransactionsByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _khataSelectedPartyTypeIndex = MutableStateFlow(0)
    val khataSelectedPartyTypeIndex: StateFlow<Int> = _khataSelectedPartyTypeIndex.asStateFlow()

    fun setKhataPartyTypeIndex(index: Int) {
        _khataSelectedPartyTypeIndex.value = if (index == 1) 1 else 0
    }

    private val _selectedPartyIdForDetail = MutableStateFlow<Long?>(null)

    val selectedPartyForDetail: StateFlow<CustomerParty?> = combine(_selectedPartyIdForDetail, allParties) { id, list ->
        if (id == null) null else list.firstOrNull { it.id == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val partyTransactions: StateFlow<List<KhataTransaction>> = _selectedPartyIdForDetail
        .flatMapLatest { id ->
            if (id == null) flowOf(emptyList()) else repository.getTransactionsForParty(id)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun selectPartyForDetail(party: CustomerParty?) {
        _selectedPartyIdForDetail.value = party?.id
    }

    fun addParty(party: CustomerParty) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "add customers/suppliers")) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val uid = currentFirebaseUid()
            val auth = currentEffectiveAuth()
            val id = repository.insertParty(party.copy(businessId = bizId), auth, uid)
            repository.erpHelper.recordAudit(bizId, "ADD_PARTY", "PARTY", id, "", "${party.name} (${party.partyType})", auth, _erpConfig.value.activeStaffRole, uid)
            triggerCloudPush()
        }
    }

    fun updateParty(party: CustomerParty) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "update customers/suppliers")) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            repository.updateParty(party.copy(businessId = bizId), currentEffectiveAuth(), currentFirebaseUid())
            triggerCloudPush()
        }
    }

    fun deleteParty(party: CustomerParty) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "delete customers/suppliers")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            repository.softDeleteParty(party, auth, _erpConfig.value.activeStaffRole)
            if (_selectedPartyIdForDetail.value == party.id) {
                _selectedPartyIdForDetail.value = null
            }
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_PARTY", "PARTY", party.id, party.name, "Moved to Recycle Bin", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 '${party.name}' کو Recycle Bin میں منتقل کر دیا گیا")
            triggerCloudPush()
        }
    }

    fun deleteKhataTransaction(tx: KhataTransaction) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "delete khata entries")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            repository.softDeleteKhataTransaction(tx.id, auth, _erpConfig.value.activeStaffRole)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_KHATA_TX", "KHATA", tx.id, "${tx.partyName}: ${tx.amount}", "Deleted", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 انٹری Recycle Bin میں منتقل ہو گئی (مین ایڈمن واپس لا سکتا ہے)")
            triggerCloudPush()
        }
    }

    fun deletePartiesBatch(parties: List<CustomerParty>) {
        if (parties.isEmpty()) return
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "delete parties")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            val count = repository.softDeletePartiesBatch(parties, auth, _erpConfig.value.activeStaffRole)
            val deletedIds = parties.map { it.id }.toSet()
            if (_selectedPartyIdForDetail.value in deletedIds) {
                _selectedPartyIdForDetail.value = null
            }
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_PARTY_BATCH", "PARTY", 0L, "", "$count parties moved to Recycle Bin", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 $count منتخب کسٹمرز/سپلائرز Recycle Bin میں منتقل کر دیے گئے")
            triggerCloudPush()
        }
    }

    fun deleteKhataTransactionsBatch(txs: List<KhataTransaction>) {
        if (txs.isEmpty()) return
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "delete khata entries")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            val count = repository.softDeleteKhataTransactionsBatch(txs.map { it.id }, auth, _erpConfig.value.activeStaffRole)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_KHATA_BATCH", "KHATA", 0L, "", "$count entries moved to Recycle Bin", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 $count کھاتہ انٹریاں Recycle Bin میں منتقل کر دی گئیں")
            triggerCloudPush()
        }
    }

    fun recordKhataEntry(
        partyId: Long,
        isCreditGiven: Boolean,
        amount: Double,
        note: String,
        timestamp: Long = System.currentTimeMillis(),
        collectedBy: String = "",
        attachmentUri: String = "",
        voiceNoteUri: String = ""
    ) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "record khata entries")) return
        viewModelScope.launch {
            val type = if (isCreditGiven) KhataTransaction.TYPE_GAVE_CREDIT else KhataTransaction.TYPE_RECEIVED_PAYMENT
            val auth = currentEffectiveAuth()
            val effectiveCollector = collectedBy.ifBlank {
                if (auth.isPrimaryAdmin) "${auth.ownerName.ifBlank { "Admin" }} (Main)" else auth.deviceName
            }
            val uid = currentFirebaseUid()
            repository.recordPartyTransaction(
                partyId = partyId,
                transactionType = type,
                amount = MoneyMath.round2(amount),
                note = note,
                timestamp = timestamp,
                attachmentUri = attachmentUri,
                voiceNoteUri = voiceNoteUri,
                auth = auth,
                collectedBy = effectiveCollector,
                userId = uid
            )
            val updated = repository.getPartyById(partyId)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "KHATA_$type", "KHATA", partyId, "", "${updated?.name ?: ""}: Rs $amount ($note)", auth, _erpConfig.value.activeStaffRole, uid)
            triggerCloudPush()
        }
    }

    fun updateKhataTransaction(
        tx: KhataTransaction,
        isCreditGiven: Boolean,
        amount: Double,
        note: String,
        timestamp: Long,
        attachmentUri: String? = null,
        voiceNoteUri: String? = null
    ) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "edit khata entries")) return
        viewModelScope.launch {
            val ok = repository.updateKhataTransaction(
                txId = tx.id,
                isCreditGiven = isCreditGiven,
                amount = MoneyMath.round2(amount),
                note = note,
                timestamp = timestamp,
                attachmentUri = attachmentUri,
                voiceNoteUri = voiceNoteUri,
                auth = currentEffectiveAuth(),
                actorRole = _erpConfig.value.activeStaffRole,
                userId = currentFirebaseUid()
            )
            if (ok) {
                emitMessage("✅ کھاتہ انٹری اپڈیٹ ہو گئی")
                triggerCloudPush()
            }
        }
    }

    fun importPartyLedgerFromPdfUri(uri: Uri) {
        if (!_erpConfig.value.aiPdfPhotoEntryEnabled) {
            _pdfImportState.value = PdfImportUiState.Error("PDF & Photo Data Entry is currently disabled in Settings.")
            return
        }
        viewModelScope.launch {
            _pdfImportState.value = PdfImportUiState.Reading("PDF کے صفحات پڑھے جا رہے ہیں...")
            val bmpRes = withContext(Dispatchers.IO) {
                PdfLedgerImportHelper.renderPdfPagesToBitmaps(getApplication(), uri)
            }
            val bitmaps = bmpRes.getOrElse { err ->
                _pdfImportState.value = PdfImportUiState.Error(err.localizedMessage ?: "PDF read error.")
                return@launch
            }
            try {
                _pdfImportState.value = PdfImportUiState.Reading("Gemini AI تاریخ و وقت کے ساتھ کھاتہ انٹریاں نکال رہا ہے...")
                val aiRes = aiService.extractPartyAndLedgerFromPdf(bitmaps, settings.value.currencySymbol)
                aiRes.onSuccess { ledger ->
                    _pdfImportState.value = PdfImportUiState.PreviewReady(ledger)
                }.onFailure { err ->
                    _pdfImportState.value = PdfImportUiState.Error(err.localizedMessage ?: "PDF extraction failed.")
                }
            } finally {
                PdfLedgerImportHelper.recycleBitmaps(bitmaps)
            }
        }
    }

    fun updatePdfImportPreview(updated: AiImportedPartyLedger) {
        _pdfImportState.value = PdfImportUiState.PreviewReady(updated)
    }

    fun clearPdfImportState() {
        _pdfImportState.value = PdfImportUiState.Idle
    }

    fun confirmSavePdfImportedParty(draft: AiImportedPartyLedger) {
        if (!ensurePermission(currentRoleProfile.value.canAdjustKhata, "import PDF party ledger")) return
        val cleanName = draft.partyName.trim()
        if (cleanName.isBlank()) {
            emitMessage("⚠️ پارٹی کا نام درج کریں")
            return
        }
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val auth = currentEffectiveAuth()
            val uid = currentFirebaseUid()
            val normType = if (draft.partyType.uppercase().contains("SUPP")) {
                CustomerParty.PARTY_TYPE_SUPPLIER
            } else {
                CustomerParty.PARTY_TYPE_CUSTOMER
            }
            val existing = allParties.value.firstOrNull {
                it.partyType == normType && it.name.trim().equals(cleanName, ignoreCase = true)
            }
            val targetPartyId = existing?.id ?: repository.insertParty(
                CustomerParty(
                    businessId = bizId,
                    name = cleanName,
                    phone = draft.phoneNumber.trim(),
                    address = draft.address.trim(),
                    partyType = normType,
                    currentBalance = if (draft.openingBalance > 0.0) MoneyMath.round2(draft.openingBalance) else 0.0,
                    creditLimit = 0.0
                ),
                auth,
                uid
            )
            var savedCount = 0
            val effectiveCollector = if (auth.isPrimaryAdmin) "${auth.ownerName.ifBlank { "Admin" }} (Main)" else auth.deviceName
            draft.entries.forEach { row ->
                if (row.amount > 0.0) {
                    val txType = if (row.type.uppercase() == "RECEIVED") {
                        KhataTransaction.TYPE_RECEIVED_PAYMENT
                    } else {
                        KhataTransaction.TYPE_GAVE_CREDIT
                    }
                    val noteFull = listOf(row.billNumber.takeIf { it.isNotBlank() }?.let { "Bill #$it" }.orEmpty(), row.note)
                        .filter { it.isNotBlank() }
                        .joinToString(" • ")
                    repository.recordPartyTransaction(
                        partyId = targetPartyId,
                        transactionType = txType,
                        amount = MoneyMath.round2(row.amount),
                        note = noteFull.ifBlank { "PDF Imported Entry" },
                        timestamp = row.timestampMillis,
                        auth = auth,
                        collectedBy = effectiveCollector,
                        userId = uid
                    )
                    savedCount++
                }
            }
            repository.erpHelper.recordAudit(
                bizId, "IMPORT_PDF_LEDGER", "PARTY", targetPartyId, "",
                "$cleanName ($savedCount entries imported)", auth, _erpConfig.value.activeStaffRole, uid
            )
            _pdfImportState.value = PdfImportUiState.Idle
            scheduleRollingPublicBackup()
            triggerCloudPush()
            emitMessage("✅ '$cleanName' اور $savedCount تاریخی کھاتہ انٹریاں محفوظ ہو گئیں!")
        }
    }

    fun createKhataCreditBill(
        party: CustomerParty,
        itemName: String,
        product: ProductItem? = null,
        quantity: Int = 1,
        unitRate: Double,
        paidNow: Double = 0.0,
        note: String = "",
        timestamp: Long = System.currentTimeMillis(),
        attachmentUri: String = ""
    ) {
        if (!ensurePermission(currentRoleProfile.value.canSell && currentRoleProfile.value.canAdjustKhata, "create credit bills")) return
        viewModelScope.launch {
            try {
                val bizId = _activeBusinessId.value
                val auth = currentEffectiveAuth()
                val roleName = _erpConfig.value.activeStaffRole
                val uid = currentFirebaseUid()
                val safeQty = quantity.coerceAtLeast(1)
                val safeRate = MoneyMath.round2(unitRate.coerceAtLeast(0.0))
                val total = MoneyMath.round2(safeRate * safeQty)
                if (total <= 0.0) {
                    emitMessage("⚠️ رقم 0 سے زیادہ درج کریں")
                    return@launch
                }
                val safePaid = MoneyMath.round2(paidNow.coerceIn(0.0, total))
                val due = MoneyMath.subtract(total, safePaid).coerceAtLeast(0.0)
                val status = when {
                    due <= 0.0 -> SaleInvoice.STATUS_PAID_CASH
                    safePaid > 0.0 -> SaleInvoice.STATUS_PARTIAL
                    else -> SaleInvoice.STATUS_UDHARI_CREDIT
                }
                val invNumber = "INV-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(timestamp))}-${(1000..9999).random()}"
                val cleanItemName = product?.name ?: itemName.trim().ifBlank { note.trim().ifBlank { "Khata Purchase (سامان)" } }
                val buyCost = product?.purchasePrice ?: 0.0

                val sale = SaleInvoice(
                    businessId = bizId,
                    invoiceNumber = invNumber,
                    customerId = party.id,
                    customerName = party.name,
                    subtotal = total,
                    discountAmount = 0.0,
                    taxAmount = 0.0,
                    grandTotal = total,
                    paymentStatus = status,
                    paidAmount = safePaid,
                    dueAmount = due,
                    timestamp = timestamp,
                    note = note.trim(),
                    idempotencyKey = "khata_bill_${party.id}_${System.currentTimeMillis()}",
                    cogsMethod = _erpConfig.value.costingMethod,
                    attachmentUri = attachmentUri
                )
                val items = listOf(
                    SaleInvoiceItem(
                        saleId = 0L,
                        productId = product?.id,
                        productName = cleanItemName,
                        quantity = safeQty,
                        purchasePrice = buyCost,
                        salePrice = safeRate,
                        totalPrice = total
                    )
                )
                repository.erpHelper.completeSaleWithErp(
                    sale = sale,
                    items = items,
                    allowNegativeStock = true,
                    costingMethod = _erpConfig.value.costingMethod,
                    auth = auth,
                    actorRole = roleName,
                    userId = uid
                )
                emitMessage("🧾 بل $invNumber محفوظ ہو گیا اور کھاتہ اپڈیٹ ہو گیا")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Bill could not be created"}")
            }
        }
    }

    fun createKhataCreditBillMulti(
        party: CustomerParty,
        lines: List<KhataCreditBillLineInput>,
        paidNow: Double = 0.0,
        note: String = "",
        timestamp: Long = System.currentTimeMillis(),
        attachmentUri: String = ""
    ) {
        if (!ensurePermission(currentRoleProfile.value.canSell && currentRoleProfile.value.canAdjustKhata, "create credit bills")) return
        val validLines = lines.mapNotNull { line ->
            val safeQty = line.quantity.coerceAtLeast(1)
            val rate = MoneyMath.round2(
                if (line.unitRate > 0.0) line.unitRate else (line.product?.salePrice ?: 0.0)
            )
            val name = line.product?.name ?: line.itemName.trim()
            if (name.isBlank() || rate <= 0.0) null
            else line.copy(itemName = name, quantity = safeQty, unitRate = rate)
        }
        if (validLines.isEmpty()) {
            emitMessage("⚠️ کم از کم 1 درست آئٹم اور قیمت درج کریں")
            return
        }
        viewModelScope.launch {
            try {
                val bizId = _activeBusinessId.value
                val auth = currentEffectiveAuth()
                val roleName = _erpConfig.value.activeStaffRole
                val uid = currentFirebaseUid()
                val total = MoneyMath.round2(validLines.sumOf { MoneyMath.lineTotal(it.quantity, it.unitRate) })
                val safePaid = MoneyMath.round2(paidNow.coerceIn(0.0, total))
                val due = MoneyMath.subtract(total, safePaid).coerceAtLeast(0.0)
                val status = when {
                    due <= 0.0 -> SaleInvoice.STATUS_PAID_CASH
                    safePaid > 0.0 -> SaleInvoice.STATUS_PARTIAL
                    else -> SaleInvoice.STATUS_UDHARI_CREDIT
                }
                val invNumber = "INV-${SimpleDateFormat("yyyyMMdd", Locale.getDefault()).format(Date(timestamp))}-${(1000..9999).random()}"
                val summaryItems = validLines.joinToString(", ") { "${it.itemName} ×${it.quantity}" }
                val finalNote = listOf(note.trim(), summaryItems).filter { it.isNotBlank() }.joinToString(" • ")

                val sale = SaleInvoice(
                    businessId = bizId,
                    invoiceNumber = invNumber,
                    customerId = party.id,
                    customerName = party.name,
                    subtotal = total,
                    discountAmount = 0.0,
                    taxAmount = 0.0,
                    grandTotal = total,
                    paymentStatus = status,
                    paidAmount = safePaid,
                    dueAmount = due,
                    timestamp = timestamp,
                    note = finalNote,
                    idempotencyKey = "khata_bill_${party.id}_${System.currentTimeMillis()}",
                    cogsMethod = _erpConfig.value.costingMethod,
                    attachmentUri = attachmentUri
                )
                val items = validLines.map { line ->
                    val lineTotal = MoneyMath.lineTotal(line.quantity, line.unitRate)
                    SaleInvoiceItem(
                        saleId = 0L,
                        productId = line.product?.id,
                        productName = line.product?.name ?: line.itemName,
                        quantity = line.quantity,
                        purchasePrice = line.product?.purchasePrice ?: 0.0,
                        salePrice = line.unitRate,
                        totalPrice = lineTotal
                    )
                }
                repository.erpHelper.completeSaleWithErp(
                    sale = sale,
                    items = items,
                    allowNegativeStock = true,
                    costingMethod = _erpConfig.value.costingMethod,
                    auth = auth,
                    actorRole = roleName,
                    userId = uid
                )
                emitMessage("🧾 بل $invNumber (${validLines.size} آئٹمز) محفوظ ہو گیا اور کھاتہ اپڈیٹ ہو گیا")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Bill could not be created"}")
            }
        }
    }

    // =========================================================================
    // BUSINESS DIARY & REMINDERS
    // =========================================================================
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val diaryEntries: StateFlow<List<DiaryEntry>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getDiaryEntriesByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _focusedDiaryEntryId = MutableStateFlow<Long?>(null)
    val focusedDiaryEntryId: StateFlow<Long?> = _focusedDiaryEntryId.asStateFlow()

    fun clearFocusedDiaryEntry() {
        _focusedDiaryEntryId.value = null
    }

    fun addDiaryEntry(
        title: String,
        content: String,
        category: String,
        amount: Double,
        party: CustomerParty?,
        entryTimestamp: Long,
        isReminderEnabled: Boolean,
        reminderTimestamp: Long?,
        priority: String = DiaryEntry.PRIORITY_NORMAL,
        attachmentUri: String = ""
    ) {
        if (!ensureCanWrite()) return
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val auth = currentEffectiveAuth()
            val uid = currentFirebaseUid()
            val entry = DiaryEntry(
                businessId = bizId,
                title = cleanTitle,
                content = content.trim(),
                category = category,
                partyId = party?.id,
                partyName = party?.name ?: "",
                amount = MoneyMath.round2(amount.coerceAtLeast(0.0)),
                entryTimestamp = entryTimestamp,
                reminderTimestamp = if (isReminderEnabled) reminderTimestamp else null,
                isReminderEnabled = isReminderEnabled && reminderTimestamp != null,
                isCompleted = false,
                priority = priority,
                attachmentUri = attachmentUri
            )
            val newId = repository.insertDiaryEntry(entry, auth, uid)
            if (entry.isReminderEnabled && entry.reminderTimestamp != null) {
                DiaryReminderScheduler.scheduleReminder(getApplication(), newId, entry.reminderTimestamp)
            }
            repository.erpHelper.recordAudit(bizId, "ADD_DIARY", "DIARY", newId, "", cleanTitle, auth, _erpConfig.value.activeStaffRole, uid)
            emitMessage("📓 ڈائری نوٹ محفوظ ہو گیا!")
            triggerCloudPush()
        }
    }

    fun updateDiaryEntry(updated: DiaryEntry) {
        if (!ensureCanWrite()) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            val uid = currentFirebaseUid()
            repository.updateDiaryEntry(updated, auth, uid)
            if (updated.isReminderEnabled && updated.reminderTimestamp != null && !updated.isCompleted && !updated.isDeleted) {
                DiaryReminderScheduler.scheduleReminder(getApplication(), updated.id, updated.reminderTimestamp)
            } else {
                DiaryReminderScheduler.cancelReminder(getApplication(), updated.id)
            }
            repository.erpHelper.recordAudit(updated.businessId, "EDIT_DIARY", "DIARY", updated.id, "", updated.title, auth, _erpConfig.value.activeStaffRole, uid)
            emitMessage("✅ ڈائری نوٹ اپڈیٹ ہو گیا!")
            triggerCloudPush()
        }
    }

    fun toggleDiaryCompleted(entry: DiaryEntry) {
        if (!ensureCanWrite()) return
        viewModelScope.launch {
            val nextCompleted = !entry.isCompleted
            val updated = entry.copy(isCompleted = nextCompleted)
            repository.updateDiaryEntry(updated, currentEffectiveAuth(), currentFirebaseUid())
            if (nextCompleted) {
                DiaryReminderScheduler.cancelReminder(getApplication(), entry.id)
            } else if (updated.isReminderEnabled && updated.reminderTimestamp != null) {
                DiaryReminderScheduler.scheduleReminder(getApplication(), entry.id, updated.reminderTimestamp)
            }
            triggerCloudPush()
        }
    }

    fun deleteDiaryEntry(entry: DiaryEntry) {
        if (!ensureCanWrite()) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            repository.softDeleteDiaryEntry(entry, auth, _erpConfig.value.activeStaffRole)
            DiaryReminderScheduler.cancelReminder(getApplication(), entry.id)
            repository.erpHelper.recordAudit(entry.businessId, "DELETE_DIARY", "DIARY", entry.id, entry.title, "", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 ڈائری نوٹ Recycle Bin میں منتقل کر دیا گیا")
            triggerCloudPush()
        }
    }

    // Expenses (Per Active Business + Cash/Bank Sync)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val allExpenses: StateFlow<List<BusinessExpense>> = _activeBusinessId
        .flatMapLatest { bizId -> repository.getExpensesByBusiness(bizId) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun addExpense(expense: BusinessExpense) {
        if (!ensurePermission(currentRoleProfile.value.canEditExpense, "add expenses")) return
        viewModelScope.launch {
            repository.erpHelper.insertExpenseWithCashBank(
                expense = expense.copy(businessId = _activeBusinessId.value),
                auth = currentEffectiveAuth(),
                actorRole = _erpConfig.value.activeStaffRole,
                userId = currentFirebaseUid()
            )
            triggerCloudPush()
        }
    }

    fun updateExpense(expense: BusinessExpense) {
        if (!ensurePermission(currentRoleProfile.value.canEditExpense, "edit expenses")) return
        viewModelScope.launch {
            repository.erpHelper.updateExpenseWithCashBank(
                updated = expense.copy(businessId = _activeBusinessId.value),
                auth = currentEffectiveAuth(),
                actorRole = _erpConfig.value.activeStaffRole,
                userId = currentFirebaseUid()
            )
            emitMessage("✅ Expense updated")
            triggerCloudPush()
        }
    }

    fun deleteExpense(expense: BusinessExpense) {
        if (!ensurePermission(currentRoleProfile.value.canEditExpense, "delete expenses")) return
        viewModelScope.launch {
            val auth = currentEffectiveAuth()
            repository.softDeleteExpense(expense, auth, _erpConfig.value.activeStaffRole)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "DELETE_EXPENSE", "EXPENSE", expense.id, "${expense.category}: ${expense.amount}", "Deleted", auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("🗑 خرچہ Recycle Bin میں منتقل کر دیا گیا")
            triggerCloudPush()
        }
    }

    // =========================================================================
    // ERP FLOWS & OPERATIONS (PURCHASES, RETURNS, CASH & BANK, STOCK LEDGER, AUDIT)
    // =========================================================================
    val allPurchases: StateFlow<List<PurchaseInvoice>> = combine(repository.allPurchases, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPurchaseItems: StateFlow<List<PurchaseInvoiceItem>> = combine(repository.allPurchaseItems, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allSaleReturns: StateFlow<List<SaleReturn>> = combine(repository.allSaleReturns, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPurchaseReturns: StateFlow<List<PurchaseReturn>> = combine(repository.allPurchaseReturns, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allStockMovements: StateFlow<List<StockMovement>> = combine(repository.allStockMovements, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCashBankAccounts: StateFlow<List<CashBankAccount>> = combine(repository.allCashBankAccounts, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allCashBankTransactions: StateFlow<List<CashBankTransaction>> = combine(repository.allCashBankTransactions, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allAuditLogs: StateFlow<List<AuditLog>> = combine(repository.allAuditLogs, _activeBusinessId) { list, bizId ->
        list.filter { it.businessId == bizId }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun recordPurchase(
        supplier: CustomerParty?,
        supplierName: String,
        items: List<PurchaseInvoiceItem>,
        discountAmount: Double,
        taxAmount: Double,
        paidAmount: Double,
        paymentMethod: String,
        note: String,
        timestamp: Long = System.currentTimeMillis(),
        attachmentUri: String = ""
    ) {
        if (!ensurePermission(currentRoleProfile.value.canPurchase, "record purchases")) return
        if (items.isEmpty()) return
        viewModelScope.launch {
            try {
                val bizId = _activeBusinessId.value
                val subtotal = MoneyMath.round2(items.sumOf { it.totalPrice })
                val grandTotal = MoneyMath.add(MoneyMath.subtract(subtotal, discountAmount).coerceAtLeast(0.0), taxAmount)
                val safePaid = MoneyMath.round2(paidAmount.coerceIn(0.0, grandTotal))
                val due = MoneyMath.subtract(grandTotal, safePaid).coerceAtLeast(0.0)
                val status = when {
                    due <= 0.0 && paymentMethod.equals("Bank", ignoreCase = true) -> PurchaseInvoice.STATUS_PAID_BANK
                    due <= 0.0 -> PurchaseInvoice.STATUS_PAID_CASH
                    safePaid == 0.0 -> PurchaseInvoice.STATUS_CREDIT
                    else -> PurchaseInvoice.STATUS_PARTIAL
                }
                val df = SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault())
                val pur = PurchaseInvoice(
                    businessId = bizId,
                    invoiceNumber = "PUR-${df.format(Date(timestamp))}",
                    supplierId = supplier?.id,
                    supplierName = supplier?.name ?: supplierName.ifBlank { "Cash Supplier" },
                    subtotal = subtotal,
                    discountAmount = MoneyMath.round2(discountAmount),
                    taxAmount = MoneyMath.round2(taxAmount),
                    grandTotal = grandTotal,
                    paymentStatus = status,
                    paidAmount = safePaid,
                    dueAmount = due,
                    paymentMethod = paymentMethod,
                    timestamp = timestamp,
                    note = note,
                    idempotencyKey = "pur_" + UUID.randomUUID().toString().replace("-", "").take(14),
                    attachmentUri = attachmentUri
                )
                repository.erpHelper.recordPurchaseInvoice(
                    purchase = pur,
                    items = items,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                emitMessage("✅ Purchase #${pur.invoiceNumber} saved & stock updated!")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Purchase failed"}")
            }
        }
    }

    fun processPurchaseReturn(purchaseId: Long, refundMode: String, reason: String) {
        if (!ensurePermission(currentRoleProfile.value.canPurchase, "return purchases")) return
        viewModelScope.launch {
            try {
                repository.erpHelper.processPurchaseReturn(
                    purchaseId = purchaseId,
                    refundMode = refundMode,
                    reason = reason,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                emitMessage("↩️ Purchase return processed & stock updated.")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Purchase return failed"}")
            }
        }
    }

    fun addCashBankAccount(accountName: String, accountType: String, bankName: String, accountNumber: String, openingBalance: Double) {
        if (!ensurePermission(currentRoleProfile.value.canManageSettings || currentRoleProfile.value.canEditExpense, "add bank/cash accounts")) return
        viewModelScope.launch {
            val bizId = _activeBusinessId.value
            val uid = currentFirebaseUid()
            val auth = currentEffectiveAuth()
            val acc = CashBankAccount(
                businessId = bizId,
                accountName = accountName.trim().ifBlank { "New Account" },
                accountType = accountType,
                bankName = bankName.trim(),
                accountNumber = accountNumber.trim(),
                openingBalance = MoneyMath.round2(openingBalance),
                currentBalance = MoneyMath.round2(openingBalance),
                createdByDeviceId = auth.deviceId,
                createdByUserId = uid,
                createdByUserName = DeleterAuditFormatter.resolveUserNameOnly(auth, _erpConfig.value.activeStaffRole),
                createdByGmail = DeleterAuditFormatter.resolveGmail(auth),
                createdByDeviceModel = DeleterAuditFormatter.resolveDeviceModel(auth)
            )
            val id = repository.insertCashBankAccount(acc)
            repository.erpHelper.recordAudit(bizId, "ADD_ACCOUNT", "CASH_BANK", id, "", "${acc.accountName}: Rs $openingBalance", auth, _erpConfig.value.activeStaffRole, uid)
            emitMessage("✅ Account '${acc.accountName}' added.")
            triggerCloudPush()
        }
    }

    fun recordCashBankTx(accountId: Long, isDeposit: Boolean, amount: Double, note: String, isDailyClosing: Boolean = false) {
        if (!ensurePermission(currentRoleProfile.value.canEditExpense, "record cash/bank entries")) return
        viewModelScope.launch {
            repository.erpHelper.recordCashBankManualTx(
                businessId = _activeBusinessId.value,
                accountId = accountId,
                isDeposit = isDeposit,
                amount = amount,
                note = note,
                isDailyClosing = isDailyClosing,
                auth = currentEffectiveAuth(),
                actorRole = _erpConfig.value.activeStaffRole,
                userId = currentFirebaseUid()
            )
            emitMessage(if (isDailyClosing) "✅ Daily Cash Closing recorded." else "✅ Cash/Bank entry saved.")
            triggerCloudPush()
        }
    }

    fun transferBetweenAccounts(fromAccountId: Long, toAccountId: Long, amount: Double, note: String) {
        if (!ensurePermission(currentRoleProfile.value.canEditExpense, "transfer cash/bank")) return
        viewModelScope.launch {
            try {
                repository.erpHelper.transferCashBetweenAccounts(
                    businessId = _activeBusinessId.value,
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amount = amount,
                    note = note,
                    auth = currentEffectiveAuth(),
                    actorRole = _erpConfig.value.activeStaffRole,
                    userId = currentFirebaseUid()
                )
                emitMessage("🔄 Internal Cash/Bank transfer saved (excluded from P&L).")
                triggerCloudPush()
            } catch (e: Exception) {
                emitMessage("⚠️ ${e.message ?: "Transfer failed"}")
            }
        }
    }

    fun updateStaffRolePermission(role: StaffRoleProfile) {
        val auth = currentEffectiveAuth()
        if (_erpConfig.value.activeStaffRole != ErpConfig.ROLE_OWNER && !auth.isPrimaryAdmin) {
            emitMessage("🔐 Only Owner can customize staff role permissions.")
            return
        }
        viewModelScope.launch {
            repository.saveStaffRole(role)
            repository.erpHelper.recordAudit(_activeBusinessId.value, "UPDATE_ROLE_POLICY", "STAFF_ROLE", 0L, "", role.roleName, auth, _erpConfig.value.activeStaffRole, currentFirebaseUid())
            emitMessage("✅ Role '${role.roleName}' permissions updated.")
        }
    }

    private suspend fun checkErpNotifications() {
        try {
            val app = getApplication<Application>()
            val lowStock = products.value.filter { !it.isArchived && it.isLowStock }
            if (lowStock.isNotEmpty()) {
                AppNotificationHelper.notifyLowStockIfEnabled(app, lowStock.size, lowStock.first().name)
            }
            val custDue = allParties.value.filter { it.partyType == CustomerParty.PARTY_TYPE_CUSTOMER && it.currentBalance > 0 }
            if (custDue.isNotEmpty()) {
                AppNotificationHelper.notifyOverdueUdharIfEnabled(app, custDue.size, custDue.sumOf { it.currentBalance })
            }
            val supPayable = allParties.value.filter { it.partyType == CustomerParty.PARTY_TYPE_SUPPLIER && it.currentBalance > 0 }
            if (supPayable.isNotEmpty()) {
                AppNotificationHelper.notifySupplierPayablesIfEnabled(app, supPayable.size, supPayable.sumOf { it.currentBalance })
            }
        } catch (_: Exception) {
        }
    }

    // Reports & Statistics
    private val _selectedReportPeriod = MutableStateFlow(ReportPeriod.THIS_MONTH)
    val selectedReportPeriod: StateFlow<ReportPeriod> = _selectedReportPeriod.asStateFlow()

    private val _customStartMillis = MutableStateFlow(System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000L)
    val customStartMillis: StateFlow<Long> = _customStartMillis.asStateFlow()

    private val _customEndMillis = MutableStateFlow(System.currentTimeMillis())
    val customEndMillis: StateFlow<Long> = _customEndMillis.asStateFlow()

    fun setReportPeriod(period: ReportPeriod) { _selectedReportPeriod.value = period }

    fun setCustomDateRange(startMillis: Long, endMillis: Long) {
        val s = minOf(startMillis, endMillis)
        val e = maxOf(startMillis, endMillis)
        _customStartMillis.value = s
        _customEndMillis.value = e
        _selectedReportPeriod.value = ReportPeriod.CUSTOM
    }

    // Reset Demo Data
    fun resetWithDemoData() {
        if (!ensureCanWrite()) return
        viewModelScope.launch {
            repository.seedInitialDataIfEmpty(forceDemoReset = true)
            triggerCloudPush()
        }
    }

    // Helper for time period filter (supports Today, Yesterday, This Week, This Month, Custom, All Time)
    fun isTimestampInPeriod(timestamp: Long, period: ReportPeriod): Boolean {
        val now = Calendar.getInstance()
        val cal = Calendar.getInstance().apply { timeInMillis = timestamp }

        return when (period) {
            ReportPeriod.TODAY -> {
                now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                    now.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
            }
            ReportPeriod.YESTERDAY -> {
                val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
                yesterday.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                    yesterday.get(Calendar.DAY_OF_YEAR) == cal.get(Calendar.DAY_OF_YEAR)
            }
            ReportPeriod.THIS_WEEK -> {
                now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                    now.get(Calendar.WEEK_OF_YEAR) == cal.get(Calendar.WEEK_OF_YEAR)
            }
            ReportPeriod.THIS_MONTH -> {
                now.get(Calendar.YEAR) == cal.get(Calendar.YEAR) &&
                    now.get(Calendar.MONTH) == cal.get(Calendar.MONTH)
            }
            ReportPeriod.CUSTOM -> {
                val startCal = Calendar.getInstance().apply {
                    timeInMillis = _customStartMillis.value
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val endCal = Calendar.getInstance().apply {
                    timeInMillis = _customEndMillis.value
                    set(Calendar.HOUR_OF_DAY, 23); set(Calendar.MINUTE, 59); set(Calendar.SECOND, 59); set(Calendar.MILLISECOND, 999)
                }
                timestamp in startCal.timeInMillis..endCal.timeInMillis
            }
            ReportPeriod.ALL_TIME -> true
        }
    }

    suspend fun exportBackupJson(): String {
        val content = repository.createBackupContent()
        return BackupManager.generateBackupJson(content)
    }

    suspend fun exportLaptopDashboardHtml(): String {
        val content = repository.createBackupContent()
        return BackupManager.generateLaptopWebDashboard(content)
    }

    suspend fun restoreFromBackupJson(jsonString: String, clearExisting: Boolean = true): Boolean {
        return try {
            syncMutex.withLock {
                val content = BackupManager.parseBackupJson(jsonString)
                val preBackup = AutoBackupManager.createPreRestoreSafetyBackup(getApplication(), repository)
                if (preBackup.isFailure) {
                    android.util.Log.w("VyaparViewModel", "Pre-restore safety backup failed: ${preBackup.exceptionOrNull()?.message}")
                }
                repository.restoreFromBackup(content, clearExisting)
                val restoredBusinesses = repository.allBusinesses.first()
                val editor = bizPrefs.edit().putBoolean("initial_seed_done", true)
                restoredBusinesses.forEach { biz ->
                    val bizProducts = repository.getProductsIncludingDeletedForBusiness(biz.id)
                    if (bizProducts.isNotEmpty()) {
                        val trade = BusinessStockCatalog.detectBusinessTrade(biz.name, biz.businessType)
                        editor.putString("trade_stock_sig_${biz.id}", trade.name)
                    }
                }
                editor.apply()

                val activeExists = restoredBusinesses.any { it.id == _activeBusinessId.value }
                if (!activeExists && restoredBusinesses.isNotEmpty()) {
                    switchBusiness(restoredBusinesses.first().id)
                }
                refreshAutoBackupState()
            }
            triggerCloudPush()
            true
        } catch (e: BackupIntegrityException) {
            emitMessage("❌ بیک اپ فائل کی تصدیق ناکام: ${e.localizedMessage ?: "File tampered or corrupted"}")
            false
        } catch (e: Exception) {
            e.printStackTrace()
            false
        }
    }

    fun parseBackupPreview(jsonString: String): BackupContent? {
        return try {
            BackupManager.parseBackupJson(jsonString)
        } catch (_: Exception) {
            null
        }
    }

    // Auto Backup Actions
    fun refreshAutoBackupState() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            _autoBackupEnabled.value = AutoBackupManager.isAutoBackupEnabled(app)
            _autoBackupIntervalHours.value = AutoBackupManager.getIntervalHours(app)
            _lastAutoBackupTime.value = AutoBackupManager.getLastBackupTimestamp(app)
            _lastAutoBackupStatus.value = AutoBackupManager.getLastBackupStatus(app)
            val autoFiles = AutoBackupManager.listAutoBackupFilesAsync(app)
            _autoBackupFiles.value = autoFiles
            if (_lastBackupSizeBytes.value <= 0L) {
                val inferredBytes = autoFiles.firstOrNull()?.length() ?: 0L
                if (inferredBytes > 0L) {
                    _lastBackupSizeBytes.value = inferredBytes
                    syncMetaPrefs.edit().putLong("last_backup_size_bytes", inferredBytes).apply()
                }
            }
            refreshPublicDownloadBackups()
        }
    }

    fun refreshPublicDownloadBackups() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val list = BackupManager.listPublicDownloadsBackups(app)
            _publicDownloadBackups.value = list
            if (_lastBackupSizeBytes.value <= 0L) {
                val firstBytes = list.firstOrNull()?.sizeBytes ?: 0L
                if (firstBytes > 0L) {
                    _lastBackupSizeBytes.value = firstBytes
                    syncMetaPrefs.edit().putLong("last_backup_size_bytes", firstBytes).apply()
                }
            }
        }
    }

    private fun recordBackupByteSize(json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8).size.toLong().coerceAtLeast(1L)
        _lastBackupSizeBytes.value = bytes
        syncMetaPrefs.edit().putLong("last_backup_size_bytes", bytes).apply()
    }

    private fun scheduleRollingPublicBackup() {
        val app = getApplication<Application>()
        if (!AutoBackupManager.isAutoBackupEnabled(app)) return
        val now = System.currentTimeMillis()
        if ((now - lastPublicRollingBackupAt) < 12_000L && rollingBackupJob?.isActive == true) return
        rollingBackupJob?.cancel()
        rollingBackupJob = viewModelScope.launch(Dispatchers.IO) {
            delay(1500L)
            try {
                val content = repository.createBackupContent()
                val json = BackupManager.generateBackupJson(content)
                recordBackupByteSize(json)
                BackupManager.saveRollingAutoBackupToPublicDownloads(app, json)
                lastPublicRollingBackupAt = System.currentTimeMillis()
                _publicDownloadBackups.value = BackupManager.listPublicDownloadsBackups(app)
            } catch (_: Exception) {
            }
        }
    }

    fun triggerOneTapFullBackup() {
        if (_isOneTapBackupInProgress.value) return
        val app = getApplication<Application>()
        viewModelScope.launch {
            _isOneTapBackupInProgress.value = true
            try {
                val content = repository.createBackupContent()
                val json = withContext(Dispatchers.IO) {
                    BackupManager.generateBackupJson(content).also { payload ->
                        recordBackupByteSize(payload)
                        BackupManager.saveRollingAutoBackupToPublicDownloads(app, payload)
                    }
                }
                AutoBackupManager.performBackupNow(app, repository)
                refreshAutoBackupState()
                val sizeLabel = BackupSummaryFormatter.formatSizeBytes(json.toByteArray(Charsets.UTF_8).size.toLong())
                val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                val hasTransport = checkCurrentConnectivity(app)
                val reachable = if (hasTransport) probeActualInternetReachability() else false
                _isOnline.value = hasTransport
                _internetReachable.value = reachable
                updateConnectivityStatusFromState()
                if (hasTransport && reachable && currentUser != null) {
                    val synced = performUnifiedSyncStep(forceCloudVaultUpload = true, isManual = true)
                    if (synced) {
                        val driveAlsoSaved = DeviceRegistrationManager.getLastDriveSyncTime(app) > 0L && _lastDriveSyncError.value.isNullOrBlank()
                        val cloudTargetLabel = if (driveAlsoSaved) "Cloud Vault + Google Drive" else "Cloud Vault (Firestore)"
                        emitMessage("✅ One-Tap Backup مکمل ($sizeLabel) — Download/IPKBIZPRO اور $cloudTargetLabel پر محفوظ ہو گیا!")
                    } else {
                        val errHint = _cloudVaultError.value ?: cloudSyncRepository.syncError.value
                        emitMessage("✅ مقامی بیک اپ محفوظ ($sizeLabel • Download/IPKBIZPRO)${if (!errHint.isNullOrBlank()) " — کلاؤڈ نوٹ: $errHint" else " — کلاؤڈ بیک اپ انٹرنیٹ چیک پر ہو گا۔"}")
                    }
                } else {
                    emitMessage("✅ مقامی بیک اپ محفوظ ($sizeLabel • Download/IPKBIZPRO)!")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                emitMessage("⚠️ بیک اپ بنانے میں خرابی: ${e.localizedMessage ?: "دوبارہ کوشش کریں"}")
            } finally {
                _isOneTapBackupInProgress.value = false
            }
        }
    }

    suspend fun restoreFromBackupAndCompleteOnboarding(jsonString: String): Boolean {
        val ok = restoreFromBackupJson(jsonString, clearExisting = true)
        if (ok) {
            val app = getApplication<Application>()
            val currentAuth = DeviceRegistrationManager.getAuthInfo(app)
            if (!currentAuth.isRegistered) {
                val biz = repository.getAllBusinessesSnapshot().firstOrNull { !it.isDeleted }
                val s = repository.settings.first()
                val bizName = biz?.name?.ifBlank { null } ?: s?.shopName?.ifBlank { null } ?: "IPKbizpro"
                val owner = biz?.ownerName?.ifBlank { null } ?: s?.ownerName?.ifBlank { null } ?: "Owner"
                val phone = biz?.phone?.ifBlank { null } ?: s?.phone?.ifBlank { null } ?: ""
                val fbUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                DeviceRegistrationManager.registerPrimaryDevice(
                    context = app,
                    phone = phone,
                    ownerName = owner,
                    businessName = bizName,
                    ownerUid = fbUser?.uid ?: "",
                    registeredGmail = fbUser?.email ?: ""
                )
                refreshDeviceAuthState()
                if (fbUser != null) {
                    startCloudSessionIfReady(fbUser)
                }
            }
        }
        return ok
    }

    fun toggleAutoBackup(enabled: Boolean) {
        val app = getApplication<Application>()
        AutoBackupManager.setAutoBackupEnabled(app, enabled)
        _autoBackupEnabled.value = enabled
        if (enabled) triggerImmediateAutoBackup()
    }

    fun setAutoBackupIntervalHours(hours: Int) {
        val app = getApplication<Application>()
        AutoBackupManager.setIntervalHours(app, hours)
        _autoBackupIntervalHours.value = hours
    }

    fun triggerImmediateAutoBackup() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            AutoBackupManager.performBackupNow(app, repository)
            refreshAutoBackupState()
            triggerCloudPush()
        }
    }

    // ==========================================
    // THEMES, COLORS & CUSTOM FONTS
    // ==========================================
    private val _themeConfig = MutableStateFlow(ThemePreferencesManager.getThemeConfig(getApplication()))
    val themeConfig: StateFlow<AppThemeConfig> = _themeConfig.asStateFlow()

    fun updateThemePreset(preset: String) {
        val updated = _themeConfig.value.copy(preset = preset)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun updateCustomColor(colorHex: Long) {
        val updated = _themeConfig.value.copy(preset = "CUSTOM", customPrimaryColor = colorHex)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun updateDarkThemeMode(mode: String) {
        val updated = _themeConfig.value.copy(darkThemeMode = mode)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun updateFontStyle(style: String) {
        val updated = _themeConfig.value.copy(fontStyle = style)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun updateFontScale(scale: Float) {
        val updated = _themeConfig.value.copy(fontScale = scale)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun updateDisplayDensity(density: String) {
        val updated = _themeConfig.value.copy(displayDensity = density)
        _themeConfig.value = updated
        ThemePreferencesManager.saveThemeConfig(getApplication(), updated)
    }

    fun resetThemeToDefault() {
        val def = AppThemeConfig()
        _themeConfig.value = def
        ThemePreferencesManager.saveThemeConfig(getApplication(), def)
    }

    // ==========================================
    // PER-BUSINESS EXPORTS & SYNC
    // ==========================================
    suspend fun exportSingleBusinessBackupJson(businessId: Long = _activeBusinessId.value): String {
        val content = repository.createSingleBusinessBackupContent(businessId)
        return BackupManager.generateBackupJson(content)
    }

    suspend fun exportSingleBusinessLaptopHtml(businessId: Long = _activeBusinessId.value): String {
        val content = repository.createSingleBusinessBackupContent(businessId)
        return BackupManager.generateLaptopWebDashboard(content)
    }

    // ==========================================
    // DEVICE REGISTRATION, WHATSAPP QR/OTP PAIRING & CLOUD SYNC
    // ==========================================
    fun setOnboardingInitialTab(tab: Int) {
        val safe = tab.coerceIn(0, 3)
        _onboardingInitialTab.value = safe
        _currentOnboardingTab.value = safe
    }

    fun setCurrentOnboardingTab(tab: Int) {
        _currentOnboardingTab.value = tab.coerceIn(0, 3)
    }

    fun beginExternalAuthFlow() {
        externalAuthFlowStartedAtMs = System.currentTimeMillis()
    }

    fun endExternalAuthFlow() {
        externalAuthFlowStartedAtMs = 0L
        AppLockManager.recordUnlocked(getApplication())
    }

    fun activateFreeOfflineMode() {
        val app = getApplication<Application>()
        DeviceRegistrationManager.setFreeLocalModePreferred(app, true)
        _freeLocalModePreferred.value = true
        _forceShowAuthScreen.value = false
        val currentAuth = DeviceRegistrationManager.getAuthInfo(app)
        if (!currentAuth.isRegistered) {
            val biz = allBusinesses.value.firstOrNull { !it.isDeleted } ?: activeBusiness.value
            val auth = DeviceRegistrationManager.registerPrimaryDevice(
                context = app,
                phone = biz.phone,
                ownerName = biz.ownerName.ifBlank { "Owner" },
                businessName = biz.name.ifBlank { "IPKbizpro" },
                ownerUid = "",
                registeredGmail = ""
            )
            _deviceAuthInfo.value = auth
            _linkedDevices.value = DeviceRegistrationManager.getLinkedDevices(app)
        }
        refreshDeviceAuthState()
        scheduleRollingPublicBackup()
        emitMessage("📴 Free Offline Mode فعال ہے — تمام کاروباری ریکارڈ Download/IPKBIZPRO میں محفوظ رہے گا۔ آپ جب چاہیں Settings سے Google Sign-In کر سکتے ہیں۔")
    }

    data class OnboardingAccountCheckResult(
        val found: Boolean,
        val definitiveNotFound: Boolean = false,
        val businessName: String = "",
        val reason: String = ""
    )

    suspend fun checkDuplicateAccountBeforeSignUp(
        email: String,
        phone: String
    ): OnboardingAccountCheckResult {
        val auth = _deviceAuthInfo.value
        if (auth.isRegistered && AccountLookupValidator.matchesLocalAccount(email, phone, auth.registeredGmail, auth.phoneNumber)) {
            return OnboardingAccountCheckResult(
                found = true,
                businessName = auth.businessName.ifBlank { activeBusiness.value.name },
                reason = "This email or mobile number is already registered on this device."
            )
        }
        val localBizMatch = allBusinesses.value.firstOrNull { biz ->
            !biz.isDeleted && AccountLookupValidator.matchesLocalAccount("", phone, "", biz.phone)
        }
        if (localBizMatch != null) {
            return OnboardingAccountCheckResult(
                found = true,
                businessName = localBizMatch.name,
                reason = "Mobile number already belongs to '${localBizMatch.name}'."
            )
        }
        val fbUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        if (fbUser != null && _isOnline.value) {
            val remote = cloudSyncRepository.checkDuplicateAccountOnline(email, phone, fbUser)
            if (remote.exists) {
                return OnboardingAccountCheckResult(
                    found = true,
                    businessName = remote.businessName.ifBlank { "Existing Business" },
                    reason = "Account already exists in cloud (${remote.matchedBy}). Please Sign In instead."
                )
            }
        }
        return OnboardingAccountCheckResult(found = false)
    }

    suspend fun verifyRegisteredMobileForSignIn(phone: String): OnboardingAccountCheckResult {
        val normPhone = AccountLookupValidator.normalizePhoneKey(phone)
        if (normPhone.length < 7) {
            return OnboardingAccountCheckResult(
                found = false,
                definitiveNotFound = true,
                reason = "براہ کرم درست موبائل نمبر درج کریں۔"
            )
        }
        val auth = _deviceAuthInfo.value
        if (auth.isRegistered && AccountLookupValidator.matchesLocalAccount("", phone, "", auth.phoneNumber)) {
            return OnboardingAccountCheckResult(found = true, businessName = auth.businessName)
        }
        val localBizMatch = allBusinesses.value.firstOrNull { biz ->
            !biz.isDeleted && AccountLookupValidator.matchesLocalAccount("", phone, "", biz.phone)
        }
        if (localBizMatch != null) {
            return OnboardingAccountCheckResult(found = true, businessName = localBizMatch.name)
        }
        val fbUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        if (fbUser != null && _isOnline.value) {
            val remote = cloudSyncRepository.checkMobileRegisteredOnline(phone, fbUser)
            if (remote.exists) {
                return OnboardingAccountCheckResult(found = true, businessName = remote.businessName)
            }
            if (remote.serverChecked) {
                return OnboardingAccountCheckResult(
                    found = false,
                    definitiveNotFound = true,
                    reason = "Is mobile number par koi account register nahi hai. Naya account banane ke liye Sign Up tab use karein."
                )
            }
        }
        return OnboardingAccountCheckResult(
            found = false,
            definitiveNotFound = true,
            reason = if (fbUser == null) {
                "Is mobile number ka koi local account nahi mila. Cloud account recover karne ke liye neeche Gmail ya Backup Restore button use karein, ya Sign Up tab se naya account banayen."
            } else {
                "Is mobile number par koi registered account nahi mila. Sign Up tab se naya account banayen."
            }
        )
    }

    fun dismissApprovedOtpDisplay() {
        _approvedOtpToDisplay.value = null
    }

    fun clearPairingOtpResult() { _pairingOtpResult.value = null }

    fun triggerManualLanSync() {
        viewModelScope.launch {
            scheduleRollingPublicBackup()
            emitMessage("ℹ️ Local LAN Auto-Sync بند کر دیا گیا ہے؛ کلاؤڈ سنک، Google Drive اور Download/IPKBIZPRO مقامی بیک اپ فعال ہیں۔")
        }
    }

    fun refreshDeviceAuthState() {
        val app = getApplication<Application>()
        val auth = DeviceRegistrationManager.getAuthInfo(app)
        _deviceAuthInfo.value = auth
        DeviceRegistrationManager.cleanupDuplicateSelfDevices(app)
        _pendingPairingRequest.value = DeviceRegistrationManager.getPendingPairingRequest(app)
        val fbEmail = try { Firebase.auth.currentUser?.email ?: "" } catch (_: Exception) { "" }
        if (fbEmail.isNotBlank() && auth.registeredGmail.isBlank()) {
            DeviceRegistrationManager.setRegisteredGmail(app, fbEmail)
        }
        val refreshedAuth = DeviceRegistrationManager.getAuthInfo(app)
        _deviceAuthInfo.value = refreshedAuth
        val effAuth = currentEffectiveAuth()
        _linkedDevices.value = if (effAuth.workspaceId.isNotBlank()) {
            DeviceRegistrationManager.getLinkedDevicesForWorkspace(app, effAuth.workspaceId)
        } else {
            DeviceRegistrationManager.getLinkedDevices(app)
        }
        _registeredGmail.value = refreshedAuth.registeredGmail.ifBlank { fbEmail }
        _originalAdminGmail.value = refreshedAuth.originalAdminGmail
        val rawDriveErr = DeviceRegistrationManager.getLastDriveSyncError(app)
        val persistedDriveErr = rawDriveErr?.let { err ->
            if (err.contains("{\"error\"")) {
                val cleaned = GoogleDriveSyncManager.parseDriveHttpError(403, err.substringAfter(":", err)).message
                DeviceRegistrationManager.setLastDriveSync(app, 0L, cleaned)
                cleaned
            } else {
                err
            }
        }
        val persistedDriveAuth = DeviceRegistrationManager.isDriveAuthorized(app)
        _isDriveAuthorized.value = persistedDriveAuth
        _autoDriveSyncEnabled.value = DeviceRegistrationManager.isAutoDriveSyncEnabled(app)
        _lastDriveSyncTime.value = DeviceRegistrationManager.getLastDriveSyncTime(app)
        _lastCloudVaultSyncTime.value = syncMetaPrefs.getLong("vault_backup_ts", 0L)
        _lastDriveSyncError.value = persistedDriveErr
        _driveNeedsConsent.value = persistedDriveErr?.contains("Reconnect", ignoreCase = true) == true ||
            persistedDriveErr?.contains("permission needed", ignoreCase = true) == true ||
            persistedDriveErr?.contains("permission expired", ignoreCase = true) == true
    }

    fun setFreeLocalModePreferred(preferred: Boolean) {
        DeviceRegistrationManager.setFreeLocalModePreferred(getApplication(), preferred)
        _freeLocalModePreferred.value = preferred
        if (preferred) {
            _forceShowAuthScreen.value = false
        }
    }

    fun openGoogleLoginScreen() {
        DeviceRegistrationManager.setFreeLocalModePreferred(getApplication(), false)
        _freeLocalModePreferred.value = false
        _forceShowAuthScreen.value = true
    }

    fun dismissAuthScreenToOfflineMode() {
        DeviceRegistrationManager.setFreeLocalModePreferred(getApplication(), true)
        _freeLocalModePreferred.value = true
        _forceShowAuthScreen.value = false
    }

    fun onGoogleAuthCompleted(user: FirebaseUser) {
        val app = getApplication<Application>()
        endExternalAuthFlow()
        DeviceRegistrationManager.setFreeLocalModePreferred(app, false)
        user.email?.takeIf { it.isNotBlank() }?.let { email ->
            DeviceRegistrationManager.setRegisteredGmail(app, email)
        }
        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
        if (checkCurrentConnectivity(app)) {
            _isOnline.value = true
            updateConnectivityStatusFromState()
        }
        _freeLocalModePreferred.value = false
        _forceShowAuthScreen.value = false
        _googleAuthDiagnostic.value = null
        _cloudVaultError.value = null
        _lastDriveSyncError.value = null
        _driveNeedsConsent.value = false
        cloudSyncRepository.clearSyncError()
        refreshDeviceAuthState()
        startCloudSessionIfReady(user)
        CloudSyncWorker.enqueueImmediateOnNetwork(app)
        autoSyncWakeChannel.trySend(Unit)
    }

    fun signInWithEmailOrRegisterInCloud(
        email: String,
        password: String,
        createAccount: Boolean,
        onDone: (Result<FirebaseUser>) -> Unit = {}
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _googleAuthDiagnostic.value = null
            _cloudVaultError.value = null
            _isGoogleSignInInProgress.value = true
            try {
                val res = if (createAccount) {
                    GoogleAuthHelper.signUpWithEmailPassword(app, email, password)
                } else {
                    GoogleAuthHelper.signInWithEmailPassword(app, email, password)
                }
                res.onSuccess { user ->
                    onGoogleAuthCompleted(user)
                    emitMessage(
                        if (createAccount) {
                            "✅ کلاؤڈ اکاؤنٹ (${user.email ?: email}) بن گیا! اب خودکار کلاؤڈ بیک اپ شروع ہو رہا ہے۔"
                        } else {
                            "✅ لاگ ان مکمل (${user.email ?: email})! اب کلاؤڈ بیک اپ اور سنک فعال ہیں۔"
                        }
                    )
                    onDone(Result.success(user))
                }.onFailure { err ->
                    val diag = GoogleAuthHelper.diagnoseAuthError(err)
                    _googleAuthDiagnostic.value = diag
                    emitMessage("⚠️ ${diag.userMessage}")
                    onDone(Result.failure(err))
                }
            } finally {
                _isGoogleSignInInProgress.value = false
            }
        }
    }

    fun sendCloudPasswordResetEmail(email: String) {
        viewModelScope.launch {
            GoogleAuthHelper.sendPasswordReset(email)
                .onSuccess {
                    emitMessage("📧 Password reset لنک ${email.trim()} پر بھیج دیا گیا ہے")
                }
                .onFailure { err ->
                    val diag = GoogleAuthHelper.diagnoseAuthError(err)
                    emitMessage("⚠️ ${diag.userMessage}")
                }
        }
    }

    fun checkAppUpdatePolicy() {
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            val localEffective = AppUpdateManager.getEffectivePolicy(app, BuildConfig.VERSION_CODE)
            _appUpdatePolicy.value = localEffective
            _isForceUpdateBlocked.value = AppUpdateEvaluator.isUpdateRequired(BuildConfig.VERSION_CODE, localEffective)
            if (_isOnline.value) {
                val remote = cloudSyncRepository.fetchGlobalUpdatePolicy()
                if (remote != null) {
                    _appUpdatePolicy.value = remote
                    _isForceUpdateBlocked.value = AppUpdateEvaluator.isUpdateRequired(BuildConfig.VERSION_CODE, remote)
                }
            }
        }
    }

    fun publishForceUpdatePolicy(
        minRequiredVersionCode: Int,
        latestVersionName: String,
        forceUpdate: Boolean,
        updateMessage: String,
        downloadUrl: String
    ) {
        val auth = currentEffectiveAuth()
        if (!auth.isPrimaryAdmin) {
            emitMessage("⛔ صرف مین ایڈمن ہی ایپ اپڈیٹ پالیسی نافذ کر سکتا ہے")
            return
        }
        val wsId = auth.workspaceId
        if (wsId.isBlank()) {
            emitMessage("⚠️ پہلے کلاؤڈ اکاؤنٹ / ورک اسپیس منسلک کریں")
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.publishWorkspaceUpdatePolicy(
                workspaceId = wsId,
                minRequiredVersionCode = minRequiredVersionCode,
                latestVersionCode = maxOf(minRequiredVersionCode, BuildConfig.VERSION_CODE),
                latestVersionName = latestVersionName,
                forceUpdate = forceUpdate,
                updateMessage = updateMessage,
                downloadUrl = downloadUrl
            )
            res.onSuccess {
                val updated = AppUpdateManager.getEffectivePolicy(getApplication(), BuildConfig.VERSION_CODE)
                _appUpdatePolicy.value = updated
                _isForceUpdateBlocked.value = AppUpdateEvaluator.isUpdateRequired(BuildConfig.VERSION_CODE, updated)
                emitMessage("✅ تمام ڈیوائسز پر نیا ورژن v$latestVersionName (Code $minRequiredVersionCode) لازمی اپڈیٹ پالیسی نافذ ہو گئی!")
            }.onFailure { err ->
                emitMessage("⚠️ اپڈیٹ پالیسی محفوظ نہ ہو سکی: ${err.localizedMessage}")
            }
        }
    }

    private suspend fun isCloudVaultUploadNeeded(): Boolean {
        if (!_autoDriveSyncEnabled.value) return false
        val auth = _deviceAuthInfo.value
        val canWriteAny = auth.canWriteData || auth.hasOwnMainAccount
        val hasAnyWs = auth.workspaceId.isNotBlank() || auth.ownWorkspaceId.isNotBlank()
        if (!auth.isRegistered || !hasAnyWs || !canWriteAny) return false
        val app = getApplication<Application>()
        val lastVaultTs = syncMetaPrefs.getLong("vault_backup_ts", 0L)
        val lastDriveTs = DeviceRegistrationManager.getLastDriveSyncTime(app)
        val driveActiveAndHealthy = DeviceRegistrationManager.isDriveAuthorized(app) &&
            !_driveNeedsConsent.value &&
            !CloudSyncErrorClassifier.isNonRetryableErrorMessage(_lastDriveSyncError.value)
        if (lastVaultTs == 0L || (driveActiveAndHealthy && lastDriveTs == 0L)) return true
        val prevVaultHash = syncMetaPrefs.getString("vault_backup_hash", "") ?: ""
        val prevDriveHash = DeviceRegistrationManager.getLastDriveUploadedHash(app)
        return try {
            val content = repository.createBackupContent()
            val fp = GoogleDriveSyncManager.computeContentFingerprint(content)
            fp != prevVaultHash || (driveActiveAndHealthy && fp != prevDriveHash)
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun ensureAutomaticDriveBackupAfterSignIn(allowConsentPrompt: Boolean) {
        val app = getApplication<Application>()
        val auth = _deviceAuthInfo.value
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val canWriteAny = auth.canWriteData || auth.hasOwnMainAccount
        if (user == null || !auth.isRegistered || !canWriteAny || !_autoDriveSyncEnabled.value || !_isOnline.value) {
            return
        }
        if (_googleAuthDiagnostic.value?.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
            return
        }
        when (val tok = googleDriveSyncManager.requestDriveAccessToken(app)) {
            is DriveTokenResult.Success -> {
                DeviceRegistrationManager.setDriveAuthorized(app, true)
                _isDriveAuthorized.value = true
                _driveNeedsConsent.value = false
                _lastDriveSyncError.value = null
                val content = repository.createBackupContent()
                val fp = GoogleDriveSyncManager.computeContentFingerprint(content)
                if (fp != DeviceRegistrationManager.getLastDriveUploadedHash(app) ||
                    DeviceRegistrationManager.getLastDriveSyncTime(app) == 0L
                ) {
                    uploadToGoogleDriveWithToken(tok.accessToken, notifyUser = false)
                }
            }
            is DriveTokenResult.NeedsConsent -> {
                DeviceRegistrationManager.setDriveAuthorized(app, false)
                _isDriveAuthorized.value = false
                _driveNeedsConsent.value = true
                _lastDriveSyncError.value = null
                DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                if (allowConsentPrompt && !hasAutoPromptedDriveThisSession) {
                    hasAutoPromptedDriveThisSession = true
                    beginExternalAuthFlow()
                    _driveConsentPromptEvents.tryEmit(tok.intentSender)
                }
            }
            is DriveTokenResult.Error -> {
                val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                    _googleAuthDiagnostic.value = diag
                    DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                    _lastDriveSyncError.value = tok.message
                } else if (tok.isAuthExpired) {
                    markDriveReconnectRequired()
                }
            }
        }
    }

    fun startCloudSessionIfReady(user: FirebaseUser?) {
        if (user == null) {
            cloudSyncRepository.stopAllListeners()
            return
        }
        val app = getApplication<Application>()
        viewModelScope.launch(Dispatchers.IO) {
            DeviceRegistrationManager.setFreeLocalModePreferred(app, false)
            user.email?.takeIf { it.isNotBlank() }?.let { email ->
                DeviceRegistrationManager.setRegisteredGmail(app, email)
            }
            refreshDeviceAuthState()
            val auth = _deviceAuthInfo.value
            if (!auth.isRegistered) return@launch

            var wsId = auth.workspaceId
            var ownWsId = auth.ownWorkspaceId.ifBlank { if (auth.isPrimaryAdmin) wsId else "" }
            if (auth.isPrimaryAdmin || auth.hasOwnMainAccount) {
                val ownBiz = repository.getAllBusinessesSnapshot().firstOrNull {
                    !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, auth)
                }
                val effOwnAuth = DeviceRegistrationManager.effectiveAuthForBusiness(ownBiz, auth, app)
                val res = cloudSyncRepository.ensureAdminWorkspace(
                    user = user,
                    phone = effOwnAuth.phoneNumber,
                    ownerName = effOwnAuth.ownerName,
                    businessName = ownBiz?.name?.ifBlank { effOwnAuth.businessName } ?: effOwnAuth.businessName,
                    deviceId = effOwnAuth.deviceId,
                    deviceName = effOwnAuth.deviceName
                )
                ownWsId = res.getOrNull() ?: ownWsId
                if (auth.isPrimaryAdmin && ownWsId.isNotBlank()) {
                    wsId = ownWsId
                }
                refreshDeviceAuthState()
            }

            val authAfter = _deviceAuthInfo.value
            if (authAfter.pendingCloudVerification) {
                DeviceRegistrationManager.setPendingCloudVerification(app, false)
                refreshDeviceAuthState()
            }
            if (wsId.isNotBlank() || ownWsId.isNotBlank()) {
                attachRealtimeListeners(wsId.ifBlank { ownWsId }, user, ownWsId)
                if (_isOnline.value && _autoDriveSyncEnabled.value &&
                    (authAfter.canWriteData || authAfter.hasOwnMainAccount) &&
                    DeviceRegistrationManager.isDriveAuthorized(app)
                ) {
                    ensureAutomaticDriveBackupAfterSignIn(allowConsentPrompt = false)
                }
                autoSyncWakeChannel.trySend(Unit)
            }
        }
    }

    private fun attachRealtimeListeners(
        wsId: String,
        user: FirebaseUser,
        ownWsId: String = _deviceAuthInfo.value.ownWorkspaceId
    ) {
        cloudSyncRepository.startRealtimeSync(
            scope = viewModelScope,
            workspaceId = wsId,
            ownWorkspaceId = ownWsId,
            user = user,
            onIncomingPairingRequests = { reqs ->
                _incomingCloudRequests.value = reqs
            },
            onDevicesUpdated = { devs ->
                if (currentEffectiveAuth().workspaceId == wsId) {
                    _linkedDevices.value = devs
                }
            },
            onDevicesUpdatedForWorkspace = { updatedWsId, devs ->
                if (currentEffectiveAuth().workspaceId == updatedWsId) {
                    _linkedDevices.value = devs
                }
            },
            onCurrentPermissionChanged = { newPerm ->
                val prevPerm = _deviceAuthInfo.value.permissionMode
                val prevRestore = _deviceAuthInfo.value.canRecoverDeleted
                val prevPermDel = _deviceAuthInfo.value.canPermanentDeleteItems
                refreshDeviceAuthState()
                val updatedAuth = _deviceAuthInfo.value
                if (prevPerm != newPerm) {
                    val label = if (newPerm == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only (صرف دیکھیں)" else "Full Control (Read & Write)"
                    emitMessage("🔐 مین ایڈمن نے آپ کی رسائی اپڈیٹ کر دی ہے: $label")
                } else if (prevRestore != updatedAuth.canRecoverDeleted) {
                    val msg = if (updatedAuth.canRecoverDeleted) {
                        "♻️ مین ایڈمن نے آپ کو Recycle Bin سے ریکارڈ واپس لانے (Restore) کی اجازت دے دی ہے"
                    } else {
                        "🔒 مین ایڈمن نے Recycle Bin ریسٹور کی اجازت واپس لے لی ہے"
                    }
                    emitMessage(msg)
                } else if (prevPermDel != updatedAuth.canPermanentDeleteItems) {
                    val msg = if (updatedAuth.canPermanentDeleteItems) {
                        "🗑 مین ایڈمن نے آپ کو مستقل ڈیلیٹ (Permanent Delete) کی اجازت دے دی ہے"
                    } else {
                        "🔒 مین ایڈمن نے مستقل ڈیلیٹ کی اجازت واپس لے لی ہے"
                    }
                    emitMessage(msg)
                }
            },
            onUpdatePolicyReceived = { policy ->
                _appUpdatePolicy.value = policy
                _isForceUpdateBlocked.value = AppUpdateEvaluator.isUpdateRequired(BuildConfig.VERSION_CODE, policy)
            }
        )
    }

    fun stopCloudSession() {
        cloudSyncRepository.stopAllListeners()
    }

    fun triggerCloudPush(notifyLan: Boolean = true) {
        scheduleRollingPublicBackup()
        CloudSyncWorker.enqueueImmediateOnNetwork(getApplication())
        if (!_isOnline.value) {
            _internetReachable.value = false
            updateConnectivityStatusFromState()
            cloudSyncRepository.markOffline()
            val pending = pendingSyncCount.value
            _offlineFallbackBanner.value = if (pending > 0) {
                "Offline – Saved Locally ($pending Pending • Auto-Syncs When Online)"
            } else {
                "Offline – Saved Locally (Auto-Syncs When Online)"
            }
            return
        }
        autoSyncWakeChannel.trySend(Unit)
    }

    private suspend fun runOfflineLanFallbackAndUpdateStatus(isManual: Boolean): AutoSyncPolicy.OfflineFallbackStatus {
        val pending = pendingSyncCount.value
        val headline = if (pending > 0) {
            "Offline – Saved Locally ($pending Pending • Auto-Syncs When Online)"
        } else {
            "Offline – Saved Locally (Auto-Syncs When Online)"
        }
        _offlineFallbackBanner.value = headline
        return AutoSyncPolicy.OfflineFallbackStatus(
            headline = headline,
            detail = "Local snapshot saved in Download/IPKBIZPRO • Auto-syncs when internet returns",
            syncedViaLan = false
        )
    }

    fun clearGoogleAuthDiagnostic() {
        val app = getApplication<Application>()
        _googleAuthDiagnostic.value = null
        _cloudVaultError.value = null
        _lastDriveSyncError.value = null
        _driveNeedsConsent.value = false
        hasAutoPromptedDriveThisSession = false
        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
        cloudSyncRepository.clearSyncError()
        updateConnectivityStatusFromState()
    }

    fun connectGoogleAccount(context: Context) {
        connectGoogleAccountAndThen(context, onConnected = {})
    }

    fun launchLegacyGoogleAccountPicker(context: Context, switchAccount: Boolean = true) {
        viewModelScope.launch {
            _googleAuthDiagnostic.value = null
            _isGoogleSignInInProgress.value = true
            beginExternalAuthFlow()
            hasAutoPromptedDriveThisSession = false
            pendingGoogleAuthSuccessCallback = null
            pendingGoogleAuthErrorCallback = null
            try {
                if (switchAccount) {
                    GoogleAuthHelper.clearGoogleSignInClients(context)
                }
                val intent = GoogleAuthHelper.buildLegacyGoogleSignInIntent(context)
                if (intent != null) {
                    _googleSignInFallbackIntentEvents.tryEmit(intent)
                } else {
                    val msg = "Google Sign-In configuration missing (default_web_client_id)."
                    _googleAuthDiagnostic.value = GoogleAuthDiagnostic(
                        com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK,
                        msg
                    )
                    endExternalAuthFlow()
                    _isGoogleSignInInProgress.value = false
                    emitMessage("⚠️ $msg")
                }
            } catch (e: CancellationException) {
                endExternalAuthFlow()
                _isGoogleSignInInProgress.value = false
                throw e
            } catch (e: Exception) {
                val diag = GoogleAuthHelper.diagnoseAuthError(e)
                _googleAuthDiagnostic.value = diag
                endExternalAuthFlow()
                _isGoogleSignInInProgress.value = false
                emitMessage("⚠️ ${diag.userMessage}")
            }
        }
    }

    fun handleGoogleSignInFallbackResult(
        context: Context,
        data: Intent?,
        resultCode: Int = android.app.Activity.RESULT_OK
    ) {
        viewModelScope.launch {
            try {
                val res = GoogleAuthHelper.handleLegacyGoogleSignInResult(context, data, resultCode)
                res.onSuccess { user ->
                    onGoogleAuthCompleted(user)
                    emitMessage("✅ Gmail (${user.email ?: "Connected"}) لاگ ان ہو گیا! اب خودکار کلاؤڈ اور Drive بیک اپ شروع ہو رہا ہے۔")
                    pendingGoogleAuthSuccessCallback?.invoke(user)
                }.onFailure { err ->
                    val diag = GoogleAuthHelper.diagnoseAuthError(err)
                    _googleAuthDiagnostic.value = diag
                    pendingGoogleAuthErrorCallback?.invoke(diag.userMessage)
                    emitMessage("⚠️ ${diag.userMessage}")
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                pendingGoogleAuthSuccessCallback = null
                pendingGoogleAuthErrorCallback = null
                _isGoogleSignInInProgress.value = false
                endExternalAuthFlow()
            }
        }
    }

    fun signOutGoogleAccount(context: Context, openLoginAfter: Boolean = true) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                runCatching {
                    cloudSyncRepository.stopAllListeners()
                    Firebase.auth.signOut()
                    GoogleAuthHelper.clearGoogleSignInClients(context)
                }
                val app = getApplication<Application>()
                DeviceRegistrationManager.setDriveAuthorized(app, false)
                DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                _isDriveAuthorized.value = false
                _driveNeedsConsent.value = false
                _lastDriveSyncError.value = null
                _googleAuthDiagnostic.value = null
                hasAutoPromptedDriveThisSession = false
                if (openLoginAfter) {
                    openGoogleLoginScreen()
                }
                refreshDeviceAuthState()
                emitMessage("ℹ️ Google اکاؤنٹ لاگ آؤٹ ہو گیا (مقامی ڈیٹا محفوظ ہے)")
            }
        }
    }

    fun reconnectGoogleAccount(context: Context, onDone: (Result<FirebaseUser>) -> Unit = {}) {
        viewModelScope.launch {
            _googleAuthDiagnostic.value = null
            _isGoogleSignInInProgress.value = true
            beginExternalAuthFlow()
            hasAutoPromptedDriveThisSession = false
            var handoffToPicker = false
            try {
                when (
                    val res = GoogleAuthHelper.startGoogleSignInWithFallback(
                        context = context,
                        clearExistingSession = true
                    )
                ) {
                    is GoogleInteractiveSignInResult.Success -> {
                        _driveNeedsConsent.value = false
                        _lastDriveSyncError.value = null
                        DeviceRegistrationManager.setLastDriveSync(getApplication(), 0L, null)
                        onGoogleAuthCompleted(res.user)
                        emitMessage("✅ Google Account (${res.user.email ?: "Connected"}) دوبارہ کنیکٹ ہو گیا!")
                        onDone(Result.success(res.user))
                    }
                    is GoogleInteractiveSignInResult.NeedsAccountPickerFallback -> {
                        handoffToPicker = true
                        pendingGoogleAuthSuccessCallback = { user -> onDone(Result.success(user)) }
                        pendingGoogleAuthErrorCallback = { msg -> onDone(Result.failure(IllegalStateException(msg))) }
                        _googleSignInFallbackIntentEvents.tryEmit(res.intent)
                    }
                    is GoogleInteractiveSignInResult.Cancelled -> {
                        val diag = GoogleAuthDiagnostic(
                            com.example.util.GoogleAuthErrorKind.CANCELLED,
                            res.message
                        )
                        _googleAuthDiagnostic.value = diag
                        emitMessage("ℹ️ ${res.message}")
                        onDone(Result.failure(IllegalStateException(res.message)))
                    }
                    is GoogleInteractiveSignInResult.Failed -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(res.error)
                        _googleAuthDiagnostic.value = diag
                        emitMessage("⚠️ ${diag.userMessage}")
                        onDone(Result.failure(res.error))
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (!handoffToPicker) {
                    _isGoogleSignInInProgress.value = false
                    endExternalAuthFlow()
                }
            }
        }
    }

    fun connectGoogleAccountAndThen(
        context: Context,
        onConnected: (FirebaseUser) -> Unit,
        onError: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _googleAuthDiagnostic.value = null
            _isGoogleSignInInProgress.value = true
            beginExternalAuthFlow()
            hasAutoPromptedDriveThisSession = false
            var handoffToPicker = false
            try {
                when (
                    val res = GoogleAuthHelper.startGoogleSignInWithFallback(
                        context = context,
                        clearExistingSession = false
                    )
                ) {
                    is GoogleInteractiveSignInResult.Success -> {
                        onGoogleAuthCompleted(res.user)
                        emitMessage("✅ Gmail (${res.user.email ?: "Connected"}) محفوظ ہو گیا! اب خودکار کلاؤڈ اور Drive بیک اپ شروع ہو رہا ہے۔")
                        onConnected(res.user)
                    }
                    is GoogleInteractiveSignInResult.NeedsAccountPickerFallback -> {
                        handoffToPicker = true
                        pendingGoogleAuthSuccessCallback = onConnected
                        pendingGoogleAuthErrorCallback = onError
                        _googleSignInFallbackIntentEvents.tryEmit(res.intent)
                    }
                    is GoogleInteractiveSignInResult.Cancelled -> {
                        val diag = GoogleAuthDiagnostic(
                            com.example.util.GoogleAuthErrorKind.CANCELLED,
                            res.message
                        )
                        _googleAuthDiagnostic.value = diag
                        onError(res.message)
                        emitMessage("ℹ️ ${res.message}")
                    }
                    is GoogleInteractiveSignInResult.Failed -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(res.error)
                        _googleAuthDiagnostic.value = diag
                        val msg = diag.userMessage
                        onError(msg)
                        if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            emitMessage("ℹ️ ${diag.userMessage}")
                        } else {
                            cloudSyncRepository.reportSyncFailure(msg)
                            emitMessage("⚠️ Google Sign-In مکمل نہ ہو سکا: $msg")
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (!handoffToPicker) {
                    _isGoogleSignInInProgress.value = false
                    endExternalAuthFlow()
                }
            }
        }
    }

    fun toggleAutoDriveSync(enabled: Boolean) {
        val app = getApplication<Application>()
        DeviceRegistrationManager.setAutoDriveSyncEnabled(app, enabled)
        _autoDriveSyncEnabled.value = enabled
        if (enabled) {
            CloudSyncWorker.schedulePeriodicDriveBackup(app)
            autoSyncWakeChannel.trySend(Unit)
        }
    }

    fun restoreMasterFromCloudVault(
        onBackupDownloaded: (fileName: String, json: String) -> Unit
    ) {
        val auth = currentEffectiveAuth()
        if (!auth.isPrimaryAdmin) {
            emitMessage("⛔ لنکڈ ڈیوائس صرف Save-Only کاپی بناتی ہے؛ مکمل Master Restore صرف Original Admin پر دستیاب ہے۔")
            return
        }
        val wsId = auth.workspaceId
        if (wsId.isBlank()) {
            emitMessage("⚠️ پہلے کلاؤڈ اکاؤنٹ منسلک کریں یا Phone/Drive JSON فائل سے Restore کریں۔")
            return
        }
        viewModelScope.launch {
            _isDriveSyncing.value = true
            try {
                val res = cloudSyncRepository.downloadLatestCloudVaultBackup(wsId)
                res.onSuccess { (label, json) ->
                    onBackupDownloaded(label, json)
                }.onFailure { err ->
                    emitMessage("⚠️ Cloud Vault Restore ناکام: ${err.localizedMessage ?: "بیک اپ ابھی دستیاب نہیں"}")
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    private fun markDriveReconnectRequired() {
        val app = getApplication<Application>()
        val msg = "Google Account Reconnection Required"
        DeviceRegistrationManager.setDriveAuthorized(app, false)
        DeviceRegistrationManager.setLastDriveSync(app, 0L, msg)
        _isDriveAuthorized.value = false
        _driveNeedsConsent.value = true
        _lastDriveSyncError.value = msg
    }

    fun dismissDriveErrorNotice() {
        val app = getApplication<Application>()
        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
        _lastDriveSyncError.value = null
        _driveNeedsConsent.value = false
        _googleAuthDiagnostic.value = null
    }

    /**
     * Reconnects Google Drive permission cleanly:
     * 1) Checks live connectivity so tapping while offline never throws a raw API error.
     * 2) Clears any cached broken/insufficient-scope Play Services token before re-requesting consent.
     * 3) If the token still fails with DriveAuthExpiredException (insufficient scope), hands off to
     *    Google Sign-In account reconnect; if Drive API is disabled in Cloud Console, informs clearly
     *    without looping while Cloud Vault & Phone Backups stay active.
     */
    fun reconnectGoogleDrivePermission(
        context: Context,
        onNeedsConsent: (IntentSender) -> Unit
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val hasTransport = checkCurrentConnectivity(app)
            val reachable = if (hasTransport) probeActualInternetReachability() else false
            _isOnline.value = hasTransport
            _internetReachable.value = reachable
            updateConnectivityStatusFromState()
            if (!hasTransport || !reachable) {
                emitMessage("📴 انٹرنیٹ آن کر کے دوبارہ کوشش کریں — آپ کا ڈیٹا لوکل اور کلاؤڈ قطار میں محفوظ ہے")
                return@launch
            }
            _isDriveSyncing.value = true
            try {
                _googleAuthDiagnostic.value = null
                _driveNeedsConsent.value = false
                _lastDriveSyncError.value = null
                DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                DeviceRegistrationManager.setDriveAuthorized(app, false)
                _isDriveAuthorized.value = false
                googleDriveSyncManager.clearCachedDriveToken(app)

                when (val tok = googleDriveSyncManager.requestDriveAccessToken(app)) {
                    is DriveTokenResult.Success -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, true)
                        _isDriveAuthorized.value = true
                        _driveNeedsConsent.value = false
                        val res = uploadToGoogleDriveWithToken(tok.accessToken, notifyUser = true)
                        if (res.isFailure) {
                            val err = res.exceptionOrNull()
                            if (err is DriveAuthExpiredException) {
                                // Play Services returned a token without required Drive scope -> re-auth account cleanly
                                reconnectGoogleAccount(context)
                            }
                        }
                    }
                    is DriveTokenResult.NeedsConsent -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                        _isDriveAuthorized.value = false
                        _driveNeedsConsent.value = true
                        _lastDriveSyncError.value = null
                        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                        beginExternalAuthFlow()
                        onNeedsConsent(tok.intentSender)
                    }
                    is DriveTokenResult.Error -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                        if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            _googleAuthDiagnostic.value = diag
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        } else if (tok.isAuthExpired) {
                            reconnectGoogleAccount(context)
                        } else {
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        }
                        emitMessage("⚠️ ${tok.message}")
                    }
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun backupToGoogleDrive(onNeedsConsent: (IntentSender) -> Unit) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            val hasTransport = checkCurrentConnectivity(app)
            val reachable = if (hasTransport) probeActualInternetReachability() else false
            _isOnline.value = hasTransport
            _internetReachable.value = reachable
            updateConnectivityStatusFromState()
            if (!hasTransport || !reachable) {
                emitMessage("📴 Google Drive بیک اپ کے لیے انٹرنیٹ درکار ہے — مقامی بیک اپ محفوظ ہے")
                return@launch
            }
            _isDriveSyncing.value = true
            try {
                when (val tok = googleDriveSyncManager.requestDriveAccessToken(app)) {
                    is DriveTokenResult.Success -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, true)
                        _driveNeedsConsent.value = false
                        _isDriveAuthorized.value = true
                        uploadToGoogleDriveWithToken(tok.accessToken, notifyUser = true)
                    }
                    is DriveTokenResult.NeedsConsent -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                        _isDriveAuthorized.value = false
                        _driveNeedsConsent.value = true
                        _lastDriveSyncError.value = null
                        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                        beginExternalAuthFlow()
                        onNeedsConsent(tok.intentSender)
                    }
                    is DriveTokenResult.Error -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                        if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            _googleAuthDiagnostic.value = diag
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        } else if (tok.isAuthExpired) {
                            markDriveReconnectRequired()
                            _googleAuthDiagnostic.value = diag
                        } else {
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        }
                        emitMessage("⚠️ Google Drive تک رسائی نہ مل سکی: ${tok.message}")
                    }
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun restoreFromGoogleDrive(
        onNeedsConsent: (IntentSender) -> Unit,
        onBackupDownloaded: (fileName: String, json: String) -> Unit
    ) {
        val auth = currentEffectiveAuth()
        if (!auth.isPrimaryAdmin) {
            emitMessage("⛔ مکمل Master Drive Restore صرف Original Main Admin پر دستیاب ہے۔")
            return
        }
        val app = getApplication<Application>()
        viewModelScope.launch {
            _isDriveSyncing.value = true
            try {
                when (val tok = googleDriveSyncManager.requestDriveAccessToken(app)) {
                    is DriveTokenResult.Success -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, true)
                        _driveNeedsConsent.value = false
                        _isDriveAuthorized.value = true
                        downloadFromGoogleDriveWithToken(tok.accessToken, onBackupDownloaded)
                    }
                    is DriveTokenResult.NeedsConsent -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                        _isDriveAuthorized.value = false
                        _driveNeedsConsent.value = true
                        _lastDriveSyncError.value = null
                        DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
                        beginExternalAuthFlow()
                        onNeedsConsent(tok.intentSender)
                    }
                    is DriveTokenResult.Error -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                        if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            _googleAuthDiagnostic.value = diag
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        } else if (tok.isAuthExpired) {
                            markDriveReconnectRequired()
                            _googleAuthDiagnostic.value = diag
                        } else {
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                        }
                        emitMessage("⚠️ Google Drive تک رسائی نہ مل سکی: ${tok.message}")
                    }
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun handleDriveConsentResult(
        data: Intent?,
        restoreInstead: Boolean,
        onBackupDownloaded: (fileName: String, json: String) -> Unit
    ) {
        val app = getApplication<Application>()
        viewModelScope.launch {
            _isDriveSyncing.value = true
            try {
                when (val tok = googleDriveSyncManager.extractTokenFromActivityResult(app, data)) {
                    is DriveTokenResult.Success -> {
                        DeviceRegistrationManager.setDriveAuthorized(app, true)
                        _driveNeedsConsent.value = false
                        _isDriveAuthorized.value = true
                        _lastDriveSyncError.value = null
                        if (restoreInstead) {
                            downloadFromGoogleDriveWithToken(tok.accessToken, onBackupDownloaded)
                        } else {
                            uploadToGoogleDriveWithToken(tok.accessToken, notifyUser = true)
                        }
                    }
                    is DriveTokenResult.Error -> {
                        val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                        if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            _googleAuthDiagnostic.value = diag
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                            emitMessage("⚠️ ${diag.userMessage}")
                        } else if (tok.isAuthExpired) {
                            markDriveReconnectRequired()
                            _googleAuthDiagnostic.value = diag
                            emitMessage("ℹ️ Google Drive اجازت مکمل نہیں ہوئی (${tok.message})")
                        } else {
                            DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                            _lastDriveSyncError.value = tok.message
                            emitMessage("ℹ️ Google Drive اجازت مکمل نہیں ہوئی (${tok.message})")
                        }
                    }
                    else -> Unit
                }
            } finally {
                _isDriveSyncing.value = false
                endExternalAuthFlow()
            }
        }
    }

    private suspend fun uploadToGoogleDriveWithToken(accessToken: String, notifyUser: Boolean): Result<String> {
        val app = getApplication<Application>()
        val auth = DeviceRegistrationManager.getAuthInfo(app)
        val content = repository.createBackupContent()
        val fp = GoogleDriveSyncManager.computeContentFingerprint(content)
        val rawJson = BackupManager.generateBackupJson(content)
        val wrappedJson = BackupIntegrityHelper.wrapWithIntegrityEnvelope(rawJson)
        val res = googleDriveSyncManager.uploadVersionedVerifiedBackup(
            accessToken = accessToken,
            auth = auth,
            jsonContent = wrappedJson,
            description = GoogleDriveSyncManager.resolveRoleDescription(auth)
        )
        res.onSuccess { fileId ->
            val now = System.currentTimeMillis()
            DeviceRegistrationManager.setDriveAuthorized(app, true)
            DeviceRegistrationManager.setDriveFileId(app, fileId)
            DeviceRegistrationManager.setLastDriveUploadedHash(app, fp)
            DeviceRegistrationManager.setLastDriveSync(app, now, null)
            _isDriveAuthorized.value = true
            _driveNeedsConsent.value = false
            _lastDriveSyncTime.value = now
            _lastDriveSyncError.value = null
            if (notifyUser) {
                emitMessage("✅ Google Drive (${auth.registeredGmail.ifBlank { "Gmail" }}) پر بیک اپ محفوظ ہو گیا!")
            }
        }.onFailure { err ->
            when (err) {
                is DriveAuthExpiredException -> {
                    googleDriveSyncManager.clearCachedDriveToken(app, accessToken)
                    markDriveReconnectRequired()
                    if (notifyUser) {
                        emitMessage("🔐 Google Drive اجازت کی تجدید ضروری ہے — براہ کرم Google اکاؤنٹ دوبارہ منسلک کریں")
                    }
                }
                is DriveApiDisabledException -> {
                    DeviceRegistrationManager.setDriveAuthorized(app, false)
                    val cleanMsg = err.localizedMessage
                        ?: "Google Drive API is not enabled in Cloud Console yet — Cloud Vault & Phone Backups are active."
                    DeviceRegistrationManager.setLastDriveSync(app, 0L, cleanMsg)
                    _isDriveAuthorized.value = false
                    _driveNeedsConsent.value = false
                    _lastDriveSyncError.value = cleanMsg
                    if (notifyUser) {
                        emitMessage("ℹ️ $cleanMsg")
                    }
                }
                else -> {
                    val rawMsg = err.localizedMessage ?: "Google Drive backup failed"
                    val cleanMsg = if (rawMsg.contains("{\"error\"")) {
                        GoogleDriveSyncManager.parseDriveHttpError(403, rawMsg.substringAfter(":", rawMsg)).message
                            ?: "Google Drive permission check required"
                    } else {
                        rawMsg
                    }
                    if (cleanMsg.contains("403") || cleanMsg.contains("quota", ignoreCase = true)) {
                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                        _isDriveAuthorized.value = false
                    }
                    DeviceRegistrationManager.setLastDriveSync(app, 0L, cleanMsg)
                    _lastDriveSyncError.value = cleanMsg
                    if (notifyUser) {
                        emitMessage("⚠️ Google Drive اپ لوڈ: $cleanMsg")
                    }
                }
            }
        }
        return res
    }

    private suspend fun downloadFromGoogleDriveWithToken(
        accessToken: String,
        onBackupDownloaded: (fileName: String, json: String) -> Unit
    ) {
        val res = googleDriveSyncManager.findAndDownloadLatestMasterBackup(accessToken)
        res.onSuccess { (fileName, json) ->
            onBackupDownloaded(fileName, json)
        }.onFailure { err ->
            if (err is DriveAuthExpiredException) {
                markDriveReconnectRequired()
            } else {
                val msg = err.localizedMessage ?: "Google Drive restore failed"
                _lastDriveSyncError.value = msg
            }
            emitMessage("⚠️ Google Drive Restore ناکام: ${err.localizedMessage}")
        }
    }

    private suspend fun performUnifiedSyncStep(
        forceCloudVaultUpload: Boolean,
        isManual: Boolean
    ): Boolean = syncMutex.withLock {
        val app = getApplication<Application>()
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        if (user?.email?.isNotBlank() == true) {
            DeviceRegistrationManager.setRegisteredGmail(app, user.email!!)
            refreshDeviceAuthState()
        }

        // Auto-complete local business registration if user signed in via Google/Email before onboarding finished
        if (user != null && !DeviceRegistrationManager.getAuthInfo(app).isRegistered) {
            val biz = activeBusiness.value
            val s = settings.value
            DeviceRegistrationManager.registerPrimaryDevice(
                context = app,
                phone = biz.phone.ifBlank { s.phone },
                ownerName = biz.ownerName.ifBlank { s.ownerName }.ifBlank { user.displayName ?: "Owner" },
                businessName = biz.name.ifBlank { s.shopName }.ifBlank { "IPKbizpro" },
                ownerUid = user.uid,
                registeredGmail = user.email ?: ""
            )
            refreshDeviceAuthState()
        }

        val auth = DeviceRegistrationManager.getAuthInfo(app)
        var firestoreOk = true
        var vaultOk = true
        var wsId = auth.workspaceId
        var ownWsId = auth.ownWorkspaceId.ifBlank { if (auth.isPrimaryAdmin) wsId else "" }

        scheduleRollingPublicBackup()

        // Step A: Attempt Cloud Two-Way Sync if online & signed in
        if (_isOnline.value && user != null && auth.isRegistered) {
            if ((auth.isPrimaryAdmin || auth.hasOwnMainAccount) && ownWsId.isBlank()) {
                val ownBiz = repository.getAllBusinessesSnapshot().firstOrNull {
                    !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, auth)
                }
                val effOwnAuth = DeviceRegistrationManager.effectiveAuthForBusiness(ownBiz, auth, app)
                val res = cloudSyncRepository.ensureAdminWorkspace(
                    user = user,
                    phone = effOwnAuth.phoneNumber,
                    ownerName = effOwnAuth.ownerName,
                    businessName = ownBiz?.name?.ifBlank { effOwnAuth.businessName } ?: effOwnAuth.businessName,
                    deviceId = effOwnAuth.deviceId,
                    deviceName = effOwnAuth.deviceName
                )
                ownWsId = res.getOrNull() ?: ""
                if (auth.isPrimaryAdmin && ownWsId.isNotBlank()) {
                    wsId = ownWsId
                }
                refreshDeviceAuthState()
            }
            val linkedWsId = wsId.takeIf { it.isNotBlank() && it != ownWsId }.orEmpty()
            val primaryListenerWs = linkedWsId.ifBlank { ownWsId }
            if (primaryListenerWs.isNotBlank() && !cloudSyncRepository.hasActiveListeners()) {
                attachRealtimeListeners(primaryListenerWs, user, ownWsId)
            }
            if (linkedWsId.isNotBlank() || ownWsId.isNotBlank()) {
                repository.autoResolveSafeConflicts(currentEffectiveAuth().isPrimaryAdmin)
                repository.resetAllFailedToPending()

                var linkedOk = true
                if (linkedWsId.isNotBlank()) {
                    linkedOk = cloudSyncRepository.pushPendingChanges(
                        workspaceId = linkedWsId,
                        currentUid = user.uid,
                        forceSecondaryMode = true
                    )
                    if (isManual || !auth.isPrimaryAdmin) {
                        cloudSyncRepository.pullAllWorkspaceCollections(linkedWsId, user.uid)
                    }
                }

                var ownOk = true
                if (ownWsId.isNotBlank()) {
                    ownOk = cloudSyncRepository.pushPendingChanges(
                        workspaceId = ownWsId,
                        currentUid = user.uid,
                        forceSecondaryMode = false
                    )
                    if (isManual || DeviceRegistrationManager.getLinkedDevicesForWorkspace(app, ownWsId).size > 1) {
                        cloudSyncRepository.pullAllWorkspaceCollections(ownWsId, user.uid)
                    }
                }

                firestoreOk = linkedOk && ownOk
                if (firestoreOk && pendingSyncCount.value == 0) {
                    cloudSyncRepository.markSyncedIfClean()
                }
            } else {
                firestoreOk = false
                if (cloudSyncRepository.syncState.value != CloudSyncState.OFFLINE &&
                    cloudSyncRepository.syncError.value.isNullOrBlank()
                ) {
                    cloudSyncRepository.reportSyncFailure("Cloud workspace not ready yet")
                }
            }
        } else if (!_isOnline.value) {
            cloudSyncRepository.markOffline()
            firestoreOk = false
        } else if (user == null) {
            cloudSyncRepository.markLocalOnly()
            firestoreOk = true
        } else if (isManual && pendingSyncCount.value > 0) {
            firestoreOk = false
            cloudSyncRepository.reportSyncFailure("Please complete business setup first to enable Cloud Sync.")
        }

        val isOfflineAfterStepA = !_isOnline.value ||
            cloudSyncRepository.syncState.value == CloudSyncState.OFFLINE

        if (isOfflineAfterStepA) {
            _internetReachable.value = false
            _isDriveSyncing.value = false
            cloudSyncRepository.markOffline()
            runOfflineLanFallbackAndUpdateStatus(isManual = isManual)
            return@withLock false
        }

        if (firestoreOk) {
            _internetReachable.value = true
            _offlineFallbackBanner.value = null
        }

        val vaultWsId = ownWsId.ifBlank { if (auth.canWriteData) wsId else "" }
        val vaultAuth = if (ownWsId.isNotBlank()) {
            val ownBiz = repository.getAllBusinessesSnapshot().firstOrNull {
                !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, auth)
            }
            DeviceRegistrationManager.effectiveAuthForBusiness(ownBiz, auth, app)
        } else {
            auth
        }

        // 2. Zero-OAuth Cloud Vault Snapshot Backup (Gmail/Email-tagged inside Firestore — bounded with timeout & REST fallback)
        if (user != null && auth.isRegistered && vaultWsId.isNotBlank() && vaultAuth.canWriteData &&
            (_autoDriveSyncEnabled.value || forceCloudVaultUpload)
        ) {
            _isDriveSyncing.value = true
            try {
                val content = repository.createBackupContent()
                val uploadRes = cloudSyncRepository.uploadCloudVaultBackup(
                    workspaceId = vaultWsId,
                    currentUid = user.uid,
                    auth = vaultAuth,
                    content = content,
                    forceUpload = forceCloudVaultUpload
                )
                uploadRes.onSuccess {
                    _internetReachable.value = true
                    val vaultTs = syncMetaPrefs.getLong("vault_backup_ts", System.currentTimeMillis())
                    _lastCloudVaultSyncTime.value = vaultTs
                    _cloudVaultError.value = null
                    vaultOk = true
                }.onFailure { err ->
                    val msg = err.localizedMessage ?: "Cloud Vault upload failed"
                    _cloudVaultError.value = msg
                    vaultOk = false
                }
                // 3. Server Escrow Fallback Vault sync (Email-keyed recovery vault)
                val emailForEscrow = user.email?.takeIf { it.isNotBlank() } ?: vaultAuth.registeredGmail
                if (emailForEscrow.isNotBlank()) {
                    val escrowRes = cloudSyncRepository.uploadEscrowRecoveryVault(
                        ownerGmail = emailForEscrow,
                        workspaceId = vaultWsId,
                        businessName = vaultAuth.businessName.ifBlank { activeBusiness.value.name },
                        content = content
                    )
                    if (escrowRes.isSuccess) {
                        val ts = System.currentTimeMillis()
                        syncMetaPrefs.edit().putLong("escrow_vault_ts", ts).apply()
                        _lastEscrowSyncTime.value = ts
                    }
                }
                // 4. Optional Google Drive v3 backup (never blocks Cloud Vault / Escrow success)
                if (DeviceRegistrationManager.isDriveAuthorized(app) &&
                    !_driveNeedsConsent.value &&
                    !CloudSyncErrorClassifier.isNonRetryableErrorMessage(_lastDriveSyncError.value) &&
                    _googleAuthDiagnostic.value?.kind != com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK
                ) {
                    try {
                        val fp = GoogleDriveSyncManager.computeContentFingerprint(content)
                        val driveHashChanged = fp != DeviceRegistrationManager.getLastDriveUploadedHash(app)
                        if (forceCloudVaultUpload || driveHashChanged || DeviceRegistrationManager.getLastDriveSyncTime(app) == 0L) {
                            when (val tok = googleDriveSyncManager.requestDriveAccessToken(app)) {
                                is DriveTokenResult.Success -> {
                                    _driveNeedsConsent.value = false
                                    _isDriveAuthorized.value = true
                                    DeviceRegistrationManager.setDriveAuthorized(app, true)
                                    if (forceCloudVaultUpload || driveHashChanged || DeviceRegistrationManager.getLastDriveSyncTime(app) == 0L) {
                                        uploadToGoogleDriveWithToken(tok.accessToken, notifyUser = false)
                                    }
                                }
                                is DriveTokenResult.NeedsConsent -> {
                                    DeviceRegistrationManager.setDriveAuthorized(app, false)
                                    _isDriveAuthorized.value = false
                                    _driveNeedsConsent.value = true
                                    _lastDriveSyncError.value = null
                                }
                                is DriveTokenResult.Error -> {
                                    val diag = GoogleAuthHelper.diagnoseAuthError(IllegalStateException(tok.message))
                                    if (diag.kind == com.example.util.GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                                        _isDriveAuthorized.value = false
                                        DeviceRegistrationManager.setLastDriveSync(app, 0L, tok.message)
                                        _lastDriveSyncError.value = tok.message
                                    } else if (tok.isAuthExpired) {
                                        markDriveReconnectRequired()
                                    }
                                }
                            }
                        }
                    } catch (e: DriveAuthExpiredException) {
                        googleDriveSyncManager.clearCachedDriveToken(app)
                        markDriveReconnectRequired()
                    } catch (e: DriveApiDisabledException) {
                        DeviceRegistrationManager.setDriveAuthorized(app, false)
                        _isDriveAuthorized.value = false
                        _driveNeedsConsent.value = false
                        val msg = e.localizedMessage
                            ?: "Google Drive API is not enabled in Cloud Console yet — Cloud Vault & Phone Backups are active."
                        DeviceRegistrationManager.setLastDriveSync(app, 0L, msg)
                        _lastDriveSyncError.value = msg
                    } catch (_: Exception) {
                        // Drive sync stays non-fatal alongside Cloud Vault & Firestore
                    }
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }

        return@withLock firestoreOk && (!forceCloudVaultUpload || vaultOk)
    }

    fun forceManualSyncNow() {
        val app = getApplication<Application>()
        val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        viewModelScope.launch {
            scheduleRollingPublicBackup()
            val hasTransport = checkCurrentConnectivity(app)
            val reachableNow = if (hasTransport) probeActualInternetReachability() else false
            _isOnline.value = hasTransport
            _internetReachable.value = reachableNow
            updateConnectivityStatusFromState()
            if (!hasTransport || !reachableNow || currentUser == null) {
                if (!hasTransport || !reachableNow) {
                    cloudSyncRepository.markOffline()
                } else {
                    cloudSyncRepository.markLocalOnly()
                }
                val fallback = runOfflineLanFallbackAndUpdateStatus(isManual = true)
                val msg = if (currentUser == null && hasTransport && reachableNow) {
                    "ℹ️ Free Local Mode فعال ہے • مقامی بیک اپ Download/IPKBIZPRO میں محفوظ ہے (کلاؤڈ بیک اپ کے لیے نیچے Google یا Email سے لاگ ان کریں)"
                } else {
                    "📴 ${fallback.headline} • مقامی بیک اپ Download/IPKBIZPRO میں محفوظ ہے"
                }
                emitMessage(msg)
                return@launch
            }

            val ok = performUnifiedSyncStep(forceCloudVaultUpload = true, isManual = true)
            CloudSyncWorker.enqueueImmediateOnNetwork(getApplication())
            autoSyncWakeChannel.trySend(Unit)
            val stateAfter = cloudSyncRepository.syncState.value
            val fallbackMsg = _offlineFallbackBanner.value
            val err = _cloudVaultError.value ?: cloudSyncRepository.syncError.value ?: _lastDriveSyncError.value
            emitMessage(
                when {
                    ok -> "✅ کلاؤڈ ریکارڈز، کلاؤڈ والٹ اور فون بیک اپ کامیابی سے محفوظ ہو گئے!"
                    stateAfter == CloudSyncState.OFFLINE && !fallbackMsg.isNullOrBlank() -> "📴 $fallbackMsg"
                    else -> "⚠️ سنک مکمل نہ ہو سکا: ${err ?: "دوبارہ کوشش ہو گی"}"
                }
            )
        }
    }

    fun retryFailedSync() {
        clearSyncErrorsAndRetry()
    }

    fun clearSyncErrorsAndRetry() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            cloudSyncRepository.clearSyncError()
            _cloudVaultError.value = null
            _lastDriveSyncError.value = null
            _googleAuthDiagnostic.value = null
            DeviceRegistrationManager.setLastDriveSync(app, 0L, null)
            repository.resetAllFailedToPending()
            val onlineNow = checkCurrentConnectivity(app)
            _isOnline.value = onlineNow
            _internetReachable.value = if (onlineNow) probeActualInternetReachability() else false
            updateConnectivityStatusFromState()
            forceManualSyncNow()
        }
    }

    fun resolveConflictKeepLocal(conflictId: Long) {
        viewModelScope.launch {
            repository.resolveConflictKeepLocal(conflictId)
            emitMessage("✅ آپ کی مقامی تبدیلی برقرار رکھی گئی اور کلاؤڈ پر بھیجی جا رہی ہے")
            triggerCloudPush()
        }
    }

    fun resolveConflictUseCloud(conflictId: Long) {
        viewModelScope.launch {
            repository.resolveConflictUseCloud(conflictId)
            emitMessage("☁️ کلاؤڈ کا تازہ ریکارڈ قبول کر لیا گیا")
        }
    }

    private val _activeShareableOtp = MutableStateFlow<CloudSyncRepository.ShareableInviteResult?>(null)
    val activeShareableOtp: StateFlow<CloudSyncRepository.ShareableInviteResult?> = _activeShareableOtp.asStateFlow()

    private val _isGeneratingOnlineInvite = MutableStateFlow(false)
    val isGeneratingOnlineInvite: StateFlow<Boolean> = _isGeneratingOnlineInvite.asStateFlow()

    private val _isOnlineInviteCloudVerified = MutableStateFlow(false)
    val isOnlineInviteCloudVerified: StateFlow<Boolean> = _isOnlineInviteCloudVerified.asStateFlow()

    private val _onlineInviteError = MutableStateFlow<String?>(null)
    val onlineInviteError: StateFlow<String?> = _onlineInviteError.asStateFlow()

    private val _pairingUiStatus = MutableStateFlow<PairingUiStatus>(PairingUiStatus.Idle)
    val pairingUiStatus: StateFlow<PairingUiStatus> = _pairingUiStatus.asStateFlow()

    @Volatile
    private var activeOtpWasCloudBacked: Boolean = false

    fun canManageActiveBusiness(): Boolean =
        DeviceRegistrationManager.canDeviceManageBusiness(activeBusiness.value, currentEffectiveAuth())

    fun ensureMultiDeviceInviteReady(permissionMode: String) {
        val activeBiz = activeBusiness.value
        val auth = currentEffectiveAuth(activeBiz)
        if (!DeviceRegistrationManager.canDeviceManageBusiness(activeBiz, auth)) return
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val current = _activeShareableOtp.value
        val now = System.currentTimeMillis()
        val needCloudUpgrade = user != null && _isOnline.value && !activeOtpWasCloudBacked
        val isReusable = current != null &&
            current.grantedPermission == permissionMode &&
            (current.expiresAtMillis - now) > 60_000L &&
            current.useCount < current.maxUses &&
            !needCloudUpgrade
        if (!isReusable && !_isGeneratingOnlineInvite.value && _isOnline.value && user != null) {
            generateShareableLinkOtp(permissionMode)
        }
    }

    fun generateShareableLinkOtp(permissionMode: String) {
        val activeBiz = activeBusiness.value
        val rawAuth = _deviceAuthInfo.value
        val auth = currentEffectiveAuth(activeBiz)
        if (!DeviceRegistrationManager.canDeviceManageBusiness(activeBiz, auth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن / بنانے والا ہی لنک OTP بنا سکتا ہے")
            return
        }
        _activeQrPermission.value = permissionMode
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }

        viewModelScope.launch {
            _isGeneratingOnlineInvite.value = true
            _onlineInviteError.value = null
            _pairingUiStatus.value = PairingUiStatus.Generating
            try {
                if (user == null) {
                    activeOtpWasCloudBacked = false
                    _isOnlineInviteCloudVerified.value = false
                    _activeShareableOtp.value = null
                    _activeQrInviteToken.value = null
                    val msg = "آن لائن QR/OTP بنانے کے لیے پہلے Google Sign-In فعال کریں۔"
                    _onlineInviteError.value = msg
                    _pairingUiStatus.value = PairingUiStatus.Error(msg)
                    return@launch
                }

                val hasNet = checkCurrentConnectivity(getApplication()) && probeActualInternetReachability()
                _isOnline.value = checkCurrentConnectivity(getApplication())
                _internetReachable.value = hasNet
                updateConnectivityStatusFromState()
                if (!hasNet) {
                    activeOtpWasCloudBacked = false
                    _isOnlineInviteCloudVerified.value = false
                    _activeShareableOtp.value = null
                    _activeQrInviteToken.value = null
                    val msg = "انٹرنیٹ کام نہیں کر رہا — آن لائن OTP کے بجائے آف لائن SMS یا Same Wi-Fi QR استعمال کریں۔"
                    _onlineInviteError.value = msg
                    _pairingUiStatus.value = PairingUiStatus.InternetRequired(msg)
                    return@launch
                }

                var wsId = rawAuth.ownWorkspaceId.ifBlank { auth.workspaceId }
                if (wsId.isBlank() || wsId.length < 6 || !cloudSyncRepository.isWorkspaceVerifiedOnServer(wsId)) {
                    val ensureRes = cloudSyncRepository.ensureAdminWorkspace(
                        user = user,
                        phone = auth.phoneNumber,
                        ownerName = auth.ownerName,
                        businessName = activeBiz.name.ifBlank { auth.businessName },
                        deviceId = rawAuth.ownDeviceId.ifBlank { auth.deviceId },
                        deviceName = auth.deviceName
                    )
                    wsId = ensureRes.getOrNull() ?: ""
                    refreshDeviceAuthState()
                    if (wsId.isBlank()) {
                        val rawErr = ensureRes.exceptionOrNull()
                        val errTxt = rawErr?.let {
                            CloudSyncErrorClassifier.classify(it).userFriendlyMessage
                        } ?: "کلاؤڈ ورک اسپیس تیار نہیں ہو سکی"
                        activeOtpWasCloudBacked = false
                        _isOnlineInviteCloudVerified.value = false
                        _activeShareableOtp.value = null
                        _activeQrInviteToken.value = null
                        _onlineInviteError.value = errTxt
                        _pairingUiStatus.value = PairingUiStatus.Error(errTxt)
                        emitMessage("⚠️ آن لائن کوڈ بناتے وقت خرابی: $errTxt")
                        return@launch
                    }
                }

                var res = cloudSyncRepository.createShareableLinkOtp(
                    workspaceId = wsId,
                    adminUid = user.uid,
                    businessName = activeBiz.name,
                    grantedPermission = permissionMode,
                    maxUses = 50,
                    businessSyncId = activeBiz.syncId,
                    user = user
                )
                if (res.isFailure) {
                    val firstErr = res.exceptionOrNull()
                    if (firstErr != null && (!cloudSyncRepository.isWorkspaceVerifiedOnServer(wsId) ||
                            CloudSyncErrorClassifier.isAuthExpiredException(firstErr) ||
                            (firstErr.message ?: "").contains("PERMISSION_DENIED", ignoreCase = true))
                    ) {
                        try {
                            withTimeoutOrNull(4_000L) {
                                user.getIdToken(true).await()
                            }
                        } catch (_: Exception) {
                        }
                        val healedWsId = cloudSyncRepository.ensureAdminWorkspace(
                            user = user,
                            phone = auth.phoneNumber,
                            ownerName = auth.ownerName,
                            businessName = activeBiz.name.ifBlank { auth.businessName },
                            deviceId = rawAuth.ownDeviceId.ifBlank { auth.deviceId },
                            deviceName = auth.deviceName
                        ).getOrNull()
                        refreshDeviceAuthState()
                        if (!healedWsId.isNullOrBlank()) {
                            wsId = healedWsId
                            res = cloudSyncRepository.createShareableLinkOtp(
                                workspaceId = wsId,
                                adminUid = user.uid,
                                businessName = activeBiz.name,
                                grantedPermission = permissionMode,
                                maxUses = 50,
                                businessSyncId = activeBiz.syncId,
                                user = user
                            )
                        }
                    }
                }

                res.onSuccess { invite ->
                    activeOtpWasCloudBacked = true
                    _isOnlineInviteCloudVerified.value = true
                    _onlineInviteError.value = null
                    _activeShareableOtp.value = invite
                    _activeQrInviteToken.value = invite.qrPayload
                    _pairingUiStatus.value = PairingUiStatus.OnlineVerified(
                        "آن لائن کلاؤڈ کوڈ تصدیق شدہ ہے (${invite.otpCode})"
                    )
                    refreshDeviceAuthState()
                }.onFailure { err ->
                    val errTxt = CloudSyncErrorClassifier.classify(err).userFriendlyMessage
                    activeOtpWasCloudBacked = false
                    _isOnlineInviteCloudVerified.value = false
                    _activeShareableOtp.value = null
                    _activeQrInviteToken.value = null
                    _onlineInviteError.value = errTxt
                    _pairingUiStatus.value = PairingUiStatus.Error(errTxt)
                    emitMessage("⚠️ آن لائن کوڈ بناتے وقت خرابی: $errTxt")
                }
            } finally {
                _isGeneratingOnlineInvite.value = false
            }
        }
    }

    private suspend fun switchToNewlyLinkedBusiness(businessSyncId: String, fallbackName: String) {
        val refreshedAuth = DeviceRegistrationManager.getAuthInfo(getApplication())
        val all = repository.getAllBusinessesSnapshot().filter { !it.isDeleted && !it.isArchived }
        val target = when {
            businessSyncId.isNotBlank() -> all.firstOrNull { it.syncId == businessSyncId }
            else -> all.firstOrNull { !DeviceRegistrationManager.canDeviceManageBusiness(it, refreshedAuth) }
                ?: all.firstOrNull { fallbackName.isNotBlank() && it.name.equals(fallbackName, ignoreCase = true) }
        }
        if (target != null && target.id != _activeBusinessId.value) {
            switchBusiness(target.id)
        }
    }

    fun linkDeviceWithDirectOtp(
        enteredOtpOrToken: String,
        deviceName: String,
        staffUserName: String = "",
        onResult: (Result<String>) -> Unit
    ) {
        val code = enteredOtpOrToken.trim()
        if (code.isBlank()) {
            onResult(Result.failure(IllegalArgumentException("برائے مہربانی 6 ہندسوں کا OTP یا QR کوڈ درج کریں")))
            return
        }
        val stripped = code.removePrefix("IPKQR|").removePrefix("link_").trim()
        val ownActiveOtp = _activeShareableOtp.value?.otpCode?.trim().orEmpty()
        val ownActiveQr = _activeQrInviteToken.value?.trim().orEmpty()
        if ((ownActiveOtp.isNotBlank() && stripped == ownActiveOtp) ||
            (ownActiveQr.isNotBlank() && code == ownActiveQr)
        ) {
            onResult(Result.failure(IllegalStateException("Self-pairing blocked: آپ اپنا ہی بنایا ہوا QR یا OTP کوڈ اسی ڈیوائس پر استعمال نہیں کر سکتے۔")))
            return
        }
        val cleanStaff = staffUserName.trim()
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val cloudReq = _remotePairingSession.value
        viewModelScope.launch {
            var cloudFailure: Throwable? = null
            if (user != null) {
                val cloudRes = if (cloudReq != null && code.length == 6 && code.all { it.isDigit() }) {
                    val tryDirect = cloudSyncRepository.redeemInviteToken(code, user, deviceName, cleanStaff)
                    if (tryDirect.isSuccess) tryDirect
                    else cloudSyncRepository.completeRemoteOtpPairing(cloudReq.requestId, code, user, deviceName)
                } else {
                    cloudSyncRepository.redeemInviteToken(code, user, deviceName, cleanStaff)
                }
                if (cloudRes.isSuccess) {
                    val info = cloudRes.getOrThrow()
                    if (cleanStaff.isNotBlank()) {
                        DeviceRegistrationManager.setRegisteredUserName(getApplication(), cleanStaff)
                    }
                    _remotePairingSession.value = null
                    cloudSyncRepository.clearStaleCache()
                    if (!_deviceAuthInfo.value.hasOwnMainAccount) {
                        repository.prepareSecondaryDeviceForSharedWorkspace(info.businessName)
                    }
                    cloudSyncRepository.syncInitialLinkedWorkspaceBackup(info.workspaceId, user.uid)
                    scheduleRollingPublicBackup()
                    refreshDeviceAuthState()
                    startCloudSessionIfReady(user)
                    switchToNewlyLinkedBusiness(info.businessSyncId, info.businessName)
                    onResult(Result.success("✅ '${info.businessName}' سے کامیابی سے لنک اور ابتدائی بیک اپ سنک ہو گیا!"))
                    return@launch
                } else {
                    cloudFailure = cloudRes.exceptionOrNull()
                }
            }
            // Local / SMS OTP verification fallback ONLY when an actual local pending pairing request exists
            val hasPendingLocalReq = DeviceRegistrationManager.getPendingPairingRequest(getApplication()) != null
            val cloudMsg = cloudFailure?.message.orEmpty()
            val localOk = if (hasPendingLocalReq && !cloudMsg.contains("Self-pairing", ignoreCase = true)) {
                verifyAndLinkSecondaryDevice(
                    phoneNumber = _deviceAuthInfo.value.phoneNumber,
                    enteredOtp = stripped,
                    deviceName = deviceName
                )
            } else {
                false
            }
            if (localOk) {
                if (cleanStaff.isNotBlank()) {
                    DeviceRegistrationManager.setRegisteredUserName(getApplication(), cleanStaff)
                    refreshDeviceAuthState()
                }
                onResult(Result.success("✅ ڈیوائس لنک ہو گئی!"))
            } else {
                val hint = when {
                    cloudFailure != null -> cloudFailure.localizedMessage
                        ?: "غلط یا پرانا OTP کوڈ۔ نیا آن لائن کوڈ مین موبائل سے حاصل کریں۔"
                    user == null -> "کوڈ غلط ہے یا انٹرنیٹ لنکنگ کے لیے Google Sign-In کریں۔"
                    else -> "غلط یا پرانا OTP کوڈ۔ نیا کوڈ مین موبائل سے حاصل کریں۔"
                }
                onResult(Result.failure(IllegalStateException(hint)))
            }
        }
    }

    fun generateQrInvite(permissionMode: String) {
        generateShareableLinkOtp(permissionMode)
    }

    fun redeemQrInvite(
        rawQrOrToken: String,
        deviceName: String,
        staffUserName: String = "",
        onResult: (Result<RedeemedInviteInfo>) -> Unit
    ) {
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (user == null) {
            onResult(Result.failure(IllegalStateException("QR لنکنگ کے لیے پہلے Sign in with Google کریں")))
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.redeemInviteToken(rawQrOrToken, user, deviceName, staffUserName)
            res.onSuccess { info ->
                cloudSyncRepository.clearStaleCache()
                if (!_deviceAuthInfo.value.hasOwnMainAccount) {
                    repository.prepareSecondaryDeviceForSharedWorkspace(info.businessName)
                }
                cloudSyncRepository.syncInitialLinkedWorkspaceBackup(info.workspaceId, user.uid)
                scheduleRollingPublicBackup()
                refreshDeviceAuthState()
                startCloudSessionIfReady(user)
                switchToNewlyLinkedBusiness(info.businessSyncId, info.businessName)
            }
            onResult(res)
        }
    }

    fun requestRemoteOtpPairing(
        adminPhone: String,
        deviceName: String,
        onResult: (Result<PairingRequest>) -> Unit
    ) {
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (user == null) {
            onResult(Result.failure(IllegalStateException("انٹرنیٹ OTP لنکنگ کے لیے پہلے Sign in with Google کریں")))
            return
        }
        val devId = DeviceRegistrationManager.getOrCreateDeviceId(getApplication())
        viewModelScope.launch {
            val res = cloudSyncRepository.createRemotePairingRequest(
                adminPhone = adminPhone,
                requesterUser = user,
                deviceName = deviceName,
                deviceId = devId
            )
            res.onSuccess { req ->
                _remotePairingSession.value = req
            }
            onResult(res)
        }
    }

    fun verifyRemoteOtpAndLink(
        requestId: String,
        enteredOtp: String,
        deviceName: String,
        onResult: (Result<RedeemedInviteInfo>) -> Unit
    ) {
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        }
        if (user == null) {
            onResult(Result.failure(IllegalStateException("پہلے Sign in with Google کریں")))
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.completeRemoteOtpPairing(requestId, enteredOtp, user, deviceName)
            res.onSuccess { info ->
                _remotePairingSession.value = null
                cloudSyncRepository.clearStaleCache()
                if (!_deviceAuthInfo.value.hasOwnMainAccount) {
                    repository.prepareSecondaryDeviceForSharedWorkspace(info.businessName)
                }
                cloudSyncRepository.syncInitialLinkedWorkspaceBackup(info.workspaceId, user.uid)
                scheduleRollingPublicBackup()
                refreshDeviceAuthState()
                startCloudSessionIfReady(user)
                switchToNewlyLinkedBusiness(info.businessSyncId, info.businessName)
            }
            onResult(res)
        }
    }

    fun approveIncomingCloudPairing(
        request: PairingRequest,
        permissionMode: String
    ) {
        val rawAuth = _deviceAuthInfo.value
        val currentDevId = rawAuth.deviceId.trim()
        val ownDevId = rawAuth.ownDeviceId.trim()
        if (request.requesterDeviceId.isNotBlank() &&
            (request.requesterDeviceId.trim() == currentDevId ||
                (ownDevId.isNotBlank() && request.requesterDeviceId.trim() == ownDevId))
        ) {
            emitMessage("⛔ Self-pairing blocked: آپ اپنی ہی ڈیوائس کی درخواست منظور نہیں کر سکتے۔")
            return
        }
        val user = try {
            Firebase.auth.currentUser
        } catch (_: Exception) {
            null
        } ?: return
        val ownBiz = allBusinesses.value.firstOrNull {
            !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, rawAuth)
        } ?: activeBusiness.value
        viewModelScope.launch {
            val res = cloudSyncRepository.approvePairingRequestWithOtp(
                request = request,
                adminUid = user.uid,
                businessName = ownBiz.name,
                grantedPermission = permissionMode,
                businessSyncId = ownBiz.syncId
            )
            res.onSuccess { otp ->
                _approvedOtpToDisplay.value = Pair(request.copy(grantedPermission = permissionMode), otp)
                emitMessage("✅ OTP ($otp) تیار ہے! یہ کوڈ دوسری ڈیوائس پر درج کریں۔")
            }.onFailure { err ->
                emitMessage("منظوری میں خرابی: ${err.localizedMessage}")
            }
        }
    }

    fun rejectIncomingCloudPairing(request: PairingRequest) {
        viewModelScope.launch {
            cloudSyncRepository.rejectRemotePairingRequest(request.workspaceId, request.requestId)
            emitMessage("❌ ڈیوائس لنک کی درخواست مسترد کر دی گئی")
        }
    }

    fun toggleLinkedDevicePermission(device: LinkedDeviceInfo, newPermissionMode: String) {
        val effAuth = currentEffectiveAuth()
        if (!DeviceRegistrationManager.canDeviceManageBusiness(activeBusiness.value, effAuth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن ہی ڈیوائس کی اجازت بدل سکتا ہے")
            return
        }
        val wsId = effAuth.workspaceId
        if (wsId.isBlank()) {
            DeviceRegistrationManager.updateLinkedDevicePermission(getApplication(), device.deviceId, newPermissionMode)
            refreshDeviceAuthState()
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.updateLinkedDevicePermission(wsId, device, newPermissionMode)
            res.onSuccess {
                refreshDeviceAuthState()
                val label = if (newPermissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only" else "Read & Write (Full)"
                emitMessage("🔐 '${device.deviceName}' اب $label ہے")
            }.onFailure { err ->
                emitMessage("تبدیلی میں خرابی: ${err.localizedMessage}")
            }
        }
    }

    fun toggleLinkedDeviceRestorePermission(device: LinkedDeviceInfo, allowRestore: Boolean) {
        val effAuth = currentEffectiveAuth()
        if (!DeviceRegistrationManager.canDeviceManageBusiness(activeBusiness.value, effAuth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن ہی Recycle Bin Restore کی اجازت دے سکتا ہے")
            return
        }
        if (device.permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY && allowRestore) {
            emitMessage("⚠️ Restore اجازت کے لیے پہلے ڈیوائس کو Read & Write پر سیٹ کریں")
            return
        }
        val wsId = effAuth.workspaceId
        if (wsId.isBlank()) {
            DeviceRegistrationManager.updateLinkedDeviceRestorePermission(getApplication(), device.deviceId, allowRestore)
            refreshDeviceAuthState()
            emitMessage(
                if (allowRestore) "♻️ '${device.deviceName}' اب ڈیلیٹ شدہ ریکارڈ واپس لا سکتی ہے"
                else "🔒 '${device.deviceName}' سے Restore اجازت ہٹا دی گئی"
            )
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.updateLinkedDeviceRestorePermission(wsId, device, allowRestore)
            res.onSuccess {
                refreshDeviceAuthState()
                emitMessage(
                    if (allowRestore) "♻️ '${device.deviceName}' اب ڈیلیٹ شدہ ریکارڈ واپس لا سکتی ہے"
                    else "🔒 '${device.deviceName}' سے Restore اجازت ہٹا دی گئی"
                )
            }.onFailure { err ->
                emitMessage("تبدیلی میں خرابی: ${err.localizedMessage}")
            }
        }
    }

    fun toggleLinkedDevicePermanentDeletePermission(device: LinkedDeviceInfo, allowPermanentDelete: Boolean) {
        val effAuth = currentEffectiveAuth()
        if (!DeviceRegistrationManager.canDeviceManageBusiness(activeBusiness.value, effAuth)) {
            emitMessage("⛔ صرف اس کاروبار کا مین ایڈمن ہی مستقل ڈیلیٹ (Permanent Delete) کی اجازت دے سکتا ہے")
            return
        }
        if (device.permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY && allowPermanentDelete) {
            emitMessage("⚠️ Permanent Delete اجازت کے لیے پہلے ڈیوائس کو Read & Write پر سیٹ کریں")
            return
        }
        val wsId = effAuth.workspaceId
        if (wsId.isBlank()) {
            DeviceRegistrationManager.updateLinkedDevicePermanentDeletePermission(getApplication(), device.deviceId, allowPermanentDelete)
            refreshDeviceAuthState()
            emitMessage(
                if (allowPermanentDelete) "🗑 '${device.deviceName}' اب Recycle Bin سے مستقل ڈیلیٹ کر سکتی ہے"
                else "🔒 '${device.deviceName}' سے مستقل ڈیلیٹ کی اجازت ہٹا دی گئی"
            )
            return
        }
        viewModelScope.launch {
            val res = cloudSyncRepository.updateLinkedDevicePermanentDeletePermission(wsId, device, allowPermanentDelete)
            res.onSuccess {
                refreshDeviceAuthState()
                emitMessage(
                    if (allowPermanentDelete) "🗑 '${device.deviceName}' اب Recycle Bin سے مستقل ڈیلیٹ کر سکتی ہے"
                    else "🔒 '${device.deviceName}' سے مستقل ڈیلیٹ کی اجازت ہٹا دی گئی"
                )
            }.onFailure { err ->
                emitMessage("تبدیلی میں خرابی: ${err.localizedMessage}")
            }
        }
    }

    fun registerPrimaryDevice(
        phoneNumber: String,
        ownerName: String,
        businessName: String,
        registeredGmail: String = ""
    ): Boolean {
        val app = getApplication<Application>()
        val firebaseUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val resolvedGmail = registeredGmail.trim().ifBlank { firebaseUser?.email ?: "" }
        val auth = DeviceRegistrationManager.registerPrimaryDevice(
            context = app,
            phone = phoneNumber,
            ownerName = ownerName,
            businessName = businessName,
            ownerUid = firebaseUser?.uid ?: "",
            registeredGmail = resolvedGmail
        )
        _deviceAuthInfo.value = auth
        _linkedDevices.value = DeviceRegistrationManager.getLinkedDevices(app)

        viewModelScope.launch {
            val curr = activeBusiness.value
            val uid = firebaseUser?.uid ?: ""
            repository.updateBusiness(
                business = curr.copy(
                    name = businessName.trim().ifEmpty { curr.name },
                    ownerName = ownerName.trim().ifEmpty { curr.ownerName },
                    phone = phoneNumber.trim().ifEmpty { curr.phone }
                ),
                auth = _deviceAuthInfo.value,
                userId = uid
            )
            if (firebaseUser != null) {
                if (!firebaseUser.isEmailVerified) {
                    runCatching { firebaseUser.sendEmailVerification() }
                }
                startCloudSessionIfReady(firebaseUser)
            }
        }
        return true
    }

    fun updateCurrentUserName(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        DeviceRegistrationManager.setRegisteredUserName(getApplication(), clean)
        refreshDeviceAuthState()
        emitMessage("✅ صارف کا نام '$clean' محفوظ ہو گیا (ہر انٹری اور ڈیلیٹ کے ساتھ آئے گا)")
        triggerCloudPush()
    }

    fun recoverAccountWithGmail(
        context: Context,
        enteredPhone: String = "",
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val signInRes = GoogleAuthHelper.signInWithGoogleCredentialManager(context)
                val user = signInRes.getOrElse { err ->
                    onResult(Result.failure(err))
                    return@launch
                }
                DeviceRegistrationManager.setFreeLocalModePreferred(getApplication(), false)
                val wsId = cloudSyncRepository.findWorkspaceForRecovery(user, enteredPhone).getOrNull()
                if (wsId.isNullOrBlank()) {
                    // Automatic Server Escrow Recovery Vault fallback when standard workspace lookup is empty
                    val email = user.email ?: ""
                    if (email.isNotBlank()) {
                        val escrowRes = cloudSyncRepository.downloadEscrowRecoveryVault(email)
                        val escrowJson = escrowRes.getOrNull()?.second
                        if (!escrowJson.isNullOrBlank()) {
                            val parsed = BackupManager.parseBackupJson(escrowJson)
                            syncMutex.withLock {
                                repository.restoreFromBackup(parsed, clearExisting = false)
                                refreshAutoBackupState()
                            }
                            refreshDeviceAuthState()
                            startCloudSessionIfReady(user)
                            val msg = "✅ Server Escrow Vault (${EscrowVaultHelper.maskEmail(email)}) سے تمام ریکارڈز بغیر ڈبلنگ بحال ہو گئے!"
                            emitMessage(msg)
                            onResult(Result.success(msg))
                            return@launch
                        }
                    }
                    onResult(
                        Result.failure(
                            IllegalStateException("اس Gmail (${user.email ?: ""}) پر کوئی کلاؤڈ اکاؤنٹ یا بیک اپ نہیں ملا۔")
                        )
                    )
                    return@launch
                }
                val mergedCount = mergeAllCloudBackupsIntoLocal(wsId)
                repository.cleanupLegacySeedTestData()
                refreshDeviceAuthState()
                startCloudSessionIfReady(user)
                val msg = if (mergedCount > 0) {
                    "✅ Gmail (${user.email}) سے اکاؤنٹ اور $mergedCount بیک اپس بغیر ڈبلنگ بحال ہو گئے!"
                } else {
                    "✅ Gmail (${user.email}) سے اکاؤنٹ بحال ہو گیا! کلاؤڈ ریکارڈز اب سنک ہو رہے ہیں۔"
                }
                emitMessage(msg)
                onResult(Result.success(msg))
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun tryAutoRecoverWorkspaceOnSignIn(user: FirebaseUser) {
        if (_deviceAuthInfo.value.isRegistered) return
        // Do not auto-recover/overwrite when user is explicitly linking a secondary Counter Device on Tab 2
        if (_currentOnboardingTab.value == 2) return
        if (!checkCurrentConnectivity(getApplication()) && !_isOnline.value) return
        if (autoRecoveryAttemptedUid == user.uid) return
        autoRecoveryAttemptedUid = user.uid
        viewModelScope.launch {
            try {
                DeviceRegistrationManager.setFreeLocalModePreferred(getApplication(), false)
                val wsId = cloudSyncRepository.findWorkspaceForRecovery(user, "").getOrNull()
                if (!wsId.isNullOrBlank()) {
                    val merged = mergeAllCloudBackupsIntoLocal(wsId)
                    repository.cleanupLegacySeedTestData()
                    refreshDeviceAuthState()
                    startCloudSessionIfReady(user)
                    if (merged > 0) {
                        emitMessage("✅ Gmail (${user.email ?: ""}) سے آپ کا مستقل اکاؤنٹ اور ریکارڈ خودکار بحال ہو گئے!")
                    }
                    return@launch
                }
                val email = user.email?.trim().orEmpty()
                if (email.isNotBlank()) {
                    val escrowJson = cloudSyncRepository.downloadEscrowRecoveryVault(email).getOrNull()?.second
                    if (!escrowJson.isNullOrBlank()) {
                        val parsed = BackupManager.parseBackupJson(escrowJson)
                        syncMutex.withLock {
                            repository.restoreFromBackup(parsed, clearExisting = false)
                            repository.cleanupLegacySeedTestData()
                            refreshAutoBackupState()
                        }
                        val biz = repository.getAllBusinessesSnapshot().firstOrNull { !it.isDeleted }
                        val s = repository.settings.first()
                        DeviceRegistrationManager.registerPrimaryDevice(
                            context = getApplication(),
                            phone = biz?.phone?.ifBlank { null } ?: s?.phone ?: "",
                            ownerName = biz?.ownerName?.ifBlank { null } ?: s?.ownerName ?: (user.displayName ?: "Owner"),
                            businessName = biz?.name?.ifBlank { null } ?: s?.shopName ?: "IPKbizpro",
                            ownerUid = user.uid,
                            registeredGmail = email
                        )
                        refreshDeviceAuthState()
                        startCloudSessionIfReady(user)
                        emitMessage("✅ Escrow Vault (${EscrowVaultHelper.maskEmail(email)}) سے تمام ریکارڈ خودکار بحال ہو گئے!")
                    }
                }
            } catch (_: Exception) {
                autoRecoveryAttemptedUid = null
            }
        }
    }

    private suspend fun mergeAllCloudBackupsIntoLocal(wsId: String): Int {
        val backupsRes = cloudSyncRepository.downloadAndMergeAllWorkspaceBackups(wsId)
        val backups = backupsRes.getOrNull().orEmpty()
        if (backups.isEmpty()) return 0
        var mergedCount = 0
        syncMutex.withLock {
            for ((_, json) in backups) {
                try {
                    val content = BackupManager.parseBackupJson(json)
                    repository.restoreFromBackup(content, clearExisting = false)
                    mergedCount++
                } catch (_: Exception) {
                }
            }
            val restoredBusinesses = repository.allBusinesses.first()
            val editor = bizPrefs.edit().putBoolean("initial_seed_done", true)
            restoredBusinesses.forEach { biz ->
                val bizProducts = repository.getProductsIncludingDeletedForBusiness(biz.id)
                if (bizProducts.isNotEmpty()) {
                    val trade = BusinessStockCatalog.detectBusinessTrade(biz.name, biz.businessType)
                    editor.putString("trade_stock_sig_${biz.id}", trade.name)
                }
            }
            editor.apply()

            val activeExists = restoredBusinesses.any { it.id == _activeBusinessId.value }
            if (!activeExists && restoredBusinesses.isNotEmpty()) {
                val nextId = restoredBusinesses.first().id
                _activeBusinessId.value = nextId
                bizPrefs.edit().putLong("active_business_id", nextId).apply()
            }
            refreshAutoBackupState()
        }
        return mergedCount
    }

    fun loginExistingAccount(phoneNumber: String): Boolean {
        val app = getApplication<Application>()
        val firebaseUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val auth = DeviceRegistrationManager.loginExistingAccount(
            context = app,
            phone = phoneNumber,
            ownerUid = firebaseUser?.uid ?: "",
            registeredGmail = firebaseUser?.email ?: ""
        )
        _deviceAuthInfo.value = auth
        _linkedDevices.value = DeviceRegistrationManager.getLinkedDevices(app)
        if (firebaseUser != null) {
            if (_isOnline.value) {
                viewModelScope.launch {
                    val recoveredWsId = cloudSyncRepository.findWorkspaceForRecovery(firebaseUser, phoneNumber).getOrNull()
                    if (!recoveredWsId.isNullOrBlank()) {
                        val merged = mergeAllCloudBackupsIntoLocal(recoveredWsId)
                        refreshDeviceAuthState()
                        startCloudSessionIfReady(firebaseUser)
                        if (merged > 0) {
                            emitMessage("✅ تمام $merged کلاؤڈ/Gmail بیک اپس بغیر ڈبلنگ بحال ہو گئے!")
                        }
                    } else {
                        startCloudSessionIfReady(firebaseUser)
                    }
                }
            } else {
                startCloudSessionIfReady(firebaseUser)
            }
        }
        return true
    }

    fun verifyOfflineSmsOtpAndLink(
        mainPhone: String,
        reqCode: String,
        enteredOtp: String,
        deviceName: String,
        staffUserName: String
    ): Result<String> {
        val app = getApplication<Application>()
        val currentAuth = _deviceAuthInfo.value
        val ownBiz = allBusinesses.value.firstOrNull {
            !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, currentAuth)
        }
        val effOwnPhone = DeviceRegistrationManager.effectiveAuthForBusiness(ownBiz, currentAuth, app).phoneNumber
        if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = currentAuth,
                targetPhoneNumber = mainPhone,
                ownActivePhoneFallback = effOwnPhone.ifBlank { ownBiz?.phone.orEmpty() }
            )
        ) {
            return Result.failure(
                IllegalStateException("Self-pairing blocked: آپ اپنے ہی Main Admin نمبر پر 2nd device کوڈ منظور نہیں کر سکتے۔")
            )
        }
        val ver = when (
            val outcome = OfflineSmsPairingCodec.verifyOfflineApprovalWithGuard(
                context = app,
                mainPhone = mainPhone,
                requestCode = reqCode,
                enteredOtp = enteredOtp
            )
        ) {
            is OfflineVerificationOutcome.Success -> outcome.permissionMode
            is OfflineVerificationOutcome.Invalid -> {
                return Result.failure(
                    IllegalArgumentException(
                        "غلط SMS منظوری OTP کوڈ۔ دوبارہ چیک کریں (${outcome.attemptsRemaining} کوششیں باقی)۔"
                    )
                )
            }
            is OfflineVerificationOutcome.Cooldown -> {
                return Result.failure(
                    IllegalStateException("زیادہ غلط کوششیں — براہ کرم ${outcome.remainingSeconds} سیکنڈ بعد دوبارہ کوشش کریں۔")
                )
            }
            OfflineVerificationOutcome.Expired -> {
                return Result.failure(
                    IllegalStateException("یہ Request Code کی مدت (30 منٹ) ختم ہو گئی ہے۔ نیا کوڈ بنائیں۔")
                )
            }
            OfflineVerificationOutcome.AlreadyUsed -> {
                return Result.failure(
                    IllegalStateException("یہ آف لائن OTP پہلے ہی استعمال ہو چکا ہے (Replay Blocked)۔ نیا کوڈ بنائیں۔")
                )
            }
        }
        val firebaseUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val cleanDevName = deviceName.trim().ifBlank { "Counter Phone" }
        val cleanStaff = staffUserName.trim().ifBlank { cleanDevName }
        val hadOwnMain = currentAuth.hasOwnMainAccount || currentAuth.isPrimaryAdmin
        val ownDevId = currentAuth.ownDeviceId.ifBlank { currentAuth.deviceId }
        val targetWorkspaceForLink = if (hadOwnMain) "" else currentAuth.workspaceId
        val auth = DeviceRegistrationManager.registerSecondaryDevice(
            context = app,
            phone = mainPhone.trim(),
            deviceName = cleanDevName,
            ownerName = "Counter Staff",
            businessName = "Linked Business",
            workspaceId = targetWorkspaceForLink,
            permissionMode = ver,
            registeredGmail = firebaseUser?.email ?: "",
            staffUserName = cleanStaff
        )
        val cloudReadyNow = firebaseUser != null && _isOnline.value && _internetReachable.value && auth.workspaceId.isNotBlank()
        DeviceRegistrationManager.setPendingCloudVerification(app, !cloudReadyNow)
        DeviceRegistrationManager.setRegisteredUserName(app, cleanStaff)
        _deviceAuthInfo.value = DeviceRegistrationManager.getAuthInfo(app)
        viewModelScope.launch {
            if (hadOwnMain) {
                repository.stampOwnBusinessesWithDeviceId(
                    ownDeviceId = ownDevId,
                    excludedSyncIds = _deviceAuthInfo.value.linkedBusinessSyncIds
                )
            } else {
                repository.prepareSecondaryDeviceForSharedWorkspace()
            }
        }
        refreshDeviceAuthState()
        if (cloudReadyNow) {
            startCloudSessionIfReady(firebaseUser)
        }
        val accessLabel = if (ver == DeviceAuthInfo.PERMISSION_READ_ONLY) "Read-Only" else "Read & Write"
        return if (cloudReadyNow) {
            Result.success("✅ آف لائن SMS تصدیق مکمل! یہ موبائل '$accessLabel' رسائی کے ساتھ لنک ہو گیا ہے۔")
        } else {
            _pairingUiStatus.value = PairingUiStatus.ApprovedOfflineAwaitingVerification(
                "Approved Offline – Awaiting Online Verification"
            )
            Result.success("✅ Approved Offline ($accessLabel) – Awaiting Online Verification: انٹرنیٹ آتے ہی کلاؤڈ اکاؤنٹ خودکار تصدیق ہو گا۔")
        }
    }

    fun requestLinkSecondaryDevice(
        phoneNumber: String,
        deviceName: String
    ): PairingRequest? {
        val app = getApplication<Application>()
        val currentAuth = _deviceAuthInfo.value
        val ownBiz = allBusinesses.value.firstOrNull {
            !it.isDeleted && DeviceRegistrationManager.canDeviceManageBusiness(it, currentAuth)
        }
        val effOwnPhone = DeviceRegistrationManager.effectiveAuthForBusiness(ownBiz, currentAuth, app).phoneNumber
        if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = currentAuth,
                targetPhoneNumber = phoneNumber,
                ownActivePhoneFallback = effOwnPhone
            )
        ) {
            emitMessage("⛔ Self-pairing blocked: آپ اپنے ہی Main Admin نمبر پر لنک درخواست نہیں بھیج سکتے۔")
            return null
        }
        val request = DeviceRegistrationManager.createPairingRequest(app, deviceName, phoneNumber)
        _pendingPairingRequest.value = request
        _pairingOtpResult.value = request.otpCode
        return request
    }

    fun verifyAndLinkSecondaryDevice(
        phoneNumber: String,
        enteredOtp: String,
        deviceName: String
    ): Boolean {
        val app = getApplication<Application>()
        val currentAuth = _deviceAuthInfo.value
        val cleanOtp = enteredOtp.trim()
        if (cleanOtp.length != 6 || !cleanOtp.all { it.isDigit() }) {
            return false
        }
        val pending = DeviceRegistrationManager.getPendingPairingRequest(app) ?: return false
        val ownDevId = currentAuth.ownDeviceId.ifBlank { currentAuth.deviceId }
        val isSelfRequest = pending.requesterDeviceId.isNotBlank() &&
            (pending.requesterDeviceId == currentAuth.deviceId || pending.requesterDeviceId == ownDevId)
        if (isSelfRequest) {
            emitMessage("⛔ Self-pairing blocked: آپ اپنی ہی ڈیوائس کی درخواست پر خود کو لنک نہیں کر سکتے۔")
            return false
        }
        val isOtpValid = pending.status != PairingRequest.STATUS_REJECTED &&
            pending.otpCode == cleanOtp

        if (isOtpValid) {
            val perm = pending.grantedPermission
            val hadOwnMain = currentAuth.hasOwnMainAccount || currentAuth.isPrimaryAdmin
            val targetWs = if (hadOwnMain) "" else currentAuth.workspaceId
            val auth = DeviceRegistrationManager.registerSecondaryDevice(
                context = app,
                phone = phoneNumber,
                deviceName = deviceName,
                ownerName = "Counter Staff",
                businessName = "Linked Business",
                workspaceId = targetWs,
                permissionMode = perm
            )
            _deviceAuthInfo.value = auth
            if (hadOwnMain) {
                viewModelScope.launch {
                    repository.stampOwnBusinessesWithDeviceId(
                        ownDeviceId = ownDevId,
                        excludedSyncIds = _deviceAuthInfo.value.linkedBusinessSyncIds
                    )
                }
            }
            refreshDeviceAuthState()
            return true
        }
        return false
    }

    fun approveIncomingPairingRequest(
        requestId: String,
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ): Boolean {
        val app = getApplication<Application>()
        val success = DeviceRegistrationManager.approvePairingRequest(app, requestId, permissionMode)
        refreshDeviceAuthState()
        return success
    }

    fun rejectIncomingPairingRequest(requestId: String = "") {
        val app = getApplication<Application>()
        DeviceRegistrationManager.rejectPairingRequest(app)
        refreshDeviceAuthState()
    }

    fun addLinkedDeviceDirectly(
        name: String,
        role: String,
        phone: String,
        permissionMode: String = DeviceAuthInfo.PERMISSION_READ_WRITE
    ) {
        val app = getApplication<Application>()
        val effAuth = currentEffectiveAuth()
        val newDevice = LinkedDeviceInfo(
            deviceId = "dev-" + java.util.UUID.randomUUID().toString().take(6),
            deviceName = name.trim().ifEmpty { "Counter Device" },
            deviceRole = role.trim().ifEmpty { "Cashier / Counter Staff" },
            phoneNumber = phone.trim().ifEmpty { effAuth.phoneNumber },
            linkedAt = System.currentTimeMillis(),
            lastActive = System.currentTimeMillis(),
            isCurrentDevice = false,
            model = "Linked Android Mobile",
            permissionMode = permissionMode
        )
        DeviceRegistrationManager.addLinkedDevice(app, newDevice, effAuth.workspaceId)
        refreshDeviceAuthState()
    }

    fun unlinkDevice(deviceId: String = "") {
        val app = getApplication<Application>()
        if (deviceId.isEmpty()) {
            cloudSyncRepository.stopAllListeners()
            DeviceRegistrationManager.clearRegistration(app)
            refreshDeviceAuthState()
        } else {
            val wsId = currentEffectiveAuth().workspaceId
            val dev = _linkedDevices.value.find { it.deviceId == deviceId }
            if (wsId.isNotBlank() && dev != null) {
                viewModelScope.launch {
                    cloudSyncRepository.removeLinkedDeviceFromCloud(wsId, dev)
                    refreshDeviceAuthState()
                }
            } else {
                DeviceRegistrationManager.removeLinkedDevice(app, deviceId, wsId)
                refreshDeviceAuthState()
            }
        }
    }

    @Deprecated("Removed test self-request trigger — real requests arrive from remote devices or Wi-Fi LAN only.")
    fun simulateIncomingDeviceLinkRequest() {
        // Intentionally disabled to prevent fake self-pairing alerts.
    }

    fun completeWifiLanLink(
        grant: WifiPairingManager.LinkGrantPayload,
        localDeviceName: String,
        staffUserName: String = "",
        onDone: (Result<String>) -> Unit
    ) {
        val cleanName = localDeviceName.trim().ifBlank { "Counter Phone" }
        val cleanStaff = staffUserName.trim().ifBlank { cleanName }
        val currentAuthPre = DeviceRegistrationManager.getAuthInfo(getApplication())
        if (DeviceRegistrationManager.shouldBlockAsTrueSelfPairing(
                currentAuth = currentAuthPre,
                targetWorkspaceId = grant.workspaceId,
                targetAdminDeviceId = grant.senderDeviceId
            )
        ) {
            onDone(Result.failure(IllegalStateException("Self-pairing blocked: آپ اپنے ہی ڈیوائس یا اپنے Main Admin اکاؤنٹ کا بارکوڈ اسکین نہیں کر سکتے۔")))
            return
        }
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        viewModelScope.launch {
            try {
                val hadOwnMain = _deviceAuthInfo.value.hasOwnMainAccount || _deviceAuthInfo.value.isPrimaryAdmin
                val ownDevId = _deviceAuthInfo.value.ownDeviceId.ifBlank { _deviceAuthInfo.value.deviceId }
                if (hadOwnMain) {
                    repository.stampOwnBusinessesWithDeviceId(
                        ownDeviceId = ownDevId,
                        excludedSyncIds = _deviceAuthInfo.value.linkedBusinessSyncIds
                    )
                }
                if (user != null && grant.cloudInviteToken.isNotBlank()) {
                    val cloudRes = cloudSyncRepository.redeemInviteToken(grant.cloudInviteToken, user, cleanName, cleanStaff)
                    if (cloudRes.isSuccess) {
                        val info = cloudRes.getOrThrow()
                        cloudSyncRepository.clearStaleCache()
                        if (grant.businessSyncId.isNotBlank()) {
                            DeviceRegistrationManager.addLinkedBusinessSyncId(getApplication(), grant.businessSyncId)
                            DeviceRegistrationManager.recordLinkedBusinessWorkspace(
                                getApplication(),
                                grant.businessSyncId,
                                info.workspaceId,
                                grant.ownerName
                            )
                        }
                        if (!hadOwnMain) {
                            repository.prepareSecondaryDeviceForSharedWorkspace(info.businessName)
                        }
                        cloudSyncRepository.syncInitialLinkedWorkspaceBackup(info.workspaceId, user.uid)
                        scheduleRollingPublicBackup()
                        refreshDeviceAuthState()
                        startCloudSessionIfReady(user)
                        switchToNewlyLinkedBusiness(grant.businessSyncId.ifBlank { info.businessSyncId }, info.businessName)
                        onDone(Result.success("✅ Wi-Fi & Cloud سے '${info.businessName}' پر لنک اور بیک اپ سنک ہو گیا!"))
                        return@launch
                    }
                }
                val app = getApplication<Application>()
                DeviceRegistrationManager.registerSecondaryDevice(
                    context = app,
                    phone = grant.ownerPhone,
                    deviceName = cleanName,
                    ownerName = grant.ownerName.ifBlank { "Staff" },
                    businessName = grant.businessName.ifBlank { "IPKbizpro" },
                    workspaceId = grant.workspaceId,
                    permissionMode = grant.permissionMode,
                    staffUserName = cleanStaff,
                    linkedBusinessSyncId = grant.businessSyncId
                )
                if (grant.businessSyncId.isNotBlank()) {
                    DeviceRegistrationManager.recordLinkedBusinessWorkspace(
                        app,
                        grant.businessSyncId,
                        grant.workspaceId,
                        grant.ownerName
                    )
                }
                if (!hadOwnMain) {
                    repository.prepareSecondaryDeviceForSharedWorkspace(grant.businessName)
                }
                scheduleRollingPublicBackup()
                refreshDeviceAuthState()
                if (user != null && grant.workspaceId.isNotBlank()) {
                    cloudSyncRepository.clearStaleCache()
                    cloudSyncRepository.syncInitialLinkedWorkspaceBackup(grant.workspaceId, user.uid)
                    startCloudSessionIfReady(user)
                }
                switchToNewlyLinkedBusiness(grant.businessSyncId, grant.businessName)
                emitMessage("✅ '${grant.businessName}' سے Wi-Fi بارکوڈ کے ذریعے لنک مکمل ہو گیا!")
                onDone(Result.success("✅ '${grant.businessName}' سے کامیابی سے لنک ہو گیا!"))
            } catch (e: Exception) {
                onDone(Result.failure(e))
            }
        }
    }

    fun recordScannedLanDevice(deviceName: String, permissionMode: String) {
        val cleanName = deviceName.trim().ifBlank { "Counter Phone" }
        val effAuth = currentEffectiveAuth()
        addLinkedDeviceDirectly(
            name = cleanName,
            role = if (permissionMode == DeviceAuthInfo.PERMISSION_READ_ONLY) "Viewer (Read-Only)" else "Counter Staff (Read & Write)",
            phone = effAuth.phoneNumber,
            permissionMode = permissionMode
        )
        emitMessage("✅ '$cleanName' بارکوڈ اسکین کر کے لنک ہو گیا!")
    }

    fun resetDeviceRegistrationForTesting() {
        val app = getApplication<Application>()
        cloudSyncRepository.stopAllListeners()
        DeviceRegistrationManager.clearRegistration(app)
        refreshDeviceAuthState()
    }

    // =========================================================================
    // APP LOCK (4-DIGIT PIN + BIOMETRIC + AUTO-LOCK TIMEOUT)
    // =========================================================================
    fun unlockWithPin(pin: String): Boolean {
        val ok = AppLockManager.verifyPin(getApplication(), pin)
        if (ok) {
            _isAppLocked.value = false
            AppLockManager.recordUnlocked(getApplication())
        }
        return ok
    }

    fun unlockWithBiometric() {
        _isAppLocked.value = false
        AppLockManager.recordUnlocked(getApplication())
    }

    fun enablePinLock(newPin: String): Boolean {
        val ok = AppLockManager.setPin(getApplication(), newPin)
        if (ok) {
            _appLockConfig.value = AppLockManager.getConfig(getApplication())
            AppLockManager.recordUnlocked(getApplication())
            _isAppLocked.value = false
            emitMessage("🔐 App Lock PIN فعال ہو گیا!")
        } else {
            emitMessage("⚠️ براہ کرم 4 ہندسوں کا PIN درج کریں")
        }
        return ok
    }

    fun disableAppLock() {
        AppLockManager.disableLock(getApplication())
        _appLockConfig.value = AppLockManager.getConfig(getApplication())
        _isAppLocked.value = false
        emitMessage("🔓 App Lock بند کر دیا گیا")
    }

    fun setBiometricEnabled(enabled: Boolean) {
        AppLockManager.setBiometricEnabled(getApplication(), enabled)
        _appLockConfig.value = AppLockManager.getConfig(getApplication())
    }

    fun setAutoLockTimeout(timeoutMs: Long) {
        AppLockManager.setAutoLockTimeout(getApplication(), timeoutMs)
        _appLockConfig.value = AppLockManager.getConfig(getApplication())
    }

    fun onAppBackgrounded() {
        if (_isGoogleSignInInProgress.value || _isDriveSyncing.value ||
            AppLockManager.shouldSuppressRelockForExternalAuth(externalAuthFlowStartedAtMs)
        ) {
            return
        }
        if (_appLockConfig.value.isEnabled) {
            AppLockManager.recordBackgroundTimestamp(getApplication())
        }
    }

    fun onAppResumed() {
        val cfg = AppLockManager.getConfig(getApplication())
        _appLockConfig.value = cfg
        if (_isGoogleSignInInProgress.value ||
            AppLockManager.shouldSuppressRelockForExternalAuth(externalAuthFlowStartedAtMs)
        ) {
            AppLockManager.recordUnlocked(getApplication())
            return
        }
        if (AppLockManager.shouldRelockOnResume(getApplication())) {
            _isAppLocked.value = true
        }
    }

    fun recoverPinWithOwnerCheck(enteredIdentity: String, newPin: String): Result<String> {
        val cleanInput = enteredIdentity.trim()
        if (cleanInput.isBlank()) {
            return Result.failure(IllegalArgumentException("براہ کرم رجسٹرڈ Gmail یا موبائل نمبر درج کریں"))
        }
        if (newPin.length != 4 || !newPin.all { it.isDigit() }) {
            return Result.failure(IllegalArgumentException("نیا PIN صرف 4 ہندسوں کا ہونا چاہیے"))
        }
        val auth = _deviceAuthInfo.value
        val regEmail = auth.registeredGmail.ifBlank { try { Firebase.auth.currentUser?.email ?: "" } catch (_: Exception) { "" } }
        val regPhone = auth.phoneNumber.ifBlank { activeBusiness.value.phone }
        val normInput = cleanInput.lowercase()
        val normInputDigits = cleanInput.filter { it.isDigit() }.takeLast(10)
        val regPhoneDigits = regPhone.filter { it.isDigit() }.takeLast(10)

        val emailMatches = regEmail.isNotBlank() && regEmail.trim().lowercase() == normInput
        val phoneMatches = regPhoneDigits.isNotBlank() && normInputDigits.isNotBlank() && regPhoneDigits == normInputDigits
        val fallbackLocalOwner = regEmail.isBlank() && regPhoneDigits.isBlank() && cleanInput.equals(activeBusiness.value.ownerName.trim(), ignoreCase = true)

        if (!emailMatches && !phoneMatches && !fallbackLocalOwner) {
            return Result.failure(IllegalArgumentException("درج کردہ Gmail یا فون نمبر موجودہ اکاؤنٹ سے مطابقت نہیں رکھتا۔"))
        }

        val ok = AppLockManager.setPin(getApplication(), newPin)
        return if (ok) {
            _appLockConfig.value = AppLockManager.getConfig(getApplication())
            _isAppLocked.value = false
            AppLockManager.recordUnlocked(getApplication())
            Result.success("✅ نیا 4 ہندسوں کا PIN محفوظ ہو گیا!")
        } else {
            Result.failure(IllegalStateException("PIN تبدیل نہ ہو سکا"))
        }
    }

    // =========================================================================
    // PUBLIC DOWNLOADS/IPKbizpro EXPORT & SERVER ESCROW RECOVERY VAULT
    // =========================================================================
    fun exportBackupToPublicDownloads(
        businessId: Long? = null,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val json = if (businessId != null) exportSingleBusinessBackupJson(businessId) else exportBackupJson()
                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
                val prefix = if (businessId != null) {
                    val safeName = activeBusiness.value.name.replace(Regex("[^A-Za-z0-9]"), "_").take(14).ifBlank { "Biz" }
                    "IPKbizpro_${safeName}_$stamp.json"
                } else {
                    "IPKbizpro_MasterBackup_$stamp.json"
                }
                val saveResult = withContext(Dispatchers.IO) {
                    BackupManager.saveBackupToPublicDownloads(getApplication(), json, prefix)
                }
                saveResult.onSuccess { savedPath ->
                    refreshPublicDownloadBackups()
                    onResult(Result.success(savedPath))
                    emitMessage("✅ بیک اپ محفوظ ہو گیا: $savedPath")
                }.onFailure { err ->
                    onResult(Result.failure(err))
                    emitMessage("⚠️ Downloads میں بیک اپ محفوظ نہ ہو سکا: ${err.localizedMessage}")
                }
            } catch (e: Exception) {
                onResult(Result.failure(e))
                emitMessage("⚠️ Downloads میں بیک اپ محفوظ نہ ہو سکا: ${e.localizedMessage}")
            }
        }
    }

    fun backupToEscrowVaultNow(onResult: (Result<String>) -> Unit = {}) {
        val user = try { Firebase.auth.currentUser } catch (_: Exception) { null }
        val auth = currentEffectiveAuth()
        val email = user?.email?.takeIf { it.isNotBlank() } ?: auth.registeredGmail
        if (user == null || email.isBlank()) {
            val err = IllegalStateException("پہلے Gmail سائن ان مکمل کریں تاکہ Escrow Vault محفوظ ہو سکے")
            onResult(Result.failure(err))
            emitMessage("⚠️ ${err.message}")
            return
        }
        viewModelScope.launch {
            _isDriveSyncing.value = true
            try {
                val content = repository.createBackupContent()
                val res = cloudSyncRepository.uploadEscrowRecoveryVault(
                    ownerGmail = email,
                    workspaceId = auth.workspaceId,
                    businessName = activeBusiness.value.name,
                    content = content
                )
                res.onSuccess {
                    val ts = System.currentTimeMillis()
                    syncMetaPrefs.edit().putLong("escrow_vault_ts", ts).apply()
                    _lastEscrowSyncTime.value = ts
                    val msg = "✅ Server Escrow Vault (${EscrowVaultHelper.maskEmail(email)}) میں محفوظ ہو گیا!"
                    emitMessage(msg)
                    onResult(Result.success(msg))
                }.onFailure { err ->
                    emitMessage("⚠️ Escrow Vault اپ لوڈ ناکام: ${err.localizedMessage}")
                    onResult(Result.failure(err))
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }

    fun restoreFromEscrowVaultNow(
        context: Context,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            _isDriveSyncing.value = true
            try {
                val existingUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
                val user = existingUser ?: GoogleAuthHelper.signInWithGoogleCredentialManager(context).getOrElse { err ->
                    onResult(Result.failure(err))
                    return@launch
                }
                val email = user.email?.takeIf { it.isNotBlank() } ?: _deviceAuthInfo.value.registeredGmail
                if (email.isBlank()) {
                    onResult(Result.failure(IllegalStateException("Escrow بحالی کے لیے Gmail درکار ہے")))
                    return@launch
                }
                val res = cloudSyncRepository.downloadEscrowRecoveryVault(email)
                res.onSuccess { (_, json) ->
                    val content = BackupManager.parseBackupJson(json)
                    syncMutex.withLock {
                        repository.restoreFromBackup(content, clearExisting = false)
                        refreshAutoBackupState()
                    }
                    refreshDeviceAuthState()
                    startCloudSessionIfReady(user)
                    val msg = "✅ Escrow Vault (${EscrowVaultHelper.maskEmail(email)}) سے تمام ریکارڈز بغیر ڈبلنگ بحال ہو گئے!"
                    emitMessage(msg)
                    onResult(Result.success(msg))
                }.onFailure { err ->
                    emitMessage("⚠️ Escrow Vault دستیاب نہیں: ${err.localizedMessage}")
                    onResult(Result.failure(err))
                }
            } finally {
                _isDriveSyncing.value = false
            }
        }
    }
}
