package com.example.ui.viewmodel

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface GenerationUiState {
    data object Idle : GenerationUiState
    data class Generating(val status: String, val receivedChars: Int = 0) : GenerationUiState
    data class Completed(val reportId: String) : GenerationUiState
    data class Error(val message: String) : GenerationUiState
}
