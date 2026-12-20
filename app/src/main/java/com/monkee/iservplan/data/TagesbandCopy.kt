package com.monkee.iservplan.data

/**
 * Centralized UI copy for the Tagesband schedule screen.
 * Kept in one place so wording can be adjusted easily.
 */
object TagesbandCopy {
    const val TAB_PLAN = "Plan"
    const val TAB_MAIL = "Mail"
    const val TAB_CHANNELS = "Kanäle"
    const val TAB_COURSES = "Kurse"
    const val TAB_FRIENDS = "Freunde"
    const val TAB_MORE = "Mehr"

    const val LABEL_ROOM = "Raum"
    const val CHIP_CANCELLED = "ENTFÄLLT"
    const val CHIP_ROOM_CHANGED = "Raum geändert"
    const val CHIP_SUBSTITUTION = "Vertretung"
    const val CHIP_EVA = "EVA"
    const val CHIP_SHIFTED = "Verlegt"

    const val PAUSE_LUNCH = "Mittagspause"
    const val PAUSE_FREE = "Freistunde"

    const val SUBTITLE_FREE_TODAY = "Heute frei."
    const val SUBTITLE_DONE_TODAY = "Schluss für heute."

    fun subtitleFirstCancelled(startTime: String): Pair<String, String> =
        "Erst ab $startTime." to " Ausschlafen."

    fun subtitleCancelledWithWindow(
        cancelledCourses: String,
        freeFrom: String,
        freeUntil: String
    ): Pair<String, String> = if (freeFrom.isNotBlank() && freeUntil.isNotBlank()) {
        "$cancelledCourses fällt aus." to " Ab $freeFrom bist du frei bis $freeUntil."
    } else if (freeFrom.isNotBlank()) {
        "$cancelledCourses fällt aus." to " Ab $freeFrom hast du frei."
    } else {
        "$cancelledCourses fällt aus." to " Schau kurz in den Plan."
    }

    fun subtitleNormalDay(firstStart: String, lastEnd: String): Pair<String, String> =
        "Los um $firstStart," to " Schluss um $lastEnd."

    fun friendLegendHasClass(name: String): String = "$name hat Unterricht"
    const val FRIEND_LEGEND_BOTH_FREE = "Ihr beide frei"
    fun friendAlsoFreeChip(name: String): String = "$name ist auch frei"
    fun friendAlsoHereChip(name: String): String = "$name auch hier"
    fun friendsCountFreeChip(count: Int): String = "$count Freunde auch frei"
    fun friendsAlsoFreeList(names: List<String>): String = when {
        names.isEmpty() -> ""
        names.size == 1 -> "${names[0]} ist auch frei"
        names.size == 2 -> "${names[0]} und ${names[1]} auch frei"
        else -> "${names[0]} +${names.size - 1} auch frei"
    }

    fun subtitleFriendsFreeAddon(names: List<String>, earliestStart: String): String = when {
        names.isEmpty() -> ""
        names.size == 1 && earliestStart.isNotBlank() -> " ${names[0]} ab $earliestStart."
        names.size == 1 -> " ${names[0]} auch."
        names.size == 2 -> " ${names[0]} und ${names[1]}."
        else -> " ${names.size} Freunde."
    }

    const val EMPTY_NO_PLAN_TITLE = "Noch kein Plan geladen."
    const val EMPTY_NO_PLAN_BODY = "Öffne einmal IServ, dann ziehen wir deine Stunden direkt ins Band."
    const val EMPTY_NO_PLAN_CTA = "IServ öffnen"

    const val LOADING_TITLE = "Plan wird sortiert."
    const val LOADING_BODY = "Gleich siehst du deinen Tag als Farbband."

    const val OFFLINE_TITLE = "Gerade offline."
    const val OFFLINE_BODY = "Sobald wieder Netz da ist, holen wir die aktuellen Vertretungen."
    const val OFFLINE_RETRY = "Nochmal versuchen"
}
