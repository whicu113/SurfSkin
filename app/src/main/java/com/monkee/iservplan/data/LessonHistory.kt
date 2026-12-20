package com.monkee.iservplan.data

import android.content.Context
import com.monkee.iservplan.model.Lesson
import com.monkee.iservplan.model.LessonStatus
import com.monkee.iservplan.model.WednesdayAbConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

data class HistoryEntry(
    val date: LocalDate,
    val period: Int,
    val course: String,
    val room: String,
    val status: LessonStatus
)

/**
 * Pure Kotlin logic for merging extracted timetable lessons into the persistent lesson history.
 *
 * Rules:
 * - Only lessons with an explicit, valid calendar date (TT.MM.JJJJ or yyyy-MM-dd) are recorded.
 * - Weekends (Saturday/Sunday) and school holidays are never recorded.
 * - Past dates (< [today]) are NEVER modified or overwritten.
 * - Today and future dates (>= [today]) are replaced cleanly with the latest extracted state.
 * - Wednesday A/B filtering is applied identically to the Plan view.
 * - Double periods expand into 2 entries; period 7 (Mittagspause) is excluded.
 * - At most 1 entry per (date, period); a period counts as CANCELLED only if all entries in it are CANCELLED.
 */
object LessonHistoryLogic {

    private val GERMAN_DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    fun parseColumnDate(raw: String): LocalDate? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        return try {
            if (Regex("""\d{2}\.\d{2}\.\d{4}""").matches(trimmed)) {
                LocalDate.parse(trimmed, GERMAN_DATE_FMT)
            } else if (Regex("""\d{4}-\d{2}-\d{2}""").matches(trimmed)) {
                LocalDate.parse(trimmed)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun cleanRoom(raw: String): String {
        return raw.replace("(???)", "").replace("???", "").trim()
    }

    fun mergeLessonsIntoHistory(
        existing: List<HistoryEntry>,
        newLessons: List<Lesson>,
        today: LocalDate = LocalDate.now(),
        wednesdayAbConfig: WednesdayAbConfig = WednesdayAbConfig(),
        holidays: List<HolidayPeriod> = AbWeekCalendar.DEFAULT_HOLIDAYS
    ): List<HistoryEntry> {
        val lessonsByDate = LinkedHashMap<LocalDate, MutableList<Lesson>>()
        for (lesson in newLessons) {
            val date = parseColumnDate(lesson.date) ?: continue
            if (date.isBefore(today)) continue
            if (date.dayOfWeek == DayOfWeek.SATURDAY || date.dayOfWeek == DayOfWeek.SUNDAY) continue
            if (AbWeekCalendar.isHoliday(date, holidays)) continue
            lessonsByDate.getOrPut(date) { mutableListOf() }.add(lesson)
        }

        if (lessonsByDate.isEmpty()) {
            return existing.sortedWith(compareBy({ it.date }, { it.period }))
        }

        val updatedDates = lessonsByDate.keys
        val newEntries = ArrayList<HistoryEntry>()

        for ((date, rawDayLessons) in lessonsByDate) {
            val filteredDayLessons = PlanParser.applyWednesdayAbFilter(
                lessons = rawDayLessons,
                date = date,
                config = wednesdayAbConfig,
                holidays = holidays
            )

            val byPeriod = LinkedHashMap<Int, MutableList<Lesson>>()
            for (lesson in filteredDayLessons) {
                val periods = PlanParser.extractPeriodNumbers(lesson.period)
                for (p in periods) {
                    byPeriod.getOrPut(p) { mutableListOf() }.add(lesson)
                }
            }

            for ((period, slotLessons) in byPeriod) {
                val allCancelled = slotLessons.all { it.status == LessonStatus.CANCELLED }
                val chosen = if (allCancelled) {
                    slotLessons.first()
                } else {
                    slotLessons.first { it.status != LessonStatus.CANCELLED }
                }
                val finalStatus = if (allCancelled) LessonStatus.CANCELLED else chosen.status
                newEntries.add(
                    HistoryEntry(
                        date = date,
                        period = period,
                        course = chosen.course.trim(),
                        room = cleanRoom(chosen.room),
                        status = finalStatus
                    )
                )
            }
        }

        val preserved = existing.filter { it.date !in updatedDates }
        return (preserved + newEntries)
            .distinctBy { it.date to it.period }
            .sortedWith(compareBy({ it.date }, { it.period }))
    }

    fun entriesToJson(entries: List<HistoryEntry>): String {
        val root = JSONObject()
        root.put("version", 1)
        val arr = JSONArray()
        entries.sortedWith(compareBy({ it.date }, { it.period })).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("date", entry.date.toString())
                    put("period", entry.period)
                    put("course", entry.course)
                    put("room", entry.room)
                    put("status", entry.status.name)
                }
            )
        }
        root.put("entries", arr)
        return root.toString()
    }

    fun parseEntriesJson(json: String): List<HistoryEntry> {
        if (json.isBlank()) return emptyList()
        return try {
            val root = JSONObject(json)
            val arr = root.optJSONArray("entries") ?: return emptyList()
            val result = ArrayList<HistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val date = try {
                    LocalDate.parse(obj.optString("date", ""))
                } catch (_: Exception) {
                    continue
                }
                val period = obj.optInt("period", -1)
                if (period <= 0 || period == 7) continue
                val statusName = obj.optString("status", LessonStatus.NORMAL.name)
                val status = LessonStatus.entries.firstOrNull { it.name == statusName }
                    ?: LessonStatus.NORMAL
                result.add(
                    HistoryEntry(
                        date = date,
                        period = period,
                        course = obj.optString("course", ""),
                        room = obj.optString("room", ""),
                        status = status
                    )
                )
            }
            result
                .distinctBy { it.date to it.period }
                .sortedWith(compareBy({ it.date }, { it.period }))
        } catch (_: Exception) {
            emptyList()
        }
    }

    const val MAX_BACKUP_BYTES: Int = 2 * 1024 * 1024

    fun parseBackupJson(json: String): Result<List<HistoryEntry>> {
        if (json.isBlank()) {
            return Result.failure(IllegalArgumentException("Leere Datei"))
        }
        val bytes = json.toByteArray(Charsets.UTF_8).size
        if (bytes > MAX_BACKUP_BYTES) {
            return Result.failure(IllegalArgumentException("Datei ist größer als 2 MB"))
        }
        return try {
            val root = JSONObject(json)
            val arr = root.optJSONArray("entries")
                ?: return Result.failure(IllegalArgumentException("Feld 'entries' fehlt"))
            val result = ArrayList<HistoryEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i)
                    ?: return Result.failure(IllegalArgumentException("Ungültiger Eintrag #$i"))
                val date = try {
                    LocalDate.parse(obj.optString("date", ""))
                } catch (_: Exception) {
                    return Result.failure(IllegalArgumentException("Ungültiges Datum in Eintrag #$i"))
                }
                val period = obj.optInt("period", -1)
                if (period <= 0 || period == 7) continue
                val statusName = obj.optString("status", "")
                val status = LessonStatus.entries.firstOrNull { it.name == statusName }
                    ?: return Result.failure(IllegalArgumentException("Ungültiger Status in Eintrag #$i"))
                result.add(
                    HistoryEntry(
                        date = date,
                        period = period,
                        course = obj.optString("course", ""),
                        room = obj.optString("room", ""),
                        status = status
                    )
                )
            }
            Result.success(
                result
                    .distinctBy { it.date to it.period }
                    .sortedWith(compareBy({ it.date }, { it.period }))
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Ungültige JSON-Datei"))
        }
    }

    /**
     * Merges [imported] entries into [existing] without modifying or deleting any existing days.
     * Only dates missing from [existing] are added.
     */
    fun mergeImportedHistory(
        existing: List<HistoryEntry>,
        imported: List<HistoryEntry>
    ): List<HistoryEntry> {
        if (imported.isEmpty()) {
            return existing.sortedWith(compareBy({ it.date }, { it.period }))
        }
        val existingDates = existing.map { it.date }.toHashSet()
        val additions = imported.filter { it.date !in existingDates }
        if (additions.isEmpty()) {
            return existing.sortedWith(compareBy({ it.date }, { it.period }))
        }
        return (existing + additions)
            .distinctBy { it.date to it.period }
            .sortedWith(compareBy({ it.date }, { it.period }))
    }
}

