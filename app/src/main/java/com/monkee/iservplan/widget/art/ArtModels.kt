package com.monkee.iservplan.widget.art

import android.content.Context
import android.graphics.Color
import com.monkee.iservplan.widget.WidgetScheduleEngine
import com.monkee.iservplan.widget.WidgetSnapshot
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/** Visual style of the "Nächste Stunde Art" widget. Selectable per widget instance. */
enum class ArtStyle(val key: String) {
    COVER("cover"),
    POSTER("poster"),
    EDITORIAL("editorial");

    companion object {
        fun fromKey(raw: String?): ArtStyle = entries.firstOrNull { it.key == raw } ?: COVER
    }
}

data class ArtImagePalette(
    val accent: Int,
    val deep: Int,
    val soft: Int
)

data class ArtWidgetConfig(
    val style: ArtStyle = ArtStyle.COVER,
    val imagePath: String? = null,
    val palette: ArtImagePalette? = null
)

/**
 * Per-instance art configuration in its own preferences file.
 * It never touches the user's SurfSkin preferences, timetable cache or alarm settings.
 */
object ArtConfigStore {
    const val PREFS_NAME = "surfskin_widget_art_config"
    private const val DIR_NAME = "widget_art"

    fun imageDir(context: Context): File =
        File(context.filesDir, DIR_NAME).apply { if (!exists()) mkdirs() }

    fun imageFile(context: Context, widgetId: Int): File = File(imageDir(context), "art_$widgetId.jpg")

    private fun key(prefix: String, id: Int) = "${prefix}_$id"

    fun save(context: Context, widgetId: Int, config: ArtWidgetConfig) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        editor.putString(key("style", widgetId), config.style.key)
        val image = config.imagePath
        val palette = config.palette
        if (image.isNullOrBlank() || palette == null) {
            editor.remove(key("image", widgetId))
            editor.remove(key("accent", widgetId))
            editor.remove(key("deep", widgetId))
            editor.remove(key("soft", widgetId))
        } else {
            editor.putString(key("image", widgetId), image)
            editor.putInt(key("accent", widgetId), palette.accent)
            editor.putInt(key("deep", widgetId), palette.deep)
            editor.putInt(key("soft", widgetId), palette.soft)
        }
        editor.apply()
    }

    fun load(context: Context, widgetId: Int): ArtWidgetConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val style = ArtStyle.fromKey(prefs.getString(key("style", widgetId), null))
        val path = prefs.getString(key("image", widgetId), null)
        if (path.isNullOrBlank() || !File(path).isFile) {
            return ArtWidgetConfig(style = style, imagePath = null, palette = null)
        }
        val accent = prefs.getInt(key("accent", widgetId), 0)
        val deep = prefs.getInt(key("deep", widgetId), 0)
        val soft = prefs.getInt(key("soft", widgetId), 0)
        val palette = if (accent != 0 && deep != 0 && soft != 0) {
            ArtImagePalette(accent, deep, soft)
        } else {
            null
        }
        return ArtWidgetConfig(style = style, imagePath = path, palette = palette)
    }

    fun remove(context: Context, widgetId: Int) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(key("style", widgetId))
            .remove(key("image", widgetId))
            .remove(key("accent", widgetId))
            .remove(key("deep", widgetId))
            .remove(key("soft", widgetId))
            .apply()
        imageFile(context, widgetId).delete()
    }

    fun deleteImage(context: Context, widgetId: Int): Boolean = imageFile(context, widgetId).delete()
}

/** Data needed by the canvas painter, derived unchanged from [WidgetScheduleEngine.nextLesson]. */
data class ArtLessonModel(
    val style: ArtStyle,
    val subject: String,
    val status: String,
    val detail: String,
    val topTime: String,
    val startTime: String,
    val endTime: String,
    val footer: String,
    val progressPercent: Int?,
    val countdownTargetEpochMillis: Long?,
    val countdownRemainingMillis: Long?,
    val countdownLabel: String,
    val staleLabel: String?,
    val subjectColor: Int,
    val visualAccent: Int,
    val deepTone: Int,
    val seedKey: String,
    val imagePath: String?,
    val palette: ArtImagePalette?,
    val focusDate: java.time.LocalDate?,
    val phase: WidgetScheduleEngine.NextLessonPhase
)

