package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import com.monkee.iservplan.widget.WidgetScheduleEngine.AlarmPhase
import java.util.Random
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

object SchoolAlarmArtStyle {
    const val NIGHT = 0xFF070C22.toInt()
    const val NIGHT_2 = 0xFF192353.toInt()
    const val CREAM = 0xFFFFF4DA.toInt()
    const val LAVENDER = 0xFFB8C1EF.toInt()
    const val FACE = 0xFFFFE7A6.toInt()
    const val FACE_EDGE = 0xFFE8B95A.toInt()
    const val BELL = 0xFFFF7A5C.toInt()
    const val HAND = 0xFF0B1233.toInt()
    const val BUTTER = 0xFFFFD66B.toInt()
    const val STALE_BG = 0xFFFFD66B.toInt()
    const val STALE_INK = 0xFF1A1630.toInt()
    const val OK = 0xFF8FF0B5.toInt()
    const val WARN = 0xFFFFC65C.toInt()
    const val WARN_INK = 0xFF1A1630.toInt()
    const val MUTED = 0xFF8C96C8.toInt()
}

/**
 * "Nachtuhr": deep indigo night sky with a hand-drawn analog alarm clock.
 *
 * The visual state follows the settings switch, not the schedule:
 *  - ON: full colour, wake time when one exists (also in holidays / no upcoming lesson).
 *  - OFF: completely grey with the crescent moon in the dial.
 *  - PROBLEM (enabled but cannot ring): grey with a small amber warning sign, never coloured.
 *
 * Footprints: 1x1 shows only the alarm clock picture (no text, no time); 2x1 shows one
 * large statement plus one short label and no analog clock; larger cards show the full
 * layout. An optional user photo replaces the night sky as a tinted background.
 */
