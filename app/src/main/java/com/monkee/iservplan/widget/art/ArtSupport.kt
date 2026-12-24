package com.monkee.iservplan.widget.art

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import java.util.Random
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Shared size classes for the Art variant widgets. The thresholds match the real launcher
 * footprints: a 2x1 strip is ~60-75 dp high, a 2x2/3x2 card is 110-130 dp and large widgets
 * start at 160 dp. Every painter also adapts to the real width and height inside a tier.
 */
enum class ArtCanvasTier { MICRO, COMPACT, LARGE }

fun artCanvasTier(heightDp: Float): ArtCanvasTier = when {
    heightDp < 100f -> ArtCanvasTier.MICRO
    heightDp < 160f -> ArtCanvasTier.COMPACT
    else -> ArtCanvasTier.LARGE
}

data class ArtViewport(val widthDp: Float, val heightDp: Float, val tier: ArtCanvasTier)

fun artViewport(options: Bundle?, defaultWidthDp: Float, defaultHeightDp: Float): ArtViewport {
    val width = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0)
        ?.takeIf { it > 0 }?.toFloat() ?: defaultWidthDp
    val height = options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        ?.takeIf { it > 0 }?.toFloat() ?: defaultHeightDp
    return ArtViewport(width, height, artCanvasTier(height))
}

/** Canvas surface with the same RemoteViews bitmap cap as the existing Art widget. */
internal object ArtBitmapSurface {
    const val MAX_BITMAP_PIXELS = ArtBitmapRenderer.MAX_BITMAP_PIXELS
    const val MAX_BITMAP_DIMENSION = ArtBitmapRenderer.MAX_BITMAP_DIMENSION

    fun render(
        widthDp: Float,
        heightDp: Float,
        density: Float,
        paint: (Canvas, Float, Float) -> Unit
    ): Bitmap {
        val safeW = max(widthDp, 1f)
        val safeH = max(heightDp, 1f)
        var scale = ArtBitmapRenderer.bitmapScale(safeW, safeH, density)
        var attempt = 0
        while (true) {
            val pxW = ceil(safeW * density * scale).toInt().coerceAtLeast(1)
            val pxH = ceil(safeH * density * scale).toInt().coerceAtLeast(1)
            try {
                val bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.scale(density * scale, density * scale)
                paint(canvas, safeW, safeH)
                return bitmap
            } catch (oom: OutOfMemoryError) {
                if (attempt >= 3) throw oom
                attempt++
                scale *= 0.65f
            }
        }
    }
}

/**
 * Draws optional user photos as full-bleed, centre-cropped backgrounds with a design-tinted
 * scrim so text stays readable. The same helpers keep the no-photo path unchanged.
 */
internal object ArtPhotoLayer {
    fun drawCover(
        canvas: Canvas,
        photo: Bitmap,
        left: Float = 0f,
        top: Float = 0f,
        width: Float = canvas.width.toFloat(),
        height: Float = canvas.height.toFloat(),
        grayscale: Boolean = false
    ) {
        val bw = photo.width.toFloat()
        val bh = photo.height.toFloat()
        if (bw <= 0f || bh <= 0f || width <= 0f || height <= 0f) return
        val target = width / height
        val src: Rect
        if (bw / bh > target) {
            val cropW = bh * target
            src = Rect(((bw - cropW) / 2f).toInt(), 0, ((bw + cropW) / 2f).toInt(), bh.toInt())
        } else {
            val cropH = bw / target
            src = Rect(0, ((bh - cropH) / 2f).toInt(), bw.toInt(), ((bh + cropH) / 2f).toInt())
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (grayscale) {
            paint.colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        canvas.drawBitmap(photo, src, RectF(left, top, left + width, top + height), paint)
    }

    /** Vertical linear scrim from the top colour to the bottom colour. */
    fun drawVerticalScrim(canvas: Canvas, W: Float, H: Float, topColor: Int, bottomColor: Int, topAlpha: Int, bottomAlpha: Int) {
        val baseTop = Color.rgb(Color.red(topColor), Color.green(topColor), Color.blue(topColor))
        val baseBottom = Color.rgb(Color.red(bottomColor), Color.green(bottomColor), Color.blue(bottomColor))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, H,
                intArrayOf(ArtBrush.alpha(baseTop, topAlpha), ArtBrush.alpha(baseBottom, bottomAlpha)),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, paint)
    }

}

internal object ArtBrush {
    fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    fun stroke(color: Int, width: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        this.color = color
    }

    fun alpha(color: Int, alpha: Int): Int = Color.argb(
        alpha.coerceIn(0, 255),
        Color.red(color),
        Color.green(color),
        Color.blue(color)
    )

    /** Clips to the same rounded-corner silhouette used by the existing Art cards. */
    fun clipRounded(canvas: Canvas, W: Float, H: Float, block: () -> Unit) {
        val radius = min(12f, min(W, H) * 0.08f)
        canvas.save()
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, W, H), radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        block()
        canvas.restore()
    }

