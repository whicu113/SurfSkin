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
