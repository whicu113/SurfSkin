package com.monkee.iservplan.data

import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.model.WednesdayAbConfig
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/**
 * Pure Kotlin friend schedule overlap calculation for left-timeline avatars (no Compose dependency).
 */
object FriendOverlap {

    const val FRIEND_BUSY_MAJORITY = 0.5
    const val MAX_VISIBLE_FRIENDS = 3
    const val MAX_CARD_VISIBLE_FRIENDS = 8
    const val MAX_CARD_FRIEND_ROWS = 2

    data class CardFriendBadge(
        val friend: UserProfile,
        val colorIndex: Int,
        val initials: String
    )

    data class CardFriendGridLayout(
        val rows: List<List<CardFriendBadge>>,
        val overflowCount: Int,
        val maxPerRow: Int
    )

    /**
     * Central status classification:
     * - CANCELLED counts as FREE.
     * - NORMAL, EVA, SUBSTITUTION, ROOM_CHANGE, SHIFTED count as BUSY.
     */
    fun isLessonBusy(status: LessonStatus): Boolean = status != LessonStatus.CANCELLED

    enum class FriendTickState {
        HAS_LESSON,
        FREE
    }

    data class TickSection(
        val tickMinutes: Int,
        val endMinutes: Int,
        val myIsFree: Boolean,
        val myCourseCode: String? = null
    )

    data class FriendTickEntry(
        val tickMinutes: Int,
        val state: FriendTickState,
        val sameCourse: Boolean,
        val blockCourseCode: String? = null
    )

    data class FriendAvatarTimeline(
        val friend: UserProfile,
        val orderIndex: Int,
        val colorIndex: Int,
        val initials: String,
        val hasPlanDataForDay: Boolean,
        val mutualFreeSectionCount: Int,
        val tickStates: List<FriendTickEntry>
    )

    data class MultiFriendTimelineResult(
        val displayedFriends: List<FriendAvatarTimeline>,
        val overflowCount: Int
    ) {
        val hasAvatars: Boolean get() = displayedFriends.isNotEmpty()
    }

    internal data class TimedBusyLesson(
        val lesson: Lesson,
        val startMin: Int,
        val endMin: Int,
        val normalizedCourse: String,
        val normalizedTeacher: String
    )

    fun formatTwoLetterInitials(name: String): String {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return "?"
        val first = trimmed.substring(0, 1).uppercase()
        val second = if (trimmed.length > 1) trimmed.substring(1, 2).lowercase() else ""
        return first + second
    }

