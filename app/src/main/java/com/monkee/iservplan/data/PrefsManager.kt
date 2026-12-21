package com.monkee.iservplan.data

import android.content.Context
import android.content.SharedPreferences
import android.provider.Settings
import com.monkee.iservplan.cases.CaseSoundLogic
import com.monkee.iservplan.data.communication.CommunicationFaultMode
import com.monkee.iservplan.model.CourseSuggestion
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.UserProfile
import com.monkee.iservplan.model.WednesdayAbConfig
import com.monkee.iservplan.widget.WidgetUpdateManager
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Manages user preferences: saved courses, settings, and discovered courses from IServ.
 */
class PrefsManager(context: Context) {

    private val appContext: Context = context.applicationContext
    private val prefs: SharedPreferences =
        context.getSharedPreferences("iservplan_prefs", Context.MODE_PRIVATE)

    // ── Profiles & Courses (Single Source of Truth) ──────────────────────

    var profiles: List<UserProfile>
        get() {
            ensureProfilesMigrated()
            val raw = prefs.getString(KEY_PROFILES_JSON, "[]") ?: "[]"
            val parsed = parseProfilesJson(raw)
            if (parsed.none { it.isOwn }) {
                val own = UserProfile(
                    id = OWN_PROFILE_ID,
                    name = DEFAULT_OWN_PROFILE_NAME,
                    isOwn = true,
                    courses = emptyList()
                )
                val fixed = listOf(own) + parsed
                saveProfilesInternal(fixed)
                return fixed
            }
            return parsed
        }
        private set(value) {
            saveProfilesInternal(value)
        }

    fun getOwnProfile(): UserProfile {
        return profiles.firstOrNull { it.isOwn } ?: UserProfile(
            id = OWN_PROFILE_ID,
            name = DEFAULT_OWN_PROFILE_NAME,
            isOwn = true,
            courses = emptyList()
        )
    }

    fun getProfileById(id: String): UserProfile? = profiles.firstOrNull { it.id == id }

