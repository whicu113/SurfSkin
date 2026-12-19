package com.monkee.iservplan.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IservWebPagePolicyTest {

    @Test
    fun `timetable urls are detected only on explicit observed routes`() {
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/timetable"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/timetable/"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/timetable?date=2026-12-19"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/dsa-timetable/timetable"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/dsa-timetable/timetable?date=2026-12-19"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/plan"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/vertretungsplan"))
        assertTrue(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/stundenplan"))
    }

    @Test
    fun `files print login and other iserv pages are not timetable pages`() {
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/file/-/Files"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/file"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/print"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/login"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/auth/auth"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/mail"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/calendar"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/job/12345"))
    }

    @Test
    fun `non timetable urls containing the word plan are rejected`() {
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/plant-watering"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/planning"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/files/plan"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/my-plan"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/timetable-archive"))
        assertFalse(IservWebPagePolicy.isTimetableUrl("https://amgsnet.de/iserv/file/-/Files?next=/iserv/plan"))
    }

    @Test
    fun `files url is detected without matching plain plan urls`() {
        assertTrue(IservWebPagePolicy.isFilesUrl("https://amgsnet.de/iserv/file/-/Files"))
        assertTrue(IservWebPagePolicy.isFilesUrl("https://amgsnet.de/iserv/file"))
        assertFalse(IservWebPagePolicy.isFilesUrl("https://amgsnet.de/iserv/timetable"))
    }

    @Test
    fun `web page title removes iserv site suffix and falls back by url`() {
        assertEquals(
            "Dateien",
            IservWebPagePolicy.webPageTitle("Dateien - IServ - amgsnet.de", "https://amgsnet.de/iserv/file/-/Files")
        )
        assertEquals(
            "Dateien",
            IservWebPagePolicy.webPageTitle("", "https://amgsnet.de/iserv/file/-/Files")
        )
        assertEquals(
            "Mein Stundenplan",
            IservWebPagePolicy.webPageTitle("", "https://amgsnet.de/iserv/timetable")
        )
        assertEquals(
            "IServ",
            IservWebPagePolicy.webPageTitle("", "")
        )
        assertEquals(
            "Kalender",
            IservWebPagePolicy.webPageTitle("Kalender | IServ", "https://amgsnet.de/iserv/calendar")
        )
    }
}
