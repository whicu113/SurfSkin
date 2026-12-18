package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.CapabilitiesEngine
import com.monkee.iservplan.printing.core.CopiesRange
import com.monkee.iservplan.printing.core.DuplexMode
import com.monkee.iservplan.printing.core.FinishingOption
import com.monkee.iservplan.printing.core.PrintColorMode
import com.monkee.iservplan.printing.core.PrintDisplayFormatter
import com.monkee.iservplan.printing.core.PrintOrientation
import com.monkee.iservplan.printing.core.PrinterState
import com.monkee.iservplan.printing.core.PrinterSupportState
import com.monkee.iservplan.printing.core.SchoolApprovalState
import com.monkee.iservplan.printing.ipp.IppAttribute
import com.monkee.iservplan.printing.ipp.IppAttributeGroup
import com.monkee.iservplan.printing.ipp.IppConstants
import com.monkee.iservplan.printing.ipp.IppDecodeLimits
import com.monkee.iservplan.printing.ipp.IppDecodeResult
import com.monkee.iservplan.printing.ipp.IppDecoder
import com.monkee.iservplan.printing.ipp.IppEncoder
import com.monkee.iservplan.printing.ipp.IppResponse
import com.monkee.iservplan.printing.ipp.IppValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class IppCodecAndCapabilitiesTest {

    @Test
    fun `encodeGetPrinterAttributes produces valid RFC 8010 header and requested attributes`() {
        val bytes = IppEncoder.encodeGetPrinterAttributes(
            printerUri = "ipps://printer.local:631/ipp/print",
            requestId = 42
        )

        assertTrue(bytes.size > 20)
        assertEquals(2, bytes[0].toInt() and 0xFF) // major 2
        assertEquals(0, bytes[1].toInt() and 0xFF) // minor 0
        assertEquals(0x00, bytes[2].toInt() and 0xFF) // op high
        assertEquals(0x0B, bytes[3].toInt() and 0xFF) // op low (Get-Printer-Attributes)
        assertEquals(42, bytes[7].toInt() and 0xFF)   // requestId
        assertEquals(IppConstants.TAG_OPERATION_ATTRIBUTES, bytes[8].toInt() and 0xFF)
        assertEquals(IppConstants.TAG_END_OF_ATTRIBUTES, bytes.last().toInt() and 0xFF)
    }

    @Test
    fun `default requested attributes include print quality and printer resolution for diagnostics`() {
        val requested = IppConstants.DEFAULT_REQUESTED_ATTRIBUTES
        assertTrue(requested.containsAll(PrintDisplayFormatter.DIAGNOSTIC_ALLOWED_ATTRIBUTES))
        assertTrue(requested.contains("print-quality-supported"))
        assertTrue(requested.contains("printer-resolution-supported"))
        assertTrue(requested.contains("media-col-database"))
        assertTrue(requested.contains("finishings-col-database"))

        val encoded = IppEncoder.encodeGetPrinterAttributes(
            printerUri = "ipps://printer.local:631/ipp/print"
        )
        val encodedAscii = String(encoded, Charsets.ISO_8859_1)
        assertTrue(encodedAscii.contains("print-quality-supported"))
        assertTrue(encodedAscii.contains("printer-resolution-supported"))
    }

    @Test
    fun `round trip synthetic Get-Printer-Attributes response preserves all attributes and collections`() {
        val syntheticResponse = buildSyntheticFullPrinterResponse(requestId = 77)
        val encoded = IppEncoder.encodeResponse(syntheticResponse)

        val decoded = IppDecoder().decodeResponse(encoded)
        assertTrue(decoded is IppDecodeResult.Success)
        val resp = (decoded as IppDecodeResult.Success).response

        assertEquals(IppConstants.STATUS_OK, resp.statusCode)
        assertEquals(77, resp.requestId)
        assertEquals(
            listOf("Synthetic Office MFP 3000"),
            resp.findAttributes("printer-make-and-model").filterIsInstance<IppValue.TextValue>().map { it.text }
        )
        val mediaCols = resp.findAttributes("media-col-database").filterIsInstance<IppValue.CollectionValue>()
        assertEquals(1, mediaCols.size)
        assertEquals("iso_a4_210x297mm", (mediaCols.first().members.first().values.first() as IppValue.TextValue).text)
    }

    @Test
    fun `decoder skips unknown value tags and unknown attributes cleanly`() {
        val out = ByteArrayOutputStream()
        // Header: v2.0, status 0x0000, reqId 1
        out.write(byteArrayOf(2, 0, 0, 0, 0, 0, 0, 1))
        out.write(IppConstants.TAG_PRINTER_ATTRIBUTES)
        // Unknown value tag 0x5E with 3 bytes payload
        writeAttr(out, 0x5E, "x-vendor-custom", byteArrayOf(1, 2, 3))
        // Known attribute afterwards
        writeAttr(out, IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "printer-make-and-model", "MockPrinter".toByteArray())
        out.write(IppConstants.TAG_END_OF_ATTRIBUTES)

        val result = IppDecoder().decodeResponse(out.toByteArray())
        assertTrue(result is IppDecodeResult.Success)
        val resp = (result as IppDecodeResult.Success).response
        val unknown = resp.findAttributes("x-vendor-custom").first()
        assertTrue(unknown is IppValue.UnknownTagValue)
        assertEquals(0x5E, unknown.tag)
        assertEquals(
            listOf("MockPrinter"),
            resp.findAttributes("printer-make-and-model").filterIsInstance<IppValue.TextValue>().map { it.text }
        )
    }

    @Test
    fun `decoder handles truncated, malformed and oversized payloads without crashing`() {
        val decoder = IppDecoder(
            IppDecodeLimits(
                maxMessageBytes = 1024,
                maxNameLength = 32,
                maxValueLength = 64
            )
        )

        // Too short
        assertTrue(decoder.decodeResponse(byteArrayOf(2, 0, 0)) is IppDecodeResult.Error)

        // Truncated before end-of-attributes
        val truncated = byteArrayOf(2, 0, 0, 0, 0, 0, 0, 1, IppConstants.TAG_PRINTER_ATTRIBUTES.toByte())
        assertTrue(decoder.decodeResponse(truncated) is IppDecodeResult.Error)

        // Oversized message
        assertTrue(decoder.decodeResponse(ByteArray(2048)) is IppDecodeResult.Error)

        // Oversized value length header (claims 500 bytes, limit is 64)
        val oversizedHeader = ByteArrayOutputStream().apply {
            write(byteArrayOf(2, 0, 0, 0, 0, 0, 0, 1, IppConstants.TAG_PRINTER_ATTRIBUTES.toByte()))
            write(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE.toByte().let { byteArrayOf(it) })
            write(byteArrayOf(0, 4)) // nameLen = 4
            write("test".toByteArray())
            write(byteArrayOf(0x01, 0xF4.toByte())) // valueLen = 500
        }.toByteArray()
        assertTrue(decoder.decodeResponse(oversizedHeader) is IppDecodeResult.Error)
    }

    @Test
    fun `capabilities engine maps full synthetic IPP response with two separate states`() {
        val resp = buildSyntheticFullPrinterResponse(requestId = 1)
        val info = CapabilitiesEngine.buildPrinterInfo(
            uri = "ipps://printer.local:631/ipp/print",
            fallbackName = "Drucker",
            response = resp
        )
        val caps = CapabilitiesEngine.evaluateCapabilities(resp)

        assertEquals("Synthetic Office MFP 3000", info.name)
        assertEquals(PrinterState.IDLE, info.state)
        assertEquals(true, info.isAcceptingJobs)
        assertEquals(listOf("tls"), info.uriSecuritySupported)
        assertEquals(listOf("application/pdf", "image/jpeg"), info.supportedDocumentFormats)

        assertEquals(PrinterSupportState.SUPPORTED, caps.mediaFormats.printerSupport)
        assertEquals(SchoolApprovalState.UNKNOWN, caps.mediaFormats.schoolApproval)
        assertEquals(listOf("iso_a4_210x297mm", "iso_a3_297x420mm"), caps.mediaFormats.value)

        assertEquals(PrinterSupportState.SUPPORTED, caps.mediaCollectionCount.printerSupport)
        assertEquals(1, caps.mediaCollectionCount.value)

        assertEquals(listOf(PrintColorMode.MONOCHROME, PrintColorMode.COLOR), caps.colorModes.value)
        assertEquals(listOf(DuplexMode.ONE_SIDED, DuplexMode.TWO_SIDED_LONG_EDGE), caps.duplexModes.value)
        assertEquals(listOf("face-down"), caps.outputBins.value)

        assertEquals(
            listOf(
                FinishingOption.NONE,
                FinishingOption.STAPLE,
                FinishingOption.PUNCH,
                FinishingOption.STAPLE_TOP_LEFT,
                FinishingOption.PUNCH_DUAL_LEFT,
                FinishingOption.FOLD_HALF
            ),
            caps.finishings.value
        )
        assertEquals(listOf(9999), caps.unknownFinishingCodes)
        assertEquals(1, caps.finishingsCollectionCount.value)
        assertEquals(CopiesRange(1, 99), caps.copiesRange.value)
        assertEquals(listOf(PrintOrientation.PORTRAIT, PrintOrientation.LANDSCAPE), caps.orientations.value)
    }

    @Test
    fun `decoder and capabilities engine read all multi-valued enum entries for orientation and finishings`() {
        val synthetic = IppResponse(
            majorVersion = 2,
            minorVersion = 0,
            statusCode = IppConstants.STATUS_OK,
            requestId = 9,
            groups = listOf(
                IppAttributeGroup(
                    IppConstants.TAG_PRINTER_ATTRIBUTES,
                    listOf(
                        IppAttribute(
                            "orientation-requested-supported",
                            listOf(
                                IppValue.EnumValue(3),
                                IppValue.EnumValue(4),
                                IppValue.EnumValue(5),
                                IppValue.EnumValue(6)
                            )
                        ),
                        IppAttribute(
                            "finishings-supported",
                            listOf(
                                IppValue.EnumValue(3),
                                IppValue.EnumValue(4),
                                IppValue.EnumValue(5),
                                IppValue.EnumValue(20)
                            )
                        )
                    )
                )
            )
        )

        val encoded = IppEncoder.encodeResponse(synthetic)
        val decoded = IppDecoder().decodeResponse(encoded)
        assertTrue(decoded is IppDecodeResult.Success)
        val caps = CapabilitiesEngine.evaluateCapabilities((decoded as IppDecodeResult.Success).response)

        assertEquals(
            listOf(
                com.monkee.iservplan.printing.core.PrintOrientation.PORTRAIT,
                com.monkee.iservplan.printing.core.PrintOrientation.LANDSCAPE,
                com.monkee.iservplan.printing.core.PrintOrientation.REVERSE_LANDSCAPE,
                com.monkee.iservplan.printing.core.PrintOrientation.REVERSE_PORTRAIT
            ),
            caps.orientations.value
        )
        assertEquals(
            listOf("Hochformat", "Querformat", "Querformat (gedreht)", "Hochformat (gedreht)"),
            caps.orientations.value.map { com.monkee.iservplan.printing.core.PrintDisplayFormatter.orientationToGerman(it) }
        )
        assertEquals(
            listOf(FinishingOption.NONE, FinishingOption.STAPLE, FinishingOption.PUNCH, FinishingOption.STAPLE_TOP_LEFT),
            caps.finishings.value
        )
    }

    @Test
    fun `capabilities engine distinguishes NOT_REPORTED from UNKNOWN and keeps schoolApproval UNKNOWN`() {
        // Case 1: Query failed (response == null) -> UNKNOWN ("Nicht ermittelbar")
        val unknownCaps = CapabilitiesEngine.evaluateCapabilities(null)
        assertEquals(PrinterSupportState.UNKNOWN, unknownCaps.colorModes.printerSupport)
        assertEquals(SchoolApprovalState.UNKNOWN, unknownCaps.colorModes.schoolApproval)
        assertEquals(PrinterSupportState.UNKNOWN, unknownCaps.finishings.printerSupport)

        // Case 2: Printer responded, but did not report finishings or duplex (and returned out-of-band unknown for copies)
        val partialResp = IppResponse(
            majorVersion = 2,
            minorVersion = 0,
            statusCode = IppConstants.STATUS_OK,
            requestId = 2,
            groups = listOf(
                IppAttributeGroup(
                    IppConstants.TAG_PRINTER_ATTRIBUTES,
                    listOf(
                        IppAttribute("media-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm"))),
                        IppAttribute("copies-supported", listOf(IppValue.OutOfBandValue(IppConstants.TAG_UNKNOWN)))
                    )
                )
            )
        )
        val partialCaps = CapabilitiesEngine.evaluateCapabilities(partialResp)
        assertEquals(PrinterSupportState.SUPPORTED, partialCaps.mediaFormats.printerSupport)
        assertEquals(PrinterSupportState.NOT_REPORTED, partialCaps.duplexModes.printerSupport)
        assertEquals(PrinterSupportState.NOT_REPORTED, partialCaps.finishings.printerSupport)
        assertEquals(PrinterSupportState.NOT_REPORTED, partialCaps.copiesRange.printerSupport)
        assertNull(partialCaps.copiesRange.value)
        assertEquals(SchoolApprovalState.UNKNOWN, partialCaps.mediaFormats.schoolApproval)
        assertEquals(SchoolApprovalState.UNKNOWN, partialCaps.finishings.schoolApproval)
    }

    private fun buildSyntheticFullPrinterResponse(requestId: Int): IppResponse {
        val mediaCol = IppValue.CollectionValue(
            listOf(
                IppAttribute("media-size-name", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm")))
            )
        )
        val finishingCol = IppValue.CollectionValue(
            listOf(
                IppAttribute("finishing-template", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "staple-top-left")))
            )
        )
        return IppResponse(
            majorVersion = 2,
            minorVersion = 0,
            statusCode = IppConstants.STATUS_OK,
            requestId = requestId,
            groups = listOf(
                IppAttributeGroup(
                    IppConstants.TAG_OPERATION_ATTRIBUTES,
                    listOf(
                        IppAttribute("attributes-charset", listOf(IppValue.TextValue(IppConstants.TAG_CHARSET, "utf-8"))),
                        IppAttribute("attributes-natural-language", listOf(IppValue.TextValue(IppConstants.TAG_NATURAL_LANGUAGE, "de")))
                    )
                ),
                IppAttributeGroup(
                    IppConstants.TAG_PRINTER_ATTRIBUTES,
                    listOf(
                        IppAttribute("printer-make-and-model", listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "Synthetic Office MFP 3000"))),
                        IppAttribute("printer-state", listOf(IppValue.EnumValue(3))),
                        IppAttribute("printer-is-accepting-jobs", listOf(IppValue.BoolValue(true))),
                        IppAttribute("uri-security-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "tls"))),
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
                                IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a3_297x420mm")
                            )
                        ),
                        IppAttribute("media-col-database", listOf(mediaCol)),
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
                        IppAttribute("output-bin-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "face-down"))),
                        IppAttribute(
                            "finishings-supported",
                            listOf(
                                IppValue.EnumValue(3),
                                IppValue.EnumValue(4),
                                IppValue.EnumValue(5),
                                IppValue.EnumValue(20),
                                IppValue.EnumValue(70),
                                IppValue.EnumValue(93),
                                IppValue.EnumValue(9999)
                            )
                        ),
                        IppAttribute("finishings-col-database", listOf(finishingCol)),
                        IppAttribute("copies-supported", listOf(IppValue.RangeValue(1, 99))),
                        IppAttribute(
                            "orientation-requested-supported",
                            listOf(IppValue.EnumValue(3), IppValue.EnumValue(4))
                        )
                    )
                )
            )
        )
    }

    private fun writeAttr(out: ByteArrayOutputStream, tag: Int, name: String, value: ByteArray) {
        out.write(tag)
        val nameBytes = name.toByteArray()
        out.write((nameBytes.size ushr 8) and 0xFF)
        out.write(nameBytes.size and 0xFF)
        out.write(nameBytes)
        out.write((value.size ushr 8) and 0xFF)
        out.write(value.size and 0xFF)
        out.write(value)
    }
}