object ArtColors {
    fun mix(first: Int, second: Int, fraction: Float): Int {
        val f = fraction.coerceIn(0f, 1f)
        val a = 1f - f
        return Color.argb(
            255,
            (Color.red(first) * a + Color.red(second) * f).roundToInt().coerceIn(0, 255),
            (Color.green(first) * a + Color.green(second) * f).roundToInt().coerceIn(0, 255),
            (Color.blue(first) * a + Color.blue(second) * f).roundToInt().coerceIn(0, 255)
        )
    }

    fun luminance(color: Int): Float =
        (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)) / 255f

    /** Removes all hue and saturation while keeping alpha, used for the alarm "off/problem" look. */
    fun grayscale(color: Int): Int {
        val l = (0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color))
            .roundToInt().coerceIn(0, 255)
        return Color.argb(Color.alpha(color), l, l, l)
    }

    fun contrastingAccent(base: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(base, hsv)
        if (hsv[1] < 0.25f) return 0xFFFF8A60.toInt()
        hsv[0] = (hsv[0] + 150f) % 360f
        hsv[1] = hsv[1].coerceIn(0.68f, 0.90f)
        hsv[2] = 1f
        return Color.HSVToColor(hsv)
    }

    fun normalizeAccent(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[1] = hsv[1].coerceIn(0.52f, 0.92f)
        hsv[2] = hsv[2].coerceIn(0.78f, 1f)
        return Color.HSVToColor(hsv)
    }
}

object ArtModelFactory {
    const val CANCELLED_SOFT = 0xFFFFB4A3.toInt()
    const val CANCELLED_INK = 0xFF8F1D0C.toInt()

    private val SUBJECT_ARGB = intArrayOf(
        0xFF1FBF75.toInt(),
        0xFFFF7A1A.toInt(),
        0xFF6A47FF.toInt(),
        0xFFFF4D8D.toInt(),
        0xFF2D8CFF.toInt(),
        0xFF00B8D9.toInt(),
        0xFFA3D900.toInt()
    )
    private const val MUTED = 0xFF6B6B75.toInt()
    private val TIME_REGEX = Regex("^\\d{2}:\\d{2}$")

    fun subjectColorFor(courseKey: String, colorMap: Map<String, Int>): Int {
        if (courseKey.isBlank()) return MUTED
        val index = com.monkee.iservplan.data.SubjectColorManager.getPaletteIndex(courseKey, colorMap)
            .coerceIn(0, SUBJECT_ARGB.lastIndex)
        return SUBJECT_ARGB[index]
    }

    fun build(
        info: WidgetScheduleEngine.NextLessonInfo,
        snapshot: WidgetSnapshot,
        config: ArtWidgetConfig,
        style: ArtStyle,
        nowMillis: Long
    ): ArtLessonModel {
        val focus = info.focusLesson
        val courseKey = focus?.courseKey.orEmpty()
        val subjectColor = subjectColorFor(courseKey, snapshot.subjectColorMap)
        val start = focus?.startTime?.takeIf { TIME_REGEX.matches(it) }.orEmpty()
        val end = focus?.endTime?.takeIf { TIME_REGEX.matches(it) }.orEmpty()
        val hasRange = start.isNotBlank() && end.isNotBlank()
        val topTime = when (info.phase) {
            WidgetScheduleEngine.NextLessonPhase.IN_CLASS ->
                if (hasRange) "$start – $end" else info.timeText
            WidgetScheduleEngine.NextLessonPhase.CANCELLED,
            WidgetScheduleEngine.NextLessonPhase.BREAK,
            WidgetScheduleEngine.NextLessonPhase.FREE_PERIOD,
            WidgetScheduleEngine.NextLessonPhase.BEFORE_SCHOOL ->
                if (hasRange) "$start – $end" else info.timeText
            WidgetScheduleEngine.NextLessonPhase.SCHOOL_FINISHED,
            WidgetScheduleEngine.NextLessonPhase.NO_SCHOOL_DAY ->
                if (TIME_REGEX.matches(info.timeText)) {
                    listOf(info.timeCaption, info.timeText).filter { it.isNotBlank() }.joinToString(" · ")
                } else ""
            WidgetScheduleEngine.NextLessonPhase.NO_SCHEDULE -> ""
        }.trim()

        val palette = config.palette
        val hasPhoto = !config.imagePath.isNullOrBlank()
        val imagePath = if (hasPhoto) config.imagePath else null
        val visualAccent = when {
            style == ArtStyle.POSTER -> subjectColor
            hasPhoto && palette != null -> palette.accent
            style == ArtStyle.COVER -> ArtColors.contrastingAccent(subjectColor)
            else -> subjectColor
        }
        val deepTone = if (hasPhoto && palette != null) palette.deep else 0xFF07070B.toInt()
        val seedSubject = if (focus != null) focus.courseKey else info.subject
        val seedKey = "${seedSubject.trim().ifBlank { "kein-plan" }}|${Integer.toHexString(subjectColor)}"

        return ArtLessonModel(
            style = style,
            subject = info.subject.trim().ifBlank { "—" },
            status = info.statusLabel.trim().ifBlank { "—" },
            detail = info.detail.trim(),
            topTime = topTime,
            startTime = start,
            endTime = end,
            footer = info.footerText.trim(),
            progressPercent = info.progressPercent,
            countdownTargetEpochMillis = info.countdownTargetEpochMillis,
            countdownRemainingMillis = info.countdownTargetEpochMillis?.let { (it - nowMillis).coerceAtLeast(0L) },
            countdownLabel = info.countdownLabel?.trim()?.ifBlank { null } ?: "noch",
            staleLabel = staleLabel(snapshot.isStale, snapshot.cachedAtMillis, nowMillis),
            subjectColor = subjectColor,
            visualAccent = visualAccent,
            deepTone = deepTone,
            seedKey = seedKey,
            imagePath = imagePath,
            palette = if (hasPhoto) palette else null,
            focusDate = info.focusDate,
            phase = info.phase
        )
    }

