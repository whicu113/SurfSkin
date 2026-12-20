package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.CapabilitiesEngine
import com.monkee.iservplan.printing.core.PrintDisplayFormatter
import com.monkee.iservplan.printing.core.PrinterInfo
import com.monkee.iservplan.printing.ipp.IppAttribute
import com.monkee.iservplan.printing.ipp.IppAttributeGroup
import com.monkee.iservplan.printing.ipp.IppConstants
import com.monkee.iservplan.printing.ipp.IppDecodeResult
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.ipp.IppResponse
import com.monkee.iservplan.printing.ipp.IppValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintDiagnosticFormatterTest {

    private val allowedAttributes = listOf(
        "printer-make-and-model",
        "printer-state",
        "printer-is-accepting-jobs",
        "uri-security-supported",
        "document-format-supported",
        "media-supported",
        "sides-supported",
        "print-color-mode-supported",
        "output-bin-supported",
        "finishings-supported",
        "copies-supported",
        "orientation-requested-supported",
        "print-quality-supported",
        "printer-resolution-supported"
    )

    private fun outcomeFor(
        attributes: List<IppAttribute>,
        groups: List<IppAttributeGroup> = listOf(
            IppAttributeGroup(IppConstants.TAG_PRINTER_ATTRIBUTES, attributes)
        )
    ): IppQueryOutcome {
        val response = IppResponse(
            majorVersion = IppConstants.VERSION_2_0_MAJOR,
            minorVersion = IppConstants.VERSION_2_0_MINOR,
            statusCode = IppConstants.STATUS_OK,
            requestId = 7,
            groups = groups
        )
        return IppQueryOutcome(
            printerInfo = PrinterInfo(
                uri = "ipps://192.168.1.20:631/ipp/print",
                name = "printer-192.168.1.20.local",
                makeAndModel = "OfficeJet Pro 9010"
            ),
            capabilities = CapabilitiesEngine.evaluateCapabilities(response),
            decodeResult = IppDecodeResult.Success(response),
            encrypted = true,
            warnings = emptyList(),
            resolvedHostPort = "192.168.1.20:631"
        )
    }

    private fun fullAllowlistedAttributes(): List<IppAttribute> = listOf(
        IppAttribute(
            "printer-make-and-model",
            listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "OfficeJet Pro 9010"))
        ),
        IppAttribute("printer-state", listOf(IppValue.EnumValue(3))),
        IppAttribute("printer-is-accepting-jobs", listOf(IppValue.BoolValue(true))),
        IppAttribute(
            "uri-security-supported",
            listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "tls"))
        ),
        IppAttribute(
            "document-format-supported",
            listOf(
                IppValue.TextValue(IppConstants.TAG_MIME_MEDIA_TYPE, "application/pdf"),
                IppValue.TextValue(IppConstants.TAG_MIME_MEDIA_TYPE, "image/jpeg")
            )
        ),
        IppAttribute(
            "media-supported",
            listOf(
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm"),
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "na_letter_8.5x11in")
            )
        ),
        IppAttribute(
            "sides-supported",
            listOf(
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "one-sided"),
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "two-sided-long-edge")
            )
        ),
        IppAttribute(
            "print-color-mode-supported",
            listOf(
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "monochrome"),
                IppValue.TextValue(IppConstants.TAG_KEYWORD, "color")
            )
        ),
        IppAttribute(
            "output-bin-supported",
            listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "face-down"))
        ),
        IppAttribute(
            "finishings-supported",
            listOf(IppValue.EnumValue(3), IppValue.EnumValue(4), IppValue.EnumValue(5))
        ),
        IppAttribute("copies-supported", listOf(IppValue.RangeValue(1, 99))),
        IppAttribute(
            "orientation-requested-supported",
            listOf(IppValue.EnumValue(3), IppValue.EnumValue(4))
        ),
        IppAttribute(
            "print-quality-supported",
            listOf(IppValue.EnumValue(3), IppValue.EnumValue(4), IppValue.EnumValue(5))
        ),
        IppAttribute(
            "printer-resolution-supported",
            listOf(
                IppValue.ResolutionValue(600, 600, 3),
                IppValue.ResolutionValue(300, 300, 3)
            )
        )
    )

    @Test
    fun `diagnostic outputs only allowlisted attributes with name, value tag, count and values`() {
        val extras = listOf(
            IppAttribute(
                "printer-uri-supported",
                listOf(IppValue.TextValue(IppConstants.TAG_URI, "ipps://192.168.1.20:631/ipp/print"))
            ),
            IppAttribute(
                "printer-location",
                listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "Raum 7"))
            ),
            IppAttribute(
                "printer-serial-number",
                listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "SN-SECRET-42"))
            )
        )
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(fullAllowlistedAttributes() + extras)
        )

        val attributeLines = diagnostic.lines().filter { it.contains(" | tag=") }
        assertEquals(allowedAttributes.size, attributeLines.size)
        attributeLines.forEach { line ->
            val name = line.substringBefore(" | ")
            assertTrue("Unexpected attribute in diagnostic: $name", name in allowedAttributes)
        }

        assertTrue(
            diagnostic.contains(
                "printer-make-and-model | tag=0x41 | anzahl=1 | werte=OfficeJet Pro 9010"
            )
        )
        assertTrue(diagnostic.contains("printer-state | tag=0x23 | anzahl=1 | werte=3"))
        assertTrue(diagnostic.contains("printer-is-accepting-jobs | tag=0x22 | anzahl=1 | werte=true"))
        assertTrue(diagnostic.contains("uri-security-supported | tag=0x44 | anzahl=1 | werte=tls"))
        assertTrue(
            diagnostic.contains(
                "document-format-supported | tag=0x49 | anzahl=2 | werte=application/pdf, image/jpeg"
            )
        )
        assertTrue(
            diagnostic.contains(
                "media-supported | tag=0x44 | anzahl=2 | werte=iso_a4_210x297mm, na_letter_8.5x11in"
            )
        )
        assertTrue(
            diagnostic.contains(
                "sides-supported | tag=0x44 | anzahl=2 | werte=one-sided, two-sided-long-edge"
            )
        )
        assertTrue(
            diagnostic.contains(
                "print-color-mode-supported | tag=0x44 | anzahl=2 | werte=monochrome, color"
            )
        )
        assertTrue(
            diagnostic.contains("output-bin-supported | tag=0x44 | anzahl=1 | werte=face-down")
        )
        assertTrue(
            diagnostic.contains(
                "finishings-supported | tag=0x23 | anzahl=3 | werte=3, 4, 5"
            )
        )
        assertTrue(diagnostic.contains("copies-supported | tag=0x33 | anzahl=1 | werte=1..99"))
        assertTrue(
            diagnostic.contains(
                "orientation-requested-supported | tag=0x23 | anzahl=2 | werte=3, 4"
            )
        )
        assertTrue(
            diagnostic.contains(
                "print-quality-supported | tag=0x23 | anzahl=3 | werte=3, 4, 5"
            )
        )
        assertTrue(
            diagnostic.contains(
                "printer-resolution-supported | tag=0x32 | anzahl=2 | werte=600x600 (Einheit 3), 300x300 (Einheit 3)"
            )
        )
        assertTrue(diagnostic.contains("3 weitere Attribute nicht angezeigt"))

        listOf(
            "printer-uri-supported",
            "printer-location",
            "printer-serial-number",
            "192.168.1.20",
            "Raum 7",
            "SN-SECRET-42",
            "ipps://"
        ).forEach { forbidden ->
            assertFalse(
                "Diagnostic must not contain $forbidden",
                diagnostic.contains(forbidden, ignoreCase = true)
            )
        }
    }

    @Test
    fun `diagnostic reports empty values and missing allowlist attributes`() {
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute("copies-supported", emptyList()),
                    IppAttribute("orientation-requested-supported", emptyList())
                )
            )
        )

        assertTrue(diagnostic.contains("copies-supported | tag=- | anzahl=0 | werte=-"))
        assertTrue(
            diagnostic.contains("orientation-requested-supported | tag=- | anzahl=0 | werte=-")
        )
        assertTrue(diagnostic.contains("media-supported: nicht in der Antwort enthalten"))
        assertTrue(diagnostic.contains("printer-resolution-supported: nicht in der Antwort enthalten"))
        assertTrue(diagnostic.contains("0 weitere Attribute nicht angezeigt"))
        assertTrue(
            diagnostic.contains("orientation-requested-supported: ohne Werte gesendet")
        )
    }

    @Test
    fun `diagnostic handles unknown value tags, raw bytes and collections without leaking content`() {
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute(
                        "finishings-supported",
                        listOf(
                            IppValue.UnknownTagValue(0x5E, 42),
                            IppValue.EnumValue(4)
                        )
                    ),
                    IppAttribute(
                        "document-format-supported",
                        listOf(
                            IppValue.OctetValue(
                                IppConstants.TAG_OCTET_STRING,
                                byteArrayOf(0xDE.toByte(), 0xAD.toByte(), 0xBE.toByte(), 0xEF.toByte())
                            )
                        )
                    ),
                    IppAttribute(
                        "copies-supported",
                        listOf(IppValue.OutOfBandValue(IppConstants.TAG_UNKNOWN))
                    ),
                    IppAttribute(
                        "media-supported",
                        listOf(
                            IppValue.CollectionValue(
                                listOf(
                                    IppAttribute(
                                        "media-size-name",
                                        listOf(
                                            IppValue.TextValue(
                                                IppConstants.TAG_KEYWORD,
                                                "iso_a4_210x297mm"
                                            )
                                        )
                                    )
                                )
                            )
                        )
                    )
                )
            )
        )

        assertTrue(
            diagnostic.contains(
                "finishings-supported | tag=0x5E,0x23 | anzahl=2 | werte=[unbekannter Wert, 42 Bytes], 4"
            )
        )
        assertTrue(
            diagnostic.contains(
                "document-format-supported | tag=0x30 | anzahl=1 | werte=[Bytes, 4 Bytes]"
            )
        )
        assertTrue(
            diagnostic.contains(
                "copies-supported | tag=0x12 | anzahl=1 | werte=[out-of-band 0x12]"
            )
        )
        assertTrue(
            diagnostic.contains(
                "media-supported | tag=0x34 | anzahl=1 | werte=[Collection, 1 Mitglieder]"
            )
        )
        listOf("DEADBEEF", "DE AD BE EF", "222", "iso_a4_210x297mm").forEach { forbidden ->
            assertFalse(
                "Diagnostic must not contain $forbidden",
                diagnostic.contains(forbidden, ignoreCase = true)
            )
        }
    }

    @Test
    fun `diagnostic bounds value lengths, value counts and total output size`() {
        val longText = "X".repeat(500)
        val manyValues = (1..100).map { index ->
            IppValue.TextValue(IppConstants.TAG_KEYWORD, "V".repeat(500) + index)
        }
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute(
                        "printer-make-and-model",
                        listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, longText))
                    ),
                    IppAttribute("media-supported", manyValues)
                )
            )
        )

        assertTrue(diagnostic.length <= 4096)
        assertFalse(diagnostic.contains("X".repeat(121)))
        assertTrue(diagnostic.contains("…"))
        assertTrue(diagnostic.contains("anzahl=100"))
        assertTrue(diagnostic.contains("weitere Werte"))
    }

    @Test
    fun `diagnostic reports orientation single value, multiple values and missing`() {
        val single = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute(
                        "orientation-requested-supported",
                        listOf(IppValue.EnumValue(3))
                    )
                )
            )
        )
        assertTrue(
            single.contains(
                "orientation-requested-supported | tag=0x23 | anzahl=1 | werte=3"
            )
        )
        assertTrue(single.contains("orientation-requested-supported: mit genau einem Wert gesendet"))
        assertFalse(single.contains("mit mehreren Werten"))

        val multiple = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute(
                        "orientation-requested-supported",
                        listOf(
                            IppValue.EnumValue(3),
                            IppValue.EnumValue(4),
                            IppValue.EnumValue(5),
                            IppValue.EnumValue(6)
                        )
                    )
                )
            )
        )
        assertTrue(
            multiple.contains(
                "orientation-requested-supported | tag=0x23 | anzahl=4 | werte=3, 4, 5, 6"
            )
        )
        assertTrue(
            multiple.contains("orientation-requested-supported: mit mehreren Werten (4) gesendet")
        )

        val missing = PrintDisplayFormatter.formatDiagnostic(outcomeFor(emptyList()))
        assertTrue(missing.contains("orientation-requested-supported: nicht gesendet"))
    }

    @Test
    fun `diagnostic counts many extra attributes without printing their names or values`() {
        val extras = (1..25).map { index ->
            IppAttribute(
                "x-extra-$index",
                listOf(
                    IppValue.TextValue(
                        IppConstants.TAG_TEXT_WITHOUT_LANGUAGE,
                        "192.168.1.$index printer-$index.local"
                    )
                )
            )
        }
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute("printer-state", listOf(IppValue.EnumValue(3)))
                ) + extras
            )
        )

        assertTrue(diagnostic.contains("25 weitere Attribute nicht angezeigt"))
        assertTrue(diagnostic.contains("printer-state | tag=0x23 | anzahl=1 | werte=3"))
        assertFalse(diagnostic.contains("x-extra-"))
        assertFalse(diagnostic.contains("192.168.1."))
        assertFalse(diagnostic.contains("printer-1.local"))
    }

    @Test
    fun `diagnostic redacts sensitive tokens and URIs inside allowlisted values`() {
        val sensitiveText = listOf(
            "HP 192.168.1.5",
            "printer-room102.local",
            "AA:BB:CC:DD:EE:FF",
            "550e8400-e29b-41d4-a716-446655440000",
            "SN-123456",
            "http://printer-room102.local/x"
        ).joinToString(" ")
        val diagnostic = PrintDisplayFormatter.formatDiagnostic(
            outcomeFor(
                listOf(
                    IppAttribute(
                        "printer-make-and-model",
                        listOf(
                            IppValue.TextValue(
                                IppConstants.TAG_TEXT_WITHOUT_LANGUAGE,
                                sensitiveText
                            )
                        )
                    ),
                    IppAttribute(
                        "uri-security-supported",
                        listOf(
                            IppValue.TextValue(
                                IppConstants.TAG_URI,
                                "ipps://192.168.1.5:631/ipp/print"
                            )
                        )
                    )
                )
            )
        )

        assertTrue(diagnostic.contains("[ausgeblendet]"))
        listOf(
            "192.168.1.5",
            "printer-room102.local",
            "AA:BB:CC:DD:EE:FF",
            "550e8400",
            "SN-123456",
            "http://",
            "ipps://"
        ).forEach { forbidden ->
            assertFalse(
                "Diagnostic must not contain $forbidden",
                diagnostic.contains(forbidden, ignoreCase = true)
            )
        }
    }

    @Test
    fun `diagnostic without decoded response does not leak error address`() {
        val outcome = IppQueryOutcome(
            printerInfo = PrinterInfo(
                uri = "ipps://192.168.1.20:631/ipp/print",
                name = "printer-room.local"
            ),
            capabilities = CapabilitiesEngine.unknownCapabilities(),
            decodeResult = IppDecodeResult.Error("Verbindung zu 192.168.1.20 fehlgeschlagen"),
            encrypted = true,
            warnings = listOf("Warnung für 192.168.1.20"),
            errorMessage = "ipps://192.168.1.20:631/ipp/print nicht erreichbar",
            resolvedHostPort = "192.168.1.20:631"
        )

        val diagnostic = PrintDisplayFormatter.formatDiagnostic(outcome)
        assertEquals(
            "Drucker-Diagnose (nur freigegebene IPP-Attribute)\nKeine dekodierte IPP-Antwort verfügbar.",
            diagnostic
        )
        assertFalse(diagnostic.contains("192.168.1.20"))
        assertFalse(diagnostic.contains("printer-room.local"))
        assertFalse(diagnostic.contains("ipps://"))
    }
}