    fun grain(canvas: Canvas, W: Float, H: Float, seed: Long, light: Boolean, count: Int) {
        if (count <= 0) return
        val rng = Random(seed)
        val lightPts = FloatArray(count * 2)
        val darkPts = FloatArray(count * 2)
        var li = 0
        var di = 0
        repeat(count) {
            val x = rng.nextFloat() * W
            val y = rng.nextFloat() * H
            if (rng.nextBoolean()) {
                lightPts[li++] = x
                lightPts[li++] = y
            } else {
                darkPts[di++] = x
                darkPts[di++] = y
            }
        }
        if (li > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 0.42f
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(if (light) 20 else 14, 255, 250, 240)
            }
            canvas.drawPoints(lightPts, 0, li, p)
        }
        if (di > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 0.42f
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(if (light) 18 else 14, 10, 8, 14)
            }
            canvas.drawPoints(darkPts, 0, di, p)
        }
    }

}

/**
 * Wraps a text into complete lines that fit [maxWidth]. Long single words are hyphenated
 * instead of clipped. It steps the size from [maxSize] down to [minSize]; only if a very
 * small card still needs more lines does it continue shrinking toward an absolute floor.
 */
internal fun ArtText.paragraphLines(
    paint: Paint,
    value: String,
    maxWidth: Float,
    maxLines: Int,
    maxSize: Float,
    minSize: Float,
    tracking: Float = 0f
): List<String> {
    val normalized = value.replace(Regex("\\s+"), " ").trim()
    if (normalized.isEmpty() || maxWidth <= 4f) return emptyList()
    val targetLines = maxLines.coerceAtLeast(1)
    val high = max(maxSize, 4.5f)
    val floor = min(minSize, high).coerceAtLeast(4.5f)
    var size = high
    var best: List<String>? = null
    while (size >= floor - 0.001f) {
        paint.textSize = size
        val lines = wrapToWidth(paint, normalized, maxWidth, tracking)
        if (lines.size <= targetLines) return lines
        best = lines
        size -= 0.5f
    }
    size = floor - 0.5f
    while (size >= 4.5f) {
        paint.textSize = size
        val lines = wrapToWidth(paint, normalized, maxWidth, tracking)
        if (lines.size <= targetLines) return lines
        best = lines
        size -= 0.5f
    }
    paint.textSize = 4.5f
    val emergency = wrapToWidth(paint, normalized, maxWidth, tracking)
    return if (emergency.size <= targetLines) emergency else (best ?: emergency)
}

internal fun ArtText.wrapToWidth(paint: Paint, text: String, maxWidth: Float, tracking: Float): List<String> {
    val lines = ArrayList<String>()
    val words = text.split(" ").filter { it.isNotEmpty() }
    var current = ""
    for (word in words) {
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (width(paint, candidate, tracking) <= maxWidth) {
            current = candidate
            continue
        }
        if (current.isNotEmpty()) {
            lines.add(current)
            current = ""
        }
        if (width(paint, word, tracking) <= maxWidth) {
            current = word
            continue
        }
        var rest = word
        while (rest.isNotEmpty()) {
            if (width(paint, rest, tracking) <= maxWidth) {
                current = rest
                break
            }
            var cut = rest.length - 1
            while (cut > 1 && width(paint, rest.take(cut) + "-", tracking) > maxWidth) cut--
            // Move the break left off vowels and digraphs so the next line starts with a
            // consonant onset (Gemein- / schaftskunde instead of Gemeinsch- / aftskunde).
            while (cut > 2 && !isNaturalBreak(rest, cut)) cut--
            cut = cut.coerceAtLeast(1)
            lines.add(rest.take(cut) + "-")
            rest = rest.drop(cut)
        }
    }
    if (current.isNotEmpty()) lines.add(current)
    return lines
}

/** Ink height of stacked lines: advance between lines, real glyph height of the last line. */
internal fun ArtText.glyphBlockHeight(paint: Paint, lines: List<String>, advance: Float): Float {
    if (lines.isEmpty()) return 0f
    return (lines.size - 1) * advance + glyphHeight(paint, lines.last())
}

/**
 * Wraps text whose parts are separated by " · " without leaving a separator dangling at
 * the end or start of a line. Picks the largest size from [maxSize] down to 4.5 that fits
 * [maxLines] and [maxWidth]; a single part that is too wide is hyphenated like [paragraphLines].
 */
internal fun ArtText.segmentLines(
    paint: Paint,
    value: String,
    maxWidth: Float,
    maxLines: Int,
    maxSize: Float,
    minSize: Float,
    tracking: Float = 0f
): List<String> {
    val normalized = value.replace(Regex("\\s+"), " ").trim()
    if (normalized.isEmpty() || maxWidth <= 4f) return emptyList()
    if (!normalized.contains(" · ")) {
        return paragraphLines(paint, normalized, maxWidth, maxLines, maxSize, minSize, tracking)
    }
    val segments = normalized.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    if (segments.size <= 1) {
        return paragraphLines(paint, normalized, maxWidth, maxLines, maxSize, minSize, tracking)
    }
    val targetLines = maxLines.coerceAtLeast(1)
    val high = max(maxSize, 4.5f)
    val floor = min(minSize, high).coerceAtLeast(4.5f)
    var lastLines: List<String> = emptyList()
    var size = high
    while (size >= 4.5f) {
        paint.textSize = size
        val lines = splitSegments(paint, segments, maxWidth, tracking)
        lastLines = lines
        if (lines.size <= targetLines) return lines
        size -= 0.5f
    }
    paint.textSize = 4.5f
    return lastLines.ifEmpty { splitSegments(paint, segments, maxWidth, tracking) }
}

