package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.BusinessStockCatalog
import com.example.data.ai.AiUiState
import com.example.ui.VyaparViewModel
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.adaptiveBrandAccent
import com.example.ui.theme.adaptiveBrandBorder
import com.example.ui.theme.adaptiveBrandContainer
import com.example.ui.theme.adaptiveDangerContainer
import com.example.ui.theme.adaptiveDangerText
import com.example.ui.theme.adaptiveSecondaryText
import com.example.ui.theme.adaptiveSuccessContainer

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiBusinessAssistantDialog(
    viewModel: VyaparViewModel,
    onDismiss: () -> Unit
) {
    val activeBusiness by viewModel.activeBusiness.collectAsStateWithLifecycle()
    val assistantState by viewModel.aiAssistantState.collectAsStateWithLifecycle()
    val detectedTrade = remember(activeBusiness.name, activeBusiness.businessType) {
        BusinessStockCatalog.detectBusinessTrade(activeBusiness.name, activeBusiness.businessType)
    }

    var questionInput by remember { mutableStateOf("") }
    val isBusy = assistantState is AiUiState.Loading || assistantState is AiUiState.Streaming

    val quickPrompts = listOf(
        "اسٹاک کم کونسا ہے؟",
        "آج کی سیل اور منافع؟",
        "کسٹمرز سے کتنا ادھار لینا ہے؟",
        "Suggest fast-moving items for my shop"
    )

    ResponsiveMobileFormDialog(
        title = "✨ AI Business Assistant",
        subtitle = "${activeBusiness.name} • ${detectedTrade.displayTitle}",
        onDismiss = onDismiss,
        confirmText = null,
        dismissText = "Close"
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = adaptiveBrandContainer(),
            border = BorderStroke(1.dp, adaptiveBrandBorder())
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = adaptiveBrandAccent(),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "اپنے کاروبار، اسٹاک، ادھار اور منافع سے متعلق کوئی بھی سوال پوچھیں (Urdu / Roman Urdu / English)۔",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Text(
            text = "Quick Questions:",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = adaptiveSecondaryText()
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            quickPrompts.forEach { sample ->
                FilterChip(
                    selected = questionInput == sample,
                    onClick = {
                        questionInput = sample
                        if (!isBusy) viewModel.askAiAssistant(sample)
                    },
                    label = { Text(sample, fontSize = 11.sp) }
                )
            }
        }

        OutlinedTextField(
            value = questionInput,
            onValueChange = { questionInput = it },
            label = { Text("Ask AI about your business...") },
            placeholder = { Text("e.g. Which stock items need reordering?") },
            maxLines = 3,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("ai_assistant_prompt_input")
        )

        Button(
            onClick = {
                if (questionInput.isNotBlank() && !isBusy) {
                    viewModel.askAiAssistant(questionInput)
                }
            },
            enabled = questionInput.isNotBlank() && !isBusy,
            colors = ButtonDefaults.buttonColors(containerColor = NavyPrimary),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("ai_assistant_send_btn")
        ) {
            if (assistantState is AiUiState.Loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(Icons.Default.Send, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isBusy) "AI سوچ رہا ہے..." else "Ask AI Assistant",
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }

        when (val st = assistantState) {
            AiUiState.Idle -> Unit
            AiUiState.Loading -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text("Analyzing live business records...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            is AiUiState.Streaming -> {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = adaptiveSuccessContainer(),
                    border = BorderStroke(1.dp, adaptiveBrandBorder())
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("✨ AI Answer (Live)...", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        SelectionContainer {
                            Text(st.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            is AiUiState.Success -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_assistant_response_card"),
                    shape = RoundedCornerShape(12.dp),
                    color = adaptiveSuccessContainer(),
                    border = BorderStroke(1.dp, adaptiveBrandBorder())
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("✨ AI Business Advice", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        SelectionContainer {
                            Text(st.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            is AiUiState.Error -> {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_assistant_error_card"),
                    shape = RoundedCornerShape(12.dp),
                    color = adaptiveDangerContainer()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("⚠️ ${st.message}", style = MaterialTheme.typography.bodySmall, color = adaptiveDangerText(), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
    }
}
