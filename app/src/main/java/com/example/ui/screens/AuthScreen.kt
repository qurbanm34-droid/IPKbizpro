package com.example.ui.screens

import android.content.Context
import android.util.Log
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Store
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import com.example.ui.theme.BrandGoldDark
import com.example.ui.theme.EmeraldProfit
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer
import com.example.ui.theme.adaptiveSuccessText
import com.example.util.CloudConsoleNavigator
import com.example.util.GoogleAuthDiagnostic
import com.example.util.GoogleAuthErrorKind
import com.example.util.GoogleAuthHelper
import com.example.util.GoogleInteractiveSignInResult
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { trySend(it.currentUser) }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

suspend fun signOutSafely(context: Context, onSignedOut: () -> Unit = {}) {
    withContext(NonCancellable) {
        try {
            Firebase.auth.signOut()
            GoogleAuthHelper.clearGoogleSignInClients(context)
        } catch (e: Exception) {
            Log.e("AuthScreen", "Sign-out error", e)
        } finally {
            onSignedOut()
        }
    }
}

@Composable
fun AuthScreen(
    onSignedIn: (FirebaseUser) -> Unit,
    onContinueOfflineMode: (() -> Unit)? = null,
    onLinkExistingDevice: (() -> Unit)? = null,
    isAlreadyRegistered: Boolean = false,
    onExternalAuthStarted: () -> Unit = {},
    onExternalAuthEnded: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var isSigningIn by remember { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var authDiagnostic by remember { mutableStateOf<GoogleAuthDiagnostic?>(null) }
    var showEmailPasswordSection by rememberSaveable { mutableStateOf(false) }
    var emailInput by rememberSaveable { mutableStateOf("") }
    var passwordInput by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }

    fun handleSignInFailure(err: Throwable) {
        val diag = GoogleAuthHelper.diagnoseAuthError(err)
        authDiagnostic = diag
        if (diag.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
            showEmailPasswordSection = true
            errorMessage = "${diag.userMessage}\n\nمتبادل: آپ نیچے اپنا کوئی بھی Gmail/Email اور Password لکھ کر فوراً اکاؤنٹ بنا سکتے ہیں یا Free Offline جاری رکھ سکتے ہیں۔"
        } else {
            errorMessage = diag.userMessage
        }
    }

    val legacyGoogleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        scope.launch {
            isSigningIn = true
            try {
                val res = GoogleAuthHelper.handleLegacyGoogleSignInResult(
                    context = context,
                    data = result.data,
                    resultCode = result.resultCode
                )
                res.onSuccess { signedUser ->
                    errorMessage = null
                    authDiagnostic = null
                    onSignedIn(signedUser)
                }.onFailure { err ->
                    handleSignInFailure(err)
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                isSigningIn = false
                onExternalAuthEnded()
            }
        }
    }

    // Try silent returning-user sign-in once on startup
    LaunchedEffect(Unit) {
        val signedUser = GoogleAuthHelper.trySilentGoogleSignIn(context)
        if (signedUser != null) {
            onSignedIn(signedUser)
        }
    }

    fun launchLegacyPickerDirect(clearFirst: Boolean = true) {
        scope.launch {
            isSigningIn = true
            errorMessage = null
            authDiagnostic = null
            onExternalAuthStarted()
            try {
                if (clearFirst) {
                    GoogleAuthHelper.clearGoogleSignInClients(context)
                }
                val intent = GoogleAuthHelper.buildLegacyGoogleSignInIntent(context)
                if (intent != null) {
                    legacyGoogleSignInLauncher.launch(intent)
                } else {
                    errorMessage = "Google Sign-In configuration missing (default_web_client_id)."
                    isSigningIn = false
                    onExternalAuthEnded()
                }
            } catch (e: CancellationException) {
                onExternalAuthEnded()
                throw e
            } catch (e: Exception) {
                handleSignInFailure(e)
                isSigningIn = false
                onExternalAuthEnded()
            }
        }
    }

    fun launchInteractiveGoogleSignIn(switchAccount: Boolean = false) {
        scope.launch {
            isSigningIn = true
            errorMessage = null
            authDiagnostic = null
            onExternalAuthStarted()
            var handoffToActivityLauncher = false
            try {
                when (
                    val res = GoogleAuthHelper.startGoogleSignInWithFallback(
                        context = context,
                        clearExistingSession = switchAccount
                    )
                ) {
                    is GoogleInteractiveSignInResult.Success -> {
                        onSignedIn(res.user)
                    }
                    is GoogleInteractiveSignInResult.NeedsAccountPickerFallback -> {
                        handoffToActivityLauncher = true
                        legacyGoogleSignInLauncher.launch(res.intent)
                    }
                    is GoogleInteractiveSignInResult.Cancelled -> {
                        authDiagnostic = GoogleAuthDiagnostic(
                            kind = GoogleAuthErrorKind.CANCELLED,
                            userMessage = res.message
                        )
                        errorMessage = res.message
                    }
                    is GoogleInteractiveSignInResult.Failed -> {
                        handleSignInFailure(res.error)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                if (!handoffToActivityLauncher) {
                    isSigningIn = false
                    onExternalAuthEnded()
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(20.dp)
            .testTag("google_auth_screen"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 460.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            val isDark = LocalIsDarkTheme.current
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(adaptiveBrandContainer())
                    .border(2.dp, adaptiveBrandBorder(), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Store,
                    contentDescription = "IPKbizpro Logo",
                    tint = adaptiveBrandAccent(),
                    modifier = Modifier.size(46.dp)
                )
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isDark) Color(0xFF1E293B) else Color.Transparent,
                    border = if (isDark) BorderStroke(1.5.dp, BrandGoldDark) else null
                ) {
                    Text(
                        text = "IPKbizpro",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = adaptiveBrandAccent(),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "IPKbizpro • v${com.example.BuildConfig.VERSION_NAME} (Final Release) • ڈیجی کھاتہ، اسٹاک اور کلاؤڈ سنک",
                    style = MaterialTheme.typography.bodyMedium,
                    color = adaptiveSecondaryText(),
                    textAlign = TextAlign.Center
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 3.dp)
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مفت ذاتی استعمال یا محفوظ کلاؤڈ لاگ ان",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    FeatureHighlightRow(
                        icon = Icons.Default.CloudDone,
                        title = "آف لائن کام اور کلاؤڈ والٹ بیک اپ",
                        subtitle = "بغیر نیٹ کے بھی کھاتہ و سیلز چلائیں؛ Gmail سے لاگ ان کرتے ہی تمام ڈیٹا کلاؤڈ و Drive میں محفوظ ہوتا ہے۔"
                    )
                    FeatureHighlightRow(
                        icon = Icons.Default.Devices,
                        title = "WhatsApp جیسا QR کوڈ اور OTP لنکنگ",
                        subtitle = "قریب ہوں تو QR اسکین کریں، دور ہوں تو مین موبائل پر انٹرنیٹ OTP سے اجازت لیں۔"
                    )
                    FeatureHighlightRow(
                        icon = Icons.Default.Lock,
                        title = "Read-Only / Full Control اور لازمی اپڈیٹ لاک",
                        subtitle = "مین ایڈمن ہر ڈیوائس کا کنٹرول بدل سکے اور نیا ورژن آنے پر پرانے ورژن بلاک رہیں۔"
                    )

                    if (errorMessage != null) {
                        Card(
                            modifier = Modifier.fillMaxWidth().testTag("auth_error_card"),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = errorMessage ?: "",
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = { launchInteractiveGoogleSignIn(switchAccount = true) },
                                        enabled = !isSigningIn,
                                        modifier = Modifier.weight(1f).testTag("auth_switch_account_retry_button"),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Retry / Switch Account", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                    TextButton(
                                        onClick = {
                                            errorMessage = null
                                            authDiagnostic = null
                                        },
                                        modifier = Modifier.testTag("auth_clear_error_button")
                                    ) {
                                        Text("Clear Error", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                OutlinedButton(
                                    onClick = { launchLegacyPickerDirect(clearFirst = true) },
                                    enabled = !isSigningIn,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_legacy_google_picker_button"),
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Google Account Picker (متبادل لاگ ان)", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                if (authDiagnostic?.kind == GoogleAuthErrorKind.TESTING_MODE_OR_CONFIG_BLOCK) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = { CloudConsoleNavigator.openOAuthConsentScreen(context) },
                                            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                            modifier = Modifier.weight(1.3f).testTag("auth_open_oauth_consent_button"),
                                            shape = RoundedCornerShape(8.dp),
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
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
                                            modifier = Modifier.weight(0.7f).testTag("auth_copy_sha1_button"),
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

                    Spacer(modifier = Modifier.height(4.dp))

                    OutlinedButton(
                        onClick = { launchInteractiveGoogleSignIn() },
                        enabled = !isSigningIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("google_sign_in_button"),
                        border = BorderStroke(1.5.dp, adaptiveBrandAccent()),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isSigningIn) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("Signing in...", fontWeight = FontWeight.Bold)
                        } else {
                            Text(
                                text = "Sign in with Google (Gmail لاگ ان و بیک اپ)",
                                color = adaptiveBrandAccent(),
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }

                    TextButton(
                        onClick = { showEmailPasswordSection = !showEmailPasswordSection },
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .testTag("auth_email_toggle_button")
                    ) {
                        Icon(Icons.Default.Email, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (showEmailPasswordSection) {
                                "Email / Password بند کریں"
                            } else {
                                "ٹیسٹرز کے لیے فوری Gmail/Email + Password لاگ ان (بغیر 403 Block)"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (showEmailPasswordSection) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, adaptiveBrandBorder())
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "کسی بھی Gmail / Email پر فوری اکاؤنٹ (Sign In / Sign Up)",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = adaptiveBrandAccent()
                                )
                                OutlinedTextField(
                                    value = emailInput,
                                    onValueChange = { emailInput = it },
                                    label = { Text("Gmail / Email Address") },
                                    placeholder = { Text("name@gmail.com") },
                                    leadingIcon = { Icon(Icons.Default.Email, contentDescription = null) },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_email_input")
                                )
                                OutlinedTextField(
                                    value = passwordInput,
                                    onValueChange = { passwordInput = it },
                                    label = { Text("Password (کم از کم 6 حروف)") },
                                    leadingIcon = { Icon(Icons.Default.Lock, contentDescription = null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                imageVector = if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Toggle password visibility"
                                            )
                                        }
                                    },
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("auth_password_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                isSigningIn = true
                                                errorMessage = null
                                                try {
                                                    GoogleAuthHelper.signInWithEmailPassword(context, emailInput, passwordInput)
                                                        .onSuccess { onSignedIn(it) }
                                                        .onFailure { handleSignInFailure(it) }
                                                } finally {
                                                    isSigningIn = false
                                                }
                                            }
                                        },
                                        enabled = !isSigningIn,
                                        modifier = Modifier.weight(1f).testTag("auth_email_signin_button"),
                                        colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary, contentColor = Color.White),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                    ) {
                                        Text("Email Sign In", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                isSigningIn = true
                                                errorMessage = null
                                                try {
                                                    GoogleAuthHelper.signUpWithEmailPassword(context, emailInput, passwordInput)
                                                        .onSuccess {
                                                            Toast.makeText(context, "✅ نیا اکاؤنٹ بن گیا! Verification لنک آپ کے Gmail پر بھیج دیا گیا ہے۔", Toast.LENGTH_LONG).show()
                                                            onSignedIn(it)
                                                        }
                                                        .onFailure { handleSignInFailure(it) }
                                                } finally {
                                                    isSigningIn = false
                                                }
                                            }
                                        },
                                        enabled = !isSigningIn,
                                        modifier = Modifier.weight(1f).testTag("auth_email_signup_button"),
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp)
                                    ) {
                                        Text("Create Account", fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            GoogleAuthHelper.sendPasswordReset(emailInput)
                                                .onSuccess {
                                                    Toast.makeText(context, "📧 Password reset link sent to ${emailInput.trim()}", Toast.LENGTH_LONG).show()
                                                }
                                                .onFailure { handleSignInFailure(it) }
                                        }
                                    },
                                    modifier = Modifier.align(Alignment.End).testTag("auth_forgot_password_button"),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                ) {
                                    Text("Forgot Password?", fontSize = 11.sp)
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 2.dp))

                    if (onContinueOfflineMode != null) {
                        Button(
                            onClick = onContinueOfflineMode,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("continue_offline_only_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = EmeraldProfit,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = if (isAlreadyRegistered) {
                                    "واپس آف لائن ایپ پر جائیں (Back to Offline App)"
                                } else {
                                    "مکمل ایپ مفت استعمال کریں (Free Offline Mode)"
                                },
                                color = Color.White,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    if (onLinkExistingDevice != null && !isAlreadyRegistered) {
                        Button(
                            onClick = onLinkExistingDevice,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("auth_link_existing_device_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = NavyPrimary,
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.5.dp, BrandGoldDark),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "موجودہ اکاؤنٹ لنک کریں (Link to Existing Account)",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FeatureHighlightRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(adaptiveSuccessContainer()),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = adaptiveSuccessText(), modifier = Modifier.size(18.dp))
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 11.sp, color = adaptiveSecondaryText())
        }
    }
}
