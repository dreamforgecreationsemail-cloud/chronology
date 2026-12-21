package com.example.data.firebase

import android.graphics.Bitmap
import android.util.Log
import com.example.data.model.EventSignificance
import com.example.data.model.GeneratedChronologyDraft
import com.example.data.model.GeneratedEventDraft
import com.example.data.model.ReportCategory
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

class ChronologyAiService {
    private val chronologySchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Clear, descriptive title for the chronology report"),
            "category" to Schema.enumeration(
                values = ReportCategory.entries.map { it.name },
                description = "Best matching category for this chronology"
            ),
            "executiveSummary" to Schema.string(
                description = "Concise 2-4 sentence factual summary of the timeline and key turning points"
            ),
            "dateRangeLabel" to Schema.string(
                description = "Overall date span covered, e.g. 'Jan 2024 - Mar 2025' or 'Single Date'"
            ),
            "keyEntities" to Schema.array(
                items = Schema.string(),
                description = "List of key people, agencies, clinics, or organizations mentioned"
            ),
            "gapsAndConflicts" to Schema.array(
                items = Schema.string(),
                description = "List of missing date periods, unclear dates, or conflicting facts found in the source material"
            ),
            "events" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "sortKey" to Schema.string(
                            description = "ISO-style sortable key like '2024-03-15', '2024-03-00' if day unknown, or '0000-00-00' if undated"
                        ),
                        "displayDate" to Schema.string(
                            description = "Readable date string such as 'March 15, 2024', 'March 2024', or 'Date Unspecified'"
                        ),
                        "title" to Schema.string(description = "Concise factual headline for the event"),
                        "description" to Schema.string(description = "Detailed objective summary of what occurred"),
                        "sourceRef" to Schema.string(description = "Source citation, file/row label, or 'User Notes'"),
                        "significance" to Schema.enumeration(
                            values = EventSignificance.entries.map { it.name },
                            description = "Importance tier of this event"
                        ),
                        "participants" to Schema.array(
                            items = Schema.string(),
                            description = "People or organizations involved in this event"
                        )
                    )
                ),
                description = "Chronologically ordered list of events from earliest to latest"
            )
        )
    )

    private val sharedSystemInstruction = content {
        text(
            """
            You are an expert Chronology Report Analyst assisting a user who relies on clear, accurate, screen-reader-friendly timelines.
            Extract every dated or sequential event from the provided notes, imported text/crawler logs, and document images.
            Rules:
            1. Never invent dates, facts, or quotes not grounded in the provided inputs.
            2. Normalize dates into sortKey (YYYY-MM-DD, using YYYY-MM-00 or YYYY-00-00 for partial dates, or 0000-00-00 if undated) and order events chronologically from earliest to latest.
            3. Flag missing intervals, ambiguous dates, or contradictions in gapsAndConflicts.
            4. Write clearly and objectively so the report is easy to listen to via Text-to-Speech or TalkBack.
            5. Keep each description concise, complete, and factual.
            """.trimIndent()
        )
    }

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = chronologySchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = sharedSystemInstruction
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = sharedSystemInstruction
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(block: suspend (GenerativeModel) -> T): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateChronology(
        titleHint: String,
        preferredCategory: ReportCategory,
        rawNotes: String,
        images: List<Bitmap>,
        onStreamProgress: (Int) -> Unit = {}
    ): GeneratedChronologyDraft {
        val prompt: Content = content {
            val header = buildString {
                appendLine("Create a structured chronology report from the materials below.")
                if (titleHint.isNotBlank()) {
                    appendLine("Preferred report title: ${titleHint.trim()}")
                }
                appendLine("Preferred category (adjust only if clearly another domain): ${preferredCategory.name}")
                if (rawNotes.isNotBlank()) {
                    appendLine()
                    appendLine("=== SOURCE NOTES / IMPORTED LOGS ===")
                    appendLine(rawNotes.trim().take(28_000))
                }
                if (images.isNotEmpty()) {
                    appendLine()
                    appendLine("Also analyze the ${images.size} attached document image(s) and extract all dated events, correspondence dates, and details.")
                }
            }
            text(header)
            images.take(4).forEach { bitmap ->
                image(bitmap)
            }
        }

        val jsonString = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                    onStreamProgress(buffer.length)
                }
            }
            buffer.toString()
        }

        if (jsonString.isBlank()) {
            throw IllegalStateException("AI returned an empty chronology response. Please try again.")
        }

        return parseDraft(jsonString, titleHint, preferredCategory)
    }

    private fun parseDraft(
        jsonString: String,
        titleHint: String,
        preferredCategory: ReportCategory
    ): GeneratedChronologyDraft {
        val root = JSONObject(jsonString)
        val parsedTitle = root.optString("title", "").trim()
            .ifEmpty { titleHint.trim().ifEmpty { "Chronology Report" } }
            .take(200)
        val parsedCategory = ReportCategory.safeFromRaw(root.optString("category", preferredCategory.name))
        val summary = root.optString("executiveSummary", "").trim().take(8000)
        val dateRange = root.optString("dateRangeLabel", "").trim().take(160)

        val keyEntities = buildList {
            val arr = root.optJSONArray("keyEntities")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v.take(120))
                }
            }
        }.take(30)

        val gaps = buildList {
            val arr = root.optJSONArray("gapsAndConflicts")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i, "").trim()
                    if (v.isNotEmpty()) add(v.take(300))
                }
            }
        }.take(30)

        val events = buildList {
            val arr = root.optJSONArray("events")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title", "").trim().take(200)
                    val desc = obj.optString("description", "").trim().take(4000)
                    if (title.isEmpty() && desc.isEmpty()) continue
                    val participants = buildList {
                        val pArr = obj.optJSONArray("participants")
                        if (pArr != null) {
                            for (j in 0 until pArr.length()) {
                                val p = pArr.optString(j, "").trim()
                                if (p.isNotEmpty()) add(p.take(100))
                            }
                        }
                    }.take(20)
                    add(
                        GeneratedEventDraft(
                            sortKey = obj.optString("sortKey", "0000-00-00").trim().take(40).ifEmpty { "0000-00-00" },
                            displayDate = obj.optString("displayDate", "Date Unspecified").trim().take(80).ifEmpty { "Date Unspecified" },
                            title = title.ifEmpty { "Chronology Event" },
                            description = desc.ifEmpty { title },
                            sourceRef = obj.optString("sourceRef", "").trim().take(240),
                            significance = EventSignificance.safeFromRaw(obj.optString("significance", "STANDARD")),
                            participants = participants
                        )
                    )
                }
            }
        }.sortedBy { it.sortKey }

        return GeneratedChronologyDraft(
            title = parsedTitle,
            category = parsedCategory,
            executiveSummary = summary,
            dateRangeLabel = dateRange,
            keyEntities = keyEntities,
            gapsAndConflicts = gaps,
            events = events
        )
    }

    private companion object {
        const val TAG = "ChronologyAiService"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
