package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.monkee.iservplan.R
import com.monkee.iservplan.widget.WidgetScheduleEngine
import java.util.Random
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

object ArtStyleSpec {
    const val COVER_MARGIN = 12f
    const val COVER_BOTTOM = 10f
    const val POSTER_MARGIN = 10f
    const val POSTER_BOTTOM = 10f
    const val EDITORIAL_MARGIN = 14f
    const val EDITORIAL_BOTTOM = 11f

    const val CREAM = 0xFFF8EEDA.toInt()
    const val CREAM_WHITE = 0xFFFFFDF7.toInt()
    const val CORAL = 0xFFFF8A60.toInt()
    const val AMBER = 0xFFFFB268.toInt()
    const val AMBER_DARK = 0xFFB45309.toInt()
    const val POSTER_INK = 0xFF0B0B0D.toInt()
    const val EDITORIAL_INK = 0xFF111111.toInt()
    const val EDITORIAL_STALE = 0xFFB45309.toInt()

    fun countdownSizeDp(style: ArtStyle, compact: Boolean): Float = when (style) {
        ArtStyle.COVER -> if (compact) 11.5f else 13.0f
        ArtStyle.POSTER -> if (compact) 17.0f else 22.0f
        ArtStyle.EDITORIAL -> if (compact) 12.5f else 15.5f
    }

    fun coverTextColor(hasPhoto: Boolean): Int = if (hasPhoto) CREAM_WHITE else CREAM

    fun countdownColor(model: ArtLessonModel, hasPhoto: Boolean, posterInk: Int = POSTER_INK): Int =
        when (model.style) {
            ArtStyle.COVER -> coverTextColor(hasPhoto)
            ArtStyle.POSTER -> posterInk
            ArtStyle.EDITORIAL -> EDITORIAL_INK
        }

    fun posterInkFor(background: Int): Int =
        if (ArtColors.luminance(background) >= 0.18f) POSTER_INK else CREAM
}

object ArtBitmapRenderer {
    /** Keeps every RemoteViews bitmap at or below ~1.2 MB (ARGB_8888). */
    const val MAX_BITMAP_PIXELS = 300_000
    const val MAX_BITMAP_DIMENSION = 1024

    fun bitmapScale(widthDp: Float, heightDp: Float, density: Float): Float {
        if (widthDp <= 0f || heightDp <= 0f || density <= 0f) return 1f
        val wPx = widthDp * density
        val hPx = heightDp * density
        var scale = 1f
        val pixels = wPx * hPx
        if (pixels > MAX_BITMAP_PIXELS) scale = sqrt(MAX_BITMAP_PIXELS / pixels)
        val maxSide = max(wPx, hPx) * scale
        if (maxSide > MAX_BITMAP_DIMENSION) scale *= MAX_BITMAP_DIMENSION / maxSide
        return scale.coerceIn(0.05f, 1f)
    }

    fun render(
        context: Context,
        model: ArtLessonModel,
        widthDp: Float,
        heightDp: Float,
        density: Float,
        compact: Boolean,
        photo: Bitmap? = null
    ): Bitmap {
        var scale = bitmapScale(widthDp, heightDp, density)
        var attempt = 0
        while (true) {
            val pxW = ceil(widthDp * density * scale).toInt().coerceAtLeast(1)
            val pxH = ceil(heightDp * density * scale).toInt().coerceAtLeast(1)
            try {
                val bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.scale(density * scale, density * scale)
                ArtCanvasPainter(context, compact).paint(canvas, widthDp, heightDp, model, photo)
                return bitmap
            } catch (oom: OutOfMemoryError) {
                if (attempt >= 3) throw oom
                attempt++
                scale *= 0.65f
            }
        }
    }
}

internal class ArtText(context: Context) {
    val sgBold: Typeface = Typeface.create(
        ResourcesCompat.getFont(context, R.font.space_grotesk) ?: Typeface.SANS_SERIF,
        Typeface.BOLD
    )
    val inter: Typeface = ResourcesCompat.getFont(context, R.font.inter) ?: Typeface.SANS_SERIF
    val interBold: Typeface = Typeface.create(inter, Typeface.BOLD)
    val serif: Typeface = ResourcesCompat.getFont(context, R.font.instrument_serif) ?: Typeface.SERIF
    val serifItalic: Typeface =
        ResourcesCompat.getFont(context, R.font.instrument_serif_italic) ?: Typeface.create(Typeface.SERIF, Typeface.ITALIC)
    val unbounded: Typeface = ResourcesCompat.getFont(context, R.font.unbounded) ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val anton: Typeface = ResourcesCompat.getFont(context, R.font.anton) ?: Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
    val fraunces: Typeface = ResourcesCompat.getFont(context, R.font.fraunces) ?: Typeface.create(Typeface.SERIF, Typeface.BOLD)

    fun paint(size: Float, typeface: Typeface, color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = typeface
        textSize = size
        this.color = color
    }

    fun width(paint: Paint, value: String, tracking: Float = 0f): Float {
        if (value.isEmpty()) return 0f
        if (tracking == 0f) return paint.measureText(value)
        var total = 0f
        for (i in value.indices) {
            total += paint.measureText(value[i].toString())
            if (i < value.lastIndex) total += tracking
        }
        return total
    }

    fun boxHeight(paint: Paint): Float {
        val fm = paint.fontMetrics
        return fm.bottom - fm.top
    }

    fun glyphHeight(paint: Paint, value: String): Float {
        val bounds = Rect()
        paint.getTextBounds(value, 0, value.length, bounds)
        return (bounds.bottom - bounds.top).toFloat()
    }

    /** Draws so that the top of the glyph ink sits exactly at [visualTop]. */
    fun drawVisualTop(
        canvas: Canvas,
        value: String,
        x: Float,
        visualTop: Float,
        paint: Paint,
        tracking: Float = 0f,
        align: Paint.Align = Paint.Align.LEFT
    ): Float {
        if (value.isEmpty()) return 0f
        val total = width(paint, value, tracking)
        val startX = when (align) {
            Paint.Align.CENTER -> x - total / 2f
            Paint.Align.RIGHT -> x - total
            else -> x
        }
        val bounds = Rect()
        paint.getTextBounds(value, 0, value.length, bounds)
        val baseline = visualTop - bounds.top
        if (tracking == 0f) {
            canvas.drawText(value, startX, baseline, paint)
        } else {
            var cx = startX
            for (ch in value) {
                val s = ch.toString()
                canvas.drawText(s, cx, baseline, paint)
                cx += paint.measureText(s) + tracking
            }
        }
        return total
    }

