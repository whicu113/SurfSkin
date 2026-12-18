package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.*
import com.monkee.iservplan.printing.ipp.*
import com.monkee.iservplan.printing.iserv.IservEncodedOptions
import com.monkee.iservplan.printing.iserv.IservPrintDiagnostics
import org.junit.Assert.*
import org.junit.Test

class PrinterCapabilityDisplayPolicyTest {

    @Test
    fun `without IPP target label hints stay clearly separated from printer reports`() {
        val rows = PrinterCapabilityDisplayPolicy.buildRows(
            encodedOptions = IservEncodedOptions(paperSize = "A3", duplex = "doppelseitig", tray = "MP-Fach"),
            hasIppTarget = false,
            capabilities = null
        )

        val paper = rows.first { it.title == "Papierformate" }
        assertEquals("A3", paper.value)
        assertEquals(CapabilityOrigin.STATED_IN_ISERV_LABEL, paper.origin)

        val duplex = rows.first { it.title == "Duplex" }
        assertEquals("doppelseitig", duplex.value)
        assertEquals(CapabilityOrigin.STATED_IN_ISERV_LABEL, duplex.origin)

        val color = rows.first { it.title == "Farbe / Schwarz-Weiß" }
        assertEquals(CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED, color.origin)

        val finishings = rows.first { it.title == "Heften / Lochen / Finishings" }
        assertEquals(CapabilityOrigin.IPP_TARGET_NOT_ASSIGNED, finishings.origin)
    }

    @Test
    fun `extended IPP attributes map cleanly and keep school approval UNKNOWN`() {
        val response = IppResponse(
            majorVersion = 2,
            minorVersion = 0,
            statusCode = IppConstants.STATUS_OK,
            requestId = 1,
            groups = listOf(
                IppAttributeGroup(
                    delimiterTag = IppConstants.TAG_PRINTER_ATTRIBUTES,
                    attributes = listOf(
                        IppAttribute("media-type-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "stationery"), IppValue.TextValue(IppConstants.TAG_KEYWORD, "cardstock"))),
                        IppAttribute("media-source-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "tray-1"), IppValue.TextValue(IppConstants.TAG_KEYWORD, "by-pass-tray"))),
                        IppAttribute("print-quality-supported", listOf(IppValue.EnumValue(3), IppValue.EnumValue(4), IppValue.EnumValue(5))),
                        IppAttribute("printer-resolution-supported", listOf(IppValue.ResolutionValue(600, 600, 3), IppValue.ResolutionValue(1200, 600, 3))),
                        IppAttribute("unknown-vendor-attr", listOf(IppValue.UnknownTagValue(0x7F, 2)))
                    )
                )
            )
        )

        val caps = CapabilitiesEngine.evaluateCapabilities(response)
        assertEquals(PrinterSupportState.SUPPORTED, caps.mediaTypes.printerSupport)
        assertEquals(SchoolApprovalState.UNKNOWN, caps.mediaTypes.schoolApproval)
        assertEquals(listOf("stationery", "cardstock"), caps.mediaTypes.value)

        assertEquals(PrinterSupportState.SUPPORTED, caps.mediaSources.printerSupport)
        assertEquals(listOf("tray-1", "by-pass-tray"), caps.mediaSources.value)

        assertEquals(listOf(PrintQuality.DRAFT, PrintQuality.NORMAL, PrintQuality.HIGH), caps.printQualities.value)
        assertEquals(listOf("600 dpi", "1200×600 dpi"), caps.resolutions.value.map { it.toDisplayString() })

        // Unreported finishings remain NOT_REPORTED (not "unsupported")
        assertEquals(PrinterSupportState.NOT_REPORTED, caps.finishings.printerSupport)

        val rows = PrinterCapabilityDisplayPolicy.buildRows(
            encodedOptions = IservEncodedOptions(),
            hasIppTarget = true,
            capabilities = caps
        )
        assertEquals(CapabilityOrigin.REPORTED_BY_PRINTER, rows.first { it.title == "Papierarten" }.origin)
        assertEquals(CapabilityOrigin.REPORTED_BY_PRINTER, rows.first { it.title == "Papierfächer / Einzug" }.origin)
        assertEquals(CapabilityOrigin.REPORTED_BY_PRINTER, rows.first { it.title == "Druckqualität" }.origin)
        assertEquals(CapabilityOrigin.REPORTED_BY_PRINTER, rows.first { it.title == "Auflösung" }.origin)
        assertEquals(CapabilityOrigin.NOT_REPORTED, rows.first { it.title == "Heften / Lochen / Finishings" }.origin)
    }

    @Test
    fun `redacted diagnostics report excludes all sensitive identifiers`() {
        val report = IservPrintDiagnostics(
            dataSource = "Fixture-Vorschau (Demo)",
            pageType = "IServ-Druckseite",
            isJobPathDetected = true,
            hasPrinterChoiceTable = true,
            roomCount = 8,
            totalProfileCount = 24,
            hiddenProfileCount = 24,
            ispHideProfileCount = 0,
            suggestedFamilyCount = 6,
            singleProfileCount = 11,
            parserStatus = "OK",
            extractionError = null,
            ippMappingStatus = "Nicht zugeordnet",
            lastIppQueryStatus = "Keine Abfrage",
            isFixturePreview = true
        ).toRedactedReport()

        assertTrue(report.contains("Profile gesamt: 24"))
        assertTrue(report.contains("Vorgeschlagene Profilfamilien: 6"))
        assertTrue(report.contains("Einzelne Profile: 11"))
        assertFalse(report.contains("PROFILE_"))
        assertFalse(report.contains("ipp://"))
        assertFalse(report.contains("ipps://"))
        assertFalse(report.contains("amgsnet"))
    }
}
