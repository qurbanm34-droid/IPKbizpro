package com.example.ui.screens

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import com.example.data.BackupManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBusiness
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.DeviceRegistrationManager
import com.example.ui.PairingUiStatus
import com.example.ui.VyaparViewModel
import com.example.ui.components.BarcodeScannerModal
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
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
import com.example.util.OfflineSmsPairingCodec
import com.example.util.QrCodeGenerator
import com.example.util.SmsOtpService
import com.example.util.WifiPairingManager
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DeviceOnboardingScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val initialTab by viewModel.onboardingInitialTab.collectAsStateWithLifecycle()
    val deviceAuth by viewModel.deviceAuth.collectAsStateWithLifecycle()
    val pairingUiStatus by viewModel.pairingUiStatus.collectAsStateWithLifecycle()
    val googleAuthDiagnostic by viewModel.googleAuthDiagnostic.collectAsStateWithLifecycle()
    val isGoogleSigningIn by viewModel.isGoogleSignInInProgress.collectAsStateWithLifecycle()
    val firebaseUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = try { Firebase.auth.currentUser } catch (_: Exception) { null })

    // 0 = Sign Up (New Registration), 1 = Sign In (Existing Account), 2 = Link Existing Device, 3 = Free Offline Mode
    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 3)) }
    LaunchedEffect(initialTab) {
        selectedTab = initialTab.coerceIn(0, 3)
    }
    LaunchedEffect(selectedTab) {
        viewModel.setCurrentOnboardingTab(selectedTab)
    }

    // ---------------------------------------------
    // Tab 1: Sign In / Existing Account State
    // ---------------------------------------------
    var loginPhone by rememberSaveable { mutableStateOf("") }
    var loginOtpInput by rememberSaveable { mutableStateOf("") }
    var isLoginOtpSent by rememberSaveable { mutableStateOf(false) }
    var isLoginSending by remember { mutableStateOf(false) }
    var isGmailRecovering by remember { mutableStateOf(false) }
    var loginResendTimer by remember { mutableIntStateOf(0) }
    var lastLoginSecretOtp by rememberSaveable { mutableStateOf("") }
    var loginLookupError by rememberSaveable { mutableStateOf<String?>(null) }

    val publicDownloadBackups by viewModel.publicDownloadBackups.collectAsStateWithLifecycle()
    var pendingDownloadsRestoreJson by remember { mutableStateOf<String?>(null) }
    var pendingDownloadsRestoreName by remember { mutableStateOf("") }
    var isRestoringDownloads by remember { mutableStateOf(false) }

    val openBackupDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            coroutineScope.launch {
                val content = BackupManager.readFromUri(context, uri)
                if (content != null && content.contains("\"app\"")) {
                    pendingDownloadsRestoreJson = content
                    pendingDownloadsRestoreName = uri.lastPathSegment ?: "IPKBIZPRO_Backup.json"
                } else {
                    Toast.makeText(context, "❌ منتخب فائل درست IPKBIZPRO بیک اپ نہیں ہے۔", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshPublicDownloadBackups()
    }

    LaunchedEffect(loginResendTimer) {
        if (loginResendTimer > 0) {
            delay(1000L)
            loginResendTimer--
        }
    }

    // ---------------------------------------------
    // Tab 0: New Business Registration (Sign Up) State
    // ---------------------------------------------
    var regShopName by rememberSaveable { mutableStateOf("") }
    var regOwnerName by rememberSaveable { mutableStateOf("") }
    var regPhone by rememberSaveable { mutableStateOf("") }
    var regGmail by rememberSaveable { mutableStateOf(firebaseUser?.email ?: "") }
    var regOtpInput by rememberSaveable { mutableStateOf("") }
    var isRegOtpSent by rememberSaveable { mutableStateOf(false) }
    var isRegSending by remember { mutableStateOf(false) }
    var regResendTimer by remember { mutableIntStateOf(0) }
    var lastRegSecretOtp by rememberSaveable { mutableStateOf("") }
    var regDuplicateError by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(firebaseUser?.email, firebaseUser?.displayName) {
        val mail = firebaseUser?.email?.trim().orEmpty()
        if (mail.isNotBlank()) {
            regGmail = mail
        }
        val dName = firebaseUser?.displayName?.trim().orEmpty()
        if (dName.isNotBlank() && regOwnerName.isBlank()) {
            regOwnerName = dName
        }
    }

    LaunchedEffect(regResendTimer) {
        if (regResendTimer > 0) {
            delay(1000L)
            regResendTimer--
        }
    }

    // ---------------------------------------------
    // Tab 2: Link 2nd / 3rd Counter Device State
    // ---------------------------------------------
    var secondaryPhone by rememberSaveable { mutableStateOf("03001234567") }
    var secondaryDeviceName by rememberSaveable { mutableStateOf("Counter Mobile 2") }
    var secondaryUserName by rememberSaveable { mutableStateOf("") }
    var offlineRequestCode by remember {
        mutableStateOf(
            OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(context, secondaryPhone, secondaryDeviceName).requestCode
        )
    }
    var pairingOtpInput by rememberSaveable { mutableStateOf("") }
    var isPairingRequested by rememberSaveable { mutableStateOf(false) }
    var isPairingSending by remember { mutableStateOf(false) }
    var pairingResendTimer by remember { mutableIntStateOf(0) }
    var lastPairingSecretOtp by rememberSaveable { mutableStateOf("") }
    var directPinInput by rememberSaveable { mutableStateOf("") }
    var isConnectingDirectPin by remember { mutableStateOf(false) }
    var useShowBarcodeMode by rememberSaveable { mutableStateOf(false) }
    var showQrScannerModal by remember { mutableStateOf(false) }
    var isConnectingLan by remember { mutableStateOf(false) }
    val newDevLanPin = remember { WifiPairingManager.generateSixDigitPin() }
    var newDevLanPort by remember { mutableIntStateOf(0) }

    LaunchedEffect(secondaryPhone, secondaryDeviceName) {
        offlineRequestCode = OfflineSmsPairingCodec.getOrCreatePersistentRequestCode(
            context, secondaryPhone, secondaryDeviceName
        ).requestCode
    }

    LaunchedEffect(pairingResendTimer) {
        if (pairingResendTimer > 0) {
            delay(1000L)
            pairingResendTimer--
        }
    }

    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(scrollState)
            .padding(20.dp)
            .testTag("device_onboarding_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.height(20.dp))

        // Branding Logo
        Box(
            modifier = Modifier
                .size(72.dp)
                .clip(CircleShape)
                .background(adaptiveBrandContainer()),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Store,
                contentDescription = null,
                tint = adaptiveBrandAccent(),
                modifier = Modifier.size(40.dp)
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = "IPKbizpro",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = adaptiveBrandAccent(),
            textAlign = TextAlign.Center
        )

        Text(
            text = "محفوظ موبائل رجسٹریشن اور آسان ڈیوائس لنکنگ (بغیر نیا اکاؤنٹ بنائے)",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        if (googleAuthDiagnostic != null) {
            val diag = googleAuthDiagnostic!!
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .testTag("onboarding_google_auth_diagnostic_card"),
                shape = RoundedCornerShape(12.dp),
                color = adaptiveDangerContainer(),
                border = BorderStroke(1.dp, adaptiveDangerText().copy(alpha = 0.45f))
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                            "⚠️ Google OAuth Testing Mode / Config Error (403)"
                        } else {
                            "⚠️ Google Account Sign-In Error"
                        },
                        fontSize = 12.sp,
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
                            modifier = Modifier.weight(1f).testTag("onboarding_switch_retry_google_button"),
                            border = BorderStroke(1.dp, adaptiveDangerText()),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Switch / Retry Google", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = adaptiveDangerText())
                        }
                        TextButton(
                            onClick = { viewModel.clearGoogleAuthDiagnostic() },
                            modifier = Modifier.testTag("onboarding_clear_auth_diagnostic_button")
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
                                modifier = Modifier.weight(1.3f).testTag("onboarding_open_oauth_consent_button"),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Open OAuth Consent (PUBLISH APP)", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                            }
                            OutlinedButton(
                                onClick = {
                                    CloudConsoleNavigator.copyText(
                                        context,
                                        CloudConsoleNavigator.buildTesterSetupSummary(context),
                                        "SHA-1 & Console Info"
                                    )
                                },
                                modifier = Modifier.weight(0.7f).testTag("onboarding_copy_sha1_button"),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                            ) {
                                Text("Copy SHA-1", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // Top Navigation Tabs: Unified 4-Tab Onboarding & Auth Hub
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
                        text = "1. Sign Up",
                        fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("tab_new_registration")
            )
            Tab(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                text = {
                    Text(
                        text = "2. Sign In",
                        fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("tab_login")
            )
            Tab(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                text = {
                    Text(
                        text = "3. Link",
                        fontWeight = if (selectedTab == 2) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("tab_link_device")
            )
            Tab(
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                text = {
                    Text(
                        text = "4. Offline",
                        fontWeight = if (selectedTab == 3) FontWeight.Bold else FontWeight.Normal,
                        fontSize = 10.5.sp,
                        maxLines = 1
                    )
                },
                modifier = Modifier.testTag("tab_free_offline")
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        // =========================================================================
        // TAB 1: EXISTING ACCOUNT / SIGN IN (GOOGLE, REGISTERED MOBILE OTP, OFFLINE BACKUP)
        // =========================================================================
        if (selectedTab == 1) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Login, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "موجودہ اکاؤنٹ لاگ ان (Sign In)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Google Account، رجسٹرڈ موبائل OTP یا مقامی بیک اپ سے بحال کریں",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = loginPhone,
                        onValueChange = {
                            loginPhone = it
                            loginLookupError = null
                        },
                        label = { Text("رجسٹرڈ موبائل نمبر (Registered Mobile) *") },
                        placeholder = { Text("0300 1234567") },
                        leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("login_phone_input")
                    )

                    if (!loginLookupError.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("login_lookup_error_card"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveDangerContainer(),
                            border = BorderStroke(1.dp, adaptiveDangerText().copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = loginLookupError!!,
                                    fontSize = 11.5.sp,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = {
                                        regPhone = loginPhone
                                        loginLookupError = null
                                        selectedTab = 0
                                    },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("switch_to_signup_from_login")
                                ) {
                                    Text("نیا اکاؤنٹ بنائیں (Go to Sign Up)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (!isLoginOtpSent) {
                        Button(
                            onClick = {
                                val cleanPhone = loginPhone.trim()
                                if (cleanPhone.length < 10) {
                                    Toast.makeText(context, "براہ کرم درست 11 ہندسوں کا موبائل نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                    return@Button
                                }
                                isLoginSending = true
                                loginLookupError = null
                                coroutineScope.launch {
                                    val check = viewModel.verifyRegisteredMobileForSignIn(cleanPhone)
                                    if (!check.found) {
                                        isLoginSending = false
                                        loginLookupError = check.reason.ifBlank {
                                            "Is mobile number par koi registered account nahi mila. Sign Up tab use karein."
                                        }
                                        return@launch
                                    }
                                    val secretOtp = SmsOtpService.createOtp(cleanPhone)
                                    lastLoginSecretOtp = secretOtp
                                    val res = SmsOtpService.dispatchOtpToSim(context, cleanPhone, secretOtp)
                                    isLoginSending = false
                                    isLoginOtpSent = true
                                    loginResendTimer = 60
                                    Toast.makeText(
                                        context,
                                        res.getOrDefault("✅ OTP کوڈ آپ کے سم کارڈ نمبر پر بھیج دیا گیا ہے! موصول شدہ SMS چیک کریں۔"),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            },
                            enabled = !isLoginSending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("login_send_otp_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                            border = if (LocalIsDarkTheme.current) BorderStroke(1.dp, BrandGoldDark) else null,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isLoginSending) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("اکاؤنٹ چیک اور SMS بھیجا جا رہا ہے...")
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("سم پر OTP کوڈ بھیجیں (Send OTP to SIM)", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        // OTP Input Card - No OTP revealed on screen!
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer()),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Message, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "📩 تصدیقی SMS سم پر روانہ کر دیا گیا ہے:",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveSuccessText()
                                    )
                                }
                                Text(
                                    text = "آپ کے موبائل نمبر ($loginPhone) پر 6 ہندسوں کا OTP میسج بھیجا گیا ہے۔ براہ کرم اپنے موبائل کے SMS ان باکس سے کوڈ دیکھ کر درج کریں۔",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                            }
                        }

                        OutlinedTextField(
                            value = loginOtpInput,
                            onValueChange = { if (it.length <= 6) loginOtpInput = it },
                            label = { Text("6 ہندسوں کا OTP کوڈ درج کریں (Enter OTP) *") },
                            placeholder = { Text("موصول شدہ SMS کوڈ") },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("login_otp_input")
                        )

                        Button(
                            onClick = {
                                val isValid = SmsOtpService.verifyOtp(loginPhone, loginOtpInput)
                                if (isValid) {
                                    viewModel.loginExistingAccount(loginPhone.trim())
                                    Toast.makeText(context, "🎉 لاگ ان کامیاب! IPKbizpro میں خوش آمدید!", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "❌ غلط یا زائد المعیاد OTP کوڈ۔ براہ کرم موصول شدہ SMS چیک کریں یا دوبارہ کوڈ منگوائیں۔", Toast.LENGTH_LONG).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_login_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("تصدیق کریں اور لاگ ان ہوں (Verify & Login)", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    if (loginResendTimer == 0) {
                                        val secretOtp = SmsOtpService.createOtp(loginPhone)
                                        lastLoginSecretOtp = secretOtp
                                        coroutineScope.launch {
                                            SmsOtpService.dispatchOtpToSim(context, loginPhone, secretOtp)
                                            loginResendTimer = 60
                                            Toast.makeText(context, "✅ نیا OTP کوڈ سم پر بھیج دیا گیا ہے!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = loginResendTimer == 0
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (loginResendTimer > 0) "دوبارہ بھیجیں (${loginResendTimer}s)" else "دوبارہ کوڈ بھیجیں (Resend)",
                                    fontSize = 12.sp
                                )
                            }

                            TextButton(
                                onClick = {
                                    SmsOtpService.openSmsMessenger(context, loginPhone, lastLoginSecretOtp)
                                }
                            ) {
                                Text("SMS ایپ کھولیں", fontSize = 12.sp)
                            }
                        }

                        TextButton(
                            onClick = { isLoginOtpSent = false },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("فون نمبر تبدیل کریں")
                        }
                    }

                    HorizontalDivider()

                    // Gmail Verification & Cloud Data Recovery (If SMS not received or after reinstall)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("gmail_recovery_card"),
                        shape = RoundedCornerShape(12.dp),
                        color = adaptiveSuccessContainer(),
                        border = BorderStroke(1.dp, EmeraldProfit.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "📧 اگر SMS نہ ملے: Gmail سے Verify و Recover کریں",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = adaptiveSuccessText()
                            )
                            Text(
                                text = "ایپ ڈیلیٹ ہونے کے بعد بھی اپنا اصل Gmail لاگ ان کریں — مین اور تمام منسلک ڈیوائسز کا پورا ڈیٹا بغیر ڈبلنگ خودکار واپس آ جائے گا۔",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )
                            Button(
                                onClick = {
                                    isGmailRecovering = true
                                    viewModel.recoverAccountWithGmail(context, loginPhone.trim()) { res ->
                                        isGmailRecovering = false
                                        res.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "⚠️ ${err.localizedMessage ?: "Gmail ریکوری مکمل نہ ہو سکی"}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    }
                                },
                                enabled = !isGmailRecovering,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("recover_with_gmail_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isGmailRecovering) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gmail سے ڈیٹا بحال ہو رہا ہے...", color = Color.White, fontWeight = FontWeight.Bold)
                                } else {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Gmail سے Verify و Recover کریں", color = Color.White, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // Offline Download/IPKBIZPRO Auto-Backup Discovery & 1-Tap Account Restore
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_downloads_restore_card"),
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
                        border = BorderStroke(1.dp, adaptiveBrandBorder())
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        Icons.Default.FolderSpecial,
                                        contentDescription = null,
                                        tint = adaptiveBrandAccent(),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "📁 Download/IPKBIZPRO سے بیک اپ بحال کریں",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        color = adaptiveBrandAccent()
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.refreshPublicDownloadBackups() },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Refresh,
                                        contentDescription = "Refresh Downloads backups",
                                        tint = adaptiveBrandAccent(),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            Text(
                                text = "فون کے Download/IPKBIZPRO اور Backup فولڈر میں محفوظ خودکار و دستی بیک اپ بغیر انٹرنیٹ صرف ایک کلک پر بحال کریں۔",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )

                            if (publicDownloadBackups.isEmpty()) {
                                Text(
                                    text = "ابھی Download/IPKBIZPRO میں کوئی خودکار بیک اپ فائل نہیں ملی — نیچے سے فائل خود منتخب کر سکتے ہیں۔",
                                    fontSize = 11.sp,
                                    color = adaptiveSecondaryText()
                                )
                            } else {
                                publicDownloadBackups.take(4).forEachIndexed { idx, entry ->
                                    val formattedDate = remember(entry.lastModifiedMillis) {
                                        if (entry.lastModifiedMillis > 0L) {
                                            SimpleDateFormat("dd-MM-yyyy hh:mm a", Locale.getDefault())
                                                .format(Date(entry.lastModifiedMillis))
                                        } else {
                                            "Saved Backup"
                                        }
                                    }
                                    val sizeKb = (entry.sizeBytes / 1024L).coerceAtLeast(1L)
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.surface
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = entry.displayName,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "$formattedDate • ${sizeKb} KB • ${entry.relativePath}",
                                                    fontSize = 10.sp,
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
                                                        if (json != null && json.contains("\"app\"")) {
                                                            pendingDownloadsRestoreJson = json
                                                            pendingDownloadsRestoreName = entry.displayName
                                                        } else {
                                                            Toast.makeText(
                                                                context,
                                                                "❌ بیک اپ فائل پڑھی نہیں جا سکی۔",
                                                                Toast.LENGTH_LONG
                                                            ).show()
                                                        }
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                                shape = RoundedCornerShape(8.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                modifier = Modifier
                                                    .height(36.dp)
                                                    .testTag("onboarding_restore_entry_$idx")
                                            ) {
                                                Icon(
                                                    Icons.Default.Restore,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Restore", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    openBackupDocLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("onboarding_pick_backup_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("فون اسٹوریج (Downloads/Files) سے فائل چنیں", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        // =========================================================================
        // TAB 0: NEW BUSINESS REGISTRATION (SIGN UP WITH DUPLICATE CHECK & OTP)
        // =========================================================================
        if (selectedTab == 0) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "نیا کاروبار رجسٹر کریں (Sign Up)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "یہ ڈیوائس آپ کے کاروبار کی مین ایڈمن بنے گی",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = regShopName,
                        onValueChange = { regShopName = it },
                        label = { Text("دکان / بزنس کا نام (Business Name) *") },
                        placeholder = { Text("e.g. Al-Noor Traders") },
                        leadingIcon = { Icon(Icons.Default.AddBusiness, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reg_shop_name_input")
                    )

                    OutlinedTextField(
                        value = regOwnerName,
                        onValueChange = { regOwnerName = it },
                        label = { Text("مالک کا نام (Owner Name) *") },
                        placeholder = { Text("e.g. Muhammad Ahmed") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reg_owner_name_input")
                    )

                    OutlinedTextField(
                        value = regPhone,
                        onValueChange = {
                            regPhone = it
                            regDuplicateError = null
                        },
                        label = { Text("موبائل نمبر (Mobile Number) *") },
                        placeholder = { Text("0300 1234567") },
                        leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reg_phone_input")
                    )

                    OutlinedTextField(
                        value = regGmail,
                        onValueChange = {
                            regGmail = it
                            regDuplicateError = null
                        },
                        label = { Text("Gmail (Recovery & Sync) *") },
                        placeholder = { Text("example@gmail.com") },
                        leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("reg_gmail_input")
                    )

                    if (firebaseUser == null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.connectGoogleAccount(context) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.fillMaxWidth().testTag("reg_connect_gmail_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isGoogleSigningIn) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Google Sign-In ہو رہا ہے...", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                } else {
                                    Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Google Account سے آٹو پُر / لنک کریں", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            OutlinedButton(
                                onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = false) },
                                enabled = !isGoogleSigningIn,
                                modifier = Modifier.fillMaxWidth().testTag("reg_google_account_picker_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("Google Account Picker (متبادل لاگ ان)", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("reg_gmail_connected_banner"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveSuccessContainer(),
                            border = BorderStroke(1.dp, EmeraldProfit.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "✅ Gmail Connected: ${firebaseUser?.email ?: regGmail}",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText(),
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(
                                    onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = true) },
                                    enabled = !isGoogleSigningIn,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    modifier = Modifier.testTag("reg_switch_gmail_button")
                                ) {
                                    Text("Switch", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                        if (!firebaseUser!!.isEmailVerified) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = adaptiveWarningContainer()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Gmail تصدیق باقی ہے: ${firebaseUser?.email ?: regGmail}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = adaptiveWarningText(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            firebaseUser?.sendEmailVerification()
                                            Toast.makeText(context, "📧 Email Verification لنک بھیج دیا گیا ہے!", Toast.LENGTH_SHORT).show()
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) {
                                        Text("Send Link", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }

                    if (googleAuthDiagnostic != null) {
                        val diag = googleAuthDiagnostic!!
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("reg_inline_google_diagnostic"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveDangerContainer(),
                            border = BorderStroke(1.dp, adaptiveDangerText().copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = diag.userMessage,
                                    fontSize = 11.sp,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.SemiBold
                                )
                                TextButton(
                                    onClick = { viewModel.clearGoogleAuthDiagnostic() },
                                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                                ) {
                                    Text("Clear Error", fontSize = 11.sp, color = adaptiveDangerText(), fontWeight = FontWeight.Bold)
                                }
                                if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            modifier = Modifier.weight(1.3f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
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
                                            modifier = Modifier.weight(0.7f),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                                        ) {
                                            Text("Copy SHA-1", fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (!regDuplicateError.isNullOrBlank()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth().testTag("signup_duplicate_error_card"),
                            shape = RoundedCornerShape(10.dp),
                            color = adaptiveDangerContainer(),
                            border = BorderStroke(1.dp, adaptiveDangerText().copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = regDuplicateError!!,
                                    fontSize = 11.5.sp,
                                    color = adaptiveDangerText(),
                                    fontWeight = FontWeight.SemiBold
                                )
                                Button(
                                    onClick = {
                                        loginPhone = regPhone
                                        regDuplicateError = null
                                        selectedTab = 1
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                    modifier = Modifier.fillMaxWidth().testTag("switch_to_signin_from_duplicate"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("موجودہ اکاؤنٹ میں Sign In کریں", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    if (!isRegOtpSent) {
                        Button(
                            onClick = {
                                val cleanGmail = regGmail.trim()
                                val cleanPhone = regPhone.trim()
                                val validEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(cleanGmail).matches()
                                if (cleanPhone.length >= 10 && regShopName.isNotBlank() && regOwnerName.isNotBlank() && validEmail) {
                                    isRegSending = true
                                    regDuplicateError = null
                                    coroutineScope.launch {
                                        val dup = viewModel.checkDuplicateAccountBeforeSignUp(cleanGmail, cleanPhone)
                                        if (dup.found) {
                                            isRegSending = false
                                            regDuplicateError = "⚠️ یہ Gmail یا موبائل نمبر پہلے سے رجسٹرڈ ہے (${dup.businessName})۔ براہ کرم Sign In کریں۔"
                                            return@launch
                                        }
                                        val secretOtp = SmsOtpService.createOtp(cleanPhone)
                                        lastRegSecretOtp = secretOtp
                                        val res = SmsOtpService.dispatchOtpToSim(context, cleanPhone, secretOtp)
                                        isRegSending = false
                                        isRegOtpSent = true
                                        regResendTimer = 60
                                        Toast.makeText(
                                            context,
                                            res.getOrDefault("✅ تصدیقی کوڈ سم پر بھیج دیا گیا ہے! موصول شدہ SMS چیک کریں۔"),
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    Toast.makeText(context, "براہ کرم دکان کا نام، مالک کا نام، درست Gmail اور موبائل نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isRegSending,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("send_otp_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            if (isRegSending) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("اکاؤنٹ چیک اور SMS بھیجا جا رہا ہے...")
                            } else {
                                Icon(Icons.Default.Send, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("سم پر OTP کوڈ حاصل کریں", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        // OTP Input Section - No secret OTP shown on screen
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = adaptiveSuccessContainer()),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Message, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "📩 آپ کے سم کارڈ پر 6 ہندسوں کا OTP بھیجا گیا ہے:",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = adaptiveSuccessText()
                                    )
                                }
                                Text(
                                    text = "موبائل ($regPhone) کے میسجز ان باکس میں موصول ہونے والا 6 ہندسوں کا OTP کوڈ درج کریں:",
                                    fontSize = 12.sp,
                                    color = adaptiveSuccessText()
                                )
                            }
                        }

                        OutlinedTextField(
                            value = regOtpInput,
                            onValueChange = { if (it.length <= 6) regOtpInput = it },
                            label = { Text("6 ہندسوں کا OTP کوڈ درج کریں *") },
                            placeholder = { Text("SMS کوڈ") },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("primary_otp_input")
                        )

                        Button(
                            onClick = {
                                val isValid = SmsOtpService.verifyOtp(regPhone, regOtpInput)
                                if (isValid) {
                                    viewModel.registerPrimaryDevice(
                                        phoneNumber = regPhone.trim(),
                                        ownerName = regOwnerName.trim(),
                                        businessName = regShopName.trim(),
                                        registeredGmail = regGmail.trim()
                                    )
                                    Toast.makeText(context, "🎉 مبارک ہو! آپ کا مین اکاؤنٹ کامیابی سے رجسٹر ہو گیا!", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "❌ غلط OTP کوڈ۔ براہ کرم موصول شدہ SMS کا کوڈ درج کریں۔", Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("verify_and_register_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("اکاؤنٹ مکمل کریں (Verify & Register)", fontWeight = FontWeight.Bold)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = {
                                    if (regResendTimer == 0) {
                                        val secretOtp = SmsOtpService.createOtp(regPhone)
                                        lastRegSecretOtp = secretOtp
                                        coroutineScope.launch {
                                            SmsOtpService.dispatchOtpToSim(context, regPhone, secretOtp)
                                            regResendTimer = 60
                                            Toast.makeText(context, "✅ نیا OTP کوڈ سم پر بھیج دیا گیا ہے!", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                enabled = regResendTimer == 0
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (regResendTimer > 0) "دوبارہ بھیجیں (${regResendTimer}s)" else "دوبارہ کوڈ بھیجیں",
                                    fontSize = 12.sp
                                )
                            }

                            TextButton(
                                onClick = {
                                    SmsOtpService.openSmsMessenger(context, regPhone, lastRegSecretOtp)
                                }
                            ) {
                                Text("SMS ایپ کھولیں", fontSize = 12.sp)
                            }
                        }

                        TextButton(
                            onClick = { isRegOtpSent = false },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) {
                            Text("موبائل نمبر تبدیل کریں")
                        }
                    }
                }
            }
        }

        // =========================================================================
        // TAB 2: LINK TO AN EXISTING ACCOUNT (NO NEW ACCOUNT NEEDED)
        // 3 Options: Wi-Fi Barcode (Camera <-> Show Barcode), Online 6-Digit PIN, SIM SMS
        // =========================================================================
        if (selectedTab == 2) {
            val localWifiIp = remember(useShowBarcodeMode) { WifiPairingManager.getLocalWifiIpv4Address() }
            val latestDeviceName by rememberUpdatedState(secondaryDeviceName)
            val latestUserName by rememberUpdatedState(secondaryUserName)

            DisposableEffect(selectedTab, useShowBarcodeMode, newDevLanPin) {
                var handle: WifiPairingManager.HostServerHandle? = null
                if (selectedTab == 2 && useShowBarcodeMode) {
                    val mainHandler = Handler(Looper.getMainLooper())
                    handle = WifiPairingManager.startNewDeviceReceiverServer(newDevLanPin) { grant ->
                        mainHandler.post {
                            viewModel.completeWifiLanLink(
                                grant = grant,
                                localDeviceName = latestDeviceName,
                                staffUserName = latestUserName
                            ) { res ->
                                res.onSuccess { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "❌ ${err.localizedMessage ?: "لنکنگ ناکام"}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                    newDevLanPort = handle?.port ?: 0
                } else {
                    newDevLanPort = 0
                }
                onDispose {
                    handle?.stop()
                    newDevLanPort = 0
                }
            }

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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(adaptiveBrandContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Devices, contentDescription = null, tint = adaptiveBrandAccent(), modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Link to an Existing Account (بغیر نیا اکاؤنٹ)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "نئے فون پر اکاؤنٹ بنائے بغیر Wi-Fi بارکوڈ، آن لائن PIN یا سم SMS سے جڑیں",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = secondaryDeviceName,
                        onValueChange = { secondaryDeviceName = it },
                        label = { Text("اس ڈیوائس کا نام (Device Name)") },
                        placeholder = { Text("e.g. Counter 2 Mobile / Tablet") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("secondary_device_name_input")
                    )

                    OutlinedTextField(
                        value = secondaryUserName,
                        onValueChange = { secondaryUserName = it },
                        label = { Text("صارف کا نام (User Name - ہر انٹری پر ظاہر ہو گا)") },
                        placeholder = { Text("e.g. Ali Cashier / Usman") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("secondary_user_name_input")
                    )

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_cloud_network_status"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (firebaseUser != null) adaptiveSuccessContainer() else adaptiveWarningContainer()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (firebaseUser != null) {
                                Text(
                                    text = "✅ Cloud Connected (${firebaseUser?.email ?: "Gmail"}) — Mobile Data، Same Wi-Fi اور Different Wi-Fi پر فوری لنکنگ تیار ہے!",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveSuccessText()
                                )
                            } else {
                                Text(
                                    text = "🌐 Mobile Data یا الگ Wi-Fi پر لنک کرنے کے لیے پہلے اپنا Google/Gmail جوڑیں:",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveWarningText()
                                )
                                Button(
                                    onClick = { viewModel.connectGoogleAccount(context) },
                                    enabled = !isGoogleSigningIn,
                                    colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_connect_google_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    if (isGoogleSigningIn) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Signing in...", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    } else {
                                        Text("☁️ Connect Google Account (Any Network / Data)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { viewModel.launchLegacyGoogleAccountPicker(context, switchAccount = false) },
                                    enabled = !isGoogleSigningIn,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("onboarding_legacy_picker_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Google Account Picker (متبادل لاگ ان)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }

                    // ---------------------------------------------------------
                    // OPTION 1: Wi-Fi / Network Barcode (Camera <-> Barcode Switch)
                    // ---------------------------------------------------------
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = adaptiveSuccessContainer(),
                        border = BorderStroke(1.25.dp, EmeraldProfit.copy(alpha = 0.45f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Wifi, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "1️⃣ Wi-Fi / نیٹ ورک بارکوڈ (کیمرہ ↔ بارکوڈ سوئچ)",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = adaptiveSuccessText()
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !useShowBarcodeMode,
                                    onClick = { useShowBarcodeMode = false },
                                    leadingIcon = { Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("📷 کیمرہ (اسکین کریں)", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f).testTag("onboarding_switch_camera_mode"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = EmeraldProfit,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                                FilterChip(
                                    selected = useShowBarcodeMode,
                                    onClick = { useShowBarcodeMode = true },
                                    leadingIcon = { Icon(Icons.Default.QrCode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                    label = { Text("📱 میرا بارکوڈ دکھائیں", fontSize = 11.sp, fontWeight = FontWeight.Bold) },
                                    modifier = Modifier.weight(1f).testTag("onboarding_switch_barcode_mode"),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = NavyPrimary,
                                        selectedLabelColor = Color.White,
                                        selectedLeadingIconColor = Color.White
                                    )
                                )
                            }

                            if (!useShowBarcodeMode) {
                                Text(
                                    text = "مین فون کی اسکرین پر نظر آنے والا QR بارکوڈ اپنے کیمرے سے اسکین کریں۔",
                                    fontSize = 11.sp,
                                    color = adaptiveSuccessText()
                                )
                                Button(
                                    onClick = { showQrScannerModal = true },
                                    enabled = !isConnectingLan,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("onboarding_scan_main_barcode_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    if (isConnectingLan) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("رابطہ ہو رہا ہے...", color = Color.White, fontWeight = FontWeight.Bold)
                                    } else {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = Color.White)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("کیمرہ کھول کر مین فون اسکین کریں", color = Color.White, fontWeight = FontWeight.Bold)
                                    }
                                }
                            } else {
                                val payload = remember(localWifiIp, newDevLanPort, newDevLanPin, secondaryDeviceName, deviceAuth.deviceId) {
                                    WifiPairingManager.buildNewDeviceBarcodePayload(
                                        ip = localWifiIp,
                                        port = newDevLanPort,
                                        pin = newDevLanPin,
                                        deviceName = secondaryDeviceName,
                                        senderDeviceId = deviceAuth.deviceId
                                    )
                                }
                                val qrBmp = remember(payload) { QrCodeGenerator.generateQrBitmap(payload, 360) }

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (!localWifiIp.isNullOrBlank() && newDevLanPort > 0) {
                                            "🟢 Wi-Fi تیار ($localWifiIp): مین موبائل کے 'Multi-Device -> کیمرہ اسکینر' سے یہ بارکوڈ اسکین کریں"
                                        } else {
                                            "🟡 دونوں فون ایک ہی Wi-Fi / Hotspot پر رکھیں یا نیچے Online PIN استعمال کریں"
                                        },
                                        fontSize = 11.sp,
                                        color = adaptiveSuccessText(),
                                        textAlign = TextAlign.Center
                                    )
                                    if (qrBmp != null) {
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
                                                    bitmap = qrBmp.asImageBitmap(),
                                                    contentDescription = "New Device Barcode for Main Phone Scanner",
                                                    modifier = Modifier.size(170.dp).testTag("onboarding_my_barcode_image")
                                                )
                                                Text(
                                                    text = "PIN: $newDevLanPin",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.DarkGray
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ---------------------------------------------------------
                    // OPTION 2: Online 6-Digit PIN / OTP on Existing Account
                    // ---------------------------------------------------------
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = adaptiveBrandContainer(),
                        border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "2️⃣ آن لائن 6 ہندسوں کا PIN / OTP (Existing Account سے)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "مین موبائل کے 'Devices -> 6 ہندسوں کا لنک OTP بنائیں' والا کوڈ یہاں درج کریں:",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )
                            OutlinedTextField(
                                value = directPinInput,
                                onValueChange = { if (it.length <= 24) directPinInput = it },
                                label = { Text("6-Digit PIN / OTP Code (مثلاً 482910) *") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("onboarding_direct_pin_input")
                            )
                            Button(
                                onClick = {
                                    isConnectingDirectPin = true
                                    viewModel.linkDeviceWithDirectOtp(
                                        enteredOtpOrToken = directPinInput.trim(),
                                        deviceName = secondaryDeviceName.trim(),
                                        staffUserName = secondaryUserName.trim()
                                    ) { res ->
                                        isConnectingDirectPin = false
                                        res.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "❌ ${err.localizedMessage ?: "لنکنگ ناکام"}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                },
                                enabled = !isConnectingDirectPin && directPinInput.trim().length >= 4,
                                colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("onboarding_connect_direct_pin_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                if (isConnectingDirectPin) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                } else {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Text("Online PIN سے فوراً لنک کریں", fontWeight = FontWeight.Bold, color = Color.White)
                            }
                        }
                    }

                    HorizontalDivider()

                    // ---------------------------------------------------------
                    // OPTION 3: OFFLINE SIM SMS LINK (Via 2nd Device's Own Messages App)
                    // ---------------------------------------------------------
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = adaptiveWarningContainer(),
                        border = BorderStroke(1.25.dp, adaptiveBrandBorder())
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "3️⃣ بغیر انٹرنیٹ سم SMS لنک (اپنے Messages ایپ سے):",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = adaptiveWarningText()
                            )
                            Text(
                                text = "اگر مین موبائل کے پاس انٹرنیٹ نہ ہو تو اس ڈیوائس کی Messages ایپ سے مین اکاؤنٹ کی SIM پر Request Code بھیجیں اور وہاں سے ملا 6 ہندسوں کا Approval OTP درج کریں۔",
                                fontSize = 11.sp,
                                color = adaptiveSecondaryText()
                            )

                            OutlinedTextField(
                                value = secondaryPhone,
                                onValueChange = { secondaryPhone = it },
                                label = { Text("مین اکاؤنٹ کا موبائل نمبر (Registered SIM) *") },
                                placeholder = { Text("0300 1234567") },
                                leadingIcon = { Icon(Icons.Default.PhoneAndroid, contentDescription = null) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth().testTag("secondary_phone_input")
                            )

                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surface
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "Request Code: $offlineRequestCode",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 16.sp,
                                        color = adaptiveBrandAccent(),
                                        modifier = Modifier.testTag("offline_request_code_text")
                                    )
                                    Text(
                                        text = "ماڈل: ${DeviceRegistrationManager.getDeviceHardwareModel()} • Gmail: ${firebaseUser?.email ?: "Not signed in"}",
                                        fontSize = 11.sp,
                                        color = adaptiveSecondaryText()
                                    )
                                }
                            }

                            if (!isPairingRequested) {
                                OutlinedButton(
                                    onClick = {
                                        if (secondaryPhone.trim().length >= 7) {
                                            isPairingSending = true
                                            val smsBody = OfflineSmsPairingCodec.buildOfflineLinkRequestSmsBody(
                                                requestCode = offlineRequestCode,
                                                userName = secondaryUserName.ifBlank { secondaryDeviceName },
                                                gmail = firebaseUser?.email ?: "",
                                                deviceModel = DeviceRegistrationManager.getDeviceHardwareModel(),
                                                requestedDeviceName = secondaryDeviceName
                                            )
                                            SmsOtpService.openSmsMessengerWithBody(context, secondaryPhone.trim(), smsBody)
                                            isPairingSending = false
                                            isPairingRequested = true
                                            pairingResendTimer = 30
                                            Toast.makeText(
                                                context,
                                                "📲 Messages ایپ کھل گئی! مین نمبر پر SMS بھیج کر ان کا 6 ہندسوں کا Approval OTP درج کریں۔",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        } else {
                                            Toast.makeText(context, "براہ کرم مین اکاؤنٹ کا درست فون نمبر درج کریں", Toast.LENGTH_SHORT).show()
                                        }
                                    },
                                    enabled = !isPairingSending,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("request_pairing_button"),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.Send, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Messages ایپ سے لنک SMS بھیجیں", fontWeight = FontWeight.Bold)
                                }
                            } else {
                                OutlinedTextField(
                                    value = pairingOtpInput,
                                    onValueChange = { if (it.length <= 6) pairingOtpInput = it },
                                    label = { Text("مین فون سے ملا 6 ہندسوں کا Approval OTP *") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("pairing_otp_input")
                                )

                                Button(
                                    onClick = {
                                        val offlineRes = viewModel.verifyOfflineSmsOtpAndLink(
                                            mainPhone = secondaryPhone.trim(),
                                            reqCode = offlineRequestCode,
                                            enteredOtp = pairingOtpInput.trim(),
                                            deviceName = secondaryDeviceName.trim(),
                                            staffUserName = secondaryUserName.trim().ifBlank { secondaryDeviceName.trim() }
                                        )
                                        offlineRes.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }.onFailure { err ->
                                            Toast.makeText(
                                                context,
                                                "❌ ${err.localizedMessage ?: "Approval OTP غلط ہے یا Request Code سے میچ نہیں ہوا۔"}",
                                                Toast.LENGTH_LONG
                                            ).show()
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                        .testTag("verify_link_secondary_button"),
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("آف لائن SMS OTP تصدیق کر کے لنک کریں", fontWeight = FontWeight.Bold)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            offlineRequestCode = OfflineSmsPairingCodec.rotateRequestCode(
                                                context, secondaryPhone, secondaryDeviceName
                                            ).requestCode
                                            val smsBody = OfflineSmsPairingCodec.buildOfflineLinkRequestSmsBody(
                                                requestCode = offlineRequestCode,
                                                userName = secondaryUserName.ifBlank { secondaryDeviceName },
                                                gmail = firebaseUser?.email ?: "",
                                                deviceModel = DeviceRegistrationManager.getDeviceHardwareModel(),
                                                requestedDeviceName = secondaryDeviceName
                                            )
                                            SmsOtpService.openSmsMessengerWithBody(context, secondaryPhone.trim(), smsBody)
                                        }
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("نیا Code بنا کر SMS کھولیں", fontSize = 12.sp)
                                    }

                                    TextButton(onClick = { isPairingRequested = false }) {
                                        Text("ترمیم کریں", fontSize = 12.sp)
                                    }
                                }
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
                    customSubtitle = "مین فون کا QR بارکوڈ اسکین کریں",
                    onQrCodeScanned = { scannedCode ->
                        val lanInvite = WifiPairingManager.parseMainBarcodePayload(scannedCode)
                        if (lanInvite != null) {
                            if (lanInvite.senderDeviceId.isNotBlank() && lanInvite.senderDeviceId == deviceAuth.deviceId) {
                                Toast.makeText(context, "❌ آپ اپنی ہی ڈیوائس کا QR کوڈ اسکین نہیں کر سکتے۔", Toast.LENGTH_LONG).show()
                                return@BarcodeScannerModal
                            }
                            isConnectingLan = true
                            coroutineScope.launch {
                                val connRes = WifiPairingManager.connectToMainHost(lanInvite, secondaryDeviceName)
                                connRes.onSuccess { grant ->
                                    viewModel.completeWifiLanLink(
                                        grant = grant,
                                        localDeviceName = secondaryDeviceName,
                                        staffUserName = secondaryUserName
                                    ) { linkRes ->
                                        isConnectingLan = false
                                        linkRes.onSuccess { msg ->
                                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                        }.onFailure { err ->
                                            Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }.onFailure { err ->
                                    isConnectingLan = false
                                    Toast.makeText(context, "❌ ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        } else {
                            viewModel.linkDeviceWithDirectOtp(
                                enteredOtpOrToken = scannedCode,
                                deviceName = secondaryDeviceName.trim().ifBlank { "Counter Phone" },
                                staffUserName = secondaryUserName.trim()
                            ) { res ->
                                res.onSuccess { msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(context, "❌ QR لنکنگ ناکام: ${err.localizedMessage}", Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    }
                )
            }
        }

        // =========================================================================
        // TAB 3: USE FULLY OFFLINE FREE (ZERO REGISTRATION + DOWNLOAD/IPKBIZPRO BACKUP)
        // =========================================================================
        if (selectedTab == 3) {
            Card(
                modifier = Modifier.fillMaxWidth().testTag("offline_free_tab_card"),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(adaptiveSuccessContainer()),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Store, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(22.dp))
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "مکمل آف لائن مفت استعمال کریں (Free Offline Mode)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "بغیر کسی لاگ ان، ای میل یا سم OTP کے فوری کھاتہ، بلز اور اسٹاک شروع کریں",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = adaptiveSuccessContainer(),
                        border = BorderStroke(1.dp, EmeraldProfit.copy(alpha = 0.35f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "✅ 100% مقامی محفوظ ڈیٹا اور خودکار بیک اپ",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.5.sp,
                                color = adaptiveSuccessText()
                            )
                            Text(
                                text = "• تمام کھاتہ، بلز، اسٹاک اور روزنامچہ آپ کے فون میں محفوظ رہیں گے۔\n" +
                                    "• خودکار مقامی بیک اپ Download/IPKBIZPRO میں بنتا رہے گا۔\n" +
                                    "• آپ جب چاہیں Settings، Sync & Backup یا ٹاپ بار سے Google Sign-In یا اکاؤنٹ رجسٹر کر سکتے ہیں۔",
                                fontSize = 11.5.sp,
                                color = adaptiveSuccessText()
                            )
                        }
                    }

                    Button(
                        onClick = { viewModel.activateFreeOfflineMode() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("use_offline_free_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit, contentColor = Color.White),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("مفت آف لائن موڈ شروع کریں (Start Free Offline)", fontWeight = FontWeight.Bold, color = Color.White)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))

        // Reassurance Footer Banner
        OutlinedCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = EmeraldProfit, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text("100% محفوظ سم کارڈ تصدیق و پرائیویسی", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    Text("انٹرنیٹ اور سم کارڈ نیٹ ورک کے ذریعے خودکار خفیہ OTP، بغیر کسی اسکرین کوڈ کے۔", fontSize = 11.sp, color = adaptiveSecondaryText())
                }
            }
        }

        if (pendingDownloadsRestoreJson != null) {
            val preview = remember(pendingDownloadsRestoreJson) {
                pendingDownloadsRestoreJson?.let { viewModel.parseBackupPreview(it) }
            }
            AlertDialog(
                onDismissRequest = {
                    if (!isRestoringDownloads) pendingDownloadsRestoreJson = null
                },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Restore, contentDescription = null, tint = EmeraldProfit)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("بیک اپ بحال کریں", fontWeight = FontWeight.Bold)
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "فائل: $pendingDownloadsRestoreName",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (preview != null) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = adaptiveSuccessContainer()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "🏢 دکان: ${preview.settings?.shopName?.ifBlank { "IPKbizpro" } ?: "IPKbizpro"}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = adaptiveSuccessText()
                                    )
                                    Text(
                                        text = "📦 پراڈکٹس: ${preview.products.size} • 👥 پارٹیاں: ${preview.parties.size}",
                                        fontSize = 11.sp,
                                        color = adaptiveSuccessText()
                                    )
                                    Text(
                                        text = "🧾 بلز: ${preview.sales.size} • 📒 کھاتہ: ${preview.transactions.size}",
                                        fontSize = 11.sp,
                                        color = adaptiveSuccessText()
                                    )
                                }
                            }
                        }
                        Text(
                            text = "بحال کرنے سے تمام اسٹاک، کھاتہ، بلز اور اکاؤنٹ فوری لاگ ان ہو جائے گا۔",
                            fontSize = 11.5.sp,
                            color = adaptiveSecondaryText()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val json = pendingDownloadsRestoreJson ?: return@Button
                            isRestoringDownloads = true
                            coroutineScope.launch {
                                val ok = viewModel.restoreFromBackupAndCompleteOnboarding(json)
                                isRestoringDownloads = false
                                if (ok) {
                                    pendingDownloadsRestoreJson = null
                                    Toast.makeText(
                                        context,
                                        "✅ مبارک ہو! Download/IPKBIZPRO سے پورا اکاؤنٹ اور ڈیٹا بحال ہو گیا!",
                                        Toast.LENGTH_LONG
                                    ).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        "❌ بیک اپ فائل بحال نہیں ہو سکی۔",
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        enabled = !isRestoringDownloads,
                        colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                        modifier = Modifier.testTag("onboarding_confirm_restore_button")
                    ) {
                        if (isRestoringDownloads) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text("بحال کر کے کھولیں (Restore)", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { pendingDownloadsRestoreJson = null },
                        enabled = !isRestoringDownloads
                    ) {
                        Text("منسوخ کریں")
                    }
                }
            )
        }
    }
}
