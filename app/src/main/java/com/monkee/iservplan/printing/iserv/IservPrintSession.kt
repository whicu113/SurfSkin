package com.monkee.iservplan.printing.iserv

import android.webkit.WebView

/**
 * Snapshot binding a user's confirmation to the exact profile, copies count,
 * and page context epoch. A confirmation cannot be reused if any field changes.
 */
data class SubmitConfirmationToken(
    val runtimeValue: String,
    val copies: Int,
    val contextEpoch: Long
)

/**
 * Pure, testable single-shot gating coordinator around IServ's native submit action.
 * Guarantees:
 * - No submit without explicit confirmation.
 * - No submit on cancel.
 * - No submit in fixture preview mode.
 * - No submit for disabled profiles or blank runtime values.
 * - A confirmation is strictly single-use and bound to exact profile, copies, and context epoch.
 * - At most one submission while in flight.
 */
class PrintSubmitGate {
    var submitInFlight: Boolean = false
        private set

    var submitCount: Int = 0
        private set

    private var pendingConfirmation: SubmitConfirmationToken? = null
    private var currentContextEpoch: Long = 0L

    fun advanceContextEpoch(): Long {
        currentContextEpoch++
        pendingConfirmation = null
        return currentContextEpoch
    }

    fun getCurrentEpoch(): Long = currentContextEpoch

    fun prepareConfirmation(
        profile: IservPrintProfile?,
        copies: Int,
        isFixturePreview: Boolean
    ): SubmitConfirmationToken? {
        if (isFixturePreview || copies < 1) {
            pendingConfirmation = null
            return null
        }
        if (profile == null || profile.isDisabled || profile.runtimeValue.isBlank()) {
            pendingConfirmation = null
            return null
        }
        val token = SubmitConfirmationToken(
            runtimeValue = profile.runtimeValue,
            copies = copies,
            contextEpoch = currentContextEpoch
        )
        pendingConfirmation = token
        return token
    }

    fun cancelConfirmation() {
        pendingConfirmation = null
    }

    fun requestSubmit(
        confirmed: Boolean,
        isFixturePreview: Boolean,
        profile: IservPrintProfile?,
        copies: Int = 1,
        token: SubmitConfirmationToken? = null,
        onExecute: () -> Unit
    ): Boolean {
        if (!confirmed) {
            pendingConfirmation = null
            return false
        }
        if (isFixturePreview) {
            pendingConfirmation = null
            return false
        }
        if (profile == null || profile.isDisabled || profile.runtimeValue.isBlank() || copies < 1) {
            pendingConfirmation = null
            return false
        }
        if (submitInFlight) return false

        // A submission is only allowed with the exact confirmation token created by
        // prepareConfirmation for the current context. This blocks bypassing the dialog
        // with a direct requestSubmit(confirmed = true) call and rejects stale tokens.
        val pending = pendingConfirmation
        if (pending == null || token == null || pending != token) {
            pendingConfirmation = null
            return false
        }
        if (token.runtimeValue != profile.runtimeValue ||
            token.copies != copies ||
            token.contextEpoch != currentContextEpoch
        ) {
            pendingConfirmation = null
            return false
        }

        // Consume confirmation immediately so it can never be reused
        pendingConfirmation = null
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