    fun staleLabel(stale: Boolean, cachedAtMillis: Long, nowMillis: Long): String? {
        if (!stale) return null
        if (cachedAtMillis <= 0L) return "CACHE ALT"
        val days = ((nowMillis - cachedAtMillis).coerceAtLeast(0L) / 86_400_000L).toInt()
        return when {
            days <= 0 -> "CACHE ALT"
            days == 1 -> "CACHE ALT · 1 TAG"
            else -> "CACHE ALT · $days TAGE"
        }
    }

    fun description(model: ArtLessonModel): String {
        val parts = ArrayList<String>()
        parts.add("Nächste Stunde: ${model.subject}")
        val styleName = when (model.style) {
            ArtStyle.COVER -> "Cover"
            ArtStyle.POSTER -> "Poster"
            ArtStyle.EDITORIAL -> "Editorial"
        }
        parts.add("Stil $styleName")
        if (model.style != ArtStyle.POSTER && model.imagePath != null) parts.add("mit eigenem Foto")
        parts.add(model.status.lowercase().replaceFirstChar { it.uppercase() })
        if (model.detail.isNotBlank()) parts.add(model.detail)
        if (model.topTime.isNotBlank()) parts.add(model.topTime.replace("–", "bis"))
        if (model.progressPercent != null) parts.add("${model.progressPercent} % Fortschritt")
        model.countdownTargetEpochMillis?.let { parts.add("Countdown läuft") }
        if (model.footer.isNotBlank()) parts.add(model.footer)
        model.staleLabel?.let { parts.add("Cache alt") }
        return parts.joinToString(", ")
    }
}

/** Typography helpers shared by canvas painter and tests. */
object ArtTypography {
    private val COMPOUND_SUFFIXES = listOf(
        "WISSENSCHAFTEN", "WISSENSCHAFT", "GEMEINSCHAFTSKUNDE", "SOZIALKUNDE",
        "GESCHICHTE", "GEOGRAPHIE", "BIOLOGIE", "CHEMIE", "MATHEMATIK", "INFORMATIK",
        "WIRTSCHAFT", "PHYSIK", "KUNDE", "LEHRE", "TECHNIK", "RELIGION", "PHILOSOPHIE",
        "POLITIK", "MUSIK", "KUNST", "SPORT", "DEUTSCH", "ENGLISCH", "LATEIN", "SPANISCH", "FRANZÖSISCH"
    )

    private fun clean(raw: String): String =
        raw.replace(Regex("\\s+"), " ").trim()