    /**
     * Maps [lessons] for [date] using [AbWeekCalendar] (returns empty on holidays),
     * optionally applying [wednesdayAbConfig] on Wednesdays.
     */
    fun mapLessonsForDate(
        lessons: List<Lesson>,
        date: LocalDate,
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<Lesson> {
        if (AbWeekCalendar.isHoliday(date, holidays)) return emptyList()
        return if (date.dayOfWeek == DayOfWeek.WEDNESDAY) {
            PlanParser.applyWednesdayAbFilter(lessons, date, wednesdayAbConfig, holidays)
        } else {
            lessons
        }
    }

    private fun extractTimedBusyLessons(lessons: List<Lesson>): List<TimedBusyLesson> {
        return lessons.mapNotNull { lesson ->
            if (!isLessonBusy(lesson.status)) return@mapNotNull null
            val info = PlanParser.resolvePeriodTime(lesson.period)
            val s = TagesbandLayout.parseMinutes(info.startTime) ?: return@mapNotNull null
            val e = TagesbandLayout.parseMinutes(info.endTime) ?: return@mapNotNull null
            if (e <= s) return@mapNotNull null
            val parsed = PlanParser.parseUserCourseEntry(lesson.course.ifBlank { lesson.subject })
            val normCourse = SubjectColorManager.normalizeCourseKey(
                parsed.subjectPart.ifBlank { lesson.course }
            )
            val normTeacher = (lesson.teacher.ifBlank { parsed.teacherPart }).trim().lowercase()
            TimedBusyLesson(
                lesson = lesson,
                startMin = s,
                endMin = e,
                normalizedCourse = normCourse,
                normalizedTeacher = normTeacher
            )
        }.sortedWith(compareBy({ it.startMin }, { it.endMin }))
    }

    internal fun isSameCourseIdentity(a: TimedBusyLesson, b: TimedBusyLesson): Boolean {
        if (a.normalizedCourse.isEmpty() || b.normalizedCourse.isEmpty()) return false
        val subjectMatches = PlanParser.checkSubjectMatch(a.normalizedCourse, b.normalizedCourse) ||
            PlanParser.checkSubjectMatch(b.normalizedCourse, a.normalizedCourse)
        if (!subjectMatches) return false
        if (a.normalizedTeacher.isNotEmpty() && b.normalizedTeacher.isNotEmpty()) {
            return a.normalizedTeacher == b.normalizedTeacher ||
                a.normalizedTeacher.contains(b.normalizedTeacher) ||
                b.normalizedTeacher.contains(a.normalizedTeacher)
        }
        return true
    }

    /**
     * Builds the tick sections from a day's [DayTimelineLayout].
     * Each non-final tick covers `[tick.minutes, nextTick.minutes)`.
     */
    fun buildTickSections(
        timeline: DayTimelineLayout,
        myDayLessons: List<Lesson>,
        date: LocalDate,
        myWednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<TickSection> {
        val ticks = timeline.ticks
        if (ticks.size < 2) return emptyList()

        val myMapped = mapLessonsForDate(myDayLessons, date, myWednesdayAbConfig, holidays)
        val myBusy = extractTimedBusyLessons(myMapped)

        val out = ArrayList<TickSection>(ticks.size - 1)
        for (i in 0 until ticks.size - 1) {
            val startMin = ticks[i].minutes
            val endMin = ticks[i + 1].minutes
            if (endMin <= startMin) continue

            val matchingBlock = timeline.blocks.firstOrNull {
                it is TimelineBlock.LessonBlock && it.startMinutes == startMin
            } as? TimelineBlock.LessonBlock

            val myLessonInWindow = myBusy.firstOrNull {
                max(startMin, it.startMin) < min(endMin, it.endMin)
            }
            val myIsFree = myLessonInWindow == null ||
                (matchingBlock != null && matchingBlock.visualState == BlockVisualState.CANCELLED)

            out.add(
                TickSection(
                    tickMinutes = startMin,
                    endMinutes = endMin,
                    myIsFree = myIsFree,
                    myCourseCode = if (!myIsFree) {
                        matchingBlock?.courseCode ?: myLessonInWindow?.lesson?.course
                    } else {
                        null
                    }
                )
            )
        }
        return out
    }

    /**
     * Computes tick states for one friend across [tickSections].
     */
    fun computeFriendTickTimeline(
        friend: UserProfile,
        orderIndex: Int,
        colorIndex: Int,
        friendDayLessons: List<Lesson>,
        myDayLessons: List<Lesson>,
        tickSections: List<TickSection>,
        date: LocalDate,
        myWednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        friendWednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): FriendAvatarTimeline {
        val initials = formatTwoLetterInitials(friend.name)
        val friendMapped = mapLessonsForDate(friendDayLessons, date, friendWednesdayAbConfig, holidays)
        val friendHasAnyTimed = friendMapped.any { lesson ->
            val info = PlanParser.resolvePeriodTime(lesson.period)
            val s = TagesbandLayout.parseMinutes(info.startTime)
            val e = TagesbandLayout.parseMinutes(info.endTime)
            s != null && e != null && e > s
        }

        if (!friendHasAnyTimed || tickSections.isEmpty()) {
            return FriendAvatarTimeline(
                friend = friend,
                orderIndex = orderIndex,
                colorIndex = colorIndex,
                initials = initials,
                hasPlanDataForDay = false,
                mutualFreeSectionCount = 0,
                tickStates = emptyList()
            )
        }

        val myMapped = mapLessonsForDate(myDayLessons, date, myWednesdayAbConfig, holidays)
        val myBusy = extractTimedBusyLessons(myMapped)
        val friendBusy = extractTimedBusyLessons(friendMapped)

        var mutualFreeCount = 0
        val entries = tickSections.map { sec ->
            val secDuration = (sec.endMinutes - sec.tickMinutes).coerceAtLeast(1)
            var busyOverlap = 0
            for (fb in friendBusy) {
                val oStart = max(sec.tickMinutes, fb.startMin)
                val oEnd = min(sec.endMinutes, fb.endMin)
                if (oEnd > oStart) {
                    busyOverlap += (oEnd - oStart)
                }
            }
            val state = if (busyOverlap > secDuration * FRIEND_BUSY_MAJORITY) {
                FriendTickState.HAS_LESSON
            } else {
                FriendTickState.FREE
            }

            if (sec.myIsFree && state == FriendTickState.FREE) {
                mutualFreeCount++
            }

            var sameCourse = false
            if (!sec.myIsFree && state == FriendTickState.HAS_LESSON) {
                val myInSec = myBusy.filter { max(sec.tickMinutes, it.startMin) < min(sec.endMinutes, it.endMin) }
                val frInSec = friendBusy.filter { max(sec.tickMinutes, it.startMin) < min(sec.endMinutes, it.endMin) }
                sameCourse = myInSec.any { ml ->
                    frInSec.any { fl ->
                        max(ml.startMin, fl.startMin) < min(ml.endMin, fl.endMin) &&
                            isSameCourseIdentity(ml, fl)
                    }
                }
            }

            FriendTickEntry(
                tickMinutes = sec.tickMinutes,
                state = state,
                sameCourse = sameCourse,
                blockCourseCode = sec.myCourseCode
            )
        }

        return FriendAvatarTimeline(
            friend = friend,
            orderIndex = orderIndex,
            colorIndex = colorIndex,
            initials = initials,
            hasPlanDataForDay = true,
            mutualFreeSectionCount = mutualFreeCount,
            tickStates = entries
        )
    }

    /**
     * Selects up to [MAX_VISIBLE_FRIENDS] (3) friends with the most mutually-free tick sections,
     * then preserves their original friend-list order so avatar positions remain stable all day.
     */
    fun computeMultiFriendTimeline(
        timeline: DayTimelineLayout,
        myDayLessons: List<Lesson>,
        friends: List<UserProfile>,
        allExtractedLessons: List<Lesson>,
        friendColorMap: Map<String, Int>,
        dayName: String,
        date: LocalDate,
        myWednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        friendLessonsProvider: ((UserProfile) -> List<Lesson>)? = null
    ): MultiFriendTimelineResult {
        if (friends.isEmpty() || timeline.ticks.size < 2) {
            return MultiFriendTimelineResult(emptyList(), 0)
        }

        val tickSections = buildTickSections(
            timeline = timeline,
            myDayLessons = myDayLessons,
            date = date,
            myWednesdayAbConfig = myWednesdayAbConfig,
            holidays = holidays
        )
        if (tickSections.isEmpty()) {
            return MultiFriendTimelineResult(emptyList(), 0)
        }

        val dayAllLessons = allExtractedLessons.filter {
            it.day.trim().equals(dayName, ignoreCase = true)
        }

        val activeTimelines = friends.mapIndexedNotNull { idx, friend ->
            val fLessons = friendLessonsProvider?.invoke(friend)
                ?: PlanParser.filterLessonsForCourses(dayAllLessons, friend.courses)
            val colorIdx = friendColorMap[friend.id] ?: (idx % 7)
            val res = computeFriendTickTimeline(
                friend = friend,
                orderIndex = idx,
                colorIndex = colorIdx,
                friendDayLessons = fLessons,
                myDayLessons = myDayLessons,
                tickSections = tickSections,
                date = date,
                myWednesdayAbConfig = myWednesdayAbConfig,
                holidays = holidays
            )
            if (res.hasPlanDataForDay) res else null
        }

        val topSelected = activeTimelines
            .sortedWith(
                compareByDescending<FriendAvatarTimeline> { it.mutualFreeSectionCount }
                    .thenBy { it.orderIndex }
            )
            .take(MAX_VISIBLE_FRIENDS)
            .sortedBy { it.orderIndex } // Keep display order stable along the friend list!

        val overflow = (activeTimelines.size - MAX_VISIBLE_FRIENDS).coerceAtLeast(0)
        return MultiFriendTimelineResult(
            displayedFriends = topSelected,
            overflowCount = overflow
        )
    }

    /**
     * Computes which friends share the same course for every non-cancelled lesson block on the card.
     * Reuses the exact same date mapping, busy classification, and case-strict [isSameCourseIdentity]
     * matching (LF uppercase vs BF lowercase + teacher disambiguation) as the left time axis.
     * Unlike the time axis, this is NOT capped at [MAX_VISIBLE_FRIENDS].
     */
    fun computeFriendsOnCourseCards(
        timeline: DayTimelineLayout,
        myDayLessons: List<Lesson>,
        friends: List<UserProfile>,
        allExtractedLessons: List<Lesson>,
        friendColorMap: Map<String, Int>,
        dayName: String,
        date: LocalDate,
        myWednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS,
        friendLessonsProvider: ((UserProfile) -> List<Lesson>)? = null
    ): Map<String, List<CardFriendBadge>> {
        if (friends.isEmpty() || timeline.blocks.isEmpty()) return emptyMap()

        val myMapped = mapLessonsForDate(myDayLessons, date, myWednesdayAbConfig, holidays)
        val myBusy = extractTimedBusyLessons(myMapped)
        if (myBusy.isEmpty()) return emptyMap()

        val dayAllLessons = allExtractedLessons.filter {
            it.day.trim().equals(dayName, ignoreCase = true)
        }

        val friendBusyList = friends.mapIndexed { idx, friend ->
            val fLessons = friendLessonsProvider?.invoke(friend)
                ?: PlanParser.filterLessonsForCourses(dayAllLessons, friend.courses)
            val fMapped = mapLessonsForDate(fLessons, date, WednesdayAbConfig(), holidays)
            val fBusy = extractTimedBusyLessons(fMapped)
            val colorIdx = friendColorMap[friend.id] ?: (idx % 7)
            Triple(friend, colorIdx, fBusy)
        }

        val out = linkedMapOf<String, List<CardFriendBadge>>()
        for (block in timeline.blocks) {
            if (block !is TimelineBlock.LessonBlock) continue
            if (block.visualState == BlockVisualState.CANCELLED || !isLessonBusy(block.status)) {
                out[block.id] = emptyList()
                continue
            }
            val blockMyLessons = myBusy.filter {
                max(block.startMinutes, it.startMin) < min(block.endMinutes, it.endMin)
            }
            if (blockMyLessons.isEmpty()) {
                out[block.id] = emptyList()
                continue
            }
            val matched = mutableListOf<CardFriendBadge>()
            for ((friend, colorIdx, fBusy) in friendBusyList) {
                val sharesCourse = blockMyLessons.any { ml ->
                    fBusy.any { fl ->
                        max(ml.startMin, fl.startMin) < min(ml.endMin, fl.endMin) &&
                            isSameCourseIdentity(ml, fl)
                    }
                }
                if (sharesCourse) {
                    matched.add(
                        CardFriendBadge(
                            friend = friend,
                            colorIndex = colorIdx,
                            initials = formatTwoLetterInitials(friend.name)
                        )
                    )
                }
            }
            out[block.id] = matched
        }
        return out
    }

    /**
     * Pure layout calculator for friend avatars inside a subject card's left column.
     * Guarantees no overlap across narrow widths (360dp) and large font scales (1.3x),
     * wraps cleanly into up to [maxRows] rows, and returns an overflow count for a `+N` chip.
     */
    fun layoutCardFriendBadges(
        badges: List<CardFriendBadge>,
        availableWidthDp: Float,
        fontScale: Float = 1f,
        maxVisible: Int = MAX_CARD_VISIBLE_FRIENDS,
        maxRows: Int = MAX_CARD_FRIEND_ROWS
    ): CardFriendGridLayout {
        if (badges.isEmpty() || maxRows <= 0) {
            return CardFriendGridLayout(emptyList(), 0, 0)
        }
        val safeFontScale = fontScale.coerceIn(0.85f, 1.8f)
        val avatarSizeDp = (22f * safeFontScale.coerceAtMost(1.25f))
        val gapDp = 4f
        val effectiveWidth = availableWidthDp.coerceAtLeast(avatarSizeDp)
        val perRow = (((effectiveWidth + gapDp) / (avatarSizeDp + gapDp)).toInt()).coerceAtLeast(1)
        val capacity = (perRow * maxRows).coerceAtMost(maxVisible.coerceAtLeast(1))

        val total = badges.size
        val needsOverflow = total > capacity
        val shownCount = if (needsOverflow) (capacity - 1).coerceAtLeast(1) else total
        val overflowCount = (total - shownCount).coerceAtLeast(0)
        val shown = badges.take(shownCount)

        val rows = shown.chunked(perRow)
        return CardFriendGridLayout(
            rows = rows,
            overflowCount = overflowCount,
            maxPerRow = perRow
        )
    }
}
