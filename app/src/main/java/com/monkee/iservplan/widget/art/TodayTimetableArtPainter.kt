package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.min

/** Palette and shared colour tokens for the Bauhaus-inspired timetable blocks. */
object TodayArtStyle {
    const val BG = 0xFFE7EAEE.toInt()
    const val PAPER = 0xFFFAF9F4.toInt()
    const val INK = 0xFF101114.toInt()
    const val CREAM = 0xFFFFFBF0.toInt()
    const val BLUE = 0xFF1F3BFF.toInt()
    const val RED = 0xFFFF4D2E.toInt()
    const val YELLOW = 0xFFFFC93C.toInt()
    const val FREE_BLOCK = 0xFFB9BFC9.toInt()
    const val CANCELLED = 0xFFFF4D2E.toInt()
    const val MUTED = 0xFF5E6470.toInt()
}

/**
 * "Stundenblöcke": strict geometric blocks on cool paper, hard black rules, oversized
 * numerals and subject-colour slabs. In contrast to the existing Art styles it uses no
 * gradients, no serif and no photographic surface. Each visible lesson is a complete
 * block; tiny footprints switch to one focused block with a live "+N" counter.
 */
class TodayTimetableArtPainter(
    context: Context,
    private val W: Float,
    private val H: Float,
    private val tier: ArtCanvasTier
) {
    private val txt = ArtText(context)

    fun paint(canvas: Canvas, model: TodayArtModel) {
        ArtBrush.clipRounded(canvas, W, H) {
            canvas.drawColor(TodayArtStyle.BG)
            ArtBrush.grain(canvas, W, H, 0x70A1B2L, light = false, count = if (tier == ArtCanvasTier.LARGE) 260 else 170)
            if (tier == ArtCanvasTier.MICRO) {
                paintMicro(canvas, model)
            } else {
                paintCard(canvas, model)
            }
        }
    }

    // ── Regular card: 2x2, 3x2 and larger ────────────────────────────────

    private fun paintCard(canvas: Canvas, model: TodayArtModel) {
        val narrow = W < 150f
        val m = when {
            tier == ArtCanvasTier.LARGE -> 11f
            narrow -> 7f
            else -> 9f
        }
        val top = if (tier == ArtCanvasTier.LARGE) 9f else 6.5f
        val bottom = if (tier == ArtCanvasTier.LARGE) 10f else 7.5f
        val titleSize = if (tier == ArtCanvasTier.LARGE) 15.5f else 11.8f
        val row2Size = if (tier == ArtCanvasTier.LARGE) 8.4f else 7.2f
        val badgeSize = if (tier == ArtCanvasTier.LARGE) 8.2f else 7.3f

        val titlePaint = txt.paint(titleSize, txt.sgBold, TodayArtStyle.INK)
        val titleText = model.dayTitle.uppercase()
        val titleGlyphH = txt.glyphHeight(titlePaint, titleText).coerceAtLeast(titleSize * 0.66f)
        val square = if (tier == ArtCanvasTier.LARGE) 6.4f else 5.2f
        val titleX = m + square + 3.4f

        val row2Top = top + titleGlyphH + 2.4f
        val staleShort = if (narrow && model.staleLabel != null) "CACHE ALT" else model.staleLabel
        val ruleY = row2Top + row2Size * 1.20f + 2.8f
        val contentTop = ruleY + 1.8f + (if (tier == ArtCanvasTier.LARGE) 4.2f else 3.0f)
        val contentBottom = H - bottom
        val areaH = (contentBottom - contentTop).coerceAtLeast(1f)

        val rowGap = if (tier == ArtCanvasTier.LARGE) 3.6f else 2.3f
        val preferredMin = if (tier == ArtCanvasTier.LARGE) 27f else 22f
        val adaptiveMin = min(preferredMin, max(14.5f, (areaH - 2f) / 2.5f))
        val visible = if (model.items.isEmpty()) 0 else
            ((areaH + rowGap) / (adaptiveMin + rowGap)).toInt().coerceIn(1, model.items.size)
        val hidden = (model.items.size - visible).coerceAtLeast(0)

        // Header row 1: square, day title, counter and hard badge.
        val badgeText = model.headerBadge.uppercase()
        val badgePaint = txt.paint(badgeSize, txt.interBold, TodayArtStyle.CREAM)
        val badgePadH = if (tier == ArtCanvasTier.LARGE) 6.2f else 5.0f
        val badgePadV = 2.2f
        val badgeW = txt.width(badgePaint, badgeText, 0.4f) + badgePadH * 2f
        val badgeH = txt.boxHeight(badgePaint) + badgePadV * 2f
        val badgeLeft = W - m - badgeW
        canvas.drawRect(RectF(badgeLeft, top - 0.5f, W - m, top - 0.5f + badgeH), ArtBrush.fill(badgeFill(model.headerBadge)))
        txt.draw(canvas, badgeText, badgeLeft + badgePadH, top - 0.5f + badgePadV, badgePaint, tracking = 0.4f)

        if (hidden > 0) {
            val moreText = "+$hidden"
            val morePaint = txt.paint(badgeSize - 0.5f, txt.interBold, TodayArtStyle.CREAM)
            val moreW = txt.width(morePaint, moreText, 0.2f) + 8f
            val moreRight = badgeLeft - 3f
            canvas.drawRect(RectF(moreRight - moreW, top - 0.5f, moreRight, top - 0.5f + badgeH), ArtBrush.fill(TodayArtStyle.BLUE))
            val textH = txt.boxHeight(morePaint)
            txt.draw(canvas, moreText, moreRight - moreW + 4f, top - 0.5f + (badgeH - textH) / 2f, morePaint, tracking = 0.2f)
        }

        canvas.drawRect(RectF(m, top + (titleGlyphH - square) / 2f, m + square, top + (titleGlyphH + square) / 2f), ArtBrush.fill(TodayArtStyle.BLUE))
        txt.fitSize(titlePaint, titleText, (badgeLeft - 6f - titleX).coerceAtLeast(20f), titleSize, 8f)
        txt.drawVisualTop(canvas, titleText, titleX, top, titlePaint, tracking = -0.1f)

        // Header row 2: weekday + date left, stale note right. Never overlaps the header badge.
        val dateText = "${model.weekdayShort.uppercase()} · ${model.dateLabel}"
        val datePaint = txt.paint(row2Size, txt.interBold, TodayArtStyle.MUTED)
        val stalePaint = txt.paint(row2Size, txt.interBold, TodayArtStyle.RED)
        val staleW = if (staleShort != null) txt.width(stalePaint, staleShort.uppercase(), 0.35f) else 0f
        val dateMaxW = if (staleShort != null) (W - 2f * m - staleW - 6f).coerceAtLeast(16f) else W - 2f * m
        txt.fitSize(datePaint, dateText, dateMaxW, row2Size, 5.8f, tracking = 0.3f)
        txt.draw(canvas, dateText, m, row2Top, datePaint, tracking = 0.3f)
        if (staleShort != null) {
            txt.fitSize(stalePaint, staleShort.uppercase(), W - 2f * m, row2Size, 5.8f, tracking = 0.35f)
            txt.draw(canvas, staleShort.uppercase(), W - m, row2Top, stalePaint, tracking = 0.35f, align = Paint.Align.RIGHT)
        }

        canvas.drawRect(RectF(m, ruleY, W - m, ruleY + (if (tier == ArtCanvasTier.LARGE) 1.9f else 1.5f)), ArtBrush.fill(TodayArtStyle.INK))

        val left = m
        val right = W - m
        if (model.items.isEmpty()) {
            paintEmpty(canvas, model, left, contentTop, right, contentBottom)
            return
        }

        val rowH = (areaH - rowGap * (visible - 1)) / visible
        var y = contentTop
        for (index in 0 until visible) {
            val rect = RectF(left, y, right, y + rowH)
            drawItemRow(canvas, model.items[index], rect)
            y += rowH + rowGap
        }
    }

    private fun badgeFill(badge: String): Int = when (badge.uppercase()) {
        "LÄUFT" -> TodayArtStyle.BLUE
        "KEIN PLAN" -> TodayArtStyle.RED
        "FEIERABEND" -> TodayArtStyle.INK
        else -> TodayArtStyle.INK
    }

    // ── Single row / block ───────────────────────────────────────────────

    private fun drawItemRow(canvas: Canvas, item: TodayArtItem, rect: RectF) {
        val rowH = rect.height()
        val rowW = rect.width()
        if (rowH <= 2f || rowW <= 4f) return
        val current = item.isCurrent
        val primary = if (current) TodayArtStyle.CREAM else TodayArtStyle.INK
        val secondary = if (current) ArtBrush.alpha(TodayArtStyle.CREAM, 204) else ArtBrush.alpha(TodayArtStyle.INK, 170)
        val borderColor = if (item.isCancelled) TodayArtStyle.RED else TodayArtStyle.INK
        val borderW = if (rowH >= 28f) 1.35f else 1.05f

        if (current) {
            canvas.drawRect(rect, ArtBrush.fill(TodayArtStyle.INK))
        } else {
            canvas.drawRect(rect, ArtBrush.fill(TodayArtStyle.PAPER))
            drawHatchIfFree(canvas, item, rect)
            canvas.drawRect(rect, ArtBrush.stroke(borderColor, borderW))
        }

        val slabW = (rowH * 0.115f).coerceIn(3.6f, 7.2f)
        val slab = RectF(rect.left, rect.top, rect.left + slabW, rect.bottom)
        if (current) {
            canvas.drawRect(slab, ArtBrush.fill(item.subjectColor))
        } else {
            canvas.drawRect(slab, ArtBrush.fill(item.subjectColor))
            drawDiagonalLines(canvas, slab, ArtBrush.alpha(TodayArtStyle.PAPER, 95), 2.8f)
            canvas.drawRect(rect, ArtBrush.stroke(borderColor, borderW))
        }

        val padV = (rowH * 0.105f).coerceIn(1.8f, 5.2f)
        val padH = (rowH * 0.16f).coerceIn(3.4f, 8.5f)
        val availableH = (rowH - 2f * padV).coerceAtLeast(4f)
        val contentLeft = rect.left + slabW + padH
        val contentRight = rect.right - padH

        // Status chip only when there is enough width; otherwise the slab colour carries it.
        val chipText = item.statusLabel ?: if (current && !item.isFree) "JETZT" else null
        val chipSize = (rowH * 0.275f).coerceIn(6.2f, 8.2f)
        val chipPaint = txt.paint(chipSize, txt.interBold, TodayArtStyle.CREAM)
        val chipW = if (chipText != null) txt.width(chipPaint, chipText.uppercase(), 0.35f) + 9f else 0f
        val chipH = if (chipText != null) txt.boxHeight(chipPaint) + 3.4f else 0f
        val showChip = chipText != null && rowW >= 148f && rowH >= 20f && chipW < rowW * 0.30f
        val chipArea = if (showChip) chipW + 5f else 0f

        // Time column.
        val start = item.startTime
        val end = item.endTime
        val stacked = rowH >= 20.5f
        val timeX = contentLeft
        var titleX = contentLeft
        if (start.isNotBlank() || end.isNotBlank()) {
            if (stacked) {
                val startSize = (rowH * 0.335f).coerceIn(7.2f, 12.0f)
                val endSize = (rowH * 0.245f).coerceIn(5.9f, 8.8f)
                val startPaint = txt.paint(startSize, txt.interBold, if (current) TodayArtStyle.CREAM else TodayArtStyle.INK)
                val endPaint = txt.paint(endSize, txt.inter, secondary)
                val timeMaxW = rowW * 0.255f
                txt.fitSize(startPaint, "00:00", timeMaxW, startSize, 6.2f)
                txt.fitSize(endPaint, "00:00", timeMaxW, endSize, 5.4f)
                val timeW = max(
                    if (start.isNotBlank()) txt.width(startPaint, start) else 0f,
                    if (end.isNotBlank()) txt.width(endPaint, end) else 0f
                )
                val startH = startPaint.textSize * 0.78f
                val endH = endPaint.textSize * 0.78f
                val gapT = 1.2f
                val totalH = (if (start.isNotBlank()) startH else 0f) + (if (start.isNotBlank() && end.isNotBlank()) gapT else 0f) +
                    (if (end.isNotBlank()) endH else 0f)
                var ty = rect.top + (rowH - totalH) / 2f
                if (start.isNotBlank()) {
                    txt.drawVisualTop(canvas, start, timeX, ty, startPaint, tracking = 0.1f)
                    ty += startH + gapT
                }
                if (end.isNotBlank()) {
                    txt.drawVisualTop(canvas, end, timeX, ty, endPaint, tracking = 0.1f)
                }
                titleX = timeX + timeW + (rowH * 0.17f).coerceIn(3.2f, 6f)
            } else {
                val combined = listOf(start, end).filter { it.isNotBlank() }.joinToString("–")
                val timeSize = (rowH * 0.46f).coerceIn(6.2f, 9.4f)
                val timePaint = txt.paint(timeSize, txt.interBold, if (current) TodayArtStyle.CREAM else TodayArtStyle.INK)
                val timeMaxW = rowW * 0.34f
                txt.fitSize(timePaint, combined, timeMaxW, timeSize, 5.6f, tracking = 0.1f)
                val timeW = txt.width(timePaint, combined, 0.1f)
                txt.drawVisualTop(canvas, combined, timeX, rect.top + (rowH - timePaint.textSize * 0.76f) / 2f, timePaint, tracking = 0.1f)
                titleX = timeX + timeW + (rowH * 0.16f).coerceIn(3f, 5.5f)
            }
        }

        val titleRight = contentRight - chipArea
        val titleW = (titleRight - titleX).coerceAtLeast(10f)

        // Title + optional detail line, vertically centred in the block. All heights use the
        // real ink height, so descenders ("Physik") never touch the detail line below.
        val subText = item.subtitle
        val subSize = (rowH * 0.25f).coerceIn(6.0f, 9.4f)
        val subPaint = txt.paint(subSize, txt.inter, secondary)
        val subFitsWidth = subText.isNotBlank() && run {
            txt.fitSize(subPaint, subText, titleW, subSize, 5.6f, tracking = 0.05f)
            txt.width(subPaint, subText, 0.05f) <= titleW + 0.5f
        }
        val subH = if (subFitsWidth) txt.glyphHeight(subPaint, subText) else 0f
        val gap = 1.5f
        var showSub = false
        var titlePaint = txt.paint((rowH * 0.46f).coerceIn(8f, 16.5f), txt.sgBold, primary)
        var titleLines: List<String> = emptyList()
        var titleSize: Float = titlePaint.textSize
        var titleLineH: Float = titleSize * 1.04f
        var titleBlockH: Float = 0f

        if (subFitsWidth) {
            val maxTitleWithSub = (availableH * 0.56f).coerceIn(7.2f, 15f)
            val titleBudget = (availableH - gap - subH).coerceAtLeast(6.5f)
            titlePaint = txt.paint(maxTitleWithSub, txt.sgBold, primary)
            titleLines = fitRowTitle(
                titlePaint, item.subject, titleW, titleBudget, maxTitleWithSub, 6.6f
            )
            titleSize = titlePaint.textSize
            titleLineH = titleSize * 1.04f
            titleBlockH = txt.glyphBlockHeight(titlePaint, titleLines, titleLineH)
            if (titleBlockH + gap + subH <= availableH + 0.2f) {
                showSub = true
            }
        }
        if (!showSub) {
            val maxTitle = (rowH * 0.46f).coerceIn(8f, 16.5f)
            titlePaint = txt.paint(maxTitle, txt.sgBold, primary)
            titleLines = fitRowTitle(titlePaint, item.subject, titleW, availableH, maxTitle, 6.2f)
            titleSize = titlePaint.textSize
            titleLineH = titleSize * 1.04f
            var blockH = txt.glyphBlockHeight(titlePaint, titleLines, titleLineH)
            if (blockH > availableH) {
                val factor = (availableH / blockH).coerceAtLeast(0.55f)
                titleSize *= factor
                titlePaint.textSize = titleSize
                titleLineH = titleSize * 1.04f
                blockH = txt.glyphBlockHeight(titlePaint, titleLines, titleLineH)
            }
            titleBlockH = blockH
        }

        val totalH = titleBlockH + (if (showSub) gap + subH else 0f)
        val topY = rect.top + ((rowH - totalH) / 2f).coerceAtLeast(0f)
        var y = topY
        for (line in titleLines) {
            txt.drawVisualTop(canvas, line, titleX, y, titlePaint, tracking = -0.05f)
            y += titleLineH
        }
        if (showSub) {
            txt.drawVisualTop(canvas, subText, titleX, topY + titleBlockH + gap, subPaint, tracking = 0.05f)
        }

        if (showChip) {
            val label = chipText.orEmpty()
            val fill = when {
                item.isCancelled -> TodayArtStyle.RED
                item.isFree -> if (current) TodayArtStyle.CREAM else TodayArtStyle.INK
                label.equals("JETZT", ignoreCase = true) -> item.subjectColor
                else -> TodayArtStyle.INK
            }
            val ink = if (ArtColors.luminance(fill) > 0.58f) TodayArtStyle.INK else TodayArtStyle.CREAM
            val fillRect = RectF(chipAreaRight(rect, padH, chipW), rect.top + (rowH - chipH) / 2f, contentRight, rect.top + (rowH + chipH) / 2f)
            canvas.drawRect(fillRect, ArtBrush.fill(fill))
            chipPaint.color = ink
            txt.draw(canvas, label.uppercase(), fillRect.left + 4.5f, fillRect.top + 1.7f, chipPaint, tracking = 0.35f)
        }
    }

    /**
     * Keeps a subject on one line whenever it fits at a readable size; wraps (and if needed
     * hyphenates) only when it really is too long for the available width.
     */
    private fun fitRowTitle(
        paint: Paint,
        subject: String,
        maxW: Float,
        maxH: Float,
        maxSize: Float,
        minOneLine: Float
    ): List<String> {
        paint.textSize = maxSize
        txt.fitSize(paint, subject, maxW, maxSize, minOneLine, tracking = -0.05f)
        if (txt.width(paint, subject, -0.05f) <= maxW + 0.5f) {
            val glyphH = txt.glyphHeight(paint, subject)
            if (glyphH <= maxH + 0.2f) return listOf(subject)
            val factor = (maxH / glyphH).coerceAtLeast(0.62f)
            paint.textSize *= factor
            if (txt.width(paint, subject, -0.05f) <= maxW + 0.5f) return listOf(subject)
        }
        val twoMax = min(maxSize, (maxH / 1.72f).coerceAtLeast(6.2f))
        paint.textSize = twoMax
        return txt.paragraphLines(paint, subject, maxW, 2, twoMax, 6.2f, tracking = -0.05f)
    }

    private fun chipAreaRight(rect: RectF, padH: Float, chipW: Float): Float = rect.right - padH - chipW

    private fun drawHatchIfFree(canvas: Canvas, item: TodayArtItem, rect: RectF) {
        if (!item.isFree) return
        val thin = ArtBrush.stroke(ArtBrush.alpha(TodayArtStyle.INK, 22), 0.8f)
        val step = (rect.height() * 0.38f).coerceIn(5.5f, 11f)
        var x = rect.left - rect.height()
        while (x < rect.right) {
            canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, thin)
            x += step
        }
    }

    private fun drawDiagonalLines(canvas: Canvas, rect: RectF, color: Int, step: Float) {
        canvas.save()
        canvas.clipRect(rect)
        val paint = ArtBrush.stroke(color, 0.8f)
        var x = rect.left - rect.height()
        while (x < rect.right) {
            canvas.drawLine(x, rect.bottom, x + rect.height(), rect.top, paint)
            x += step
        }
        canvas.restore()
    }

    // ── Empty / free day state ───────────────────────────────────────────

    private fun paintEmpty(canvas: Canvas, model: TodayArtModel, left: Float, top: Float, right: Float, bottom: Float) {
        val w = right - left
        val h = bottom - top
        if (w <= 8f || h <= 8f) return
        val title = model.emptyTitle.ifBlank { model.dayTitle }
        val subtitle = model.emptySubtitle

        val narrow = w < 120f
        val decoR = min(h * 0.34f, w * (if (narrow) 0.20f else 0.25f)).coerceAtLeast(10f)
        val decoCx = right - decoR - 1f
        val decoCy = top + h * 0.44f
        // Bauhaus composition: outlined circle, solid yellow square, red dot and blue bar.
        canvas.drawCircle(decoCx, decoCy, decoR, ArtBrush.stroke(ArtBrush.alpha(TodayArtStyle.INK, 150), 1.2f))
        canvas.drawCircle(decoCx, decoCy, decoR * 0.46f, ArtBrush.fill(TodayArtStyle.YELLOW))
        val sq = decoR * 0.42f
        canvas.drawRect(RectF(decoCx - decoR * 0.16f, decoCy - decoR * 0.20f, decoR * 0.26f + decoCx - decoR * 0.16f, decoCy - decoR * 0.20f + sq), ArtBrush.fill(TodayArtStyle.BLUE))
        canvas.drawCircle(decoCx - decoR * 0.62f, decoCy + decoR * 0.64f, decoR * 0.14f, ArtBrush.fill(TodayArtStyle.RED))
        canvas.drawRect(RectF(decoCx + decoR * 0.52f, decoCy + decoR * 0.58f, decoCx + decoR * 0.98f, decoCy + decoR * 0.58f + 2.4f), ArtBrush.fill(TodayArtStyle.INK))

        val textW = (w - decoR * 2f - 10f).coerceAtLeast(w * 0.56f)
        val maxTitle = (h * 0.24f).coerceIn(11f, 24f)
        val titlePaint = txt.paint(maxTitle, txt.sgBold, TodayArtStyle.INK)
        // Prefer one complete line (e.g. "Wochenende") before splitting it across two.
        val singleFloor = max(8f, maxTitle * 0.62f)
        txt.fitSize(titlePaint, title, textW, maxTitle, singleFloor, tracking = -0.1f)
        val titleLines = if (txt.width(titlePaint, title, -0.1f) <= textW + 0.5f) {
            listOf(title)
        } else {
            val maxTitleLines = if (h >= maxTitle * 1.9f) 2 else 1
            txt.paragraphLines(titlePaint, title, textW, maxTitleLines, maxTitle, 8f, tracking = -0.1f)
        }
        val titleSize = titlePaint.textSize
        val titleAdvance = titleSize * 1.04f
        val titleH = (titleLines.size - 1) * titleAdvance + titleSize * 0.78f

        val subSize = (h * 0.14f).coerceIn(7.2f, 10.2f)
        val subPaint = txt.paint(subSize, txt.inter, ArtBrush.alpha(TodayArtStyle.INK, 190))
        val subLines = if (subtitle.isNotBlank()) {
            txt.paragraphLines(subPaint, subtitle, textW, max(2, ((h * 0.46f) / (subSize * 1.25f)).toInt()), subSize, 6.2f)
        } else emptyList()
        val subAdvance = subPaint.textSize * 1.24f
        val subH = if (subLines.isEmpty()) 0f else (subLines.size - 1) * subAdvance + subPaint.textSize * 0.82f
        val gap = if (subLines.isEmpty()) 0f else 3.2f
        val totalH = titleH + gap + subH
        var y = top + (h - totalH) / 2f
        for (line in titleLines) {
            txt.drawVisualTop(canvas, line, left, y, titlePaint, tracking = -0.1f)
            y += titleAdvance
        }
        y += gap - titleAdvance + titleSize * 0.78f
        for (line in subLines) {
            txt.drawVisualTop(canvas, line, left, y, subPaint, tracking = 0.05f)
            y += subAdvance
        }
    }

    // ── Micro: 2x1 strip ─────────────────────────────────────────────────

    internal fun microHeaderLayout(model: TodayArtModel): MicroHeaderLayout {
        val left = MICRO_M
        val right = W - MICRO_M
        val badgeText = model.headerBadge.uppercase()
        val badgePaint = txt.paint(MICRO_BADGE_SIZE, txt.interBold, TodayArtStyle.CREAM)
        val badgeW = txt.width(badgePaint, badgeText, 0.3f) + MICRO_BADGE_PAD_H * 2f
        val badgeH = txt.boxHeight(badgePaint) + MICRO_BADGE_PAD_V * 2f
        val badgeLeft = right - badgeW
        val badgeTop = MICRO_TOP + MICRO_BADGE_OFFSET
        val badgeBottom = badgeTop + badgeH
        val headerX = left + MICRO_SQUARE + MICRO_HEADER_GAP
        val headerMaxW = (badgeLeft - MICRO_BADGE_GAP - headerX).coerceAtLeast(8f)

        val headerPaint = txt.paint(MICRO_HEADER_SIZE, txt.interBold, TodayArtStyle.INK)
        val day = model.dayTitle.uppercase()
        val weekday = model.weekdayShort.uppercase()
        // At 110 dp the badge leaves no room for a full date line next to it. Try the
        // complete header first, then drop the date, then keep only the day title. Every
        // candidate is measured with the real font, so no text can run under the badge.
        val candidates = listOf(
            "$day · $weekday ${model.dateLabel}",
            "$day · $weekday",
            day
        )
        var chosenText = day
        var chosenSize = MICRO_HEADER_MIN
        for (candidate in candidates) {
            txt.fitSize(headerPaint, candidate, headerMaxW, MICRO_HEADER_SIZE, MICRO_HEADER_MIN, tracking = MICRO_HEADER_TRACKING)
            chosenText = candidate
            chosenSize = headerPaint.textSize
            if (txt.width(headerPaint, candidate, MICRO_HEADER_TRACKING) <= headerMaxW + 0.5f) break
        }
        headerPaint.textSize = chosenSize
        var headerWidth = txt.width(headerPaint, chosenText, MICRO_HEADER_TRACKING)
        while (headerWidth > headerMaxW + 0.5f && chosenSize > 4.5f) {
            chosenSize = (chosenSize - 0.25f).coerceAtLeast(4.5f)
            headerPaint.textSize = chosenSize
            headerWidth = txt.width(headerPaint, chosenText, MICRO_HEADER_TRACKING)
        }
        val headerH = chosenSize * 0.78f
        val contentTop = max(MICRO_TOP + headerH, badgeBottom) + 2.2f
        return MicroHeaderLayout(
            headerText = chosenText,
            headerSize = chosenSize,
            headerWidth = headerWidth,
            headerX = headerX,
            headerMaxWidth = headerMaxW,
            badgeLeft = badgeLeft,
            badgeTop = badgeTop,
            badgeBottom = badgeBottom,
            headerHeight = headerH,
            contentTop = contentTop
        )
    }

    private fun paintMicro(canvas: Canvas, model: TodayArtModel) {
        val m = MICRO_M
        val top = MICRO_TOP
        val bottom = 6f
        val left = m
        val right = W - m
        val header = microHeaderLayout(model)

        val badgeText = model.headerBadge.uppercase()
        val badgePaint = txt.paint(MICRO_BADGE_SIZE, txt.interBold, TodayArtStyle.CREAM)
        canvas.drawRect(RectF(header.badgeLeft, header.badgeTop, right, header.badgeBottom), ArtBrush.fill(badgeFill(model.headerBadge)))
        txt.draw(canvas, badgeText, header.badgeLeft + MICRO_BADGE_PAD_H, header.badgeTop + MICRO_BADGE_PAD_V, badgePaint, tracking = 0.3f)

        val headerPaint = txt.paint(header.headerSize, txt.interBold, TodayArtStyle.INK)
        val headerH = header.headerHeight
        canvas.drawRect(RectF(left, top + (headerH - MICRO_SQUARE) / 2f, left + MICRO_SQUARE, top + (headerH + MICRO_SQUARE) / 2f), ArtBrush.fill(TodayArtStyle.BLUE))
        txt.drawVisualTop(canvas, header.headerText, header.headerX, top, headerPaint, tracking = MICRO_HEADER_TRACKING)

        val footerText = model.staleLabel?.let { if (W < 150f) "CACHE ALT" else it }
        val hidden = if (model.items.isEmpty()) 0 else (model.items.size - 1).coerceAtLeast(0)
        val footerReserved = (footerText != null || hidden > 0)
        val footerH = 7.0f
        val contentTop = header.contentTop
        val contentBottom = H - bottom - if (footerReserved) footerH + 1.0f else 0f

        val items = model.items
        if (items.isEmpty()) {
            val emptyH = (contentBottom - contentTop).coerceAtLeast(8f)
            val title = model.emptyTitle.ifBlank { model.dayTitle }
            val titlePaint = txt.paint(11.5f, txt.sgBold, TodayArtStyle.INK)
            val titleLines = txt.paragraphLines(titlePaint, title, right - left, 1, 11.5f, 7.4f)
            val titleSize = titlePaint.textSize
            val titleH = titleSize * 0.78f
            val subPaint = txt.paint(6.8f, txt.inter, ArtBrush.alpha(TodayArtStyle.INK, 185))
            val subText = model.emptySubtitle
            val maxSubLines = if (emptyH >= titleH + 11f) 2 else 1
            val subLines = if (subText.isNotBlank()) txt.paragraphLines(subPaint, subText, right - left, maxSubLines, 6.8f, 5.4f) else emptyList()
            val subAdvance = subPaint.textSize * 1.2f
            val subH = if (subLines.isEmpty()) 0f else (subLines.size - 1) * subAdvance + subPaint.textSize * 0.8f
            val gap = if (subLines.isEmpty()) 0f else 1.4f
            var y = contentTop + ((emptyH - (titleH + gap + subH)) / 2f).coerceAtLeast(0f)
            for (line in titleLines) {
                txt.drawVisualTop(canvas, line, left, y, titlePaint, tracking = -0.05f)
                y += titleSize * 1.02f
            }
            if (subLines.isNotEmpty()) {
                y = contentTop + ((emptyH - (titleH + gap + subH)) / 2f).coerceAtLeast(0f) + titleH + gap
                for (line in subLines) {
                    txt.drawVisualTop(canvas, line, left, y, subPaint, tracking = 0.05f)
                    y += subAdvance
                }
            }
        } else {
            val rect = RectF(left, contentTop, right, contentBottom)
            if (rect.height() >= 10f) drawMicroFocus(canvas, items.first(), rect)
        }

        if (footerText != null || hidden > 0) {
            val tagTop = H - bottom - 7.2f
            val fy = H - bottom - 6.4f
            val morePaint = txt.paint(6.5f, txt.interBold, TodayArtStyle.CREAM)
            val moreText = "+$hidden"
            val tagW = if (hidden > 0) txt.width(morePaint, moreText, 0.2f) + 7f else 0f
            footerText?.let {
                val stalePaint = txt.paint(6.3f, txt.interBold, TodayArtStyle.RED)
                val staleMaxW = ((W - 2f * m) - (if (hidden > 0) tagW + 4f else 0f)).coerceAtLeast(20f)
                txt.fitSize(stalePaint, it.uppercase(), staleMaxW, 6.3f, 5.2f, tracking = 0.35f)
                txt.drawVisualTop(canvas, it.uppercase(), left, fy, stalePaint, tracking = 0.35f)
            }
            if (hidden > 0) {
                val tagLeft = right - tagW
                canvas.drawRect(RectF(tagLeft, tagTop, right, tagTop + 7.2f), ArtBrush.fill(TodayArtStyle.BLUE))
                val glyphH = txt.glyphHeight(morePaint, moreText)
                txt.drawVisualTop(
                    canvas,
                    moreText,
                    tagLeft + 3.5f,
                    tagTop + (7.2f - glyphH) / 2f,
                    morePaint,
                    tracking = 0.2f
                )
            }
        }
    }

    private fun drawMicroFocus(canvas: Canvas, item: TodayArtItem, rect: RectF) {
        val current = item.isCurrent
        val primary = if (current) TodayArtStyle.CREAM else TodayArtStyle.INK
        val secondary = if (current) ArtBrush.alpha(TodayArtStyle.CREAM, 204) else ArtBrush.alpha(TodayArtStyle.INK, 170)
        val borderColor = if (item.isCancelled) TodayArtStyle.RED else TodayArtStyle.INK
        if (current) {
            canvas.drawRect(rect, ArtBrush.fill(TodayArtStyle.INK))
        } else {
            canvas.drawRect(rect, ArtBrush.fill(TodayArtStyle.PAPER))
            drawHatchIfFree(canvas, item, rect)
            canvas.drawRect(rect, ArtBrush.stroke(borderColor, 1.1f))
        }
        val slabW = 4.8f
        val slab = RectF(rect.left, rect.top, rect.left + slabW, rect.bottom)
        canvas.drawRect(slab, ArtBrush.fill(item.subjectColor))
        if (!current) {
            drawDiagonalLines(canvas, slab, ArtBrush.alpha(TodayArtStyle.PAPER, 95), 2.6f)
            canvas.drawRect(rect, ArtBrush.stroke(borderColor, 1.1f))
        }

        val padH = 5f
        val padV = 3.0f
        val x = rect.left + slabW + padH
        val w = (rect.right - padH - x).coerceAtLeast(10f)
        val availH = (rect.height() - 2f * padV).coerceAtLeast(4f)

        val timeText = listOf(item.startTime, item.endTime).filter { it.isNotBlank() }.joinToString(" – ")
        val metaText = if (item.subtitle.isNotBlank() && timeText.isNotBlank()) "$timeText · ${item.subtitle}" else timeText.ifBlank { item.subtitle }

        val metaSize = 6.9f
        val metaPaint = txt.paint(metaSize, txt.inter, secondary)
        val metaFitsWidth = metaText.isNotBlank() && run {
            txt.fitSize(metaPaint, metaText, w, metaSize, 5.4f, tracking = 0.05f)
            txt.width(metaPaint, metaText, 0.05f) <= w + 0.5f
        }
        val metaH = if (metaFitsWidth) txt.glyphHeight(metaPaint, metaText) else 0f
        val metaGap = 1.5f

        // Prefer one complete title line (with the detail line) and only wrap long names to
        // two lines. Glyph heights are used so descenders never bleed into the detail line.
        val maxTitle = (availH * 0.58f).coerceIn(10.5f, 15.5f)
        val titlePaint = txt.paint(maxTitle, txt.sgBold, primary)
        val minComfort = max(8.2f, maxTitle * 0.62f)
        txt.fitSize(titlePaint, item.subject, w, maxTitle, minComfort, tracking = -0.05f)
        val oneLineFits = txt.width(titlePaint, item.subject, -0.05f) <= w + 0.5f
        var titleLines: List<String>
        var titleSize: Float
        if (oneLineFits) {
            titleLines = listOf(item.subject)
            titleSize = titlePaint.textSize
        } else {
            val reserveMeta = metaFitsWidth && availH >= 22f
            val titleBudget = (if (reserveMeta) availH - metaH - metaGap else availH).coerceAtLeast(8f)
            titlePaint.textSize = min(maxTitle, titleBudget / 1.72f).coerceAtLeast(6.6f)
            titleLines = txt.fitParagraphBlock(
                titlePaint, item.subject, w, titleBudget, 2, titlePaint.textSize, 6.2f, tracking = -0.05f
            )
            titleSize = titlePaint.textSize
        }
        var titleAdvance = titleSize * 1.02f
        var titleH = txt.glyphBlockHeight(titlePaint, titleLines, titleAdvance)
        if (titleH > availH) {
            val factor = (availH / titleH).coerceAtLeast(0.55f)
            titleSize *= factor
            titlePaint.textSize = titleSize
            titleAdvance = titleSize * 1.02f
            titleH = txt.glyphBlockHeight(titlePaint, titleLines, titleAdvance)
        }
        val showMeta = metaFitsWidth && titleH + metaGap + metaH <= availH + 0.2f
        val totalH = titleH + (if (showMeta) metaGap + metaH else 0f)
        val topY = rect.top + ((rect.height() - totalH) / 2f).coerceAtLeast(0f)
        var y = topY
        for (line in titleLines) {
            txt.drawVisualTop(canvas, line, x, y, titlePaint, tracking = -0.05f)
            y += titleAdvance
        }
        if (showMeta) {
            txt.drawVisualTop(canvas, metaText, x, topY + titleH + metaGap, metaPaint, tracking = 0.05f)
        }
    }
    private companion object {
        const val MICRO_M = 7f
        const val MICRO_TOP = 5.5f
        const val MICRO_BADGE_SIZE = 6.4f
        const val MICRO_BADGE_PAD_H = 3.8f
        const val MICRO_BADGE_PAD_V = 1.4f
        const val MICRO_BADGE_OFFSET = -0.8f
        const val MICRO_SQUARE = 4.4f
        const val MICRO_HEADER_GAP = 2.4f
        const val MICRO_BADGE_GAP = 4f
        const val MICRO_HEADER_SIZE = 7.0f
        const val MICRO_HEADER_MIN = 5.4f
        const val MICRO_HEADER_TRACKING = 0.25f
    }
}

internal data class MicroHeaderLayout(
    val headerText: String,
    val headerSize: Float,
    val headerWidth: Float,
    val headerX: Float,
    val headerMaxWidth: Float,
    val badgeLeft: Float,
    val badgeTop: Float,
    val badgeBottom: Float,
    val headerHeight: Float,
    val contentTop: Float
)
