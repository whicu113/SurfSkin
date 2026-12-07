package com.monkee.iservplan.cases.android

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.monkee.iservplan.cases.TradeProtocol
import java.io.ByteArrayOutputStream

/**
 * Camera-free sharing and import helpers for QR/Trade payloads (Share Sheet, SAF document picker, clipboard).
 */
object ShareHelper {

    const val DEFAULT_MAX_IMPORT_BYTES = TradeProtocol.MAX_ENCODED_BYTES

    fun shareText(
        context: Context,
        text: String,
        chooserTitle: String = "Trade-Daten teilen"
    ) {
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        context.startActivity(chooser)
    }

    fun readTextFromUri(
        context: Context,
        uri: Uri,
        maxBytes: Int = DEFAULT_MAX_IMPORT_BYTES
    ): Result<String> {
        return try {
            val stream = context.contentResolver.openInputStream(uri)
                ?: return Result.failure(IllegalStateException("Datei konnte nicht geöffnet werden."))
            stream.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(1024)
                var total = 0
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > maxBytes) {
                        return Result.failure(
                            IllegalArgumentException("Datei ist zu groß (max. $maxBytes Bytes).")
                        )
                    }
                    out.write(buf, 0, read)
                }
                val text = out.toString(Charsets.UTF_8.name()).trim()
                if (text.isEmpty()) {
                    Result.failure(IllegalArgumentException("Die ausgewählte Datei ist leer."))
                } else {
                    Result.success(text)
                }
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("Fehler beim Lesen der Datei: ${e.localizedMessage ?: "unbekannt"}")
            )
        }
    }

    fun readFromClipboard(
        context: Context,
        maxBytes: Int = DEFAULT_MAX_IMPORT_BYTES
    ): Result<String> {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            ?: return Result.failure(IllegalStateException("Zwischenablage nicht verfügbar."))
        val clip = clipboard.primaryClip
        if (clip == null || clip.itemCount == 0) {
            return Result.failure(IllegalStateException("Zwischenablage ist leer."))
        }
        val text = clip.getItemAt(0).coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) {
            return Result.failure(IllegalStateException("Zwischenablage enthält keinen Text."))
        }
        val byteLen = text.toByteArray(Charsets.UTF_8).size
        if (byteLen > maxBytes) {
            return Result.failure(
                IllegalArgumentException("Text in der Zwischenablage ist zu groß ($byteLen Bytes, max. $maxBytes Bytes).")
            )
        }
        return Result.success(text)
    }
}
