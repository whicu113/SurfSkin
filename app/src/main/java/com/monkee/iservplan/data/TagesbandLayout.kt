package com.monkee.iservplan.data

import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.max
import kotlin.math.min

enum class BlockVisualState {
    PAST,
    CURRENT,
    UPCOMING,
    CANCELLED,
    PAUSE
}

sealed interface TimelineBlock {
    val id: String
    val startMinutes: Int
    val endMinutes: Int
    val startTimeText: String
    val endTimeText: String
    val topDp: Float
    val heightDp: Float

    data class LessonBlock(
        override val id: String,
        override val startMinutes: Int,
        override val endMinutes: Int,
        override val startTimeText: String,
        override val endTimeText: String,
        override val topDp: Float,
        override val heightDp: Float,
        val courseCode: String,
        val subjectFullName: String,
        val room: String,
        val status: LessonStatus,
        val visualState: BlockVisualState,
        val progressFraction: Float,
        val remainingMinutes: Int,
        val startsInMinutes: Int?,
        val laneIndex: Int = 0,
        val laneCount: Int = 1
    ) : TimelineBlock

    data class PauseBlock(
        override val id: String,
        override val startMinutes: Int,
        override val endMinutes: Int,
        override val startTimeText: String,
        override val endTimeText: String,
        override val topDp: Float,
        override val heightDp: Float,
        val title: String,
        val durationMinutes: Int
    ) : TimelineBlock
}

data class TimeAxisTick(
    val timeText: String,
    val minutes: Int,
    val yDp: Float
)

data class TimelineYSegment(
    val startMinutes: Int,
    val endMinutes: Int,
    val startYDp: Float,
    val endYDp: Float
)

data class DayTimelineLayout(
    val blocks: List<TimelineBlock>,
    val ticks: List<TimeAxisTick>,
    val totalHeightDp: Float,
    val nowMarkerYDp: Float?,
    val nowTimeText: String?
)

data class DaySubtitle(
    val boldPrefix: String,
    val rest: String
)

data class WeekDayTab(
    val date: LocalDate,
    val dayName: String,
    val shortLabel: String,
    val dayOfMonth: Int,
    val isToday: Boolean,
    val colorIndices: List<Int>
)

object TagesbandLayout {

    const val DEFAULT_SCALE_DP_PER_MIN = 1.25f
    const val MIN_BLOCK_HEIGHT_DP = 44f
    const val MAX_PAUSE_HEIGHT_DP = 160f
    const val PAUSE_THRESHOLD_MINUTES = 45
    const val MUTUAL_FREE_CHIP_THRESHOLD_MINUTES = 30

    private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

    private data class TimedLesson(
        val lesson: Lesson,
        val startMin: Int,
        val endMin: Int,
        val startText: String,
        val endText: String
    )

