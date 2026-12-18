package com.monkee.iservplan.printing.iserv

/**
 * Generates strictly scoped JavaScript snippets for interacting with the existing
 * authenticated IServ `/iserv/job/...` page inside the app's WebView.
 *
 * Security & privacy invariants:
 * - Never reads `document.cookie` or `CookieManager`.
 * - Never reads or returns `#print__token` or any CSRF/session token.
 * - Never reads or returns `#jobname` (document filename) or usernames.
 * - Never constructs HTTP POSTs or replaces IServ's own form submission.
 */
object IservPrintExtractor {

    /**
     * Read-only extraction script returning a JSON string representing [IservPrintPageState].
     */
    fun buildReadOnlyExtractScript(): String = """
        (function() {
            try {
                var href = (window.location && window.location.href) ? window.location.href : '';
                var isJobPath = href.indexOf('/iserv/job/') !== -1;
                var table = document.querySelector('table.printerchoice');
                var printForm = document.querySelector('form[name="print"], .print-job form');
                var isDetected = isJobPath || !!table || !!document.querySelector('.print-job');

                var allBtn = document.getElementById('print_actions_allprinters');
                var allBtnVisible = false;
                if (allBtn) {
                    try {
                        allBtnVisible = window.getComputedStyle(allBtn).display !== 'none';
                    } catch (e) {}
                }

                var submitBtn = document.getElementById('print_actions_print');
                var downloadBtn = document.getElementById('download-btn');

                var jobDataEl = document.getElementById('job-data');
                var pageCount = null;
                var dataUnknownFlag = null;
                if (jobDataEl) {
                    var rawPages = jobDataEl.getAttribute('data-pages');
                    if (rawPages !== null && rawPages !== '') {
                        var parsedPages = parseInt(rawPages, 10);
                        if (!isNaN(parsedPages) && parsedPages > 0) pageCount = parsedPages;
                    }
                    var rawUnknown = jobDataEl.getAttribute('data-unknown');
                    if (rawUnknown !== null && rawUnknown !== '') {
                        dataUnknownFlag = String(rawUnknown);
                    }
                }

                var copiesEl = document.getElementById('print_copies');
                var copiesMin = 1, copiesMax = 100, copiesValue = 1;
                if (copiesEl) {
                    var mn = parseInt(copiesEl.getAttribute('min'), 10);
                    var mx = parseInt(copiesEl.getAttribute('max'), 10);
                    var cv = parseInt(copiesEl.value, 10);
                    if (!isNaN(mn) && mn > 0) copiesMin = mn;
                    if (!isNaN(mx) && mx >= copiesMin) copiesMax = mx;
                    if (!isNaN(cv) && cv >= copiesMin) copiesValue = Math.min(cv, copiesMax);
                }

                var copiesHelpEl = document.getElementById('form_help_print_copies');
                var copiesHelpText = copiesHelpEl ? (copiesHelpEl.textContent || '').replace(/\s+/g, ' ').trim() : '';

                var warningEl = document.querySelector('.print-job tr.warning, tr.warning');
                var externalIpWarning = null;
                if (warningEl) {
                    var wt = (warningEl.textContent || '').replace(/\s+/g, ' ').trim();
                    if (wt.length > 0) externalIpWarning = wt;
                }

                var hasCostEls = document.querySelectorAll('td.costs, th.costs, .credit, [data-costs], [data-credit]').length > 0;

                var rooms = [];
                var profiles = [];
                var currentRoom = '';
                var order = 0;

                if (table) {
                    var rows = table.querySelectorAll('tr');
                    for (var i = 0; i < rows.length; i++) {
                        var tr = rows[i];
                        if (tr.classList.contains('printerchoice-room')) {
                            var rText = (tr.textContent || '').replace(/\s+/g, ' ').trim();
                            if (rText) {
                                currentRoom = rText;
                                if (rooms.indexOf(rText) === -1) rooms.push(rText);
                            }
                        } else if (tr.classList.contains('printerchoice-printer')) {
                            order++;
                            var radio = tr.querySelector('input[type="radio"][name="print[printerchoice]"]') || tr.querySelector('input[type="radio"]');
                            var labelEl = tr.querySelector('label');
                            var labelText = (labelEl ? labelEl.textContent : tr.textContent || '').replace(/\s+/g, ' ').trim();
                            var computedDisplay = '';
                            try { computedDisplay = window.getComputedStyle(tr).display; } catch (e) {}
                            var isHidden = (computedDisplay === 'none') || (tr.style && tr.style.display === 'none');
                            profiles.push({
                                runtimeValue: radio ? String(radio.value || '') : '',
                                order: order,
                                room: currentRoom,
                                label: labelText,
                                isDisabled: radio ? !!radio.disabled : false,
                                isSelected: radio ? !!radio.checked : false,
                                isHiddenByIserv: isHidden,
                                hasIspHide: tr.classList.contains('isp-hide')
                            });
                        }
                    }
                }

                return JSON.stringify({
                    isPrintPageDetected: isDetected,
                    hasPrinterChoiceTable: !!table,
                    hasPrintForm: !!printForm,
                    hasAllPrintersButton: !!allBtn,
                    isAllPrintersButtonVisible: allBtnVisible,
                    hasPrintSubmitButton: !!submitBtn,
                    hasDownloadButton: !!downloadBtn,
                    pageCount: pageCount,
                    dataUnknownFlag: dataUnknownFlag,
                    copiesMin: copiesMin,
                    copiesMax: copiesMax,
                    copiesValue: copiesValue,
                    copiesHelpText: copiesHelpText,
                    externalIpWarning: externalIpWarning,
                    costAndCreditPresent: hasCostEls,
                    rooms: rooms,
                    profiles: profiles,
                    extractionError: null
                });
            } catch (err) {
                return JSON.stringify({
                    isPrintPageDetected: false,
                    hasPrinterChoiceTable: false,
                    rooms: [],
                    profiles: [],
                    extractionError: String(err && err.message ? err.message : err)
                });
            }
        })();
    """.trimIndent()

