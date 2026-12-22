package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

object NextBreakArtStyle {
    const val DEEP = 0xFF0B3A36.toInt()
    const val DEEP_2 = 0xFF14574E.toInt()
    const val CREAM = 0xFFFFF4DA.toInt()
    const val BUTTER = 0xFFFFD66B.toInt()
    const val CORAL = 0xFFFF7A4D.toInt()
    const val INK = 0xFF0B2A27.toInt()
    const val STALE_BG = 0xFFFFD66B.toInt()
    const val STALE_INK = 0xFF102E2B.toInt()
}

/**
 * "Pausen-Sonne": a retro poster in deep teal with a striped rising sun in the
 * bottom-right corner, Instrument Serif Italic display type and a bold butter
 * countdown. The native Chronometer sits bottom-left; the painter reserves its
 * exact slot and draws the "IN"/"NOCH" caption above the native digits.
 */
class NextBreakArtPainter(
    context: Context,
    private val W: Float,
    private val H: Float,
    private val tier: ArtCanvasTier
) {
    private val txt = ArtText(context)

    private data class Block(
        val paint: Paint,
        val lines: List<String>,
        val advance: Float,
        val height: Float
    ) {
        val size: Float get() = paint.textSize
    }

    fun paint(canvas: Canvas, model: BreakArtModel, previewCountdownText: String? = null) {
        ArtBrush.clipRounded(canvas, W, H) {
            paintBackground(canvas)
            val cdPresent = model.countdownTargetEpochMillis != null
            val cdSize = BreakArtStyle.countdownSizeDp(W, tier)
            val cdDigitsH = cdSize * 1.12f
            val cdLabelSize = BreakArtStyle.countdownLabelSizeDp(tier)
            val cdLabelBlock = BreakArtStyle.countdownLabelBlockDp(cdSize, tier)
            val cdRight = BreakArtStyle.CD_MARGIN_START + BreakArtStyle.countdownDigitsWidth(cdSize)
            val bandTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - cdLabelBlock
            val sunTop = if (cdPresent) bandTop - 1.5f else H - 13f
            val sunLeft = if (cdPresent) cdRight + 5f else W * 0.56f
            drawRisingSun(canvas, model, sunTop, sunLeft)

            when (tier) {
                ArtCanvasTier.MICRO -> paintMicro(canvas, model, cdPresent, cdSize, cdDigitsH, cdLabelSize)
                ArtCanvasTier.COMPACT, ArtCanvasTier.LARGE -> paintCard(
                    canvas, model, cdPresent, cdSize, cdDigitsH, cdLabelSize, cdLabelBlock, bandTop
                )
            }

            if (cdPresent) {
                val labelPaint = txt.paint(cdLabelSize, txt.interBold, NextBreakArtStyle.BUTTER)
                val labelTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - 1.5f - cdLabelSize * 0.82f
                txt.drawVisualTop(
                    canvas,
                    model.countdownLabel.uppercase(),
                    BreakArtStyle.CD_MARGIN_START,
                    labelTop,
                    labelPaint,
                    tracking = 0.7f
                )
                if (previewCountdownText != null) {
                    val digitPaint = txt.paint(cdSize, txt.interBold, BreakArtStyle.COUNTDOWN)
                    val digitTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdSize * 0.76f
                    txt.drawVisualTop(
                        canvas,
                        previewCountdownText,
                        BreakArtStyle.CD_MARGIN_START,
                        digitTop,
                        digitPaint,
                        tracking = 0f
                    )
                }
            }
        }
    }

    private fun paintBackground(canvas: Canvas) {
        val base = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W * 0.35f, H,
                intArrayOf(NextBreakArtStyle.DEEP, NextBreakArtStyle.DEEP_2),
                null, Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, base)

        // Faint curved horizon bands that echo the sun motif without touching the text.
        val arc = ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CREAM, 20), 1f)
        val arc2 = ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CORAL, 26), 1.2f)
        canvas.drawCircle(W * 0.06f, H * 1.08f, W * 0.42f, arc)
        canvas.drawCircle(W * 0.06f, H * 1.08f, W * 0.54f, arc2)
        val wave = ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CREAM, 34), 1f)
        val y = H * 0.90f
        val path = Path()
        path.moveTo(-4f, y)
        var x = -4f
        val step = (W / 7f).coerceAtLeast(12f)
        var up = true
        while (x < W + step) {
            path.cubicTo(x + step * 0.25f, y + if (up) -4f else 4f, x + step * 0.75f, y + if (up) 4f else -4f, x + step, y)
            x += step
            up = !up
        }
        canvas.drawPath(path, wave)
        ArtBrush.grain(canvas, W, H, 0x5EED21L, light = true, count = if (tier == ArtCanvasTier.LARGE) 240 else 150)
    }

    private fun drawRisingSun(canvas: Canvas, model: BreakArtModel, clipTop: Float, clipLeft: Float) {
        val left = clipLeft.coerceIn(0f, W - 12f)
        val top = clipTop.coerceIn(0f, H - 6f)
        val r = if (W < 150f) {
            min(H * 0.37f, W * 0.21f)
        } else {
            min(H * 0.46f, W * 0.30f)
        }.coerceAtLeast(10f)
        val cx = W - 2.5f
        val cy = H - 1.5f

        canvas.save()
        canvas.clipRect(left, top, W, H)
        val accent = model.sunAccent

        // Concentric retro rays: outlined rings behind the disc.
        canvas.drawCircle(cx, cy, r * 1.60f, ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.BUTTER, 60), 1.0f))
        canvas.drawCircle(cx, cy, r * 1.33f, ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CORAL, 130), 1.3f))
        canvas.drawCircle(cx, cy, r * 1.12f, ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CREAM, 84), 0.9f))

        // Sun disc.
        canvas.drawCircle(cx, cy, r, ArtBrush.fill(accent))

        // Horizontal cut stripes in the disc: signature 70s sunset. Clipped to the disc.
        canvas.save()
        val disc = Path().apply { addCircle(cx, cy, r, Path.Direction.CW) }
        canvas.clipPath(disc)
        val stripePaint = ArtBrush.fill(NextBreakArtStyle.DEEP)
        val stripe1 = r * 0.10f
        canvas.drawRect(cx - r, cy - r * 0.62f, cx + r, cy - r * 0.62f + stripe1, stripePaint)
        canvas.drawRect(cx - r, cy - r * 0.34f, cx + r, cy - r * 0.34f + stripe1 * 1.25f, stripePaint)
        canvas.drawRect(cx - r, cy - r * 0.05f, cx + r, cy - r * 0.05f + stripe1 * 1.5f, stripePaint)
        canvas.drawRect(cx - r, cy + r * 0.28f, cx + r, cy + r * 0.28f + stripe1 * 1.8f, stripePaint)
        // Warm highlight crescent in the upper-left of the disc.
        val hl = ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CREAM, 110), 1.1f)
        canvas.drawCircle(cx, cy, r * 0.78f, hl)
        canvas.restore()

        // A couple of tiny sparkles above the sun.
        val spark = ArtBrush.fill(ArtBrush.alpha(NextBreakArtStyle.CREAM, 200))
        canvas.drawCircle(cx - r * 0.95f, cy - r * 0.72f, 1.0f, spark)
        canvas.drawCircle(cx - r * 1.25f, cy - r * 0.18f, 0.75f, spark)
        canvas.restore()
    }

    // ── Card layout (2x2, 3x2, 4x3 ...) ──────────────────────────────────

    private fun paintCard(
        canvas: Canvas,
        model: BreakArtModel,
        cdPresent: Boolean,
        cdSize: Float,
        cdDigitsH: Float,
        cdLabelSize: Float,
        cdLabelBlock: Float,
        bandTop: Float
    ) {
        val narrow = W < 150f
        val m = when {
            tier == ArtCanvasTier.LARGE -> 13f
            narrow -> 8.5f
            else -> 10f
        }
        val top = if (tier == ArtCanvasTier.LARGE) 11f else 7.5f
        val bottom = if (cdPresent) 10f else 7.5f
        val textBottom = if (cdPresent) {
            (H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - cdLabelBlock - 2f).coerceAtLeast(top + 12f)
        } else {
            H - bottom - 4f
        }
        val left = m
        val right = W - m
        val contentW = right - left

        // Meta row: status with sun dot on the left, stale tag or duration on the right.
        val metaSize = when {
            tier == ArtCanvasTier.LARGE -> 9.0f
            narrow -> 7.2f
            else -> 7.8f
        }
        val dotR = if (cdPresent) (metaSize * 0.26f).coerceAtLeast(1.8f) else 2.0f
        val accent = if (model.countdownTargetEpochMillis != null) model.sunAccent else NextBreakArtStyle.BUTTER
        canvas.drawCircle(left + dotR, top + metaSize * 0.42f, dotR, ArtBrush.fill(accent))
        val metaX = left + dotR * 2f + 2.6f

        val staleText = model.staleLabel?.let { if (narrow) "CACHE ALT" else it.uppercase() }
        val durationPaint = txt.paint(metaSize, txt.interBold, NextBreakArtStyle.BUTTER)
        val stalePaint = txt.paint(metaSize - 0.4f, txt.interBold, NextBreakArtStyle.STALE_INK)
        val stalePadH = 4.2f
        val stalePadV = 1.5f
        val staleW = if (staleText != null) txt.width(stalePaint, staleText, 0.3f) + stalePadH * 2f else 0f
        val staleH = if (staleText != null) txt.boxHeight(stalePaint) + stalePadV * 2f else 0f
        val staleLeft = if (staleText != null) right - staleW else right

        val statusPaint = txt.paint(metaSize, txt.interBold, NextBreakArtStyle.CREAM)
        val statusMaxW = (if (staleText != null) staleLeft - 4f else right) - metaX
        txt.fitSize(statusPaint, model.status.uppercase(), statusMaxW.coerceAtLeast(14f), metaSize, 5.8f, tracking = 0.65f)
        txt.draw(canvas, model.status.uppercase(), metaX, top, statusPaint, tracking = 0.65f)

        if (staleText != null) {
            txt.fitSize(stalePaint, staleText, contentW * 0.58f, metaSize - 0.4f, 5.8f, tracking = 0.3f)
            val tagW = txt.width(stalePaint, staleText, 0.3f) + stalePadH * 2f
            val tagLeft = right - tagW
            canvas.drawRect(RectF(tagLeft, top - 1f, right, top - 1f + staleH), ArtBrush.fill(NextBreakArtStyle.STALE_BG))
            txt.draw(canvas, staleText, tagLeft + stalePadH, top - 1f + stalePadV, stalePaint, tracking = 0.3f)
        } else if (model.durationText.isNotBlank()) {
            val durationText = model.durationText.uppercase()
            txt.fitSize(durationPaint, durationText, contentW * 0.46f, metaSize, 6.0f, tracking = 0.35f)
            txt.draw(canvas, durationText, right, top, durationPaint, tracking = 0.35f, align = Paint.Align.RIGHT)
        }
        val metaH = max(metaSize * 0.80f, staleH)

        val bodyTop = top + metaH + (if (tier == ArtCanvasTier.LARGE) 5f else 3.4f)
        val bodyAvail = (textBottom - bodyTop).coerceAtLeast(12f)

        // Big time row: native countdown handles the rest; this is start/end clock time.
        val timeMaxSize = when {
            tier == ArtCanvasTier.LARGE -> if (narrow) 28f else (W * 0.145f).coerceIn(28f, 42f)
            else -> if (narrow) 23.5f else 25f
        }
        val timePaint = txt.paint(timeMaxSize, txt.sgBold, NextBreakArtStyle.CREAM)
        val timeMaxW = contentW * 0.54f
        val timeText = model.timeText
        val hasTime = timeText.isNotBlank() && timeText != "—"
        if (hasTime) {
            txt.fitSize(timePaint, timeText, timeMaxW, timeMaxSize, 12f, tracking = 0.1f)
        }
        val timeW = if (hasTime) txt.width(timePaint, timeText, 0.1f) else 0f
        val timeH = if (hasTime) timePaint.textSize * 0.78f else 0f
        val gapTime = if (hasTime) (contentW * 0.06f).coerceIn(4f, 9f) else 0f
        val leftColW = (contentW - timeW - gapTime).coerceAtLeast(0f)

        val captionSize = if (tier == ArtCanvasTier.LARGE) 8.6f else if (narrow) 7.0f else 7.6f
        val captionPaint = txt.paint(captionSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 215))
        val captionText = model.timeCaption.uppercase()
        val captionFits = captionText.isNotBlank() && leftColW > 12f && run {
            txt.fitSize(captionPaint, captionText, leftColW, captionSize, 5.6f, tracking = 0.55f)
            txt.width(captionPaint, captionText, 0.55f) <= leftColW + 0.5f
        }
        val captionH = if (captionFits) captionPaint.textSize * 0.80f else 0f

        // Duration gets the left column below the caption when stale occupies the meta row.
        val durationLeftSize = if (tier == ArtCanvasTier.LARGE) 11f else if (narrow) 8.6f else 9.4f
        val durationLeftPaint = txt.paint(durationLeftSize, txt.interBold, NextBreakArtStyle.BUTTER)
        val durationLeftText = model.durationText
        val durationLeftFits = staleText != null && durationLeftText.isNotBlank() && leftColW > 12f && run {
            txt.fitSize(durationLeftPaint, durationLeftText, leftColW, durationLeftSize, 6.2f, tracking = 0.2f)
            txt.width(durationLeftPaint, durationLeftText, 0.2f) <= leftColW + 0.5f
        }
        val durationLeftH = if (durationLeftFits) durationLeftPaint.textSize * 0.82f else 0f
        val leftColH = captionH + (if (durationLeftFits) 1.6f + durationLeftH else 0f)
        val timeRowH = max(timeH, leftColH)

        // Secondary text blocks.
        val nextMaxSize = if (tier == ArtCanvasTier.LARGE) 9.8f else if (narrow) 8.0f else 8.4f
        val detailMaxSize = if (tier == ArtCanvasTier.LARGE) 8.8f else if (narrow) 7.2f else 7.6f
        val nextPaint = txt.paint(nextMaxSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 242))
        val nextBlock = buildBlock(nextPaint, model.nextText, contentW, 2, nextMaxSize, 6.2f)
        val detailPaint = txt.paint(detailMaxSize, txt.inter, ArtBrush.alpha(NextBreakArtStyle.CREAM, 186))
        val detailBlock = buildBlock(detailPaint, model.detailText, contentW, 2, detailMaxSize, 5.8f)
        val gapAfterTitle = if (tier == ArtCanvasTier.LARGE) 4.5f else 2.6f
        val gapBetween = if (tier == ArtCanvasTier.LARGE) 3.4f else 2.2f

        // Try with next + detail first, then drop detail if the title would get too small.
        var includeDetail = detailBlock != null
        var titleFit: TitleFit? = null
        for (attempt in 0..2) {
            val nextH = nextBlock?.height ?: 0f
            val detailH = if (includeDetail && detailBlock != null) detailBlock.height else 0f
            val belowH = (if (hasTime) gapAfterTitle + timeRowH else 0f) +
                (if (nextBlock != null) gapBetween + nextH else 0f) +
                (if (includeDetail && detailBlock != null) gapBetween + detailH else 0f)
            val titleAvail = bodyAvail - belowH
            titleFit = chooseTitle(model.title, contentW, titleAvail, titleTierMax())
            if (titleFit != null) break
            if (includeDetail) {
                includeDetail = false
            } else {
                // Last resort: force compact blocks and accept a small title.
                val squeezedNext = nextBlock?.let { it.copy(height = min(it.height, 11f)) }
                if (squeezedNext != nextBlock) {
                    // handled below when drawing; return the fallback fit directly
                }
                break
            }
        }
        val fit = titleFit ?: chooseTitle(model.title, contentW, 18f, titleTierMax().coerceAtMost(15f))
            ?: run {
                // Emergency fallback: keep the complete title, never truncate it.
                val fallbackPaint = txt.paint(8f, txt.serifItalic, NextBreakArtStyle.CREAM)
                val lines = txt.paragraphLines(fallbackPaint, model.title, contentW, 3, 8f, 5.0f, tracking = -0.1f)
                val size = fallbackPaint.textSize
                TitleFit(lines, size, txt.serifItalic, size * 0.90f, size * 0.78f * lines.size.coerceAtLeast(1))
            }
        val waitSqueeze = titleFit == null

        var y = bodyTop
        // Title (Instrument Serif Italic).
        val titlePaint = txt.paint(fit.size, txt.serifItalic, NextBreakArtStyle.CREAM)
        for (line in fit.lines) {
            txt.drawVisualTop(canvas, line, left - 0.4f, y, titlePaint, tracking = -0.1f)
            y += fit.advance
        }
        y -= fit.advance
        y += fit.height
        if (hasTime) {
            y += gapAfterTitle
            val rowTop = y
            txt.drawVisualTop(canvas, timeText, right, rowTop, timePaint, tracking = 0.1f, align = Paint.Align.RIGHT)
            if (captionFits) {
                // When a second line (duration) sits below the caption, centre the whole left
                // stack vertically; otherwise centre the caption alone next to the time.
                val capTop = if (durationLeftFits) {
                    rowTop + (timeRowH - leftColH) / 2f
                } else {
                    rowTop + (timeRowH - captionH) / 2f
                }
                txt.drawVisualTop(canvas, captionText, left, capTop, captionPaint, tracking = 0.55f)
                if (durationLeftFits) {
                    val dTop = capTop + captionH + 1.6f
                    txt.drawVisualTop(canvas, durationLeftText, left, dTop, durationLeftPaint, tracking = 0.2f)
                }
            } else if (durationLeftFits) {
                txt.drawVisualTop(
                    canvas,
                    durationLeftText,
                    left,
                    rowTop + (timeRowH - durationLeftH) / 2f,
                    durationLeftPaint,
                    tracking = 0.2f
                )
            }
            y += timeRowH
        }
        if (nextBlock != null) {
            y += gapBetween
            val drawNext = if (waitSqueeze) nextBlock.copy(height = min(nextBlock.height, bodyAvail - (y - bodyTop)).coerceAtLeast(6f)) else nextBlock
            val end = drawTextBlock(canvas, drawNext, left, y, textBottom)
            y = end
        }
        if (includeDetail && detailBlock != null) {
            if (y + gapBetween + detailBlock.height <= textBottom + 0.4f) {
                y += gapBetween
                drawTextBlock(canvas, detailBlock, left, y, textBottom)
            }
        }
    }

    private data class TitleFit(
        val lines: List<String>,
        val size: Float,
        val typeface: android.graphics.Typeface,
        val advance: Float,
        val height: Float
    )

    private fun titleTierMax(): Float = when {
        tier == ArtCanvasTier.LARGE -> 40f
        W < 150f -> 24.5f
        else -> 27f
    }

    /**
     * Tries a comfortable single-line serif title first (fits the width by size, down to a
     * readable floor), then two hyphenated lines if the name needs them. Returns null when
     * the requested vertical budget is too small; the caller then drops secondary text.
     */
    private fun chooseTitle(title: String, maxW: Float, availH: Float, preferredMax: Float): TitleFit? {
        if (availH < 8f) return null
        val maxLinesDefault = if (availH >= 19f) 2 else 1
        val idealMin = if (tier == ArtCanvasTier.LARGE) 15f else 11.5f
        val probe = txt.paint(preferredMax, txt.serifItalic, NextBreakArtStyle.CREAM)
        txt.fitSize(probe, title, maxW, preferredMax, 6.5f, tracking = -0.1f)
        val oneLineSize = probe.textSize
        val oneLineFitsWidth = txt.width(probe, title, -0.1f) <= maxW + 0.5f
        if (oneLineFitsWidth && oneLineSize >= idealMin && oneLineSize * 0.78f <= availH) {
            return TitleFit(listOf(title), oneLineSize, txt.serifItalic, oneLineSize * 0.90f, oneLineSize * 0.78f)
        }
        if (maxLinesDefault == 1 || availH < 8.0f * 1.55f) {
            val size = min(preferredMax, availH / 0.78f).coerceAtLeast(6.0f)
            probe.textSize = size
            val lines = txt.paragraphLines(probe, title, maxW, 1, size, 6.0f, tracking = -0.1f)
            val actual = probe.textSize
            return TitleFit(lines, actual, txt.serifItalic, actual * 0.90f, actual * 0.78f)
        }
        val maxByHeight = (availH / 1.62f).coerceAtLeast(7.0f)
        val startSize = min(preferredMax, maxByHeight)
        val twoPaint = txt.paint(startSize, txt.serifItalic, NextBreakArtStyle.CREAM)
        val lines = txt.paragraphLines(twoPaint, title, maxW, 2, startSize, 7.0f, tracking = -0.1f)
        val actual = twoPaint.textSize
        val advance = actual * 0.90f
        val height = (lines.size - 1) * advance + actual * 0.78f
        if (height > availH + 0.6f) {
            val factor = (availH / height).coerceAtLeast(0.55f)
            val shrunk = actual * factor
            val h2 = (lines.size - 1) * shrunk * 0.90f + shrunk * 0.78f
            return TitleFit(lines, shrunk, txt.serifItalic, shrunk * 0.90f, h2)
        }
        return TitleFit(lines, actual, txt.serifItalic, advance, height)
    }

    private fun buildBlock(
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
        val advance = size * 1.26f
        val height = (lines.size - 1) * advance + size * 0.82f
        return Block(paint, lines, advance, height)
    }

    private fun drawTextBlock(canvas: Canvas, block: Block, x: Float, top: Float, maxBottom: Float): Float {
        var y = top
        val size = block.size
        val advance = if (block.lines.size > 1) {
            min(block.advance, ((maxBottom - top - size * 0.82f) / (block.lines.size - 1)).coerceAtLeast(size * 0.95f))
        } else block.advance
        for (line in block.lines) {
            txt.drawVisualTop(canvas, line, x, y, block.paint, tracking = 0.08f)
            y += advance
        }
        return top + (block.lines.size - 1) * advance + size * 0.82f
    }

    // ── Micro: 2x1 strip ─────────────────────────────────────────────────

    private fun paintMicro(
        canvas: Canvas,
        model: BreakArtModel,
        cdPresent: Boolean,
        cdSize: Float,
        cdDigitsH: Float,
        cdLabelSize: Float
    ) {
        val m = 8f
        val top = 5.5f
        val bottom = 5.5f
        val left = m
        val right = W - m
        val contentW = right - left

        val staleText = model.staleLabel?.let { "CACHE ALT" }
        val metaSize = 6.8f
        val dotR = 1.9f
        canvas.drawCircle(left + dotR, top + metaSize * 0.40f, dotR, ArtBrush.fill(model.sunAccent))
        val statusPaint = txt.paint(metaSize, txt.interBold, NextBreakArtStyle.CREAM)
        val stalePaint = txt.paint(metaSize - 0.3f, txt.interBold, NextBreakArtStyle.STALE_INK)
        val stalePadH = 3.6f
        val stalePadV = 1.2f
        val staleW = if (staleText != null) txt.width(stalePaint, staleText, 0.3f) + stalePadH * 2f else 0f
        val staleH = if (staleText != null) txt.boxHeight(stalePaint) + stalePadV * 2f else 0f
        val staleLeft = if (staleText != null) right - staleW else right
        val statusX = left + dotR * 2f + 2.2f
        txt.fitSize(statusPaint, model.status.uppercase(), (if (staleText != null) staleLeft - 3f else W * 0.56f) - statusX, metaSize, 5.4f, tracking = 0.5f)
        txt.draw(canvas, model.status.uppercase(), statusX, top, statusPaint, tracking = 0.5f)

        if (staleText != null) {
            canvas.drawRect(RectF(staleLeft, top - 0.8f, right, top - 0.8f + staleH), ArtBrush.fill(NextBreakArtStyle.STALE_BG))
            txt.draw(canvas, staleText, staleLeft + stalePadH, top - 0.8f + stalePadV, stalePaint, tracking = 0.3f)
        } else {
            val rightText = model.timeText.ifBlank { model.durationText }
            if (rightText.isNotBlank()) {
                val rightPaint = txt.paint(8.0f, txt.interBold, NextBreakArtStyle.BUTTER)
                txt.fitSize(rightPaint, rightText, contentW * 0.42f, 8.0f, 6.0f, tracking = 0.15f)
                txt.draw(canvas, rightText, right, top - 0.5f, rightPaint, tracking = 0.15f, align = Paint.Align.RIGHT)
            }
        }
        val metaH = max(metaSize * 0.80f, staleH)

        val titleTop = top + metaH + 2.2f
        val cdBandTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - BreakArtStyle.countdownLabelBlockDp(cdSize, tier) - 1.5f
        val maxTitleBottom = if (cdPresent) cdBandTop - 0.8f else H - bottom - 13f
        val titleAvail = (maxTitleBottom - titleTop).coerceAtLeast(6f)

        // One complete serif title line; falls back to a fitted smaller line instead of clipping.
        val titleMax = if (tier == ArtCanvasTier.MICRO) 16.0f else 16.0f
        val titlePaint = txt.paint(titleMax, txt.serifItalic, NextBreakArtStyle.CREAM)
        val oneH = titleAvail.coerceAtMost(13.5f)
        val oneSize = min(titleMax, oneH / 0.78f).coerceAtLeast(7.5f)
        txt.fitSize(titlePaint, model.title, contentW, oneSize, 7.2f, tracking = -0.1f)
        val titleFitsOne = txt.width(titlePaint, model.title, -0.1f) <= contentW + 0.5f
        if (titleFitsOne) {
            txt.drawVisualTop(canvas, model.title, left - 0.3f, titleTop, titlePaint, tracking = -0.1f)
        } else {
            val twoSize = min(titleMax, (titleAvail / 1.62f).coerceAtLeast(7.0f))
            titlePaint.textSize = twoSize
            val lines = txt.paragraphLines(titlePaint, model.title, contentW, 2, twoSize, 6.6f, tracking = -0.1f)
            var y = titleTop
            for (line in lines) {
                txt.drawVisualTop(canvas, line, left - 0.3f, y, titlePaint, tracking = -0.1f)
                y += titlePaint.textSize * 0.90f
            }
        }

        if (!cdPresent && model.nextText.isNotBlank()) {
            val nextTop = titleTop + (if (titleFitsOne) titlePaint.textSize * 0.78f else titleAvail) + 1.5f
            val nextBottom = H - bottom - 12f
            if (nextBottom - nextTop >= 5.5f) {
                val nextPaint = txt.paint(7.0f, txt.inter, ArtBrush.alpha(NextBreakArtStyle.CREAM, 225))
                val nextLines = txt.paragraphLines(nextPaint, model.nextText, contentW, 1, 7.0f, 5.4f)
                if (nextLines.isNotEmpty()) {
                    txt.drawVisualTop(canvas, nextLines[0], left, nextTop, nextPaint, tracking = 0.05f)
                }
            }
        }
    }
}
