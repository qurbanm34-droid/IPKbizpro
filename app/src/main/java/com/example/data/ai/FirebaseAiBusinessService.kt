package com.example.data.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.util.PdfLedgerImportHelper
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "FirebaseAiBusiness"
private const val MODEL_DEFAULT = "gemini-3.8-flash"

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class AiSuggestedProduct(
    val name: String,
    val category: String,
    val purchasePrice: Double,
    val salePrice: Double,
    val stockQuantity: Int,
    val lowStockAlert: Int,
    val unit: String
)

data class AiReceiptExtraction(
    val amount: Double,
    val titleOrParty: String,
    val category: String,
    val note: String
)

data class AiImportedLedgerEntry(
    val dateText: String,
    val timeText: String,
    val timestampMillis: Long,
    val type: String, // "GAVE" or "RECEIVED"
    val amount: Double,
    val note: String,
    val billNumber: String = ""
)

data class AiImportedPartyLedger(
    val partyName: String,
    val partyType: String, // "CUSTOMER" or "SUPPLIER"
    val phoneNumber: String,
    val address: String,
    val openingBalance: Double,
    val entries: List<AiImportedLedgerEntry>
)

class FirebaseAiBusinessService {

    private val stockSchema = Schema.obj(
        properties = mapOf(
            "items" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "name" to Schema.string(description = "Product or service name common in South Asian retail/wholesale"),
                        "category" to Schema.string(description = "Short category label"),
                        "purchasePrice" to Schema.double(description = "Typical wholesale cost price per unit"),
                        "salePrice" to Schema.double(description = "Typical retail selling price per unit"),
                        "stockQuantity" to Schema.integer(description = "Recommended opening stock count"),
                        "lowStockAlert" to Schema.integer(description = "Low stock threshold"),
                        "unit" to Schema.string(description = "Unit e.g. pcs, set, page, rim, kg, ltr, box, service")
                    )
                ),
                description = "List of 8 to 12 realistic inventory items matching the business name and trade"
            )
        )
    )

    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "amount" to Schema.double(description = "Final grand total amount found on receipt/bill as a number, or 0.0 if unclear"),
            "titleOrParty" to Schema.string(description = "Shop, merchant, supplier, or bill title"),
            "category" to Schema.string(description = "Best matching expense or bill category such as Rent, Electricity Bill, Stock Purchase, Transport & Fuel, Repairs, Misc"),
            "note" to Schema.string(description = "Concise 1-line summary of purchased items, invoice number, or date on the receipt")
        ),
        optionalProperties = listOf("category", "note")
    )

    private val stockGeneratorModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_DEFAULT,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = stockSchema
            }
        )
    }

    private val receiptReaderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_DEFAULT,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = receiptSchema
            }
        )
    }

    private val pdfLedgerSchema = Schema.obj(
        properties = mapOf(
            "partyName" to Schema.string(description = "Customer or supplier full name found on the PDF statement"),
            "partyType" to Schema.string(description = "CUSTOMER or SUPPLIER"),
            "phoneNumber" to Schema.string(description = "Phone or WhatsApp number if printed, else empty"),
            "address" to Schema.string(description = "City or shop address if printed, else empty"),
            "openingBalance" to Schema.double(description = "Opening balance before listed entries if stated, else 0.0"),
            "entries" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "dateText" to Schema.string(description = "Exact printed date on this row e.g. 14/03/2026"),
                        "timeText" to Schema.string(description = "Exact printed time on this row e.g. 04:15 PM, or empty if absent"),
                        "type" to Schema.string(description = "GAVE (debit/you gave credit/bill) or RECEIVED (credit/payment received)"),
                        "amount" to Schema.double(description = "Positive transaction amount"),
                        "note" to Schema.string(description = "Item details or remarks on this row"),
                        "billNumber" to Schema.string(description = "Bill/invoice reference number if present")
                    )
                ),
                description = "All ledger rows extracted in chronological order preserving original dates & times"
            )
        ),
        optionalProperties = listOf("phoneNumber", "address", "openingBalance")
    )

    private val pdfLedgerReaderModel by lazy {
        Firebase.ai.generativeModel(
            modelName = MODEL_DEFAULT,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                responseSchema = pdfLedgerSchema
            }
        )
    }

    private val assistantModel by lazy {
        Firebase.ai.generativeModel(modelName = MODEL_DEFAULT)
    }

    suspend fun generateStructuredStock(
        businessName: String,
        businessType: String,
        currencySymbol: String,
        existingItemNames: List<String>
    ): Result<List<AiSuggestedProduct>> {
        return try {
            val prompt = buildString {
                appendLine("Generate 10 practical starter inventory products or services for a small/medium business in Pakistan/South Asia.")
                appendLine("Business Name: \"$businessName\"")
                appendLine("Business Category/Type: \"$businessType\"")
                appendLine("Currency: \"$currencySymbol\"")
                if (existingItemNames.isNotEmpty()) {
                    appendLine("Do NOT duplicate these already existing items: ${existingItemNames.take(30).joinToString(", ")}")
                }
                appendLine("Tailor items specifically to the business name and type (e.g. if crockery/karakri include dinner sets, patila, tea sets; if mobile repairing include back covers, pouches/phosh, chargers, cables, tempered glass, LCDs, charging base; if photostate include B&W photocopy, color print, passport photo, spiral binding, A4 rim, lamination; if hardware include PVC pipe, locks, kabza, screws, paint, brush).")
                appendLine("Use realistic prices in $currencySymbol and keep names clear and concise.")
            }

            val response = withTimeout(60_000L) {
                stockGeneratorModel.generateContent(prompt)
            }
            val jsonText = response.text ?: return Result.failure(IllegalStateException("AI returned an empty stock list."))
            val parsed = parseAiStockJson(jsonText)
            if (parsed.isEmpty()) {
                Result.failure(IllegalStateException("AI did not return any new items."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Stock generation timed out", e)
            Result.failure(IllegalStateException("AI request timed out after 60 seconds. Check internet and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Stock generation failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "AI stock generation failed."))
        }
    }

    suspend fun extractReceiptFromBitmap(
        bitmap: Bitmap,
        currencySymbol: String
    ): Result<AiReceiptExtraction> {
        return try {
            val response = withTimeout(60_000L) {
                receiptReaderModel.generateContent(
                    content {
                        image(bitmap)
                        text(
                            "Read this receipt, handwritten parchi, utility bill, or invoice photo carefully. " +
                                "Extract the final total amount in $currencySymbol, merchant/party/bill title, expense category, and a short summary note."
                        )
                    }
                )
            }
            val jsonText = response.text ?: return Result.failure(IllegalStateException("AI returned empty receipt extraction."))
            Result.success(parseAiReceiptJson(jsonText))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Receipt OCR timed out", e)
            Result.failure(IllegalStateException("Receipt reading timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Receipt OCR failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Could not read receipt photo."))
        }
    }

    suspend fun extractPartyAndLedgerFromPdf(
        pageBitmaps: List<Bitmap>,
        currencySymbol: String
    ): Result<AiImportedPartyLedger> {
        if (pageBitmaps.isEmpty()) {
            return Result.failure(IllegalArgumentException("No PDF pages provided."))
        }
        return try {
            val response = withTimeout(60_000L) {
                pdfLedgerReaderModel.generateContent(
                    content {
                        pageBitmaps.take(6).forEach { image(it) }
                        text(
                            "Extract the party/customer profile (name, CUSTOMER or SUPPLIER, phone, address, opening balance) " +
                                "and ALL ledger/khata transaction rows from this PDF statement in $currencySymbol. " +
                                "CRITICAL: Keep each row's exact printed date in dd/MM/yyyy format (e.g. 14/03/2026) and printed time in hh:mm a format (e.g. 04:15 PM). " +
                                "Classify outgoing credit/sales/you-gave as GAVE and incoming payment/recovery as RECEIVED."
                        )
                    }
                )
            }
            val jsonText = response.text ?: return Result.failure(IllegalStateException("AI returned empty PDF extraction."))
            val parsed = parseAiPdfPartyLedgerJson(jsonText)
            if (parsed.partyName.isBlank() && parsed.entries.isEmpty()) {
                Result.failure(IllegalStateException("Could not find clear party details or ledger rows in the PDF."))
            } else {
                Result.success(parsed)
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "PDF ledger import timed out", e)
            Result.failure(IllegalStateException("PDF reading timed out after 60 seconds. Check internet and retry."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "PDF ledger extraction failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Could not extract party ledger from PDF."))
        }
    }

    fun askAssistantStream(
        question: String,
        businessContextSummary: String,
        chatHistory: List<AiChatMessage> = emptyList()
    ): Flow<String> = flow {
        val sanitizedSummary = sanitizeBusinessContextForAi(businessContextSummary)
        val historyBlock = chatHistory.takeLast(8).joinToString("\n") { msg ->
            val role = if (msg.isFromUser) "USER" else "ASSISTANT"
            "$role: ${msg.text.take(600)}"
        }
        val fullPrompt = buildString {
            appendLine("You are the smart business assistant inside IPKbizpro.")
            appendLine("Reply concisely and clearly in the user's language (Urdu / Roman Urdu / English matching the question). Use practical bullet points and real numbers from the grounded business data below.")
            appendLine("NEVER invent numbers not in the snapshot. NEVER request or output PINs, tokens, or private credentials.")
            appendLine("If the user asks to perform a write action (e.g., create an expense or add a diary reminder), end your reply with a single line starting with ACTION_JSON:{\"type\":\"EXPENSE\"|\"DIARY\",\"title\":\"...\",\"amount\":0.0,\"category\":\"...\"}; otherwise omit ACTION_JSON.")
            appendLine("--- LIVE BUSINESS SNAPSHOT ---")
            appendLine(sanitizedSummary)
            if (historyBlock.isNotBlank()) {
                appendLine("--- RECENT CONVERSATION ---")
                appendLine(historyBlock)
            }
            appendLine("--- USER QUESTION ---")
            appendLine(question)
        }
        val responseStream = assistantModel.generateContentStream(fullPrompt)
        responseStream.collect { chunk ->
            val piece = chunk.text.orEmpty()
            if (piece.isNotEmpty()) emit(piece)
        }
    }

    companion object {
        fun sanitizeBusinessContextForAi(raw: String): String {
            return raw
                .replace(Regex("""(?i)(pin|password|otp|token|secret)\s*[:=]\s*\S+"""), "$1: [REDACTED]")
                .replace(Regex("""[a-zA-Z0-9._%+\-]+@[a-zA-Z0-9.\-]+\.[a-zA-Z]{2,}"""), "[EMAIL]")
        }

        fun generateLocalBusinessInsights(
            todaySalesTotal: Double,
            todayExpensesTotal: Double,
            estimatedProfit: Double,
            lowStockNames: List<String>,
            topDueCustomers: List<Pair<String, Double>>,
            dueRemindersCount: Int,
            currencySymbol: String
        ): List<BusinessInsightCard> {
            val cards = mutableListOf<BusinessInsightCard>()
            cards += BusinessInsightCard(
                id = "profit_pulse",
                title = "Today's Cash & Profit Pulse",
                summary = "Sales: $currencySymbol ${todaySalesTotal.toLong()} • Expense: $currencySymbol ${todayExpensesTotal.toLong()} • Est. Profit: $currencySymbol ${estimatedProfit.toLong()}",
                severity = if (estimatedProfit >= 0) InsightSeverity.POSITIVE else InsightSeverity.WARNING,
                suggestedPrompt = "Explain today's profit, expenses, and how to improve margin."
            )
            if (lowStockNames.isNotEmpty()) {
                cards += BusinessInsightCard(
                    id = "low_stock",
                    title = "${lowStockNames.size} Low Stock Alert(s)",
                    summary = "Reorder soon: ${lowStockNames.take(3).joinToString(", ")}",
                    severity = InsightSeverity.WARNING,
                    suggestedPrompt = "Which low stock items should I reorder first and in what priority?"
                )
            }
            if (topDueCustomers.isNotEmpty()) {
                val top = topDueCustomers.first()
                cards += BusinessInsightCard(
                    id = "receivables",
                    title = "${topDueCustomers.size} Due Customer Accounts",
                    summary = "Highest receivable: ${top.first} ($currencySymbol ${top.second.toLong()})",
                    severity = InsightSeverity.ALERT,
                    suggestedPrompt = "Draft polite Urdu & English payment reminders for my top due customers."
                )
            }
            if (dueRemindersCount > 0) {
                cards += BusinessInsightCard(
                    id = "reminders",
                    title = "$dueRemindersCount Diary Reminder(s) Due",
                    summary = "Pending follow-ups need review today.",
                    severity = InsightSeverity.INFO,
                    suggestedPrompt = "Summarize my pending diary tasks and collection priorities for today."
                )
            }
            return cards
        }

        fun answerOfflineFallback(
            question: String,
            todaySalesTotal: Double,
            todayExpensesTotal: Double,
            estimatedProfit: Double,
            lowStockNames: List<String>,
            topDueCustomers: List<Pair<String, Double>>,
            currencySymbol: String
        ): String {
            val q = question.lowercase()
            return buildString {
                appendLine("Offline Local Summary (Internet unavailable — queued for Gemini when back online):")
                when {
                    q.contains("stock") || q.contains("maal") || q.contains("reorder") -> {
                        if (lowStockNames.isEmpty()) {
                            appendLine("• All tracked stock items are currently above minimum alert levels.")
                        } else {
                            appendLine("• Low stock items (${lowStockNames.size}): ${lowStockNames.take(8).joinToString(", ")}.")
                        }
                    }
                    q.contains("udhar") || q.contains("due") || q.contains("khata") || q.contains("vasool") || q.contains("reminder") -> {
                        if (topDueCustomers.isEmpty()) {
                            appendLine("• No pending customer receivables right now.")
                        } else {
                            appendLine("• Top pending receivables:")
                            topDueCustomers.take(5).forEach { (name, amt) ->
                                appendLine("  - $name: $currencySymbol ${amt.toLong()}")
                            }
                        }
                    }
                    else -> {
                        appendLine("• Today Sales: $currencySymbol ${todaySalesTotal.toLong()}")
                        appendLine("• Today Expenses: $currencySymbol ${todayExpensesTotal.toLong()}")
                        appendLine("• Estimated Net Profit: $currencySymbol ${estimatedProfit.toLong()}")
                        appendLine("• Low Stock Items: ${lowStockNames.size} • Due Accounts: ${topDueCustomers.size}")
                    }
                }
            }.trim()
        }

        fun extractPendingAction(responseText: String): Pair<String, PendingAiAction?> {
            val marker = "ACTION_JSON:"
            val idx = responseText.indexOf(marker)
            if (idx < 0) return responseText to null
            val cleanText = responseText.substring(0, idx).trim()
            val jsonPart = responseText.substring(idx + marker.length).lineSequence().firstOrNull()?.trim().orEmpty()
            return try {
                @Suppress("UNCHECKED_CAST")
                val map = com.squareup.moshi.Moshi.Builder().build()
                    .adapter(Map::class.java)
                    .fromJson(jsonPart) as? Map<String, Any?> ?: return cleanText to null
                val type = (map["type"] as? String).orEmpty().trim().uppercase()
                val title = (map["title"] as? String).orEmpty().trim()
                val rawAmount = (map["amount"] as? Number)?.toDouble() ?: 0.0
                val amount = if (rawAmount.isFinite() && rawAmount >= 0.0) rawAmount else 0.0
                val category = (map["category"] as? String).orEmpty().trim().ifBlank { "Misc" }
                if (title.isBlank() || (type != "EXPENSE" && type != "DIARY")) {
                    cleanText to null
                } else {
                    cleanText to PendingAiAction(type = type, title = title, amount = amount, category = category)
                }
            } catch (_: Exception) {
                cleanText to null
            }
        }

        fun parseAiStockJson(jsonText: String): List<AiSuggestedProduct> {
            val root = JSONObject(jsonText)
            val arr = root.optJSONArray("items") ?: return emptyList()
            val result = mutableListOf<AiSuggestedProduct>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                val purchase = obj.optDouble("purchasePrice", 0.0).let { if (it.isFinite()) it.coerceAtLeast(0.0) else 0.0 }
                val sale = obj.optDouble("salePrice", purchase).let { if (it.isFinite()) it.coerceAtLeast(1.0) else 100.0 }
                val qty = obj.optInt("stockQuantity", 10).coerceAtLeast(0)
                val alert = obj.optInt("lowStockAlert", 5).coerceAtLeast(1)
                val cat = obj.optString("category", "General").trim().ifBlank { "General" }
                val unit = obj.optString("unit", "pcs").trim().ifBlank { "pcs" }
                result.add(
                    AiSuggestedProduct(
                        name = name,
                        category = cat,
                        purchasePrice = purchase,
                        salePrice = sale,
                        stockQuantity = qty,
                        lowStockAlert = alert,
                        unit = unit
                    )
                )
            }
            return result
        }

        fun parseAiReceiptJson(jsonText: String): AiReceiptExtraction {
            val obj = JSONObject(jsonText)
            val amt = obj.optDouble("amount", 0.0).let { if (it.isFinite() && it >= 0.0) it else 0.0 }
            val title = obj.optString("titleOrParty", "").trim()
            val cat = obj.optString("category", "Misc").trim().ifBlank { "Misc" }
            val note = obj.optString("note", "").trim()
            return AiReceiptExtraction(
                amount = amt,
                titleOrParty = title,
                category = cat,
                note = note
            )
        }

        fun parseAiPdfPartyLedgerJson(jsonText: String, fallbackTs: Long = System.currentTimeMillis()): AiImportedPartyLedger {
            val root = JSONObject(jsonText)
            val partyName = root.optString("partyName", "").trim()
            val rawType = root.optString("partyType", "CUSTOMER").trim().uppercase()
            val partyType = if (rawType.contains("SUPP")) "SUPPLIER" else "CUSTOMER"
            val phone = root.optString("phoneNumber", "").trim()
            val address = root.optString("address", "").trim()
            val opening = root.optDouble("openingBalance", 0.0).let { if (it.isFinite()) it else 0.0 }
            val arr = root.optJSONArray("entries")
            val entries = mutableListOf<AiImportedLedgerEntry>()
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val row = arr.optJSONObject(i) ?: continue
                    val amt = row.optDouble("amount", 0.0).let { if (it.isFinite() && it > 0.0) it else 0.0 }
                    if (amt <= 0.0) continue
                    val dateText = row.optString("dateText", "").trim()
                    val timeText = row.optString("timeText", "").trim()
                    val parsedTs = PdfLedgerImportHelper.parseExactEntryDateTimeMillis(dateText, timeText)
                        ?: fallbackTs
                    val rawRowType = row.optString("type", "GAVE").trim().uppercase()
                    val rowType = if (rawRowType.contains("REC") || rawRowType.contains("GOT") || rawRowType.contains("CR")) {
                        "RECEIVED"
                    } else {
                        "GAVE"
                    }
                    val note = row.optString("note", "").trim()
                    val bill = row.optString("billNumber", "").trim()
                    entries.add(
                        AiImportedLedgerEntry(
                            dateText = dateText.ifBlank { PdfLedgerImportHelper.formatDate(parsedTs) },
                            timeText = timeText.ifBlank { PdfLedgerImportHelper.formatTime(parsedTs) },
                            timestampMillis = parsedTs,
                            type = rowType,
                            amount = amt,
                            note = note,
                            billNumber = bill
                        )
                    )
                }
            }
            return AiImportedPartyLedger(
                partyName = partyName,
                partyType = partyType,
                phoneNumber = phone,
                address = address,
                openingBalance = opening,
                entries = entries
            )
        }
    }
}

data class AiChatMessage(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val isFromUser: Boolean,
    val timestampMillis: Long = System.currentTimeMillis(),
    val isOfflineFallback: Boolean = false,
    val isQueuedForOnline: Boolean = false
)

enum class InsightSeverity { POSITIVE, INFO, WARNING, ALERT }

data class BusinessInsightCard(
    val id: String,
    val title: String,
    val summary: String,
    val severity: InsightSeverity,
    val suggestedPrompt: String
)

data class PendingAiAction(
    val type: String, // "EXPENSE" or "DIARY"
    val title: String,
    val amount: Double,
    val category: String
)
