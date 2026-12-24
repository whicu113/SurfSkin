package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

object WeekArtStyle {
    const val ROYAL = 0xFF1B2BD4.toInt()
    const val ROYAL_DEEP = 0xFF101A8A.toInt()
    const val CREAM = 0xFFFFF6E4.toInt()
    const val INK = 0xFF15121F.toInt()
    const val LIME = 0xFFD8FF4F.toInt()
    const val CORAL = 0xFFFF5A3C.toInt()
    const val DARK_CORAL = 0xFFB4230F.toInt()
    const val LAVENDER = 0xFFC3CBFF.toInt()
    const val MUTED_INK = 0xFF5C5870.toInt()
    const val STALE_BG = 0xFFFFF6E4.toInt()
    const val STALE_INK = 0xFF15121F.toInt()
}

/**
 * "Wochenfries": an ultramarine print with five cream day tickets, an acid-lime
 * highlight for today, coral change markers and huge range typography. Wide cards
 * use vertical tickets with complete subjects; lower heights switch to slim rows,
 * 2x2 uses a five-column count grid and 2x1 compresses to a small week strip.
 */
class WeeklyTimetableArtPainter(
    context: Context,
    private val W: Float,
    private val H: Float,
    private val tier: ArtCanvasTier
) {
    private val txt = ArtText(context)

    private data class TicketColors(
        val primary: Int,
        val secondary: Int,
        val rule: Int,
        val marker: Int,
        val outline: Boolean
    )

    fun paint(canvas: Canvas, model: WeekArtModel, photo: Bitmap? = null) {
        ArtBrush.clipRounded(canvas, W, H) {
            paintBackground(canvas, photo)
            when {
                tier == ArtCanvasTier.MICRO -> paintMicro(canvas, model)
                W >= 200f && H >= 150f -> paintColumns(canvas, model)
                W < 160f && H < 150f -> paintCompactGrid(canvas, model)
                else -> paintList(canvas, model)
            }
        }
    }

    // ── Background, header and ticket surface ────────────────────────────

    private fun paintBackground(canvas: Canvas, photo: Bitmap?) {
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H)
            ArtPhotoLayer.drawVerticalScrim(
                canvas, W, H,
                topColor = WeekArtStyle.ROYAL_DEEP,
                bottomColor = WeekArtStyle.ROYAL,
                topAlpha = 180,
                bottomAlpha = 208
            )
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, W, H,
                    intArrayOf(WeekArtStyle.ROYAL_DEEP, WeekArtStyle.ROYAL),
                    null, Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, H, bg)
        }
        // Faint halftone grid: gives the blue field a printed poster texture.
        val dots = ArtBrush.fill(ArtBrush.alpha(WeekArtStyle.CREAM, 20))
        val step = if (tier == ArtCanvasTier.LARGE) 13f else 11f
        var row = 0
        var y = step * 0.5f
        while (y < H) {
            var x = if (row % 2 == 0) step * 0.5f else step
            while (x < W) {
                canvas.drawCircle(x, y, 0.62f, dots)
                x += step
            }
            y += step * 0.85f
            row++
        }
        val arc = ArtBrush.stroke(ArtBrush.alpha(WeekArtStyle.CREAM, 26), 1.1f)
        val arcR = min(W, H) * 0.42f
        canvas.drawCircle(W * 0.98f, H * 0.02f, arcR, arc)
        canvas.drawCircle(W * 0.98f, H * 0.02f, arcR * 0.72f, ArtBrush.stroke(ArtBrush.alpha(WeekArtStyle.LIME, 34), 1.0f))
        ArtBrush.grain(canvas, W, H, 0x77EE21L, light = true, count = if (tier == ArtCanvasTier.LARGE) 220 else 140)
    }

    private fun drawSpark(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Path()
        val inner = r * 0.26f
        p.moveTo(cx, cy - r)
        p.lineTo(cx + inner, cy - inner)
        p.lineTo(cx + r, cy)
        p.lineTo(cx + inner, cy + inner)
        p.lineTo(cx, cy + r)
        p.lineTo(cx - inner, cy + inner)
        p.lineTo(cx - r, cy)
        p.lineTo(cx - inner, cy - inner)
        p.close()
        canvas.drawPath(p, ArtBrush.fill(color))
    }

    private fun drawHeader(
        canvas: Canvas,
        model: WeekArtModel,
        m: Float,
        top: Float,
        kickerSize: Float,
        rangeSize: Float,
        staleSize: Float,
        stalePadH: Float,
        stalePadV: Float
    ): Float {
        val right = W - m
        val shortStale = W < 200f
        val staleText = model.staleLabel?.let { if (shortStale) "CACHE ALT" else it.uppercase() }
        val stalePaint = txt.paint(staleSize, txt.interBold, WeekArtStyle.STALE_INK)
        val staleDot = (staleSize * 0.36f).coerceAtLeast(1.9f)
        var tagW = 0f
        var tagH = 0f
        if (staleText != null) {
            txt.fitSize(stalePaint, staleText, W * 0.55f, staleSize, 4.9f, tracking = 0.25f)
            tagW = stalePadH * 2f + staleDot + 2.2f + txt.width(stalePaint, staleText, 0.25f)
            tagH = txt.boxHeight(stalePaint) + stalePadV * 2f
            val tagLeft = right - tagW
            val tagTop = top - 1.0f
            canvas.drawRoundRect(RectF(tagLeft, tagTop, right, tagTop + tagH), 1.6f, 1.6f, ArtBrush.fill(WeekArtStyle.STALE_BG))
            canvas.drawCircle(tagLeft + stalePadH + staleDot / 2f, tagTop + tagH / 2f, staleDot / 2f, ArtBrush.fill(WeekArtStyle.CORAL))
            txt.draw(
                canvas,
                staleText,
                tagLeft + stalePadH + staleDot + 2.2f,
                tagTop + stalePadV,
                stalePaint,
                tracking = 0.25f
            )
        } else {
            drawSpark(canvas, right - kickerSize * 0.6f, top + kickerSize * 0.7f, kickerSize * 0.72f, WeekArtStyle.LIME)
        }

        val kicker = (model.title + model.abSuffix).uppercase()
        val kickerPaint = txt.paint(kickerSize, txt.interBold, WeekArtStyle.LAVENDER)
        val kickerMax = (right - (if (staleText != null) tagW + 4f else kickerSize * 2.2f) - m).coerceAtLeast(18f)
        txt.fitSize(kickerPaint, kicker, kickerMax, kickerSize, 5.2f, tracking = 0.8f)
        txt.draw(canvas, kicker, m, top, kickerPaint, tracking = 0.8f)
        // draw() anchors the full font box, so reserve the box height before the range line.
        val kickerH = txt.boxHeight(kickerPaint)

        val rangeTop = top + max(kickerH, if (staleText != null) tagH - 1f else 0f) + 1.0f
        val rangePaint = txt.paint(rangeSize, txt.sgBold, WeekArtStyle.CREAM)
        txt.fitSize(rangePaint, model.rangeLabel, right - m, rangeSize, 7.2f, tracking = -0.1f)
        txt.drawVisualTop(canvas, model.rangeLabel, m - 0.4f, rangeTop, rangePaint, tracking = -0.1f)
        return rangeTop + rangePaint.textSize * 0.80f
    }

    private fun drawTicket(canvas: Canvas, rect: RectF, day: WeekArtDay): TicketColors {
        val radius = 2.4f
        val colors: TicketColors
        if (day.isToday) {
            canvas.drawRoundRect(rect, radius, radius, ArtBrush.fill(WeekArtStyle.LIME))
            colors = TicketColors(
                primary = WeekArtStyle.INK,
                secondary = WeekArtStyle.MUTED_INK,
                rule = ArtBrush.alpha(WeekArtStyle.INK, 85),
                marker = WeekArtStyle.DARK_CORAL,
                outline = false
            )
        } else if (day.isFree || day.isHoliday) {
            canvas.drawRoundRect(rect, radius, radius, ArtBrush.fill(ArtBrush.alpha(WeekArtStyle.ROYAL_DEEP, 160)))
            val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            val hatch = ArtBrush.stroke(ArtBrush.alpha(WeekArtStyle.CREAM, 46), 0.8f)
            var x = rect.left - rect.height()
            while (x < rect.right) {
                canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, hatch)
                x += 5.6f
            }
            canvas.restore()
            canvas.drawRoundRect(rect, radius, radius, ArtBrush.stroke(ArtBrush.alpha(WeekArtStyle.CREAM, 155), 1.0f))
            colors = TicketColors(
                primary = WeekArtStyle.CREAM,
                secondary = ArtBrush.alpha(WeekArtStyle.CREAM, 198),
                rule = ArtBrush.alpha(WeekArtStyle.CREAM, 88),
                marker = WeekArtStyle.CORAL,
                outline = true
            )
        } else {
            canvas.drawRoundRect(rect, radius, radius, ArtBrush.fill(WeekArtStyle.CREAM))
            colors = TicketColors(
                primary = WeekArtStyle.INK,
                secondary = WeekArtStyle.MUTED_INK,
                rule = ArtBrush.alpha(WeekArtStyle.INK, 75),
                marker = WeekArtStyle.CORAL,
                outline = false
            )
        }

        val clip = Path().apply { addRoundRect(rect, radius, radius, Path.Direction.CW) }
        canvas.save()
        canvas.clipPath(clip)
        if (day.hasCancellation) {
            canvas.drawRect(rect.left, rect.top, rect.right, rect.top + 2.7f, ArtBrush.fill(colors.marker))
        }
        if (day.hasChange) {
            val leg = 6.4f
            val corner = Path().apply {
                moveTo(rect.right, rect.top)
                lineTo(rect.right, rect.top + leg)
                lineTo(rect.right - leg, rect.top)
                close()
            }
            canvas.drawPath(corner, ArtBrush.fill(colors.marker))
        }
        canvas.restore()
        return colors
    }

    // ── Columns: "Wochenfries" for wide, tall cards (4x3, 4x4 ...) ───────

    private fun paintColumns(canvas: Canvas, model: WeekArtModel) {
        val m = (W * 0.042f).coerceIn(9f, 13f)
        val top = (H * 0.055f).coerceIn(7f, 11f)
        val rangeSize = (H * 0.125f).coerceIn(16f, 26f)
        val kickerSize = (rangeSize * 0.38f).coerceIn(6.8f, 8.8f)
        val staleSize = (kickerSize * 0.86f).coerceIn(6.0f, 7.4f)
        val headerBottom = drawHeader(
            canvas, model, m, top, kickerSize, rangeSize, staleSize,
            stalePadH = 4.2f, stalePadV = 1.7f
        )
        val contentTop = headerBottom + 4.4f
        val bottom = (H * 0.062f).coerceIn(7f, 11f)
        val gap = if (W >= 240f) 4.6f else 3.4f
        val colW = ((W - 2f * m - 4f * gap) / 5f).coerceAtLeast(10f)
        val colH = (H - bottom - contentTop).coerceAtLeast(20f)

        for ((index, day) in model.days.withIndex()) {
            val left = m + index * (colW + gap)
            val rect = RectF(left, contentTop, left + colW, contentTop + colH)
            val colors = drawTicket(canvas, rect, day)
            val pad = (colW * 0.12f).coerceIn(3.4f, 5.4f)
            val innerLeft = rect.left + pad
            val innerRight = rect.right - pad
            val innerW = (innerRight - innerLeft).coerceAtLeast(8f)
            val inset = pad + when {
                day.hasCancellation && day.hasChange -> 3.6f
                day.hasCancellation -> 2.2f
                day.hasChange -> 3.4f
                else -> 0f
            }

            // Day + date header.
            var daySize = (colW * 0.29f).coerceIn(9.0f, 13.5f)
            val dateSize = (colW * 0.22f).coerceIn(7.0f, 10.0f)
            val dayPaint = txt.paint(daySize, txt.sgBold, colors.primary)
            val datePaint = txt.paint(dateSize, txt.interBold, colors.secondary)
            val dayW = txt.width(dayPaint, day.dayShort, 0.15f)
            val dateW = txt.width(datePaint, "00", 0.1f)
            if (dayW + dateW + 2.2f > innerW) {
                val factor = (innerW - 2.2f) / (dayW + dateW)
                daySize = (daySize * factor).coerceAtLeast(7.0f)
                dayPaint.textSize = daySize
                datePaint.textSize = (dateSize * factor).coerceAtLeast(5.8f)
            }
            val rowTop = rect.top + inset
            val dayH = dayPaint.textSize * 0.80f
            val dateH = datePaint.textSize * 0.80f
            txt.drawVisualTop(canvas, day.dayShort, innerLeft, rowTop, dayPaint, tracking = 0.15f)
            txt.drawVisualTop(canvas, day.dayNumber, innerRight, rowTop + max(0f, dayH - dateH), datePaint, tracking = 0.1f, align = Paint.Align.RIGHT)
            var y = rowTop + max(dayH, dateH) + 2.8f
            canvas.drawRect(RectF(innerLeft, y, innerRight, y + 0.85f), ArtBrush.fill(colors.rule))
            y += 3.0f

            // Start time.
            val startTimeTop = y
            if (day.timeText.isNotBlank() && day.timeText != "—") {
                val timePaint = txt.paint((colW * 0.275f).coerceIn(8.8f, 13.2f), txt.sgBold, colors.primary)
                txt.fitSize(timePaint, day.timeText, innerW, timePaint.textSize, 7.0f, tracking = 0.1f)
                txt.drawVisualTop(canvas, day.timeText, innerLeft, y, timePaint, tracking = 0.1f)
                y += timePaint.textSize * 0.80f + 2.6f
            }

            // Subline anchored to the bottom of the ticket.
            val subSize = (colW * 0.18f).coerceIn(6.2f, 7.8f)
            val flaggedSub = day.hasCancellation || day.hasChange
            val subPaint = txt.paint(subSize, if (flaggedSub) txt.interBold else txt.inter, if (flaggedSub) colors.marker else colors.secondary)
            val subLines = if (day.subline.isNotBlank()) {
                txt.segmentLines(subPaint, day.subline, innerW, 3, subSize, 5.4f, tracking = 0.04f)
            } else emptyList()
            val subAdvance = subPaint.textSize * 1.16f
            val subH = if (subLines.isEmpty()) 0f else (subLines.size - 1) * subAdvance + subPaint.textSize * 0.80f
            val subTop = rect.bottom - pad - subH

            val subjectTop = y
            val subjectBottom = if (subLines.isNotEmpty()) subTop - 2.4f else rect.bottom - pad
            val subjectAvail = (subjectBottom - subjectTop).coerceAtLeast(0f)
            if (day.lessons.isNotEmpty()) {
                // Fill the free ticket area with one colour block per lesson of the day;
                // cancelled lessons are light coral and struck through.
                if (subjectAvail >= 8.0f && innerW >= 7f) {
                    val gapB = 2.0f
                    val lessons = day.lessons
                    val n = lessons.size
                    val naturalH = (subjectAvail - gapB * (n - 1)) / n
                    val minH = 10.5f
                    val showCount = if (naturalH >= minH) n else {
                        ((subjectAvail + gapB) / (minH + gapB)).toInt().coerceIn(1, n)
                    }
                    val blockH = ((subjectAvail - gapB * (showCount - 1)) / showCount).coerceAtLeast(7.0f)
                    var by = subjectTop
                    for (i in 0 until showCount) {
                        drawLessonBlock(
                            canvas,
                            RectF(innerLeft, by, innerRight, by + blockH),
                            lessons[i]
                        )
                        by += blockH + gapB
                    }
                    if (showCount < n) {
                        // Keep the overflow counter on the start-time row so it never collides with the subline.
                        val moreText = "+${n - showCount}"
                        val moreSize = (colW * 0.22f).coerceIn(6.4f, 8.4f)
                        val morePaint = txt.paint(moreSize, txt.interBold, colors.marker)
                        txt.fitSize(morePaint, moreText, innerW * 0.4f, moreSize, 5.6f, tracking = 0.1f)
                        txt.drawVisualTop(canvas, moreText, innerRight, startTimeTop + 0.4f, morePaint, tracking = 0.1f, align = Paint.Align.RIGHT)
                    }
                }
            } else if (subjectAvail >= 7.0f && innerW >= 7f) {
                val subjectPaint = txt.paint((colW * 0.275f).coerceIn(9.6f, 13.2f), txt.sgBold, colors.primary)
                val lines = fitTicketSubject(subjectPaint, day.subject, innerW, subjectAvail, 3)
                val size = subjectPaint.textSize
                val advance = size * 1.04f
                var sy = subjectTop
                for (line in lines) {
                    txt.drawVisualTop(canvas, line, innerLeft - 0.2f, sy, subjectPaint, tracking = -0.05f)
                    sy += advance
                }
            }
            if (subLines.isNotEmpty()) {
                var sy = subTop
                for (line in subLines) {
                    txt.drawVisualTop(canvas, line, innerLeft, sy, subPaint, tracking = 0.04f)
                    sy += subAdvance
                }
            }
        }
    }

    /** One subject block inside a day ticket; cancelled lessons are struck through. */
    private fun drawLessonBlock(canvas: Canvas, rect: RectF, lesson: WeekArtLesson) {
        if (rect.height() < 4f || rect.width() < 4f) return
        val cancelled = lesson.isCancelled
        val fillColor = if (cancelled) ArtModelFactory.CANCELLED_SOFT else lesson.color
        val lightFill = ArtColors.luminance(fillColor) > 0.56f
        val ink = when {
            cancelled -> ArtModelFactory.CANCELLED_INK
            lightFill -> WeekArtStyle.INK
            else -> WeekArtStyle.CREAM
        }
        canvas.drawRoundRect(rect, 2.0f, 2.0f, ArtBrush.fill(fillColor))
        if (cancelled) {
            canvas.drawRoundRect(rect, 2.0f, 2.0f, ArtBrush.stroke(ArtBrush.alpha(ArtModelFactory.CANCELLED_INK, 120), 0.8f))
        } else if (lesson.hasChange) {
            val mr = min(2.2f, rect.height() * 0.16f).coerceAtLeast(1.2f)
            canvas.drawCircle(rect.right - mr - 2.0f, rect.top + mr + 1.8f, mr, ArtBrush.fill(if (lightFill) WeekArtStyle.DARK_CORAL else WeekArtStyle.LIME))
        }
        val padH = 3.0f
        val padV = (rect.height() * 0.12f).coerceIn(1.0f, 2.4f)
        val textW = (rect.width() - 2f * padH).coerceAtLeast(6f)
        val textH = (rect.height() - 2f * padV).coerceAtLeast(5f)
        val textMax = (rect.height() * 0.44f).coerceIn(6.6f, 10.2f)
        val paint = txt.paint(textMax, txt.sgBold, ink)
        txt.fitSize(paint, lesson.subject, textW, textMax, 6.4f, tracking = -0.02f)
        var lines: List<String>
        if (txt.width(paint, lesson.subject, -0.02f) <= textW + 0.5f) {
            lines = listOf(lesson.subject)
        } else {
            val twoMax = min(textMax, (textH / 1.72f).coerceAtLeast(6.6f))
            paint.textSize = twoMax
            val wrapped = txt.fitParagraphBlock(paint, lesson.subject, textW, textH, 2, twoMax, 5.8f, tracking = -0.02f)
            if (wrapped.isNotEmpty() && wrapped.size <= 2 && txt.width(paint, wrapped.last(), -0.02f) <= textW + 2.5f) {
                lines = wrapped
            } else {
                txt.fitSize(paint, lesson.subject, textW, twoMax, 5.6f, tracking = -0.02f)
                lines = listOf(lesson.subject)
            }
        }
        val size = paint.textSize
        val advance = size * 0.96f
        val blockH = if (lines.isEmpty()) 0f else (lines.size - 1) * advance + size * 0.80f
        var ty = rect.top + ((rect.height() - blockH) / 2f).coerceAtLeast(0f)
        for (line in lines) {
            txt.drawVisualTop(canvas, line, rect.left + padH, ty, paint, tracking = -0.02f)
            if (cancelled) {
                val lineW = txt.width(paint, line, -0.02f)
                val strike = ArtBrush.stroke(ink, max(0.9f, size * 0.11f)).apply { strokeCap = Paint.Cap.ROUND }
                val midY = ty + size * 0.42f
                canvas.drawLine(rect.left + padH - 0.6f, midY, rect.left + padH + lineW + 0.6f, midY, strike)
            }
            ty += advance
        }
    }

    // ── Bars: compact five-row list (3x2, 4x2, 2x3, 3x3 ...) ─────────────

    private fun paintList(canvas: Canvas, model: WeekArtModel) {
        val tall = H >= 160f
        val m = when {
            W >= 200f -> 11f
            W < 150f -> 8f
            else -> 9f
        }
        val top = if (tall) 8.5f else 7f
        val rangeSize = (H * 0.11f).coerceIn(14f, 21f)
        val kickerSize = (rangeSize * 0.40f).coerceIn(6.6f, 8.2f)
        val staleSize = (kickerSize * 0.88f).coerceIn(5.8f, 7.0f)
        val headerBottom = drawHeader(
            canvas, model, m, top, kickerSize, rangeSize, staleSize,
            stalePadH = 3.6f, stalePadV = 1.4f
        )
        val contentTop = headerBottom + (if (tall) 4.0f else 2.8f)
        val bottom = if (tall) 9f else 7f
        val gap = if (tall) 2.4f else 1.5f
        val areaH = (H - bottom - contentTop).coerceAtLeast(20f)
        val rowH = (areaH - 4f * gap) / 5f

        for ((index, day) in model.days.withIndex()) {
            val topY = contentTop + index * (rowH + gap)
            val rect = RectF(m, topY, W - m, topY + rowH)
            val colors = drawTicket(canvas, rect, day)
            if (W < 160f && rowH >= 24f) {
                drawStackedRow(canvas, rect, day, colors)
            } else {
                drawColumnRow(canvas, rect, day, colors, tall)
            }
        }
    }

    private fun drawStackedRow(canvas: Canvas, rect: RectF, day: WeekArtDay, colors: TicketColors) {
        val padH = 5f
        val padV = (rect.height() * 0.08f).coerceIn(2.0f, 3.0f)
        val topExtra = when {
            day.hasCancellation && day.hasChange -> 3.4f
            day.hasCancellation -> 2.2f
            day.hasChange -> 3.2f
            else -> 0f
        }
        val innerLeft = rect.left + padH
        val innerRight = rect.right - padH
        val innerW = (innerRight - innerLeft).coerceAtLeast(10f)
        val innerTop = rect.top + padV + topExtra
        val innerBottom = rect.bottom - padV

        val daySize = (rect.height() * 0.29f).coerceIn(8.8f, 12f)
        val dayPaint = txt.paint(daySize, txt.sgBold, colors.primary)
        val dayText = "${day.dayShort} ${day.dayNumber}"
        txt.drawVisualTop(canvas, dayText, innerLeft, innerTop, dayPaint, tracking = 0.15f)
        val topLineH = dayPaint.textSize * 0.80f

        val timeSize = (rect.height() * 0.26f).coerceIn(7.4f, 10.5f)
        val timePaint = txt.paint(timeSize, txt.interBold, colors.secondary)
        if (day.timeText.isNotBlank()) {
            txt.fitSize(timePaint, day.timeText, innerW * 0.38f, timeSize, 6.0f, tracking = 0.15f)
            txt.drawVisualTop(canvas, day.timeText, innerRight, innerTop, timePaint, tracking = 0.15f, align = Paint.Align.RIGHT)
        }

        var y = innerTop + max(topLineH, timePaint.textSize * 0.80f) + 1.4f
        val remaining = (innerBottom - y).coerceAtLeast(0f)

        val subSize = (rect.height() * 0.22f).coerceIn(6.2f, 8.0f)
        val flagged = day.hasCancellation || day.hasChange
        val subPaint = txt.paint(subSize, if (flagged) txt.interBold else txt.inter, if (flagged) colors.marker else colors.secondary)
        val subLines = if (day.subline.isNotBlank()) {
            txt.paragraphLines(subPaint, day.subline, innerW, 1, subSize, 5.4f, tracking = 0.04f)
        } else emptyList()
        val subH = if (subLines.isEmpty()) 0f else subPaint.textSize * 0.80f

        val subjectMax = (rect.height() * 0.34f).coerceIn(10f, 13.5f)
        var withSub = subLines.isNotEmpty() && remaining - subH - 1.6f >= 7.5f
        val subjectPaint = txt.paint(subjectMax, txt.sgBold, colors.primary)
        var subjectLines: List<String>
        if (withSub) {
            subjectLines = txt.fitParagraphBlock(
                subjectPaint, day.subject, innerW, remaining - subH - 1.6f, 2, subjectMax, 6.4f, tracking = -0.05f
            )
            if (subjectPaint.textSize < 7.2f) withSub = false
        } else {
            subjectLines = emptyList()
        }
        if (!withSub) {
            subjectPaint.textSize = subjectMax
            subjectLines = txt.fitParagraphBlock(
                subjectPaint, day.subject, innerW, remaining, 2, subjectMax, 6.4f, tracking = -0.05f
            )
        }
        val subjectSize = subjectPaint.textSize
        val advance = subjectSize * 1.03f
        for (line in subjectLines) {
            txt.drawVisualTop(canvas, line, innerLeft, y, subjectPaint, tracking = -0.05f)
            y += advance
        }
        if (withSub && subLines.isNotEmpty()) {
            val sy = innerBottom - subH
            txt.drawVisualTop(canvas, subLines[0], innerLeft, sy, subPaint, tracking = 0.04f)
        }
    }

    private fun drawColumnRow(canvas: Canvas, rect: RectF, day: WeekArtDay, colors: TicketColors, tall: Boolean) {
        val slim = rect.height() < 24f
        val padH = if (slim) 4f else 6f
        val padV = (rect.height() * 0.10f).coerceIn(1.4f, 3.2f)
        val topExtra = when {
            day.hasCancellation && day.hasChange -> 2.8f
            day.hasCancellation -> 2.0f
            day.hasChange && slim -> 2.2f
            day.hasChange -> 1.4f
            else -> 0f
        }
        val innerLeft = rect.left + padH
        val innerRight = rect.right - padH
        val innerTop = rect.top + padV + topExtra
        val innerBottom = rect.bottom - padV
        val innerH = (innerBottom - innerTop).coerceAtLeast(6f)
        val gap = (rect.height() * 0.16f).coerceIn(2.0f, 4.6f)
        val flagSpace = if (day.hasChange || day.hasCancellation) (rect.width() * 0.04f).coerceIn(2.5f, 5.0f) else 0f
        val usableRight = innerRight - flagSpace

        // Day + date block.
        var daySize = (rect.height() * 0.34f).coerceIn(7.2f, 12.5f)
        var dateSize = (rect.height() * 0.27f).coerceIn(5.8f, 9.2f)
        val dayPaint = txt.paint(daySize, txt.sgBold, colors.primary)
        val datePaint = txt.paint(dateSize, txt.interBold, colors.secondary)
        // Slim rows always use one day line; taller rows stack only with real spare height,
        // so flagged and unflagged days look consistent next to each other.
        val stackedDay = !slim && rect.height() >= daySize * 0.80f + dateSize * 0.80f + 4.5f
        var dayW: Float
        if (stackedDay) {
            dayW = max(txt.width(dayPaint, day.dayShort, 0.15f), txt.width(datePaint, "00", 0.1f))
            val dayH = dayPaint.textSize * 0.80f
            val dateH = datePaint.textSize * 0.80f
            val totalH = dayH + 0.5f + dateH
            var dy = innerTop + (innerH - totalH) / 2f
            txt.drawVisualTop(canvas, day.dayShort, innerLeft, dy, dayPaint, tracking = 0.15f)
            txt.drawVisualTop(canvas, day.dayNumber, innerLeft, dy + dayH + 0.5f, datePaint, tracking = 0.1f)
        } else {
            val singleSize = (rect.height() * 0.45f).coerceIn(6.0f, 9.0f)
            val singlePaint = txt.paint(singleSize, txt.sgBold, colors.primary)
            val single = "${day.dayShort} ${day.dayNumber}"
            txt.fitSize(singlePaint, single, 24f, singleSize, 5.2f, tracking = 0.1f)
            dayW = txt.width(singlePaint, single, 0.1f)
            txt.drawVisualTop(canvas, single, innerLeft, innerTop + (innerH - singlePaint.textSize * 0.80f) / 2f, singlePaint, tracking = 0.1f)
        }

        // Accent bar.
        val barW = if (slim) 2.4f else 3.2f
        val barLeft = innerLeft + dayW + gap
        val barTop = innerTop + if (slim) 0f else 1.0f
        val barBottom = innerBottom - if (slim) 0f else 1.0f
        if (barBottom - barTop >= 3f) {
            canvas.drawRoundRect(RectF(barLeft, barTop, barLeft + barW, barBottom), barW / 2f, barW / 2f, ArtBrush.fill(day.accent))
        }

        // Time column.
        val timeX = barLeft + barW + gap
        val timeSize = (rect.height() * 0.34f).coerceIn(6.6f, 11.5f)
        val timePaint = txt.paint(timeSize, txt.interBold, colors.secondary)
        txt.fitSize(timePaint, "00:00", 44f, timeSize, 5.6f, tracking = 0.1f)
        val timeW = txt.width(timePaint, "00:00", 0.1f) + 0.5f
        val timeText = day.timeText.ifBlank { "—" }
        txt.fitSize(timePaint, timeText, timeW, timePaint.textSize, 5.4f, tracking = 0.1f)
        txt.drawVisualTop(
            canvas,
            timeText,
            timeX,
            innerTop + (innerH - timePaint.textSize * 0.80f) / 2f,
            timePaint,
            tracking = 0.1f
        )

        // Subject + optional subline column.
        val contentX = timeX + timeW + gap
        val contentW = (usableRight - contentX).coerceAtLeast(12f)
        if (slim) {
            val maxSize = (rect.height() * 0.47f).coerceIn(8.0f, 11.4f)
            val subjectPaint = txt.paint(maxSize, txt.sgBold, colors.primary)
            val lines = txt.fitParagraphBlock(
                subjectPaint, day.subject, contentW, innerH, 1, maxSize, 5.8f, tracking = -0.05f
            )
            if (lines.isNotEmpty()) {
                val size = subjectPaint.textSize
                txt.drawVisualTop(
                    canvas,
                    lines[0],
                    contentX,
                    innerTop + (innerH - size * 0.80f) / 2f,
                    subjectPaint,
                    tracking = -0.05f
                )
            }
            return
        }

        val flagged = day.hasCancellation || day.hasChange
        val subSize = (rect.height() * 0.24f).coerceIn(6.2f, 8.4f)
        val subPaint = txt.paint(subSize, if (flagged) txt.interBold else txt.inter, if (flagged) colors.marker else colors.secondary)
        val subLines = if (day.subline.isNotBlank()) {
            txt.segmentLines(subPaint, day.subline, contentW, 2, subSize, 5.4f, tracking = 0.04f)
        } else emptyList()
        val subAdvance = subPaint.textSize * 1.16f
        val subH = if (subLines.isEmpty()) 0f else (subLines.size - 1) * subAdvance + subPaint.textSize * 0.80f
        val subGap = 1.8f

        val subjectMax = (rect.height() * 0.38f).coerceIn(10f, 14.5f)
        val subjectPaint = txt.paint(subjectMax, txt.sgBold, colors.primary)
        var useSub = subLines.isNotEmpty() && innerH - subH - subGap >= 7.5f
        var subjectLines: List<String>
        if (useSub) {
            subjectLines = txt.fitParagraphBlock(
                subjectPaint, day.subject, contentW, innerH - subH - subGap, 2, subjectMax, 6.4f, tracking = -0.05f
            )
            if (subjectPaint.textSize < 7.0f) useSub = false
        } else {
            subjectLines = emptyList()
        }
        if (!useSub) {
            subjectPaint.textSize = subjectMax
            subjectLines = txt.fitParagraphBlock(
                subjectPaint, day.subject, contentW, innerH, 2, subjectMax, 6.4f, tracking = -0.05f
            )
        }
        val size = subjectPaint.textSize
        val advance = size * 1.03f
        val totalSubjectH = if (subjectLines.isEmpty()) 0f else (subjectLines.size - 1) * advance + size * 0.80f
        var y = innerTop + ((innerH - totalSubjectH) / 2f).coerceAtLeast(0f)
        for (line in subjectLines) {
            txt.drawVisualTop(canvas, line, contentX, y, subjectPaint, tracking = -0.05f)
            y += advance
        }
        if (useSub && subLines.isNotEmpty()) {
            var sy = innerBottom - subH
            for (line in subLines) {
                txt.drawVisualTop(canvas, line, contentX, sy, subPaint, tracking = 0.04f)
                sy += subAdvance
            }
        }
    }

    /**
     * Fits a subject into a narrow day ticket. Short and medium names stay on one line by
     * shrinking a little; only names that truly need it are wrapped and hyphenated, and
     * then at the largest size that fits the ticket height.
     */
    private fun fitTicketSubject(
        paint: Paint,
        subject: String,
        maxW: Float,
        maxH: Float,
        maxLines: Int
    ): List<String> {
        if (maxW < 6f || maxH < 6f) return emptyList()
        val maxSize = paint.textSize
        val singleFloor = max(7.4f, maxSize * 0.58f)
        txt.fitSize(paint, subject, maxW, maxSize, singleFloor, tracking = -0.05f)
        val singleFits = paint.textSize >= singleFloor - 0.01f &&
            txt.width(paint, subject, -0.05f) <= maxW + 0.5f &&
            paint.textSize * 0.82f <= maxH + 0.2f
        if (singleFits) return listOf(subject)

        paint.textSize = maxSize
        val two = txt.fitParagraphBlock(paint, subject, maxW, maxH, 2, maxSize, 7.0f, tracking = -0.05f)
        if (two.isNotEmpty() && two.size <= 2 && txt.width(paint, two.last(), -0.05f) <= maxW + 0.5f) {
            return two
        }
        paint.textSize = maxSize
        return txt.fitParagraphBlock(paint, subject, maxW, maxH, maxLines, maxSize, 6.2f, tracking = -0.05f)
    }

    // ── Compact 2x2: five-column day/count grid ──────────────────────────

    private fun paintCompactGrid(canvas: Canvas, model: WeekArtModel) {
        val m = 8f
        val top = 6.0f
        val kickerSize = 6.8f
        val rangeSize = 15.5f
        val staleSize = 5.8f
        val headerBottom = drawHeader(
            canvas, model, m, top, kickerSize, rangeSize, staleSize,
            stalePadH = 3.4f, stalePadV = 1.3f
        )
        val contentTop = headerBottom + 3.8f
        val bottom = 7f
        val gap = 2.7f
        val colW = ((W - 2f * m - 4f * gap) / 5f).coerceAtLeast(10f)
        val colH = (H - bottom - contentTop).coerceAtLeast(20f)

        for ((index, day) in model.days.withIndex()) {
            val left = m + index * (colW + gap)
            val rect = RectF(left, contentTop, left + colW, contentTop + colH)
            val colors = drawTicket(canvas, rect, day)
            val pad = 2.4f
            val cx = rect.centerX()
            val innerW = (colW - 2f * pad).coerceAtLeast(7f)
            val topExtra = when {
                day.hasCancellation && day.hasChange -> 3.2f
                day.hasCancellation -> 2.4f
                day.hasChange -> 3.0f
                else -> 0f
            }

            val dayPaint = txt.paint((colW * 0.50f).coerceIn(7.8f, 12f), txt.sgBold, colors.primary)
            txt.fitSize(dayPaint, day.dayShort, innerW, dayPaint.textSize, 6.0f, tracking = 0.1f)
            val datePaint = txt.paint((colW * 0.35f).coerceIn(5.8f, 8.4f), txt.interBold, colors.secondary)
            val free = day.isFree || day.isHoliday
            val mainText = if (free) "–" else (day.lessonCount?.toString() ?: "–")
            val mainPaint = txt.paint((colW * 0.64f).coerceIn(9.5f, 16f), txt.sgBold, colors.primary)
            txt.fitSize(mainPaint, mainText, innerW, mainPaint.textSize, 7.2f)
            val labelText = when {
                day.isHoliday -> "FERIEN"
                day.isFree -> "FREI"
                else -> "STD."
            }
            val labelPaint = txt.paint((colW * 0.30f).coerceIn(4.9f, 6.5f), txt.interBold, colors.secondary)
            txt.fitSize(labelPaint, labelText, innerW, labelPaint.textSize, 4.2f, tracking = 0.1f)

            val dayH = dayPaint.textSize * 0.80f
            val dateH = datePaint.textSize * 0.80f
            val mainH = mainPaint.textSize * 0.80f
            val labelH = labelPaint.textSize * 0.80f
            val gapDay = 1.0f
            val gapRule = 2.1f
            val gapMain = 2.0f
            val gapLabel = 0.7f
            val ruleH = 0.8f
            val totalH = dayH + gapDay + dateH + gapRule + ruleH + gapRule + mainH + gapLabel + labelH
            val availH = (colH - pad * 1.6f - topExtra).coerceAtLeast(totalH)
            var y = rect.top + pad * 1.6f + topExtra + (availH - totalH) / 2f

            txt.drawVisualTop(canvas, day.dayShort, cx, y, dayPaint, tracking = 0.1f, align = Paint.Align.CENTER)
            y += dayH + gapDay
            txt.drawVisualTop(canvas, day.dayNumber, cx, y, datePaint, tracking = 0.05f, align = Paint.Align.CENTER)
            y += dateH + gapRule
            canvas.drawRect(RectF(cx - innerW * 0.34f, y, cx + innerW * 0.34f, y + ruleH), ArtBrush.fill(colors.rule))
            y += ruleH + gapRule
            txt.drawVisualTop(canvas, mainText, cx, y, mainPaint, tracking = 0f, align = Paint.Align.CENTER)
            y += mainH + gapLabel
            txt.drawVisualTop(canvas, labelText, cx, y, labelPaint, tracking = 0.1f, align = Paint.Align.CENTER)
        }
    }

    // ── Micro: 2x1 strip, only today's day ──────────────────────────────

    private fun paintMicro(canvas: Canvas, model: WeekArtModel) {
        val m = 8f
        val top = 6f
        val bottom = 6f
        val left = m
        val right = W - m
        val contentW = (right - left).coerceAtLeast(20f)
        val content = WeekArtModelFactory.microContent(model)
        val today = model.days.firstOrNull { it.isToday }
        val ticket = today != null && !today.isHoliday && !today.isFree
        val staleText = model.staleLabel?.let { "CACHE ALT" }
        val stalePaint = txt.paint(5.8f, txt.interBold, WeekArtStyle.STALE_INK)
        val stalePadH = 3.0f
        val stalePadV = 1.2f
        var staleW = 0f
        var staleH = 0f
        if (staleText != null) {
            staleW = txt.width(stalePaint, staleText, 0.25f) + stalePadH * 2f
            staleH = txt.boxHeight(stalePaint) + stalePadV * 2f
        }

        val kickerColor: Int
        val heroColor: Int
        val labelColor: Int
        if (ticket) {
            canvas.drawRect(RectF(0f, 0f, W, H), ArtBrush.fill(WeekArtStyle.LIME))
            kickerColor = ArtBrush.alpha(WeekArtStyle.INK, 200)
            heroColor = WeekArtStyle.INK
            labelColor = if ((today?.hasCancellation == true || today?.hasChange == true)) WeekArtStyle.DARK_CORAL else WeekArtStyle.MUTED_INK
        } else {
            canvas.drawRect(RectF(0f, 0f, W, H), ArtBrush.fill(WeekArtStyle.ROYAL_DEEP))
            if (today != null) {
                val hatch = ArtBrush.stroke(ArtBrush.alpha(WeekArtStyle.CREAM, 46), 0.8f)
                var x = -H
                while (x < W) {
                    canvas.drawLine(x, H, x + H, 0f, hatch)
                    x += 5.6f
                }
            }
            kickerColor = WeekArtStyle.LAVENDER
            heroColor = WeekArtStyle.CREAM
            labelColor = ArtBrush.alpha(WeekArtStyle.CREAM, 200)
        }

        // Kicker row: day/date (or week title) on the left, stale pill on the right.
        val kickerPaint = txt.paint(7.0f, txt.interBold, kickerColor)
        val kickerMax = (contentW - if (staleText != null) staleW + 4f else 0f).coerceAtLeast(18f)
        txt.fitSize(kickerPaint, content.kicker, kickerMax, 7.0f, 5.4f, tracking = 0.55f)
        val sq = 4.2f
        val kickerTextX = if (ticket) left + sq + 3.0f else left
        val kickerH = max(kickerPaint.textSize * 0.80f, if (staleText != null) staleH else 0f)

        // One large statement: today's time range (or FERIEN / FREI / range label).
        val label = content.label?.takeIf { it.isNotBlank() }
        val labelPaint = txt.paint(7.2f, txt.interBold, labelColor)
        val labelFits = if (label != null) {
            txt.fitSize(labelPaint, label, contentW, 7.2f, 6.1f, tracking = 0.08f)
            txt.width(labelPaint, label, 0.08f) <= contentW + 0.5f && labelPaint.textSize >= 6.1f
        } else false
        val labelH = if (labelFits) labelPaint.textSize * 0.82f else 0f
        val gapKicker = 2.0f
        val gapLabel = if (labelFits) 2.2f else 0f
        val availH = (H - top - bottom).coerceAtLeast(14f)
        val heroBudget = (availH - kickerH - gapKicker - (if (labelFits) labelH + gapLabel else 0f)).coerceAtLeast(9f)
        val heroMax = min(24f, (heroBudget / 0.80f).coerceAtLeast(11f))
        val heroPaint = txt.paint(heroMax, txt.sgBold, heroColor)
        val heroLines = txt.paragraphLines(heroPaint, content.hero, contentW, 1, heroMax, 8.0f, tracking = -0.08f)
        val heroSize = heroPaint.textSize
        val heroText = heroLines.firstOrNull() ?: content.hero
        val heroH = heroSize * 0.80f
        val totalH = kickerH + gapKicker + heroH + (if (labelFits) gapLabel + labelH else 0f)
        val startY = top + ((H - top - bottom - totalH) / 2f).coerceAtLeast(0f)

        if (ticket) {
            canvas.drawRect(
                RectF(left, startY + (kickerPaint.textSize * 0.80f - sq) / 2f, left + sq, startY + (kickerPaint.textSize * 0.80f + sq) / 2f),
                ArtBrush.fill(WeekArtStyle.INK)
            )
        }
        txt.drawVisualTop(canvas, content.kicker, kickerTextX, startY, kickerPaint, tracking = 0.55f)
        if (staleText != null) {
            val tagLeft = right - staleW
            val tagTop = startY - 0.2f
            canvas.drawRoundRect(RectF(tagLeft, tagTop, right, tagTop + staleH), 1.6f, 1.6f, ArtBrush.fill(WeekArtStyle.STALE_BG))
            txt.draw(canvas, staleText, tagLeft + stalePadH, tagTop + stalePadV, stalePaint, tracking = 0.25f)
        }
        val heroTop = startY + kickerH + gapKicker
        txt.drawVisualTop(canvas, heroText, left - 0.3f, heroTop, heroPaint, tracking = -0.08f)
        if (labelFits && label != null) {
            txt.drawVisualTop(canvas, label, left, heroTop + heroH + gapLabel, labelPaint, tracking = 0.08f)
        }
    }
}
