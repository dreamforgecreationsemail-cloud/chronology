package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ChronologyEvent
import com.example.data.model.ChronologyReport
import com.example.data.model.EventSignificance
import com.example.ui.components.CreateChronologySheet
import com.example.ui.components.EventEditorDialog
import com.example.ui.components.ReportMetadataDialog
import com.example.ui.viewmodel.GenerationUiState
import com.example.ui.viewmodel.ReportDetailViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.ReportFormatter
import com.example.util.rememberTtsSpeaker
import kotlinx.coroutines.launch

private enum class TimelineFilter(val label: String) {
    ALL("All"),
    PRIORITY("Critical & High"),
    UNVERIFIED("Needs Review")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ReportDetailScreen(
    viewModel: ReportDetailViewModel,
    speechRate: Float,
    onChangeSpeechRate: (Float) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val ttsSpeaker = rememberTtsSpeaker()
    val snackbarHostState = remember { SnackbarHostState() }

    val reportState by viewModel.reportState.collectAsStateWithLifecycle()
    val eventsState by viewModel.eventsState.collectAsStateWithLifecycle()
    val appendState by viewModel.appendState.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    var newestFirst by rememberSaveable { mutableStateOf(false) }
    var timelineFilter by rememberSaveable { mutableStateOf(TimelineFilter.ALL) }
    var showAppendSheet by rememberSaveable { mutableStateOf(false) }
    var showEditReportDialog by remember { mutableStateOf(false) }
    var showAddEventDialog by remember { mutableStateOf(false) }
    var editingEvent by remember { mutableStateOf<ChronologyEvent?>(null) }
    var eventToDelete by remember { mutableStateOf<ChronologyEvent?>(null) }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearFeedback()
        }
    }

    LaunchedEffect(appendState) {
        if (appendState is GenerationUiState.Completed) {
            showAppendSheet = false
            viewModel.clearAppendState()
        }
    }

    val currentReport = (reportState as? UiState.Success)?.data
    val allEvents = (eventsState as? UiState.Success)?.data.orEmpty()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(
                        onClick = {
                            ttsSpeaker.stop()
                            onBack()
                        },
                        modifier = Modifier.testTag("back_to_reports_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to reports list"
                        )
                    }
                },
                title = {
                    Text(
                        text = currentReport?.title ?: "Chronology Report",
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (currentReport != null) {
                        IconButton(
                            onClick = {
                                val text = ReportFormatter.formatPlainText(currentReport, allEvents)
                                clipboard.setText(AnnotatedString(text))
                                scope.launch {
                                    snackbarHostState.showSnackbar("Full chronology report copied.")
                                }
                            },
                            modifier = Modifier.testTag("copy_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copy full chronology report"
                            )
                        }
                        IconButton(
                            onClick = {
                                val text = ReportFormatter.formatPlainText(currentReport, allEvents)
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, currentReport.title)
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(
                                    Intent.createChooser(sendIntent, "Share Chronology Report")
                                )
                            },
                            modifier = Modifier.testTag("share_report_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share chronology report"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val rState = reportState) {
                is UiState.Loading -> {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }

                is UiState.Error -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = rState.message,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                }

                is UiState.Success -> {
                    val report = rState.data
                    if (report == null) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "This chronology report is no longer available.",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    } else {
                        val visibleEvents = remember(allEvents, newestFirst, timelineFilter) {
                            val filtered = when (timelineFilter) {
                                TimelineFilter.ALL -> allEvents
                                TimelineFilter.PRIORITY -> allEvents.filter {
                                    val sig = it.resolvedSignificance()
                                    sig == EventSignificance.CRITICAL || sig == EventSignificance.HIGH
                                }
                                TimelineFilter.UNVERIFIED -> allEvents.filter { !it.verified }
                            }
                            if (newestFirst) filtered.reversed() else filtered
                        }

                        val isSpeakingFull = ttsSpeaker.isSpeaking && ttsSpeaker.activeTag == "full_report"

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 780.dp),
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            // Spoken Audio Read-Aloud Strip (Accessibility-First)
                            item(key = "tts_strip") {
                                Card(
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.primaryContainer
                                    ),
                                    shape = MaterialTheme.shapes.large,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Spoken Audio Report",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.semantics { heading() }
                                            )
                                            Button(
                                                onClick = {
                                                    if (isSpeakingFull) {
                                                        ttsSpeaker.stop()
                                                    } else {
                                                        val narrative = ReportFormatter.formatSpokenNarrative(
                                                            report = report,
                                                            events = visibleEvents
                                                        )
                                                        ttsSpeaker.speak(
                                                            text = narrative,
                                                            tag = "full_report",
                                                            speechRate = speechRate
                                                        )
                                                    }
                                                },
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = if (isSpeakingFull) {
                                                        MaterialTheme.colorScheme.error
                                                    } else {
                                                        MaterialTheme.colorScheme.primary
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .height(48.dp)
                                                    .testTag("read_aloud_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (isSpeakingFull) {
                                                        Icons.Default.Stop
                                                    } else {
                                                        Icons.AutoMirrored.Filled.VolumeUp
                                                    },
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(if (isSpeakingFull) "Stop Reading" else "Read Aloud")
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "Speed:",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                            listOf(0.85f to "0.85x", 1.0f to "1.0x", 1.25f to "1.25x", 1.5f to "1.5x").forEach { (rate, label) ->
                                                FilterChip(
                                                    selected = kotlin.math.abs(speechRate - rate) < 0.05f,
                                                    onClick = { onChangeSpeechRate(rate) },
                                                    label = { Text(label) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            // Overview & Executive Summary Card
                            item(key = "overview") {
                                ReportOverviewCard(
                                    report = report,
                                    eventCount = allEvents.size,
                                    onEditSummary = { showEditReportDialog = true }
                                )
                            }

                            // Flagged Gaps & Conflicts Alert
                            if (report.gapsAndConflicts.isNotEmpty()) {
                                item(key = "gaps") {
                                    GapsCard(gaps = report.gapsAndConflicts)
                                }
                            }

                            // Timeline Section Controls
                            item(key = "timeline_controls") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Chronological Timeline (${visibleEvents.size})",
                                            style = MaterialTheme.typography.headlineSmall,
                                            modifier = Modifier
                                                .weight(1f)
                                                .semantics { heading() }
                                        )
                                        OutlinedButton(
                                            onClick = { newestFirst = !newestFirst },
                                            modifier = Modifier
                                                .height(48.dp)
                                                .testTag("toggle_sort_order_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.SwapVert,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (newestFirst) "Newest First" else "Oldest First")
                                        }
                                    }

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        TimelineFilter.entries.forEach { f ->
                                            FilterChip(
                                                selected = timelineFilter == f,
                                                onClick = { timelineFilter = f },
                                                label = { Text(f.label) }
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                viewModel.clearAppendState()
                                                showAppendSheet = true
                                            },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("ai_append_events_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AutoAwesome,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("AI Extract More")
                                        }

                                        OutlinedButton(
                                            onClick = { showAddEventDialog = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("add_manual_event_button")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Add,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Add Entry")
                                        }
                                    }
                                }
                            }

                            when (val eState = eventsState) {
                                is UiState.Loading -> {
                                    item(key = "events_loading") {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(24.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            CircularProgressIndicator()
                                        }
                                    }
                                }

                                is UiState.Error -> {
                                    item(key = "events_error") {
                                        Surface(
                                            color = MaterialTheme.colorScheme.errorContainer,
                                            shape = MaterialTheme.shapes.medium,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = eState.message,
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                modifier = Modifier.padding(16.dp)
                                            )
                                        }
                                    }
                                }

                                is UiState.Success -> {
                                    if (visibleEvents.isEmpty()) {
                                        item(key = "events_empty") {
                                            Surface(
                                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                                shape = MaterialTheme.shapes.medium,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = "No timeline entries match this filter yet.",
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.padding(20.dp)
                                                )
                                            }
                                        }
                                    } else {
                                        itemsIndexed(
                                            items = visibleEvents,
                                            key = { _, item -> item.id }
                                        ) { index, event ->
                                            TimelineEventRow(
                                                event = event,
                                                index = index,
                                                isFirst = index == 0,
                                                isLast = index == visibleEvents.lastIndex,
                                                isSpeakingThis = ttsSpeaker.isSpeaking &&
                                                    ttsSpeaker.activeTag == "evt_${event.id}",
                                                onSpeakEvent = {
                                                    if (ttsSpeaker.isSpeaking &&
                                                        ttsSpeaker.activeTag == "evt_${event.id}"
                                                    ) {
                                                        ttsSpeaker.stop()
                                                    } else {
                                                        ttsSpeaker.speak(
                                                            text = ReportFormatter.formatSingleEventSpoken(
                                                                event,
                                                                index
                                                            ),
                                                            tag = "evt_${event.id}",
                                                            speechRate = speechRate
                                                        )
                                                    }
                                                },
                                                onToggleVerified = {
                                                    viewModel.toggleEventVerified(
                                                        eventId = event.id,
                                                        newVerified = !event.verified
                                                    )
                                                },
                                                onEdit = { editingEvent = event },
                                                onDelete = { eventToDelete = event }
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

    if (showAppendSheet && currentReport != null) {
        CreateChronologySheet(
            sheetTitle = "Add More Notes or Photos",
            submitLabel = "Extract & Append Events",
            showTitleAndCategory = false,
            initialCategory = currentReport.resolvedCategory(),
            generationState = appendState,
            onDismiss = {
                viewModel.clearAppendState()
                showAppendSheet = false
            },
            onSubmit = { _, _, notes, images ->
                viewModel.appendFromNewSource(
                    appContext = context,
                    report = currentReport,
                    currentEventCount = allEvents.size,
                    additionalNotes = notes,
                    imageUris = images
                )
            }
        )
    }

    if (showEditReportDialog && currentReport != null) {
        ReportMetadataDialog(
            report = currentReport,
            onDismiss = { showEditReportDialog = false },
            onSave = { title, category, summary ->
                viewModel.updateReportMetadata(title, category, summary)
                showEditReportDialog = false
            }
        )
    }

    if (showAddEventDialog) {
        EventEditorDialog(
            initialEvent = null,
            onDismiss = { showAddEventDialog = false },
            onSave = { sortKey, displayDate, title, description, sourceRef, significance, participantsCsv ->
                viewModel.addManualEvent(
                    currentEventCount = allEvents.size,
                    sortKey = sortKey,
                    displayDate = displayDate,
                    title = title,
                    description = description,
                    sourceRef = sourceRef,
                    significance = significance,
                    participantsCsv = participantsCsv
                )
                showAddEventDialog = false
            }
        )
    }

    editingEvent?.let { target ->
        EventEditorDialog(
            initialEvent = target,
            onDismiss = { editingEvent = null },
            onSave = { sortKey, displayDate, title, description, sourceRef, significance, participantsCsv ->
                viewModel.updateEvent(
                    eventId = target.id,
                    sortKey = sortKey,
                    displayDate = displayDate,
                    title = title,
                    description = description,
                    sourceRef = sourceRef,
                    significance = significance,
                    participantsCsv = participantsCsv,
                    verified = target.verified
                )
                editingEvent = null
            }
        )
    }

    eventToDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { eventToDelete = null },
            title = { Text("Remove Timeline Entry?") },
            text = { Text("Remove \"${target.title}\" (${target.displayDate}) from this chronology?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteEvent(target.id, allEvents.size)
                        eventToDelete = null
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { eventToDelete = null },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportOverviewCard(
    report: ChronologyReport,
    eventCount: Int,
    onEditSummary: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = report.resolvedCategory().label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    if (report.dateRangeLabel.isNotBlank()) {
                        Text(
                            text = report.dateRangeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                }
                IconButton(
                    onClick = onEditSummary,
                    modifier = Modifier.testTag("edit_report_summary_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit report title and executive summary"
                    )
                }
            }

            Text(
                text = report.title,
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.semantics { heading() }
            )

            Text(
                text = "Executive Summary ($eventCount events)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() }
            )

            Text(
                text = report.executiveSummary.ifBlank { "No executive summary recorded." },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (report.keyEntities.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Key People & Organizations",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.semantics { heading() }
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        report.keyEntities.forEach { entity ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = entity,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GapsCard(gaps: List<String>) {
    Surface(
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Text(
                    text = "Flagged Gaps & Conflicts",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.semantics { heading() }
                )
            }
            gaps.forEachIndexed { idx, item ->
                Text(
                    text = "${idx + 1}. $item",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimelineEventRow(
    event: ChronologyEvent,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    isSpeakingThis: Boolean,
    onSpeakEvent: () -> Unit,
    onToggleVerified: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val spineColor = MaterialTheme.colorScheme.outline
    val nodeColor = when (event.resolvedSignificance()) {
        EventSignificance.CRITICAL -> MaterialTheme.colorScheme.error
        EventSignificance.HIGH -> MaterialTheme.colorScheme.tertiary
        EventSignificance.STANDARD -> MaterialTheme.colorScheme.primary
        EventSignificance.BACKGROUND -> MaterialTheme.colorScheme.secondary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        // Custom vertical timeline spine & node
        Box(
            modifier = Modifier
                .width(28.dp)
                .fillMaxHeight()
                .drawBehind {
                    val centerX = size.width / 2f
                    val nodeY = 28.dp.toPx()
                    val strokeW = 2.5.dp.toPx()
                    if (!isFirst) {
                        drawLine(
                            color = spineColor,
                            start = Offset(centerX, 0f),
                            end = Offset(centerX, nodeY),
                            strokeWidth = strokeW
                        )
                    }
                    if (!isLast) {
                        drawLine(
                            color = spineColor,
                            start = Offset(centerX, nodeY),
                            end = Offset(centerX, size.height),
                            strokeWidth = strokeW
                        )
                    }
                    drawCircle(
                        color = nodeColor,
                        radius = 7.dp.toPx(),
                        center = Offset(centerX, nodeY)
                    )
                }
        )

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(
                width = if (event.resolvedSignificance() == EventSignificance.CRITICAL) 1.5.dp else 1.dp,
                color = if (event.resolvedSignificance() == EventSignificance.CRITICAL) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 4.dp)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "#${index + 1} • ${event.displayDate}",
                        style = MaterialTheme.typography.labelMedium,
                        color = nodeColor,
                        modifier = Modifier.weight(1f)
                    )
                    Surface(
                        color = when (event.resolvedSignificance()) {
                            EventSignificance.CRITICAL -> MaterialTheme.colorScheme.errorContainer
                            EventSignificance.HIGH -> MaterialTheme.colorScheme.tertiaryContainer
                            EventSignificance.STANDARD -> MaterialTheme.colorScheme.primaryContainer
                            EventSignificance.BACKGROUND -> MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = event.resolvedSignificance().label.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = event.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                if (event.participants.isNotEmpty() || event.sourceRef.isNotBlank()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (event.sourceRef.isNotBlank()) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "Source: ${event.sourceRef}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                        event.participants.forEach { person ->
                            Surface(
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = person,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onSpeakEvent) {
                            Icon(
                                imageVector = if (isSpeakingThis) {
                                    Icons.Default.Stop
                                } else {
                                    Icons.AutoMirrored.Filled.VolumeUp
                                },
                                contentDescription = if (isSpeakingThis) {
                                    "Stop reading event ${event.title}"
                                } else {
                                    "Read event ${event.title} aloud"
                                }
                            )
                        }
                        IconButton(onClick = onToggleVerified) {
                            Icon(
                                imageVector = if (event.verified) {
                                    Icons.Default.CheckCircle
                                } else {
                                    Icons.Default.RadioButtonUnchecked
                                },
                                contentDescription = if (event.verified) {
                                    "Mark event ${event.title} as unverified"
                                } else {
                                    "Mark event ${event.title} as verified"
                                },
                                tint = if (event.verified) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit event ${event.title}"
                            )
                        }
                        IconButton(onClick = onDelete) {
                            Icon(
                                imageVector = Icons.Default.DeleteOutline,
                                contentDescription = "Delete event ${event.title}"
                            )
                        }
                    }
                }
            }
        }
    }
}
