package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.PrintJob
import com.monkee.iservplan.printing.iserv.IservPrintExtractor
import com.monkee.iservplan.printing.iserv.IservPrintParser
import org.junit.Assert.*
import org.junit.Test

class IservPrintParserTest {

    private fun readResource(path: String): String =
        javaClass.classLoader!!.getResourceAsStream(path)!!.bufferedReader().use { it.readText() }

    @Test
    fun `parseProfilesFixtureJson extracts 24 profiles and 8 rooms cleanly`() {
        val state = IservPrintParser.parseProfilesFixtureJson(readResource("iserv_print/profiles.json"))
        assertTrue(state.hasValidPrintContext)
        assertEquals(8, state.rooms.size)
        assertEquals(24, state.profiles.size)
        assertEquals(1..24, state.profiles.first().order..state.profiles.last().order)
        assertEquals("PROFILE_01", state.profiles.first().runtimeValue)
        assertEquals("PROFILE_24", state.profiles.last().runtimeValue)
        assertEquals(1, state.copiesMin)
        assertEquals(100, state.copiesMax)
        assertEquals(1, state.copiesValue)
        assertEquals(5, state.pageCount)
        assertEquals("1", state.dataUnknownFlag)
        assertFalse(state.costAndCreditPresent)
        assertEquals(PrintJob.COST_UNKNOWN_LABEL, state.costText)
        assertNotNull(state.externalIpWarning)
    }

    @Test
    fun `parseFixtureHtml preserves initial hidden state and all-visible state`() {
        val initial = IservPrintParser.parseFixtureHtml(readResource("iserv_print/print_page_initial.html"))
        val visible = IservPrintParser.parseFixtureHtml(readResource("iserv_print/print_page_all_visible.html"))

        assertEquals(8, initial.rooms.size)
        assertEquals(24, initial.profiles.size)
        assertTrue(initial.hasAllPrintersButton)
        assertTrue(initial.isAllPrintersButtonVisible)
        assertEquals(24, initial.profiles.count { it.isHiddenByIserv })
        assertEquals(0, initial.profiles.count { it.hasIspHide })
        assertEquals(5, initial.pageCount)
        assertEquals("1", initial.dataUnknownFlag)
        assertEquals(1, initial.copiesMin)
        assertEquals(100, initial.copiesMax)
        assertEquals(PrintJob.COST_UNKNOWN_LABEL, initial.costText)
        assertFalse(initial.costAndCreditPresent)

        assertEquals(8, visible.rooms.size)
        assertEquals(24, visible.profiles.size)
        assertFalse(visible.isAllPrintersButtonVisible)
        assertEquals(0, visible.profiles.count { it.isHiddenByIserv })
        assertEquals(0, visible.profiles.count { it.hasIspHide })
    }

    @Test
    fun `parseExtractorJson unwraps WebView double-encoded JSON safely`() {
        val innerJson = """{"isPrintPageDetected":true,"hasPrinterChoiceTable":true,"hasAllPrintersButton":true,"isAllPrintersButtonVisible":true,"hasPrintSubmitButton":true,"hasDownloadButton":true,"pageCount":5,"dataUnknownFlag":"1","copiesMin":1,"copiesMax":100,"copiesValue":3,"externalIpWarning":"Externe IP","costAndCreditPresent":false,"rooms":["Lehrerzimmer"],"profiles":[{"runtimeValue":"PROFILE_06","order":1,"room":"Lehrerzimmer","label":"Canon-LZ-links-A3","isDisabled":false,"isSelected":true,"isHiddenByIserv":false,"hasIspHide":false}]}"""
        val webViewQuoted = org.json.JSONObject.quote(innerJson)

        val state = IservPrintParser.parseExtractorJson(webViewQuoted)
        assertTrue(state.hasValidPrintContext)
        assertEquals(3, state.copiesValue)
        assertEquals(5, state.pageCount)
        assertEquals("1", state.dataUnknownFlag)
        assertEquals(1, state.profiles.size)
        assertTrue(state.profiles.first().isSelected)
        assertEquals("A3", state.profiles.first().encodedOptions.paperSize)
    }

    @Test
    fun `parseExtractorJson ignores profiles without a runtime value and clamps incomplete metadata`() {
        val innerJson = """{"isPrintPageDetected":true,"hasPrinterChoiceTable":true,"copiesMin":2,"copiesMax":5,"copiesValue":99,"rooms":["Lehrerzimmer"],"profiles":[{"runtimeValue":"","order":1,"room":"Lehrerzimmer","label":"Ohne Radio"},{"runtimeValue":"  PROFILE_08  ","order":2,"room":"Lehrerzimmer","label":"Canon-LZ-rechts-A3","isDisabled":true,"isHiddenByIserv":true,"hasIspHide":true}]}"""

        val state = IservPrintParser.parseExtractorJson(innerJson)

        assertTrue(state.hasValidPrintContext)
        assertEquals(1, state.profiles.size)
        val profile = state.profiles.first()
        assertEquals("PROFILE_08", profile.runtimeValue)
        assertTrue(profile.isDisabled)
        assertTrue(profile.isHiddenByIserv)
        assertTrue(profile.hasIspHide)
        assertEquals(2, state.copiesMin)
        assertEquals(5, state.copiesMax)
        assertEquals(5, state.copiesValue)
        assertEquals(PrintJob.COST_UNKNOWN_LABEL, state.costText)
    }

    @Test
    fun `extractor scripts never read cookies, CSRF token, or document filename`() {
        val readScript = IservPrintExtractor.buildReadOnlyExtractScript()
        val selectScript = IservPrintExtractor.buildSelectProfileScript("PROFILE_08")
        val copiesScript = IservPrintExtractor.buildSetCopiesScript(4)
        val submitScript = IservPrintExtractor.buildClickNativePrintSubmitScript()
        val allScript = IservPrintExtractor.buildClickAllPrintersScript()

        val allScripts = listOf(readScript, selectScript, copiesScript, submitScript, allScript).joinToString("\n")
        assertFalse(allScripts.contains("document.cookie"))
        assertFalse(allScripts.contains("print__token"))
        assertFalse(allScripts.contains("#jobname"))
        assertFalse(allScripts.contains("XMLHttpRequest"))
        assertFalse(allScripts.contains("fetch("))
        assertTrue(selectScript.contains("r.checked = false"))
        assertTrue(allScript.contains("print_actions_allprinters"))
        assertTrue(submitScript.contains("print_actions_print"))
        // All mutating scripts must verify top-frame + /iserv/job/ print context
        for (mutating in listOf(selectScript, copiesScript, submitScript, allScript)) {
            assertTrue(mutating.contains("window.top !== window.self"))
            assertTrue(mutating.contains("/iserv/job/"))
            assertTrue(mutating.contains("table.printerchoice"))
        }
    }
}