    /** Draws with y as top of the font box (independent of baseline). Returns measured width. */
    fun draw(
        canvas: Canvas,
        value: String,
        x: Float,
        yTop: Float,
        paint: Paint,
        tracking: Float = 0f,
        align: Paint.Align = Paint.Align.LEFT
    ): Float {
        if (value.isEmpty()) return 0f
        val total = width(paint, value, tracking)
        val startX = when (align) {
            Paint.Align.CENTER -> x - total / 2f
            Paint.Align.RIGHT -> x - total
            else -> x
        }
        val baseline = yTop - paint.fontMetrics.top
        if (tracking == 0f) {
            canvas.drawText(value, startX, baseline, paint)
        } else {
            var cx = startX
            for (ch in value) {
                val s = ch.toString()
                canvas.drawText(s, cx, baseline, paint)
                cx += paint.measureText(s) + tracking
            }
        }
        return total
    }

    fun fitSize(
        paint: Paint,
        value: String,
        maxWidth: Float,
        maxSize: Float,
        minSize: Float,
        tracking: Float = 0f
    ): Float {
        var size = maxSize
        paint.textSize = size
        while (size > minSize && width(paint, value, tracking) > maxWidth) {
            size -= 0.5f
            paint.textSize = max(size, minSize)
        }
        paint.textSize = max(size, minSize)
        return paint.textSize
    }

    fun fitOrWrap(
        paint: Paint,
        value: String,
        maxWidth: Float,
        maxSize: Float,
        minSize: Float,
        tracking: Float = 0f
    ): List<String> {
        paint.textSize = maxSize
        if (width(paint, value, tracking) <= maxWidth) return listOf(value)
        fitSize(paint, value, maxWidth, maxSize, minSize, tracking)
        if (width(paint, value, tracking) <= maxWidth) return listOf(value)
        val words = value.split(" ").filter { it.isNotBlank() }
        if (words.size >= 2) {
            val total = words.sumOf { it.length }
            var best = 1
            var bestDiff = Int.MAX_VALUE
            var acc = 0
            for (i in 0 until words.size - 1) {
                acc += words[i].length
                val diff = kotlin.math.abs(total - 2 * acc)
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = i + 1
                }
            }
            val first = words.take(best).joinToString(" ")
            val second = words.drop(best).joinToString(" ")
            val size = min(
                fitSize(paint, first, maxWidth, maxSize, minSize, tracking),
                fitSize(paint, second, maxWidth, maxSize, minSize, tracking)
            )
            paint.textSize = size
            return listOf(first, second)
        }
        // Single very long word: split at a compound boundary with a typographic hyphen
        // (Gemeinschafts- / kunde), both lines at the same size as one unit.
        if (value.length > 8) {
            val parts = ArtTypography.hyphenSplit(value)
            if (parts.size == 2) {
                val first = parts[0]
                val second = parts[1]
                val size = min(
                    fitSize(paint, first, maxWidth, maxSize, minSize, tracking),
                    fitSize(paint, second, maxWidth, maxSize, minSize, tracking)
                )
                paint.textSize = size
                return listOf(first, second)
            }
        }
        return listOf(value)
    }
}

