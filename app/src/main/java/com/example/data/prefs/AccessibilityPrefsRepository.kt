package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.accessibilityDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "chronology_accessibility_prefs"
)

data class AccessibilityPreferences(
    val highContrast: Boolean = false,
    val speechRate: Float = 1.0f
)

class AccessibilityPrefsRepository(private val context: Context) {
    private object Keys {
        val HIGH_CONTRAST = booleanPreferencesKey("high_contrast")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
    }

    val preferences: Flow<AccessibilityPreferences> = context.accessibilityDataStore.data.map { prefs ->
        AccessibilityPreferences(
            highContrast = prefs[Keys.HIGH_CONTRAST] ?: false,
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.75f, 1.75f)
        )
    }

    suspend fun setHighContrast(enabled: Boolean) {
        context.accessibilityDataStore.edit { prefs ->
            prefs[Keys.HIGH_CONTRAST] = enabled
        }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.accessibilityDataStore.edit { prefs ->
            prefs[Keys.SPEECH_RATE] = rate.coerceIn(0.75f, 1.75f)
        }
    }
}
