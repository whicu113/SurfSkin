package com.monkee.iservplan.widget.art

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Derives a small, usable colour palette from the user's own photo without any external library.
 * Accent: most prominent saturated colour (normalised so it stays readable as an accent).
 * Deep: average of the darkest pixels, used to tint the text scrim.
 * Soft: a lighter companion for tracks and secondary accents.
 */
object ArtPaletteExtractor {

    data class Rgb(val r: Int, val g: Int, val b: Int) {
        fun toColor(): Int = Color.rgb(r, g, b)
    }

    fun extract(bitmap: Bitmap): ArtImagePalette {
        val width = bitmap.width
        val height = bitmap.height
        if (width <= 0 || height <= 0) return fallbackPalette()

        val stepX = (width / 48).coerceAtLeast(1)
        val stepY = (height / 48).coerceAtLeast(1)

        val bucketCount = 12
        val bucketWeight = FloatArray(bucketCount)
        val bucketR = FloatArray(bucketCount)
        val bucketG = FloatArray(bucketCount)
        val bucketB = FloatArray(bucketCount)

        var deepR = 0.0
        var deepG = 0.0
        var deepB = 0.0
        var deepCount = 0
        var darkR = 0.0
        var darkG = 0.0
        var darkB = 0.0
        var darkCount = 0

        val hsv = FloatArray(3)
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = bitmap.getPixel(x, y)
                val r = Color.red(pixel)
                val g = Color.green(pixel)
                val b = Color.blue(pixel)
                val lum = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                Color.colorToHSV(pixel, hsv)

                if (lum < 0.20f) {
                    deepR += r; deepG += g; deepB += b; deepCount++
                }
                if (lum > 0.78f) {
                    darkR += r; darkG += g; darkB += b; darkCount++
                }

                // Skip near-black, near-white and washed-out pixels for the accent vote.
                if (hsv[1] >= 0.20f && hsv[2] >= 0.22f) {
                    val hue = (hsv[0] + 360f) % 360f
                    val bucket = (hue / (360f / bucketCount)).toInt().coerceIn(0, bucketCount - 1)
                    val weight = hsv[1] * (0.35f + hsv[2] * 0.65f) * (0.25f + 1f - abs(lum - 0.55f))
                    bucketWeight[bucket] += weight
                    bucketR[bucket] += r * weight
                    bucketG[bucket] += g * weight
                    bucketB[bucket] += b * weight
                }
                x += stepX
            }
            y += stepY
        }

        var bestBucket = -1
        var bestWeight = 0f
        for (i in 0 until bucketCount) {
            if (bucketWeight[i] > bestWeight) {
                bestWeight = bucketWeight[i]
                bestBucket = i
            }
        }

        val accent = if (bestBucket >= 0 && bestWeight > 0f) {
            val w = bucketWeight[bestBucket]
            ArtColors.normalizeAccent(
                Color.rgb(
                    (bucketR[bestBucket] / w).toInt().coerceIn(0, 255),
                    (bucketG[bestBucket] / w).toInt().coerceIn(0, 255),
                    (bucketB[bestBucket] / w).toInt().coerceIn(0, 255)
                )
            )
        } else {
            0xFFFF8A60.toInt()
        }

        val deepBase = if (deepCount > 0) {
            Color.rgb(
                (deepR / deepCount).toInt().coerceIn(0, 255),
                (deepG / deepCount).toInt().coerceIn(0, 255),
                (deepB / deepCount).toInt().coerceIn(0, 255)
            )
        } else if (darkCount > 0) {
            Color.rgb(
                (darkR / darkCount).toInt().coerceIn(0, 255),
                (darkG / darkCount).toInt().coerceIn(0, 255),
                (darkB / darkCount).toInt().coerceIn(0, 255)
            )
        } else {
            Color.rgb(20, 16, 24)
        }
        // Keep the scrim dark enough for white text, even on very bright photos.
        val deep = if (ArtColors.luminance(deepBase) > 0.18f) {
            ArtColors.mix(deepBase, Color.BLACK, 0.72f)
        } else {
            deepBase
        }
        val soft = ArtColors.mix(accent, Color.WHITE, 0.58f)
        return ArtImagePalette(accent = accent, deep = deep, soft = soft)
    }

    private fun fallbackPalette(): ArtImagePalette = ArtImagePalette(
        accent = 0xFFFF8A60.toInt(),
        deep = 0xFF100D16.toInt(),
        soft = 0xFFFFC7B0.toInt()
    )

}
