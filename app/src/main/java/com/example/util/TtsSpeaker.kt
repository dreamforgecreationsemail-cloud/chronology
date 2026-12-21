package com.example.util

import android.content.Context
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale
import java.util.UUID

class TtsSpeaker(context: Context) {
    private var tts: TextToSpeech? = null
    private var ready by mutableStateOf(false)
    var isSpeaking by mutableStateOf(false)
        private set
    var activeTag by mutableStateOf<String?>(null)
        private set

    init {
        tts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                tts?.language = Locale.getDefault()
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        isSpeaking = true
                    }

                    override fun onDone(utteranceId: String?) {
                        isSpeaking = false
                        activeTag = null
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        isSpeaking = false
                        activeTag = null
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        isSpeaking = false
                        activeTag = null
                    }
                })
                ready = true
            }
        }
    }

    fun speak(text: String, tag: String, speechRate: Float = 1.0f) {
        val engine = tts ?: return
        if (!ready || text.isBlank()) return
        engine.stop()
        engine.setSpeechRate(speechRate.coerceIn(0.75f, 1.75f))
        activeTag = tag
        isSpeaking = true
        // Split long reports into safe chunks below TextToSpeech.getMaxSpeechInputLength()
        val maxLen = 3200
        val chunks = text.chunkedBySentence(maxLen)
        chunks.forEachIndexed { idx, chunk ->
            val mode = if (idx == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD
            val utteranceId = if (idx == chunks.lastIndex) tag else "${tag}_${UUID.randomUUID()}"
            engine.speak(chunk, mode, Bundle(), utteranceId)
        }
    }

    fun stop() {
        tts?.stop()
        isSpeaking = false
        activeTag = null
    }

    fun release() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        ready = false
        isSpeaking = false
        activeTag = null
    }

    private fun String.chunkedBySentence(maxLength: Int): List<String> {
        if (length <= maxLength) return listOf(this)
        val result = mutableListOf<String>()
        var start = 0
        while (start < length) {
            val end = (start + maxLength).coerceAtMost(length)
            if (end == length) {
                result.add(substring(start, end))
                break
            }
            val splitAt = lastIndexOf('.', end - 1).takeIf { it > start + 200 } ?: end
            result.add(substring(start, splitAt + 1).trim())
            start = splitAt + 1
        }
        return result.filter { it.isNotBlank() }
    }
}

@Composable
fun rememberTtsSpeaker(): TtsSpeaker {
    val context = LocalContext.current
    val speaker = remember(context) { TtsSpeaker(context) }
    DisposableEffect(speaker) {
        onDispose { speaker.release() }
    }
    return speaker
}
