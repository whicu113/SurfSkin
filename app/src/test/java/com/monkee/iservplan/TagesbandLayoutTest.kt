package com.monkee.iservplan

import com.monkee.iservplan.data.BlockVisualState
import com.monkee.iservplan.data.FriendLaneState
import com.monkee.iservplan.data.SubjectColorManager
import com.monkee.iservplan.data.TagesbandCopy
import com.monkee.iservplan.data.TagesbandLayout
import com.monkee.iservplan.data.TimelineBlock
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.ui.theme.SubjectPalette
import com.monkee.iservplan.ui.theme.SubjectViolet
import com.monkee.iservplan.ui.theme.TagesbandInkLight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class TagesbandLayoutTest {

    private fun lesson(
        period: String,
        course: String,
        room: String = "1.01",
        status: LessonStatus = LessonStatus.NORMAL,
        day: String = "Donnerstag"
    ) = Lesson(
        day = day,
        period = period,
        course = course,
        subject = course,
        teacher = "",
        room = room,
        status = status
    )

    @Test
    fun `normal day merges consecutive same-course without break and caps lunch pause at 160dp`() {
        val lessons = listOf(
            lesson("01 07:55 08:40", "EK", "2.11"),
            lesson("03 09:45 10:30", "g1", "2.10"),
            lesson("04 10:30 11:15", "g1", "2.10"), // 0-min gap -> Doppelstunde
            lesson("08 14:20 15:05", "d3", "1.27"),
            lesson("09 15:10 15:55", "d3", "1.27")  // 5-min gap -> stays separate
        )

        val layout = TagesbandLayout.buildDayTimeline(
            lessons = lessons,
            isToday = true,
            nowTime = LocalTime.of(10, 52)
        )

        // EK (1), Freistunde (08:40-09:45), g1 (3-4 merged), Freistunde (11:15-14:20 -> capped 160dp), d3 (8), d3 (9)
        assertEquals(6, layout.blocks.size)
        val first = layout.blocks[0] as TimelineBlock.LessonBlock
        assertEquals(BlockVisualState.PAST, first.visualState)

        val current = layout.blocks[2] as TimelineBlock.LessonBlock
        assertEquals("09:45", current.startTimeText)
        assertEquals("11:15", current.endTimeText)
        assertEquals(BlockVisualState.CURRENT, current.visualState)
        assertEquals(23, current.remainingMinutes)

        val pause = layout.blocks[3] as TimelineBlock.PauseBlock
        assertEquals(160f, pause.heightDp, 0.01f)

        val d3a = layout.blocks[4] as TimelineBlock.LessonBlock
        val d3b = layout.blocks[5] as TimelineBlock.LessonBlock
        assertEquals(BlockVisualState.UPCOMING, d3a.visualState)
        // 5-min break = 5 * 1.25 = 6.25 dp
        assertEquals(6.25f, d3b.topDp - (d3a.topDp + d3a.heightDp), 0.01f)

        assertEquals("10:52", layout.nowTimeText)
        assertTrue(layout.nowMarkerYDp != null)
    }

    @Test
    fun `day with cancellation in middle sets cancelled state and subtitle`() {
        val lessons = listOf(
            lesson("01 07:55 08:40", "EK", "2.11"),
            lesson("03 09:45 10:30", "M3", "3.01", LessonStatus.CANCELLED),
            lesson("04 10:30 11:15", "M3", "3.01", LessonStatus.CANCELLED),
            lesson("08 14:20 15:05", "d3", "1.27")
        )

        val layout = TagesbandLayout.buildDayTimeline(lessons, isToday = false)
        val cancelled = layout.blocks.filterIsInstance<TimelineBlock.LessonBlock>()[1]
        assertEquals(BlockVisualState.CANCELLED, cancelled.visualState)
        assertNull(layout.nowMarkerYDp)

        val sub = TagesbandLayout.buildDaySubtitle(lessons, isToday = false)
        assertEquals("M3 fällt aus.", sub.boldPrefix)
        assertTrue(sub.rest.contains("08:40"))
        assertTrue(sub.rest.contains("14:20"))
    }

    @Test
    fun `first lessons cancelled yields delayed start subtitle`() {
        val lessons = listOf(
            lesson("01 07:55 08:40", "EK", status = LessonStatus.CANCELLED),
            lesson("03 09:45 10:30", "g1")
        )
        val sub = TagesbandLayout.buildDaySubtitle(lessons, isToday = true, nowTime = LocalTime.of(7, 30))
        assertEquals("Erst ab 09:45.", sub.boldPrefix)
        assertEquals(" Ausschlafen.", sub.rest)
    }

    @Test
    fun `single lesson day and empty day behave cleanly`() {
        val single = listOf(lesson("03 09:45 10:30", "ph"))
        val singleLayout = TagesbandLayout.buildDayTimeline(single, isToday = true, nowTime = LocalTime.of(8, 0))
        assertEquals(1, singleLayout.blocks.size)
        assertEquals(2, singleLayout.ticks.size)

        val emptyLayout = TagesbandLayout.buildDayTimeline(emptyList(), isToday = true)
        assertTrue(emptyLayout.blocks.isEmpty())
        assertEquals(TagesbandCopy.SUBTITLE_FREE_TODAY, TagesbandLayout.buildDaySubtitle(emptyList(), true).boldPrefix)
    }

    @Test
    fun `overlapping A-B week lessons render side by side without negative coordinates`() {
        val lessons = listOf(
            lesson("01 07:55 08:40", "ek"),
            lesson("01 07:55 08:40", "geo")
        )
        val layout = TagesbandLayout.buildDayTimeline(lessons, isToday = false)
        assertEquals(2, layout.blocks.size)
        val a = layout.blocks[0] as TimelineBlock.LessonBlock
        val b = layout.blocks[1] as TimelineBlock.LessonBlock
        assertEquals(2, a.laneCount)
        assertEquals(0, a.laneIndex)
        assertEquals(1, b.laneIndex)
        assertEquals(a.topDp, b.topDp, 0.01f)
    }

    @Test
    fun `countdown formatting matches spec for under and over 60 minutes`() {
        assertEquals("23 Min", TagesbandLayout.formatDurationCompact(23))
        assertEquals("1 Std. 05", TagesbandLayout.formatDurationCompact(65))
        assertEquals("in 8 Min", TagesbandLayout.formatStartsIn(8))
        assertEquals("in 2 Std. 10 Min", TagesbandLayout.formatStartsIn(130))
    }

    @Test
    fun `subject color assignment avoids same-day collisions and computes WCAG contrast`() {
        val dayLessons = listOf(
            lesson("01 07:55 08:40", "EK"),
            lesson("03 09:45 10:30", "g1"),
            lesson("05 11:30 12:15", "M3"),
            lesson("08 14:20 15:05", "d3")
        )
        val map = SubjectColorManager.ensureColorAssignments(
            courses = listOf("EK", "g1", "M3", "d3"),
            existingAssignments = emptyMap(),
            lessons = dayLessons
        )
        assertEquals(4, map.values.distinct().size)

        // Violet must get White text, all other palette colors get Ink (#111111)
        assertEquals(androidx.compose.ui.graphics.Color.White, SubjectColorManager.contrastTextColor(SubjectViolet))
        for (c in SubjectPalette) {
            val txt = SubjectColorManager.contrastTextColor(c)
            assertTrue(SubjectColorManager.contrastRatio(c, txt) >= 4.5)
            if (c != SubjectViolet) {
                assertEquals(TagesbandInkLight, txt)
            }
        }
    }

    @Test
    fun `friend lane shows mutual free chip when overlap exceeds 30 minutes`() {
        val myLessons = listOf(
            lesson("03 09:45 11:15", "g1"),
            lesson("08 14:20 15:50", "d3")
        )
        val friendLessons = listOf(
            lesson("03 09:45 11:15", "E1"),
            lesson("08 14:20 15:50", "M3")
        )
        val timeline = TagesbandLayout.buildDayTimeline(
            lessons = myLessons,
            isToday = false,
            friendLessons = friendLessons,
            friendName = "Mia"
        )
        val pause = timeline.blocks.filterIsInstance<TimelineBlock.PauseBlock>().first()
        assertEquals("Mia", pause.friendAlsoFreeName)

        val segments = TagesbandLayout.buildFriendLaneSegments(timeline, friendLessons)
        assertTrue(segments.any { it.state == FriendLaneState.MUTUAL_FREE })
        assertTrue(segments.any { it.state == FriendLaneState.FRIEND_LESSON })
    }

    @Test
    fun `week day tabs use Monday on weekend and cap color bars at 3`() {
        val saturday = LocalDate.of(2026, 12, 19)
        val tabs = TagesbandLayout.buildWeekDayTabs(
            today = saturday,
            lessonsByDayName = mapOf(
                "Montag" to listOf(
                    lesson("01 07:55 08:40", "EK", day = "Montag"),
                    lesson("02 08:45 09:30", "g1", day = "Montag"),
                    lesson("03 09:45 10:30", "M3", day = "Montag"),
                    lesson("04 10:30 11:15", "d3", day = "Montag")
                )
            ),
            colorAssignments = mapOf("EK" to 0, "g1" to 1, "M3" to 2, "d3" to 3)
        )
        assertEquals(5, tabs.size)
        assertEquals(LocalDate.of(2026, 12, 21), tabs.first().date)
        assertEquals(3, tabs.first().colorIndices.size)
        assertNotEquals(tabs.first().colorIndices[0], tabs.first().colorIndices[1])
    }
}
