package com.monkee.iservplan.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.monkee.iservplan.cases.CaseSoundLogic
import com.monkee.iservplan.model.CourseSuggestion
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.WednesdayAbConfig

/**
 * Manages user preferences: saved courses, settings, and discovered courses from IServ.
 */
class PrefsManager(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        context.getSharedPreferences("iservplan_prefs", Context.MODE_PRIVATE)

    // ── Courses ──────────────────────────────────────────────────────────

    var courses: List<String>
        get() {
            val raw = prefs.getString(KEY_COURSES, "") ?: ""
            return if (raw.isBlank()) emptyList()
            else raw.split(";;").filter { it.isNotBlank() }
        }
        set(value) {
            prefs.edit().putString(KEY_COURSES, value.joinToString(";;")).apply()
        }

    fun addCourse(course: String) {
        val current = courses.toMutableList()
        val trimmed = course.trim()
        if (trimmed.isNotBlank() && trimmed !in current) {
            current.add(trimmed)
            courses = current
        }
    }

    fun removeCourse(course: String) {
        courses = courses.filter { it != course }
    }

    // ── Discovered courses from IServ plan ───────────────────────────────

    var discoveredCourses: List<String>
        get() {
            val raw = prefs.getString(KEY_DISCOVERED, "") ?: ""
            return if (raw.isBlank()) emptyList()
            else raw.split(";;").filter { it.isNotBlank() }
        }
        set(value) {
            prefs.edit().putString(KEY_DISCOVERED, value.distinct().joinToString(";;")).apply()
        }

    var discoveredSuggestionsJson: String
        get() = prefs.getString(KEY_DISCOVERED_RICH, "[]") ?: "[]"
        set(value) {
            prefs.edit().putString(KEY_DISCOVERED_RICH, value).apply()
        }

    fun getCourseSuggestions(): List<CourseSuggestion> {
        val rich = PlanParser.parseCourseSuggestions(discoveredSuggestionsJson)
        if (rich.isNotEmpty()) return rich
        // Fallback to plain discovered course strings
        return discoveredCourses.map { sub ->
            val letters = sub.filter { it.isLetter() }
            CourseSuggestion(
                id = sub,
                subject = sub,
                isLeistungsfach = letters.isNotEmpty() && letters.all { it.isUpperCase() }
            )
        }
    }

    // ── Setup state ──────────────────────────────────────────────────────

    var isSetupComplete: Boolean
        get() = prefs.getBoolean(KEY_SETUP_DONE, false)
        set(value) = prefs.edit().putBoolean(KEY_SETUP_DONE, value).apply()

    // ── UI preferences ───────────────────────────────────────────────────

    var darkModeSkin: Boolean
        get() = prefs.getBoolean(KEY_DARK_MODE, true)
        set(value) = prefs.edit().putBoolean(KEY_DARK_MODE, value).apply()

    var hideNavigation: Boolean
        get() = prefs.getBoolean(KEY_HIDE_NAV, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_NAV, value).apply()

    var autoNavigateToPlan: Boolean
        get() = prefs.getBoolean(KEY_AUTO_NAV, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_NAV, value).apply()

    // ── Developer Options: Reddit memes in Feed ──────────────────────────

    var redditMemesEnabled: Boolean
        get() = prefs.getBoolean(KEY_REDDIT_MEMES_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_REDDIT_MEMES_ENABLED, value).apply()

    var redditWordFilterEnabled: Boolean
        get() = prefs.getBoolean(KEY_REDDIT_WORD_FILTER_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_REDDIT_WORD_FILTER_ENABLED, value).apply()

    var originalIservMode: Boolean
        get() = prefs.getBoolean(KEY_ORIGINAL_ISERV_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_ORIGINAL_ISERV_MODE, value).apply()

    var caseReducedMotion: Boolean
        get() {
            if (prefs.contains(KEY_CASE_REDUCED_MOTION)) {
                return prefs.getBoolean(KEY_CASE_REDUCED_MOTION, false)
            }
            return try {
                Settings.Global.getFloat(
                    appContext.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f
                ) == 0f
            } catch (_: Exception) {
                false
            }
        }
        set(value) = prefs.edit().putBoolean(KEY_CASE_REDUCED_MOTION, value).apply()

    var caseSoundEnabled: Boolean
        get() = prefs.getBoolean(KEY_CASE_SOUND_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_CASE_SOUND_ENABLED, value).apply()

    var caseSoundVolume: Float
        get() = CaseSoundLogic.clampVolume(prefs.getFloat(KEY_CASE_SOUND_VOLUME, DEFAULT_CASE_SOUND_VOLUME))
        set(value) = prefs.edit().putFloat(KEY_CASE_SOUND_VOLUME, CaseSoundLogic.clampVolume(value)).apply()

    var lastLockerBackupEpochMs: Long
        get() = prefs.getLong(KEY_LAST_LOCKER_BACKUP_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_LOCKER_BACKUP_MS, value.coerceAtLeast(0L)).apply()

    var lastHistoryBackupEpochMs: Long
        get() = prefs.getLong(KEY_LAST_HISTORY_BACKUP_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_HISTORY_BACKUP_MS, value.coerceAtLeast(0L)).apply()

    var backupReminderDismissedUntilMs: Long
        get() = prefs.getLong(KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS, 0L)
        set(value) = prefs.edit().putLong(KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS, value.coerceAtLeast(0L)).apply()

    var memeSubreddits: List<String>
        get() {
            val raw = prefs.getString(KEY_MEME_SUBREDDITS, null) ?: return DEFAULT_MEME_SUBREDDITS
            return raw.split(";;").map { it.trim() }.filter { it.isNotBlank() }
        }
        set(value) {
            prefs.edit().putString(KEY_MEME_SUBREDDITS, value.joinToString(";;")).apply()
        }

    fun addMemeSubreddit(input: String): Boolean {
        val cleaned = normalizeSubreddit(input)
        if (cleaned.isEmpty()) return false
        val current = memeSubreddits
        if (current.any { it.equals(cleaned, ignoreCase = true) }) return false
        memeSubreddits = current + cleaned
        return true
    }

    fun removeMemeSubreddit(subreddit: String) {
        memeSubreddits = memeSubreddits.filterNot { it.equals(subreddit, ignoreCase = true) }
    }

    // ── IServ URL ────────────────────────────────────────────────────────

    var iservBaseUrl: String
        get() = prefs.getString(KEY_ISERV_URL, DEFAULT_ISERV_URL) ?: DEFAULT_ISERV_URL
        set(value) = prefs.edit().putString(KEY_ISERV_URL, value).apply()

    // ── A/B-Week & Holiday Calendar ──────────────────────────────────────

    var wednesdayAbConfig: WednesdayAbConfig
        get() = WednesdayAbConfig(
            enabled = prefs.getBoolean(KEY_WED_AB_ENABLED, false),
            weekACourse = prefs.getString(KEY_WED_AB_WEEK_A, "") ?: "",
            weekBCourse = prefs.getString(KEY_WED_AB_WEEK_B, "") ?: ""
        )
        set(value) {
            prefs.edit()
                .putBoolean(KEY_WED_AB_ENABLED, value.enabled)
                .putString(KEY_WED_AB_WEEK_A, value.weekACourse.trim())
                .putString(KEY_WED_AB_WEEK_B, value.weekBCourse.trim())
                .apply()
        }

    var holidays: List<HolidayPeriod>
        get() {
            val raw = prefs.getString(KEY_HOLIDAYS_JSON, null) ?: return AbWeekCalendar.DEFAULT_HOLIDAYS
            val parsed = AbWeekCalendar.parseHolidaysJson(raw)
            return if (parsed.isEmpty()) AbWeekCalendar.DEFAULT_HOLIDAYS else parsed
        }
        set(value) {
            prefs.edit().putString(KEY_HOLIDAYS_JSON, AbWeekCalendar.holidaysToJson(value)).apply()
        }

    fun resetHolidaysToDefault() {
        prefs.edit().remove(KEY_HOLIDAYS_JSON).apply()
    }

    // ── Smart School Alarm & Cached Plan ─────────────────────────────────

    var alarmEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_ENABLED, value).apply()

    var alarmLeadMinutes: Int
        get() = prefs.getInt(KEY_ALARM_LEAD_MINUTES, DEFAULT_ALARM_LEAD_MINUTES)
        set(value) = prefs.edit().putInt(KEY_ALARM_LEAD_MINUTES, value.coerceIn(0, 300)).apply()

    var alarmEveningNoticeEnabled: Boolean
        get() = prefs.getBoolean(KEY_ALARM_EVENING_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_ALARM_EVENING_ENABLED, value).apply()

    var alarmEveningHour: Int
        get() = prefs.getInt(KEY_ALARM_EVENING_HOUR, DEFAULT_EVENING_HOUR)
        set(value) = prefs.edit().putInt(KEY_ALARM_EVENING_HOUR, value.coerceIn(0, 23)).apply()

    var alarmEveningMinute: Int
        get() = prefs.getInt(KEY_ALARM_EVENING_MINUTE, DEFAULT_EVENING_MINUTE)
        set(value) = prefs.edit().putInt(KEY_ALARM_EVENING_MINUTE, value.coerceIn(0, 59)).apply()

    var breakNotificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_BREAK_NOTIFICATIONS, false)
        set(value) = prefs.edit().putBoolean(KEY_BREAK_NOTIFICATIONS, value).apply()

    var lastBackgroundSyncMillis: Long
        get() = prefs.getLong(KEY_LAST_BG_SYNC_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_BG_SYNC_MILLIS, value).apply()

    var lastBackgroundSyncStatus: String
        get() = prefs.getString(KEY_LAST_BG_SYNC_STATUS, "") ?: ""
        set(value) = prefs.edit().putString(KEY_LAST_BG_SYNC_STATUS, value).apply()

    var cachedWeeklyLessonsJson: String
        get() = prefs.getString(KEY_CACHED_LESSONS, "[]") ?: "[]"
        set(value) = prefs.edit().putString(KEY_CACHED_LESSONS, value).apply()

    var cachedPlanDate: String
        get() = prefs.getString(KEY_CACHED_PLAN_DATE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CACHED_PLAN_DATE, value).apply()

    fun saveWeeklyPlan(lessons: List<Lesson>, planDate: String) {
        prefs.edit()
            .putString(KEY_CACHED_LESSONS, PlanParser.lessonsToJson(lessons))
            .apply {
                if (planDate.isNotBlank()) {
                    putString(KEY_CACHED_PLAN_DATE, planDate)
                }
            }
            .apply()
    }

    fun getCachedWeeklyLessons(): List<Lesson> {
        return PlanParser.parseWeeklyLessons(cachedWeeklyLessonsJson)
    }

    companion object {
        private const val KEY_COURSES = "courses_list"
        private const val KEY_DISCOVERED = "discovered_courses_list"
        private const val KEY_DISCOVERED_RICH = "discovered_suggestions_json"
        private const val KEY_SETUP_DONE = "setup_complete"
        private const val KEY_DARK_MODE = "dark_mode_skin"
        private const val KEY_HIDE_NAV = "hide_navigation"
        private const val KEY_AUTO_NAV = "auto_navigate_plan"
        private const val KEY_ISERV_URL = "iserv_base_url"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_LEAD_MINUTES = "alarm_lead_minutes"
        private const val KEY_ALARM_EVENING_ENABLED = "alarm_evening_enabled"
        private const val KEY_ALARM_EVENING_HOUR = "alarm_evening_hour"
        private const val KEY_ALARM_EVENING_MINUTE = "alarm_evening_minute"
        private const val KEY_BREAK_NOTIFICATIONS = "break_notifications_enabled"
        private const val KEY_LAST_BG_SYNC_MILLIS = "last_bg_sync_millis"
        private const val KEY_LAST_BG_SYNC_STATUS = "last_bg_sync_status"
        private const val KEY_CACHED_LESSONS = "cached_weekly_lessons"
        private const val KEY_CACHED_PLAN_DATE = "cached_plan_date"
        private const val KEY_REDDIT_MEMES_ENABLED = "reddit_memes_enabled"
        private const val KEY_REDDIT_WORD_FILTER_ENABLED = "reddit_word_filter_enabled"
        private const val KEY_ORIGINAL_ISERV_MODE = "original_iserv_mode"
        private const val KEY_CASE_REDUCED_MOTION = "case_reduced_motion"
        private const val KEY_CASE_SOUND_ENABLED = "case_sound_enabled"
        private const val KEY_CASE_SOUND_VOLUME = "case_sound_volume"
        const val DEFAULT_CASE_SOUND_VOLUME = 0.8f
        private const val KEY_LAST_LOCKER_BACKUP_MS = "case_last_locker_backup_ms"
        private const val KEY_LAST_HISTORY_BACKUP_MS = "history_last_backup_ms"
        private const val KEY_BACKUP_REMINDER_DISMISSED_UNTIL_MS = "case_backup_reminder_dismissed_until_ms"
        private const val KEY_MEME_SUBREDDITS = "meme_subreddits"
        private const val KEY_WED_AB_ENABLED = "wednesday_ab_enabled"
        private const val KEY_WED_AB_WEEK_A = "wednesday_ab_week_a"
        private const val KEY_WED_AB_WEEK_B = "wednesday_ab_week_b"
        private const val KEY_HOLIDAYS_JSON = "school_holidays_json"

        const val DEFAULT_ISERV_URL = "https://amgsnet.de"
        const val DEFAULT_ALARM_LEAD_MINUTES = 90
        const val DEFAULT_EVENING_HOUR = 22
        const val DEFAULT_EVENING_MINUTE = 0
        val DEFAULT_MEME_SUBREDDITS = listOf("wholesomememes", "memes")

        fun normalizeSubreddit(raw: String): String {
            val trimmed = raw.trim()
                .removePrefix("https://www.reddit.com/r/")
                .removePrefix("https://reddit.com/r/")
                .removePrefix("https://old.reddit.com/r/")
                .removePrefix("/r/")
                .removePrefix("r/")
                .removePrefix("R/")
                .substringBefore('/')
                .substringBefore('?')
                .trim()
            return if (trimmed.matches(Regex("[A-Za-z0-9_]{2,21}"))) trimmed else ""
        }
    }
}