    /** Splits one long compound word with a hyphen, e.g. Gemeinschafts- / kunde. */
    fun hyphenSplit(value: String): List<String> {
        val raw = clean(value)
        if (raw.isBlank()) return listOf("")
        val words = raw.split(" ").filter { it.isNotBlank() }
        if (words.size >= 2) return listOf(raw)
        if (raw.length <= 9) return listOf(raw)
        val upper = raw.uppercase()
        for (suffix in COMPOUND_SUFFIXES) {
            if (upper.length > suffix.length + 3 && upper.endsWith(suffix)) {
                val cut = raw.length - suffix.length
                return listOf(raw.take(cut) + "-", raw.drop(cut))
            }
        }
        // Prefer a split before the last consonant onset so the second line starts cleanly.
        for (cut in raw.length - 3 downTo 4) {
            val next = raw[cut].lowercaseChar()
            val before = raw[cut - 1].lowercaseChar()
            val pair = "$before$next"
            if (pair in setOf("sc", "ch", "ck", "ph", "th", "pf", "qu", "sh", "st", "sp")) continue
            val suffix = raw.substring(cut).lowercase()
            val startsWell = when {
                suffix.length == 1 -> true
                suffix.startsWith("sch") -> true
                suffix[0] in "aeiouäöü" -> false
                suffix.length >= 2 && suffix[1] in "aeiouäöü" -> true
                else -> false
            }
            if (startsWell) return listOf(raw.take(cut) + "-", raw.drop(cut))
        }
        val idx = (raw.length * 0.58f).roundToInt().coerceIn(4, raw.length - 3)
        return listOf(raw.take(idx) + "-", raw.drop(idx))
    }

    /** Two-line poster split, e.g. GEMEINSCHAFTS- / KUNDE. */
    fun posterLines(subject: String): List<String> {
        val raw = clean(subject).uppercase()
        if (raw.isBlank()) return listOf("")
        val words = raw.split(" ").filter { it.isNotBlank() }
        if (words.size >= 2) {
            val total = words.sumOf { it.length }
            var best = 1
            var bestDiff = Int.MAX_VALUE
            var acc = 0
            for (i in 0 until words.size - 1) {
                acc += words[i].length
                val diff = abs(total - 2 * acc)
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = i + 1
                }
            }
            return listOf(words.take(best).joinToString(" "), words.drop(best).joinToString(" "))
        }
        if (raw.length <= 9) return listOf(raw)
        val compound = splitCompound(raw)
        if (compound != null) return compound
        if (raw.length <= 11) return listOf(raw)
        val idx = (raw.length * 0.58f).roundToInt().coerceIn(4, raw.length - 3)
        return listOf(raw.take(idx) + "-", raw.drop(idx))
    }

    /** Editorial split: first line regular, optional second line (usually italic). */
    fun editorialLines(subject: String): List<String> {
        val raw = clean(subject)
        if (raw.isBlank()) return listOf("")
        val words = raw.split(" ").filter { it.isNotBlank() }
        if (words.size >= 2) {
            val joined = words.joinToString(" ")
            if (joined.length <= 13) return listOf(joined)
            val total = words.sumOf { it.length }
            var best = 1
            var bestDiff = Int.MAX_VALUE
            var acc = 0
            for (i in 0 until words.size - 1) {
                acc += words[i].length
                val diff = abs(total - 2 * acc)
                if (diff < bestDiff) {
                    bestDiff = diff
                    best = i + 1
                }
            }
            return listOf(words.take(best).joinToString(" "), words.drop(best).joinToString(" "))
        }
        if (raw.length <= 11) return listOf(raw)
        val upper = raw.uppercase()
        for (suffix in COMPOUND_SUFFIXES) {
            if (upper.length > suffix.length + 4 && upper.endsWith(suffix)) {
                val cut = raw.length - suffix.length
                return listOf(raw.take(cut) + "-", raw.drop(cut))
            }
        }
        val idx = (raw.length * 0.58f).roundToInt().coerceIn(4, raw.length - 3)
        return listOf(raw.take(idx) + "-", raw.drop(idx))
    }

    private fun splitCompound(upper: String): List<String>? {
        for (suffix in COMPOUND_SUFFIXES) {
            if (upper.length > suffix.length + 3 && upper.endsWith(suffix)) {
                val cut = upper.length - suffix.length
                return listOf(upper.take(cut) + "-", upper.drop(cut))
            }
        }
        return null
    }
}
