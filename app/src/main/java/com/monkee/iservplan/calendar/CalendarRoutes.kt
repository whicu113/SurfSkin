package com.monkee.iservplan.calendar

/**
 * Pure route policy for the SurfSkin Calendar 2.0 skin.
 *
 * Only the observed IServ calendar routes are skinned:
 * - /iserv/calendar and /iserv/calendar/ (calendar index)
 * - /iserv/calendar/create (full create form)
 * - /iserv/calendar/edit (edit form)
 *
 * Login, print jobs, timetable pages, shared files and every other IServ module must stay untouched.
 */
object CalendarRoutes {

    fun normalizePath(url: String): String {
        var path = url.substringBefore('?').substringBefore('#')
        val scheme = path.indexOf("://")
        if (scheme >= 0) {
            val slash = path.indexOf('/', scheme + 3)
            path = if (slash >= 0) path.substring(slash) else ""
        }
        path = path.lowercase().trimEnd('/')
        return path
    }

    fun isCalendarIndex(url: String): Boolean = normalizePath(url) == "/iserv/calendar"

    fun isCalendarCreate(url: String): Boolean = normalizePath(url) == "/iserv/calendar/create"

    fun isCalendarEdit(url: String): Boolean = normalizePath(url) == "/iserv/calendar/edit"

    /** True only for the three observed calendar page routes. */
    fun isCalendarRoute(url: String): Boolean {
        val path = normalizePath(url)
        return path == "/iserv/calendar" || path == "/iserv/calendar/create" || path == "/iserv/calendar/edit"
    }

    fun isCalendarFormRoute(url: String): Boolean = isCalendarCreate(url) || isCalendarEdit(url)
}
