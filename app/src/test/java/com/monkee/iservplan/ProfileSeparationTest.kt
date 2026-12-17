package com.monkee.iservplan

import android.content.Context
import android.content.ContextWrapper
import android.content.SharedPreferences
import com.monkee.iservplan.data.HistoryEntry
import com.monkee.iservplan.data.LessonHistoryLogic
import com.monkee.iservplan.data.PlanParser
import com.monkee.iservplan.data.PrefsManager
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class ProfileSeparationTest {

    private class InMemorySharedPreferences(
        initialData: Map<String, Any?> = emptyMap()
    ) : SharedPreferences {
        val data = LinkedHashMap<String, Any?>(initialData)

        override fun getAll(): MutableMap<String, *> = LinkedHashMap(data)
        override fun getString(key: String?, defValue: String?): String? =
            (data[key] as? String) ?: defValue

        @Suppress("UNCHECKED_CAST")
        override fun getStringSet(key: String?, defValues: MutableSet<String>?): MutableSet<String>? =
            (data[key] as? MutableSet<String>) ?: defValues

        override fun getInt(key: String?, defValue: Int): Int = (data[key] as? Int) ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = (data[key] as? Long) ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = (data[key] as? Float) ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean =
            (data[key] as? Boolean) ?: defValue

        override fun contains(key: String?): Boolean = data.containsKey(key)

        override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
            private val pending = LinkedHashMap<String, Any?>()
            private val removals = HashSet<String>()
            private var clearAll = false

            override fun putString(key: String, value: String?): SharedPreferences.Editor = apply {
                if (value == null) removals.add(key) else pending[key] = value
            }

            override fun putStringSet(key: String, values: MutableSet<String>?): SharedPreferences.Editor = apply {
                if (values == null) removals.add(key) else pending[key] = values
            }

            override fun putInt(key: String, value: Int): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putLong(key: String, value: Long): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putFloat(key: String, value: Float): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun putBoolean(key: String, value: Boolean): SharedPreferences.Editor = apply {
                pending[key] = value
            }

            override fun remove(key: String): SharedPreferences.Editor = apply {
                removals.add(key)
                pending.remove(key)
            }

            override fun clear(): SharedPreferences.Editor = apply {
                clearAll = true
                pending.clear()
                removals.clear()
            }

            override fun commit(): Boolean {
                apply()
                return true
            }

            override fun apply() {
                if (clearAll) data.clear()
                for (r in removals) data.remove(r)
                data.putAll(pending)
            }
        }

        override fun registerOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {}

        override fun unregisterOnSharedPreferenceChangeListener(
            listener: SharedPreferences.OnSharedPreferenceChangeListener?
        ) {}
    }

    private fun fakeContext(prefs: SharedPreferences): Context {
        return object : ContextWrapper(null) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String?, mode: Int): SharedPreferences = prefs
        }
    }

    @Test
    fun `legacy courses migrate automatically to own profile Ich and remove legacy key`() {
        val rawPrefs = InMemorySharedPreferences(
            mapOf("courses_list" to "E1;;M3;;ph")
        )
        val prefs = PrefsManager(fakeContext(rawPrefs))

        val profiles = prefs.profiles
        assertEquals(1, profiles.size)
        val own = profiles.first()
        assertTrue(own.isOwn)
        assertEquals("Ich", own.name)
        assertEquals(listOf("E1", "M3", "ph"), own.courses)
        assertEquals(listOf("E1", "M3", "ph"), prefs.courses)
        assertFalse(rawPrefs.contains("courses_list"))
        assertFalse(prefs.profilesEnabled)
    }

    @Test
    fun `own profile courses act as single source of truth and cannot be deleted`() {
        val rawPrefs = InMemorySharedPreferences()
        val prefs = PrefsManager(fakeContext(rawPrefs))

        prefs.courses = listOf("E1", "M3")
        assertEquals(listOf("E1", "M3"), prefs.getOwnProfile().courses)

        val ownId = prefs.getOwnProfile().id
        assertFalse(prefs.deleteFriendProfile(ownId))
        assertTrue(prefs.renameProfile(ownId, "Mein Plan"))
        assertEquals("Mein Plan", prefs.getOwnProfile().name)

        val friend = prefs.addFriendProfile("Max", listOf("e1", "M1"))
        assertNotNull(friend)
        assertFalse(friend!!.isOwn)
        assertEquals(2, prefs.profiles.size)

        assertTrue(prefs.renameProfile(friend.id, "Maxi"))
        assertEquals("Maxi", prefs.getProfileById(friend.id)?.name)

        assertTrue(prefs.deleteFriendProfile(friend.id))
        assertNull(prefs.getProfileById(friend.id))
        assertEquals(1, prefs.profiles.size)
    }

    @Test
    fun `friend profile operations and shared plan cache do not alter own plan, alarm, or history`() {
        val rawPrefs = InMemorySharedPreferences(
            mapOf("courses_list" to "M3")
        )
        val prefs = PrefsManager(fakeContext(rawPrefs))

        val ownLessons = listOf(
            Lesson(
                day = "Montag",
                period = "03 09:45 10:30",
                course = "M3",
                subject = "M3",
                teacher = "Ef",
                room = "3.01",
                status = LessonStatus.NORMAL,
                info = "12 M3 Ef 3.01",
                date = "21.12.2026"
            )
        )
        prefs.saveWeeklyPlan(ownLessons, "21.12.2026")

        val allLessons = ownLessons + listOf(
            Lesson(
                day = "Montag",
                period = "01 07:55 08:40",
                course = "e1",
                subject = "e1",
                teacher = "Cd",
                room = "1.05",
                status = LessonStatus.NORMAL,
                info = "12 e1 Cd 1.05",
                date = "21.12.2026"
            )
        )
        prefs.saveAllPlanLessons(allLessons, "21.12.2026")

        val friend = prefs.addFriendProfile("Lena", listOf("e1"))!!
        val friendFiltered = PlanParser.filterLessonsForCourses(prefs.getCachedAllLessons(), friend.courses)
        assertEquals(1, friendFiltered.size)
        assertEquals("e1", friendFiltered.first().course)

        // Own cached plan remains untouched
        val cachedOwn = prefs.getCachedWeeklyLessons()
        assertEquals(1, cachedOwn.size)
        assertEquals("M3", cachedOwn.first().course)

        // Alarm calculation still uses own plan (09:45 - 90m = 08:15)
        val alarmPlan = PlanParser.calculateNextWakeAlarm(
            lessons = cachedOwn,
            leadMinutes = 90,
            now = LocalDateTime.of(2026, 12, 20, 20, 0),
            zoneId = ZoneId.of("Europe/Berlin")
        )
        assertEquals("08:15", alarmPlan?.wakeTimeText)
        assertEquals("M3", alarmPlan?.firstCourse)

        // History merge only records own lessons
        val mergedHistory = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = emptyList<HistoryEntry>(),
            newLessons = cachedOwn,
            today = LocalDate.of(2026, 12, 21)
        )
        assertEquals(1, mergedHistory.size)
        assertEquals("M3", mergedHistory.first().course)
    }
}
