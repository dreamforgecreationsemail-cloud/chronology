package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.ChronologyAiService
import com.example.data.firebase.ChronologyRepository
import com.example.data.model.ChronologyReport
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

class ReportsListViewModel(
    private val repository: ChronologyRepository,
    private val aiService: ChronologyAiService,
    private val currentUserId: String
) : ViewModel() {

    val reportsState: StateFlow<UiState<List<ChronologyReport>>> = repository.observeReports(currentUserId)
        .map<List<ChronologyReport>, UiState<List<ChronologyReport>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing chronology reports", rootError)
            emit(UiState.Error(rootError.message ?: "Failed to load chronology reports."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    private val _generationState = MutableStateFlow<GenerationUiState>(GenerationUiState.Idle)
    val generationState: StateFlow<GenerationUiState> = _generationState.asStateFlow()

    private val _actionMessage = MutableStateFlow<String?>(null)
    val actionMessage: StateFlow<String?> = _actionMessage.asStateFlow()

    fun clearGenerationState() {
        _generationState.value = GenerationUiState.Idle
    }

    fun clearActionMessage() {
        _actionMessage.value = null
    }

    fun generateAndSaveReport(
        appContext: Context,
        titleHint: String,
        category: ReportCategory,
        rawNotes: String,
        imageUris: List<Uri>
    ) {
        val trimmedNotes = rawNotes.trim()
        if (trimmedNotes.isEmpty() && imageUris.isEmpty()) {
            _generationState.value = GenerationUiState.Error(
                "Please paste notes, import a text/crawler file, or attach at least one document photo."
            )
            return
        }

        viewModelScope.launch {
            _generationState.value = GenerationUiState.Generating(
                status = if (imageUris.isNotEmpty()) {
                    "Preparing ${imageUris.size} document image(s) and analyzing timeline..."
                } else {
                    "Extracting dates, events, and timeline gaps..."
                }
            )
            try {
                val bitmaps = imageUris.take(4).mapNotNull { uri ->
                    FileImportHelper.decodeScaledBitmap(appContext.applicationContext, uri)
                }

                val draft = aiService.generateChronology(
                    titleHint = titleHint,
                    preferredCategory = category,
                    rawNotes = trimmedNotes,
                    images = bitmaps,
                    onStreamProgress = { chars ->
                        _generationState.value = GenerationUiState.Generating(
                            status = "Structuring chronological events...",
                            receivedChars = chars
                        )
                    }
                )

                _generationState.value = GenerationUiState.Generating(
                    status = "Saving chronology report..."
                )

                val sourceTextForStorage = buildString {
                    if (trimmedNotes.isNotEmpty()) append(trimmedNotes)
                    if (imageUris.isNotEmpty()) {
                        if (isNotEmpty()) append("\n\n")
                        append("[Analyzed ${imageUris.size} attached document image(s)]")
                    }
                }

                val saveResult = repository.saveGeneratedReport(
                    userId = currentUserId,
                    draft = draft,
                    sourceNotes = sourceTextForStorage
                )
                saveResult.fold(
                    onSuccess = { reportId ->
                        _generationState.value = GenerationUiState.Completed(reportId)
                    },
                    onFailure = { err ->
                        _generationState.value = GenerationUiState.Error(
                            err.localizedMessage ?: "Generated report, but failed to save to cloud."
                        )
                    }
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chronology generation timed out", e)
                _generationState.value = GenerationUiState.Error(
                    "Generation timed out. Try splitting very large logs into smaller batches."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chronology generation failed", e)
                _generationState.value = GenerationUiState.Error(
                    e.localizedMessage ?: "Failed to generate chronology report."
                )
            }
        }
    }

    fun deleteReport(reportId: String) {
        viewModelScope.launch {
            repository.deleteReport(currentUserId, reportId).fold(
                onSuccess = { _actionMessage.value = "Chronology report deleted." },
                onFailure = { err ->
                    _actionMessage.value = err.localizedMessage ?: "Could not delete report."
                }
            )
        }
    }

    private companion object {
        const val TAG = "ReportsListVM"
    }
}
