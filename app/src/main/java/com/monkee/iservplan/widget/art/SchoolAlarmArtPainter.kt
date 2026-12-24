package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Redesigned "Schulwecker Art": the wake time is the single focal element in every style.
 *
 *  - Cover: night-blue dawn sky (or the user's photo with a strong scrim), huge Unbounded time.
 *  - Poster: flat signal yellow, Anton time, black footer band, never uses a photo.
 *  - Editorial: warm paper, mounted framed picture (photo or sunrise print), Fraunces time.
 *
 * 1x1 shows only the time, huge and centred (the current style font also runs here), with the
 * small amber warning triangle for problems. OFF and PROBLEM are completely grey; the amber
 * warning triangle is the only colour that survives. "Cache alt" never appears.
 */
class SchoolAlarmArtPainter(
    context: Context,
    private val W: Float,
    private val H: Float,
    private val tier: ArtCanvasTier
) {
    private val txt = ArtText(context)
    private var colored: Boolean = true

    companion object {
        private const val ONE_BY_ONE_MAX_WIDTH_DP = 100f
        private const val HERO_REF = "07:25"

        private val COVER_SKY_TOP = 0xFF070A1E.toInt()
        private val COVER_SKY_MID = 0xFF141B53.toInt()
        private val COVER_SKY_LOW = 0xFF30297C.toInt()
        private val COVER_SUN_IN = 0xFFFFD06F.toInt()
        private val COVER_SUN_OUT = 0xFFFF7458.toInt()
        private val COVER_RING = 0xFFFFF3D8.toInt()
        private val COVER_HERO = 0xFFFFF6E0.toInt()
        private val COVER_TEXT = 0xFFFFF6E0.toInt()
        private val COVER_ACCENT = 0xFFFFE08A.toInt()
        private val COVER_MUTED = 0xFFECE0CD.toInt()
        private val COVER_GLOW = 0xFFFF9C58.toInt()

        private val COVER_ONE_TOP = 0xFF0A1136.toInt()
        private val COVER_ONE_MID = 0xFF132262.toInt()
        private val COVER_ONE_LOW = 0xFF223A9E.toInt()

        private val POSTER_YELLOW = 0xFFF6C63D.toInt()
        private val POSTER_INK = 0xFF0D0D0F.toInt()
        private val POSTER_CREAM = 0xFFFFF6E0.toInt()
        private val POSTER_OFF_BG = 0xFFD9D9D9.toInt()
        private val POSTER_OFF_INK = 0xFF3F3F3F.toInt()
        private val POSTER_OFF_LINE1 = 0xFFE3E3E3.toInt()
        private val POSTER_OFF_SUB = 0xFFD0D0D0.toInt()

        private val EDIT_PAPER_TOP = 0xFFF8F3E9.toInt()
        private val EDIT_PAPER_BOTTOM = 0xFFEDE3CF.toInt()
        private val EDIT_INK = 0xFF181920.toInt()
        private val EDIT_HERO = 0xFF1B2C7D.toInt()
        private val EDIT_ONE_HERO = 0xFF1A2A7A.toInt()
        private val EDIT_ACCENT = 0xFF1F3BFF.toInt()
        private val EDIT_MAT = 0xFFFCF9F3.toInt()
        private val EDIT_BORDER = 0xFF232326.toInt()

        private val WARN_AMBER = 0xFFF6B83A.toInt()
        private val WARN_INK = 0xFF1A1816.toInt()

        private val PHOTO_LIGHT_TIME = 0xFFFFF7E6.toInt()
        private val COVER_PHOTO_VEIL = 0xFF080C24.toInt()
        private val EDIT_PHOTO_VEIL = 0xFF261B18.toInt()
    }

    fun paint(canvas: Canvas, model: AlarmArtModel, photo: Bitmap? = null) {
        colored = model.state == AlarmArtState.ON
        // Poster ignores photos in every size, as agreed.
        val effectivePhoto = if (model.style == ArtStyle.POSTER) null else photo
        ArtBrush.clipRounded(canvas, W, H) {
            when {
                W < ONE_BY_ONE_MAX_WIDTH_DP -> paintOneByOne(canvas, model, effectivePhoto)
                tier == ArtCanvasTier.MICRO -> paintMicro(canvas, model, effectivePhoto)
                else -> when (model.style) {
                    ArtStyle.COVER -> paintCover(canvas, model, effectivePhoto)
                    ArtStyle.POSTER -> paintPoster(canvas, model)
                    ArtStyle.EDITORIAL -> paintEditorial(canvas, model, effectivePhoto)
                }
            }
        }
    }

    /** OFF and PROBLEM render in greyscale; only the amber warning triangle keeps its colour. */
    private fun c(color: Int): Int = if (colored) color else ArtColors.grayscale(color)

    private fun alpha(color: Int, a: Int): Int =
        Color.argb(a.coerceIn(0, 255), Color.red(color), Color.green(color), Color.blue(color))

    private fun fill(color: Int): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }

    private fun clamp(value: Float, low: Float, high: Float): Float = value.coerceIn(low, high)

    // ── 1x1: only the wake time ──────────────────────────────────────────

    private fun paintOneByOne(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        when (model.style) {
            ArtStyle.COVER -> paintCoverOneByOne(canvas, model, photo)
            ArtStyle.POSTER -> paintPosterOneByOne(canvas, model)
            ArtStyle.EDITORIAL -> paintEditorialOneByOne(canvas, model, photo)
        }
    }

    private fun paintCoverOneByOne(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            drawVerticalVeil(canvas, W, H, c(COVER_PHOTO_VEIL), 176, 164, 216, 0.50f)
            ArtBrush.grain(canvas, W, H, 41L, light = true, count = grainCount(70, 180))
        } else {
            val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, W, H,
                    intArrayOf(c(COVER_ONE_TOP), c(COVER_ONE_MID), c(COVER_ONE_LOW)),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, H, bg)
            val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(
                    W * 0.72f, H * 0.83f, max(W, H) * 0.70f,
                    intArrayOf(alpha(c(COVER_GLOW), if (colored) 58 else 28), Color.TRANSPARENT),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, H, glow)
            ArtBrush.grain(canvas, W, H, 11L, light = true, count = grainCount(70, 160))
        }
        val paint = txt.paint(
            10f,
            txt.unbounded,
            if (photo != null) c(PHOTO_LIGHT_TIME) else c(COVER_ACCENT)
        )
        if (photo != null) applyHeroShadow(paint, min(W, H))
        fitHeroToBox(paint, model.wakeTime, W * 0.775f, H * 0.335f)
        drawCenteredVisual(canvas, model.wakeTime, paint, W / 2f, H / 2f)
        if (model.state == AlarmArtState.PROBLEM) drawOneByOneWarning(canvas)
    }

    private fun paintPosterOneByOne(canvas: Canvas, model: AlarmArtModel) {
        canvas.drawRect(0f, 0f, W, H, fill(posterBg()))
        ArtBrush.grain(canvas, W, H, 23L, light = true, count = grainCount(70, 160))
        val paint = txt.paint(10f, txt.anton, posterInk())
        fitHeroToBox(paint, model.wakeTime, W * 0.78f, H * 0.40f)
        drawCenteredVisual(canvas, model.wakeTime, paint, W / 2f, H / 2f)
        if (model.state == AlarmArtState.PROBLEM) drawOneByOneWarning(canvas)
    }

    private fun paintEditorialOneByOne(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            drawVerticalVeil(canvas, W, H, c(EDIT_PHOTO_VEIL), 182, 170, 218, 0.50f)
            ArtBrush.grain(canvas, W, H, 41L, light = true, count = grainCount(70, 180))
        } else {
            val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, W * 0.6f, H,
                    intArrayOf(c(EDIT_PAPER_TOP), c(EDIT_PAPER_BOTTOM)),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, H, paper)
            ArtBrush.grain(canvas, W, H, 37L, light = false, count = grainCount(70, 160))
        }
        val paint = txt.paint(
            10f,
            txt.fraunces,
            if (photo != null) c(PHOTO_LIGHT_TIME) else c(EDIT_ONE_HERO)
        )
        if (photo != null) applyHeroShadow(paint, min(W, H))
        fitHeroToBox(paint, model.wakeTime, W * 0.79f, H * 0.35f)
        drawCenteredVisual(canvas, model.wakeTime, paint, W / 2f, H / 2f)
        if (model.state == AlarmArtState.PROBLEM) drawOneByOneWarning(canvas)
    }

    private fun drawOneByOneWarning(canvas: Canvas) {
        val side = (min(W, H) * 0.075f).coerceAtLeast(5.5f)
        drawWarningBadge(canvas, W - W * 0.081f, H * 0.078f, side)
    }

    // ── 2x1 / narrow strip ───────────────────────────────────────────────

    private fun paintMicro(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        when (model.style) {
            ArtStyle.COVER -> paintCoverMicro(canvas, model, photo)
            ArtStyle.POSTER -> paintPosterMicro(canvas, model)
            ArtStyle.EDITORIAL -> paintEditorialMicro(canvas, model, photo)
        }
    }

    private fun paintCoverMicro(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        val m = clamp(W * 0.05f, 6f, 12f)
        val top = clamp(H * 0.09f, 5f, 9f)
        val metaSize = clamp(min(W * 0.045f, H * 0.135f), 6f, 8.8f)
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            drawHorizontalVeil(canvas, W, H, c(COVER_PHOTO_VEIL), 196, 138, 100, 0.52f)
            drawVerticalVeil(canvas, W, H, c(COVER_PHOTO_VEIL), 55, 90, 205, 0.50f)
            ArtBrush.grain(canvas, W, H, 51L, light = true, count = grainCount(60, 180))
        } else {
            paintCoverSky(
                canvas,
                discCx = W * 0.86f,
                discCy = H * 0.90f,
                discR = min(W * 0.30f, H * 0.56f),
                seed = 71L
            )
        }
        val topBottom = drawTopRow(
            canvas, model, m, top, metaSize,
            c(COVER_TEXT), c(COVER_TEXT), c(COVER_ACCENT), squareMarker = false
        )
        val bottom = clamp(H * 0.08f, 4f, 8f)
        var heroBottom = H - bottom
        if (H >= 82f) {
            val footSize = clamp(min(W * 0.035f, H * 0.115f), 6.2f, 7.8f)
            val footPaint = txt.paint(footSize, txt.inter, alpha(c(COVER_TEXT), 228))
            val footText = model.footerMain
            txt.fitSize(footPaint, footText, W - 2f * m, footSize, 5.6f, tracking = 0.08f)
            val gh = txt.glyphHeight(footPaint, footText)
            val footTop = H - bottom - gh
            txt.drawVisualTop(canvas, footText, m, footTop, footPaint, tracking = 0.08f)
            heroBottom = footTop - 2f
        }
        val heroTop = topBottom + 1.5f
        val heroAreaH = (heroBottom - heroTop).coerceAtLeast(6f)
        val heroPaint = txt.paint(10f, txt.unbounded, c(COVER_HERO))
        applyHeroShadow(heroPaint, min(W, H), strong = photo != null)
        fitHeroToBox(heroPaint, model.wakeTime, W - 2f * m, heroAreaH * 0.96f)
        drawCenteredVisual(canvas, model.wakeTime, heroPaint, W / 2f, heroTop + heroAreaH / 2f)
    }

    private fun paintPosterMicro(canvas: Canvas, model: AlarmArtModel) {
        val m = clamp(W * 0.04f, 5f, 10f)
        val top = clamp(H * 0.085f, 4.5f, 8f)
        val metaSize = clamp(min(W * 0.042f, H * 0.14f), 6f, 8.6f)
        canvas.drawRect(0f, 0f, W, H, fill(posterBg()))
        ArtBrush.grain(canvas, W, H, 101L, light = true, count = grainCount(60, 180))
        val ink = posterInk()
        val topBottom = drawTopRow(canvas, model, m, top, metaSize, ink, ink, ink, squareMarker = true)
        val ruleY = topBottom + 1.2f
        val ruleH = clamp(H * 0.02f, 1f, 1.6f)
        canvas.drawRect(m, ruleY, W - m, ruleY + ruleH, fill(ink))

        val isNone = model.wakeTime == AlarmArtStyle.NO_TIME
        val bandSize = clamp(min(W * 0.032f, H * 0.135f), 5.8f, 8.2f)
        val padTop = bandSize * 0.55f
        val padBottom = bandSize * 0.5f
        val mainPaint = txt.paint(
            bandSize,
            if (isNone) txt.inter else txt.interBold,
            alpha(if (isNone) posterSub() else posterLine1(), 248)
        )
        val mainTrack = if (isNone) 0f else bandSize * 0.07f
        val mainText = if (isNone) model.footerMain.ifBlank { "Kein Termin berechenbar" } else model.footerPrimary
        txt.fitSize(mainPaint, mainText, W - 2f * m, bandSize, 5.4f, mainTrack)
        val mainH = txt.glyphHeight(mainPaint, mainText)
        val bandH = (mainH + padTop + padBottom).coerceAtLeast(H * 0.22f)
        val bandTop = H - bandH
        canvas.drawRect(0f, bandTop, W, H, fill(posterBand()))
        val mainTop = bandTop + (bandH - mainH) / 2f
        txt.drawVisualTop(canvas, mainText, m, mainTop, mainPaint, tracking = mainTrack)

        if (!isNone && model.leadText.isNotBlank()) {
            val noteSize = bandSize * 0.95f
            val notePaint = txt.paint(noteSize, txt.inter, alpha(posterSub(), 235))
            val noteTrack = bandSize * 0.02f
            val gap = bandSize * 1.0f
            val availNote = W - 2f * m - txt.width(mainPaint, mainText, mainTrack) - gap
            if (availNote >= 16f) {
                txt.fitSize(notePaint, model.leadText, availNote, noteSize, 5.2f, noteTrack)
                if (txt.width(notePaint, model.leadText, noteTrack) <= availNote + 0.2f) {
                    val nh = txt.glyphHeight(notePaint, model.leadText)
                    txt.drawVisualTop(
                        canvas, model.leadText, W - m, bandTop + (bandH - nh) / 2f,
                        notePaint, tracking = noteTrack, align = Paint.Align.RIGHT
                    )
                }
            }
        }

        val heroTop = ruleY + ruleH + 1.2f
        val heroBottom = bandTop - 1.2f
        val heroAreaH = (heroBottom - heroTop).coerceAtLeast(5f)
        val heroPaint = txt.paint(10f, txt.anton, ink)
        fitHeroToBox(heroPaint, model.wakeTime, W - 2f * m, heroAreaH * 0.95f)
        drawCenteredVisual(canvas, model.wakeTime, heroPaint, W / 2f, (heroTop + heroBottom) / 2f)
    }

    private fun paintEditorialMicro(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        val m = clamp(W * 0.05f, 6f, 12f)
        val top = clamp(H * 0.09f, 5f, 9f)
        val metaSize = clamp(min(W * 0.045f, H * 0.135f), 6f, 8.8f)
        val ink: Int
        val markerColor: Int
        val heroColor: Int
        if (photo != null) {
            // The 2x1 Editorial strip also uses the stored photo (warm veil, light time).
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            drawVerticalVeil(canvas, W, H, c(EDIT_PHOTO_VEIL), 182, 170, 218, 0.50f)
            ArtBrush.grain(canvas, W, H, 41L, light = true, count = grainCount(60, 180))
            ink = c(PHOTO_LIGHT_TIME)
            markerColor = c(PHOTO_LIGHT_TIME)
            heroColor = c(PHOTO_LIGHT_TIME)
        } else {
            val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, W * 0.55f, H,
                    intArrayOf(c(EDIT_PAPER_TOP), c(EDIT_PAPER_BOTTOM)),
                    null,
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRect(0f, 0f, W, H, paper)
            ArtBrush.grain(canvas, W, H, 83L, light = false, count = grainCount(60, 180))
            ink = c(EDIT_INK)
            markerColor = c(EDIT_ACCENT)
            heroColor = c(EDIT_HERO)
        }
        val topBottom = drawTopRow(
            canvas, model, m, top, metaSize,
            ink, ink, markerColor, squareMarker = true
        )
        val bottom = clamp(H * 0.08f, 4f, 8f)
        var heroBottom = H - bottom
        if (H >= 86f) {
            val supportSize = clamp(min(W * 0.036f, H * 0.12f), 6f, 7.6f)
            val supportPaint = txt.paint(supportSize, txt.inter, alpha(ink, 232))
            val supportText = model.footerEditorial.ifBlank { "Kein Termin berechenbar" }
            txt.fitSize(supportPaint, supportText, W - 2f * m, supportSize, 5.2f, tracking = 0.08f)
            val gh = txt.glyphHeight(supportPaint, supportText)
            val supportTop = H - bottom - gh
            txt.drawVisualTop(canvas, supportText, m, supportTop, supportPaint, tracking = 0.08f)
            val hairY = supportTop - clamp(H * 0.035f, 2.5f, 4.5f)
            canvas.drawRect(m, hairY, W - m, hairY + clamp(H * 0.008f, 0.5f, 0.9f), fill(alpha(ink, 90)))
            heroBottom = hairY - 1.5f
        }
        val heroTop = topBottom + 1.5f
        val heroAreaH = (heroBottom - heroTop).coerceAtLeast(5f)
        val heroPaint = txt.paint(10f, txt.fraunces, heroColor)
        if (photo != null) applyHeroShadow(heroPaint, min(W, H))
        fitHeroToBox(heroPaint, model.wakeTime, W - 2f * m, heroAreaH * 0.96f)
        drawCenteredVisual(canvas, model.wakeTime, heroPaint, W / 2f, (heroTop + heroBottom) / 2f)
    }

    // ── COVER (compact + large) ──────────────────────────────────────────

    private fun paintCover(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        val m = clamp(W * 0.06f, 8f, 26f)
        val top = clamp(H * 0.075f, 6f, 16f)
        val metaSize = clamp(min(W * 0.05f, H * 0.072f), 6.8f, 10.5f)
        if (photo != null) {
            ArtPhotoLayer.drawCover(canvas, photo, 0f, 0f, W, H, grayscale = !colored)
            drawHorizontalVeil(canvas, W, H, c(COVER_PHOTO_VEIL), 210, 140, 100, 0.52f)
            drawVerticalVeil(canvas, W, H, c(COVER_PHOTO_VEIL), 55, 92, 214, 0.50f)
            ArtBrush.grain(canvas, W, H, 51L, light = true, count = grainCount(90, 380))
        } else {
            paintCoverSky(
                canvas,
                discCx = W * 0.84f,
                discCy = H * 0.843f,
                discR = min(W * 0.31f, H * 0.47f),
                seed = 61L
            )
        }
        val topBottom = drawTopRow(
            canvas, model, m, top, metaSize,
            c(COVER_TEXT), c(COVER_TEXT), c(COVER_ACCENT), squareMarker = false
        )

        val footerSize = clamp(min(W * 0.033f, H * 0.05f), 6.4f, 8.8f)
        val bottom = clamp(H * 0.055f, 6f, 12f)
        val footPaint = txt.paint(footerSize, txt.inter, alpha(c(COVER_TEXT), 235))
        val text = model.footerMain.ifBlank { "Kein Termin berechenbar" }
        val leadText = if (model.wakeTime != AlarmArtStyle.NO_TIME) model.leadText else ""
        val leadSize = footerSize * 0.90f
        val leadPaint = txt.paint(leadSize, txt.inter, alpha(c(COVER_MUTED), 225))
        val gap = 10f
        val leadW = if (leadText.isNotBlank()) txt.width(leadPaint, leadText) else 0f
        val fullMainW = txt.width(footPaint, text)
        val showLead = leadText.isNotBlank() && W >= 250f && fullMainW + gap + leadW <= W - 2f * m
        val leftMaxW = if (showLead) (W - 2f * m - leadW - gap) else (W - 2f * m)
        val maxLines = if (W < 240f) 2 else 1
        val lines = txt.segmentLines(
            footPaint, text, leftMaxW.coerceAtLeast(24f), maxLines, footerSize, 5.8f, tracking = 0.08f
        )
        val step = footPaint.textSize * 1.28f
        val footBlockH = if (lines.isEmpty()) 0f else (lines.size - 1) * step + txt.glyphHeight(footPaint, lines.last())
        val footTop = H - bottom - footBlockH
        var fy = footTop
        for (line in lines) {
            txt.drawVisualTop(canvas, line, m, fy, footPaint, tracking = 0.08f)
            fy += step
        }
        if (showLead) {
            val lh = txt.glyphHeight(leadPaint, leadText)
            txt.drawVisualTop(canvas, leadText, W - m, H - bottom - lh, leadPaint, tracking = 0.08f, align = Paint.Align.RIGHT)
        }

        val heroTop = topBottom + 2f
        val heroBottom = footTop - 3f
        val heroAreaH = (heroBottom - heroTop).coerceAtLeast(6f)
        val heroPaint = txt.paint(10f, txt.unbounded, c(COVER_HERO))
        applyHeroShadow(heroPaint, min(W, H), strong = photo != null)
        fitHeroToBox(heroPaint, model.wakeTime, W - 2f * m, heroAreaH * 0.96f)
        val gh = txt.glyphHeight(heroPaint, model.wakeTime)
        txt.drawVisualTop(canvas, model.wakeTime, m, heroTop + (heroAreaH - gh) / 2f, heroPaint)
    }

    private fun paintCoverSky(canvas: Canvas, discCx: Float, discCy: Float, discR: Float, seed: Long) {
        val skyTop = c(COVER_SKY_TOP)
        val skyMid = c(COVER_SKY_MID)
        val skyLow = c(COVER_SKY_LOW)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W * 0.56f, H,
                intArrayOf(skyTop, skyMid, skyLow),
                floatArrayOf(0f, 0.52f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, bg)
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                discCx, discCy - discR, discCx, discCy + discR,
                intArrayOf(alpha(c(COVER_SUN_IN), 238), alpha(c(COVER_SUN_OUT), 238)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(discCx, discCy, discR, sun)
        val ringMults = floatArrayOf(1.16f, 1.36f, 1.57f, 1.80f)
        val ringAlpha = intArrayOf(78, 52, 34, 22)
        val ringStroke = clamp(min(W, H) * 0.0035f, 0.5f, 1.5f)
        val ringColor = c(COVER_RING)
        for (i in ringMults.indices) {
            val stroke = when (i) {
                0 -> 1.15f
                1 -> 1.0f
                2 -> 0.85f
                else -> 0.7f
            }
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = ringStroke * stroke
                color = alpha(ringColor, ringAlpha[i])
            }
            canvas.drawCircle(discCx, discCy, discR * ringMults[i], ring)
        }
        drawHorizontalVeil(canvas, W, H, skyTop, 166, 58, 0, 0.48f)
        drawVerticalVeil(canvas, W, H, skyTop, 0, 30, 200, 0.60f)
        ArtBrush.grain(canvas, W, H, seed, light = true, count = grainCount(70, 320))
    }

    // ── POSTER (compact + large) ─────────────────────────────────────────

    private fun paintPoster(canvas: Canvas, model: AlarmArtModel) {
        val bg = posterBg()
        val ink = posterInk()
        canvas.drawRect(0f, 0f, W, H, fill(bg))
        ArtBrush.grain(canvas, W, H, 101L, light = true, count = grainCount(120, 340))
        val m = clamp(W * 0.053f, 8f, 20f)
        val top = clamp(H * 0.068f, 6f, 14f)
        val metaSize = clamp(min(W * 0.05f, H * 0.072f), 6.8f, 10.5f)
        val topBottom = drawTopRow(canvas, model, m, top, metaSize, ink, ink, ink, squareMarker = true)
        val ruleY = topBottom + clamp(H * 0.018f, 1.6f, 4f)
        val ruleH = clamp(H * 0.003f, 1f, 2.4f)
        canvas.drawRect(m, ruleY, W - m, ruleY + ruleH, fill(ink))

        val maxW = W - 2f * m
        val bandSize = clamp(min(W * 0.042f, H * 0.052f), 6.8f, 9.6f)
        val isNone = model.wakeTime == AlarmArtStyle.NO_TIME
        val l1 = posterLine1()
        val l2 = posterSub()
        val padTop = bandSize * 0.78f
        val padBottom = bandSize * 0.70f
        val gap = bandSize * 0.22f

        val p1 = txt.paint(bandSize, if (isNone) txt.inter else txt.interBold, alpha(if (isNone) l2 else l1, 248))
        val p1Track = if (isNone) 0f else bandSize * 0.07f
        val line1Text = if (isNone) {
            model.footerMain.ifBlank { "Kein Termin berechenbar" }
        } else {
            model.footerPrimary.ifBlank { model.footerMain }
        }
        txt.fitSize(p1, line1Text, maxW, bandSize, 5.8f, p1Track)
        val h1 = txt.glyphHeight(p1, line1Text)
        val line2Text = if (isNone) "" else model.footerSecondary
        val p2 = txt.paint(bandSize * 0.96f, txt.inter, alpha(l2, 242))
        val p2Track = bandSize * 0.02f
        val line2Lines = if (line2Text.isBlank()) {
            emptyList()
        } else {
            txt.segmentLines(p2, line2Text, maxW, 2, bandSize * 0.96f, 5.4f, p2Track)
        }
        val line2Step = p2.textSize * 1.28f
        val h2 = if (line2Lines.isEmpty()) {
            0f
        } else {
            (line2Lines.size - 1) * line2Step + txt.glyphHeight(p2, line2Lines.last())
        }
        val contentH = h1 + (if (line2Lines.isEmpty()) 0f else gap + h2)
        val bandH = (padTop + contentH + padBottom).coerceAtLeast(H * 0.165f)
        val bandTop = H - bandH
        canvas.drawRect(0f, bandTop, W, H, fill(posterBand()))
        val contentTop = bandTop + ((bandH - contentH) / 2f).coerceAtLeast(0f)
        txt.drawVisualTop(canvas, line1Text, m, contentTop, p1, tracking = p1Track)

        if (line2Lines.isNotEmpty()) {
            var line2Top = contentTop + h1 + gap
            for (line in line2Lines) {
                txt.drawVisualTop(canvas, line, m, line2Top, p2, tracking = p2Track)
                line2Top += line2Step
            }
            // The right lead note only shares the band when the lesson line stays on one row.
            if (!isNone && model.leadText.isNotBlank() && line2Lines.size == 1) {
                val noteSize = bandSize * 0.94f
                val notePaint = txt.paint(noteSize, txt.inter, alpha(l2, 238))
                val noteTrack = bandSize * 0.015f
                val line2W = txt.width(p2, line2Lines.first(), p2Track)
                val availNote = maxW - line2W - bandSize * 1.1f
                if (availNote >= 28f) {
                    txt.fitSize(notePaint, model.leadText, availNote, noteSize, 5.6f, noteTrack)
                    if (txt.width(notePaint, model.leadText, noteTrack) <= availNote + 0.2f) {
                        val nh = txt.glyphHeight(notePaint, model.leadText)
                        val noteTop = contentTop + (contentH - nh) / 2f
                        txt.drawVisualTop(
                            canvas, model.leadText, W - m, noteTop,
                            notePaint, tracking = noteTrack, align = Paint.Align.RIGHT
                        )
                    }
                }
            }
        }

        val heroTop = ruleY + ruleH + 1.5f
        val heroBottom = bandTop - 1.5f
        val heroAreaH = (heroBottom - heroTop).coerceAtLeast(5f)
        val heroPaint = txt.paint(10f, txt.anton, ink)
        fitHeroToBox(heroPaint, model.wakeTime, maxW, heroAreaH * 0.95f)
        drawCenteredVisual(canvas, model.wakeTime, heroPaint, W / 2f, heroTop + heroAreaH / 2f)
    }

    private fun posterBg(): Int = if (colored) POSTER_YELLOW else POSTER_OFF_BG
    private fun posterInk(): Int = if (colored) POSTER_INK else POSTER_OFF_INK
    private fun posterBand(): Int = if (colored) POSTER_INK else POSTER_OFF_INK
    private fun posterLine1(): Int = if (colored) POSTER_YELLOW else POSTER_OFF_LINE1
    private fun posterSub(): Int = if (colored) POSTER_CREAM else POSTER_OFF_SUB

    // ── EDITORIAL (compact + large) ──────────────────────────────────────

    private fun paintEditorial(canvas: Canvas, model: AlarmArtModel, photo: Bitmap?) {
        val large = tier == ArtCanvasTier.LARGE
        val paper = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W * 0.55f, H,
                intArrayOf(c(EDIT_PAPER_TOP), c(EDIT_PAPER_BOTTOM)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, paper)
        ArtBrush.grain(canvas, W, H, 83L, light = false, count = grainCount(100, 320))

        val ink = c(EDIT_INK)
        val mat = c(EDIT_MAT)
        val border = c(EDIT_BORDER)
        val accent = c(EDIT_ACCENT)
        val m = if (large) clamp(W * 0.065f, 12f, 24f) else clamp(W * 0.065f, 8f, 16f)
        val top = if (large) clamp(H * 0.075f, 9f, 16f) else clamp(H * 0.065f, 7f, 12f)
        val metaSize = clamp(min(W * 0.05f, H * 0.072f), 6.8f, 10.5f)
        val plateSize = if (large) {
            min(W * 0.19f, H * 0.27f).coerceAtLeast(28f)
        } else {
            min(W * 0.24f, H * 0.28f).coerceAtLeast(22f)
        }
        val plateX = W - m - plateSize
        val plateY = top
        drawMountedPlate(canvas, photo, plateX, plateY, plateSize, mat, border, ink)

        // Kicker at top-left. Long states wrap to two lines instead of colliding with the plate.
        val kickerText = model.status.uppercase().ifBlank { "—" }
        val kickerMaxW = max(20f, plateX - m - metaSize * 0.6f)
        val kickerPaint = txt.paint(metaSize, txt.interBold, alpha(ink, 245))
        val kickerTrack = metaSize * 0.07f
        val hasWarning = model.state == AlarmArtState.PROBLEM
        val markerSize = metaSize * 0.62f
        val markerGap = metaSize * 0.5f
        val triSize = metaSize * 1.35f
        val kickerLeft: Float
        val kickerAvailW: Float
        if (hasWarning) {
            drawWarningBadge(canvas, m + triSize, top - metaSize * 0.08f, triSize)
            kickerLeft = m + triSize + metaSize * 0.35f
            kickerAvailW = max(12f, kickerMaxW - triSize - metaSize * 0.35f)
        } else {
            kickerLeft = m + markerSize + markerGap
            kickerAvailW = max(12f, kickerMaxW - markerSize - markerGap)
        }
        val kickerLines = txt.paragraphLines(kickerPaint, kickerText, kickerAvailW, 2, metaSize, 5.2f, kickerTrack)
        val firstGlyphH = txt.glyphHeight(kickerPaint, kickerLines.firstOrNull() ?: kickerText)
        if (!hasWarning) {
            val cy = top + firstGlyphH / 2f
            canvas.drawRect(m, cy - markerSize / 2f, m + markerSize, cy + markerSize / 2f, fill(accent))
        }
        val kickerStep = kickerPaint.textSize * 1.18f
        var kickerY = top
        for (line in kickerLines) {
            txt.drawVisualTop(canvas, line, kickerLeft, kickerY, kickerPaint, tracking = kickerTrack)
            kickerY += kickerStep
        }
        val kickerBlockH = if (kickerLines.isEmpty()) {
            0f
        } else {
            (kickerLines.size - 1) * kickerStep + txt.glyphHeight(kickerPaint, kickerLines.last())
        }
        val kickerBottom = top + max(kickerBlockH, if (hasWarning) triSize * 0.90f else metaSize * 0.72f)

        // Plate caption, right-aligned under the mounted print.
        val captions = editorialCaptions(model)
        val capSize = clamp(metaSize * 0.76f, 5.8f, 8.0f)
        val capMaxW = if (large) min(W * 0.40f, plateSize + W * 0.16f) else min(W * 0.58f, W - 2f * m)
        val cap1Paint = txt.paint(capSize, txt.interBold, alpha(ink, 240))
        val cap1Track = capSize * 0.055f
        val cap1 = captions.first
        txt.fitSize(cap1Paint, cap1, capMaxW, capSize, 5.4f, cap1Track)
        val capTop = plateY + plateSize + clamp(H * 0.018f, 2f, 4.5f)
        txt.drawVisualTop(canvas, cap1, W - m, capTop, cap1Paint, tracking = cap1Track, align = Paint.Align.RIGHT)
        val cap1H = txt.glyphHeight(cap1Paint, cap1)
        val capGap = clamp(capSize * 0.26f, 1f, 2.6f)
        var capBottom = capTop + cap1H
        val cap2 = captions.second
        if (cap2 != null) {
            val cap2Paint = txt.paint(capSize * 0.92f, txt.inter, alpha(ink, 188))
            val cap2Track = capSize * 0.045f
            txt.fitSize(cap2Paint, cap2, capMaxW, capSize * 0.92f, 5.2f, cap2Track)
            val cap2Top = capTop + cap1H + capGap
            txt.drawVisualTop(canvas, cap2, W - m, cap2Top, cap2Paint, tracking = cap2Track, align = Paint.Align.RIGHT)
            capBottom = cap2Top + txt.glyphHeight(cap2Paint, cap2)
        }

        if (large) {
            val leftW = max(40f, min(plateX - m - max(6f, W * 0.025f), W * 0.61f))
            val bottom = clamp(H * 0.05f, 7f, 12f)
            val supportSize = clamp(min(W * 0.035f, H * 0.056f), 7.2f, 9.8f)
            val supportText = model.footerEditorial.ifBlank { "Kein Termin berechenbar" }
            val supportPaint = txt.paint(supportSize, txt.inter, alpha(ink, 232))
            txt.fitSize(supportPaint, supportText, leftW, supportSize, 6.2f, tracking = 0.08f)
            val hairY = H * 0.735f
            val hairH = clamp(H * 0.0018f, 0.6f, 1.4f)
            val hairGap = clamp(H * 0.036f, 4f, 7f)
            // Draw hero before the hairline so the line stays crisp on top of any glyph overshoot.
            val heroTopBound = top + metaSize * 1.75f
            val heroBottomBound = hairY - 3f
            val heroAreaH = (heroBottomBound - heroTopBound).coerceAtLeast(6f)
            val heroPaint = txt.paint(10f, txt.fraunces, c(EDIT_HERO))
            val heroMaxH = min(H * 0.36f, heroAreaH * 0.94f)
            fitHeroToBox(heroPaint, model.wakeTime, leftW, heroMaxH)
            val gh = txt.glyphHeight(heroPaint, model.wakeTime)
            val minTop = heroTopBound
            val maxTop = (heroBottomBound - gh).coerceAtLeast(minTop)
            val desiredTop = H * 0.49f - gh / 2f
            txt.drawVisualTop(canvas, model.wakeTime, m, desiredTop.coerceIn(minTop, maxTop), heroPaint, tracking = -0.2f)

            canvas.drawRect(m, hairY, m + leftW, hairY + hairH, fill(alpha(ink, 90)))
            val supportTop = hairY + hairGap
            txt.drawVisualTop(canvas, supportText, m, supportTop, supportPaint, tracking = 0.08f)

            if (model.wakeTime != AlarmArtStyle.NO_TIME && model.leadText.isNotBlank() && W >= 235f && H >= 150f) {
                val noteSize = clamp(min(W * 0.036f, H * 0.052f), 8.2f, 12.5f)
                val notePaint = txt.paint(noteSize, txt.serifItalic, alpha(ink, 212))
                txt.fitSize(notePaint, model.leadText, W - 2f * m, noteSize, 6.8f, tracking = 0.05f)
                val nh = txt.glyphHeight(notePaint, model.leadText)
                val supportBottom = supportTop + txt.glyphHeight(supportPaint, supportText)
                val noteTop = H - bottom - nh
                if (noteTop >= supportBottom + 1f) {
                    txt.drawVisualTop(
                        canvas, model.leadText, W - m, noteTop,
                        notePaint, tracking = 0.05f, align = Paint.Align.RIGHT
                    )
                }
            }
        } else {
            val bottom = clamp(H * 0.055f, 6f, 10f)
            val supportSize = clamp(min(W * 0.048f, H * 0.062f), 6.6f, 9.0f)
            val supportPaint = txt.paint(supportSize, txt.inter, alpha(ink, 232))
            val supportText = model.footerEditorial.ifBlank { "Kein Termin berechenbar" }
            val supportLines = txt.segmentLines(
                supportPaint, supportText, W - 2f * m, 2, supportSize, 5.6f, tracking = 0.08f
            )
            val step = supportPaint.textSize * 1.32f
            val supportBlockH = if (supportLines.isEmpty()) {
                0f
            } else {
                (supportLines.size - 1) * step + txt.glyphHeight(supportPaint, supportLines.last())
            }
            val supportTop = H - bottom - supportBlockH
            val hairGap = clamp(H * 0.04f, 3.5f, 6f)
            val hairY = supportTop - hairGap
            val hairH = clamp(H * 0.002f, 0.6f, 1.2f)
            canvas.drawRect(m, hairY, W - m, hairY + hairH, fill(alpha(ink, 90)))
            var sy = supportTop
            for (line in supportLines) {
                txt.drawVisualTop(canvas, line, m, sy, supportPaint, tracking = 0.08f)
                sy += step
            }

            val blockTop = max(capBottom, kickerBottom)
            val heroAreaTop = blockTop + clamp(H * 0.018f, 2f, 4f)
            val heroAreaBottom = hairY - clamp(H * 0.025f, 2f, 4f)
            val heroAreaH = (heroAreaBottom - heroAreaTop).coerceAtLeast(5f)
            val heroPaint = txt.paint(10f, txt.fraunces, c(EDIT_HERO))
            fitHeroToBox(heroPaint, model.wakeTime, W - 2f * m, heroAreaH * 0.96f)
            val gh = txt.glyphHeight(heroPaint, model.wakeTime)
            txt.drawVisualTop(
                canvas, model.wakeTime, m,
                heroAreaTop + (heroAreaH - gh) / 2f, heroPaint, tracking = -0.2f
            )
        }
    }

    private fun editorialCaptions(model: AlarmArtModel): Pair<String, String?> {
        if (model.state == AlarmArtState.PROBLEM) {
            val wl = model.warningLabel?.trim().orEmpty().ifBlank { "INAKTIV" }
            val words = wl.split(Regex("\\s+")).filter { it.isNotBlank() }
            return if (words.size >= 2) {
                words.dropLast(1).joinToString(" ").uppercase() to words.last().uppercase()
            } else {
                wl.uppercase() to null
            }
        }
        if (model.wakeTime == AlarmArtStyle.NO_TIME) return "KEIN TERMIN" to null
        return when (model.state) {
            AlarmArtState.ON -> model.wakeCaption.uppercase().ifBlank { "AKTIV" } to "1. STUNDE"
            else -> "WÜRDE WECKEN" to "1. STUNDE"
        }
    }

    private fun drawMountedPlate(
        canvas: Canvas,
        photo: Bitmap?,
        x: Float,
        y: Float,
        size: Float,
        mat: Int,
        border: Int,
        ink: Int
    ) {
        val dx = size * 0.008f
        val dy = size * 0.025f
        canvas.drawRoundRect(
            RectF(x + dx, y + dy, x + size + dx, y + size + dy),
            1.2f, 1.2f, fill(alpha(ink, 28))
        )
        canvas.drawRect(x, y, x + size, y + size, fill(mat))
        val outerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.45f, size * 0.004f)
            color = alpha(border, 95)
        }
        canvas.drawRect(x, y, x + size, y + size, outerBorder)
        val inset = clamp(size * 0.06f, 1.5f, 3.4f)
        val inner = RectF(x + inset, y + inset, x + size - inset, y + size - inset)
        if (photo != null) {
            ArtPhotoLayer.drawCover(
                canvas, photo, inner.left, inner.top, inner.width(), inner.height(), grayscale = !colored
            )
        } else {
            drawSunrisePrint(canvas, inner.left, inner.top, inner.width())
        }
        val innerBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = max(0.4f, size * 0.003f)
            color = alpha(border, 70)
        }
        canvas.drawRect(inner, innerBorder)
    }

    private fun drawSunrisePrint(canvas: Canvas, left: Float, top: Float, size: Float) {
        if (size <= 0.5f) return
        canvas.save()
        canvas.translate(left, top)
        canvas.clipRect(0f, 0f, size, size)
        val sky = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, size,
                intArrayOf(c(0xFF0B0F30.toInt()), c(0xFF232476.toInt()), c(0xFF583D85.toInt())),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, size, size, sky)
        val cx = size * 0.74f
        val cy = size * 0.84f
        val r = size * 0.40f
        val ringMults = floatArrayOf(1.20f, 1.48f, 1.82f)
        val ringAlpha = intArrayOf(80, 52, 34)
        val ringColor = c(0xFFFFF2D6.toInt())
        for (i in ringMults.indices) {
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = max(0.45f, size * 0.006f)
                color = alpha(ringColor, ringAlpha[i])
            }
            canvas.drawCircle(cx, cy, r * ringMults[i], ring)
        }
        val sun = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                cx, cy - r, cx, cy + r,
                intArrayOf(alpha(c(0xFFFFD57A.toInt()), 242), alpha(c(0xFFFF6F5C.toInt()), 242)),
                null,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawCircle(cx, cy, r, sun)
        val hill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = alpha(c(0xFF0A0D2A.toInt()), 130) }
        val path = Path().apply {
            moveTo(0f, size * 0.86f)
            for (i in 0..20) {
                val x = size * i / 20f
                val y = size * (0.86f + 0.035f * sin(i * 0.9f + 0.4f) + 0.02f * sin(i * 2.1f))
                lineTo(x, y)
            }
            lineTo(size, size)
            lineTo(0f, size)
            close()
        }
        canvas.drawPath(path, hill)
        canvas.restore()
    }

    // ── Shared top meta row ──────────────────────────────────────────────

    private fun rightLabel(model: AlarmArtModel): String? = when (model.state) {
        AlarmArtState.ON -> model.wakeCaption.uppercase().ifBlank { "AKTIV" }
        AlarmArtState.OFF -> if (model.wakeTime == AlarmArtStyle.NO_TIME) "KEIN TERMIN" else "WÜRDE WECKEN"
        AlarmArtState.PROBLEM -> model.warningLabel
    }

    /**
     * Draws the small meta row: marker + status on the left, optional warning triangle and
     * right-aligned secondary label. Text shrinks instead of clipping or colliding.
     */
    private fun drawTopRow(
        canvas: Canvas,
        model: AlarmArtModel,
        m: Float,
        top: Float,
        baseSize: Float,
        leftColor: Int,
        rightColor: Int,
        markerColor: Int,
        squareMarker: Boolean
    ): Float {
        val leftText = model.status.uppercase().ifBlank { "—" }
        val rightText = rightLabel(model)
        val hasWarning = model.state == AlarmArtState.PROBLEM
        val markerSize = if (squareMarker) baseSize * 0.62f else baseSize * 0.50f
        val markerGap = baseSize * 0.42f
        val leftX = m + markerSize + markerGap
        val avail = (W - m - leftX).coerceAtLeast(8f)
        val gap = baseSize * 0.9f
        val leftTrack = baseSize * 0.07f
        val rightTrack = baseSize * 0.045f
        val triSize = if (hasWarning) baseSize * 1.35f else 0f
        val warnGap = if (hasWarning) baseSize * 0.32f else 0f

        val leftPaint = txt.paint(baseSize, txt.interBold, alpha(leftColor, 248))
        val rightPaint = txt.paint(baseSize * 0.86f, txt.inter, alpha(rightColor, 228))
        var leftW = txt.width(leftPaint, leftText, leftTrack)
        var rightW = if (rightText != null) txt.width(rightPaint, rightText, rightTrack) else 0f
        val nonTextRight = if (hasWarning) triSize + (if (rightText != null) warnGap else 0f) else 0f
        val total = leftW + (if (rightText != null) gap else 0f) + rightW + nonTextRight
        if (total > avail) {
            val textTotal = (leftW + rightW).coerceAtLeast(0.01f)
            val targetText = (avail - (if (rightText != null) gap else 0f) - nonTextRight).coerceAtLeast(12f)
            val scale = (targetText / textTotal).coerceIn(0.55f, 1f)
            leftPaint.textSize = max(5.2f, leftPaint.textSize * scale)
            rightPaint.textSize = max(4.6f, rightPaint.textSize * scale)
            leftW = txt.width(leftPaint, leftText, leftTrack)
            rightW = if (rightText != null) txt.width(rightPaint, rightText, rightTrack) else 0f
        }

        var drawRight = rightText
        val rightReserve = nonTextRight + (if (drawRight != null) gap else 0f)
        val maxLeftW = avail - rightReserve - rightW
        if (leftW > maxLeftW) {
            txt.fitSize(leftPaint, leftText, max(8f, maxLeftW), leftPaint.textSize, 4.8f, leftTrack)
            leftW = txt.width(leftPaint, leftText, leftTrack)
        }
        var maxRightW = avail - leftW - (if (drawRight != null) gap else 0f) - nonTextRight
        if (drawRight != null) {
            if (maxRightW < 8f) {
                drawRight = null
            } else {
                txt.fitSize(rightPaint, drawRight, maxRightW, rightPaint.textSize, 4.6f, rightTrack)
                rightW = txt.width(rightPaint, drawRight, rightTrack)
            }
        }

        val leftGlyphH = txt.glyphHeight(leftPaint, leftText)
        val cy = top + leftGlyphH / 2f
        if (squareMarker) {
            canvas.drawRect(m, cy - markerSize / 2f, m + markerSize, cy + markerSize / 2f, fill(markerColor))
        } else {
            val r = markerSize / 2f
            canvas.drawCircle(m + r, cy, r, fill(markerColor))
        }
        txt.drawVisualTop(canvas, leftText, leftX, top, leftPaint, tracking = leftTrack)
        var bottom = top + leftGlyphH
        if (hasWarning) {
            val triTop = top - baseSize * 0.08f
            drawWarningBadge(canvas, W - m, triTop, triSize)
            bottom = max(bottom, triTop + triSize * 0.90f)
        }
        if (drawRight != null) {
            val rightX = W - m - (if (hasWarning) triSize + warnGap else 0f)
            val rightTop = top + baseSize * 0.05f
            txt.drawVisualTop(
                canvas, drawRight, rightX, rightTop, rightPaint,
                tracking = rightTrack, align = Paint.Align.RIGHT
            )
            bottom = max(bottom, rightTop + txt.glyphHeight(rightPaint, drawRight))
        }
        return bottom
    }

    // ── Drawing helpers ──────────────────────────────────────────────────

    private fun drawWarningBadge(canvas: Canvas, right: Float, top: Float, size: Float) {
        if (size <= 0.5f) return
        val x1 = right - size
        val x2 = right
        val y1 = top
        val y2 = top + size * 0.88f
        val cx = (x1 + x2) / 2f
        val path = Path().apply {
            moveTo(cx, y1)
            lineTo(x2, y2)
            lineTo(x1, y2)
            close()
        }
        val outlineWidth = (size * 0.16f).coerceIn(0.75f, 1.5f)
        val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = outlineWidth
            strokeJoin = Paint.Join.ROUND
            color = WARN_INK
        }
        canvas.drawPath(path, outline)
        canvas.drawPath(path, fill(WARN_AMBER))
        val stemW = max(size * 0.125f, 0.65f)
        val stemTop = y1 + (y2 - y1) * 0.39f
        val stemBottom = y1 + (y2 - y1) * 0.66f
        canvas.drawRoundRect(
            RectF(cx - stemW / 2f, stemTop, cx + stemW / 2f, stemBottom),
            stemW / 2f, stemW / 2f, fill(WARN_INK)
        )
        canvas.drawCircle(cx, y1 + (y2 - y1) * 0.79f, max(size * 0.075f, 0.40f), fill(WARN_INK))
    }

    private fun drawVerticalVeil(
        canvas: Canvas,
        W: Float,
        H: Float,
        color: Int,
        alphaTop: Int,
        alphaMid: Int,
        alphaBottom: Int,
        midPos: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, H,
                intArrayOf(alpha(color, alphaTop), alpha(color, alphaMid), alpha(color, alphaBottom)),
                floatArrayOf(0f, midPos.coerceIn(0.02f, 0.98f), 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, paint)
    }

    private fun drawHorizontalVeil(
        canvas: Canvas,
        W: Float,
        H: Float,
        color: Int,
        alphaLeft: Int,
        alphaMid: Int,
        alphaRight: Int,
        midPos: Float
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, W, 0f,
                intArrayOf(alpha(color, alphaLeft), alpha(color, alphaMid), alpha(color, alphaRight)),
                floatArrayOf(0f, midPos.coerceIn(0.02f, 0.98f), 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, W, H, paint)
    }

    private fun applyHeroShadow(paint: Paint, minDim: Float, strong: Boolean = true) {
        val blur = (minDim * (if (strong) 0.038f else 0.030f)).coerceAtLeast(1.2f)
        val dy = (minDim * 0.015f).coerceAtLeast(0.6f)
        val alpha = if (strong) {
            if (colored) 215 else 200
        } else {
            if (colored) 125 else 110
        }
        paint.setShadowLayer(blur, 0f, dy, Color.argb(alpha, 0, 0, 0))
    }

    private fun drawCenteredVisual(canvas: Canvas, text: String, paint: Paint, cx: Float, cy: Float) {
        val gh = txt.glyphHeight(paint, text)
        txt.drawVisualTop(canvas, text, cx, cy - gh / 2f, paint, tracking = 0f, align = Paint.Align.CENTER)
    }

    /** Fits the hero time by both width and real glyph height; "--:--" uses the time size. */
    private fun fitHeroToBox(paint: Paint, display: String, maxWidth: Float, maxHeight: Float) {
        val ref = if (display == AlarmArtStyle.NO_TIME) HERO_REF else display
        val safeW = max(maxWidth, 8f)
        val safeH = max(maxHeight, 4f)
        val hi = min(safeW * 1.8f, safeH * 2.6f).coerceAtLeast(6f)
        paint.textSize = hi
        var guard = 0
        while (paint.textSize > 4.5f && guard < 2000) {
            if (txt.width(paint, ref) <= safeW && txt.glyphHeight(paint, ref) <= safeH) break
            paint.textSize = (paint.textSize - 0.5f).coerceAtLeast(4.5f)
            guard++
        }
    }

    private fun grainCount(atLeast: Int, atMost: Int): Int {
        val divisor = when (tier) {
            ArtCanvasTier.LARGE -> 900f
            ArtCanvasTier.COMPACT -> 800f
            ArtCanvasTier.MICRO -> 650f
        }
        return (W * H / divisor).toInt().coerceIn(atLeast, atMost)
    }
}
