package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.printing.iserv.IservPrintSession
import com.monkee.iservplan.printing.iserv.IservPrintWebBridge
import com.monkee.iservplan.printing.iserv.PrintSubmitGate
import com.monkee.iservplan.printing.iserv.SubmitConfirmationToken
import org.junit.Assert.*
import org.junit.Test

class PrintSubmitGateTest {

    private val activeProfile = IservPrintProfile(
        runtimeValue = "PROFILE_08",
        order = 8,
        room = "Lehrerzimmer",
        label = "Canon-LZ-rechts-A3",
        isDisabled = false
    )

    private val disabledProfile = activeProfile.copy(isDisabled = true)

    @Test
    fun `without confirmation or on cancel no submit happens`() {
        val gate = PrintSubmitGate()
        var executed = 0

        assertFalse(gate.requestSubmit(confirmed = false, isFixturePreview = false, profile = activeProfile) { executed++ })

        // Prepared confirmation can still be cancelled before any submission
        val token = gate.prepareConfirmation(profile = activeProfile, copies = 1, isFixturePreview = false)
        assertNotNull(token)
        gate.cancelConfirmation()
        assertFalse(
            gate.requestSubmit(
                confirmed = true,
                isFixturePreview = false,
                profile = activeProfile,
                copies = 1,
                token = token
            ) { executed++ }
        )
        assertEquals(0, executed)
        assertEquals(0, gate.submitCount)
        assertFalse(gate.submitInFlight)
    }

    @Test
    fun `fixture preview, disabled profile, blank profile, invalid copies and missing token never allow submit`() {
        val gate = PrintSubmitGate()
        var executed = 0

        assertNull(gate.prepareConfirmation(profile = activeProfile, copies = 1, isFixturePreview = true))
        assertNull(gate.prepareConfirmation(profile = disabledProfile, copies = 1, isFixturePreview = false))
        assertNull(gate.prepareConfirmation(profile = null, copies = 1, isFixturePreview = false))
        assertNull(gate.prepareConfirmation(profile = activeProfile, copies = 0, isFixturePreview = false))

        val forgedToken = SubmitConfirmationToken(
            runtimeValue = activeProfile.runtimeValue,
            copies = 1,
            contextEpoch = gate.getCurrentEpoch()
        )
        assertFalse(gate.requestSubmit(true, isFixturePreview = true, profile = activeProfile, copies = 1, token = forgedToken) { executed++ })
        assertFalse(gate.requestSubmit(true, isFixturePreview = false, profile = disabledProfile, copies = 1, token = forgedToken) { executed++ })
        assertFalse(gate.requestSubmit(true, isFixturePreview = false, profile = null, copies = 1, token = forgedToken) { executed++ })
        assertFalse(gate.requestSubmit(true, isFixturePreview = false, profile = activeProfile, copies = 0, token = forgedToken) { executed++ })

        // A direct request without prepareConfirmation/token must not bypass the gate
        assertFalse(gate.requestSubmit(confirmed = true, isFixturePreview = false, profile = activeProfile) { executed++ })

        val prepared = gate.prepareConfirmation(activeProfile, copies = 1, isFixturePreview = false)
        assertNotNull(prepared)
        assertFalse(
            gate.requestSubmit(
                confirmed = true,
                isFixturePreview = false,
                profile = activeProfile,
                copies = 1,
                token = null
            ) { executed++ }
        )
        assertEquals(0, executed)
        assertEquals(0, gate.submitCount)
        assertFalse(gate.submitInFlight)
    }

    @Test
    fun `single confirmation allows exactly one invocation while in flight`() {
        val gate = PrintSubmitGate()
        var executed = 0
        val token = gate.prepareConfirmation(profile = activeProfile, copies = 1, isFixturePreview = false)
        assertNotNull(token)

        assertTrue(
            gate.requestSubmit(true, isFixturePreview = false, profile = activeProfile, copies = 1, token = token) { executed++ }
        )
        // Immediate double tap is blocked
        assertFalse(
            gate.requestSubmit(true, isFixturePreview = false, profile = activeProfile, copies = 1, token = token) { executed++ }
        )
        assertEquals(1, executed)
        assertEquals(1, gate.submitCount)
        assertTrue(gate.submitInFlight)

        gate.resetAfterCompletion()
        assertFalse(gate.submitInFlight)
    }

    @Test
    fun `session triggerNativePrintSubmit only touches existing IServ print button`() {
        val capturedScripts = mutableListOf<String>()
        val fakeBridge = object : IservPrintWebBridge {
            override fun evaluateScript(script: String, callback: (String?) -> Unit) {
                capturedScripts.add(script)
                callback("true")
            }
        }
        val session = IservPrintSession(fakeBridge)
        var ok = false

        session.triggerNativePrintSubmit { ok = it }

        assertTrue(ok)
        assertEquals(1, capturedScripts.size)
        val script = capturedScripts.first()
        assertTrue(script.contains("print_actions_print"))
        assertFalse(script.contains("fetch("))
        assertFalse(script.contains("XMLHttpRequest"))
        assertFalse(script.contains("document.cookie"))
        assertFalse(script.contains("print__token"))
        // Must enforce top-frame and /iserv/job/ print-page context guard
        assertTrue(script.contains("window.top !== window.self"))
        assertTrue(script.contains("/iserv/job/"))
        assertTrue(script.contains("table.printerchoice"))
    }

    @Test
    fun `stale confirmation token is rejected after profile, copies, or context change`() {
        val gate = PrintSubmitGate()
        val otherProfile = activeProfile.copy(runtimeValue = "PROFILE_09", order = 9)
        var executed = 0

        // Token bound to activeProfile, copies=2
        val token1 = gate.prepareConfirmation(activeProfile, copies = 2, isFixturePreview = false)
        assertNotNull(token1)

        // Different profile rejected
        assertFalse(gate.requestSubmit(true, false, otherProfile, copies = 2, token = token1) { executed++ })
        assertEquals(0, executed)

        // Different copies rejected
        val token2 = gate.prepareConfirmation(activeProfile, copies = 2, isFixturePreview = false)
        assertFalse(gate.requestSubmit(true, false, activeProfile, copies = 3, token = token2) { executed++ })
        assertEquals(0, executed)

        // Context epoch change (page navigation/refresh) invalidates pending confirmation
        val token3 = gate.prepareConfirmation(activeProfile, copies = 2, isFixturePreview = false)
        gate.advanceContextEpoch()
        assertFalse(gate.requestSubmit(true, false, activeProfile, copies = 2, token = token3) { executed++ })
        assertEquals(0, executed)

        // Valid single-use token succeeds once and cannot be replayed
        val token4 = gate.prepareConfirmation(activeProfile, copies = 2, isFixturePreview = false)
        assertTrue(gate.requestSubmit(true, false, activeProfile, copies = 2, token = token4) { executed++ })
        gate.resetAfterCompletion()
        assertFalse(gate.requestSubmit(true, false, activeProfile, copies = 2, token = token4) { executed++ })
        assertEquals(1, executed)
    }

    @Test
    fun `profile disabled after confirmation preparation is rejected`() {
        val gate = PrintSubmitGate()
        var executed = 0
        val token = gate.prepareConfirmation(activeProfile, copies = 1, isFixturePreview = false)
        assertNotNull(token)

        val nowDisabled = activeProfile.copy(isDisabled = true)
        assertFalse(gate.requestSubmit(true, false, nowDisabled, copies = 1, token = token) { executed++ })
        assertEquals(0, executed)
        assertEquals(0, gate.submitCount)
        assertFalse(gate.submitInFlight)
    }
}
