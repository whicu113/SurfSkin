package com.monkee.iservplan

import com.monkee.iservplan.data.FriendOverlap
import com.monkee.iservplan.data.TagesbandLayout
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.UserProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class FriendCardBadgesTest {

    private val monday = LocalDate.of(2026, 12, 21)

    private fun lesson(
        period: String,
        course: String,
        teacher: String = "",
        status: LessonStatus = LessonStatus.NORMAL,
        day: String = "Montag"
    ) = Lesson(
        period = period,
        subject = course,
        course = course,
        teacher = teacher,
        room = "1.32",
        status = status,
        day = day
    )

    private fun friend(id: String, name: String, courses: List<String>) =
        UserProfile(id = id, name = name, isOwn = false, courses = courses)

    @Test
    fun computeFriendsOnCourseCards_matchesSharedCourse_respectsCaseAndTeacher() {
        val myLessons = listOf(
            lesson("01", "E1", teacher = "Mr"),
            lesson("02", "e1", teacher = "Hr"),
            lesson("03", "M3", teacher = "Mu", status = LessonStatus.CANCELLED)
        )
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false, nowTime = LocalTime.of(8, 0))
        val e1Block = timeline.blocks.filterIsInstance<com.monkee.iservplan.data.TimelineBlock.LessonBlock>()
            .first { it.courseCode == "E1" }
        val e1BfBlock = timeline.blocks.filterIsInstance<com.monkee.iservplan.data.TimelineBlock.LessonBlock>()
            .first { it.courseCode == "e1" }
        val cancelledBlock = timeline.blocks.filterIsInstance<com.monkee.iservplan.data.TimelineBlock.LessonBlock>()
            .first { it.courseCode == "M3" }

        val friends = listOf(
            friend("f1", "Charlotte", listOf("E1 (Mr)")),
            friend("f2", "Lukas", listOf("e1 (Hr)")),
            friend("f3", "Kilian", listOf("E1 (Other)")),
            friend("f4", "Anna", listOf("M3 (Mu)"))
        )
        val allLessons = listOf(
            lesson("01", "E1", teacher = "Mr"),
            lesson("01", "E1", teacher = "Other"),
            lesson("02", "e1", teacher = "Hr"),
            lesson("03", "M3", teacher = "Mu")
        )

        val map = FriendOverlap.computeFriendsOnCourseCards(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = friends,
            allExtractedLessons = allLessons,
            friendColorMap = mapOf("f1" to 0, "f2" to 1, "f3" to 2, "f4" to 3),
            dayName = "Montag",
            date = monday
        )

        // Only Charlotte matches E1 (Mr) — case-strict + teacher disambiguation!
        assertEquals(listOf("f1"), map[e1Block.id].orEmpty().map { it.friend.id })
        assertEquals("Ch", map[e1Block.id]!!.first().initials)

        // Only Lukas matches lowercase e1 (Hr)
        assertEquals(listOf("f2"), map[e1BfBlock.id].orEmpty().map { it.friend.id })

        // Cancelled lesson never shows friends
        assertTrue(map[cancelledBlock.id].orEmpty().isEmpty())
    }

    @Test
    fun computeFriendsOnCourseCards_noFriendsReturnsEmpty() {
        val myLessons = listOf(lesson("01", "E1", teacher = "Mr"))
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false, nowTime = LocalTime.of(8, 0))
        val map = FriendOverlap.computeFriendsOnCourseCards(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = emptyList(),
            allExtractedLessons = myLessons,
            friendColorMap = emptyMap(),
            dayName = "Montag",
            date = monday
        )
        assertTrue(map.isEmpty())
    }

    @Test
    fun computeFriendsOnCourseCards_showsMoreThanThreeFriends() {
        val myLessons = listOf(lesson("01", "E1", teacher = "Mr"))
        val timeline = TagesbandLayout.buildDayTimeline(myLessons, isToday = false, nowTime = LocalTime.of(8, 0))
        val block = timeline.blocks.filterIsInstance<com.monkee.iservplan.data.TimelineBlock.LessonBlock>().first()
        val friends = (1..6).map { friend("f$it", "Friend$it", listOf("E1 (Mr)")) }
        val map = FriendOverlap.computeFriendsOnCourseCards(
            timeline = timeline,
            myDayLessons = myLessons,
            friends = friends,
            allExtractedLessons = myLessons,
            friendColorMap = emptyMap(),
            dayName = "Montag",
            date = monday
        )
        assertEquals(6, map[block.id].orEmpty().size)
    }

    @Test
    fun layoutCardFriendBadges_wrapsAndComputesOverflow() {
        fun badges(n: Int) = (1..n).map {
            FriendOverlap.CardFriendBadge(friend("f$it", "User$it", emptyList()), it % 7, "U$it")
        }

        // 5 friends at 360dp-ish card left column (~160dp) fit without overflow
        val fiveNormal = FriendOverlap.layoutCardFriendBadges(badges(5), availableWidthDp = 160f, fontScale = 1.0f)
        assertEquals(0, fiveNormal.overflowCount)
        assertEquals(5, fiveNormal.rows.sumOf { it.size })

        // 5 friends at fontScale 1.3 wrap cleanly into at most 2 rows with no overlap
        val fiveLarge = FriendOverlap.layoutCardFriendBadges(badges(5), availableWidthDp = 160f, fontScale = 1.3f)
        assertTrue(fiveLarge.rows.size in 1..2)
        assertEquals(0, fiveLarge.overflowCount)
        assertEquals(5, fiveLarge.rows.sumOf { it.size })

        // 12 friends show overflow chip (+N)
        val twelve = FriendOverlap.layoutCardFriendBadges(badges(12), availableWidthDp = 160f, fontScale = 1.0f, maxVisible = 8)
        assertTrue(twelve.overflowCount >= 4)
        assertEquals(12, twelve.rows.sumOf { it.size } + twelve.overflowCount)
    }
}
