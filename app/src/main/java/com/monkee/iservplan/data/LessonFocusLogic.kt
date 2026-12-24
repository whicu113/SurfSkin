package com.monkee.iservplan.data

import com.monkee.iservplan.model.LessonStatus
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Pure Kotlin progress calculation and state machine for Portrait Lesson Focus Mode.
 * Reuses [TimelineBlock.LessonBlock] start/end minutes (including merged double lessons).
 */
object LessonFocusLogic {

    data class LessonFocusProgress(
        val fraction: Float,
        val percent: Int,
        val remainingMinutes: Int,
        val remainingSeconds: Int,
        val isRunning: Boolean,
        val isBeforeStart: Boolean,
        val isFinished: Boolean
    )

    data class FocusState(
        val activeBlockId: String? = null
    ) {
        val isActive: Boolean get() = activeBlockId != null
    }

    /**
     * Only the currently running, non-cancelled lesson in portrait orientation may enter focus mode.
     */
    fun isEligibleForFocus(block: TimelineBlock.LessonBlock, isPortrait: Boolean): Boolean =
        isPortrait &&
            block.visualState == BlockVisualState.CURRENT &&
            block.status != LessonStatus.CANCELLED &&
            block.endMinutes > block.startMinutes

    /**
     * Computes live second-precision progress over the entire block window `[startMinutes, endMinutes)`.
     * Double lessons merged into a single [TimelineBlock.LessonBlock] naturally progress across the whole card.
     */
    fun calculateProgress(
        startMinutes: Int,
        endMinutes: Int,
        status: LessonStatus,
        nowSecondsOfDay: Int
    ): LessonFocusProgress {
        if (status == LessonStatus.CANCELLED || endMinutes <= startMinutes) {
            return LessonFocusProgress(
                fraction = 0f,
                percent = 0,
                remainingMinutes = 0,
                remainingSeconds = 0,
                isRunning = false,
                isBeforeStart = false,
                isFinished = true
            )
        }
        val startSec = startMinutes * 60
        val endSec = endMinutes * 60
        val totalSec = (endSec - startSec).coerceAtLeast(1)

        return when {
            nowSecondsOfDay < startSec -> {
                val remSec = startSec - nowSecondsOfDay
                LessonFocusProgress(
                    fraction = 0f,
                    percent = 0,
                    remainingMinutes = ceil(remSec / 60.0).toInt(),
                    remainingSeconds = remSec,
                    isRunning = false,
                    isBeforeStart = true,
                    isFinished = false
                )
            }
            nowSecondsOfDay >= endSec -> {
                LessonFocusProgress(
                    fraction = 1f,
                    percent = 100,
                    remainingMinutes = 0,
                    remainingSeconds = 0,
                    isRunning = false,
                    isBeforeStart = false,
                    isFinished = true
                )
            }
            else -> {
                val elapsedSec = (nowSecondsOfDay - startSec).coerceIn(0, totalSec)
                val remSec = (endSec - nowSecondsOfDay).coerceAtLeast(0)
                val frac = (elapsedSec.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
                val pct = (frac * 100f).roundToInt().coerceIn(0, 100)
                val remMin = ceil(remSec / 60.0).toInt().coerceAtLeast(1)
                LessonFocusProgress(
                    fraction = frac,
                    percent = pct,
                    remainingMinutes = remMin,
                    remainingSeconds = remSec,
                    isRunning = true,
                    isBeforeStart = false,
                    isFinished = false
                )
            }
        }
    }

    /**
     * Pure state transitions for entering/exiting focus mode.
     */
    fun enter(current: FocusState, block: TimelineBlock.LessonBlock, isPortrait: Boolean): FocusState =
        if (isEligibleForFocus(block, isPortrait)) FocusState(activeBlockId = block.id) else current

    fun exit(): FocusState = FocusState(activeBlockId = null)

    fun shouldExit(
        isPortrait: Boolean,
        block: TimelineBlock.LessonBlock?,
        nowSecondsOfDay: Int
    ): Boolean {
        if (!isPortrait) return true
        if (block == null) return true
        if (block.status == LessonStatus.CANCELLED) return true
        return nowSecondsOfDay >= block.endMinutes * 60
    }
}
