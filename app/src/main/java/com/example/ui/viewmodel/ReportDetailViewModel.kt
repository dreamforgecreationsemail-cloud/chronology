package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ChronologyAiService
import com.example.data.firebase.ChronologyRepository
import com.example.data.model.ChronologyEvent
import com.example.data.model.ChronologyReport
import com.example.data.model.EventSignificance
import com.example.data.model.ReportCategory
import com.example.util.FileImportHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class ReportDetailViewModel(
    private val repository: ChronologyRepository,
    private val aiService: ChronologyAiService,
    private val currentUserId: String,
    private val reportId: String
) : ViewModel() {

    val reportState: StateFlow<UiState<ChronologyReport?>> =
        repository.observeReport(currentUserId, reportId)
            .map<ChronologyReport?, UiState<ChronologyReport?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing report detail", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load report details."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    val eventsState: StateFlow<UiState<List<ChronologyEvent>>> =
        repository.observeEvents(currentUserId, reportId)
            .map<List<ChronologyEvent>, UiState<List<ChronologyEvent>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing timeline events", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load timeline events."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private val _appendState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val appendState: StateFlow<GenerationUiState> = _appendState.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAppendState() {
        _appendState.value = GenerationUiState.Idle
    }

    fun toggleEventVerified(eventId: String, newVerified: Boolean) {
        viewModelScope.launch {
            repository.toggleEventVerified(currentUserId, reportId, eventId, newVerified).onFailure {
                _feedbackMessage.value = it.localizedMessage ?: "Could not update verification status."
            }
        }
    }

    fun updateReportMetadata(title: String, category: ReportCategory, executiveSummary: String) {
        viewModelScope.launch {
            repository.updateReportSummary(
                userId = currentUserId,
                reportId = reportId,
                title = title,
                category = category,
                executiveSummary = executiveSummary
            ).fold(
                onSuccess = { _feedbackMessage.value = "Report summary updated." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Update failed." }
            )
        }
    }

    fun addManualEvent(
        currentEventCount: Int,
        sortKey: String,
        displayDate: String,
        title: String,
        description: String,
        sourceRef: String,
        significance: EventSignificance,
        participantsCsv: String
    ) {
        viewModelScope.launch {
            val participants = participantsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(20)
            repository.addManualEvent(
                userId = currentUserId,
                reportId = reportId,
                currentEventCount = currentEventCount,
                sortKey = sortKey,
                displayDate = displayDate,
                title = title,
                description = description,
                sourceRef = sourceRef,
                significance = significance,
                participants = participants
            ).fold(
                onSuccess = { _feedbackMessage.value = "Timeline entry added." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not add entry." }
            )
        }
    }

    fun updateEvent(
        eventId: String,
        sortKey: String,
        displayDate: String,
        title: String,
        description: String,
        sourceRef: String,
        significance: EventSignificance,
        participantsCsv: String,
        verified: Boolean
    ) {
        viewModelScope.launch {
            val participants = participantsCsv.split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .take(20)
            repository.updateEvent(
                userId = currentUserId,
                reportId = reportId,
                eventId = eventId,
                sortKey = sortKey,
                displayDate = displayDate,
                title = title,
                description = description,
                sourceRef = sourceRef,
                significance = significance,
                participants = participants,
                verified = verified
            ).fold(
                onSuccess = { _feedbackMessage.value = "Timeline entry updated." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not update entry." }
            )
        }
    }

    fun deleteEvent(eventId: String, currentEventCount: Int) {
        viewModelScope.launch {
            repository.deleteEvent(currentUserId, reportId, eventId, currentEventCount).fold(
                onSuccess = { _feedbackMessage.value = "Timeline entry removed." },
                onFailure = { _feedbackMessage.value = it.localizedMessage ?: "Could not remove entry." }
            )
        }
    }

    fun appendFromNewSource(
        appContext: Context,
        report: ChronologyReport,
        currentEventCount: Int,
        additionalNotes: String,
        imageUris: List<Uri>
    ) {
        val trimmed = additionalNotes.trim()
        if (trimmed.isEmpty() && imageUris.isEmpty()) {
            _appendState.value = GenerationUiState.Error(
                "Add notes, import a file, or attach a document photo first."
            )
            return
        }

        viewModelScope.launch {
            _appendState.value = GenerationUiState.Generating("Extracting additional timeline events...")
            try {
                val bitmaps = imageUris.take(4).mapNotNull { uri ->
                    FileImportHelper.decodeScaledBitmap(appContext.applicationContext, uri)
                }

                val draft = aiService.generateChronology(
                    titleHint = report.title,
                    preferredCategory = report.resolvedCategory(),
                    rawNotes = trimmed,
                    images = bitmaps,
                    onStreamProgress = { chars ->
                        _appendState.value = GenerationUiState.Generating(
                            status = "Formatting extracted events...",
                            receivedChars = chars
                        )
                    }
                )

                val result = repository.appendGeneratedEvents(
                    userId = currentUserId,
                    reportId = reportId,
                    currentEventCount = currentEventCount,
                    draft = draft,
                    appendedNotes = trimmed,
                    existingNotes = report.sourceNotes
                )

                result.fold(
                    onSuccess = { added ->
                        _appendState.value = GenerationUiState.Completed(reportId)
                        _feedbackMessage.value = "Added $added chronological event(s) to this report."
                    },
                    onFailure = { err ->
                        _appendState.value = GenerationUiState.Error(
                            err.localizedMessage ?: "Failed to save new events."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Append chronology timed out", e)
                _appendState.value = GenerationUiState.Error("Request timed out. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Append chronology failed", e)
                _appendState.value = GenerationUiState.Error(
                    e.localizedMessage ?: "Failed to extract additional events."
                )
            }
        }
    }

    private companion object {
        const val TAG = "ReportDetailVM"
    }
}
