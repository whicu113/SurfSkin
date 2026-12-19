package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.CapabilitiesEngine
import com.monkee.iservplan.printing.core.PrintConfirmationFormatter
import com.monkee.iservplan.printing.core.PrintJob
import com.monkee.iservplan.printing.core.PrinterInfo
import com.monkee.iservplan.printing.ipp.IppDecodeResult
import com.monkee.iservplan.printing.ipp.IppQueryOutcome
import com.monkee.iservplan.printing.iserv.GroupingStatus
import com.monkee.iservplan.printing.security.PinChallenge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintConfirmationFormatterTest {

    private fun outcome(
        encrypted: Boolean = true,
        pinChallenge: PinChallenge? = null,
        success: Boolean = true
    ): IppQueryOutcome = IppQueryOutcome(
        printerInfo = PrinterInfo(uri = "ipps://192.168.1.50:631/ipp/print", name = "printer"),
        capabilities = CapabilitiesEngine.unknownCapabilities(),
        decodeResult = if (success) {
            IppDecodeResult.Success(
                com.monkee.iservplan.printing.ipp.IppResponse(
                    majorVersion = 2,
                    minorVersion = 0,
                    statusCode = 0,
                    requestId = 1,
                    groups = emptyList()
                )
            )
        } else null,
        encrypted = encrypted,
        warnings = emptyList(),
        pinChallenge = pinChallenge
    )

    @Test
    fun `pages label hides raw diagnostics and handles singular`() {
        assertEquals("Nicht ermittelbar", PrintConfirmationFormatter.pagesLabel(null))
        assertEquals("1 Seite", PrintConfirmationFormatter.pagesLabel(1))
        assertEquals("5 Seiten", PrintConfirmationFormatter.pagesLabel(5))
        assertFalse(PrintConfirmationFormatter.pagesLabel(5).contains("data-unknown"))
    }

    @Test
    fun `cost label explains missing iserv cost information`() {
        assertEquals("IServ zeigt keine Kosten an", PrintConfirmationFormatter.costLabel(PrintJob.COST_UNKNOWN_LABEL))
        assertEquals("IServ zeigt keine Kosten an", PrintConfirmationFormatter.costLabel(""))
        assertEquals("0,10 €", PrintConfirmationFormatter.costLabel("0,10 €"))
    }

    @Test
    fun `certificate status is omitted when no ipp target exists`() {
        assertNull(PrintConfirmationFormatter.certificateStatus("", null))
    }

    @Test
    fun `unconfirmed and changed certificates are never shown as trusted`() {
        val unconfirmed = PrintConfirmationFormatter.certificateStatus(
            "ipps://192.168.1.50:631/ipp/print",
            outcome(
                pinChallenge = PinChallenge.ConfirmationRequired(
                    hostPort = "192.168.1.50:631",
                    actualFingerprint = "AA:BB",
                    subject = "CN=Printer"
                )
            )
        )
        assertEquals("Unbekannt – noch nicht bestätigt", unconfirmed)
        assertFalse(unconfirmed!!.contains("vertrau", ignoreCase = true))

        val mismatch = PrintConfirmationFormatter.certificateStatus(
            "ipps://192.168.1.50:631/ipp/print",
            outcome(
                pinChallenge = PinChallenge.Mismatch(
                    hostPort = "192.168.1.50:631",
                    expectedFingerprint = "AA:BB",
                    actualFingerprint = "CC:DD",
                    subject = "CN=Printer"
                )
            )
        )
        assertEquals("Geändert – nicht bestätigt", mismatch)
    }

    @Test
    fun `certificate status distinguishes checked encrypted and unencrypted connections`() {
        assertEquals(
            "Verbindung geprüft",
            PrintConfirmationFormatter.certificateStatus("ipps://192.168.1.50:631/ipp/print", outcome(encrypted = true))
        )
        assertEquals(
            "Nicht verwendet (unverschlüsselt)",
            PrintConfirmationFormatter.certificateStatus("ipp://192.168.1.50:631/ipp/print", outcome(encrypted = false))
        )
        assertEquals(
            "Noch nicht geprüft",
            PrintConfirmationFormatter.certificateStatus("ipps://192.168.1.50:631/ipp/print", null)
        )
        assertEquals(
            "Prüfung nicht abgeschlossen",
            PrintConfirmationFormatter.certificateStatus("ipps://192.168.1.50:631/ipp/print", outcome(success = false))
        )
    }

    @Test
    fun `printer group labels use plain german wording`() {
        assertEquals("Einzelner Drucker", GroupingStatus.UNRESOLVED.displayBadge)
        assertEquals("Drucker-Gruppe (ungeprüft)", GroupingStatus.SUGGESTED_PROFILE_FAMILY.displayBadge)
        assertTrue(GroupingStatus.USER_CONFIRMED.displayBadge.isNotBlank())
        assertTrue(GroupingStatus.VERIFIED_DEVICE.displayBadge.isNotBlank())
    }
}
