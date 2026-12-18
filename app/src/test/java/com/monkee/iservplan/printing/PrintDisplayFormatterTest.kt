package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.CapabilitiesEngine
import com.monkee.iservplan.printing.core.PrintDisplayFormatter
import com.monkee.iservplan.printing.core.PrinterInfo
import com.monkee.iservplan.printing.core.PrinterSupportState
import com.monkee.iservplan.printing.ipp.IppAttribute
import com.monkee.iservplan.printing.ipp.IppAttributeGroup
import com.monkee.iservplan.printing.ipp.IppConstants
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.ipp.IppResponse
import com.monkee.iservplan.printing.ipp.IppValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintDisplayFormatterTest {

    @Test
    fun `pwg media parser puts common formats first and leaves unknown names unchanged`() {
        val grouped = PrintDisplayFormatter.groupMediaFormats(
            listOf(
                "jis_b5_182x257mm",
                "na_legal_8.5x14in",
                "iso_a4_210x297mm",
                "custom-tray-roll",
                "na_letter_8.5x11in",
                "iso_a3_297x420mm",
                "iso_a5_148x210mm"
            )
        )

        assertEquals(
            listOf(
                "A4 (210 × 297 mm)",
                "A3 (297 × 420 mm)",
                "A5 (148 × 210 mm)",
                "Letter (8.5 × 11 in)",
                "Legal (8.5 × 14 in)"
            ),
            grouped.common
        )
        assertEquals(
            listOf("B5 (182 × 257 mm)", "custom-tray-roll"),
            grouped.others
        )
    }

    @Test
    fun `finishings fixture with only none shows Keine Endverarbeitung verfuegbar`() {
        val resp = responseWithFinishings(listOf(3))
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)
        val display = PrintDisplayFormatter.formatFinishings(caps.finishings)

        assertTrue(display.isNoneOnly)
        assertEquals("Keine Endverarbeitung verfügbar", display.stateLabel)
        assertTrue(display.items.isEmpty())
    }

    @Test
    fun `finishings fixture with staple only maps German names and omits punch`() {
        val resp = responseWithFinishings(listOf(3, 4, 20))
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)
        val display = PrintDisplayFormatter.formatFinishings(caps.finishings)

        assertFalse(display.isNoneOnly)
        assertEquals("Unterstützt", display.stateLabel)
        assertEquals(listOf("Heften", "Heften (oben links)"), display.items)
        assertFalse(display.items.any { it.contains("Lochen") })
    }

    @Test
    fun `finishings fixture with punch only maps German names and omits staple`() {
        val resp = responseWithFinishings(listOf(5, 70))
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)
        val display = PrintDisplayFormatter.formatFinishings(caps.finishings)

        assertEquals("Unterstützt", display.stateLabel)
        assertEquals(listOf("Lochen", "2-fach-Lochen (links)"), display.items)
        assertFalse(display.items.any { it.contains("Heften") })
    }

    @Test
    fun `finishings fixture with staple and punch maps both plus bind and fold`() {
        val resp = responseWithFinishings(listOf(4, 5, 7, 10))
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)
        val display = PrintDisplayFormatter.formatFinishings(caps.finishings)

        assertEquals("Unterstützt", display.stateLabel)
        assertEquals(listOf("Heften", "Lochen", "Binden", "Falzen"), display.items)
    }

    @Test
    fun `media collection summary counts distinct formats, paper types and sources`() {
        val col1 = IppValue.CollectionValue(
            listOf(
                IppAttribute("media-size-name", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm"))),
                IppAttribute("media-type", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "stationery"))),
                IppAttribute("media-source", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "tray-1")))
            )
        )
        val col2 = IppValue.CollectionValue(
            listOf(
                IppAttribute("media-size-name", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm"))),
                IppAttribute("media-type", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "stationery-heavyweight"))),
                IppAttribute("media-source", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "tray-2")))
            )
        )
        val resp = IppResponse(
            majorVersion = 2,
            minorVersion = 0,
            statusCode = IppConstants.STATUS_OK,
            requestId = 1,
            groups = listOf(
                IppAttributeGroup(
                    IppConstants.TAG_PRINTER_ATTRIBUTES,
                    listOf(IppAttribute("media-col-database", listOf(col1, col2)))
                )
            )
        )

        val summary = CapabilitiesEngine.evaluateCapabilities(resp).mediaCollectionSummary
        assertEquals(PrinterSupportState.SUPPORTED, summary.printerSupport)
        assertEquals(2, summary.value?.totalEntries)
        assertEquals(listOf("iso_a4_210x297mm"), summary.value?.formatNames)
        assertEquals(listOf("stationery", "stationery-heavyweight"), summary.value?.mediaTypes)
        assertEquals(listOf("tray-1", "tray-2"), summary.value?.mediaSources)
    }

    @Test
    fun `summary export excludes IP, hostname, serial, MAC, UUID, location and device name`() {
        val resp = responseWithFinishings(listOf(4, 5))
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)
        val outcome = IppQueryOutcome(
            printerInfo = PrinterInfo(
                uri = "ipps://192.168.178.55:631/ipp/print",
                name = "printer-room102.local",
                makeAndModel = "OfficeJet Pro 9010"
            ),
            capabilities = caps,
            decodeResult = null,
            encrypted = true,
            warnings = emptyList(),
            resolvedHostPort = "192.168.178.55:631"
        )

        val summary = PrintDisplayFormatter.formatCapabilitySummary(outcome)
        assertTrue(summary.contains("OfficeJet Pro 9010"))
        assertTrue(summary.contains("Heften, Lochen"))

        val forbidden = listOf(
            "192.168.178.55",
            "printer-room102.local",
            "SN-",
            "AA:BB:CC",
            "550e8400",
            "Raum",
            "Pixel"
        )
        forbidden.forEach { token ->
            assertFalse("Summary must not contain $token", summary.contains(token, ignoreCase = true))
        }
    }

    private fun responseWithFinishings(codes: List<Int>): IppResponse = IppResponse(
        majorVersion = 2,
        minorVersion = 0,
        statusCode = IppConstants.STATUS_OK,
        requestId = 1,
        groups = listOf(
            IppAttributeGroup(
                IppConstants.TAG_PRINTER_ATTRIBUTES,
                listOf(
                    IppAttribute("finishings-supported", codes.map { IppValue.EnumValue(it) })
                )
            )
        )
    )
}
