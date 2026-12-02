package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.VyaparViewModel
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.util.AppLockConfig
import com.example.util.AppLockManager

@Composable
fun AppLockScreen(
    businessName: String,
    lockConfig: AppLockConfig,
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var enteredPin by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showForgotDialog by remember { mutableStateOf(false) }

    val canUseBiometric = remember(context, lockConfig.biometricEnabled) {
        lockConfig.biometricEnabled && AppLockManager.canAuthenticateBiometric(context)
    }

    LaunchedEffect(canUseBiometric) {
        if (canUseBiometric) {
            AppLockManager.promptBiometricUnlock(
                activity = context,
                onSuccess = { viewModel.unlockWithBiometric() },
                onError = { /* User can fall back to PIN keypad */ }
            )
        }
    }

    fun submitDigit(digit: String) {
        if (enteredPin.length >= 4) return
        val next = enteredPin + digit
        enteredPin = next
        errorMsg = null
        if (next.length == 4) {
            val ok = viewModel.unlockWithPin(next)
            if (!ok) {
                errorMsg = "غلط PIN درج کیا گیا — دوبارہ کوشش کریں"
                enteredPin = ""
            }
        }
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .testTag("app_lock_screen"),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 24.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(adaptiveBrandContainer()),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = "App Locked",
                        tint = adaptiveBrandAccent(),
                        modifier = Modifier.size(34.dp)
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = businessName.ifBlank { "IPKbizpro" },
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Enter 4-Digit Security PIN",
                        style = MaterialTheme.typography.bodyMedium,
                        color = adaptiveSecondaryText()
                    )
                }

                // 4-Digit PIN Indicator Boxes
                Row(
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("app_lock_pin_boxes")
                ) {
                    repeat(4) { idx ->
                        val filled = idx < enteredPin.length
                        Surface(
                            modifier = Modifier.size(54.dp),
                            shape = RoundedCornerShape(14.dp),
                            color = if (filled) adaptiveBrandContainer() else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                width = if (filled) 2.dp else 1.dp,
                                color = if (filled) adaptiveBrandAccent() else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (filled) "●" else "",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = adaptiveBrandAccent()
                                )
                            }
                        }
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveDangerText(),
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.testTag("app_lock_error_text")
                    )
                }

                TextButton(
                    onClick = { showForgotDialog = true },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("forgot_pin_button")
                ) {
                    Text(
                        text = "Forgot PIN?",
                        fontWeight = FontWeight.Bold,
                        color = adaptiveBrandAccent()
                    )
                }

                // Numeric Keypad (0-9 + Biometric / Clear + Backspace)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val rows = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("BIO", "0", "DEL")
                    )
                    rows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            row.forEach { key ->
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(60.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable(
                                            enabled = key != "BIO" || canUseBiometric
                                        ) {
                                            when (key) {
                                                "DEL" -> if (enteredPin.isNotEmpty()) {
                                                    enteredPin = enteredPin.dropLast(1)
                                                    errorMsg = null
                                                }
                                                "BIO" -> {
                                                    if (canUseBiometric) {
                                                        AppLockManager.promptBiometricUnlock(
                                                            activity = context,
                                                            onSuccess = { viewModel.unlockWithBiometric() },
                                                            onError = { msg -> errorMsg = msg }
                                                        )
                                                    }
                                                }
                                                else -> submitDigit(key)
                                            }
                                        }
                                        .testTag("app_lock_key_$key"),
                                    shape = RoundedCornerShape(16.dp),
                                    color = when (key) {
                                        "DEL" -> MaterialTheme.colorScheme.surfaceVariant
                                        "BIO" -> if (canUseBiometric) adaptiveBrandContainer() else Color.Transparent
                                        else -> MaterialTheme.colorScheme.surface
                                    },
                                    border = if (key == "BIO" && !canUseBiometric) null else BorderStroke(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                                    ),
                                    shadowElevation = if (key == "BIO" && !canUseBiometric) 0.dp else 1.dp
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        when (key) {
                                            "DEL" -> Icon(
                                                imageVector = Icons.AutoMirrored.Filled.Backspace,
                                                contentDescription = "Backspace",
                                                tint = MaterialTheme.colorScheme.onSurface
                                            )
                                            "BIO" -> if (canUseBiometric) {
                                                Icon(
                                                    imageVector = Icons.Default.Fingerprint,
                                                    contentDescription = "Biometric Unlock",
                                                    tint = adaptiveBrandAccent(),
                                                    modifier = Modifier.size(28.dp)
                                                )
                                            }
                                            else -> Text(
                                                text = key,
                                                fontSize = 22.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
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

    if (showForgotDialog) {
        var identityInput by remember { mutableStateOf("") }
        var newPinInput by remember { mutableStateOf("") }
        var dialogError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = { Text("Recover PIN (اکاؤنٹ تصدیق)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "اپنا رجسٹرڈ Gmail یا موبائل نمبر درج کریں اور نیا 4 ہندسوں کا PIN سیٹ کریں۔",
                        style = MaterialTheme.typography.bodySmall,
                        color = adaptiveSecondaryText()
                    )
                    OutlinedTextField(
                        value = identityInput,
                        onValueChange = { identityInput = it; dialogError = null },
                        label = { Text("Registered Gmail or Mobile") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_pin_identity_input")
                    )
                    OutlinedTextField(
                        value = newPinInput,
                        onValueChange = { s ->
                            val clean = s.filter { it.isDigit() }.take(4)
                            newPinInput = clean
                            dialogError = null
                        },
                        label = { Text("New 4-Digit PIN") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("forgot_pin_new_pin_input")
                    )
                    if (!dialogError.isNullOrBlank()) {
                        Text(
                            text = dialogError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = adaptiveDangerText()
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.recoverPinWithOwnerCheck(identityInput, newPinInput)
                            .onSuccess { showForgotDialog = false }
                            .onFailure { err -> dialogError = err.message ?: "Verification failed" }
                    },
                    modifier = Modifier.testTag("forgot_pin_confirm_button")
                ) {
                    Text("Reset PIN")
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showForgotDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
