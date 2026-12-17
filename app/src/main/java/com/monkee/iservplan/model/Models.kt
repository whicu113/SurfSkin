package com.monkee.iservplan.model

/**
 * Represents a single lesson/entry from the schedule or substitution plan.
 */
data class Lesson(
    val day: String = "",        // e.g. "Montag", "Dienstag", ...
    val period: String,          // e.g. "1", "3-4"
    val course: String,          // e.g. "mat2", "deu1", "M3"
    val subject: String,         // e.g. "Mathematik", "Deutsch"
    val teacher: String,         // e.g. "Mül"
    val room: String,            // e.g. "2.10"
    val status: LessonStatus,
    val info: String = "",       // Additional info/remark
    val originalTeacher: String = "",
    val originalRoom: String = "",
    val date: String = ""        // e.g. "07.12.2026" from .timetable-header-date
)

enum class LessonStatus {
    NORMAL,
    CANCELLED,       // Entfall / Ausfall
    SUBSTITUTION,    // Vertretung
    EVA,             // Eigenverantwortliches Arbeiten
    ROOM_CHANGE,     // Raumänderung
    SHIFTED          // Verlegung
}

/**
 * User-defined course for filtering.
 */
data class UserCourse(
    val identifier: String,
    val displayName: String = identifier
)

/**
 * Local profile for viewing either the user's own timetable ("Ich") or a friend's timetable.
 * Only the own profile ([isOwn] == true) drives alarms, background sync, history, and recaps.
 */
data class UserProfile(
    val id: String,
    val name: String,
    val isOwn: Boolean,
    val courses: List<String> = emptyList()
)

/**
 * Rich course option discovered from the IServ timetable for live autocomplete.
 */
data class CourseSuggestion(
    val id: String,              // e.g. "s3 (Mr)" or "M3"
    val subject: String,         // e.g. "s3", "M3", "E1", "ph"
    val teacher: String = "",    // e.g. "Mr", "Hr" if available on IServ
    val rooms: String = "",      // e.g. "SH1, SH2"
    val isLeistungsfach: Boolean = false
)

/**
 * Mapping for Wednesday periods 1 & 2 which alternate between A-week and B-week.
 * An empty string means the student has no class ("Kein Unterricht") in that week.
 * When [enabled] is false, no A/B filtering is applied on Wednesday.
 */
data class WednesdayAbConfig(
    val enabled: Boolean = false,
    val weekACourse: String = "",
    val weekBCourse: String = ""
)
