package com.monkee.iservplan

import com.monkee.iservplan.data.AbWeekCalendar
import com.monkee.iservplan.data.FriendOverlap
import com.monkee.iservplan.data.HolidayKind
import com.monkee.iservplan.data.HolidayPeriod
import com.monkee.iservplan.data.SchoolWeekType
import com.monkee.iservplan.data.TagesbandLayout
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.model.WednesdayAbConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FriendOverlapTest {

    private fun lesson(
        period: String,
        course: String,
        teacher: String = "",
        status: LessonStatus = LessonStatus.NORMAL,
        day: String = "Donnerstag"
    ) = Lesson(
        day = day,
        period = period,
        course = course,
        subject = course,
        teacher = teacher,
        room = "1.01",
        status = status,
        info = "12 $course $teacher 1.01"
    )

    private val thursday = LocalDate.of(2026, 12, 17)
    private val christian = UserProfile(id = "f_ch", name = "Christian", isOwn = false, courses = listOf("g1", "EK"))

    @Test
    fun `initials format first upper second lower`() {
        assertEquals("Ch", FriendOverlap.formatTwoLetterInitials("Christian"))
        assertEquals("Mi", FriendOverlap.formatTwoLetterInitials("mia"))
        assertEquals("A", FriendOverlap.formatTwoLetterInitials("A"))
    }

    @Test
    fun `same time same course sets sameCourse true and HAS_LESSON`() {
        val myLessons = listOf(lesson("03 09:45 11:15", "g1", teacher = "Mr"))
        val friendLessons = listOf(lesson("03 09:45 11:15", "g1", teacher = "Mr"))
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false)

        val multi = FriendOverlap.computeMultiFriendTimeline(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = listOf(christian),
            allExtractedLessons = friendLessons,
            friendColorMap = mapOf("f_ch" to 2),
            dayName = "Donnerstag",
            date = thursday
        )

        assertTrue(multi.hasAvatars)
        val tick = multi.displayedFriends.first().tickStates.first()
        assertEquals(FriendOverlap.FriendTickState.HAS_LESSON, tick.state)
        assertTrue(tick.sameCourse)
        assertEquals("g1", tick.blockCourseCode)
        assertEquals(2, multi.displayedFriends.first().colorIndex)
    }

    @Test
    fun `same time different course sets HAS_LESSON with sameCourse false`() {
        val myLessons = listOf(lesson("03 09:45 11:15", "g1", teacher = "Mr"))
        val friendLessons = listOf(lesson("03 09:45 11:15", "EK", teacher = "Ab"))
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false)

        val multi = FriendOverlap.computeMultiFriendTimeline(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = listOf(christian),
            allExtractedLessons = friendLessons,
            friendColorMap = emptyMap(),
            dayName = "Donnerstag",
            date = thursday
        )

        val tick = multi.displayedFriends.first().tickStates.first()
        assertEquals(FriendOverlap.FriendTickState.HAS_LESSON, tick.state)
        assertFalse(tick.sameCourse)
    }

    @Test
    fun `FRIEND_BUSY_MAJORITY 0_5 classifies 50 percent or less as FREE and over 50 percent as HAS_LESSON`() {
        // Section is 09:45-11:15 (90 min).
        val myLessons = listOf(lesson("03 09:45 11:15", "g1"))
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false)
        val sections = FriendOverlap.buildTickSections(timeline, myLessons, thursday)

        // Friend busy 09:45-10:30 (45 min = exactly 50% -> NOT > 0.5 -> FREE)
        val halfBusy = FriendOverlap.computeFriendTickTimeline(
            friend = christian,
            orderIndex = 0,
            colorIndex = 0,
            friendDayLessons = listOf(lesson("03 09:45 10:30", "EK")),
            myDayLessons = myLessons,
            tickSections = sections,
            date = thursday
        )
        assertEquals(FriendOverlap.FriendTickState.FREE, halfBusy.tickStates.first().state)

        // Friend busy 09:45-10:31 (46 min > 50% -> HAS_LESSON)
        val majorityBusy = FriendOverlap.computeFriendTickTimeline(
            friend = christian,
            orderIndex = 0,
            colorIndex = 0,
            friendDayLessons = listOf(lesson("03 09:45 10:31", "EK")),
            myDayLessons = myLessons,
            tickSections = sections,
            date = thursday
        )
        assertEquals(FriendOverlap.FriendTickState.HAS_LESSON, majorityBusy.tickStates.first().state)
    }

    @Test
    fun `cancelled counts as FREE and EVA counts as BUSY`() {
        assertFalse(FriendOverlap.isLessonBusy(LessonStatus.CANCELLED))
        assertTrue(FriendOverlap.isLessonBusy(LessonStatus.EVA))
        assertTrue(FriendOverlap.isLessonBusy(LessonStatus.SUBSTITUTION))
        assertTrue(FriendOverlap.isLessonBusy(LessonStatus.ROOM_CHANGE))
        assertTrue(FriendOverlap.isLessonBusy(LessonStatus.SHIFTED))

        val myLessons = listOf(
            lesson("01 07:55 08:40", "EK", status = LessonStatus.CANCELLED),
            lesson("03 09:45 11:15", "g1")
        )
        val friendLessons = listOf(
            lesson("01 07:55 08:40", "EK", status = LessonStatus.CANCELLED),
            lesson("03 09:45 11:15", "g1", status = LessonStatus.EVA)
        )
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false)
        val multi = FriendOverlap.computeMultiFriendTimeline(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = listOf(christian),
            allExtractedLessons = friendLessons,
            friendColorMap = emptyMap(),
            dayName = "Donnerstag",
            date = thursday
        )

        val states = multi.displayedFriends.first().tickStates
        // Tick 0 (07:55): cancelled -> FREE
        assertEquals(FriendOverlap.FriendTickState.FREE, states[0].state)
        // Tick 1 (08:40 pause): FREE
        assertEquals(FriendOverlap.FriendTickState.FREE, states[1].state)
        // Tick 2 (09:45): EVA -> HAS_LESSON
        assertEquals(FriendOverlap.FriendTickState.HAS_LESSON, states[2].state)
    }

    @Test
    fun `A-B week mapping via AbWeekCalendar applies to Wednesday ticks`() {
        val holidays = listOf(
            HolidayPeriod("2026/27", HolidayKind.HERBST, LocalDate.of(2026, 10, 26), LocalDate.of(2026, 10, 30))
        )
        val wedA = LocalDate.of(2026, 11, 4)
        assertEquals(SchoolWeekType.A, AbWeekCalendar.getWeekType(wedA, holidays))

        val myWed = listOf(
            lesson("01 07:55 09:30", "ek", day = "Mittwoch"),
            lesson("03 09:45 11:15", "M3", day = "Mittwoch")
        )
        val friendWed = listOf(
            lesson("01 07:55 09:30", "bio", day = "Mittwoch"),
            lesson("03 09:45 11:15", "d3", day = "Mittwoch")
        )
        val timeline = TagesbandLayout.buildDayTimeline(myWed, isToday = false)
        val sections = FriendOverlap.buildTickSections(timeline, myWed, wedA, holidays = holidays)

        val res = FriendOverlap.computeFriendTickTimeline(
            friend = christian,
            orderIndex = 0,
            colorIndex = 0,
            friendDayLessons = friendWed,
            myDayLessons = myWed,
            tickSections = sections,
            date = wedA,
            friendWednesdayAbConfig = WednesdayAbConfig(enabled = true, weekACourse = "", weekBCourse = "bio"),
            holidays = holidays
        )
        // In A-week friend has no bio in 1./2. period -> FREE
        assertEquals(FriendOverlap.FriendTickState.FREE, res.tickStates.first().state)
    }

    @Test
    fun `max 3 friends selected by mutual-free count and displayed in stable friend-list order`() {
        // My day: 07:55-08:40, 14:20-15:05 -> ticks at 07:55, 08:40 (long pause), 14:20, 15:05 (end)
        val myLessons = listOf(
            lesson("01 07:55 08:40", "EK"),
            lesson("08 14:20 15:05", "d3")
        )
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false)

        val f0 = UserProfile("0", "Anna", false, listOf("A1"))  // busy 08:40-14:20 -> 0 mutual free
        val f1 = UserProfile("1", "Ben", false, listOf("B1"))   // free at 08:40 -> 1 mutual free
        val f2 = UserProfile("2", "Clara", false, listOf("C1")) // free at 08:40 -> 1 mutual free
        val f3 = UserProfile("3", "David", false, listOf("D1")) // free at 08:40 -> 1 mutual free

        val all = listOf(
            lesson("01 07:55 08:40", "A1"),
            lesson("03 08:40 14:20", "A1"),
            lesson("01 07:55 08:40", "B1"),
            lesson("01 07:55 08:40", "C1"),
            lesson("01 07:55 08:40", "D1")
        )

        val multi = FriendOverlap.computeMultiFriendTimeline(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = listOf(f0, f1, f2, f3),
            allExtractedLessons = all,
            friendColorMap = emptyMap(),
            dayName = "Donnerstag",
            date = thursday
        )

        assertEquals(3, multi.displayedFriends.size)
        assertEquals(1, multi.overflowCount)
        // Selected: Ben, Clara, David (each 1 mutual free vs Anna 0), ordered stably by list order (1, 2, 3)
        assertEquals(listOf("Ben", "Clara", "David"), multi.displayedFriends.map { it.friend.name })
        // Last tick (15:05) is excluded from tickStates
        assertEquals(timeline.ticks.size - 1, multi.displayedFriends.first().tickStates.size)
    }
}
