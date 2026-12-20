package com.monkee.iservplan

import com.monkee.iservplan.calendar.CalendarSkin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarRoutesTest {

    @Test
    fun `index edit and create routes are recognized with slash query hash and host`() {
        assertTrue(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar"))
        assertTrue(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar/"))
        assertTrue(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar/#month/2026/12/1"))
        assertTrue(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar?foo=bar#day/2026/12/20"))
        assertTrue(CalendarSkin.isCalendarIndexRoute("/iserv/calendar/"))
        assertFalse(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar/create"))
        assertFalse(CalendarSkin.isCalendarIndexRoute("https://amgsnet.de/iserv/calendar/edit"))

        assertTrue(CalendarSkin.isCalendarFormRoute("https://amgsnet.de/iserv/calendar/create?calendar=x"))
        assertTrue(CalendarSkin.isCalendarFormRoute("https://amgsnet.de/iserv/calendar/create/"))
        assertTrue(CalendarSkin.isCalendarFormRoute("https://amgsnet.de/iserv/calendar/edit?cal=1&uid=2"))
        assertTrue(CalendarSkin.isCalendarFormRoute("/iserv/calendar/edit#hash"))
        assertFalse(CalendarSkin.isCalendarFormRoute("https://amgsnet.de/iserv/calendar/create_simple"))

        assertTrue(CalendarSkin.isCalendarRoute("https://amgsnet.de/iserv/calendar"))
        assertTrue(CalendarSkin.isCalendarRoute("https://amgsnet.de/iserv/calendar/edit?x=1"))
        assertTrue(CalendarSkin.isCalendarRoute("https://amgsnet.de/iserv/calendar/create"))
    }

    @Test
    fun `other IServ modules and lookalike paths are never calendar routes`() {
        val urls = listOf(
            "https://amgsnet.de/iserv/login",
            "https://amgsnet.de/iserv/calendar2",
            "https://amgsnet.de/iserv/calendar-print",
            "https://amgsnet.de/iserv/calendar/print",
            "https://amgsnet.de/iserv/calendar/delete",
            "https://amgsnet.de/iserv/calendar/123",
            "https://amgsnet.de/iserv/file/-/Files",
            "https://amgsnet.de/iserv/mail",
            "https://amgsnet.de/iserv/messenger",
            "https://amgsnet.de/iserv/timetable",
            "https://amgsnet.de/iserv/plan",
            "https://amgsnet.de/iserv/job/12345",
            "https://amgsnet.de/iserv/calendarx",
            "https://amgsnet.de/iserv/calendar/ create",
            "https://amgsnet.de/calendar",
            "about:blank",
            ""
        )
        for (url in urls) {
            assertFalse("Should not match calendar route: $url", CalendarSkin.isCalendarRoute(url))
        }
    }

    @Test
    fun `normalizePath strips query fragment host and trailing slashes`() {
        assertEquals("/iserv/calendar", CalendarSkin.normalizePath("https://example.org/iserv/calendar/?a=1#b"))
        assertEquals("/iserv/calendar/edit", CalendarSkin.normalizePath("HTTPS://EXAMPLE.ORG/IServ/Calendar/Edit/"))
        assertEquals("/", CalendarSkin.normalizePath("https://example.org"))
        assertEquals("/", CalendarSkin.normalizePath("https://example.org/"))
        assertEquals("", CalendarSkin.normalizePath(null))
        assertEquals("", CalendarSkin.normalizePath("   "))
        assertEquals("iserv/calendar", CalendarSkin.normalizePath("iserv/calendar/"))
    }

    private fun nodeAvailable(): Boolean {
        return try {
            val process = ProcessBuilder("node", "--version").redirectErrorStream(true).start()
            process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS) && process.exitValue() == 0
        } catch (e: Exception) {
            false
        }
    }

    @Test
    fun `javascript route helpers agree with Kotlin route policy`() {
        org.junit.Assume.assumeTrue("Node.js is not available; skipping JS route test", nodeAvailable())
        val core = CalendarJsCoreJs.pure()
        val cases = listOf(
            "/iserv/calendar" to true,
            "/iserv/calendar/" to true,
            "/iserv/calendar/edit" to true,
            "/iserv/calendar/create/" to true,
            "/ISERV/CALENDAR" to true,
            "/iserv/calendar/delete" to false,
            "/iserv/calendar2" to false,
            "/iserv/login" to false,
            "/iserv/calendar/create_simple" to false,
            "" to false
        )
        for ((path, expected) in cases) {
            val js = """
                $core
                console.log(calIsCalendarRoutePath(${CalendarSkin.jsStringLiteral(path)}) ? 'true' : 'false');
            """.trimIndent()
            val tmp = java.nio.file.Files.createTempFile("cal-route-", ".js")
            try {
                java.nio.file.Files.write(tmp, js.toByteArray(Charsets.UTF_8))
                val process = ProcessBuilder("node", tmp.toAbsolutePath().toString()).redirectErrorStream(true).start()
                val out = process.inputStream.bufferedReader().use { it.readText() }.trim()
                assertTrue("Node route check timed out", process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS))
                assertEquals("Node route check failed: $out", 0, process.exitValue())
                assertEquals("JS route mismatch for $path ($out)", expected, out == "true")
            } finally {
                java.nio.file.Files.deleteIfExists(tmp)
            }
        }
    }
}

/** Small helper to extract the pure JavaScript unit without booting a WebView. */
internal object CalendarJsCoreJs {
    fun pure(): String {
        val js = com.monkee.iservplan.calendar.CalendarJsCore.JS
        val start = js.indexOf("/* CAL_PURE_START */")
        assertTrue("CAL_PURE_START marker missing", start >= 0)
        val contentStart = start + "/* CAL_PURE_START */".length
        val end = js.indexOf("/* CAL_PURE_END */", contentStart)
        assertTrue("CAL_PURE_END marker missing", end > contentStart)
        return js.substring(contentStart, end)
    }
}