    fun parseMinutes(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || m !in 0..59) return null
        return h * 60 + m
    }

    fun formatMinutes(totalMin: Int): String {
        val clamped = totalMin.coerceIn(0, 23 * 60 + 59)
        val h = clamped / 60
        val m = clamped % 60
        return "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"
    }

    /**
     * Formats durations >= 60 min as "1 Std. 05" and < 60 min as "23 Min".
     */
    fun formatDurationCompact(minutes: Int): String {
        val safe = minutes.coerceAtLeast(0)
        return if (safe >= 60) {
            val h = safe / 60
            val m = safe % 60
            "$h Std. ${m.toString().padStart(2, '0')}"
        } else {
            "$safe Min"
        }
    }

    fun formatStartsIn(minutes: Int): String {
        val safe = minutes.coerceAtLeast(1)
        return if (safe >= 60) {
            val h = safe / 60
            val m = safe % 60
            if (m == 0) "in $h Std." else "in $h Std. ${m.toString().padStart(2, '0')} Min"
        } else {
            "in $safe Min"
        }
    }

    fun resolveSubjectFullName(courseCode: String): String {
        val parsed = PlanParser.parseUserCourseEntry(courseCode).subjectPart
            .ifBlank { courseCode.trim() }
        val base = parsed.takeWhile { it.isLetter() }.lowercase()
        return when (base) {
            "m", "mat", "math", "mathe", "mathematik" -> "Mathe"
            "d", "deu", "deutsch" -> "Deutsch"
            "e", "eng", "engl", "englisch" -> "Englisch"
            "f", "franz", "französisch", "franzoesisch" -> "Französisch"
            "l", "lat", "latein" -> "Latein"
            "spa", "span", "spanisch" -> "Spanisch"
            "ph", "phy", "phys", "physik" -> "Physik"
            "ch", "che", "chem", "chemie" -> "Chemie"
            "bio", "biol", "biologie" -> "Biologie"
            "g", "ges", "gesch", "geschichte" -> "Geschichte"
            "gk", "gem", "gemeinschaftskunde", "pol", "politik" -> "Gemeinschaftskunde"
            "geo", "ek", "erd", "erdkunde", "geographie" -> "Erdkunde"
            "bk", "ku", "kunst", "bildendekunst" -> "Kunst"
            "mu", "mus", "musik" -> "Musik"
            "s", "sp", "spo", "sport" -> "Sport"
            "et", "eth", "ethik" -> "Ethik"
            "re", "ev", "evr", "rk", "rkr", "rel", "religion" -> "Religion"
            "inf", "info", "informatik" -> "Informatik"
            "nwt" -> "NwT"
            "wbs", "wir", "wipö", "wirtschaft" -> "Wirtschaft"
            "ast", "astro", "astronomie" -> "Astronomie"
            "psy", "psych", "psychologie" -> "Psychologie"
            "lit", "literatur" -> "Literatur"
            "phil", "philosophie" -> "Philosophie"
            else -> parsed
        }
    }

    private fun isLunchPauseWindow(startMin: Int, endMin: Int): Boolean {
        // AMG Stuttgart Mittagspause is 13:05–14:20 (785–860); allow small variations (12:45–14:30)
        return startMin in (12 * 60 + 45)..(13 * 60 + 35) &&
            endMin >= (13 * 60 + 45)
    }

    private fun toTimedLessons(lessons: List<Lesson>): List<TimedLesson> {
        return lessons.mapNotNull { lesson ->
            val info = PlanParser.resolvePeriodTime(lesson.period)
            val s = parseMinutes(info.startTime) ?: return@mapNotNull null
            val e = parseMinutes(info.endTime) ?: return@mapNotNull null
            if (e <= s) return@mapNotNull null
            TimedLesson(
                lesson = lesson,
                startMin = s,
                endMin = e,
                startText = info.startTime,
                endText = info.endTime
            )
        }.sortedWith(compareBy<TimedLesson>({ it.startMin }, { it.endMin }, { it.lesson.course }))
    }

    private fun mergeConsecutiveSameCourse(sorted: List<TimedLesson>): List<TimedLesson> {
        if (sorted.isEmpty()) return emptyList()
        val merged = ArrayList<TimedLesson>(sorted.size)
        for (curr in sorted) {
            val prev = merged.lastOrNull()
            if (prev != null &&
                prev.endMin == curr.startMin &&
                SubjectColorManager.normalizeCourseKey(prev.lesson.course) ==
                SubjectColorManager.normalizeCourseKey(curr.lesson.course) &&
                (prev.lesson.status == LessonStatus.CANCELLED) ==
                (curr.lesson.status == LessonStatus.CANCELLED)
            ) {
                val combinedStatus = if (prev.lesson.status == LessonStatus.NORMAL) {
                    curr.lesson.status
                } else {
                    prev.lesson.status
                }
                val combinedRoom = prev.lesson.room.ifBlank { curr.lesson.room }
                merged[merged.lastIndex] = prev.copy(
                    lesson = prev.lesson.copy(status = combinedStatus, room = combinedRoom),
                    endMin = curr.endMin,
                    endText = curr.endText
                )
            } else {
                merged.add(curr)
            }
        }
        return merged
    }

    /**
     * Pure layout function: converts a day's [lessons] into positioned [TimelineBlock]s,
     * [TimeAxisTick]s, and an optional live now-marker Y coordinate.
     */
    fun buildDayTimeline(
        lessons: List<Lesson>,
        isToday: Boolean,
        nowTime: LocalTime = LocalTime.now(),
        scaleDpPerMin: Float = DEFAULT_SCALE_DP_PER_MIN,
        minBlockHeightDp: Float = MIN_BLOCK_HEIGHT_DP,
        maxPauseHeightDp: Float = MAX_PAUSE_HEIGHT_DP
    ): DayTimelineLayout {
        val sorted = mergeConsecutiveSameCourse(toTimedLessons(lessons))
        if (sorted.isEmpty()) {
            return DayTimelineLayout(
                blocks = emptyList(),
                ticks = emptyList(),
                totalHeightDp = 0f,
                nowMarkerYDp = null,
                nowTimeText = null
            )
        }

        val nowMin = nowTime.hour * 60 + nowTime.minute

        val blocks = ArrayList<TimelineBlock>()
        val ticks = ArrayList<TimeAxisTick>()
        var cursorY = 0f
        var cursorMin = sorted.first().startMin

        // Find the next upcoming non-cancelled lesson for "in X Min" countdown (when in break / before school)
        val hasCurrentLesson = isToday && sorted.any {
            it.lesson.status != LessonStatus.CANCELLED && nowMin in it.startMin until it.endMin
        }
        val nextUpcomingStartMin = if (isToday && !hasCurrentLesson) {
            sorted.firstOrNull {
                it.lesson.status != LessonStatus.CANCELLED && it.startMin > nowMin
            }?.startMin
        } else {
            null
        }

        // Group overlapping lessons into simultaneous clusters so A/B conflicts render side-by-side cleanly
        var i = 0
        while (i < sorted.size) {
            val item = sorted[i]
            val gapMin = item.startMin - cursorMin
            if (gapMin > 0) {
                if (gapMin >= PAUSE_THRESHOLD_MINUTES) {
                    ticks.add(TimeAxisTick(formatMinutes(cursorMin), cursorMin, cursorY))
                    val pauseHeight = min(gapMin * scaleDpPerMin, maxPauseHeightDp)
                    blocks.add(
                        TimelineBlock.PauseBlock(
                            id = "pause_${cursorMin}_${item.startMin}",
                            startMinutes = cursorMin,
                            endMinutes = item.startMin,
                            startTimeText = formatMinutes(cursorMin),
                            endTimeText = item.startText,
                            topDp = cursorY,
                            heightDp = pauseHeight,
                            title = if (isLunchPauseWindow(cursorMin, item.startMin)) {
                                TagesbandCopy.PAUSE_LUNCH
                            } else {
                                TagesbandCopy.PAUSE_FREE
                            },
                            durationMinutes = gapMin
                        )
                    )
                    cursorY += pauseHeight
                } else {
                    cursorY += gapMin * scaleDpPerMin
                }
                cursorMin = item.startMin
            }

            // Collect any simultaneous/overlapping lessons starting before this cluster ends
            val cluster = mutableListOf(item)
            var clusterEndMin = item.endMin
            var j = i + 1
            while (j < sorted.size && sorted[j].startMin < clusterEndMin) {
                cluster.add(sorted[j])
                clusterEndMin = max(clusterEndMin, sorted[j].endMin)
                j++
            }

            ticks.add(TimeAxisTick(item.startText, item.startMin, cursorY))

            var maxClusterBottomY = cursorY
            val laneCount = cluster.size
            cluster.forEachIndexed { laneIdx, entry ->
                val offsetTopDp = (entry.startMin - item.startMin).coerceAtLeast(0) * scaleDpPerMin
                val rawHeight = (entry.endMin - entry.startMin) * scaleDpPerMin
                val blockHeight = max(rawHeight, minBlockHeightDp)
                val blockTop = cursorY + offsetTopDp
                maxClusterBottomY = max(maxClusterBottomY, blockTop + blockHeight)

                val visualState = when {
                    entry.lesson.status == LessonStatus.CANCELLED -> BlockVisualState.CANCELLED
                    !isToday -> BlockVisualState.UPCOMING
                    nowMin >= entry.endMin -> BlockVisualState.PAST
                    nowMin in entry.startMin until entry.endMin -> BlockVisualState.CURRENT
                    else -> BlockVisualState.UPCOMING
                }

                val duration = (entry.endMin - entry.startMin).coerceAtLeast(1)
                val progress = if (visualState == BlockVisualState.CURRENT) {
                    ((nowMin - entry.startMin).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }
                val remaining = if (visualState == BlockVisualState.CURRENT) {
                    (entry.endMin - nowMin).coerceAtLeast(0)
                } else {
                    0
                }
                val startsIn = if (visualState == BlockVisualState.UPCOMING &&
                    nextUpcomingStartMin != null &&
                    entry.startMin == nextUpcomingStartMin
                ) {
                    (entry.startMin - nowMin).coerceAtLeast(1)
                } else {
                    null
                }

                blocks.add(
                    TimelineBlock.LessonBlock(
                        id = "lesson_${entry.startMin}_${entry.lesson.course}_$laneIdx",
                        startMinutes = entry.startMin,
                        endMinutes = entry.endMin,
                        startTimeText = entry.startText,
                        endTimeText = entry.endText,
                        topDp = blockTop,
                        heightDp = blockHeight,
                        courseCode = entry.lesson.course.ifBlank { entry.lesson.subject },
                        subjectFullName = resolveSubjectFullName(entry.lesson.course.ifBlank { entry.lesson.subject }),
                        room = entry.lesson.room.trim(),
                        status = entry.lesson.status,
                        visualState = visualState,
                        progressFraction = progress,
                        remainingMinutes = remaining,
                        startsInMinutes = startsIn,
                        laneIndex = laneIdx,
                        laneCount = laneCount
                    )
                )
            }

            cursorY = maxClusterBottomY
            cursorMin = clusterEndMin
            i = j
        }

        // End-of-day time tick
        val lastEndMin = sorted.maxOf { it.endMin }
        ticks.add(TimeAxisTick(formatMinutes(lastEndMin), lastEndMin, cursorY))

        val nowMarkerY = if (isToday) {
            interpolateYForMinute(nowMin, blocks, sorted.first().startMin, lastEndMin, cursorY)
        } else {
            null
        }

        return DayTimelineLayout(
            blocks = blocks,
            ticks = ticks,
            totalHeightDp = cursorY,
            nowMarkerYDp = nowMarkerY,
            nowTimeText = if (nowMarkerY != null) nowTime.format(TIME_FMT) else null
        )
    }

    private fun interpolateYForMinute(
        minute: Int,
        blocks: List<TimelineBlock>,
        dayStartMin: Int,
        dayEndMin: Int,
        totalHeightDp: Float
    ): Float? {
        if (blocks.isEmpty()) return null
        if (minute < dayStartMin || minute > dayEndMin) return null

        // Check if inside any block (lesson or pause)
        for (b in blocks) {
            if (minute in b.startMinutes..b.endMinutes) {
                val span = (b.endMinutes - b.startMinutes).coerceAtLeast(1)
                val frac = ((minute - b.startMinutes).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                return b.topDp + frac * b.heightDp
            }
        }
        // Otherwise inside a <45m gap between two blocks
        for (idx in 0 until blocks.size - 1) {
            val a = blocks[idx]
            val b = blocks[idx + 1]
            if (minute in a.endMinutes..b.startMinutes) {
                val gapSpan = (b.startMinutes - a.endMinutes).coerceAtLeast(1)
                val frac = ((minute - a.endMinutes).toFloat() / gapSpan.toFloat()).coerceIn(0f, 1f)
                val aBottom = a.topDp + a.heightDp
                return aBottom + frac * (b.topDp - aBottom)
            }
        }
        return totalHeightDp
    }

    /**
     * Builds a piecewise-linear time -> Y (in dp) mapping from placed blocks and gaps,
     * preserving exact alignment even when blocks grow beyond nominal height (e.g. 45-min card or large font).
     */
    fun buildTimeToYSegments(
        blocks: List<TimelineBlock>,
        placedTopDp: List<Float>,
        placedHeightDp: List<Float>,
        scaleDpPerMin: Float = DEFAULT_SCALE_DP_PER_MIN
    ): List<TimelineYSegment> {
        if (blocks.isEmpty()) return emptyList()
        val out = ArrayList<TimelineYSegment>(blocks.size * 2)
        for (i in blocks.indices) {
            val b = blocks[i]
            val top = placedTopDp[i]
            val h = placedHeightDp[i]
            if (i > 0) {
                val prev = blocks[i - 1]
                val prevBottom = placedTopDp[i - 1] + placedHeightDp[i - 1]
                if (b.startMinutes > prev.endMinutes) {
                    out.add(TimelineYSegment(prev.endMinutes, b.startMinutes, prevBottom, top))
                }
            }
            // Skip duplicate segment if an A/B cluster shares the exact same time window
            val prevSeg = out.lastOrNull()
            if (prevSeg == null || prevSeg.startMinutes != b.startMinutes || prevSeg.endMinutes != b.endMinutes) {
                out.add(TimelineYSegment(b.startMinutes, b.endMinutes, top, top + h))
            }
        }
        return out
    }

    /**
     * Maps any [minute] to its exact Y position in dp using [segments], extrapolating linearly
     * before the first or after the last segment at [scaleDpPerMin].
     */
    fun mapMinuteToYDp(
        minute: Int,
        segments: List<TimelineYSegment>,
        scaleDpPerMin: Float = DEFAULT_SCALE_DP_PER_MIN
    ): Float {
        if (segments.isEmpty()) return 0f
        val first = segments.first()
        if (minute <= first.startMinutes) {
            return first.startYDp - (first.startMinutes - minute) * scaleDpPerMin
        }
        for (seg in segments) {
            if (minute in seg.startMinutes..seg.endMinutes) {
                val span = (seg.endMinutes - seg.startMinutes).coerceAtLeast(1)
                val frac = (minute - seg.startMinutes).toFloat() / span.toFloat()
                return seg.startYDp + frac * (seg.endYDp - seg.startYDp)
            }
        }
        val last = segments.last()
        return last.endYDp + (minute - last.endMinutes) * scaleDpPerMin
    }

    /**
     * Generates the two-part subtitle with personality based on the day's schedule.
     */
    fun buildDaySubtitle(
        lessons: List<Lesson>,
        isToday: Boolean,
        nowTime: LocalTime = LocalTime.now()
    ): DaySubtitle {
        val sorted = mergeConsecutiveSameCourse(toTimedLessons(lessons))
        if (sorted.isEmpty()) {
            return DaySubtitle(TagesbandCopy.SUBTITLE_FREE_TODAY, "")
        }

        val active = sorted.filter { it.lesson.status != LessonStatus.CANCELLED }
        val cancelled = sorted.filter { it.lesson.status == LessonStatus.CANCELLED }

        if (active.isEmpty()) {
            return DaySubtitle(TagesbandCopy.SUBTITLE_FREE_TODAY, "")
        }

        val nowMin = nowTime.hour * 60 + nowTime.minute
        if (isToday && nowMin >= active.last().endMin) {
            return DaySubtitle(TagesbandCopy.SUBTITLE_DONE_TODAY, "")
        }

        // First lessons cancelled (delayed start)
        val firstAllStart = sorted.first().startMin
        val firstActive = active.first()
        if (firstActive.startMin > firstAllStart && cancelled.any { it.startMin < firstActive.startMin }) {
            val (b, r) = TagesbandCopy.subtitleFirstCancelled(firstActive.startText)
            return DaySubtitle(b, r)
        }

        // Any cancelled lesson during the day
        if (cancelled.isNotEmpty()) {
            val firstCancel = cancelled.first()
            val prevActiveEnd = active.lastOrNull { it.endMin <= firstCancel.startMin }?.endText
                ?: firstCancel.startText
            val nextActiveStart = active.firstOrNull { it.startMin >= firstCancel.endMin }?.startText
                ?: ""
            val courseNames = cancelled.map { it.lesson.course.ifBlank { it.lesson.subject } }
                .distinct()
                .joinToString(", ")
            val (b, r) = TagesbandCopy.subtitleCancelledWithWindow(
                cancelledCourses = courseNames,
                freeFrom = prevActiveEnd,
                freeUntil = nextActiveStart
            )
            return DaySubtitle(b, r)
        }

        val (b, r) = TagesbandCopy.subtitleNormalDay(active.first().startText, active.last().endText)
        return DaySubtitle(b, r)
    }

    /**
     * Builds the 5 weekday tabs (Mo–Fr) from real calendar dates (weekend shows upcoming Monday's week).
     */
    fun buildWeekDayTabs(
        today: LocalDate = LocalDate.now(),
        lessonsByDayName: Map<String, List<Lesson>>,
        colorAssignments: Map<String, Int>
    ): List<WeekDayTab> {
        val monday = when (today.dayOfWeek) {
            DayOfWeek.SATURDAY -> today.plusDays(2)
            DayOfWeek.SUNDAY -> today.plusDays(1)
            else -> today.with(DayOfWeek.MONDAY)
        }

        val names = listOf(
            "Montag" to "Mo",
            "Dienstag" to "Di",
            "Mittwoch" to "Mi",
            "Donnerstag" to "Do",
            "Freitag" to "Fr"
        )

        return names.mapIndexed { idx, (fullName, shortName) ->
            val date = monday.plusDays(idx.toLong())
            val dayLessons = lessonsByDayName[fullName].orEmpty()
                .filter { it.status != LessonStatus.CANCELLED }
            val distinctColors = dayLessons
                .map { SubjectColorManager.getPaletteIndex(it.course, colorAssignments) }
                .distinct()
                .take(3)
            WeekDayTab(
                date = date,
                dayName = fullName,
                shortLabel = shortName,
                dayOfMonth = date.dayOfMonth,
                isToday = date == today,
                colorIndices = distinctColors
            )
        }
    }
}