class ArtCanvasPainter(
    context: Context,
    private val compact: Boolean
) {
    private val txt = ArtText(context)

    fun paint(canvas: Canvas, widthDp: Float, heightDp: Float, model: ArtLessonModel, photo: Bitmap?) {
        val w = max(widthDp, 1f)
        val h = max(heightDp, 1f)
        val radius = min(12f, min(w, h) * 0.08f)
        canvas.save()
        val clip = Path().apply { addRoundRect(RectF(0f, 0f, w, h), radius, radius, Path.Direction.CW) }
        canvas.clipPath(clip)
        when (model.style) {
            ArtStyle.COVER -> paintCover(canvas, w, h, model, photo)
            ArtStyle.POSTER -> paintPoster(canvas, w, h, model)
            ArtStyle.EDITORIAL -> paintEditorial(canvas, w, h, model, photo)
        }
        canvas.restore()
    }

    // ── COVER ─────────────────────────────────────────────────────────────

    private fun paintCover(canvas: Canvas, W: Float, H: Float, model: ArtLessonModel, photo: Bitmap?) {
        val m = ArtStyleSpec.COVER_MARGIN
        val top = if (compact) 9f else 12f
        val bottom = ArtStyleSpec.COVER_BOTTOM
        val hasPhoto = photo != null
        val cream = ArtStyleSpec.coverTextColor(hasPhoto)
        val accent = model.visualAccent
        val scrimBase = if (hasPhoto) ArtColors.mix(model.deepTone, 0xFF07070B.toInt(), 0.30f) else 0xFF07070B.toInt()

        if (photo != null) drawCenterCrop(canvas, photo, 0f, 0f, W, H)
        else drawGenerativeCover(canvas, W, H, model.seedKey, model.subjectColor)

        drawScrim(
            canvas, W, H,
            topFraction = if (compact) 0.34f else 0.36f,
            topAlpha = if (hasPhoto) 176 else 98,
            bottomStart = if (hasPhoto) 0.28f else 0.40f,
            bottomAlpha = if (hasPhoto) 248 else 228,
            color = scrimBase
        )
        if (!hasPhoto) drawGrain(canvas, W, H, model.seedKey.hashCode() * 31L + 7L, light = true, count = if (compact) 280 else 420)

        // Top row: status + time
        val metaSize = if (compact) 9.4f else 10.2f
        val dotR = if (compact) 1.8f else 2.1f
        val topPaint = txt.paint(metaSize, txt.interBold, alpha(cream, 252))
        val statusX = m + dotR * 2f + 2.3f
        txt.fitSize(topPaint, model.status.uppercase(), (W - 2f * m) * 0.40f, metaSize, 7.4f, tracking = 0.65f)
        val dotCy = top + topPaint.textSize * 0.52f
        canvas.drawCircle(m + dotR, dotCy, dotR, fill(accent))
        txt.draw(canvas, model.status.uppercase(), statusX, top, topPaint, tracking = 0.65f)
        if (model.topTime.isNotBlank()) {
            val timeSize = if (compact) 8.8f else 9.4f
            val timePaint = txt.paint(timeSize, txt.inter, alpha(cream, 244))
            txt.fitSize(timePaint, model.topTime, (W - 2f * m) * 0.42f, timeSize, 6.8f, tracking = 0.2f)
            txt.draw(canvas, model.topTime, W - m, top + 0.5f, timePaint, tracking = 0.2f, align = Paint.Align.RIGHT)
        }
        model.staleLabel?.let { stale ->
            val staleSize = if (compact) 8.0f else 8.8f
            val stalePaint = txt.paint(staleSize, txt.interBold, ArtStyleSpec.AMBER)
            val staleY = top + topPaint.textSize + 3.0f
            txt.fitSize(stalePaint, stale, W - 2f * m, staleSize, 6.8f, tracking = 0.5f)
            txt.draw(canvas, stale, m, staleY, stalePaint, tracking = 0.5f)
        }

        // Bottom stack, anchored from the bottom edge; native Chronometer lives at start/bottom.
        val cdSize = ArtStyleSpec.countdownSizeDp(ArtStyle.COVER, compact)
        val cdRowHeight = cdSize * 1.08f
        val bottomRowTop = H - bottom - cdRowHeight
        val progress = model.progressPercent?.coerceIn(0, 100)

        val rightText = when {
            compact -> if (progress != null) "$progress %" else ""
            else -> model.footer.ifBlank { if (progress != null) "$progress %" else "" }
        }
        if (rightText.isNotBlank()) {
            val rightSize = if (compact) 8.2f else 9.4f
            val rightPaint = txt.paint(rightSize, if (compact) txt.interBold else txt.inter, alpha(cream, 216))
            val cdEstimatePaint = txt.paint(cdSize, txt.interBold, cream)
            val cdEstimateW = txt.width(cdEstimatePaint, countdownEstimateText(true, model.countdownRemainingMillis)) + 8f
            val rightMaxW = (W - 2f * m - cdEstimateW).coerceAtLeast(28f)
            txt.fitSize(rightPaint, rightText, rightMaxW, rightSize, 6.4f, tracking = 0.15f)
            val rightY = H - bottom - rightPaint.textSize * 0.92f
            txt.draw(canvas, rightText, W - m, rightY, rightPaint, tracking = 0.15f, align = Paint.Align.RIGHT)
        }

        var aboveTop = bottomRowTop
        if (progress != null) {
            val barH = if (compact) 3.4f else 4.2f
            val barTop = bottomRowTop - (if (compact) 5.2f else 6.6f) - barH
            val trackPaint = fill(alpha(cream, 72))
            val fillPaint = fill(accent)
            val fullW = W - 2f * m
            canvas.drawRoundRect(RectF(m, barTop, W - m, barTop + barH), barH / 2f, barH / 2f, trackPaint)
            val fillW = max(barH, fullW * progress / 100f)
            canvas.drawRoundRect(RectF(m, barTop, m + fillW, barTop + barH), barH / 2f, barH / 2f, fillPaint)
            canvas.drawCircle(m + fillW, barTop + barH / 2f, barH * 0.95f, fillPaint)
            aboveTop = barTop
        }

        // Interpreter line: teacher · room
        if (model.detail.isNotBlank()) {
            val artistSize = if (compact) 9.6f else 10.4f
            val artistPaint = txt.paint(artistSize, txt.inter, alpha(cream, 236))
            val lines = txt.fitOrWrap(artistPaint, model.detail, W - 2f * m, artistSize, 6.2f, tracking = 0.1f)
            val lineH = txt.boxHeight(artistPaint)
            val artistTop = aboveTop - (if (compact) 3.0f else 4.4f) - lineH * lines.size
            var y = artistTop
            for (line in lines) {
                txt.draw(canvas, line, m, y, artistPaint, tracking = 0.1f)
                y += lineH
            }
            aboveTop = artistTop
        }

        // Subject as song title
        val maxTitle = if (compact) 20f else 22f
        val minTitle = if (compact) 10.5f else 12.0f
        val titlePaint = txt.paint(maxTitle, txt.sgBold, cream)
        val titleLines = txt.fitOrWrap(titlePaint, model.subject, W - 2f * m, maxTitle, minTitle, tracking = -0.1f)
        val titleLineH = txt.boxHeight(titlePaint) * 0.96f
        val titleTop = aboveTop - (if (compact) 1.3f else 2.8f) - titleLineH * titleLines.size
        var ty = titleTop
        for (line in titleLines) {
            txt.draw(canvas, line, m, ty, titlePaint, tracking = -0.1f)
            ty += titleLineH
        }
    }

    // ── POSTER ────────────────────────────────────────────────────────────

    private fun paintPoster(canvas: Canvas, W: Float, H: Float, model: ArtLessonModel) {
        val m = ArtStyleSpec.POSTER_MARGIN
        val top = if (compact) 7.5f else 9f
        val bottom = ArtStyleSpec.POSTER_BOTTOM
        val bg = model.subjectColor
        val ink = ArtStyleSpec.posterInkFor(bg)
        canvas.drawColor(bg)
        drawGrain(canvas, W, H, 0x50A57E2L + model.seedKey.hashCode(), light = true, count = if (compact) 220 else 340)

        // Header row
        val metaSize = if (compact) 8.8f else 9.6f
        val metaH = metaSize * 1.05f
        val square = if (compact) 3.0f else 3.4f
        canvas.drawRect(m, top + (metaH - square) / 2f, m + square, top + (metaH + square) / 2f, fill(ink))
        val statusPaint = txt.paint(metaSize, txt.interBold, ink)
        var cursorX = m + square + 2.4f
        val statusW = txt.draw(canvas, model.status.uppercase(), cursorX, top, statusPaint, tracking = 0.55f)

        val timeSize = if (compact) 8.2f else 8.8f
        val timePaint = txt.paint(timeSize, txt.interBold, alpha(ink, 240))
        if (model.topTime.isNotBlank()) {
            cursorX = max(cursorX + statusW + 8f, m + W * 0.26f)
            val availForTime = W - m - cursorX - (if (model.staleLabel != null) 54f else 8f)
            txt.fitSize(timePaint, model.topTime, max(availForTime, 32f), timeSize, 6.4f, tracking = 0.25f)
            txt.draw(canvas, model.topTime, cursorX, top + 0.4f, timePaint, tracking = 0.25f)
        }

        model.staleLabel?.let { stale ->
            val text = if (compact) "CACHE ALT" else stale
            val badgeSize = if (compact) 7.0f else 7.8f
            val badgePaint = txt.paint(badgeSize, txt.interBold, bg)
            txt.fitSize(badgePaint, text.uppercase(), W * 0.40f, badgeSize, 6.4f, tracking = 0.4f)
            val padH = 2.6f
            val padV = 1.5f
            val badgeW = txt.width(badgePaint, text.uppercase(), 0.4f) + padH * 2f
            val badgeH = txt.boxHeight(badgePaint) + padV * 2f
            val left = W - m - badgeW
            val rect = RectF(left, top - 0.5f, W - m, top - 0.5f + badgeH)
            canvas.drawRect(rect, fill(ink))
            txt.draw(canvas, text.uppercase(), left + padH, rect.top + padV, badgePaint, tracking = 0.4f)
        }

        val ruleH = if (compact) 1.2f else 1.7f
        val topRuleY = top + metaH + 2.6f
        canvas.drawRect(m, topRuleY, W - m, topRuleY + ruleH, fill(ink))

        // Bottom block measurements. Reserve room for an hour-long native countdown too.
        val cdPresent = model.countdownTargetEpochMillis != null
        val cdSize = ArtStyleSpec.countdownSizeDp(ArtStyle.POSTER, compact)
        val cdPaint = txt.paint(cdSize, txt.sgBold, ink)
        val cdSample = countdownEstimateText(includePrefix = compact, model.countdownRemainingMillis)
        val cdBounds = Rect().also { cdPaint.getTextBounds(cdSample, 0, cdSample.length, it) }
        val cdFm = cdPaint.fontMetrics
        val cdBaseline = H - bottom - cdFm.descent
        val cdDigitTop = cdBaseline + cdBounds.top
        val cdDigitsW = txt.width(cdPaint, cdSample)
        val labelSize = if (compact) 7.4f else 8.2f
        val labelText = model.countdownLabel.uppercase()
        val labelPaint = txt.paint(labelSize, txt.interBold, alpha(ink, 240))
        val labelW = txt.width(labelPaint, labelText, 0.5f)
        val labelBox = txt.boxHeight(labelPaint)
        val rightColW = if (cdPresent) max(cdDigitsW, labelW) else 0f
        val leftColW = (W - 2f * m - if (cdPresent) rightColW + 6f else 0f).coerceAtLeast(48f)

        val nextSize = if (compact) 8.0f else 8.8f
        val nextPaint = txt.paint(nextSize, txt.interBold, alpha(ink, 225))
        val nextText = model.footer
        val nextLines = if (nextText.isBlank()) emptyList()
        else txt.fitOrWrap(nextPaint, nextText.uppercase(), leftColW, nextSize, 6.2f, tracking = 0.35f)
        val nextBox = txt.boxHeight(nextPaint)
        val nextTop = H - bottom - nextBox * nextLines.size

        val artistSize = if (compact) 9.4f else 11.0f
        val artistPaint = txt.paint(artistSize, txt.sgBold, ink)
        val artistText = model.detail.ifBlank { "—" }.uppercase()
        val artistLines = txt.fitOrWrap(artistPaint, artistText, leftColW, artistSize, 6.2f, tracking = 0.25f)
        val artistBox = txt.boxHeight(artistPaint)
        val artistTop = nextTop - (if (compact) 1.2f else 2.0f) - artistBox * artistLines.size

        val progress = model.progressPercent?.coerceIn(0, 100)
        var aboveArtist = artistTop
        var timesTop = artistTop
        if (progress != null) {
            val timeSize = if (compact) 7.8f else 8.8f
            val timeRowPaint = txt.paint(timeSize, txt.interBold, alpha(ink, 235))
            val timeBox = txt.boxHeight(timeRowPaint)
            timesTop = artistTop - (if (compact) 3.6f else 5.2f) - timeBox
            val barH = if (compact) 4.2f else 6.4f
            val barTop = timesTop - (if (compact) 2.2f else 3.2f) - barH
            val track = txt.paint(0f, txt.inter, Color.argb(128, 244, 239, 227))
            canvas.drawRoundRect(RectF(m, barTop, W - m, barTop + barH), barH / 2f, barH / 2f, track)
            val fullW = W - 2f * m
            val fillW = max(barH, fullW * progress / 100f)
            canvas.drawRoundRect(RectF(m, barTop, m + fillW, barTop + barH), barH / 2f, barH / 2f, fill(ink))
            if (model.startTime.isNotBlank()) {
                txt.draw(canvas, model.startTime, m, timesTop, timeRowPaint, tracking = 0.35f)
            }
            if (model.endTime.isNotBlank()) {
                // Keep the end time inside the left column so it never stacks right above the countdown.
                txt.draw(canvas, model.endTime, m + leftColW, timesTop, timeRowPaint, tracking = 0.35f, align = Paint.Align.RIGHT)
            }
            aboveArtist = barTop
        }
        val ruleBottomY = aboveArtist - (if (compact) 4.6f else 6.2f) - ruleH

        // Subject: two-line Swiss poster typography, fitted between the rules.
        val maxW = W - 2f * m
        val lines = ArtTypography.posterLines(model.subject)
        val areaTop = topRuleY + ruleH + (if (compact) 4.5f else 6.5f)
        val areaBottom = ruleBottomY - (if (compact) 3.0f else 4.5f)
        val areaH = (areaBottom - areaTop).coerceAtLeast(12f)
        val titlePaint = txt.paint(10f, txt.sgBold, ink)
        if (lines.size == 1) {
            var size = txt.fitSize(titlePaint, lines[0], maxW, if (compact) 46f else 72f, 9f, tracking = -0.2f)
            var glyphH = txt.glyphHeight(titlePaint, lines[0])
            if (glyphH > areaH && glyphH > 0f) {
                size *= areaH / glyphH
                titlePaint.textSize = size
                glyphH = txt.glyphHeight(titlePaint, lines[0])
            }
            val y = areaTop + ((areaH - glyphH) / 2f).coerceAtLeast(0f)
            txt.drawVisualTop(canvas, lines[0], m - 0.4f, y, titlePaint, tracking = -0.2f)
        } else {
            // Both lines share ONE size and tight leading, so the split subject reads as a
            // single typographic unit (GEMEINSCHAFTS- / KUNDE instead of small + huge).
            val line1 = lines[0]
            val line2 = lines[1]
            val cap = if (compact) 40f else 68f
            val s1 = txt.fitSize(titlePaint, line1, maxW, cap, 7f, tracking = -0.2f)
            val s2 = txt.fitSize(titlePaint, line2, maxW, cap, 7f, tracking = -0.2f)
            var size = min(s1, s2)
            var gap = size * 0.055f
            titlePaint.textSize = size
            var h1 = txt.glyphHeight(titlePaint, line1)
            var h2 = txt.glyphHeight(titlePaint, line2)
            val blockH = h1 + gap + h2
            if (blockH > areaH && blockH > 0f) {
                val f = ((areaH - gap) / (h1 + h2)).coerceAtLeast(0.35f)
                size *= f
                titlePaint.textSize = size
                h1 = txt.glyphHeight(titlePaint, line1)
                h2 = txt.glyphHeight(titlePaint, line2)
                gap = size * 0.055f
            }
            val startY = areaTop + ((areaH - (h1 + gap + h2)) / 2f).coerceAtLeast(0f)
            titlePaint.textSize = size
            txt.drawVisualTop(canvas, line1, m - 0.4f, startY, titlePaint, tracking = -0.2f)
            txt.drawVisualTop(canvas, line2, m - 0.4f, startY + h1 + gap, titlePaint, tracking = -0.2f)
        }

        // Draw left footer block
        var y = artistTop
        for (line in artistLines) {
            txt.draw(canvas, line, m, y, artistPaint, tracking = 0.25f)
            y += artistBox
        }
        y = nextTop
        for (line in nextLines) {
            txt.draw(canvas, line, m, y, nextPaint, tracking = 0.35f)
            y += nextBox
        }

        // Countdown label above native digits (large only; compact relies on digits + progress bar)
        if (cdPresent && !compact) {
            val minTopAfterTimes = if (progress != null) timesTop + txt.boxHeight(txt.paint(8.4f, txt.interBold, ink)) + 1.6f else artistTop
            val naturalTop = cdDigitTop - 1.5f - labelBox
            val labelTop = max(naturalTop, minTopAfterTimes)
            txt.draw(canvas, labelText, W - m, labelTop, labelPaint, tracking = 0.5f, align = Paint.Align.RIGHT)
        }
    }

    // ── EDITORIAL ─────────────────────────────────────────────────────────

    private fun paintEditorial(canvas: Canvas, W: Float, H: Float, model: ArtLessonModel, photo: Bitmap?) {
        val m = ArtStyleSpec.EDITORIAL_MARGIN
        val top = if (compact) 7f else 10f
        val bottom = ArtStyleSpec.EDITORIAL_BOTTOM
        val ink = ArtStyleSpec.EDITORIAL_INK
        val accent = model.visualAccent

        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W, H,
                intArrayOf(0xFFF5F0E5.toInt(), 0xFFECE3D1.toInt()),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, paper)
        drawGrain(canvas, W, H, 0x41A7C3L, light = false, count = if (compact) 200 else 320)

        val plateSize = min(W * (if (compact) 0.17f else 0.24f), H * (if (compact) 0.32f else 0.40f))
            .coerceAtLeast(20f)
        val plateX = W - m - plateSize
        val plateY = top
        val frameBorder = if (compact) 1.8f else 2.6f
        val inner = RectF(
            plateX + frameBorder, plateY + frameBorder,
            plateX + plateSize - frameBorder, plateY + plateSize - frameBorder
        )

        // Mounted print with a soft, graphic shadow
        val shadow = fill(Color.argb(26, 20, 14, 8))
        canvas.drawRoundRect(RectF(plateX + 0.4f, plateY + 1.5f, plateX + plateSize + 0.6f, plateY + plateSize + 1.9f), 1.2f, 1.2f, shadow)
        canvas.drawRect(RectF(plateX, plateY, plateX + plateSize, plateY + plateSize), fill(0xFFFCF8EF.toInt()))
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.45f
            color = alpha(ink, 68)
        }
        canvas.drawRect(RectF(plateX, plateY, plateX + plateSize, plateY + plateSize), borderPaint)
        canvas.save()
        canvas.clipRect(inner)
        if (photo != null) {
            drawCenterCrop(canvas, photo, inner.left, inner.top, inner.width(), inner.height())
        } else {
            canvas.translate(inner.left, inner.top)
            drawGenerativeCover(canvas, inner.width(), inner.height(), model.seedKey, model.subjectColor)
        }
        canvas.restore()

        // Kicker
        val kickerSize = if (compact) 8.4f else 9.4f
        val square = if (compact) 2.4f else 2.8f
        val kickerBox = kickerSize * 1.15f
        canvas.drawRect(m, top + (kickerBox - square) / 2f, m + square, top + (kickerBox + square) / 2f, fill(accent))
        val kickerX = m + square + 2.2f
        val kickerMaxW = max(40f, plateX - m - 6f)
        val kickerText = model.status.uppercase()
        val kickerBold = txt.paint(kickerSize, txt.interBold, alpha(ink, 240))
        val kickerRest = if (model.topTime.isNotBlank()) "· ${model.topTime.uppercase()}" else ""
        val kickerRegular = txt.paint(kickerSize, txt.inter, alpha(ink, 185))
        val fullKickerW = txt.width(kickerBold, kickerText, 0.55f) +
            (if (kickerRest.isNotBlank()) 3.0f + txt.width(kickerRegular, kickerRest, 0.35f) else 0f)
        val kScale = if (fullKickerW > kickerMaxW) (kickerMaxW / fullKickerW).coerceIn(0.72f, 1f) else 1f
        kickerBold.textSize = kickerSize * kScale
        kickerRegular.textSize = kickerSize * kScale
        var kx = kickerX
        kx += txt.draw(canvas, kickerText, kx, top, kickerBold, tracking = 0.55f * kScale)
        if (kickerRest.isNotBlank()) {
            kx += 3f
            txt.draw(canvas, kickerRest, kx, top, kickerRegular, tracking = 0.35f * kScale)
        }

        // Stale note: under the kicker on compact or narrow-tall widgets, otherwise as marginal note
        // below the plate caption. Narrow-tall widgets omit the decorative caption so full-width
        // artist/footer lines can never cross a caption column.
        val staleText = model.staleLabel
        val narrowCaption = !compact && W < 240f
        var titleTop = top + kickerBox + (if (compact) 3.6f else 8.2f)
        if ((compact || narrowCaption) && staleText != null) {
            val staleSize = if (compact) 8.0f else 8.6f
            val stalePaint = txt.paint(staleSize, txt.interBold, ArtStyleSpec.EDITORIAL_STALE)
            val staleY = top + kickerBox + 1.4f
            txt.fitSize(stalePaint, staleText, plateX - m - 6f, staleSize, 6.8f, tracking = 0.45f)
            txt.draw(canvas, staleText, m, staleY, stalePaint, tracking = 0.45f)
            titleTop = staleY + txt.boxHeight(stalePaint) + (if (compact) 1.8f else 3.0f)
        }

        if (!compact && !narrowCaption) {
            val captionX = max(m, plateX - 36f)
            val captionMaxW = max(40f, W - m - captionX)
            val capPaint = txt.paint(7.0f, txt.interBold, alpha(ink, 205))
            val capY = plateY + plateSize + 4.2f
            txt.draw(canvas, "ABB. 01", captionX, capY, capPaint, tracking = 0.55f)
            var nextCapY = capY + txt.boxHeight(capPaint) + 1.2f
            val subjectCap = "COVER FÜR ${model.subject.uppercase()}"
            val cap2 = txt.paint(6.8f, txt.interBold, alpha(ink, 165))
            txt.fitSize(cap2, subjectCap, captionMaxW, 6.8f, 5.4f, tracking = 0.35f)
            txt.draw(canvas, subjectCap, captionX, nextCapY, cap2, tracking = 0.35f)
            nextCapY += txt.boxHeight(cap2) + 2.2f
            if (staleText != null) {
                val stalePaint = txt.paint(8.4f, txt.interBold, ArtStyleSpec.EDITORIAL_STALE)
                txt.fitSize(stalePaint, staleText, captionMaxW, 8.4f, 6.6f, tracking = 0.45f)
                txt.draw(canvas, staleText, captionX, nextCapY, stalePaint, tracking = 0.45f)
            }
        }

        // Bottom furniture: hairline, progress bar, times, native countdown on the right.
        val cdSize = ArtStyleSpec.countdownSizeDp(ArtStyle.EDITORIAL, compact)
        val cdEstimatePaint = txt.paint(cdSize, txt.serifItalic, ink)
        val cdEstimateW = txt.width(cdEstimatePaint, countdownEstimateText(true, model.countdownRemainingMillis)) + 8f
        val timesSize = if (compact) 8.2f else 9.0f
        val timesPaint = txt.paint(timesSize, txt.interBold, alpha(ink, 192))
        val timesBox = txt.boxHeight(timesPaint)
        val timesTop = H - bottom - timesBox
        val progress = model.progressPercent?.coerceIn(0, 100)
        val barH = if (compact) 2.6f else 3.2f
        val hairY: Float
        if (progress != null) {
            val barTop = timesTop - (if (compact) 5.2f else 6.8f) - barH
            hairY = barTop - (if (compact) 5.0f else 6.5f)
        } else {
            hairY = timesTop - (if (compact) 13f else 16f)
        }
        canvas.drawRect(m, hairY, W - m, hairY + 0.55f, fill(alpha(ink, 88)))
        if (progress != null) {
            val barTop = timesTop - (if (compact) 5.2f else 6.8f) - barH
            val trackPaint = fill(0xFFCEC4B2.toInt())
            canvas.drawRoundRect(RectF(m, barTop, W - m, barTop + barH), barH / 2f, barH / 2f, trackPaint)
            val fullW = W - 2f * m
            val fillW = max(barH, fullW * progress / 100f)
            canvas.drawRoundRect(RectF(m, barTop, m + fillW, barTop + barH), barH / 2f, barH / 2f, fill(accent))
            canvas.drawCircle(m + fillW, barTop + barH / 2f, barH * 1.1f, fill(accent))
        }
        val timesText = when {
            model.startTime.isNotBlank() && model.endTime.isNotBlank() -> "${model.startTime} – ${model.endTime}"
            else -> model.topTime
        }
        if (timesText.isNotBlank()) {
            val timesMaxW = (W - 2f * m - cdEstimateW).coerceAtLeast(48f)
            txt.fitSize(timesPaint, timesText, timesMaxW, timesSize, 6.8f, tracking = 0.3f)
            txt.draw(canvas, timesText, m, timesTop, timesPaint, tracking = 0.3f)
        }

        // Title block with dynamic fit against the available height above the hairline.
        val lines = ArtTypography.editorialLines(model.subject)
        val maxTitleW = if (compact) max(60f, min(plateX - m - 7f, W * 0.68f)) else max(80f, min(plateX - m - 12f, W * 0.66f))
        val maxTitle = if (compact) 21f else 30f
        val minTitle = if (compact) 10.5f else 12.5f
        val artistSize = if (compact) 10.5f else 12.5f
        val nextSize = if (compact) 8.4f else 9.0f
        val artistPaint = txt.paint(artistSize, txt.serifItalic, alpha(ink, 242))
        val nextPaint = txt.paint(nextSize, txt.inter, alpha(ink, 188))
        val footerLines = if (model.footer.isNotBlank())
            txt.fitOrWrap(nextPaint, model.footer, W - 2f * m, nextSize, 6.8f, tracking = 0.1f)
        else emptyList()
        val footerBox = txt.boxHeight(nextPaint)

        var titleSize = maxTitle
        val probe = txt.paint(titleSize, txt.serif, ink)
        for (line in lines) {
            probe.typeface = if (line === lines.getOrNull(1)) txt.serifItalic else txt.serif
            titleSize = min(titleSize, txt.fitSize(probe, line, maxTitleW, titleSize, minTitle, tracking = -0.1f))
        }
        var titlePaint = txt.paint(titleSize, txt.serif, ink)

        var artistTop: Float
        var nextTop: Float
        var titleBlockBottom: Float
        while (true) {
            titlePaint = txt.paint(titleSize, txt.serif, ink)
            val advance = titleSize * 0.78f
            val lastBox = txt.boxHeight(titlePaint)
            titleBlockBottom = titleTop + (lines.size - 1) * advance + lastBox
            artistTop = titleBlockBottom + (if (compact) 3.2f else 6.5f)
            nextTop = artistTop + txt.boxHeight(artistPaint) + (if (compact) 1.6f else 3.4f)
            val nextBottom = nextTop + footerBox * footerLines.size
            if (nextBottom <= hairY - 1.5f || titleSize <= minTitle) break
            titleSize -= 0.6f
        }

        // Title lines: first regular, optional second italic.
        var y = titleTop
        for ((index, line) in lines.withIndex()) {
            val paint = txt.paint(titleSize, if (index == 1) txt.serifItalic else txt.serif, ink)
            txt.draw(canvas, line, m - 0.5f, y, paint, tracking = -0.1f)
            y += titleSize * 0.78f
        }
        if (model.detail.isNotBlank()) {
            txt.fitSize(artistPaint, model.detail, W - 2f * m, artistSize, 7.5f, tracking = 0.1f)
            txt.draw(canvas, model.detail, m + 0.6f, artistTop, artistPaint, tracking = 0.1f)
        }
        if (footerLines.isNotEmpty()) {
            var fy = nextTop
            for (line in footerLines) {
                txt.draw(canvas, line, m + 0.6f, fy, nextPaint, tracking = 0.1f)
                fy += footerBox
            }
        }
    }

    // ── Generative cover artwork ──────────────────────────────────────────

    private fun drawGenerativeCover(canvas: Canvas, W: Float, H: Float, seedKey: String, baseColor: Int) {
        val rng = Random(seedKey.hashCode().toLong() * 31L + 17L)
        val deep = ArtColors.mix(baseColor, 0xFF0E072A.toInt(), 0.86f)
        val mid = ArtColors.mix(baseColor, 0xFF3A1E9E.toInt(), 0.32f)
        val bright = ArtColors.mix(baseColor, 0xFFFFFFFF.toInt(), 0.22f)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W, H,
                intArrayOf(deep, mid, bright),
                floatArrayOf(0f, 0.56f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, bgPaint)

        fun glow(cx: Float, cy: Float, r: Float, color: Int, strength: Int) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    cx, cy, r,
                    intArrayOf(alpha(color, strength), alpha(color, 0)),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawCircle(cx, cy, r, p)
        }
        glow(0.10f * W, 0.95f * H, 0.62f * W, 0xFFFF7650.toInt(), 170)
        glow(0.70f * W, 0.30f * H, 0.50f * W, 0xFFC6ACFF.toInt(), 135)

        // Coral planet behind the sun
        canvas.drawCircle(0.575f * W, 0.455f * H, 0.205f * W, fill(Color.argb(150, 255, 116, 78)))

        // Orbital line
        val orbit = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.6f, W * 0.0026f)
            color = alpha(0xFFF8EEDA.toInt(), 78)
        }
        canvas.drawLine(0.33f * W, 0.62f * H, 1.02f * W, 0.03f * H, orbit)

        // Rings around the sun
        val sunX = 0.745f * W
        val sunY = 0.275f * H
        val sunR = 0.145f * W
        val ringSpecs = listOf(Triple(1.28f, 96, 0.0040f), Triple(1.58f, 70, 0.0032f), Triple(1.95f, 46, 0.0024f))
        for ((mult, a, widthFrac) in ringSpecs) {
            val rp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(0.5f, W * widthFrac)
                color = alpha(0xFFF8EEDA.toInt(), a)
            }
            canvas.drawCircle(sunX, sunY, sunR * mult, rp)
        }

        // Wavy ribbons
        for (i in 0 until 6) {
            val baseY = H * (0.49f + i * 0.085f)
            val amp = H * (0.030f + 0.004f * kotlin.math.sin(i * 1.7f + rng.nextFloat()))
            val freq = (2.1f + 0.22f * i) * Math.PI.toFloat() / W
            val phase = rng.nextFloat() * (2f * Math.PI.toFloat())
            val thick = H * 0.034f
            val path = Path()
            val topPoints = ArrayList<Pair<Float, Float>>()
            val steps = 48
            for (s in 0..steps) {
                val x = -0.03f * W + (1.06f * W) * s / steps
                val y = baseY + amp * kotlin.math.sin(freq * x + phase + i * 0.65f) +
                    0.35f * amp * kotlin.math.sin(2.3f * freq * x + phase * 1.3f)
                topPoints.add(x to y)
                if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            for (s in steps downTo 0) {
                val (x, y) = topPoints[s]
                path.lineTo(x, y + thick)
            }
            path.close()
            val (r, g, b, a) = when (i % 3) {
                0 -> intArrayOf(255, 128, 88, 74)
                1 -> intArrayOf(178, 148, 255, 62)
                else -> intArrayOf(248, 226, 190, 42)
            }.let { listOf(it[0], it[1], it[2], it[3]) }
            canvas.drawPath(path, fill(Color.argb(a, r, g, b)))
            if (i % 2 == 0) {
                val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = max(0.55f, W * 0.0022f)
                    color = alpha(0xFFF8EEDA.toInt(), 105)
                }
                val topPath = Path()
                for ((idx, pt) in topPoints.withIndex()) {
                    if (idx == 0) topPath.moveTo(pt.first, pt.second) else topPath.lineTo(pt.first, pt.second)
                }
                canvas.drawPath(topPath, stroke)
            }
        }

        // Halftone moon
        val hcX = 0.175f * W
        val hcY = 0.30f * H
        val hcR = 0.185f * W
        val spacing = 0.0155f * W
        val dotBase = 0.0092f * W
        val dotPaint = fill(alpha(0xFFF8EEDA.toInt(), 170))
        var hy = 0.09f * H
        while (hy < 0.53f * H) {
            var hx = 0.04f * W
            while (hx < 0.36f * W) {
                val dist = sqrt((hx - hcX) * (hx - hcX) + ((hy - hcY) * 1.04f) * ((hy - hcY) * 1.04f)) / hcR
                if (dist < 1f) {
                    val r = dotBase * (1f - dist * 0.82f)
                    if (r > 0.16f) canvas.drawCircle(hx, hy, r, dotPaint)
                }
                hx += spacing
            }
            hy += spacing
        }

        // Sun disc + highlight ring
        canvas.drawCircle(sunX, sunY, sunR, fill(0xFFF8EEDA.toInt()))
        val hl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.6f, W * 0.0034f)
            color = Color.argb(90, 255, 148, 104)
        }
        canvas.drawCircle(sunX + 0.008f * W, sunY + 0.012f * H, sunR * 0.86f, hl)

        // Small stars
        fun star(cx: Float, cy: Float, r: Float, color: Int) {
            val p = Path()
            val inner = r * 0.24f
            p.moveTo(cx, cy - r)
            p.lineTo(cx + inner, cy - inner); p.lineTo(cx + r, cy)
            p.lineTo(cx + inner, cy + inner); p.lineTo(cx, cy + r)
            p.lineTo(cx - inner, cy + inner); p.lineTo(cx - r, cy)
            p.lineTo(cx - inner, cy - inner); p.close()
            canvas.drawPath(p, fill(color))
        }
        val starShift = (rng.nextFloat() - 0.5f) * 0.03f
        star((0.395f + starShift) * W, 0.165f * H, 0.020f * W, alpha(0xFFF8EEDA.toInt(), 235))
        star(0.91f * W, 0.56f * H, 0.011f * W, alpha(0xFFF8EEDA.toInt(), 200))
        val smallRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.45f, W * 0.0020f)
            color = alpha(0xFFF8EEDA.toInt(), 130)
        }
        canvas.drawCircle(0.292f * W, 0.108f * H, 0.0075f * W, smallRing)

        // Vignette
        val vig = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                W / 2f, H / 2f, max(W, H) * 0.78f,
                intArrayOf(Color.TRANSPARENT, Color.TRANSPARENT, Color.argb(74, 4, 3, 12)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, vig)
    }

    // ── Shared helpers ────────────────────────────────────────────────────

    private fun drawScrim(
        canvas: Canvas, W: Float, H: Float,
        topFraction: Float, topAlpha: Int,
        bottomStart: Float, bottomAlpha: Int,
        color: Int
    ) {
        val base = Color.rgb(Color.red(color), Color.green(color), Color.blue(color))
        val topH = H * topFraction
        if (topAlpha > 0 && topH > 0f) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, 0f, topH,
                    intArrayOf(alpha(base, topAlpha), alpha(base, 0)),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, topH, p)
        }
        val startY = H * bottomStart
        if (bottomAlpha > 0 && startY < H) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, startY, 0f, H,
                    intArrayOf(alpha(base, 0), alpha(base, (bottomAlpha * 0.62f).toInt()), alpha(base, bottomAlpha)),
                    floatArrayOf(0f, 0.60f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, startY, W, H, p)
        }
    }

    private fun drawCenterCrop(canvas: Canvas, bitmap: Bitmap, left: Float, top: Float, width: Float, height: Float) {
        val bw = bitmap.width.toFloat()
        val bh = bitmap.height.toFloat()
        if (bw <= 0f || bh <= 0f || width <= 0f || height <= 0f) return
        val target = width / height
        val src: Rect
        if (bw / bh > target) {
            val cropW = bh * target
            src = Rect(((bw - cropW) / 2f).roundToInt(), 0, ((bw + cropW) / 2f).roundToInt(), bh.roundToInt())
        } else {
            val cropH = bw / target
            src = Rect(0, ((bh - cropH) / 2f).roundToInt(), bw.roundToInt(), ((bh + cropH) / 2f).roundToInt())
        }
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(bitmap, src, RectF(left, top, left + width, top + height), paint)
    }

    private fun drawGrain(canvas: Canvas, W: Float, H: Float, seed: Long, light: Boolean, count: Int) {
        val rng = Random(seed)
        val lightPts = FloatArray(count * 2)
        val darkPts = FloatArray(count * 2)
        var li = 0
        var di = 0
        var made = 0
        while (made < count) {
            val x = rng.nextFloat() * W
            val y = rng.nextFloat() * H
            if (rng.nextBoolean()) {
                lightPts[li++] = x; lightPts[li++] = y
            } else {
                darkPts[di++] = x; darkPts[di++] = y
            }
            made++
        }
        if (li > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 0.42f
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(if (light) 22 else 16, 255, 250, 240)
            }
            canvas.drawPoints(lightPts, 0, li, p)
        }
        if (di > 0) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                strokeWidth = 0.42f
                strokeCap = Paint.Cap.ROUND
                color = Color.argb(if (light) 20 else 16, 10, 8, 14)
            }
            canvas.drawPoints(darkPts, 0, di, p)
        }
    }

    /** Worst-case width sample for the native Chronometer (one hour adds the hour field). */
    private fun countdownEstimateText(includePrefix: Boolean, remainingMillis: Long?): String {
        val longFormat = remainingMillis != null && remainingMillis >= 3_600_000L
        val time = if (longFormat) "00:00:00" else "00:00"
        return if (includePrefix) "noch $time" else time
    }

    private fun alpha(color: Int, a: Int): Int = Color.argb(a.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
}
