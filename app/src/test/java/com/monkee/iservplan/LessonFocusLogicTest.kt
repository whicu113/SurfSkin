package com.monkee.iservplan

import com.monkee.iservplan.data.BlockVisualState
import com.monkee.iservplan.data.LessonFocusLogic
import com.monkee.iservplan.data.TimelineBlock
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LessonFocusLogicTest {

    private fun block(
        startMin: Int = 585, // 09:45
        endMin: Int = 675,   // 11:15 (double lesson!)
        status: LessonStatus = LessonStatus.NORMAL,
        state: BlockVisualState = BlockVisualState.CURRENT
    ) = TimelineBlock.LessonBlock(
        id = "lesson_585_E1_0",
        startMinutes = startMin,
        endMinutes = endMin,
        startTimeText = "09:45",
        endTimeText = "11:15",
        topDp = 0f,
        heightDp = 112f,
        courseCode = "E1",
        subjectFullName = "Englisch",
        room = "1.32",
        status = status,
        visualState = state,
        progressFraction = 0f,
        remainingMinutes = 90,
        startsInMinutes = null
    )

    @Test
    fun calculateProgress_handlesLifecycleAndDoubleLessons() {
        // Before start (09:30)
        val before = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 570 * 60)
        assertTrue(before.isBeforeStart)
        assertFalse(before.isRunning)
        assertEquals(0, before.percent)
        assertEquals(15, before.remainingMinutes)

        // At start (09:45)
        val atStart = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 585 * 60)
        assertTrue(atStart.isRunning)
        assertEquals(0, atStart.percent)
        assertEquals(90, atStart.remainingMinutes)

        // Middle of double lesson (10:30 = 630 min -> 45/90 = 50%)
        val mid = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 630 * 60)
        assertTrue(mid.isRunning)
        assertEquals(50, mid.percent)
        assertEquals(0.5f, mid.fraction, 0.001f)
        assertEquals(45, mid.remainingMinutes)

        // At end (11:15)
        val atEnd = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 675 * 60)
        assertTrue(atEnd.isFinished)
        assertFalse(atEnd.isRunning)
        assertEquals(100, atEnd.percent)
        assertEquals(0, atEnd.remainingMinutes)

        // After end (12:00)
        val after = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.NORMAL, 720 * 60)
        assertTrue(after.isFinished)
        assertEquals(100, after.percent)

        // Cancelled
        val cancelled = LessonFocusLogic.calculateProgress(585, 675, LessonStatus.CANCELLED, 630 * 60)
        assertTrue(cancelled.isFinished)
        assertFalse(cancelled.isRunning)
        assertEquals(0, cancelled.percent)
    }

    @Test
    fun eligibilityAndStateMachine_enforcesPortraitCurrentNonCancelled() {
        val current = block()
        val past = block(state = BlockVisualState.PAST)
        val cancelled = block(status = LessonStatus.CANCELLED, state = BlockVisualState.CANCELLED)

        assertTrue(LessonFocusLogic.isEligibleForFocus(current, isPortrait = true))
        assertFalse(LessonFocusLogic.isEligibleForFocus(current, isPortrait = false)) // landscape blocked
        assertFalse(LessonFocusLogic.isEligibleForFocus(past, isPortrait = true))
        assertFalse(LessonFocusLogic.isEligibleForFocus(cancelled, isPortrait = true))

        val entered = LessonFocusLogic.enter(LessonFocusLogic.FocusState(), current, isPortrait = true)
        assertEquals(current.id, entered.activeBlockId)

        val blocked = LessonFocusLogic.enter(LessonFocusLogic.FocusState(), current, isPortrait = false)
        assertNull(blocked.activeBlockId)

        val exited = LessonFocusLogic.exit()
        assertFalse(exited.isActive)

        assertTrue(LessonFocusLogic.shouldExit(isPortrait = false, block = current, nowSecondsOfDay = 630 * 60))
        assertTrue(LessonFocusLogic.shouldExit(isPortrait = true, block = current, nowSecondsOfDay = 675 * 60))
        assertFalse(LessonFocusLogic.shouldExit(isPortrait = true, block = current, nowSecondsOfDay = 630 * 60))
    }
}
