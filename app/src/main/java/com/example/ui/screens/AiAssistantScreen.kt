package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ai.AiChatMessage
import com.example.data.ai.BusinessInsightCard
import com.example.data.ai.InsightSeverity
import com.example.ui.VyaparViewModel
import com.example.ui.theme.BrandGoldDark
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun AiAssistantScreen(
    viewModel: VyaparViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val messages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val insights by viewModel.aiBusinessInsights.collectAsStateWithLifecycle()
    val pendingAction by viewModel.aiPendingAction.collectAsStateWithLifecycle()
    val queuedCount by viewModel.aiQueuedQuestionsCount.collectAsStateWithLifecycle()
    val isResponding by viewModel.isAiResponding.collectAsStateWithLifecycle()

    var inputQuery by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(Unit) {
        viewModel.refreshAiBusinessInsights()
    }

    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.size - 1)
        }
    }

    val voiceInputLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotBlank()) {
                inputQuery = if (inputQuery.isBlank()) spoken else "$inputQuery $spoken"
            }
        }
    }

    val quickPrompts = remember {
        listOf(
            "Today's Profit?" to "Today's profit, total sales, and expenses breakdown",
            "Kisko zyada udhar hai?" to "Kisko zyada udhar hai? Top due customers aur reminder plan btayein",
            "Low stock items" to "Which stock items are low or out of stock and need urgent reorder?",
            "Suggest business improvements" to "Suggest practical ways to grow sales and reduce expenses this month"
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("ai_assistant_screen")
    ) {
        // 1. Header Card with Online/Offline Badge + Queued Counter + Clear Chat
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(NavyPrimary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = "AI Assistant",
                                tint = BrandGoldDark,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AI Business Advisor",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isOnline) adaptiveSuccessContainer() else adaptiveWarningContainer(),
                                    modifier = Modifier.testTag("ai_connection_badge")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                                            contentDescription = null,
                                            tint = if (isOnline) adaptiveSuccessText() else adaptiveWarningText(),
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (isOnline) "Online • Gemini Active" else "Offline • Local Summary",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOnline) adaptiveSuccessText() else adaptiveWarningText()
                                        )
                                    }
                                }
                                if (queuedCount > 0) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = adaptiveBrandContainer(),
                                        modifier = Modifier.testTag("ai_queued_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Schedule,
                                                contentDescription = null,
                                                tint = adaptiveBrandAccent(),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = "Queued: $queuedCount",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = adaptiveBrandAccent()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    IconButton(
                        onClick = { viewModel.clearAiConversation() },
                        modifier = Modifier
                            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                            .testTag("ai_clear_chat_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteSweep,
                            contentDescription = "Clear Chat",
                            tint = adaptiveSecondaryText()
                        )
                    }
                }

                // 2. Grounded Business Insight Cards
                if (insights.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.testTag("ai_insights_row")
                    ) {
                        items(insights, key = { it.id }) { card ->
                            InsightCardItem(
                                card = card,
                                onClick = { viewModel.sendAiAssistantMessage(card.suggestedPrompt) }
                            )
                        }
                    }
                }

                // 3. Quick Prompt Chips (Urdu + Roman Urdu + English)
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.testTag("ai_quick_prompts_row")
                ) {
                    items(quickPrompts) { (label, promptText) ->
                        FilterChip(
                            selected = false,
                            onClick = { viewModel.sendAiAssistantMessage(promptText) },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        // 4. Multi-Turn Streaming Conversation Area
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .testTag("ai_chat_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (messages.isEmpty()) {
                item {
                    OutlinedCard(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, adaptiveBrandBorder())
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Ask IPKbizpro AI about ${settings.shopName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = adaptiveBrandAccent()
                            )
                            Text(
                                text = "Ask about today's profit, customer udhar/receivables, low-stock items, or record an expense/reminder. Works in Urdu, Roman Urdu, and English — with automatic local insights when offline.",
                                style = MaterialTheme.typography.bodySmall,
                                color = adaptiveSecondaryText()
                            )
                        }
                    }
                }
            } else {
                items(messages, key = { it.id }) { msg ->
                    ChatMessageBubble(
                        message = msg,
                        isStreamingTail = isResponding && !msg.isFromUser && msg.id == messages.lastOrNull()?.id
                    )
                }
            }
        }

        // 5. Confirmation-Gated Action Banner (if Gemini proposed an Expense or Diary write action)
        if (pendingAction != null) {
            val action = pendingAction!!
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
                    .testTag("ai_pending_action_card"),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = adaptiveBrandContainer())
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = adaptiveBrandAccent(),
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (action.type == "EXPENSE") "Confirm New Expense Entry" else "Confirm New Diary Reminder",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = adaptiveBrandAccent()
                        )
                    }
                    Text(
                        text = buildString {
                            append(action.title)
                            if (action.type == "EXPENSE" && action.amount > 0.0) {
                                append(" • ${settings.currencySymbol} ${action.amount.toLong()}")
                            }
                            if (action.category.isNotBlank()) {
                                append(" (${action.category})")
                            }
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.dismissPendingAiAction() },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ai_action_dismiss_button"),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Dismiss")
                        }
                        Button(
                            onClick = {
                                viewModel.confirmPendingAiAction()
                                Toast.makeText(context, "✅ Action saved to ledger!", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 48.dp)
                                .testTag("ai_action_confirm_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = EmeraldProfit),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Confirm & Save", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 6. Bottom Chat Composer (Text + Voice + Send)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = inputQuery,
                    onValueChange = { inputQuery = it },
                    placeholder = { Text("Ask AI in Urdu / English...", fontSize = 13.sp) },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )

                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak your business question...")
                        }
                        try {
                            voiceInputLauncher.launch(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "Voice input is not supported on this device.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .testTag("ai_voice_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Mic,
                        contentDescription = "Voice Input",
                        tint = adaptiveBrandAccent()
                    )
                }

                FilledIconButton(
                    onClick = {
                        val q = inputQuery.trim()
                        if (q.isNotEmpty()) {
                            inputQuery = ""
                            viewModel.sendAiAssistantMessage(q)
                        }
                    },
                    enabled = inputQuery.isNotBlank() && !isResponding,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = NavyPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("ai_send_button")
                ) {
                    if (isResponding) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Send,
                            contentDescription = "Send Question"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InsightCardItem(
    card: BusinessInsightCard,
    onClick: () -> Unit
) {
    val bgColor = when (card.severity) {
        InsightSeverity.POSITIVE -> adaptiveSuccessContainer()
        InsightSeverity.WARNING -> adaptiveWarningContainer()
        InsightSeverity.ALERT -> adaptiveDangerContainer()
        InsightSeverity.INFO -> adaptiveBrandContainer()
    }
    val fgColor = when (card.severity) {
        InsightSeverity.POSITIVE -> adaptiveSuccessText()
        InsightSeverity.WARNING -> adaptiveWarningText()
        InsightSeverity.ALERT -> adaptiveDangerText()
        InsightSeverity.INFO -> adaptiveBrandAccent()
    }
    val icon = when (card.severity) {
        InsightSeverity.POSITIVE -> Icons.Default.TrendingUp
        InsightSeverity.WARNING, InsightSeverity.ALERT -> Icons.Default.Warning
        InsightSeverity.INFO -> Icons.Default.Info
    }

    Card(
        modifier = Modifier
            .widthIn(min = 210.dp, max = 270.dp)
            .clickable(onClick = onClick)
            .testTag("ai_insight_card_${card.id}"),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, fgColor.copy(alpha = 0.25f))
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(icon, contentDescription = null, tint = fgColor, modifier = Modifier.size(16.dp))
                Text(
                    text = card.title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = fgColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = card.summary,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun ChatMessageBubble(
    message: AiChatMessage,
    isStreamingTail: Boolean
) {
    val timeText = remember(message.timestampMillis) {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date(message.timestampMillis))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (message.isFromUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 330.dp),
            shape = RoundedCornerShape(
                topStart = 16.dp,
                topEnd = 16.dp,
                bottomStart = if (message.isFromUser) 16.dp else 4.dp,
                bottomEnd = if (message.isFromUser) 4.dp else 16.dp
            ),
            color = when {
                message.isFromUser -> NavyPrimary
                message.isOfflineFallback -> adaptiveWarningContainer()
                else -> MaterialTheme.colorScheme.surfaceVariant
            },
            tonalElevation = 1.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (!message.isFromUser && message.isOfflineFallback) {
                    Text(
                        text = "Offline Summary",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = adaptiveWarningText()
                    )
                }
                if (message.isFromUser && message.isQueuedForOnline) {
                    Text(
                        text = "Queued for Gemini when online",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = BrandGoldDark
                    )
                }
                val displayText = if (message.text.isBlank() && isStreamingTail) "Thinking..." else message.text
                Text(
                    text = displayText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (message.isFromUser) Color.White else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = timeText,
                    fontSize = 9.sp,
                    color = if (message.isFromUser) Color.White.copy(alpha = 0.72f) else adaptiveSecondaryText(),
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
    }
}
