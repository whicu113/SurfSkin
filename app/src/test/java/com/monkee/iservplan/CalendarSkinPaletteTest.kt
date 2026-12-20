package com.monkee.iservplan

import com.monkee.iservplan.calendar.CalendarJsClient
import com.monkee.iservplan.calendar.CalendarJsFormPage
import com.monkee.iservplan.calendar.CalendarSkin
import com.monkee.iservplan.calendar.CalendarSkinStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class CalendarSkinPaletteTest {

    private fun colorTokens(): Map<String, String> {
        val candidates = listOf(
            File("src/main/java/com/monkee/iservplan/ui/theme/Color.kt"),
            File("app/src/main/java/com/monkee/iservplan/ui/theme/Color.kt")
        )
        val file = candidates.firstOrNull { it.exists() }
        assertNotNull("Color.kt not found from working directory ${File(".").absolutePath}", file)
        val text = file!!.readText()
        val regex = Regex("""val\s+(\w+)\s*=\s*Color\(0xFF([0-9A-Fa-f]{6})\)""")
        return regex.findAll(text).associate { it.groupValues[1] to it.groupValues[2].uppercase() }
    }

    @Test
    fun `css palette mirrors Color kt tokens exactly`() {
        val tokens = colorTokens()
        val expected = listOf(
            "--cal-bg" to "TagesbandBgDark",
            "--cal-ink" to "TagesbandInkDark",
            "--cal-text-secondary" to "TagesbandTextSecondaryDark",
            "--cal-text-subtitle" to "TagesbandTextSubtitleDark",
            "--cal-rail" to "TagesbandRailDark",
            "--cal-tab-bar" to "TagesbandTabBarDark",
            "--cal-border" to "TagesbandTabBorderDark",
            "--cal-day-inactive" to "TagesbandDayInactiveDark",
            "--cal-cancel-stripe-bg" to "TagesbandCancelStripeBgDark",
            "--cal-cancel-stripe-fg" to "TagesbandCancelStripeFgDark",
            "--cal-cancel-text" to "TagesbandCancelTextDark",
            "--cal-pause-border" to "TagesbandPauseBorderDark",
            "--cal-friend-lesson" to "TagesbandFriendLessonDark",
            "--cal-green" to "SubjectGreen",
            "--cal-orange" to "SubjectOrange",
            "--cal-violet" to "SubjectViolet",
            "--cal-pink" to "SubjectPink",
            "--cal-blue" to "SubjectBlue",
            "--cal-cyan" to "SubjectCyan",
            "--cal-lime" to "SubjectLime"
        )
        for ((cssVar, token) in expected) {
            val tokenHex = tokens[token]
            assertNotNull("Missing token $token in Color.kt", tokenHex)
            assertEquals("Palette mismatch for $cssVar", tokenHex, CalendarSkinStyle.paletteHex[cssVar])
            assertTrue(
                "CSS does not declare $cssVar with #$tokenHex",
                CalendarSkinStyle.CSS.contains("$cssVar: #$tokenHex;")
            )
        }
        assertEquals("FFFFFF", CalendarSkinStyle.paletteHex["--cal-white"])
        assertEquals(
            "Every paletteHex entry must be declared in CSS",
            expected.size + 1,
            CalendarSkinStyle.paletteHex.size
        )
    }

    @Test
    fun `extra semantic variables reuse existing Color kt tokens`() {
        val tokens = colorTokens()
        assertEquals(tokens["TagesbandTabBarDark"], CalendarSkinStyle.paletteHex["--cal-tab-bar"])
        assertEquals(tokens["TagesbandDayInactiveDark"], CalendarSkinStyle.paletteHex["--cal-day-inactive"])
        assertTrue(CalendarSkinStyle.CSS.contains("--cal-surface: #${tokens["TagesbandTabBarDark"]};"))
        assertTrue(CalendarSkinStyle.CSS.contains("--cal-surface-high: #${tokens["TagesbandDayInactiveDark"]};"))
        assertEquals(tokens["StatusCancelledLight"], "F87171")
        assertTrue(CalendarSkinStyle.CSS.contains("--cal-danger: #${tokens["StatusCancelledLight"]};"))
    }

    @Test
    fun `styling uses adopted stylesheets and never style tags or external assets`() {
        val script = CalendarSkin.buildScript()
        val css = CalendarSkinStyle.CSS
        assertFalse("Stylesheet must not contain a style tag", css.contains("<style", ignoreCase = true))
        assertFalse("Script must not create style elements", script.contains("createElement(\"style\")", ignoreCase = true) || script.contains("createElement('style')", ignoreCase = true) || script.contains("<style>", ignoreCase = true) || script.contains("<style ", ignoreCase = true))
        assertFalse("Script must not use document.write", script.contains("document.write", ignoreCase = true))
        assertFalse("Script must not load external URLs", script.contains("http://") || script.contains("https://"))
        assertFalse("Script must not use external script URLs", script.contains("src=\"//") || script.contains("src='//"))
        assertTrue(script.contains("adoptedStyleSheets"))
        assertTrue(script.contains("replaceSync(CAL_CSS)"))
        assertTrue(script.contains("new CSSStyleSheet()"))
    }

    @Test
    fun `pure javascript segment has no DOM window or network access`() {
        val pure = CalendarJsCoreJs.pure()
        assertFalse("Pure core must not access document", pure.contains("document."))
        assertFalse("Pure core must not access window", pure.contains("window."))
        assertFalse("Pure core must not fetch", pure.contains("fetch("))
        assertFalse("Pure core must not use XMLHttpRequest", pure.contains("XMLHttpRequest"))
        assertFalse("Pure core must not use setInterval", pure.contains("setInterval("))
        assertFalse("Pure core must not use eval", pure.contains("eval("))
    }

    @Test
    fun `script exposes idempotent controller lifecycle and cleanup hooks`() {
        val script = CalendarSkin.buildScript()
        assertTrue(script.contains("window.__surfskinCalendar"))
        assertTrue(script.contains("existingCalendar.isDestroyed()"))
        assertTrue(script.contains("existingCalendar.version === CAL_VERSION"))
        assertTrue(script.contains("handleBack: handleBack"))
        assertTrue(script.contains("window.__surfskinCalendar = createCalendarController()"))
        assertTrue(script.contains("function destroy()"))
        assertTrue(script.contains("root.id = 'surfskin-calendar'"))
        assertFalse("Client must not poll with setInterval", CalendarJsClient.JS.contains("setInterval("))
        assertFalse("Form page must not poll with setInterval", CalendarJsFormPage.JS.contains("setInterval("))
        assertTrue(CalendarJsClient.JS.contains("MutationObserver"))
        assertTrue(CalendarJsClient.JS.contains("AbortController"))
        assertTrue(CalendarJsClient.JS.contains("removeDocListeners"))
        assertTrue(CalendarJsClient.JS.contains("window.sessionStorage"))
        val cleanup = CalendarSkin.buildCleanupScript()
        assertTrue(cleanup.contains("destroy"))
        assertTrue(cleanup.contains("surfskin-calendar"))
        assertTrue(cleanup.contains("surfskin-cal-active"))
        assertTrue(cleanup.contains("surfskin-cal-form-page"))
        assertFalse(cleanup.contains("<style"))
    }

    @Test
    fun `observed IServ endpoints and native form hooks are used`() {
        val script = CalendarSkin.buildScript()
        assertTrue(script.contains("/iserv/calendar/api/calendar-multi-appointments"))
        assertTrue(script.contains("/iserv/calendar/api/eventsources"))
        assertTrue(script.contains("/iserv/calendar/create_simple"))
        assertTrue(script.contains("/iserv/calendar/create"))
        assertTrue(script.contains("/iserv/calendar/edit"))
        assertTrue(script.contains("/iserv/calendar/delete"))
        assertTrue(script.contains("eventForm[subject]"))
        assertTrue(script.contains("eventForm[isAllDayLong]"))
        assertTrue(script.contains("eventForm[_token]") || script.contains("create_simple"))
        assertTrue(script.contains("calendar_multi_appointments"))
        assertTrue(script.contains("calendar_create_simple_event"))
        assertTrue(script.contains("eventForm_submit"))
        assertTrue(script.contains("eventForm_delete"))
        assertTrue(script.contains("X-Requested-With"))
        assertTrue(script.contains("XMLHttpRequest"))
        assertTrue(script.contains("CAL_VERSION"))
    }

    @Test
    fun `view switch preserves selected date in client controller`() {
        val client = CalendarJsClient.JS
        val setViewStart = client.indexOf("function setView(view)")
        val selectDateStart = client.indexOf("function selectDate(key)")
        assertTrue(setViewStart >= 0 && selectDateStart > setViewStart)
        val setViewBody = client.substring(setViewStart, selectDateStart)
        assertFalse("setView must not change selectedDate", setViewBody.contains("selectedDate ="))
        assertFalse("setView must not change selected date via selectDate", setViewBody.contains("selectDate("))
        assertTrue(setViewBody.contains("saveSession()"))
        assertTrue(setViewBody.contains("state.view = view"))
        val navigateStart = client.indexOf("function navigatePeriod(delta)")
        val closeStart = client.indexOf("function closeOverlays()")
        val navigateBody = client.substring(navigateStart, closeStart)
        assertTrue(navigateBody.contains("calShiftDateKey(state.selectedDate, state.view, delta)"))
        assertTrue(navigateBody.contains("saveSession()"))
    }
}
