package com.monkee.iservplan.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.TagesbandInkLight
import kotlin.math.pow

/**
 * Deterministic, persistent subject-color assignment and WCAG 4.5:1 contrast calculation.
 */
object SubjectColorManager {

    /**
     * Normalizes a course string so "12 M3 (Ab)" and "M3" map to the same base course key
     * while strictly preserving uppercase (Leistungsfach) vs lowercase (Basisfach).
     */
    fun normalizeCourseKey(course: String): String {
        val parsed = PlanParser.parseUserCourseEntry(course)
        val base = parsed.subjectPart.ifBlank { course.trim() }
        return base.trim()
    }

    /**
     * Ensures every course in [courses] has a persisted palette index in [existingAssignments].
     * Avoids assigning the same color to two courses on the same day while palette colors remain free.
     */
    fun ensureColorAssignments(
        courses: List<String>,
        existingAssignments: Map<String, Int>,
        lessons: List<Lesson> = emptyList()
    ): Map<String, Int> {
        val result = LinkedHashMap<String, Int>(existingAssignments)
        val paletteSize = SubjectPalette.size

        // Group course keys that appear together on the same day
        val coOccurringByKey = HashMap<String, MutableSet<String>>()
        val lessonsByDay = lessons.groupBy { it.day.trim() }
        for ((_, dayLessons) in lessonsByDay) {
            val dayKeys = dayLessons.map { normalizeCourseKey(it.course) }.filter { it.isNotEmpty() }.distinct()
            for (k in dayKeys) {
                val peers = coOccurringByKey.getOrPut(k) { HashSet() }
                peers.addAll(dayKeys)
                peers.remove(k)
            }
        }

        val usedCounts = IntArray(paletteSize)
        for ((_, idx) in result) {
            if (idx in 0 until paletteSize) usedCounts[idx]++
        }

        for (course in courses) {
            val key = normalizeCourseKey(course)
            if (key.isEmpty() || result.containsKey(key)) continue

            val peerColors = coOccurringByKey[key].orEmpty()
                .mapNotNull { result[it] }
                .toSet()

            // Prefer a color not used by any course on the same day, breaking ties by least-used overall
            val freeOnSameDay = (0 until paletteSize).filter { it !in peerColors }
            val chosen = if (freeOnSameDay.isNotEmpty()) {
                freeOnSameDay.minByOrNull { usedCounts[it] } ?: 0
            } else {
                (0 until paletteSize).minByOrNull { usedCounts[it] } ?: 0
            }
            result[key] = chosen
            usedCounts[chosen]++
        }
        return result
    }

    fun getPaletteIndex(
        course: String,
        assignments: Map<String, Int>
    ): Int {
        val key = normalizeCourseKey(course)
        val saved = assignments[key]
        if (saved != null && saved in SubjectPalette.indices) return saved
        val hash = key.fold(0) { acc, ch -> (acc * 31 + ch.code) and 0x7FFFFFFF }
        return hash % SubjectPalette.size
    }

    fun getSubjectColor(
        course: String,
        assignments: Map<String, Int>
    ): Color {
        return SubjectPalette[getPaletteIndex(course, assignments)]
    }

    /**
     * Mixes a subject color 60% toward white (used for past/finished lessons).
     */
    fun getPastSubjectColor(baseColor: Color, isDark: Boolean): Color {
        return if (isDark) {
            lerp(baseColor, Color(0xFF1A1D24), 0.55f)
        } else {
            lerp(baseColor, Color.White, 0.60f)
        }
    }

    /**
     * Computes relative luminance per WCAG 2.1.
     */
    fun relativeLuminance(color: Color): Double {
        fun linearize(channel: Float): Double {
            val c = channel.toDouble()
            return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * linearize(color.red) +
            0.7152 * linearize(color.green) +
            0.0722 * linearize(color.blue)
    }

    fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    /**
     * Returns Ink (#111111) or White (#FFFFFF), whichever achieves >= 4.5:1 contrast.
     * Reference: Violet (#6A47FF) gets white text, all other palette colors get Ink.
     */
    fun contrastTextColor(background: Color): Color {
        val ink = TagesbandInkLight
        val white = Color.White
        val inkRatio = contrastRatio(background, ink)
        val whiteRatio = contrastRatio(background, white)
        return when {
            inkRatio >= 4.5 -> ink
            whiteRatio >= 4.5 -> white
            whiteRatio > inkRatio -> white
            else -> ink
        }
    }
}