private fun ArtText.splitSegments(
    paint: Paint,
    segments: List<String>,
    maxWidth: Float,
    tracking: Float
): List<String> {
    val lines = ArrayList<String>()
    var current = ""
    for (segment in segments) {
        val candidate = if (current.isEmpty()) segment else "$current · $segment"
        if (width(paint, candidate, tracking) <= maxWidth) {
            current = candidate
            continue
        }
        if (current.isNotEmpty()) {
            lines.add(current)
            current = ""
        }
        if (width(paint, segment, tracking) <= maxWidth) {
            current = segment
            continue
        }
        val wrapped = wrapToWidth(paint, segment, maxWidth, tracking)
        if (wrapped.size > 1) {
            lines.addAll(wrapped.dropLast(1))
            current = wrapped.last()
        } else {
            current = wrapped.firstOrNull().orEmpty()
        }
    }
    if (current.isNotEmpty()) lines.add(current)
    return lines
}

private val SPLIT_DIGRAPHS = setOf("sc", "ch", "ck", "ph", "th", "pf", "qu", "sh")
private val ONSET_DIGRAPHS = setOf("st", "sp", "tr", "pr", "br", "gr", "kr", "dr", "fr", "pl", "bl", "gl", "kl", "fl", "sl", "sm", "sn", "sw", "zw")

/**
 * True when [cut] is a plausible German hyphenation point: it does not split a digraph
 * and the next line begins with a pronounceable syllable onset (vowel, single consonant,
 * "sch", or a common onset digraph) instead of a raw consonant heap like "tskunde".
 */
private fun isNaturalBreak(word: String, cut: Int): Boolean {
    if (cut <= 0 || cut >= word.length) return true
    val next = word[cut]
    val prev = word[cut - 1]
    if (!prev.isLetter() || !next.isLetter()) return true
    val pair = "${prev.lowercaseChar()}${next.lowercaseChar()}"
    if (pair in SPLIT_DIGRAPHS) return false
    val suffix = word.substring(cut).lowercase()
    if (isVowel(suffix[0])) return false
    if (suffix.startsWith("sch")) return true
    if (suffix.length == 1) return true
    if (isVowel(suffix[1])) return true
    if (suffix.length >= 3 && suffix.substring(0, 2) in ONSET_DIGRAPHS) return isVowel(suffix[2])
    return false
}

private fun isVowel(ch: Char): Boolean = when (ch.lowercaseChar()) {
    'a', 'e', 'i', 'o', 'u', 'ä', 'ö', 'ü' -> true
    else -> false
}

/** Height of a tightly drawn line stack: advance 1.04 em, last line visual height 0.80 em. */
internal fun artLineBlockHeight(size: Float, lineCount: Int): Float {
    if (lineCount <= 0) return 0f
    return (lineCount - 1) * size * 1.04f + size * 0.80f
}

/**
 * Fits a complete paragraph into both a width and a height budget. Text is never
 * clipped: the largest size from [maxSize] down to [minSize] wins that keeps every
 * line within [maxWidth], the line count within [maxLines] and the block height
 * within [maxHeight]. Below [minSize] it keeps shrinking only as an emergency net.
 */
internal fun ArtText.fitParagraphBlock(
    paint: Paint,
    value: String,
    maxWidth: Float,
    maxHeight: Float,
    maxLines: Int,
    maxSize: Float,
    minSize: Float,
    tracking: Float = 0f
): List<String> {
    val normalized = value.replace(Regex("\\s+"), " ").trim()
    if (normalized.isEmpty() || maxWidth <= 4f || maxHeight <= 2f) return emptyList()
    val lineLimit = maxLines.coerceAtLeast(1)
    val high = max(maxSize, 4.5f)
    val floor = min(minSize, high).coerceAtLeast(4.5f)
    var bestHeightOnly: List<String>? = null
    var bestHeightSize = 4.5f
    var size = high
    while (size >= 4.5f) {
        paint.textSize = size
        val lines = wrapToWidth(paint, normalized, maxWidth, tracking)
        val height = artLineBlockHeight(size, lines.size)
        if (height <= maxHeight) {
            if (lines.size <= lineLimit) return lines
            if (bestHeightOnly == null) {
                bestHeightOnly = lines
                bestHeightSize = size
            }
        }
        if (size <= floor && bestHeightOnly != null) break
        size -= 0.5f
    }
    if (bestHeightOnly != null) {
        paint.textSize = bestHeightSize
        return bestHeightOnly
    }
    paint.textSize = 4.5f
    return wrapToWidth(paint, normalized, maxWidth, tracking)
}

