package com.monkee.iservplan.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSettingsFocusTest {
    @Test
    fun `scroll target centres the alarm row and clamps to the scroll range`() {
        // Row 900..1000 inside 1800 px content, 600 px viewport: centre 950 -> 950 - 300 = 650.
        assertEquals(650, AlarmSettingsFocus.scrollTarget(rowTop = 900, rowBottom = 1000, viewportHeight = 600, maxScroll = 1800))
        // Row near the top cannot scroll negative.
        assertEquals(0, AlarmSettingsFocus.scrollTarget(rowTop = 100, rowBottom = 200, viewportHeight = 600, maxScroll = 1800))
        // Row near the bottom clamps to maxScroll.
        assertEquals(1200, AlarmSettingsFocus.scrollTarget(rowTop = 1700, rowBottom = 1800, viewportHeight = 600, maxScroll = 1200))
        // Nothing to scroll or missing layout: stay at the top.
        assertEquals(0, AlarmSettingsFocus.scrollTarget(rowTop = 900, rowBottom = 1000, viewportHeight = 600, maxScroll = 0))
        assertEquals(0, AlarmSettingsFocus.scrollTarget(rowTop = 900, rowBottom = 1000, viewportHeight = 0, maxScroll = 500))
    }

    @Test
    fun `focus layout converts window coordinates to content pixels even when scrolled`() {
        // Unscrolled sheet: viewport at window y=200, row at window y=1100, height 100.
        val unscrolled = AlarmSettingsFocus.FocusLayout(
            rowWindowTop = 1100f, viewportWindowTop = 200f, rowHeight = 100,
            viewportHeight = 600, maxScroll = 1800, currentScroll = 0
        )
        // Content top = 1100 - 200 + 0 = 900; centre 950 -> 650.
        assertEquals(650, AlarmSettingsFocus.targetFor(unscrolled))
        // Repeated tap after the sheet already scrolled by 650 px: the row now sits at
        // window y=450, but content top stays 450 - 200 + 650 = 900 -> same centred target.
        val scrolled = unscrolled.copy(rowWindowTop = 450f, currentScroll = 650)
        assertEquals(650, AlarmSettingsFocus.targetFor(scrolled))
        // No scroll range or missing row height: nothing to do.
        assertEquals(0, AlarmSettingsFocus.targetFor(unscrolled.copy(maxScroll = 0)))
        assertEquals(0, AlarmSettingsFocus.targetFor(unscrolled.copy(rowHeight = 0)))
    }

    @Test
    fun `highlight lasts one to two seconds`() {
        assertTrue(AlarmSettingsFocus.HIGHLIGHT_MILLIS in 1000L..2000L)
    }
}
