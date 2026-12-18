package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.iserv.IservPrintProfile
import com.monkee.iservplan.printing.iserv.IservPrintSession
import com.monkee.iservplan.printing.iserv.IservPrintWebBridge
import com.monkee.iservplan.printing.iserv.PrintSubmitGate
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
        assertEquals(0, executed)
        assertEquals(0, gate.submitCount)
        assertFalse(gate.submitInFlight)
    }

    @Test
    fun `fixture preview and disabled profile never allow submit`() {
        val gate = PrintSubmitGate()
        var executed = 0

        assertFalse(gate.requestSubmit(confirmed = true, isFixturePreview = true, profile = activeProfile) { executed++ })
        assertFalse(gate.requestSubmit(confirmed = true, isFixturePreview = false, profile = disabledProfile) { executed++ })
        assertFalse(gate.requestSubmit(confirmed = true, isFixturePreview = false, profile = null) { executed++ })
        assertEquals(0, executed)
        assertEquals(0, gate.submitCount)
    }

    @Test
    fun `single confirmation allows exactly one invocation while in flight`() {
        val gate = PrintSubmitGate()
        var executed = 0

        assertTrue(gate.requestSubmit(confirmed = true, isFixturePreview = false, profile = activeProfile) { executed++ })
        // Immediate double tap is blocked
        assertFalse(gate.requestSubmit(confirmed = true, isFixturePreview = false, profile = activeProfile) { executed++ })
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
    }
}
