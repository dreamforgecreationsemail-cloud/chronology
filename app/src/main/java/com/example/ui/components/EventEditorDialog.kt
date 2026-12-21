package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ChronologyEvent
import com.example.data.model.ChronologyReport
import com.example.data.model.EventSignificance
import com.example.data.model.ReportCategory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventEditorDialog(
    initialEvent: ChronologyEvent?,
    onDismiss: () -> Unit,
    onSave: (
        sortKey: String,
        displayDate: String,
        title: String,
        description: String,
        sourceRef: String,
        significance: EventSignificance,
        participantsCsv: String
    ) -> Unit
) {
    var sortKey by remember { mutableStateOf(initialEvent?.sortKey ?: "2025-01-01") }
    var displayDate by remember { mutableStateOf(initialEvent?.displayDate ?: "") }
    var title by remember { mutableStateOf(initialEvent?.title ?: "") }
    var description by remember { mutableStateOf(initialEvent?.description ?: "") }
    var sourceRef by remember { mutableStateOf(initialEvent?.sourceRef ?: "") }
    var significance by remember {
        mutableStateOf(initialEvent?.resolvedSignificance() ?: EventSignificance.STANDARD)
    }
    var participantsCsv by remember {
        mutableStateOf(initialEvent?.participants?.joinToString(", ") ?: "")
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initialEvent == null) "Add Timeline Entry" else "Edit Timeline Entry",
                style = MaterialTheme.typography.headlineSmall
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = displayDate,
                    onValueChange = { displayDate = it.take(80) },
                    label = { Text("Display Date (e.g., March 15, 2025)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sortKey,
                    onValueChange = { sortKey = it.take(40) },
                    label = { Text("Sort Date Key (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(200) },
                    label = { Text("Event Headline") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(4000) },
                    label = { Text("Event Details") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = sourceRef,
                    onValueChange = { sourceRef = it.take(240) },
                    label = { Text("Source Reference (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = participantsCsv,
                    onValueChange = { participantsCsv = it.take(300) },
                    label = { Text("People / Agencies (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Importance", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EventSignificance.entries.forEach { sig ->
                        FilterChip(
                            selected = significance == sig,
                            onClick = { significance = sig },
                            label = { Text(sig.label) }
                        )
                    }
                }
                if (validationError != null) {
                    Text(
                        text = validationError.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isEmpty() || description.trim().isEmpty()) {
                        validationError = "Headline and details are required."
                        return@Button
                    }
                    onSave(
                        sortKey.trim().ifEmpty { "0000-00-00" },
                        displayDate.trim().ifEmpty { sortKey.trim().ifEmpty { "Date Unspecified" } },
                        title.trim(),
                        description.trim(),
                        sourceRef.trim(),
                        significance,
                        participantsCsv
                    )
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_event_dialog_button")
            ) {
                Text("Save Entry")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReportMetadataDialog(
    report: ChronologyReport,
    onDismiss: () -> Unit,
    onSave: (title: String, category: ReportCategory, executiveSummary: String) -> Unit
) {
    var title by remember { mutableStateOf(report.title) }
    var category by remember { mutableStateOf(report.resolvedCategory()) }
    var summary by remember { mutableStateOf(report.executiveSummary) }
    var errorText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Edit Report Summary", style = MaterialTheme.typography.headlineSmall)
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(200) },
                    label = { Text("Report Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Category", style = MaterialTheme.typography.titleSmall)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ReportCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = summary,
                    onValueChange = { summary = it.take(8000) },
                    label = { Text("Executive Summary") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorText != null) {
                    Text(
                        text = errorText.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.trim().isEmpty()) {
                        errorText = "Report title cannot be empty."
                        return@Button
                    }
                    onSave(title.trim(), category, summary.trim())
                },
                modifier = Modifier
                    .height(48.dp)
                    .testTag("save_report_summary_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.height(48.dp)
            ) {
                Text("Cancel")
            }
        }
    )
}