    private const val PRINT_CONTEXT_GUARD_JS =
        "if (window.top !== window.self) return false; " +
            "var __href = (window.location && window.location.href) ? window.location.href : ''; " +
            "if (__href.indexOf('/iserv/job/') === -1) return false; " +
            "if (!document.querySelector('table.printerchoice') || !document.querySelector('form[name=\"print\"], .print-job form')) return false;"

    /**
     * Triggers IServ's own `#print_actions_allprinters` button click (which calls `o()`).
     * Never writes a replacement `o()` function and never removes `disabled` states.
     */
    fun buildClickAllPrintersScript(): String = """
        (function() {
            $PRINT_CONTEXT_GUARD_JS
            var btn = document.getElementById('print_actions_allprinters');
            if (!btn || btn.disabled) return false;
            btn.click();
            return true;
        })();
    """.trimIndent()

    /**
     * Synchronizes a single user-selected radio option inside IServ's existing form.
     * Enforces single selection via native radio semantics. Does NOT submit the form.
     */
    fun buildSelectProfileScript(runtimeValue: String): String {
        val escaped = escapeJsString(runtimeValue)
        return """
            (function() {
                $PRINT_CONTEXT_GUARD_JS
                var targetValue = "$escaped";
                var radios = document.querySelectorAll('input[type="radio"][name="print[printerchoice]"]');
                var matched = false;
                for (var i = 0; i < radios.length; i++) {
                    var r = radios[i];
                    if (r.value === targetValue) {
                        if (r.disabled) return false;
                        r.checked = true;
                        try {
                            r.dispatchEvent(new Event('change', { bubbles: true }));
                        } catch (e) {}
                        matched = true;
                    } else {
                        r.checked = false;
                    }
                }
                return matched;
            })();
        """.trimIndent()
    }

    /**
     * Synchronizes `#print_copies` clamped strictly to the DOM's `min`..`max` range.
     */
    fun buildSetCopiesScript(copies: Int): String = """
        (function() {
            $PRINT_CONTEXT_GUARD_JS
            var el = document.getElementById('print_copies');
            if (!el || el.disabled) return false;
            var mn = parseInt(el.getAttribute('min'), 10);
            var mx = parseInt(el.getAttribute('max'), 10);
            if (isNaN(mn) || mn < 1) mn = 1;
            if (isNaN(mx) || mx < mn) mx = 100;
            var clamped = Math.max(mn, Math.min(mx, $copies));
            el.value = String(clamped);
            try {
                el.dispatchEvent(new Event('input', { bubbles: true }));
                el.dispatchEvent(new Event('change', { bubbles: true }));
            } catch (e) {}
            return true;
        })();
    """.trimIndent()

    /**
     * Clicks IServ's existing native submit button (`#print_actions_print`).
     * Must ONLY be called after explicit user confirmation in the confirmation dialog.
     * Never constructs an HTTP request or reads `#print__token`.
     */
    fun buildClickNativePrintSubmitScript(): String = """
        (function() {
            $PRINT_CONTEXT_GUARD_JS
            var btn = document.getElementById('print_actions_print');
            if (!btn || btn.disabled) return false;
            btn.click();
            return true;
        })();
    """.trimIndent()

    internal fun escapeJsString(value: String): String = buildString(value.length + 8) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