data class HistoryImportResult(
    val entries: List<HistoryEntry>,
    val addedDaysCount: Int,
    val addedEntriesCount: Int
)

class LessonHistoryStore(context: Context) {

    private val appContext: Context = context.applicationContext
    private val file = File(appContext.filesDir, FILE_NAME)
    private val backupFile = File(appContext.filesDir, "$FILE_NAME.bak")

    fun loadEntries(): List<HistoryEntry> = synchronized(LOCK) {
        val primary = if (file.exists()) {
            LessonHistoryLogic.parseEntriesJson(
                runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
            )
        } else {
            emptyList()
        }
        if (primary.isNotEmpty() || !backupFile.exists()) return primary
        return LessonHistoryLogic.parseEntriesJson(
            runCatching { backupFile.readText(Charsets.UTF_8) }.getOrDefault("")
        )
    }

    fun recordLessons(
        lessons: List<Lesson>,
        prefs: PrefsManager,
        today: LocalDate = LocalDate.now()
    ): List<HistoryEntry> = synchronized(LOCK) {
        val existing = loadEntries()
        val merged = LessonHistoryLogic.mergeLessonsIntoHistory(
            existing = existing,
            newLessons = lessons,
            today = today,
            wednesdayAbConfig = prefs.wednesdayAbConfig,
            holidays = prefs.holidays
        )
        if (merged != existing) {
            writeAtomic(LessonHistoryLogic.entriesToJson(merged))
        }
        merged
    }

    fun exportBackupJson(): String = synchronized(LOCK) {
        LessonHistoryLogic.entriesToJson(loadEntries())
    }

    fun importBackupJson(rawJson: String): Result<HistoryImportResult> = synchronized(LOCK) {
        val parsed = LessonHistoryLogic.parseBackupJson(rawJson).getOrElse {
            return Result.failure(it)
        }
        val existing = loadEntries()
        val existingDates = existing.map { it.date }.toHashSet()
        val additions = parsed.filter { it.date !in existingDates }
        val merged = LessonHistoryLogic.mergeImportedHistory(existing, parsed)
        if (merged != existing) {
            writeAtomic(LessonHistoryLogic.entriesToJson(merged))
        }
        val addedDays = additions.map { it.date }.distinct().size
        Result.success(
            HistoryImportResult(
                entries = merged,
                addedDaysCount = addedDays,
                addedEntriesCount = additions.size
            )
        )
    }

    private fun writeAtomic(json: String) {
        val tmp = File(appContext.filesDir, "$FILE_NAME.tmp")
        tmp.writeText(json, Charsets.UTF_8)
        if (file.exists()) {
            runCatching { file.copyTo(backupFile, overwrite = true) }
        }
        if (!tmp.renameTo(file)) {
            file.writeText(json, Charsets.UTF_8)
            tmp.delete()
        }
    }

    companion object {
        private const val FILE_NAME = "lesson_history_v1.json"
        private val LOCK = Any()
    }
}
