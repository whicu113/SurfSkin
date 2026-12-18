package com.monkee.iservplan.printing.iserv

import android.webkit.WebView

/**
 * Pure, testable single-shot gating coordinator around IServ's native submit action.
 * Guarantees:
 * - No submit without explicit confirmation.
 * - No submit on cancel.
 * - No submit in fixture preview mode.
 * - No submit for disabled profiles or blank runtime values.
 * - At most one submission while in flight / once confirmed.
 */
class PrintSubmitGate {
    var submitInFlight: Boolean = false
        private set

    var submitCount: Int = 0
        private set

    fun requestSubmit(
        confirmed: Boolean,
        isFixturePreview: Boolean,
        profile: IservPrintProfile?,
        onExecute: () -> Unit
    ): Boolean {
        if (!confirmed) return false
        if (isFixturePreview) return false
        if (profile == null || profile.isDisabled || profile.runtimeValue.isBlank()) return false
        if (submitInFlight) return false
        submitInFlight = true
        submitCount++
        onExecute()
        return true
    }

    fun resetAfterCompletion() {
        submitInFlight = false
    }
}

/**
 * Minimal bridge interface used by [IservPrintSession] so submit gating and
 * sequencing can be tested cleanly with fakes.
 */
interface IservPrintWebBridge {
    fun evaluateScript(script: String, callback: (String?) -> Unit)
}

/**
 * Thin session bridge around the app's existing authenticated [WebView].
 *
 * Never creates a second WebView, never reads `CookieManager`, never constructs
 * HTTP POSTs, and never reads `#print__token`.
 */
class IservPrintSession(
    private val bridge: IservPrintWebBridge
) {
    constructor(webViewProvider: () -> WebView?) : this(
        bridge = object : IservPrintWebBridge {
            override fun evaluateScript(script: String, callback: (String?) -> Unit) {
                val wv = webViewProvider()
                if (wv == null) {
                    callback(null)
                    return
                }
                wv.evaluateJavascript(script, callback)
            }
        }
    )

    fun readPageState(onResult: (IservPrintPageState) -> Unit) {
        bridge.evaluateScript(IservPrintExtractor.buildReadOnlyExtractScript()) { raw ->
            if (raw == null) {
                onResult(IservPrintPageState(extractionError = "WebView ist nicht verfügbar."))
            } else {
                onResult(IservPrintParser.parseExtractorJson(raw))
            }
        }
    }

    fun showAllPrinters(onResult: (Boolean) -> Unit) {
        bridge.evaluateScript(IservPrintExtractor.buildClickAllPrintersScript()) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    fun selectProfile(runtimeValue: String, onResult: (Boolean) -> Unit) {
        bridge.evaluateScript(IservPrintExtractor.buildSelectProfileScript(runtimeValue)) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    fun setCopies(copies: Int, onResult: (Boolean) -> Unit) {
        bridge.evaluateScript(IservPrintExtractor.buildSetCopiesScript(copies)) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    /**
     * Triggers IServ's own `#print_actions_print` button AFTER explicit user confirmation.
     */
    fun triggerNativePrintSubmit(onResult: (Boolean) -> Unit) {
        bridge.evaluateScript(IservPrintExtractor.buildClickNativePrintSubmitScript()) { raw ->
            onResult(raw?.trim() == "true")
        }
    }
}
