package com.monkee.iservplan.ui.screens

import kotlin.math.roundToInt

/** Pure helpers for the widget-to-alarm-settings focus; kept apart so they are unit-testable. */
internal object AlarmSettingsFocus {
    /** How long the alarm row stays highlighted after jumping to it from a widget. */
    const val HIGHLIGHT_MILLIS = 1600L

    /**
     * Measured layout of the settings sheet at the moment the focus runs. Window coordinates
     * plus the current scroll offset give the row's position in scroll-content pixels, so a
     * repeated tap (sheet already scrolled) still lands on the same centred target.
     */
    data class FocusLayout(
        val rowWindowTop: Float,
        val viewportWindowTop: Float,
        val rowHeight: Int,
        val viewportHeight: Int,
        val maxScroll: Int,
        val currentScroll: Int
    )

    /**
     * Scroll position (px) that puts the alarm row in the vertical middle of the viewport,
     * clamped to the scrollable range. Returns 0 when there is nothing to scroll.
     */
    fun scrollTarget(rowTop: Int, rowBottom: Int, viewportHeight: Int, maxScroll: Int): Int {
        if (viewportHeight <= 0 || maxScroll <= 0 || rowBottom <= rowTop) return 0
        val center = (rowTop + rowBottom) / 2
        return (center - viewportHeight / 2).coerceIn(0, maxScroll)
    }

    /** Converts a measured [FocusLayout] into the scroll target in content pixels. */
    fun targetFor(layout: FocusLayout): Int {
        if (layout.rowHeight <= 0 || layout.viewportHeight <= 0 || layout.maxScroll <= 0) return 0
        val contentTop = (layout.rowWindowTop - layout.viewportWindowTop + layout.currentScroll).roundToInt()
        return scrollTarget(
            rowTop = contentTop,
            rowBottom = contentTop + layout.rowHeight,
            viewportHeight = layout.viewportHeight,
            maxScroll = layout.maxScroll
        )
    }
}
