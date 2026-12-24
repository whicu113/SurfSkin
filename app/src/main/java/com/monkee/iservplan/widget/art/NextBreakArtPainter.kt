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

object NextBreakArtStyle {
    const val DEEP = 0xFF0B3A36.toInt()
    const val DEEP_2 = 0xFF14574E.toInt()
    const val CREAM = 0xFFFFF4DA.toInt()
    const val BUTTER = 0xFFFFD66B.toInt()
    const val CORAL = 0xFFFF7A4D.toInt()
    const val STALE_BG = 0xFFFFD66B.toInt()
    const val STALE_INK = 0xFF102E2B.toInt()
}

/**
 * "Pausen-Sonne": a retro poster in deep teal with a striped rising sun in the
 * bottom-right corner and Instrument Serif Italic title type.
 *
 * Layout rule: exactly ONE large number per card. While a countdown runs, that number
 * is the native Chronometer at bottom-left (label "NOCH"/"IN" above it); the duration
 * sits small next to it ("DAUER 125 MIN.") and the end/start time is a small caption
 * ("BIS 12:15"). Without a countdown the next break time is the single large number,
 * with its caption above and the duration small beside it. An optional user photo
 * replaces the teal sky as a tinted background.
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

    private data class TitleFit(
        val lines: List<String>,
        val size: Float,
        val advance: Float,
        val height: Float
    )

    fun paint(
        canvas: Canvas,
        model: BreakArtModel,
        previewCountdownText: String? = null,
        photo: Bitmap? = null
    ) {
        ArtBrush.clipRounded(canvas, W, H) {
            paintBackground(canvas, photo)
            val cdPresent = model.countdownTargetEpochMillis != null
            val cdSize = BreakArtStyle.countdownSizeDp(W, tier)
            val cdDigitsH = cdSize * 1.12f
            val cdLabelSize = BreakArtStyle.countdownLabelSizeDp(tier)
            val cdLabelBlock = BreakArtStyle.countdownLabelBlockDp(cdSize, tier)
            val cdRight = BreakArtStyle.CD_MARGIN_START + BreakArtStyle.countdownDigitsWidth(cdSize)
            val bandTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - cdLabelBlock
            val sunTop = when {
                tier == ArtCanvasTier.MICRO -> if (cdPresent) H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH * 0.9f else H - 13f
                cdPresent -> bandTop - 1.5f
                else -> H - 13f
            }
            val sunLeft = if (cdPresent) cdRight + 5f else W * 0.56f
            drawRisingSun(canvas, model, sunTop, sunLeft)

            when (tier) {
                ArtCanvasTier.MICRO -> paintMicro(canvas, model, cdPresent, cdSize, cdDigitsH, cdLabelSize)
                ArtCanvasTier.COMPACT, ArtCanvasTier.LARGE -> paintCard(
                    canvas, model, cdPresent, cdSize, cdDigitsH, cdLabelSize, cdLabelBlock, bandTop, cdRight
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

    private fun paintBackground(canvas: Canvas, photo: Bitmap?) {
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H)
            ArtPhotoLayer.drawVerticalScrim(
                canvas, W, H,
                topColor = NextBreakArtStyle.DEEP,
                bottomColor = NextBreakArtStyle.DEEP_2,
                topAlpha = 168,
                bottomAlpha = 204
            )
        } else {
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
        }
        val wave = ArtBrush.stroke(ArtBrush.alpha(NextBreakArtStyle.CREAM, if (photo != null) 46 else 34), 1f)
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
        bandTop: Float,
        cdRight: Float
    ) {
        val large = tier == ArtCanvasTier.LARGE
        val narrow = W < 150f
        val m = when {
            large -> 13f
            narrow -> 8.5f
            else -> 10f
        }
        val top = if (large) 11f else 7.5f
        val bottom = if (large) 10f else 7.5f
        val left = m
        val right = W - m
        val contentW = right - left

        // Meta row: status with sun dot on the left, stale tag on the right.
        val metaSize = when {
            large -> 9.0f
            narrow -> 7.2f
            else -> 7.8f
        }
        val dotR = (metaSize * 0.26f).coerceAtLeast(1.8f)
        val accent = if (cdPresent) model.sunAccent else NextBreakArtStyle.BUTTER
        canvas.drawCircle(left + dotR, top + metaSize * 0.42f, dotR, ArtBrush.fill(accent))
        val metaX = left + dotR * 2f + 2.6f

        val staleText = model.staleLabel?.let { if (narrow) "CACHE ALT" else it.uppercase() }
        val stalePaint = txt.paint(metaSize - 0.4f, txt.interBold, NextBreakArtStyle.STALE_INK)
        val stalePadH = 4.2f
        val stalePadV = 1.5f
        var staleW = 0f
        var staleH = 0f
        if (staleText != null) {
            txt.fitSize(stalePaint, staleText, contentW * 0.58f, metaSize - 0.4f, 5.8f, tracking = 0.3f)
            staleW = txt.width(stalePaint, staleText, 0.3f) + stalePadH * 2f
            staleH = txt.boxHeight(stalePaint) + stalePadV * 2f
        }
        val statusPaint = txt.paint(metaSize, txt.interBold, NextBreakArtStyle.CREAM)
        val statusMaxW = ((if (staleText != null) right - staleW - 4f else right) - metaX).coerceAtLeast(14f)
        txt.fitSize(statusPaint, model.status.uppercase(), statusMaxW, metaSize, 5.8f, tracking = 0.65f)
        txt.draw(canvas, model.status.uppercase(), metaX, top, statusPaint, tracking = 0.65f)
        if (staleText != null) {
            val tagLeft = right - staleW
            canvas.drawRect(RectF(tagLeft, top - 1f, right, top - 1f + staleH), ArtBrush.fill(NextBreakArtStyle.STALE_BG))
            txt.draw(canvas, staleText, tagLeft + stalePadH, top - 1f + stalePadV, stalePaint, tracking = 0.3f)
        }
        val metaH = max(metaSize * 0.80f, staleH)
        var y = top + metaH + (if (large) 5f else 3.4f)

        val hasClock = isClockTime(model.timeText)
        val durationText = model.durationText.trim().let { if (it.isBlank()) "" else it.uppercase() }
        val timeLine = listOf(model.timeCaption.trim().uppercase(), model.timeText.trim())
            .filter { it.isNotBlank() && it != "—" }
            .joinToString(" ")

        // Side stack next to the native Chronometer: duration small, labelled, plus the end/start time.
        val sideX = cdRight + (if (large) 8f else 5.5f)
        val sideW = (right - sideX).coerceAtLeast(0f)
        val sideDuration = cdPresent && durationText.isNotBlank() && sideW >= 34f
        val narrowLine = cdPresent && (durationText.isNotBlank() || timeLine.isNotBlank()) && !sideDuration

        val narrowReserve = if (narrowLine) 10.5f else 0f
        val contentBottom = when {
            cdPresent -> (bandTop - 1.5f - narrowReserve).coerceAtLeast(y + 10f)
            else -> H - bottom - 4f
        }

        // Bottom hero block without countdown: the next break time is the one large number,
        // with its caption above and the duration small beside it.
        val heroTimeSize = when {
            large -> 34f
            narrow -> 25f
            else -> 28f
        }
        val durationValueSize = if (large) 12f else if (narrow) 9.2f else 10.2f
        val durationLabelSize = if (large) 7.2f else 6.4f
        val heroCaptionSize = if (large) 8.8f else if (narrow) 7.4f else 8.0f
        val heroCaption = model.timeCaption.trim().uppercase()
        var bottomBlockTop = contentBottom
        if (!cdPresent && hasClock) {
            val timePaint = txt.paint(heroTimeSize, txt.sgBold, NextBreakArtStyle.CREAM)
            val durValuePaint = txt.paint(durationValueSize, txt.interBold, NextBreakArtStyle.BUTTER)
            val durLabelPaint = txt.paint(durationLabelSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 190))
            val durValueW = if (durationText.isNotBlank()) txt.width(durValuePaint, durationText, 0.2f) else 0f
            val durLabelW = if (durationText.isNotBlank()) txt.width(durLabelPaint, "DAUER", 0.6f) else 0f
            val durW = max(durValueW, durLabelW)
            val durGap = if (durationText.isNotBlank()) (if (large) 8f else 5f) else 0f
            txt.fitSize(timePaint, model.timeText.trim(), (contentW - durW - durGap).coerceAtLeast(24f), heroTimeSize, 12f, tracking = 0.1f)
            val timeH = timePaint.textSize * 0.80f
            val durH = if (durationText.isNotBlank()) durLabelPaint.textSize * 0.82f + 1.4f + durValuePaint.textSize * 0.82f else 0f
            val capH = if (heroCaption.isNotBlank()) heroCaptionSize * 0.82f + 2.2f else 0f
            bottomBlockTop = (contentBottom - (capH + max(timeH, durH))).coerceAtLeast(y)
        }
        // Without a clock time (holiday / no plan) no large number exists; the title carries the card.

        // Content stack above the hero band: title, then optional next/detail lines.
        val titleMax = when {
            large -> 22f
            narrow -> 15.5f
            else -> 17f
        }
        val nextSize = if (large) 9.6f else if (narrow) 7.8f else 8.4f
        val detailSize = if (large) 8.6f else if (narrow) 7.0f else 7.5f
        val nextBlock = buildBlock(
            txt.paint(nextSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 238)),
            model.nextText, contentW, 2, nextSize, 6.2f
        )
        val detailBlock = buildBlock(
            txt.paint(detailSize, txt.inter, ArtBrush.alpha(NextBreakArtStyle.CREAM, 186)),
            model.detailText, contentW, 2, detailSize, 5.8f
        )
        val gapTitleNext = if (large) 5.6f else 4.2f
        val gapNextDetail = if (large) 3.0f else 2.0f
        val availH = (bottomBlockTop - y).coerceAtLeast(8f)

        var includeDetail = detailBlock != null
        var includeNext = nextBlock != null
        var fit: TitleFit? = null
        for (attempt in 0..3) {
            val below = (if (includeNext && nextBlock != null) gapTitleNext + nextBlock.height else 0f) +
                (if (includeDetail && detailBlock != null) gapNextDetail + detailBlock.height else 0f)
            val titleBudget = availH - below
            fit = if (!hasClock && !cdPresent) {
                // Title is the hero when there is no number at all.
                fitBigTitle(model.title, contentW, availH, if (large) 26f else 19f)
            } else {
                chooseTitle(model.title, contentW, titleBudget, titleMax)
            }
            if (fit != null) break
            if (includeDetail) {
                includeDetail = false
            } else if (includeNext) {
                includeNext = false
            } else {
                break
            }
        }
        val finalFit = fit ?: forceTitle(model.title, contentW, availH, titleMax)
        val titlePaint = txt.paint(finalFit.size, txt.serifItalic, NextBreakArtStyle.CREAM)
        val titleStart = y
        for (line in finalFit.lines) {
            txt.drawVisualTop(canvas, line, left - 0.4f, y, titlePaint, tracking = -0.1f)
            y += finalFit.advance
        }
        y = titleStart + (finalFit.lines.size - 1) * finalFit.advance + inkHeight(titlePaint, finalFit.lines)
        if (includeNext && nextBlock != null && y + gapTitleNext + nextBlock.height <= bottomBlockTop + 0.4f) {
            y += gapTitleNext
            val end = drawTextBlock(canvas, nextBlock, left, y, bottomBlockTop)
            y = end
            if (includeDetail && detailBlock != null && y + gapNextDetail + detailBlock.height <= bottomBlockTop + 0.4f) {
                y += gapNextDetail
                drawTextBlock(canvas, detailBlock, left, y, bottomBlockTop)
            }
        } else if (includeDetail && detailBlock != null && y + gapTitleNext + detailBlock.height <= bottomBlockTop + 0.4f) {
            drawTextBlock(canvas, detailBlock, left, y + gapTitleNext, bottomBlockTop)
        }

        if (cdPresent) {
            if (sideDuration) {
                val durLabelPaint = txt.paint(durationLabelSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 190))
                val durValuePaint = txt.paint(durationValueSize, txt.interBold, NextBreakArtStyle.BUTTER)
                val digitsTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH
                val blockH = durLabelPaint.textSize * 0.82f + 1.6f + durValuePaint.textSize * 0.82f +
                    (if (timeLine.isNotBlank()) 2.6f + heroCaptionSize * 0.80f else 0f)
                var sy = digitsTop + ((cdDigitsH - blockH) / 2f).coerceAtLeast(0f)
                txt.fitSize(durValuePaint, durationText, sideW, durationValueSize, 7.4f, tracking = 0.2f)
                txt.drawVisualTop(canvas, "DAUER", sideX, sy, durLabelPaint, tracking = 0.6f)
                sy += durLabelPaint.textSize * 0.82f + 1.6f
                txt.drawVisualTop(canvas, durationText, sideX, sy, durValuePaint, tracking = 0.2f)
                sy += durValuePaint.textSize * 0.82f
                if (timeLine.isNotBlank()) {
                    sy += 2.6f
                    val timePaintSmall = txt.paint(heroCaptionSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 215))
                    txt.fitSize(timePaintSmall, timeLine, sideW, heroCaptionSize, 5.8f, tracking = 0.45f)
                    txt.drawVisualTop(canvas, timeLine, sideX, sy, timePaintSmall, tracking = 0.45f)
                }
            }
            if (narrowLine) {
                val linePaint = txt.paint(6.9f, txt.interBold, NextBreakArtStyle.BUTTER)
                val lineY = bandTop - 9.6f
                val rightTimePaint = txt.paint(6.7f, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 215))
                val leftText = if (durationText.isNotBlank()) "DAUER $durationText" else ""
                val rightText = timeLine
                val rightW = if (rightText.isNotBlank()) {
                    txt.fitSize(rightTimePaint, rightText, contentW * 0.5f, 6.7f, 5.4f, tracking = 0.35f)
                    txt.width(rightTimePaint, rightText, 0.35f)
                } else 0f
                val leftMax = (contentW - rightW - 4f).coerceAtLeast(16f)
                if (leftText.isNotBlank()) {
                    txt.fitSize(linePaint, leftText, leftMax, 6.9f, 5.6f, tracking = 0.25f)
                    txt.drawVisualTop(canvas, leftText, left, lineY, linePaint, tracking = 0.25f)
                }
                if (rightText.isNotBlank()) {
                    txt.drawVisualTop(canvas, rightText, right, lineY, rightTimePaint, tracking = 0.35f, align = Paint.Align.RIGHT)
                }
            }
        } else if (hasClock) {
            // Bottom hero: caption above, the ONE large time, duration small beside it.
            val timePaint = txt.paint(heroTimeSize, txt.sgBold, NextBreakArtStyle.CREAM)
            val durValuePaint = txt.paint(durationValueSize, txt.interBold, NextBreakArtStyle.BUTTER)
            val durLabelPaint = txt.paint(durationLabelSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 190))
            val durValueW = if (durationText.isNotBlank()) txt.width(durValuePaint, durationText, 0.2f) else 0f
            val durLabelW = if (durationText.isNotBlank()) txt.width(durLabelPaint, "DAUER", 0.6f) else 0f
            val durW = max(durValueW, durLabelW)
            val durGap = if (durationText.isNotBlank()) (if (large) 8f else 5f) else 0f
            txt.fitSize(timePaint, model.timeText.trim(), (contentW - durW - durGap).coerceAtLeast(24f), heroTimeSize, 12f, tracking = 0.1f)
            val heroTimeW = txt.width(timePaint, model.timeText.trim(), 0.1f)
            val timeH = timePaint.textSize * 0.80f
            val durH = if (durationText.isNotBlank()) durLabelPaint.textSize * 0.82f + 1.4f + durValuePaint.textSize * 0.82f else 0f
            val capH = if (heroCaption.isNotBlank()) heroCaptionSize * 0.82f + 2.2f else 0f
            val blockTop = contentBottom - (capH + max(timeH, durH))
            var hy = blockTop
            if (heroCaption.isNotBlank()) {
                val capPaint = txt.paint(heroCaptionSize, txt.interBold, ArtBrush.alpha(NextBreakArtStyle.CREAM, 205))
                txt.fitSize(capPaint, heroCaption, contentW, heroCaptionSize, 6.0f, tracking = 0.6f)
                txt.drawVisualTop(canvas, heroCaption, left, hy, capPaint, tracking = 0.6f)
                hy += heroCaptionSize * 0.82f + 2.2f
            }
            val rowMid = hy + max(timeH, durH) / 2f
            txt.drawVisualTop(canvas, model.timeText.trim(), left - 0.4f, hy + (max(timeH, durH) - timeH) / 2f, timePaint, tracking = 0.1f)
            if (durationText.isNotBlank()) {
                txt.fitSize(durValuePaint, durationText, (right - (left + heroTimeW + durGap)).coerceAtLeast(20f), durationValueSize, 7.2f, tracking = 0.2f)
                val dx = left + heroTimeW + durGap
                val dh = durLabelPaint.textSize * 0.82f + 1.4f + durValuePaint.textSize * 0.82f
                var dy = rowMid - dh / 2f
                txt.drawVisualTop(canvas, "DAUER", dx, dy, durLabelPaint, tracking = 0.6f)
                dy += durLabelPaint.textSize * 0.82f + 1.4f
                txt.drawVisualTop(canvas, durationText, dx, dy, durValuePaint, tracking = 0.2f)
            }
        }
    }

    private fun isClockTime(raw: String): Boolean =
        Regex("^([01]?\\d|2[0-3]):[0-5]\\d$").matches(raw.trim())

    private fun inkHeight(paint: Paint, lines: List<String>): Float {
        if (lines.isEmpty()) return 0f
        return lines.maxOf { txt.glyphHeight(paint, it) }.coerceAtLeast(paint.textSize * 0.55f)
    }

    /** Builds a title fit whose height uses real glyph ink, so descenders never hit the next line. */
    private fun titleFit(paint: Paint, lines: List<String>, size: Float): TitleFit {
        paint.textSize = size
        val advance = size * 0.90f
        val height = (lines.size - 1) * advance + inkHeight(paint, lines)
        return TitleFit(lines, size, advance, height)
    }

    private fun fitBigTitle(title: String, maxW: Float, availH: Float, maxSize: Float): TitleFit? {
        if (availH < 9f) return null
        val paint = txt.paint(maxSize, txt.serifItalic, NextBreakArtStyle.CREAM)
        val lines = txt.paragraphLines(paint, title, maxW, 2, maxSize, 8.0f, tracking = -0.1f)
        val fit = titleFit(paint, lines, paint.textSize)
        if (fit.height > availH + 0.6f) return null
        return fit
    }

    private fun chooseTitle(title: String, maxW: Float, availH: Float, preferredMax: Float): TitleFit? {
        if (availH < 8f) return null
        val maxLinesDefault = if (availH >= 19f) 2 else 1
        val idealMin = if (tier == ArtCanvasTier.LARGE) 15f else 11.5f
        val probe = txt.paint(preferredMax, txt.serifItalic, NextBreakArtStyle.CREAM)
        txt.fitSize(probe, title, maxW, preferredMax, 6.5f, tracking = -0.1f)
        val oneLineSize = probe.textSize
        val oneLineFitsWidth = txt.width(probe, title, -0.1f) <= maxW + 0.5f
        if (oneLineFitsWidth && oneLineSize >= idealMin) {
            val fit = titleFit(probe, listOf(title), oneLineSize)
            if (fit.height <= availH) return fit
        }
        if (maxLinesDefault == 1 || availH < 8.0f * 1.55f) {
            val size = min(preferredMax, availH / 0.78f).coerceAtLeast(6.0f)
            probe.textSize = size
            val lines = txt.paragraphLines(probe, title, maxW, 1, size, 6.0f, tracking = -0.1f)
            return titleFit(probe, lines, probe.textSize)
        }
        val twoPaint = txt.paint(min(preferredMax, availH.coerceAtLeast(12f)), txt.serifItalic, NextBreakArtStyle.CREAM)
        val lines = txt.paragraphLines(twoPaint, title, maxW, 2, twoPaint.textSize, 7.0f, tracking = -0.1f)
        val fit = titleFit(twoPaint, lines, twoPaint.textSize)
        if (fit.height > availH + 0.6f) {
            val factor = (availH / fit.height).coerceAtLeast(0.55f)
            return titleFit(twoPaint, lines, fit.size * factor)
        }
        return fit
    }

    private fun forceTitle(title: String, maxW: Float, availH: Float, preferredMax: Float): TitleFit {
        val budget = availH.coerceAtLeast(9f)
        val size = min(preferredMax, budget / 0.80f).coerceAtLeast(6f)
        val paint = txt.paint(size, txt.serifItalic, NextBreakArtStyle.CREAM)
        val wrapped = txt.paragraphLines(paint, title, maxW, 2, size, 5.5f, tracking = -0.1f)
        val fit = titleFit(paint, wrapped, paint.textSize)
        if (fit.height > budget + 0.5f) {
            return titleFit(paint, wrapped, fit.size * (budget / fit.height).coerceAtLeast(0.5f))
        }
        return fit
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
            val rightText = listOf(model.timeCaption.trim(), model.timeText.trim())
                .filter { it.isNotBlank() && it != "—" }
                .joinToString(" ")
                .ifBlank { model.durationText.trim() }
            if (rightText.isNotBlank()) {
                val rightPaint = txt.paint(7.6f, txt.interBold, NextBreakArtStyle.BUTTER)
                txt.fitSize(rightPaint, rightText, contentW * 0.46f, 7.6f, 5.8f, tracking = 0.15f)
                txt.draw(canvas, rightText, right, top - 0.5f, rightPaint, tracking = 0.15f, align = Paint.Align.RIGHT)
            }
        }
        val metaH = max(metaSize * 0.80f, staleH)

        val titleTop = top + metaH + 2.2f
        val cdBandTop = H - BreakArtStyle.CD_MARGIN_BOTTOM - cdDigitsH - BreakArtStyle.countdownLabelBlockDp(cdSize, tier) - 1.5f
        val maxTitleBottom = if (cdPresent) cdBandTop - 0.8f else H - bottom - 13f
        val titleAvail = (maxTitleBottom - titleTop).coerceAtLeast(6f)

        // One complete serif title line; falls back to a fitted smaller line instead of clipping.
        val titleMax = 16.0f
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

        if (!cdPresent) {
            // Small duration label in the free strip when there is no chronometer.
            val dur = model.durationText.trim()
            if (dur.isNotBlank()) {
                val durPaint = txt.paint(6.8f, txt.interBold, NextBreakArtStyle.BUTTER)
                val text = "DAUER ${dur.uppercase()}"
                txt.fitSize(durPaint, text, contentW, 6.8f, 5.4f, tracking = 0.25f)
                txt.drawVisualTop(canvas, text, left, H - bottom - 6.4f, durPaint, tracking = 0.25f)
            }
        }
    }
}
