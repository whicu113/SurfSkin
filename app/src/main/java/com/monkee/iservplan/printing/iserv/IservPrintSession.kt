package com.monkee.iservplan.printing.iserv

import android.webkit.WebView

/**
 * Thin session bridge around the app's existing authenticated [WebView].
 *
 * Never creates a second WebView, never reads `CookieManager`, never constructs
 * HTTP POSTs, and never reads `#print__token`.
 */
class IservPrintSession(
    private val webViewProvider: () -> WebView?
) {
    fun readPageState(onResult: (IservPrintPageState) -> Unit) {
        val wv = webViewProvider() ?: run {
            onResult(IservPrintPageState(extractionError = "WebView ist nicht verfügbar."))
            return
        }
        wv.evaluateJavascript(IservPrintExtractor.buildReadOnlyExtractScript()) { raw ->
            onResult(IservPrintParser.parseExtractorJson(raw))
        }
    }

    fun showAllPrinters(onResult: (Boolean) -> Unit) {
        val wv = webViewProvider() ?: run {
            onResult(false)
            return
        }
        wv.evaluateJavascript(IservPrintExtractor.buildClickAllPrintersScript()) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    fun selectProfile(runtimeValue: String, onResult: (Boolean) -> Unit) {
        val wv = webViewProvider() ?: run {
            onResult(false)
            return
        }
        wv.evaluateJavascript(IservPrintExtractor.buildSelectProfileScript(runtimeValue)) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    fun setCopies(copies: Int, onResult: (Boolean) -> Unit) {
        val wv = webViewProvider() ?: run {
            onResult(false)
            return
        }
        wv.evaluateJavascript(IservPrintExtractor.buildSetCopiesScript(copies)) { raw ->
            onResult(raw?.trim() == "true")
        }
    }

    /**
     * Triggers IServ's own `#print_actions_print` button AFTER explicit user confirmation.
     */
    fun triggerNativePrintSubmit(onResult: (Boolean) -> Unit) {
        val wv = webViewProvider() ?: run {
            onResult(false)
            return
        }
        wv.evaluateJavascript(IservPrintExtractor.buildClickNativePrintSubmitScript()) { raw ->
            onResult(raw?.trim() == "true")
        }
    }
}
