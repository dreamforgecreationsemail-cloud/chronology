package com.example.util

import com.example.data.model.ChronologyEvent
import com.example.data.model.ChronologyReport

object ReportFormatter {
    fun formatPlainText(
        report: ChronologyReport,
        events: List<ChronologyEvent>
    ): String = buildString {
        appendLine("CHRONOLOGY REPORT: ${report.title}")
        appendLine("Category: ${report.resolvedCategory().label}")
        if (report.dateRangeLabel.isNotBlank()) {
            appendLine("Date Span: ${report.dateRangeLabel}")
        }
        appendLine("Total Events: ${events.size}")
        appendLine()

        if (report.executiveSummary.isNotBlank()) {
            appendLine("EXECUTIVE SUMMARY")
            appendLine(report.executiveSummary)
            appendLine()
        }

        if (report.keyEntities.isNotEmpty()) {
            appendLine("KEY PEOPLE & ORGANIZATIONS")
            appendLine(report.keyEntities.joinToString(", "))
            appendLine()
        }

        if (report.gapsAndConflicts.isNotEmpty()) {
            appendLine("FLAGGED GAPS & CONFLICTS")
            report.gapsAndConflicts.forEachIndexed { index, gap ->
                appendLine("${index + 1}. $gap")
            }
            appendLine()
        }

        appendLine("CHRONOLOGICAL TIMELINE")
        if (events.isEmpty()) {
            appendLine("No timeline events recorded yet.")
        } else {
            events.forEachIndexed { index, event ->
                appendLine()
                append("${index + 1}. [${event.displayDate}] ${event.title}")
                if (event.verified) append(" (Verified)")
                appendLine()
                appendLine("   Importance: ${event.resolvedSignificance().label}")
                appendLine("   Details: ${event.description}")
                if (event.participants.isNotEmpty()) {
                    appendLine("   Involved: ${event.participants.joinToString(", ")}")
                }
                if (event.sourceRef.isNotBlank()) {
                    appendLine("   Source: ${event.sourceRef}")
                }
            }
        }
    }.trim()

    fun formatSpokenNarrative(
        report: ChronologyReport,
        events: List<ChronologyEvent>
    ): String = buildString {
        append("Chronology Report: ${report.title}. ")
        append("Category: ${report.resolvedCategory().label}. ")
        if (report.dateRangeLabel.isNotBlank()) {
            append("Covering ${report.dateRangeLabel}. ")
        }
        if (report.executiveSummary.isNotBlank()) {
            append("Executive Summary: ${report.executiveSummary} ")
        }
        if (report.gapsAndConflicts.isNotEmpty()) {
            append("Flagged gaps or conflicts: ")
            report.gapsAndConflicts.forEachIndexed { idx, gap ->
                append("Item ${idx + 1}: $gap. ")
            }
        }
        append("Timeline has ${events.size} events. ")
        events.forEachIndexed { idx, event ->
            append("Event ${idx + 1}, ${event.displayDate}: ${event.title}. ")
            append("${event.description} ")
            if (event.sourceRef.isNotBlank()) {
                append("Source: ${event.sourceRef}. ")
            }
        }
    }.trim()

    fun formatSingleEventSpoken(event: ChronologyEvent, index: Int): String = buildString {
        append("Event ${index + 1}. Date: ${event.displayDate}. ")
        append("${event.title}. ")
        append("${event.description} ")
        if (event.participants.isNotEmpty()) {
            append("Involved: ${event.participants.joinToString(", ")}. ")
        }
        if (event.sourceRef.isNotBlank()) {
            append("Source: ${event.sourceRef}.")
        }
    }.trim()
}
