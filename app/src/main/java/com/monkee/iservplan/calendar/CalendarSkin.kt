package com.monkee.iservplan.calendar

/**
 * Entry point for Calendar 2.0 inside the IServ WebView.
 *
 * Only routes of the calendar module are touched. The script is self-contained (no external
 * dependencies, no inline style tags, adoptedStyleSheets only) and exposes a single idempotent
 * controller `window.__surfskinCalendar` with `sync()`, `handleBack()` and `destroy()`.
 */
object CalendarSkin {

    const val VERSION: String = "calendar-2.0"

    /** Returns the path part of an absolute or relative URL without query and fragment. */
    fun normalizePath(url: String?): String {
        var value = (url ?: "").trim()
        if (value.isEmpty()) return ""
        val hashIndex = value.indexOf('#')
        if (hashIndex >= 0) value = value.substring(0, hashIndex)
        val queryIndex = value.indexOf('?')
        if (queryIndex >= 0) value = value.substring(0, queryIndex)
        val schemeIndex = value.indexOf("://")
        if (schemeIndex >= 0) {
            val pathStart = value.indexOf('/', schemeIndex + 3)
            value = if (pathStart >= 0) value.substring(pathStart) else "/"
        }
        value = value.lowercase()
        while (value.length > 1 && value.endsWith("/")) value = value.dropLast(1)
        return value
    }

    fun isCalendarIndexRoute(url: String?): Boolean = normalizePath(url) == "/iserv/calendar"

    fun isCalendarFormRoute(url: String?): Boolean {
        val path = normalizePath(url)
        return path == "/iserv/calendar/create" || path == "/iserv/calendar/edit"
    }

    fun isCalendarRoute(url: String?): Boolean = isCalendarIndexRoute(url) || isCalendarFormRoute(url)

    /** Builds the full calendar injection script (route-guarded by the caller and by itself). */
    fun buildScript(): String {
        val cssLiteral = jsStringLiteral(CalendarSkinStyle.CSS)
        return buildString {
            append("(function () {\n")
            append("'use strict';\n")
            append("var CAL_VERSION = ")
            append(jsStringLiteral(VERSION))
            append(";\n")
            append("var CAL_ROUTE_PATH = '/iserv/calendar';\n")
            append("if (!(location.pathname === CAL_ROUTE_PATH || location.pathname === CAL_ROUTE_PATH + '/' || location.pathname === CAL_ROUTE_PATH + '/create' || location.pathname === CAL_ROUTE_PATH + '/create/' || location.pathname === CAL_ROUTE_PATH + '/edit' || location.pathname === CAL_ROUTE_PATH + '/edit/')) {\n")
            append("    if (window.__surfskinCalendar && typeof window.__surfskinCalendar.destroy === 'function') {\n")
            append("        try { window.__surfskinCalendar.destroy(); } catch (e) {}\n")
            append("    }\n")
            append("    return;\n")
            append("}\n")
            append(CalendarJsCore.JS)
            append("\nvar CAL_CSS = ")
            append(cssLiteral)
            append(";\n")
            append(CalendarJsClient.JS)
            append("\n")
            append(CalendarJsFormPage.JS)
            append("\nvar existingCalendar = window.__surfskinCalendar;\n")
            append("if (existingCalendar && typeof existingCalendar.isDestroyed === 'function' && !existingCalendar.isDestroyed() && existingCalendar.version === CAL_VERSION) {\n")
            append("    try { existingCalendar.sync(); } catch (e) {}\n")
            append("} else {\n")
            append("    if (existingCalendar && typeof existingCalendar.destroy === 'function') {\n")
            append("        try { existingCalendar.destroy(); } catch (e) {}\n")
            append("    }\n")
            append("    window.__surfskinCalendar = createCalendarController();\n")
            append("    try { window.__surfskinCalendar.sync(); } catch (e) {}\n")
            append("}\n")
            append("})();\n")
        }
    }

    /**
     * Removes every trace of the calendar overlay from the current document. Must run when the
     * WebView is on a non-calendar route so other IServ pages stay untouched.
     */
    fun buildCleanupScript(): String = """
(function () {
    try {
        var c = window.__surfskinCalendar;
        if (c && typeof c.destroy === 'function') {
            try { c.destroy(); } catch (e) {}
        }
    } catch (e) {}
    try {
        var root = document.getElementById('surfskin-calendar');
        if (root && root.parentNode) root.parentNode.removeChild(root);
        var ids = ['surfskin-cal-form-header', 'surfskin-cal-form-error', 'surfskin-cal-form-bar'];
        for (var i = 0; i < ids.length; i++) {
            var el = document.getElementById(ids[i]);
            if (el && el.parentNode) el.parentNode.removeChild(el);
        }
        if (document.documentElement && document.documentElement.classList) {
            document.documentElement.classList.remove('surfskin-cal-active');
            document.documentElement.classList.remove('surfskin-cal-form-page');
        }
    } catch (e) {}
})();
""".trimIndent()

    /** Serializes a string as a safe JavaScript double-quoted literal. */
    fun jsStringLiteral(value: String): String {
        val out = StringBuilder(value.length + 16)
        out.append('"')
        for (ch in value) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\u2028' -> out.append("\\u2028")
                '\u2029' -> out.append("\\u2029")
                else -> {
                    if (ch.code < 0x20) out.append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                    else out.append(ch)
                }
            }
        }
        out.append('"')
        return out.toString()
    }
}
