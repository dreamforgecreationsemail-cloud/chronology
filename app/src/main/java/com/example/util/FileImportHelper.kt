package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max

data class ImportedTextFile(
    val displayName: String,
    val content: String
)

object FileImportHelper {
    private const val MAX_TEXT_CHARS = 28_000
    private const val MAX_IMAGE_EDGE_PX = 1400

    suspend fun readTextFile(context: Context, uri: Uri): Result<ImportedTextFile> =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val name = queryDisplayName(context, uri) ?: "Imported File"
                val rawText = resolver.openInputStream(uri)?.use { stream ->
                    stream.bufferedReader().readText()
                } ?: error("Could not open selected file.")
                val trimmed = rawText.trim()
                require(trimmed.isNotBlank()) { "Selected file is empty." }
                val clipped = if (trimmed.length > MAX_TEXT_CHARS) {
                    trimmed.take(MAX_TEXT_CHARS) + "\n...[truncated at $MAX_TEXT_CHARS chars]"
                } else {
                    trimmed
                }
                ImportedTextFile(displayName = name, content = clipped)
            }
        }

    suspend fun decodeScaledBitmap(context: Context, uri: Uri): Bitmap? =
        withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

                var sampleSize = 1
                val longest = max(bounds.outWidth, bounds.outHeight)
                while (longest / sampleSize > MAX_IMAGE_EDGE_PX * 2) {
                    sampleSize *= 2
                }

                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val decoded = resolver.openInputStream(uri)?.use {
                    BitmapFactory.decodeStream(it, null, decodeOpts)
                } ?: return@runCatching null

                val maxDim = max(decoded.width, decoded.height)
                val scaled = if (maxDim > MAX_IMAGE_EDGE_PX) {
                    val scale = MAX_IMAGE_EDGE_PX.toFloat() / maxDim.toFloat()
                    Bitmap.createScaledBitmap(
                        decoded,
                        (decoded.width * scale).toInt().coerceAtLeast(1),
                        (decoded.height * scale).toInt().coerceAtLeast(1),
                        true
                    ).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                // Ensure compressed JPEG payload stays lightweight
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, baos)
                val bytes = baos.toByteArray()
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: scaled
            }.getOrNull()
        }

    fun queryDisplayName(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
        }.getOrNull()
    }
}