class SchoolAlarmArtPainter(
    context: Context,
    private val W: Float,
    private val H: Float,
    private val tier: ArtCanvasTier
) {
    private val txt = ArtText(context)
    private var colored: Boolean = true
    private var state: AlarmArtState = AlarmArtState.ON

    private data class Block(val paint: Paint, val lines: List<String>, val advance: Float, val height: Float)

    fun paint(canvas: Canvas, model: AlarmArtModel, photo: Bitmap? = null) {
        state = model.state
        colored = state == AlarmArtState.ON
        ArtBrush.clipRounded(canvas, W, H) {
            paintBackground(canvas, photo)
            when {
                W < ONE_BY_ONE_MAX_WIDTH_DP -> paintOneByOne(canvas, model)
                tier == ArtCanvasTier.MICRO -> paintMicro(canvas, model)
                W >= 176f -> paintWide(canvas, model)
                else -> paintCentered(canvas, model)
            }
        }
    }

    /** OFF and PROBLEM render the whole design in greyscale; only the warning sign stays amber. */
    private fun c(color: Int): Int = if (colored) color else ArtColors.grayscale(color)

    // ── Background ───────────────────────────────────────────────────────

    private fun paintBackground(canvas: Canvas, photo: Bitmap?) {
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            ArtPhotoLayer.drawVerticalScrim(
                canvas, W, H,
                topColor = c(SchoolAlarmArtStyle.NIGHT),
                bottomColor = c(SchoolAlarmArtStyle.NIGHT_2),
                topAlpha = 168, bottomAlpha = 208
            )
            ArtBrush.grain(canvas, W, H, 0x51A7C0L, light = true, count = if (tier == ArtCanvasTier.LARGE) 160 else 90)
            return
        }
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W * 0.65f, H,
                intArrayOf(c(SchoolAlarmArtStyle.NIGHT), c(SchoolAlarmArtStyle.NIGHT_2)),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, bg)
        val rng = Random(0x51A7C0L)
        val count = if (tier == ArtCanvasTier.LARGE) 54 else if (tier == ArtCanvasTier.COMPACT) 34 else 18
        val star = Paint(Paint.ANTI_ALIAS_FLAG)
        repeat(count) {
            val x = rng.nextFloat() * W
            val y = rng.nextFloat() * H
            val r = 0.35f + rng.nextFloat() * (if (tier == ArtCanvasTier.LARGE) 0.85f else 0.65f)
            val a = 46 + rng.nextInt(130)
            star.color = ArtBrush.alpha(c(SchoolAlarmArtStyle.CREAM), a)
            canvas.drawCircle(x, y, r, star)
            if (rng.nextFloat() < 0.13f) {
                val cross = ArtBrush.stroke(ArtBrush.alpha(c(SchoolAlarmArtStyle.CREAM), a / 2), 0.55f)
                canvas.drawLine(x - r * 2.2f, y, x + r * 2.2f, y, cross)
                canvas.drawLine(x, y - r * 2.2f, x, y + r * 2.2f, cross)
            }
        }
        // Soft horizon glow near the lower right.
        val horizon = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ArtBrush.alpha(c(SchoolAlarmArtStyle.FACE), 16)
        }
        canvas.drawCircle(W * 0.72f, H * 1.20f, max(W, H) * 0.66f, horizon)
        ArtBrush.grain(canvas, W, H, 0x99A1F0L, light = true, count = if (tier == ArtCanvasTier.LARGE) 200 else 130)
    }

    // ── Warning sign ─────────────────────────────────────────────────────

    private fun drawWarningBadge(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val halfW = r * 1.04f
        val topY = cy - r * 0.92f
        val bottomY = cy + r * 0.84f
        val path = Path().apply {
            moveTo(cx, topY)
            lineTo(cx + halfW, bottomY)
            lineTo(cx - halfW, bottomY)
            close()
        }
        canvas.drawPath(path, ArtBrush.fill(SchoolAlarmArtStyle.WARN))
        val edge = ArtBrush.stroke(ArtBrush.alpha(SchoolAlarmArtStyle.WARN_INK, 120), max(0.7f, r * 0.08f))
        edge.strokeJoin = Paint.Join.ROUND
        canvas.drawPath(path, edge)
        val stem = ArtBrush.stroke(SchoolAlarmArtStyle.WARN_INK, max(1.3f, r * 0.20f)).apply { strokeCap = Paint.Cap.ROUND }
        canvas.drawLine(cx, cy - r * 0.36f, cx, cy + r * 0.20f, stem)
        canvas.drawCircle(cx, cy + r * 0.50f, max(0.9f, r * 0.12f), ArtBrush.fill(SchoolAlarmArtStyle.WARN_INK))
    }

    // ── Analog alarm clock ───────────────────────────────────────────────

    private fun drawAlarmClock(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        model: AlarmArtModel,
        showHands: Boolean = true
    ) {
        val active = colored
        // Warm halo.
        canvas.drawCircle(cx, cy, r * 1.34f, ArtBrush.fill(ArtBrush.alpha(c(SchoolAlarmArtStyle.FACE), if (active) 30 else 16)))
        canvas.drawCircle(cx, cy, r * 1.22f, ArtBrush.stroke(ArtBrush.alpha(c(SchoolAlarmArtStyle.FACE), if (active) 58 else 32), 0.9f))

        // Legs behind the face.
        val leg = ArtBrush.stroke(c(SchoolAlarmArtStyle.FACE_EDGE), (r * 0.105f).coerceAtLeast(1.4f)).apply {
            strokeCap = Paint.Cap.ROUND
        }
        val footY = cy + r * 1.02f
        canvas.drawLine(cx - r * 0.56f, cy + r * 0.76f, cx - r * 0.80f, footY, leg)
        canvas.drawLine(cx + r * 0.56f, cy + r * 0.76f, cx + r * 0.80f, footY, leg)

        // Twin bells behind the face.
        val bellR = r * 0.30f
        val bells = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = c(SchoolAlarmArtStyle.BELL)
        }
        canvas.drawCircle(cx - r * 0.58f, cy - r * 0.78f, bellR, bells)
        canvas.drawCircle(cx + r * 0.58f, cy - r * 0.78f, bellR, bells)
        val bellHi = ArtBrush.fill(ArtBrush.alpha(c(SchoolAlarmArtStyle.CREAM), 80))
        canvas.drawCircle(cx - r * 0.64f, cy - r * 0.84f, bellR * 0.30f, bellHi)
        canvas.drawCircle(cx + r * 0.52f, cy - r * 0.84f, bellR * 0.30f, bellHi)
        // Small crown button between the bells.
        canvas.drawCircle(cx, cy - r * 1.03f, r * 0.085f, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE_EDGE)))
        canvas.drawLine(cx, cy - r * 0.95f, cx, cy - r * 0.86f, ArtBrush.stroke(c(SchoolAlarmArtStyle.FACE_EDGE), r * 0.08f))

        // Rim + face.
        val rimW = (r * 0.10f).coerceAtLeast(1.2f)
        canvas.drawCircle(cx, cy, r, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE_EDGE)))
        canvas.drawCircle(cx, cy, r - rimW, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE)))
        canvas.drawCircle(cx, cy, r - rimW - 1.2f, ArtBrush.stroke(ArtBrush.alpha(c(SchoolAlarmArtStyle.HAND), 40), 0.7f))

        // Twelve hour ticks; quarters are longer and heavier.
        val innerR = r - rimW - 1.2f
        for (i in 0 until 12) {
            val deg = i * 30f - 90f
            val rad = Math.toRadians(deg.toDouble())
            val major = i % 3 == 0
            val from = innerR * (if (major) 0.72f else 0.79f)
            val to = innerR * 0.88f
            val tick = ArtBrush.stroke(
                ArtBrush.alpha(c(SchoolAlarmArtStyle.HAND), if (colored) 225 else 140),
                (if (major) r * 0.050f else r * 0.032f).coerceAtLeast(0.8f)
            ).apply { strokeCap = Paint.Cap.ROUND }
            canvas.drawLine(
                cx + cos(rad).toFloat() * from,
                cy + sin(rad).toFloat() * from,
                cx + cos(rad).toFloat() * to,
                cy + sin(rad).toFloat() * to,
                tick
            )
        }

        val hour = model.wakeHour
        val minute = model.wakeMinute
        if (showHands && hour != null && minute != null) {
            val minDeg = minute * 6f - 90f
            val hourDeg = ((hour % 12) + minute / 60f) * 30f - 90f
            val hand = ArtBrush.stroke(c(SchoolAlarmArtStyle.HAND), (r * 0.08f).coerceAtLeast(1.2f)).apply {
                strokeCap = Paint.Cap.ROUND
            }
            val thin = ArtBrush.stroke(c(SchoolAlarmArtStyle.HAND), (r * 0.052f).coerceAtLeast(0.9f)).apply {
                strokeCap = Paint.Cap.ROUND
            }
            val hRad = Math.toRadians(hourDeg.toDouble())
            val mRad = Math.toRadians(minDeg.toDouble())
            canvas.drawLine(
                cx, cy,
                cx + cos(hRad).toFloat() * innerR * 0.46f,
                cy + sin(hRad).toFloat() * innerR * 0.46f,
                hand
            )
            canvas.drawLine(
                cx, cy,
                cx + cos(mRad).toFloat() * innerR * 0.68f,
                cy + sin(mRad).toFloat() * innerR * 0.68f,
                thin
            )
            canvas.drawCircle(cx, cy, r * 0.085f, ArtBrush.fill(c(SchoolAlarmArtStyle.BELL)))
            canvas.drawCircle(cx, cy, r * 0.032f, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE)))
        } else if (state == AlarmArtState.OFF) {
            // Off: crescent moon resting in the dial.
            val moon = ArtBrush.fill(ArtBrush.alpha(c(SchoolAlarmArtStyle.HAND), 200))
            canvas.drawCircle(cx - r * 0.02f, cy + r * 0.02f, r * 0.21f, moon)
            canvas.drawCircle(cx + r * 0.07f, cy - r * 0.05f, r * 0.18f, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE)))
            val tiny = ArtBrush.fill(ArtBrush.alpha(c(SchoolAlarmArtStyle.HAND), 170))
            canvas.drawCircle(cx + r * 0.18f, cy + r * 0.12f, r * 0.028f, tiny)
        } else {
            // On without a wake time, or the 1x1 icon: no hands, only a quiet hub.
            canvas.drawCircle(cx, cy, r * 0.085f, ArtBrush.fill(c(SchoolAlarmArtStyle.BELL)))
            canvas.drawCircle(cx, cy, r * 0.032f, ArtBrush.fill(c(SchoolAlarmArtStyle.FACE)))
        }

        // Glass reflection arc in the upper-left.
        val glint = ArtBrush.stroke(ArtBrush.alpha(c(SchoolAlarmArtStyle.CREAM), 125), (r * 0.035f).coerceAtLeast(0.7f)).apply {
            strokeCap = Paint.Cap.ROUND
        }
        canvas.drawArc(
            RectF(cx - innerR * 0.72f, cy - innerR * 0.72f, cx + innerR * 0.72f, cy + innerR * 0.72f),
            198f, 52f, false, glint
        )
    }

    private fun drawCrescent(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, strokeW: Float) {
        val arc = ArtBrush.stroke(color, strokeW).apply { strokeCap = Paint.Cap.ROUND }
        canvas.drawArc(RectF(cx - r, cy - r, cx + r, cy + r), 55f, 250f, false, arc)
        val star = ArtBrush.fill(color)
        canvas.drawCircle(cx + r * 0.95f, cy - r * 0.72f, strokeW * 0.85f, star)
        canvas.drawCircle(cx + r * 1.28f, cy - r * 0.22f, strokeW * 0.50f, star)
    }

    // ── 1x1: only the alarm clock picture ────────────────────────────────

    private fun paintOneByOne(canvas: Canvas, model: AlarmArtModel) {
        val side = min(W, H)
        val r = (side * 0.29f).coerceAtLeast(5.5f)
        val cx = W / 2f
        val cy = H * 0.50f
        drawAlarmClock(canvas, cx, cy, r, model, showHands = false)
        if (state == AlarmArtState.PROBLEM) {
            val br = (side * 0.115f).coerceAtLeast(4.8f)
            drawWarningBadge(canvas, W - br * 1.12f, br * 1.30f, br)
        }
    }

    // ── 2x1 strip: one large statement, one short label, no dial ─────────

    private fun paintMicro(canvas: Canvas, model: AlarmArtModel) {
        val m = 12f
        val top = 6.5f
        val bottom = 6.5f
        val hero = AlarmArtModelFactory.microHero(model)
        val label = AlarmArtModelFactory.microLabel(model)
        val hasWarning = state == AlarmArtState.PROBLEM
        val badgeR = if (hasWarning) (H * 0.135f).coerceIn(6f, 13f) else 0f
        val badgeSpace = if (hasWarning) badgeR * 3.2f else 0f
        val contentW = (W - 2f * m - badgeSpace).coerceAtLeast(28f)

        val heroMax = min(48f, H * 0.64f).coerceAtLeast(18f)
        val heroColor = c(if (state == AlarmArtState.ON) SchoolAlarmArtStyle.CREAM else SchoolAlarmArtStyle.LAVENDER)
        val heroPaint = txt.paint(heroMax, txt.sgBold, heroColor)
        txt.fitSize(heroPaint, hero, contentW, heroMax, 13f, tracking = -0.1f)
        val heroH = heroPaint.textSize * 0.80f

        val labelSize = (H * 0.155f).coerceIn(7.2f, 10.0f)
        val labelColor = c(
            if (state == AlarmArtState.ON) SchoolAlarmArtStyle.BUTTER else SchoolAlarmArtStyle.LAVENDER
        )
        val labelPaint = txt.paint(labelSize, txt.interBold, labelColor)
        val labelText = label.uppercase()
        if (labelText.isNotBlank()) {
            txt.fitSize(labelPaint, labelText, contentW, labelSize, 6.4f, tracking = 0.45f)
        }
        val labelH = if (labelText.isNotBlank()) labelPaint.textSize * 0.82f else 0f
        val gap = (H * 0.055f).coerceIn(2f, 4f)
        val totalH = heroH + (if (labelH > 0f) gap + labelH else 0f)
        var y = top + ((H - top - bottom - totalH) / 2f).coerceAtLeast(0f)
        txt.drawVisualTop(canvas, hero, m - 0.4f, y, heroPaint, tracking = -0.1f)
        y += heroH + gap
        if (labelH > 0f) {
            txt.drawVisualTop(canvas, labelText, m, y, labelPaint, tracking = 0.45f)
        }
        if (hasWarning) {
            drawWarningBadge(canvas, W - m - badgeR * 0.95f, H / 2f, badgeR)
        }
    }

    // ── Wide card (3x2, 4x2, 4x3 ...) ────────────────────────────────────

    private fun paintWide(canvas: Canvas, model: AlarmArtModel) {
        val large = tier == ArtCanvasTier.LARGE
        val m = if (large) 13f else 10f
        val top = if (large) 12f else 8f
        val bottom = if (large) 12f else 8f
        val maxByHeight = (H - top - bottom - 2f) / 2.13f
        val dialR = min(if (large) 46f else 30f, min(maxByHeight, W * 0.185f)).coerceAtLeast(11f)
        val cx = m + dialR * 0.92f + 0.6f
        val cy = top + dialR * 1.08f + 0.4f
        drawAlarmClock(canvas, cx, cy, dialR, model)

        val clockBottom = cy + dialR * 1.05f + 1.6f
        val clockRight = cx + dialR * 0.92f
        val textX = clockRight + (if (large) 11f else 7.5f)
        val textW = (W - m - textX).coerceAtLeast(40f)
        val textBottom = H - bottom
        val statusColor = c(statusColor(model.phase))
        val hasWarning = state == AlarmArtState.PROBLEM

        // Status row with dot and stale tag.
        val statusSize = if (large) 9.2f else 7.8f
        val staleShort = model.staleLabel?.let { label ->
            if (large) label.uppercase() else "CACHE ALT"
        }
        val stalePaint = txt.paint(statusSize - 0.6f, txt.interBold, c(SchoolAlarmArtStyle.STALE_INK))
        val stalePadH = 4.6f
        val stalePadV = 1.7f
        var staleText = staleShort
        var staleW = 0f
        if (staleText != null) {
            txt.fitSize(stalePaint, staleText, textW * 0.55f, statusSize - 0.6f, 5.6f, tracking = 0.3f)
            staleW = txt.width(stalePaint, staleText, 0.3f) + stalePadH * 2f
        }
        val dotR = (statusSize * 0.27f).coerceAtLeast(1.9f)
        canvas.drawCircle(textX + dotR, top + statusSize * 0.42f, dotR, ArtBrush.fill(statusColor))
        val statusX = textX + dotR * 2f + 2.6f
        val statusMaxW = (if (staleText != null) textX + textW - staleW - 4f else textX + textW) - statusX
        val statusPaint = txt.paint(statusSize, txt.interBold, c(SchoolAlarmArtStyle.CREAM))
        txt.fitSize(statusPaint, model.status.uppercase(), statusMaxW.coerceAtLeast(12f), statusSize, 5.4f, tracking = 0.6f)
        txt.draw(canvas, model.status.uppercase(), statusX, top, statusPaint, tracking = 0.6f)
        val staleH = if (staleText != null) txt.boxHeight(stalePaint) + stalePadV * 2f else 0f
        if (staleText != null) {
            val tagLeft = textX + textW - staleW
            val tagTop = top - 1.2f
            canvas.drawRect(RectF(tagLeft, tagTop, textX + textW, tagTop + staleH), ArtBrush.fill(c(SchoolAlarmArtStyle.STALE_BG)))
            txt.draw(canvas, staleText, tagLeft + stalePadH, tagTop + stalePadV, stalePaint, tracking = 0.3f)
        }
        val statusH = max(statusSize * 0.80f, staleH)

        // Hero wake time (or AUS / FREI when no time exists).
        val hero = heroText(model)
        val hasClockTime = model.wakeHour != null
        val heroColor = c(
            if (hasClockTime || model.isActuallyScheduled) SchoolAlarmArtStyle.CREAM else SchoolAlarmArtStyle.LAVENDER
        )
        val heroMax = if (large) 38f else 28f
        val heroPaint = txt.paint(heroMax, txt.sgBold, heroColor)
        val badgeR = if (hasWarning) (if (large) 10f else 8f) else 0f
        val heroMaxW = (textW - if (hasWarning) badgeR * 2.4f + 4f else 0f).coerceAtLeast(24f)
        txt.fitSize(heroPaint, hero, heroMaxW, heroMax, 12f, tracking = -0.1f)
        val heroTop = top + statusH + (if (large) 5f else 3f)
        txt.drawVisualTop(canvas, hero, textX - 0.4f, heroTop, heroPaint, tracking = -0.1f)
        val heroH = heroPaint.textSize * 0.78f
        if (hasWarning) {
            drawWarningBadge(canvas, textX + textW - badgeR, heroTop + heroH * 0.52f, badgeR)
        }

        var y = heroTop + heroH + (if (large) 3.5f else 2f)
        if (model.wakeCaption.isNotBlank()) {
            val capPaint = txt.paint(if (large) 9f else 7.6f, txt.interBold, ArtBrush.alpha(c(SchoolAlarmArtStyle.LAVENDER), 235))
            val cap = model.wakeCaption.uppercase()
            txt.fitSize(capPaint, cap, textW, capPaint.textSize, 5.8f, tracking = 0.5f)
            txt.drawVisualTop(canvas, cap, textX, y, capPaint, tracking = 0.5f)
            y += capPaint.textSize * 0.80f + (if (large) 5f else 3.4f)
        }
        canvas.drawRect(RectF(textX, y, textX + textW, y + 0.75f), ArtBrush.fill(ArtBrush.alpha(c(SchoolAlarmArtStyle.LAVENDER), 85)))
        y += if (large) 7f else 5f

        // Tomorrow + detail blocks, dropping lower-priority lines if the card is very short.
        val labelPaint = txt.paint(if (large) 8.2f else 6.9f, txt.interBold, c(SchoolAlarmArtStyle.BUTTER))
        val tomorrowPaint = txt.paint(if (large) 10.5f else 8.8f, txt.interBold, c(SchoolAlarmArtStyle.CREAM))
        val detailPaint = txt.paint(if (large) 8.8f else 7.4f, txt.inter, ArtBrush.alpha(c(SchoolAlarmArtStyle.LAVENDER), 215))
        val labelText = model.tomorrowLabel.uppercase()
        val labelLines = if (labelText.isNotBlank() && model.tomorrowText.isNotBlank()) {
            txt.paragraphLines(labelPaint, labelText, textW, 1, labelPaint.textSize, 5.4f, tracking = 0.5f)
        } else emptyList()
        val labelBlock = blockOf(labelPaint, labelLines, 0.94f)
        val tomorrowBlock = textBlock(tomorrowPaint, model.tomorrowText, textW, if (large) 3 else 2, tomorrowPaint.textSize, 6.2f)
        val detailBlock = textBlock(detailPaint, model.detailText, textW, if (large) 3 else 2, detailPaint.textSize, 5.8f)

        val avail = (textBottom - y).coerceAtLeast(0f)
        var includeLabel = labelBlock != null
        var includeDetail = detailBlock != null
        var includeTomorrow = tomorrowBlock != null
        fun requiredHeight(lbl: Boolean, tom: Boolean, det: Boolean): Float {
            var h = 0f
            if (lbl && labelBlock != null) h += labelBlock.height + 1.6f
            if (tom && tomorrowBlock != null) h += tomorrowBlock.height
            if (det && detailBlock != null) h += (if (h > 0f) 2.8f else 0f) + detailBlock.height
            return h
        }
        if (requiredHeight(includeLabel, includeTomorrow, includeDetail) > avail) includeDetail = false
        if (requiredHeight(includeLabel, includeTomorrow, includeDetail) > avail) includeLabel = false
        if (requiredHeight(includeLabel, includeTomorrow, includeDetail) > avail) {
            // Keep whatever fits; fall back to a one-line detail or the wake caption alone.
            if (tomorrowBlock != null && tomorrowBlock.height <= avail) {
                includeTomorrow = true
                includeLabel = false
                includeDetail = false
            } else {
                includeTomorrow = false
                includeDetail = false
                includeLabel = false
            }
        }

        if (includeLabel && labelBlock != null) {
            drawBlock(canvas, labelBlock, textX, y, Paint.Align.LEFT, 0.5f)
            y += labelBlock.height + 1.6f
        }
        if (includeTomorrow && tomorrowBlock != null) {
            drawBlock(canvas, tomorrowBlock, textX, y, Paint.Align.LEFT, 0.05f)
            y += tomorrowBlock.height
        }
        if (includeDetail && detailBlock != null) {
            if (includeTomorrow || includeLabel) y += 2.8f
            drawBlock(canvas, detailBlock, textX, y, Paint.Align.LEFT, 0.08f)
        }

        // Crescent + star in the space below the clock, when there is room.
        val freeLeftTop = clockBottom + 4f
        if (textBottom - freeLeftTop >= 16f) {
            val freeH = textBottom - freeLeftTop
            val cr = min(dialR * 0.36f, freeH * 0.34f).coerceAtLeast(5f)
            drawCrescent(
                canvas,
                cx - 1f,
                freeLeftTop + freeH * 0.46f,
                cr,
                ArtBrush.alpha(c(SchoolAlarmArtStyle.BUTTER), 190),
                (dialR * 0.055f).coerceAtLeast(1.0f)
            )
        }
    }

    // ── Centered layout for narrow cards (2x2, 2x3) ──────────────────────

    private fun paintCentered(canvas: Canvas, model: AlarmArtModel) {
        val tall = H >= 160f
        val m = 9f
        val top = 6.5f
        val bottom = 7f
        val hasWarning = state == AlarmArtState.PROBLEM
        val dialR = if (tall) min(W * 0.28f, 34f) else min(W * 0.24f, H * 0.20f).coerceAtLeast(11f)
        val cx = W / 2f
        val cy = top + dialR * 1.08f
        drawAlarmClock(canvas, cx, cy, dialR, model)
        val clockBottom = cy + dialR * 1.05f + (if (tall) 1.6f else 1.2f)
        val contentW = (W - 2f * m).coerceAtLeast(30f)
        val contentBottom = H - bottom
        val statusColor = c(statusColor(model.phase))
        if (hasWarning) {
            val br = (if (tall) 9.5f else 7.5f).coerceAtMost(W * 0.12f)
            drawWarningBadge(canvas, W - m - br * 0.9f, top + br * 1.1f, br)
        }

        // Status + caption combined in one centred metadata line.
        val hero = heroText(model)
        val heroColor = c(
            if (model.wakeHour != null || model.isActuallyScheduled) SchoolAlarmArtStyle.CREAM else SchoolAlarmArtStyle.LAVENDER
        )
        val heroMax = if (tall) 34f else 23f
        val heroPaint = txt.paint(heroMax, txt.sgBold, heroColor)
        txt.fitSize(heroPaint, hero, contentW, heroMax, 11f, tracking = -0.1f)
        val heroH = heroPaint.textSize * 0.78f

        val metaSize = if (tall) 8.6f else 7.2f
        val metaParts = listOf(model.status.uppercase(), model.wakeCaption.uppercase()).filter { it.isNotBlank() }
        val metaText = metaParts.joinToString(" · ")
        val metaPaint = txt.paint(metaSize, txt.interBold, c(SchoolAlarmArtStyle.CREAM))
        val metaDotR = (metaSize * 0.27f).coerceAtLeast(1.8f)
        val metaFullW = metaDotR * 2f + 2.6f + txt.width(metaPaint, metaText, 0.45f)
        if (metaFullW > contentW) {
            txt.fitSize(metaPaint, metaText, (contentW - metaDotR * 2f - 2.6f).coerceAtLeast(16f), metaSize, 5.2f, tracking = 0.45f)
        }
        val metaW = metaDotR * 2f + 2.6f + txt.width(metaPaint, metaText, 0.45f)
        val metaH = metaPaint.textSize * 0.80f

        val gapHero = if (tall) 3.5f else 1.6f
        var y = clockBottom + (if (tall) 5f else 4.2f)
        txt.drawVisualTop(canvas, hero, cx, y, heroPaint, tracking = -0.1f, align = Paint.Align.CENTER)
        y += heroH + gapHero
        if (metaText.isNotBlank()) {
            val startX = cx - metaW / 2f
            canvas.drawCircle(startX + metaDotR, y + metaPaint.textSize * 0.42f, metaDotR, ArtBrush.fill(statusColor))
            txt.drawVisualTop(canvas, metaText, startX + metaDotR * 2f + 2.6f, y, metaPaint, tracking = 0.45f)
            y += metaH
        }

        // Remaining stack: tomorrow, stale tag, detail. Decide what fits; never clip.
        val tomorrowPaint = txt.paint(if (tall) 9.4f else 7.4f, txt.interBold, c(SchoolAlarmArtStyle.CREAM))
        val detailPaint = txt.paint(if (tall) 8.4f else 7.0f, txt.inter, ArtBrush.alpha(c(SchoolAlarmArtStyle.LAVENDER), 215))
        val labelPaint = txt.paint(if (tall) 7.8f else 6.6f, txt.interBold, c(SchoolAlarmArtStyle.BUTTER))
        val stalePaint = txt.paint(if (tall) 7.2f else 6.0f, txt.interBold, c(SchoolAlarmArtStyle.STALE_INK))
        val stalePadH = 5f
        val stalePadV = if (tall) 2f else 1.4f
        val staleText = model.staleLabel?.let { "CACHE ALT" }
        val staleW = if (staleText != null) txt.width(stalePaint, staleText, 0.35f) + stalePadH * 2f else 0f
        val staleH = if (staleText != null) txt.boxHeight(stalePaint) + stalePadV * 2f else 0f

        val gapAfterMeta = if (tall) 5.5f else 2.0f
        val avail = (contentBottom - (y + gapAfterMeta)).coerceAtLeast(0f)
        val staleNeed = if (staleText != null) staleH + 1.8f else 0f
        val labelText = model.tomorrowLabel.uppercase()
        val labelBlock = if (tall && labelText.isNotBlank() && model.tomorrowText.isNotBlank()) {
            val lines = txt.paragraphLines(labelPaint, labelText, contentW, 1, labelPaint.textSize, 5.2f, tracking = 0.45f)
            blockOf(labelPaint, lines, 0.94f)
        } else null

        val tomorrowBlock = textBlock(tomorrowPaint, model.tomorrowText, contentW, if (tall) 2 else 1, tomorrowPaint.textSize, 5.8f)
        val detailBlock = if (tall) textBlock(detailPaint, model.detailText, contentW, 2, detailPaint.textSize, 5.8f) else null

        var yy = y + gapAfterMeta
        var usedTomorrow = false
        if (tomorrowBlock != null) {
            val withLabel = labelBlock != null && (avail - staleNeed - tomorrowBlock.height - labelBlock.height - 1.2f) >= 0f
            val totalTom = tomorrowBlock.height + (if (withLabel) labelBlock!!.height + 1.2f else 0f)
            if (totalTom + staleNeed <= avail + 0.5f) {
                if (withLabel) {
                    val label = labelBlock!!
                    drawBlockCentered(canvas, label, cx, yy, 0.45f)
                    yy += label.height + 1.2f
                }
                drawBlockCentered(canvas, tomorrowBlock, cx, yy, 0.05f)
                yy += tomorrowBlock.height
                usedTomorrow = true
            } else {
                // Try a single-line variant before giving up the tomorrow info.
                val oneLine = textBlock(tomorrowPaint, model.tomorrowText, contentW, 1, tomorrowPaint.textSize, 5.4f)
                if (oneLine != null && oneLine.height + staleNeed <= avail + 0.5f) {
                    drawBlockCentered(canvas, oneLine, cx, yy, 0.05f)
                    yy += oneLine.height
                    usedTomorrow = true
                }
            }
        }
        if (staleText != null) {
            if (yy > y + gapAfterMeta) yy += 1.8f
            val tagLeft = cx - staleW / 2f
            canvas.drawRect(RectF(tagLeft, yy, tagLeft + staleW, yy + staleH), ArtBrush.fill(c(SchoolAlarmArtStyle.STALE_BG)))
            txt.drawVisualTop(
                canvas,
                staleText,
                tagLeft + stalePadH,
                yy + stalePadV,
                stalePaint,
                tracking = 0.35f
            )
            yy += staleH
        }
        if (detailBlock != null) {
            val gap = if (usedTomorrow || staleText != null) (if (tall) 3.5f else 1.8f) else 0f
            if (yy + gap + detailBlock.height <= contentBottom + 0.4f) {
                yy += gap
                drawBlockCentered(canvas, detailBlock, cx, yy, 0.08f)
            }
        }
    }

    // ── Shared helpers ───────────────────────────────────────────────────

    private fun heroText(model: AlarmArtModel): String = when {
        model.state == AlarmArtState.OFF -> "AUS"
        model.wakeHour != null -> model.wakeTime
        model.phase == AlarmPhase.NO_UPCOMING_LESSON -> "FREI"
        else -> model.wakeTime
    }

    private fun statusColor(phase: AlarmPhase): Int = when (phase) {
        AlarmPhase.SCHEDULED -> SchoolAlarmArtStyle.OK
        AlarmPhase.PERMISSION_MISSING, AlarmPhase.NOT_ARMED -> SchoolAlarmArtStyle.WARN
        AlarmPhase.DISABLED, AlarmPhase.NO_UPCOMING_LESSON -> SchoolAlarmArtStyle.MUTED
    }

    private fun blockOf(paint: Paint, lines: List<String>, advanceFactor: Float): Block? {
        if (lines.isEmpty()) return null
        val size = paint.textSize
        val advance = size * advanceFactor
        val height = (lines.size - 1) * advance + size * 0.80f
        return Block(paint, lines, advance, height)
    }

    private fun textBlock(
        paint: Paint,
        text: String,
        maxW: Float,
        maxLines: Int,
        maxSize: Float,
        minSize: Float
    ): Block? {
        if (text.isBlank()) return null
        val lines = txt.segmentLines(paint, text, maxW, maxLines, maxSize, minSize)
        if (lines.isEmpty()) return null
        val size = paint.textSize
        val advance = size * 1.24f
        val height = (lines.size - 1) * advance + size * 0.82f
        return Block(paint, lines, advance, height)
    }

    private fun drawBlock(canvas: Canvas, block: Block, x: Float, top: Float, align: Paint.Align, tracking: Float) {
        var y = top
        for (line in block.lines) {
            txt.drawVisualTop(canvas, line, x, y, block.paint, tracking = tracking, align = align)
            y += block.advance
        }
    }

    private fun drawBlockCentered(canvas: Canvas, block: Block, cx: Float, top: Float, tracking: Float) {
        var y = top
        for (line in block.lines) {
            txt.drawVisualTop(canvas, line, cx, y, block.paint, tracking = tracking, align = Paint.Align.CENTER)
            y += block.advance
        }
    }

    private companion object {
        const val ONE_BY_ONE_MAX_WIDTH_DP = 100f
    }
}
