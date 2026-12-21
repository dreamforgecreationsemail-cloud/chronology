package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties

enum class ReportCategory(val label: String) {
    LEGAL("Legal"),
    MEDICAL("Medical"),
    ADVOCACY("Advocacy"),
    INCIDENT("Incident"),
    RESEARCH("Research"),
    GENERAL("General");

    companion object {
        fun safeFromRaw(raw: String?): ReportCategory =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: GENERAL
    }
}

enum class EventSignificance(val label: String) {
    CRITICAL("Critical"),
    HIGH("High"),
    STANDARD("Standard"),
    BACKGROUND("Background");

    companion object {
        fun safeFromRaw(raw: String?): EventSignificance =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) } ?: STANDARD
    }
}

@Keep
@IgnoreExtraProperties
data class ChronologyReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = ReportCategory.GENERAL.name,
    val executiveSummary: String = "",
    val sourceNotes: String = "",
    val gapsAndConflicts: List<String> = emptyList(),
    val keyEntities: List<String> = emptyList(),
    val dateRangeLabel: String = "",
    val eventCount: Long = 0L,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedCategory(): ReportCategory = ReportCategory.safeFromRaw(category)

    fun toCreateMap(ownerUid: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "title" to title.trim().take(200).ifEmpty { "Untitled Chronology" },
        "category" to ReportCategory.safeFromRaw(category).name,
        "executiveSummary" to executiveSummary.trim().take(8000),
        "sourceNotes" to sourceNotes.trim().take(30000),
        "gapsAndConflicts" to gapsAndConflicts.map { it.trim().take(300) }.filter { it.isNotEmpty() }.take(30),
        "keyEntities" to keyEntities.map { it.trim().take(120) }.filter { it.isNotEmpty() }.take(30),
        "dateRangeLabel" to dateRangeLabel.trim().take(160),
        "eventCount" to eventCount.coerceIn(0L, 500L),
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

@Keep
@IgnoreExtraProperties
data class ChronologyEvent(
    @DocumentId val id: String = "",
    val userId: String = "",
    val reportId: String = "",
    val sortKey: String = "0000-00-00",
    val displayDate: String = "",
    val title: String = "",
    val description: String = "",
    val sourceRef: String = "",
    val significance: String = EventSignificance.STANDARD.name,
    val participants: List<String> = emptyList(),
    val verified: Boolean = false,
    val createdAt: Timestamp? = null,
    val updatedAt: Timestamp? = null
) {
    fun resolvedSignificance(): EventSignificance = EventSignificance.safeFromRaw(significance)

    fun toCreateMap(ownerUid: String, parentReportId: String): Map<String, Any> = mapOf(
        "userId" to ownerUid,
        "reportId" to parentReportId,
        "sortKey" to sortKey.trim().take(40).ifEmpty { "0000-00-00" },
        "displayDate" to displayDate.trim().take(80).ifEmpty { "Date Unspecified" },
        "title" to title.trim().take(200).ifEmpty { "Timeline Event" },
        "description" to description.trim().take(4000).ifEmpty { "No description provided." },
        "sourceRef" to sourceRef.trim().take(240),
        "significance" to EventSignificance.safeFromRaw(significance).name,
        "participants" to participants.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(20),
        "verified" to verified,
        "createdAt" to FieldValue.serverTimestamp(),
        "updatedAt" to FieldValue.serverTimestamp()
    )
}

data class GeneratedEventDraft(
    val sortKey: String,
    val displayDate: String,
    val title: String,
    val description: String,
    val sourceRef: String,
    val significance: EventSignificance,
    val participants: List<String>
)

data class GeneratedChronologyDraft(
    val title: String,
    val category: ReportCategory,
    val executiveSummary: String,
    val dateRangeLabel: String,
    val keyEntities: List<String>,
    val gapsAndConflicts: List<String>,
    val events: List<GeneratedEventDraft>
)