    fun addFriendProfile(name: String, initialCourses: List<String> = emptyList()): UserProfile? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val created = UserProfile(
            id = "friend_${UUID.randomUUID()}",
            name = trimmed,
            isOwn = false,
            courses = initialCourses.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        )
        profiles = profiles + created
        return created
    }

    fun renameProfile(profileId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val current = profiles
        if (current.none { it.id == profileId }) return false
        profiles = current.map { profile ->
            if (profile.id == profileId) profile.copy(name = trimmed) else profile
        }
        return true
    }

    fun deleteFriendProfile(profileId: String): Boolean {
        val current = profiles
        val target = current.firstOrNull { it.id == profileId } ?: return false
        if (target.isOwn) return false
        profiles = current.filterNot { it.id == profileId }
        return true
    }

    fun updateProfileCourses(profileId: String, newCourses: List<String>): Boolean {
        val cleaned = newCourses.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        val current = profiles
        if (current.none { it.id == profileId }) return false
        profiles = current.map { profile ->
            if (profile.id == profileId) profile.copy(courses = cleaned) else profile
        }
        return true
    }

    private fun ensureProfilesMigrated() {
        if (prefs.contains(KEY_PROFILES_JSON)) return
        val legacyRaw = prefs.getString(KEY_COURSES, "") ?: ""
        val legacyCourses = if (legacyRaw.isBlank()) {
            emptyList()
        } else {
            legacyRaw.split(";;").map { it.trim() }.filter { it.isNotBlank() }.distinct()
        }
        val own = UserProfile(
            id = OWN_PROFILE_ID,
            name = DEFAULT_OWN_PROFILE_NAME,
            isOwn = true,
            courses = legacyCourses
        )
        prefs.edit()
            .putString(KEY_PROFILES_JSON, profilesToJson(listOf(own)))
            .remove(KEY_COURSES)
            .apply()
    }

    private fun saveProfilesInternal(list: List<UserProfile>) {
        prefs.edit().putString(KEY_PROFILES_JSON, profilesToJson(list)).apply()
    }

    var courses: List<String>
        get() = getOwnProfile().courses
        set(value) {
            val own = getOwnProfile()
            updateProfileCourses(own.id, value)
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

    var profilesEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROFILES_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_PROFILES_ENABLED, value).apply()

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

    // ── Kommunikation: Demo-Modus, Unterrichtsmodus & Undo ───────────────

    var communicationDemoMode: Boolean
        get() = prefs.getBoolean(KEY_COMM_DEMO_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_COMM_DEMO_MODE, value).apply()

    var communicationFaultMode: CommunicationFaultMode
        get() = runCatching {
            CommunicationFaultMode.valueOf(prefs.getString(KEY_COMM_FAULT_MODE, CommunicationFaultMode.NONE.name) ?: CommunicationFaultMode.NONE.name)
        }.getOrDefault(CommunicationFaultMode.NONE)
        set(value) = prefs.edit().putString(KEY_COMM_FAULT_MODE, value.name).apply()

    var classroomModeEnabled: Boolean
        get() = prefs.getBoolean(KEY_CLASSROOM_MODE, false)
        set(value) = prefs.edit().putBoolean(KEY_CLASSROOM_MODE, value).apply()

    var classroomAllowList: List<String>
        get() {
            val raw = prefs.getString(KEY_CLASSROOM_ALLOW_LIST, "") ?: ""
            return if (raw.isBlank()) emptyList() else raw.split(";;").map { it.trim() }.filter { it.isNotBlank() }
        }
        set(value) {
            prefs.edit().putString(KEY_CLASSROOM_ALLOW_LIST, value.map { it.trim() }.filter { it.isNotBlank() }.distinct().joinToString(";;")).apply()
        }

    var undoWindowSeconds: Int
        get() = prefs.getInt(KEY_UNDO_WINDOW_SECONDS, DEFAULT_UNDO_WINDOW_SECONDS).coerceIn(5, 10)
        set(value) = prefs.edit().putInt(KEY_UNDO_WINDOW_SECONDS, value.coerceIn(5, 10)).apply()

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

    val cachedWeeklyLessonsSavedMillis: Long
        get() = prefs.getLong(KEY_CACHED_LESSONS_SAVED_MILLIS, 0L)

    fun saveWeeklyPlan(lessons: List<Lesson>, planDate: String) {
        prefs.edit()
            .putString(KEY_CACHED_LESSONS, PlanParser.lessonsToJson(lessons))
            .putLong(KEY_CACHED_LESSONS_SAVED_MILLIS, System.currentTimeMillis())
            .apply {
                if (planDate.isNotBlank()) {
                    putString(KEY_CACHED_PLAN_DATE, planDate)
                }
            }
            .apply()
        runCatching { WidgetUpdateManager.refreshAll(appContext) }
    }

    fun getCachedWeeklyLessons(): List<Lesson> {
        return PlanParser.parseWeeklyLessons(cachedWeeklyLessonsJson)
    }

    // ── Shared Unfiltered IServ Plan Cache (for Friend Profiles) ─────────

    var cachedAllLessonsJson: String
        get() = prefs.getString(KEY_CACHED_ALL_LESSONS, "[]") ?: "[]"
        set(value) = prefs.edit().putString(KEY_CACHED_ALL_LESSONS, value).apply()

    var cachedAllPlanDate: String
        get() = prefs.getString(KEY_CACHED_ALL_PLAN_DATE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_CACHED_ALL_PLAN_DATE, value).apply()

    var cachedAllPlanUpdatedMillis: Long
        get() = prefs.getLong(KEY_CACHED_ALL_UPDATED_MILLIS, 0L)
        set(value) = prefs.edit().putLong(KEY_CACHED_ALL_UPDATED_MILLIS, value.coerceAtLeast(0L)).apply()

    fun saveAllPlanLessons(lessons: List<Lesson>, planDate: String) {
        if (lessons.isEmpty()) return
        prefs.edit()
            .putString(KEY_CACHED_ALL_LESSONS, PlanParser.lessonsToJson(lessons))
            .putLong(KEY_CACHED_ALL_UPDATED_MILLIS, System.currentTimeMillis())
            .apply {
                if (planDate.isNotBlank()) {
                    putString(KEY_CACHED_ALL_PLAN_DATE, planDate)
                }
            }
            .apply()
    }

    fun getCachedAllLessons(): List<Lesson> {
        return PlanParser.parseWeeklyLessons(cachedAllLessonsJson)
    }

    // ── Subject Colors (Deterministic & Persistent) ────────────────────────

    var subjectColorMap: Map<String, Int>
        get() {
            val raw = prefs.getString(KEY_SUBJECT_COLORS_JSON, "{}") ?: "{}"
            return parseSubjectColorsJson(raw)
        }
        set(value) {
            prefs.edit().putString(KEY_SUBJECT_COLORS_JSON, subjectColorsToJson(value)).apply()
        }

    fun setSubjectColor(course: String, paletteIndex: Int) {
        val key = SubjectColorManager.normalizeCourseKey(course)
        if (key.isEmpty()) return
        val updated = LinkedHashMap(subjectColorMap)
        updated[key] = paletteIndex
        subjectColorMap = updated
    }

    fun ensureSubjectColors(lessons: List<Lesson> = emptyList()): Map<String, Int> {
        val current = subjectColorMap
        val ensured = SubjectColorManager.ensureColorAssignments(
            courses = courses,
            existingAssignments = current,
            lessons = lessons
        )
        if (ensured != current) {
            subjectColorMap = ensured
        }
        return ensured
    }

    // ── Friend Avatar Colors (Deterministic & Persistent) ─────────────────

    var friendColorMap: Map<String, Int>
        get() {
            val raw = prefs.getString(KEY_FRIEND_COLORS_JSON, "{}") ?: "{}"
            return parseSubjectColorsJson(raw)
        }
        set(value) {
            prefs.edit().putString(KEY_FRIEND_COLORS_JSON, subjectColorsToJson(value)).apply()
        }

    fun ensureFriendColors(): Map<String, Int> {
        val friends = profiles.filter { !it.isOwn }
        val current = friendColorMap
        val updated = LinkedHashMap<String, Int>(current)
        val paletteSize = 7
        val usedCounts = IntArray(paletteSize)
        for ((_, idx) in updated) {
            if (idx in 0 until paletteSize) usedCounts[idx]++
        }
        var changed = false
        for (friend in friends) {
            if (!updated.containsKey(friend.id)) {
                val chosen = (0 until paletteSize).minByOrNull { usedCounts[it] } ?: 0
                updated[friend.id] = chosen
                usedCounts[chosen]++
                changed = true
            }
        }
        if (changed) {
            friendColorMap = updated
        }
        return updated
    }

    companion object {
        private const val KEY_COURSES = "courses_list"
        private const val KEY_PROFILES_JSON = "user_profiles_json"
        private const val OWN_PROFILE_ID = "own_profile"
        const val DEFAULT_OWN_PROFILE_NAME = "Ich"
        private const val KEY_CACHED_ALL_LESSONS = "cached_all_plan_lessons"
        private const val KEY_CACHED_ALL_PLAN_DATE = "cached_all_plan_date"
        private const val KEY_CACHED_ALL_UPDATED_MILLIS = "cached_all_plan_updated_millis"
        private const val KEY_SUBJECT_COLORS_JSON = "subject_colors_json"
        private const val KEY_FRIEND_COLORS_JSON = "friend_colors_json"
        private const val KEY_DISCOVERED = "discovered_courses_list"
        private const val KEY_DISCOVERED_RICH = "discovered_suggestions_json"
        private const val KEY_SETUP_DONE = "setup_complete"
        private const val KEY_DARK_MODE = "dark_mode_skin"
        private const val KEY_HIDE_NAV = "hide_navigation"
        private const val KEY_AUTO_NAV = "auto_navigate_plan"
        private const val KEY_PROFILES_ENABLED = "profiles_enabled"
        private const val KEY_ISERV_URL = "iserv_base_url"
        private const val KEY_ALARM_ENABLED = "alarm_enabled"
        private const val KEY_ALARM_LEAD_MINUTES = "alarm_lead_minutes"
        private const val KEY_ALARM_EVENING_ENABLED = "alarm_evening_enabled"
        private const val KEY_ALARM_EVENING_HOUR = "alarm_evening_hour"
        private const val KEY_ALARM_EVENING_MINUTE = "alarm_evening_minute"
        private const val KEY_BREAK_NOTIFICATIONS = "break_notifications_enabled"
        private const val KEY_COMM_DEMO_MODE = "communication_demo_mode"
        private const val KEY_COMM_FAULT_MODE = "communication_fault_mode"
        private const val KEY_CLASSROOM_MODE = "classroom_mode_enabled"
        private const val KEY_CLASSROOM_ALLOW_LIST = "classroom_allow_list"
        private const val KEY_UNDO_WINDOW_SECONDS = "communication_undo_window_seconds"
        const val DEFAULT_UNDO_WINDOW_SECONDS = 7
        private const val KEY_LAST_BG_SYNC_MILLIS = "last_bg_sync_millis"
        private const val KEY_LAST_BG_SYNC_STATUS = "last_bg_sync_status"
        private const val KEY_CACHED_LESSONS = "cached_weekly_lessons"
        private const val KEY_CACHED_PLAN_DATE = "cached_plan_date"
        private const val KEY_CACHED_LESSONS_SAVED_MILLIS = "cached_weekly_lessons_saved_millis"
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

        private fun profilesToJson(list: List<UserProfile>): String {
            val arr = JSONArray()
            for (p in list) {
                val obj = JSONObject()
                obj.put("id", p.id)
                obj.put("name", p.name)
                obj.put("isOwn", p.isOwn)
                val cArr = JSONArray()
                for (c in p.courses) cArr.put(c)
                obj.put("courses", cArr)
                arr.put(obj)
            }
            return arr.toString()
        }

        private fun parseProfilesJson(raw: String): List<UserProfile> {
            return try {
                val arr = JSONArray(raw)
                val out = ArrayList<UserProfile>(arr.length())
                var seenOwn = false
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val isOwn = obj.optBoolean("isOwn", false)
                    if (id.isEmpty() || name.isEmpty()) continue
                    if (isOwn) {
                        if (seenOwn) continue
                        seenOwn = true
                    }
                    val cArr = obj.optJSONArray("courses") ?: JSONArray()
                    val cList = ArrayList<String>(cArr.length())
                    for (j in 0 until cArr.length()) {
                        val c = cArr.optString(j, "").trim()
                        if (c.isNotEmpty() && c !in cList) cList.add(c)
                    }
                    out.add(UserProfile(id = id, name = name, isOwn = isOwn, courses = cList))
                }
                out
            } catch (_: Exception) {
                emptyList()
            }
        }

        private fun subjectColorsToJson(map: Map<String, Int>): String {
            val obj = JSONObject()
            for ((k, v) in map) obj.put(k, v)
            return obj.toString()
        }

        private fun parseSubjectColorsJson(raw: String): Map<String, Int> {
            return try {
                val obj = JSONObject(raw)
                val out = LinkedHashMap<String, Int>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = obj.optInt(k, -1)
                    if (k.isNotBlank() && v >= 0) out[k] = v
                }
                out
            } catch (_: Exception) {
                emptyMap()
            }
        }
    }
}
