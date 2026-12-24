package com.monkee.iservplan.ui.screens

/**
 * Pure page classification and title rules for IServ pages shown in the app's WebView.
 * Kept free of Android/Compose imports so the rules are covered by JVM unit tests.
 */
internal object IservWebPagePolicy {

    private val TIMETABLE_PATHS = setOf(
        "/iserv/timetable",
        "/iserv/dsa-timetable/timetable",
        "/iserv/plan",
        "/iserv/vertretungsplan",
        "/iserv/stundenplan"
    )

    private fun pathOf(url: String): String {
        var path = url.substringBefore('?').substringBefore('#')
        val scheme = path.indexOf("://")
        if (scheme >= 0) {
            val slash = path.indexOf('/', scheme + 3)
            path = if (slash >= 0) path.substring(slash) else ""
        }
        return path.lowercase().trimEnd('/')
    }

    /**
     * Resolves the URL to load when creating or recreating the WebView.
     * Preserves the previously open same-origin IServ URL across rotation / font-scale changes
     * instead of jumping back to `/iserv/login` -> `/iserv/timetable`.
     */
    fun resolveInitialUrl(savedUrl: String?, baseUrl: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val fallback = "$cleanBase/iserv/login"
        val candidate = savedUrl?.trim().orEmpty()
        if (candidate.isEmpty() || candidate.equals("about:blank", ignoreCase = true)) return fallback
        if (!candidate.startsWith("http://", ignoreCase = true) &&
            !candidate.startsWith("https://", ignoreCase = true)
        ) {
            return fallback
        }
        val baseOrigin = originOf(cleanBase)
        val candOrigin = originOf(candidate)
        if (baseOrigin.isEmpty() || !baseOrigin.equals(candOrigin, ignoreCase = true)) return fallback
        val path = pathOf(candidate)
        if (path.contains("/login") || path.contains("/auth/auth")) return fallback
        return candidate
    }

    private fun originOf(url: String): String {
        val schemeEnd = url.indexOf("://")
        if (schemeEnd < 0) return ""
        val pathStart = url.indexOf('/', schemeEnd + 3)
        return if (pathStart >= 0) url.substring(0, pathStart) else url
    }

    fun isTimetableUrl(url: String): Boolean {
        val path = pathOf(url)
        return path in TIMETABLE_PATHS
    }

    fun isFilesUrl(url: String): Boolean {
        val path = pathOf(url)
        return path.contains("/iserv/file/") || path == "/iserv/file"
    }

    /**
     * Builds a short header title from the WebView document title.
     * IServ titles look like "Dateien - IServ - amgsnet.de"; the site suffix is removed.
     */
    fun webPageTitle(rawTitle: String, url: String): String {
        val cleaned = rawTitle
            .substringBefore(" - IServ")
            .substringBefore(" | IServ")
            .trim()
        if (cleaned.isNotBlank()) return cleaned
        return when {
            isFilesUrl(url) -> "Dateien"
            isTimetableUrl(url) -> "Mein Stundenplan"
            else -> "IServ"
        }
    }
}
