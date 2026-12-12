package com.monkee.iservplan

import com.monkee.iservplan.cases.formatCountdown
import org.junit.Assert.assertEquals
import org.junit.Test

class CaseCountdownTest {

    @Test
    fun `formatCountdown handles zero`() {
        assertEquals("00:00:00", formatCountdown(0L))
    }

    @Test
    fun `formatCountdown handles under an hour`() {
        val ms = (42L * 60L + 9L) * 1000L
        assertEquals("00:42:09", formatCountdown(ms))
    }

    @Test
    fun `formatCountdown handles a full day`() {
        val ms = 24L * 60L * 60L * 1000L
        assertEquals("24:00:00", formatCountdown(ms))
    }
}
