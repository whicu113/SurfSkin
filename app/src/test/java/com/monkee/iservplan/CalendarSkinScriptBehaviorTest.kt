package com.monkee.iservplan

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.TimeUnit

/**
 * Runs the pure Calendar 2.0 JavaScript (renderers, date math, validation, normalization) in Node
 * against realistic offline fixtures. No device, network or real IServ data is used.
 */
class CalendarSkinScriptBehaviorTest {

    private val fixtureNames = listOf(
        "multi_appointments_basic.json",
        "sources.json",
        "plugin_holiday.json",
        "plugin_exercise.json",
        "calendar_empty.json"
    )

    private fun resourceText(name: String): String {
        val stream = javaClass.classLoader!!.getResourceAsStream("calendar/$name")
        assertTrue("Fixture calendar/$name missing", stream != null)
        return stream!!.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
    }

    private fun nodeAvailable(): Boolean {
        return try {
            val process = ProcessBuilder("node", "--version").redirectErrorStream(true).start()
            process.waitFor(5, TimeUnit.SECONDS) && process.exitValue() == 0
        } catch (e: Exception) {
            false
        }
    }

    private fun runNodeWithFixtures(js: String) {
        assumeTrue("Node.js is not available; skipping calendar JS behavior test", nodeAvailable())
        val dir: Path = Files.createTempDirectory("surfskin-cal-fixtures-")
        val file: Path = Files.createTempFile("surfskin-cal-node-", ".js")
        try {
            for (name in fixtureNames) {
                Files.write(dir.resolve(name), resourceText(name).toByteArray(StandardCharsets.UTF_8))
            }
            Files.write(file, js.toByteArray(StandardCharsets.UTF_8))
            val process = ProcessBuilder("node", file.toAbsolutePath().toString(), dir.toAbsolutePath().toString())
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            assertTrue("Node calendar test timed out. Output:\n$output", process.waitFor(30, TimeUnit.SECONDS))
            assertTrue(
                "Node calendar test failed with exit ${process.exitValue()}:\n$output",
                process.exitValue() == 0
            )
            assertTrue("Node calendar test produced no success marker:\n$output", output.contains("JS_TEST_OK"))
        } finally {
            Files.deleteIfExists(file)
            try {
                Files.walk(dir).sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            } catch (e: Exception) {
                // Temp cleanup best effort.
            }
        }
    }

    private fun behaviorNodeJs(): String {
        val core = CalendarJsCoreJs.pure()
        return """
$core
const fs = require("fs");
const path = require("path");
const fixtureDir = process.argv[2];

function assert(condition, message) {
    if (!condition) {
        console.error("FAIL: " + message);
        process.exit(1);
    }
}
function assertEq(actual, expected, message) {
    if (actual !== expected) {
        console.error("FAIL: " + message + " | expected=" + JSON.stringify(expected) + " actual=" + JSON.stringify(actual));
        process.exit(1);
    }
}
function readJson(name) {
    return JSON.parse(fs.readFileSync(path.join(fixtureDir, name), "utf8"));
}
function has(html, needle, label) {
    assert(html.indexOf(needle) !== -1, label + " missing: " + needle);
}
function lacks(html, needle, label) {
    assert(html.indexOf(needle) === -1, label + " unexpected: " + needle);
}
function countOf(text, needle) {
    var count = 0;
    var pos = 0;
    while (true) {
        var idx = text.indexOf(needle, pos);
        if (idx === -1) break;
        count++;
        pos = idx + needle.length;
    }
    return count;
}

var sources = readJson("sources.json");
var multi = readJson("multi_appointments_basic.json");
var holidayFixture = readJson("plugin_holiday.json");
var exerciseFixture = readJson("plugin_exercise.json");
var emptyFixture = readJson("calendar_empty.json");
var labels = { "cal-home": "Persönlicher Kalender", "cal-select": "Kurse" };
var opts = {
    sources: sources,
    calendarLabels: labels,
    activeCalendarIds: ["cal-home", "cal-select"],
    pluginEvents: [
        { plugin: "holiday", events: holidayFixture },
        { plugin: "exercise", events: exerciseFixture }
    ]
};
var events = calNormalizeEvents(multi, opts);
function byTitle(title) {
    var found = events.filter(function (e) { return e.title === title; });
    assert(found.length === 1, "expected exactly one event titled " + title + " got " + found.length);
    return found[0];
}

/* ── Normalization: realistic fixture set ── */
assertEq(events.length, 14, "normalized event count");
assertEq(events[0].allDay, true, "all-day events sort first");
assert(events[0].start.getTime() <= events[1].start.getTime(), "all-day sort order");
var mathe = byTitle("Mathematik");
assertEq(mathe.startKey, "2026-12-20", "mathe startKey");
assertEq(mathe.endKey, "2026-12-20", "mathe endKey");
assertEq(calFormatClock(mathe.start), "09:45", "mathe start clock");
assertEq(calFormatClock(mathe.end), "11:15", "mathe end clock");
assertEq(mathe.location, "Raum 1.01", "mathe location");
assertEq(mathe.category, "Unterricht", "mathe category");
assertEq(mathe.description, "Quadratische Funktionen wiederholen.", "mathe description");
assertEq(mathe.calendarLabel, "Persönlicher Kalender", "mathe calendar label");
assertEq(mathe.recurring, false, "mathe recurring");
assertEq(mathe.editable, true, "mathe editable");
assertEq(mathe.deletable, true, "mathe deletable");
assertEq(mathe.participants.length, 4, "mathe participant count");
assertEq(mathe.participants[0].name, "Max Mustermann", "participant name");
assertEq(mathe.participants[0].status, "Zugesagt", "participant accepted");
assertEq(mathe.participants[1].status, "Offen", "participant open");
assertEq(mathe.participants[2].status, "Abgesagt", "participant declined");
assertEq(mathe.participants[3].status, "Vielleicht", "participant tentative");
assertEq(mathe.alarms.length, 1, "mathe alarms");
assert(CAL_PALETTE.indexOf(mathe.color) !== -1, "mathe color from palette");
assertEq(mathe.color, calColorForEvent(mathe), "color deterministic");
var physik = byTitle("Physik");
assertEq(physik.deletable, false, "physik not deletable");
assertEq(physik.editable, true, "physik editable");
var projekt = byTitle("Projekttag");
assertEq(projekt.allDay, true, "projekttag allDay");
assertEq(projekt.startKey, "2026-12-21", "projekttag start");
assertEq(projekt.lastDayKey, "2026-12-22", "projekttag inclusive multi-day end");
assertEq(projekt.endKey, "2026-12-22", "projekttag endKey");
assertEq(calEventOccursOnDay(projekt, "2026-12-20"), false, "projekttag not before start");
assertEq(calEventOccursOnDay(projekt, "2026-12-21"), true, "projekttag day 1");
assertEq(calEventOccursOnDay(projekt, "2026-12-22"), true, "projekttag day 2");
assertEq(calEventOccursOnDay(projekt, "2026-12-23"), false, "projekttag after exclusive end");
var ag = byTitle("AG Robotik");
assertEq(ag.recurring, true, "ag recurring");
assertEq(ag.startKey, "2026-12-20", "ag date");
var simple = byTitle("Ohne Details");
assertEq(simple.location, "", "missing location defaults");
assertEq(simple.description, "", "missing description defaults");
assertEq(simple.participants.length, 0, "missing participants defaults");
assertEq(simple.editable, false, "missing editable defaults false");
assertEq(simple.deletable, false, "missing deletable defaults false");
assertEq(simple.calendarLabel, "Persönlicher Kalender", "missing metadata still gets calendar label");
assert(simple.color && CAL_PALETTE.indexOf(simple.color) !== -1, "missing metadata gets palette color");
var longEv = byTitle("Sehr langer Termin mit einem außergewöhnlich langen Titel für die Prüfung der Kartenumbrechung in der Tages- und Wochenansicht");
assert(longEv.title.length > 90, "long title preserved");
assert(longEv.description.length > 300, "long description preserved");
assert(longEv.description.indexOf("Zeile fünf") !== -1, "long description complete");
var cancelled = byTitle("Ausfall Sport");
assertEq(cancelled.cancelled, true, "cancelled status detected");
assert(calEventPills(cancelled, 2).indexOf("Abgesagt") !== -1, "cancelled pill");
var htmlDesc = byTitle("HTML Beschreibung");
assertEq(htmlDesc.description, "Zeile 1\nZeile 2 & mehr", "html description converted safely");
assert(htmlDesc.description.indexOf("alert") === -1, "script text removed from description");
var xss = byTitle("<img src=x onerror=\"alert(1)\">");
assertEq(xss.location, "\" onmouseover=\"alert(2)", "raw location kept in model for escaping at render time");
var nacht = byTitle("Nachtwache");
assertEq(nacht.startKey, "2026-12-22", "cross-midnight startKey");
assertEq(nacht.endKey, "2026-12-23", "cross-midnight endKey");
assertEq(nacht.lastDayKey, "2026-12-23", "cross-midnight last covered day includes continuation after midnight");
assertEq(calEventOccursOnDay(nacht, "2026-12-22"), true, "cross-midnight day 1");
assertEq(calEventOccursOnDay(nacht, "2026-12-23"), true, "cross-midnight second day covered until 01:30");
assertEq(calEventOccursOnDay(nacht, "2026-12-24"), false, "cross-midnight day after end");
var spaet = byTitle("Spätkurs");
assertEq(spaet.startKey, "2026-12-23", "midnight-end startKey");
assertEq(spaet.endKey, "2026-12-24", "midnight-end endKey for display");
assertEq(spaet.lastDayKey, "2026-12-23", "midnight-end inclusive last covered day");
assertEq(calEventOccursOnDay(spaet, "2026-12-23"), true, "midnight-end occurs on start day");
assertEq(calEventOccursOnDay(spaet, "2026-12-24"), false, "midnight-end does not cover next day at 00:00");
var studientag = byTitle("Studientag");
assertEq(studientag.kind, "plugin", "plugin kind");
assertEq(studientag.plugin, "holiday", "plugin id");
assertEq(studientag.allDay, true, "plugin allDay");
assertEq(studientag.startKey, "2026-12-21", "plugin all-day start");
assertEq(studientag.lastDayKey, "2026-12-21", "plugin all-day exclusive end converted to inclusive last day");
assertEq(studientag.editable, false, "plugin read-only editable");
assertEq(studientag.deletable, false, "plugin read-only deletable");
assertEq(studientag.calendarLabel, "Feiertage", "plugin source label");
assertEq(studientag.displayFields.length, 1, "plugin display fields");
assertEq(studientag.displayFields[0].label, "Hinweis", "plugin field label");
assertEq(studientag.displayFields[0].text, "Kein Unterricht", "plugin field text");
var aufgabe = byTitle("Aufgabe 3");
assertEq(aufgabe.kind, "plugin", "exercise plugin kind");
assertEq(aufgabe.plugin, "exercise", "exercise plugin id");
assertEq(aufgabe.startKey, "2026-12-22", "exercise date");
assertEq(aufgabe.calendarLabel, "Aufgaben", "exercise source label");

/* Filtering by active calendar checkboxes */
var filtered = calNormalizeEvents(multi, {
    sources: sources,
    calendarLabels: labels,
    activeCalendarIds: ["cal-home"],
    pluginEvents: []
});
assertEq(filtered.length, 11, "filtered to home calendar");
assert(filtered.filter(function (e) { return e.title === "Förderkurs"; }).length === 0, "unchecked calendar excluded");
assertEq(calNormalizeEvents(emptyFixture, opts).length, 2, "empty calendars only show plugin events");

/* Robustness for missing / invalid raw events */
assertEq(calNormalizeApiEvent(null, "cal-home", "Kalender", {}, 0), null, "null raw event rejected");
assertEq(calNormalizeApiEvent({ id: "x", title: "X", start: "not-a-date", allDay: false }, "cal-home", "Kalender", {}, 0), null, "invalid timed start rejected");
assertEq(calNormalizeApiEvent({ id: "x", title: "X", start: "bad", allDay: true }, "cal-home", "Kalender", {}, 0), null, "invalid all-day start rejected");
var noEnd = calNormalizeApiEvent({ id: "x", title: "Nur Start", start: "2026-12-20T08:00:00", allDay: false }, "cal-home", "Kalender", {}, 0);
assert(noEnd !== null, "missing end event still normalizes");
assertEq(calFormatClock(noEnd.end), "08:30", "missing end falls back to 30 minutes");
var noTitle = calNormalizeApiEvent({ id: "y", title: "   ", start: "2026-12-20T08:00:00", end: "2026-12-20T09:00:00" }, "cal-home", "Kalender", {}, 0);
assertEq(noTitle.title, "Ohne Titel", "empty title fallback");
var subEvent = calNormalizeApiEvent({ id: "sub-1", title: "Abo", start: "2026-12-20T08:00:00", end: "2026-12-20T08:30:00" }, "sub", "Abo-Kalender", { id: "sub", subscription: true }, 0);
assertEq(subEvent.subscription, true, "subscription source flagged");
assertEq(mathe.subscription, false, "normal calendar not subscription");

/* ── Date and navigation math ── */
assertEq(calIsValidDateKey("2024-02-29"), true, "leap day valid");
assertEq(calIsValidDateKey("2026-02-29"), false, "non-leap Feb 29 invalid");
assertEq(calIsValidDateKey("2026-13-01"), false, "month 13 invalid");
assertEq(calIsValidDateKey("2026-04-31"), false, "April 31 invalid");
assertEq(calIsValidDateKey("2026-12-20T00:00"), false, "datetime is not a date key");
assertEq(calIsValidDateKey("2026-1-1"), false, "un-padded key invalid");
var strip = calBuildDateStrip("2026-12-20", 3, 10);
assertEq(strip.length, 14, "date strip length");
assertEq(strip[0], "2026-12-17", "date strip first");
assertEq(strip[strip.length - 1], "2026-12-30", "date strip last");
var stripYear = calBuildDateStrip("2026-12-31", 2, 2);
assertEq(stripYear.join(","), "2026-12-29,2026-12-30,2026-12-31,2027-01-01,2027-01-02", "date strip across year boundary");
assertEq(calStartOfWeek("2026-12-20"), "2026-12-14", "Sunday belongs to Monday-start week");
assertEq(calEndOfWeek("2026-12-20"), "2026-12-20", "week end Sunday");
var weekKeys = calBuildWeekKeys("2026-12-20");
assertEq(weekKeys.length, 7, "week length");
assertEq(weekKeys[0], "2026-12-14", "week first day");
assertEq(weekKeys[6], "2026-12-20", "week last day");
var weekYear = calBuildWeekKeys("2026-12-31");
assertEq(weekYear[0], "2026-12-28", "week across year starts");
assertEq(weekYear[6], "2027-01-03", "week across year ends");

var dec2026 = calBuildMonthGrid(2026, 11);
assertEq(dec2026.length, 5, "December 2026 spans 5 weeks");
assertEq(dec2026[0][0], "2026-11-30", "December 2026 grid starts Monday before Dec 1");
assertEq(dec2026[4][6], "2027-01-03", "December 2026 grid ends Sunday Jan 3");
var aug2026 = calBuildMonthGrid(2026, 7);
assertEq(aug2026.length, 6, "August 2026 spans 6 weeks");
assertEq(aug2026[0][0], "2026-07-27", "August 2026 grid start");
assertEq(aug2026[5][6], "2026-09-06", "August 2026 grid end");
var feb2024 = calBuildMonthGrid(2024, 1);
assertEq(feb2024.length, 5, "February 2024 spans 5 weeks");
assertEq(feb2024[0][0], "2024-01-29", "February 2024 grid start");
assertEq(feb2024[4][6], "2024-03-03", "February 2024 grid end");
var feb2024Flat = feb2024.map(function (w) { return w.join(","); }).join(",");
assert(feb2024Flat.indexOf("2024-02-29") !== -1, "leap day present in grid");
var feb2026 = calBuildMonthGrid(2026, 1);
assertEq(feb2026.length, 5, "February 2026 spans 5 weeks");
assert(feb2026.map(function (w) { return w.join(","); }).join(",").indexOf("2026-02-29") === -1, "no leap day in 2026 grid");
assertEq(feb2026[0][0], "2026-01-26", "February 2026 grid start");
assertEq(feb2026[4][6], "2026-03-01", "February 2026 grid end");

assertEq(calShiftDateKey("2026-12-31", "day", 1), "2027-01-01", "day shift across year");
assertEq(calShiftDateKey("2026-12-31", "day", -1), "2026-12-30", "day shift back");
assertEq(calShiftDateKey("2024-02-29", "day", 1), "2024-03-01", "leap day shift");
assertEq(calShiftDateKey("2026-12-20", "week", 1), "2026-12-27", "week shift forward");
assertEq(calShiftDateKey("2026-12-31", "week", 1), "2027-01-07", "week shift across year");
assertEq(calShiftDateKey("2026-12-20", "week", -1), "2026-12-13", "week shift back");
assertEq(calShiftDateKey("2026-01-31", "month", 1), "2026-02-28", "month shift clamps to Feb 28");
assertEq(calShiftDateKey("2024-01-31", "month", 1), "2024-02-29", "month shift clamps to leap Feb 29");
assertEq(calShiftDateKey("2024-03-31", "month", -1), "2024-02-29", "month shift back clamps to leap Feb 29");
assertEq(calShiftDateKey("2026-12-20", "month", 1), "2027-01-20", "month shift across year");
assertEq(calShiftDateKey("2026-12-20", "month", -1), "2026-11-20", "month shift back");
assertEq(calShiftDateKey("2026-01-15", "month", -1), "2025-12-15", "month shift across year back");

assertEq(calFormatLongDate("2026-12-20"), "20. Dezember 2026", "long date German");
assertEq(calWeekdayLong("2026-12-20"), "Sonntag", "weekday long");
assertEq(calWeekdayShort("2026-12-21"), "Mo", "weekday short");
assertEq(calFormatMonthYear("2026-03-05"), "März 2026", "month year");
assertEq(calFormatShortDate("2026-01-05"), "05.01.2026", "short date padded");
assertEq(calFormatWeekRange("2026-12-14", "2026-12-20"), "14.–20. Dezember 2026", "same month week range");
assertEq(calFormatWeekRange("2026-11-30", "2026-12-06"), "30. Nov. – 6. Dez. 2026", "cross month week range");
assertEq(calFormatWeekRange("2026-12-28", "2027-01-03"), "28. Dez. 2026 – 3. Jan. 2027", "cross year week range");
assertEq(calFormatGermanDateTime("2026-12-20", "09:45"), "20.12.2026 09:45", "German edit URL date format");
assertEq(calFormatGermanDateTime("2026-12-21", "00:00"), "21.12.2026 00:00", "German all-day edit URL format");
assertEq(calFormatGermanDateTime("bad", "09:45"), "", "invalid date formats empty");
assertEq(calParseTimeToMinutes("9:05"), 545, "time parse single digit hour");
assertEq(calParseTimeToMinutes("24:00"), null, "24:00 rejected as input time");
assertEq(calParseTimeToMinutes("12:60"), null, "minute 60 rejected");
assertEq(calMinutesToClock(1440), "24:00", "1440 minutes is 24:00");
assertEq(calMinutesToClock(90), "01:30", "clock formatting");
assertEq(calMinutesToClock(0), "00:00", "midnight clock");
assertEq(calFormatDuration(75), "1 Std. 15 Min.", "duration 75");
assertEq(calFormatDuration(60), "1 Std.", "duration 60");
assertEq(calFormatDuration(45), "45 Min.", "duration 45");
assertEq(calFormatDuration(125), "2 Std. 05 Min.", "duration 125");
assertEq(calFormatDuration(-5), "0 Min.", "negative duration clamps");

/* ── Per-day filtering, overlap layout and gaps ── */
function titlesOf(list) {
    return list.map(function (e) { return e.title; }).join("|");
}
var day20 = calEventsOnDay(events, "2026-12-20");
assertEq(day20.length, 7, "day 20 event count");
assertEq(titlesOf(day20), "Mathematik|Physik|Ohne Details|Förderkurs|AG Robotik|Ausfall Sport|<img src=x onerror=\"alert(1)\">", "day 20 chronological order");
var day21 = calEventsOnDay(events, "2026-12-21");
assertEq(titlesOf(day21), "Projekttag|Studientag", "day 21 all-day events");
var day22 = calEventsOnDay(events, "2026-12-22");
assertEq(titlesOf(day22), "Projekttag|Aufgabe 3|Sehr langer Termin mit einem außergewöhnlich langen Titel für die Prüfung der Kartenumbrechung in der Tages- und Wochenansicht|HTML Beschreibung|Nachtwache", "day 22 order");
var day23 = calEventsOnDay(events, "2026-12-23");
assertEq(titlesOf(day23), "Nachtwache|Spätkurs", "day 23 includes cross-midnight continuation");
assertEq(calEventsOnDay(events, "2026-12-24").length, 0, "day 24 empty");

var segs20 = calTimedSegmentsOnDay(events, "2026-12-20");
assertEq(segs20.length, 7, "timed segments day 20");
assertEq(segs20[0].startText, "09:45", "first segment start");
assertEq(segs20[0].endText, "11:15", "first segment end");
assertEq(segs20[1].startText, "10:30", "second segment start");
var layout20 = calLayoutSegments(segs20);
assertEq(layout20.length, 7, "layout keeps all segments");
function segByTitle(list, title) {
    var found = list.filter(function (s) { return s.ev.title === title; });
    assert(found.length === 1, "expected one laid out segment for " + title);
    return found[0];
}
var lMathe = segByTitle(layout20, "Mathematik");
var lPhysik = segByTitle(layout20, "Physik");
assertEq(lMathe.laneCount, 2, "overlap cluster lane count");
assertEq(lMathe.lane, 0, "earlier overlapping event lane 0");
assertEq(lPhysik.laneCount, 2, "overlap cluster lane count for physik");
assertEq(lPhysik.lane, 1, "later overlapping event lane 1");
assertEq(segByTitle(layout20, "Ohne Details").laneCount, 1, "non-overlapping event single lane");
assertEq(segByTitle(layout20, "Förderkurs").laneCount, 1, "non-overlapping event single lane");
var triple = [
    { ev: { title: "A" }, startMin: 600, endMin: 700, startText: "10:00", endText: "11:40" },
    { ev: { title: "B" }, startMin: 620, endMin: 680, startText: "10:20", endText: "11:20" },
    { ev: { title: "C" }, startMin: 650, endMin: 720, startText: "10:50", endText: "12:00" }
];
var layoutTriple = calLayoutSegments(triple);
assertEq(layoutTriple.length, 3, "triple overlap count");
assertEq(layoutTriple[0].laneCount, 3, "triple overlap lane count A");
assertEq(layoutTriple[1].laneCount, 3, "triple overlap lane count B");
assertEq(layoutTriple[2].laneCount, 3, "triple overlap lane count C");
assertEq(layoutTriple[0].lane, 0, "triple lane A");
assertEq(layoutTriple[1].lane, 1, "triple lane B");
assertEq(layoutTriple[2].lane, 2, "triple lane C while A is still active");
var chain = [
    { ev: { title: "D" }, startMin: 600, endMin: 660, startText: "10:00", endText: "11:00" },
    { ev: { title: "E" }, startMin: 650, endMin: 720, startText: "10:50", endText: "12:00" },
    { ev: { title: "F" }, startMin: 660, endMin: 700, startText: "11:00", endText: "11:40" }
];
var layoutChain = calLayoutSegments(chain);
assertEq(layoutChain.filter(function (s) { return s.ev.title === "F"; })[0].lane, 0, "lane reuse after end");
var segs22 = calTimedSegmentsOnDay(events, "2026-12-22");
var sNacht22 = segs22.filter(function (s) { return s.ev.title === "Nachtwache"; })[0];
assertEq(sNacht22.startText, "23:00", "Nachtwache segment day 22 start");
assertEq(sNacht22.endText, "24:00", "Nachtwache segment day 22 end");
var segs23 = calTimedSegmentsOnDay(events, "2026-12-23");
assertEq(segs23.length, 2, "day 23 timed segments");
var sNacht23 = segs23.filter(function (s) { return s.ev.title === "Nachtwache"; })[0];
assertEq(sNacht23.startText, "00:00", "Nachtwache segment day 23 start");
assertEq(sNacht23.endText, "01:30", "Nachtwache segment day 23 end");
var sSpaet23 = segs23.filter(function (s) { return s.ev.title === "Spätkurs"; })[0];
assertEq(sSpaet23.startText, "20:00", "Spätkurs start");
assertEq(sSpaet23.endText, "24:00", "Spätkurs end");

var gapRows = calBuildDayGapRows(day20, "2026-12-20");
assertEq(gapRows.length, 9, "gap rows count includes two gaps");
var gaps = gapRows.filter(function (r) { return r.type === "gap"; });
assertEq(gaps.length, 2, "two free gaps >= 60 minutes");
assertEq(gaps[0].fromText, "15:00", "first gap from");
assertEq(gaps[0].toText, "16:00", "first gap to");
assertEq(gaps[0].minutes, 60, "first gap length");
assertEq(gaps[1].fromText, "17:00", "second gap from");
assertEq(gaps[1].toText, "18:00", "second gap to");

var rangeWeek14 = calWeekHourRange(events, calBuildWeekKeys("2026-12-20"));
assertEq(rangeWeek14.startHour, 7, "default week start hour");
assertEq(rangeWeek14.endHour, 19, "default week end hour");
assertEq(rangeWeek14.hours, 12, "default week hours");
var rangeWeek21 = calWeekHourRange(events, calBuildWeekKeys("2026-12-21"));
assertEq(rangeWeek21.startHour, 0, "late week expands to midnight because of cross-midnight continuation");
assertEq(rangeWeek21.endHour, 24, "late week expands to midnight");
assertEq(rangeWeek21.hours, 24, "late week hours");
var earlyEv = calNormalizeApiEvent({ id: "early", title: "Früh", start: "2026-12-20T05:30:00", end: "2026-12-20T06:30:00", allDay: false }, "cal-home", "Kalender", {}, 0);
var rangeEarly = calWeekHourRange(events.concat([earlyEv]), calBuildWeekKeys("2026-12-20"));
assertEq(rangeEarly.startHour, 5, "early event expands start hour");
assertEq(rangeEarly.hours, 14, "early week hours");

/* ── Renderers: Day view, states, safety ── */
function baseState(overrides) {
    var s = {
        view: "day",
        selectedDate: "2026-12-20",
        todayKey: "2026-12-20",
        nowMinutes: 652,
        loading: false,
        loaded: true,
        error: "",
        events: events,
        calendars: [
            { id: "cal-home", label: "Persönlicher Kalender", isHome: true },
            { id: "cal-select", label: "Kurse", isHome: false }
        ],
        detailKey: null,
        seriesDialog: null,
        deleteKey: null,
        deleting: false,
        deleteError: "",
        createOpen: false,
        create: null,
        toast: null
    };
    if (overrides) {
        Object.keys(overrides).forEach(function (k) { s[k] = overrides[k]; });
    }
    return s;
}

var dayHtml = calRenderRootContent(baseState());
has(dayHtml, 'class="cal-root-inner"', "root inner");
has(dayHtml, 'class="cal-scroll is-day"', "day scroller");
has(dayHtml, 'aria-label="Tagesansicht"', "day region");
has(dayHtml, 'aria-selected="true" data-cal-action="set-view" data-view="day"', "day tab selected");
has(dayHtml, 'class="cal-month-label">Dezember<', "topbar month");
has(dayHtml, 'class="cal-year-label">2026<', "topbar year");
has(dayHtml, '<h1 class="cal-day-name">Sonntag</h1>', "weekday heading");
has(dayHtml, '<div class="cal-day-full-date">20. Dezember 2026</div>', "full date");
has(dayHtml, '<div class="cal-day-summary">Heute · 7 Termine</div>', "today summary");
assertEq(countOf(dayHtml, 'class="cal-day-tile'), 14, "day date selector tiles");
has(dayHtml, 'class="cal-day-tile is-selected is-today" data-cal-action="select-date" data-date="2026-12-20"', "selected day tile");
has(dayHtml, 'aria-current="date"', "selected day aria-current");
has(dayHtml, 'data-event-key="e:ev-1"', "mathe card key");
has(dayHtml, 'class="cal-card-loc"', "location on card");
has(dayHtml, '<span class="cal-card-title">Mathematik</span>', "mathe card title");
has(dayHtml, '<span class="cal-card-time">09:45–11:15</span>', "mathe card duration");
has(dayHtml, '<span class="cal-card-pill">Unterricht</span>', "category pill");
has(dayHtml, '<span class="cal-card-pill">4 Teiln.</span>', "participant pill");
has(dayHtml, '<span class="cal-card-pill">Abgesagt</span>', "cancelled pill rendered");
has(dayHtml, 'cal-card--cancelled', "cancelled card class");
assertEq(countOf(dayHtml, 'class="cal-gap-row"'), 2, "day gap rows rendered");
has(dayHtml, '<div class="cal-gap-time">15:00</div>', "gap start label");
has(dayHtml, '<div class="cal-gap-pill">1 Std. frei</div>', "gap pill text");
has(dayHtml, '&lt;img src=x onerror=&quot;alert(1)&quot;&gt;', "xss title escaped");
has(dayHtml, '&quot; onmouseover=&quot;alert(2)', "xss location escaped");
has(dayHtml, '&lt;b&gt;Kat&lt;/b&gt;', "xss category escaped");
lacks(dayHtml, "<img src=x", "no raw xss image tag");
lacks(dayHtml, "<script", "no script tag in rendered day");
lacks(dayHtml, "<style", "no style tag in rendered day");

var day21Html = calRenderRootContent(baseState({ selectedDate: "2026-12-21" }));
has(day21Html, '<div class="cal-day-summary">2 Termine · 2 ganztägig</div>', "all-day summary");
has(day21Html, 'aria-label="Ganztägige Termine"', "all-day section");
has(day21Html, 'class="cal-allday-card cal-c-', "all-day card");
has(day21Html, '<span class="cal-allday-title">Projekttag</span>', "projekttag all-day title");
has(day21Html, '<span class="cal-allday-title">Studientag</span>', "studientag all-day title");
has(day21Html, '<span class="cal-allday-chip">Ganztägig</span>', "all-day chip");
has(day21Html, 'Plugin', "plugin metadata on all-day card");
has(day21Html, 'Nur ganztägige Termine an diesem Tag.', "only all-day note");
lacks(day21Html, 'class="cal-gap-row"', "no timed gaps on all-day-only day");

var day23Html = calRenderRootContent(baseState({ selectedDate: "2026-12-23" }));
has(day23Html, 'data-event-key="e:ev-10"', "nachtwache continuation key");
has(day23Html, '<span class="cal-card-time">00:00–01:30</span>', "nachtwache continuation time on day 23");
has(day23Html, 'data-event-key="e:ev-11"', "spaetkurs key");
has(day23Html, '<span class="cal-card-time">20:00–24:00</span>', "spaetkurs time");
has(day23Html, '18 Std. 30 Min. frei', "long gap between 01:30 and 20:00");

var emptyDayHtml = calRenderRootContent(baseState({ selectedDate: "2026-12-24" }));
has(emptyDayHtml, '<div class="cal-day-summary">Keine Termine</div>', "empty day summary");
has(emptyDayHtml, 'Keine Termine', "empty day title");
has(emptyDayHtml, 'An diesem Tag ist nichts geplant.', "empty day text");
has(emptyDayHtml, 'data-cal-action="open-create">Neuer Termin</button>', "empty day create button");
has(emptyDayHtml, 'data-cal-action="today">Zu heute</button>', "empty non-today day today button");
var emptyTodayHtml = calRenderRootContent(baseState({ events: [] }));
has(emptyTodayHtml, '<div class="cal-day-summary">Heute · Keine Termine</div>', "empty today summary");
lacks(emptyTodayHtml, '>Zu heute</button>', "no Zu heute button on today");

var loadingHtml = calRenderRootContent(baseState({ events: [], loading: true, loaded: false }));
has(loadingHtml, 'class="cal-skeleton"', "loading skeleton");
has(loadingHtml, 'class="cal-refresh-bar"', "loading refresh bar");
lacks(loadingHtml, "An diesem Tag ist nichts geplant.", "loading hides empty state");

var errorHtml = calRenderRootContent(baseState({ events: [], loading: false, loaded: false, error: "Zeitüberschreitung bei IServ" }));
has(errorHtml, 'class="cal-error"', "full error state");
has(errorHtml, "Kalender konnte nicht geladen werden", "error title");
has(errorHtml, "Zeitüberschreitung bei IServ", "error message shown");
has(errorHtml, 'data-cal-action="retry">Erneut versuchen</button>', "retry button");
has(errorHtml, 'data-cal-action="show-original">Original IServ anzeigen</button>', "show original fallback");
lacks(errorHtml, 'class="cal-skeleton"', "error replaces skeleton");

var bannerHtml = calRenderRootContent(baseState({ loading: true, error: "Aktualisierung fehlgeschlagen" }));
has(bannerHtml, 'class="cal-error-banner"', "stale-data error banner");
has(bannerHtml, "Aktualisierung fehlgeschlagen", "banner message");
has(bannerHtml, "Mathematik", "events stay visible during refresh error");
has(bannerHtml, 'class="cal-refresh-bar"', "refresh bar during reload");

var toastHtml = calRenderRootContent(baseState({ toast: { message: "„Mathematik“ wurde erstellt.", kind: "success" } }));
has(toastHtml, 'id="surfskin-cal-toast"', "success toast");
has(toastHtml, "„Mathematik“ wurde erstellt.", "toast text");
var toastErrHtml = calRenderRootContent(baseState({ toast: { message: "Fehler", kind: "error" } }));
has(toastErrHtml, 'class="cal-toast is-error"', "error toast style");

/* ── Renderers: Week view ── */
var weekHtml = calRenderRootContent(baseState({ view: "week" }));
has(weekHtml, 'aria-selected="true" data-cal-action="set-view" data-view="week"', "week tab selected");
has(weekHtml, 'class="cal-week-range">14.–20. Dezember 2026<', "week range label");
assertEq(countOf(weekHtml, 'class="cal-week-day-head'), 7, "week has seven day heads");
has(weekHtml, 'class="cal-week-day-head is-selected is-today" data-cal-action="select-date" data-date="2026-12-20"', "selected and today week day head");
has(weekHtml, 'class="cal-week-row cal-week-allday cal-week-allday-row"', "week all-day strip");
has(weekHtml, 'class="cal-week-gutter cal-week-allday-label">Ganztägig<', "week all-day label");
has(weekHtml, 'class="cal-week-scroll" data-cal-week-scroll', "week horizontal scroll container");
has(weekHtml, 'class="cal-week-colheads"', "week scrollable column heads");
has(weekHtml, 'class="cal-week-gutter cal-week-hour-gutter"', "week sticky hour gutter");
has(weekHtml, 'class="cal-week-col is-today is-selected" data-week-day="2026-12-20"', "week selected today column");
assertEq(countOf(weekHtml, 'data-week-day="'), 7, "week has seven scrollable day columns");
assertEq(countOf(weekHtml, 'class="cal-week-event cal-c-'), 7, "week timed event count");
assertEq(countOf(weekHtml, "width:calc(50.00% - 4px)"), 2, "overlapping week events share two lanes");
has(weekHtml, "left:calc(0.00% + 2px)", "lane 0 offset");
has(weekHtml, "left:calc(50.00% + 2px)", "lane 1 offset");
has(weekHtml, 'data-event-key="e:ev-1"', "week event mathe key");
has(weekHtml, 'data-event-key="e:ev-2"', "week event physik key");
has(weekHtml, 'class="cal-week-event-time">09:45<', "week event time label");
has(weekHtml, 'class="cal-now-line"', "now line visible in current week");
has(weekHtml, "top:208.8px", "now line position");

var week21Html = calRenderRootContent(baseState({ view: "week", selectedDate: "2026-12-21" }));
has(week21Html, 'class="cal-week-range">21.–27. Dezember 2026<', "week 21-27 range");
assertEq(countOf(week21Html, 'class="cal-week-allday-item cal-c-'), 3, "all-day items across mon/tue");
has(week21Html, 'class="cal-week-allday-item cal-c-', "all-day item colored");
has(week21Html, ">Projekttag<", "projekttag in week all-day");
has(week21Html, ">Studientag<", "studientag in week all-day");
has(week21Html, "Aufgabe 3", "exercise plugin event in week");
has(week21Html, "Nachtwache", "cross-midnight event in week");
has(week21Html, "Spätkurs", "spaetkurs in week");
lacks(week21Html, "Mathematik", "other week events absent");
lacks(week21Html, 'class="cal-now-line"', "no now line outside current week");
assertEq(countOf(week21Html, 'class="cal-hour-label"'), 24, "week hour gutter covers 00-24 for midnight continuation");
has(week21Html, "height:1296px", "week grid height for 24 hours");
has(week21Html, '<span class="cal-hour-label" style="top:8px">00:00</span>', "midnight hour label present");

var weekEmptyHtml = calRenderRootContent(baseState({ view: "week", events: [] }));
has(weekEmptyHtml, "Keine Termine in dieser Woche.", "empty week hint");
has(weekEmptyHtml, 'data-cal-action="open-create">Neuer Termin</button>', "empty week create button");

/* ── Renderers: Month view ── */
var monthHtml = calRenderRootContent(baseState({ view: "month" }));
has(monthHtml, 'aria-selected="true" data-cal-action="set-view" data-view="month"', "month tab selected");
has(monthHtml, 'class="cal-month-weekdays"', "month weekday header");
has(monthHtml, '>Mo</div><div class="cal-month-weekday">Di</div><div class="cal-month-weekday">Mi</div><div class="cal-month-weekday">Do</div><div class="cal-month-weekday">Fr</div><div class="cal-month-weekday">Sa</div><div class="cal-month-weekday">So<', "week starts Monday in month header");
assertEq(countOf(monthHtml, 'class="cal-month-cell'), 35, "December month cells");
has(monthHtml, 'class="cal-month-cell is-today is-selected" role="button" tabindex="0" data-cal-action="select-date" data-date="2026-12-20"', "today and selected cell");
has(monthHtml, 'class="cal-month-cell is-outside" role="button" tabindex="0" data-cal-action="select-date" data-date="2026-11-30"', "outside leading day marked");
has(monthHtml, 'class="cal-month-cell is-outside" role="button" tabindex="0" data-cal-action="select-date" data-date="2027-01-03"', "outside trailing day marked");
has(monthHtml, "09:45 Mathematik", "month pill includes start time");
has(monthHtml, "+4 weitere", "overflow indicator for 7 events on day 20");
has(monthHtml, "+2 weitere", "overflow indicator for 5 events on day 22");
has(monthHtml, "cal-month-pill cal-c-", "month event pills");
has(monthHtml, "is-allday", "all-day pill styling in month");
has(monthHtml, ">Studientag<", "plugin all-day event shown in month pill");
assertEq(countOf(monthHtml, 'class="cal-month-pill cal-c-'), 10, "month pills capped at three per day");
lacks(monthHtml, "Keine Termine in diesem Monat.", "month hint hidden when events exist");

var monthEmptyHtml = calRenderRootContent(baseState({ view: "month", events: [] }));
has(monthEmptyHtml, "Keine Termine in diesem Monat.", "empty month hint");

var leapMonthHtml = calRenderRootContent(baseState({ view: "month", selectedDate: "2024-02-29", todayKey: "2026-12-20", events: [], nowMinutes: 600 }));
has(leapMonthHtml, 'data-date="2024-02-29"', "leap day cell");
has(leapMonthHtml, 'class="cal-month-label">Februar<', "leap month label");
has(leapMonthHtml, 'class="cal-year-label">2024<', "leap year label");
assertEq(countOf(leapMonthHtml, 'class="cal-month-cell'), 35, "leap February cells");
has(leapMonthHtml, 'class="cal-month-cell is-selected" role="button" tabindex="0" data-cal-action="select-date" data-date="2024-02-29"', "leap day selected");
var augMonthHtml = calRenderRootContent(baseState({ view: "month", selectedDate: "2026-08-15", todayKey: "2026-12-20", events: [], nowMinutes: 600 }));
assertEq(countOf(augMonthHtml, 'class="cal-month-cell'), 42, "six-week month has 42 cells");
has(augMonthHtml, 'class="cal-month-cell is-selected" role="button" tabindex="0" data-cal-action="select-date" data-date="2026-08-15"', "august selected cell");

/* ── Renderers: Detail, delete, series dialogs ── */
var detailMathe = calRenderRootContent(baseState({ detailKey: "e:ev-1" }));
has(detailMathe, 'data-cal-sheet="detail"', "detail sheet");
has(detailMathe, 'aria-modal="true"', "detail modal semantics");
has(detailMathe, '<h2 class="cal-sheet-title" id="cal-detail-title">Mathematik</h2>', "detail title");
has(detailMathe, "20. Dezember 2026 · 09:45–11:15", "detail when text");
has(detailMathe, "Raum 1.01", "detail location");
has(detailMathe, "Persönlicher Kalender", "detail calendar");
has(detailMathe, "Unterricht", "detail category");
has(detailMathe, "Organisator", "detail organizer label");
has(detailMathe, "Max Mustermann", "detail organizer value");
has(detailMathe, "Ersteller", "detail creator label");
has(detailMathe, "Erstellt am", "detail created label");
has(detailMathe, "01.12.2026 10:00", "detail created timestamp formatted in German");
has(detailMathe, "1 Erinnerung", "detail alarms");
has(detailMathe, "Teilnehmer (4)", "detail participants heading");
has(detailMathe, "Zugesagt", "detail participant accepted");
has(detailMathe, "Abgesagt", "detail participant declined");
has(detailMathe, "Vielleicht", "detail participant tentative");
has(detailMathe, "Beschreibung", "detail description heading");
has(detailMathe, "Quadratische Funktionen wiederholen.", "detail description text");
has(detailMathe, 'data-cal-action="edit-event"', "detail edit button for non-recurring");
has(detailMathe, 'data-cal-action="duplicate-event"', "detail duplicate button");
has(detailMathe, 'data-cal-action="ask-delete"', "detail delete button");
lacks(detailMathe, 'data-cal-action="choose-edit-series"', "no series chooser for non-recurring");

var detailAg = calRenderRootContent(baseState({ detailKey: "e:ev-4" }));
has(detailAg, 'data-cal-action="choose-edit-series"', "recurring edit opens series chooser");
lacks(detailAg, 'data-cal-action="edit-event"', "recurring event does not directly edit");
has(detailAg, "Wiederkehrender Termin", "recurring detail metadata");
has(detailAg, "Serie", "recurring badge");
var seriesHtml = calRenderRootContent(baseState({ detailKey: "e:ev-4", seriesDialog: { kind: "edit", eventKey: "e:ev-4" } }));
has(seriesHtml, 'class="cal-series-box"', "series choice box");
has(seriesHtml, 'data-cal-action="edit-series" data-series="single"', "edit single occurrence");
has(seriesHtml, 'data-cal-action="edit-series" data-series="ongoing"', "edit following occurrences");
has(seriesHtml, 'data-cal-action="edit-series" data-series="series"', "edit whole series");
has(seriesHtml, "Nur dieser Termin", "single label");
has(seriesHtml, "Dieser und alle folgenden", "ongoing label");
has(seriesHtml, "Alle Termine", "series label");

var deleteAg = calRenderRootContent(baseState({ detailKey: "e:ev-4", deleteKey: "e:ev-4" }));
has(deleteAg, 'data-cal-sheet="delete"', "delete sheet");
has(deleteAg, "Termin löschen?", "delete heading");
has(deleteAg, "Dieser Termin ist Teil einer Serie.", "recurring delete hint");
has(deleteAg, 'data-cal-action="confirm-delete" data-series="single"', "delete single option");
has(deleteAg, 'data-cal-action="confirm-delete" data-series="series"', "delete series option");
has(deleteAg, "Dieser Schritt kann nicht rückgängig gemacht werden.", "delete warning");
var deleteSingle = calRenderRootContent(baseState({ deleteKey: "e:ev-1" }));
has(deleteSingle, 'data-cal-action="confirm-delete" data-event-key="e:ev-1"', "single delete confirm");
lacks(deleteSingle, 'data-cal-action="confirm-delete" data-series=', "no series choice for normal event");
lacks(deleteSingle, "Nur dieser Termin", "no series labels for normal event");
var deleteBusy = calRenderRootContent(baseState({ deleteKey: "e:ev-1", deleting: true, deleteError: "IServ hat das Löschen abgelehnt." }));
has(deleteBusy, "Wird gelöscht…", "deleting button text");
has(deleteBusy, "disabled", "delete buttons disabled while running");
has(deleteBusy, "IServ hat das Löschen abgelehnt.", "delete error shown");
var deleteEsc = calRenderRootContent(baseState({ deleteKey: "e:ev-1", deleteError: "<b>Fehler</b>" }));
has(deleteEsc, "&lt;b&gt;Fehler&lt;/b&gt;", "delete error escaped");
lacks(deleteEsc, "<b>Fehler</b>", "no raw html in delete error");

var detailPlugin = calRenderRootContent(baseState({ detailKey: "p:holiday-1" }));
has(detailPlugin, "Plugin-Termin", "plugin badge");
has(detailPlugin, "Feiertage", "plugin calendar label");
has(detailPlugin, "Hinweis", "plugin display field label");
has(detailPlugin, "Kein Unterricht", "plugin display field text");
has(detailPlugin, "schreibgeschützt", "plugin read-only note");
lacks(detailPlugin, 'data-cal-action="edit-event"', "plugin not editable");
lacks(detailPlugin, 'data-cal-action="duplicate-event"', "plugin not duplicable");
lacks(detailPlugin, 'data-cal-action="ask-delete"', "plugin not deletable");

var detailSimple = calRenderRootContent(baseState({ detailKey: "e:ev-5" }));
has(detailSimple, "keine Bearbeitungsrechte", "read-only note for missing permissions");
lacks(detailSimple, 'data-cal-action="edit-event"', "simple not editable");
lacks(detailSimple, 'data-cal-action="ask-delete"', "simple not deletable");
var detailPhysik = calRenderRootContent(baseState({ detailKey: "e:ev-2" }));
has(detailPhysik, 'data-cal-action="edit-event"', "physik editable");
has(detailPhysik, 'data-cal-action="duplicate-event"', "physik duplicable");
lacks(detailPhysik, 'data-cal-action="ask-delete"', "physik not deletable");

var detailLong = calRenderRootContent(baseState({ detailKey: "e:ev-6" }));
has(detailLong, 'class="cal-detail-description"', "long description container");
has(detailLong, "Zeile fünf schließt die Beschreibung ab.", "long description complete in detail");
var detailHtml = calRenderRootContent(baseState({ detailKey: "e:ev-8" }));
has(detailHtml, "Zeile 1", "html description first line");
has(detailHtml, "Zeile 2 &amp; mehr", "html description escaped ampersand");
lacks(detailHtml, "<script", "html description script removed");
var detailXss = calRenderRootContent(baseState({ detailKey: "e:ev-9" }));
has(detailXss, "&lt;img src=x onerror=&quot;alert(1)&quot;&gt;", "xss title escaped in detail");
has(detailXss, "&quot; onmouseover=&quot;alert(2)", "xss location escaped in detail");
has(detailXss, "&amp; Sonderzeichen", "xss description escaped in detail");
has(detailXss, "&lt;b&gt;Kat&lt;/b&gt;", "xss category escaped in detail");
lacks(detailXss, "<img src=x", "no raw xss tag in detail");
lacks(detailXss, "<b>Kat</b>", "no raw category html in detail");

/* ── Renderers: Create sheet + validation ── */
var defaultFields = calDefaultCreateFields({
    selectedDate: "2026-12-20",
    calendars: [{ id: "cal-select", label: "Kurse", isHome: false }, { id: "cal-home", label: "Persönlicher Kalender", isHome: true }]
});
assertEq(defaultFields.subject, "", "default subject empty");
assertEq(defaultFields.calendar, "cal-home", "default calendar prefers home");
assertEq(defaultFields.startDate, "2026-12-20", "default start date is selected date");
assertEq(defaultFields.endDate, "2026-12-20", "default end date is selected date");
assertEq(defaultFields.startTime, "09:00", "default start time");
assertEq(defaultFields.endTime, "10:00", "default end time");
assertEq(defaultFields.allDay, false, "default all-day false");
assertEq(calDefaultCreateFields({ selectedDate: "2026-12-20", calendars: [{ id: "cal-select", label: "Kurse", isHome: false }] }).calendar, "cal-select", "fallback to first calendar without home flag");
assertEq(calDefaultCreateFields({ selectedDate: "2026-12-20", calendars: [] }).calendar, "", "empty calendars produce empty id");

var createHtml = calRenderRootContent(baseState({
    createOpen: true,
    create: { fields: defaultFields, errors: {}, serverError: "", busy: false }
}));
has(createHtml, 'data-cal-sheet="create"', "create sheet");
has(createHtml, "data-cal-create-form", "create form");
has(createHtml, 'id="cal-create-subject"', "subject field");
has(createHtml, 'id="cal-create-calendar"', "calendar field");
has(createHtml, 'id="cal-create-start-date"', "start date field");
has(createHtml, 'id="cal-create-start-time"', "start time field");
has(createHtml, 'id="cal-create-end-date"', "end date field");
has(createHtml, 'id="cal-create-end-time"', "end time field");
has(createHtml, 'id="cal-create-allday"', "all-day switch");
has(createHtml, 'value="cal-home" selected', "home calendar preselected");
has(createHtml, 'data-cal-action="submit-create"', "create submit button");
has(createHtml, 'data-cal-action="advanced-create"', "advanced create button");
has(createHtml, "Mehr Optionen: Ort, Beschreibung, Teilnehmer, Wiederholung", "advanced options hint");
has(createHtml, "Der Termin wird direkt in IServ erstellt.", "create real-backend hint");
has(createHtml, "Ganztägig", "all-day label");
lacks(createHtml, 'class="cal-field is-invalid"', "no invalid styling initially");
lacks(createHtml, "cal-form-alert", "no error initially");

var errFields = { subject: "   ", calendar: "cal-home", startDate: "2026-12-20", startTime: "25:00", endDate: "2026-12-19", endTime: "10:00", allDay: false };
var errs = calValidateCreateFields(errFields);
assertEq(errs.subject, "Bitte gib einen Betreff ein.", "empty subject message");
assertEq(errs.startTime, "Bitte gib eine Startzeit an.", "invalid start time message");
assertEq(errs.endDate, "Das Ende darf nicht vor dem Beginn liegen.", "end before start message");
assertEq(calValidateCreateFields({}).subject, "Bitte gib einen Betreff ein.", "missing subject message");
assertEq(calValidateCreateFields({}).calendar, "Bitte wähle einen Kalender.", "missing calendar message");
assertEq(calValidateCreateFields({}).startDate, "Bitte wähle ein Startdatum.", "missing start date message");
assertEq(calValidateCreateFields({}).endDate, "Bitte wähle ein Enddatum.", "missing end date message");
assertEq(calValidateCreateFields({}).startTime, "Bitte gib eine Startzeit an.", "missing start time message");
assertEq(calValidateCreateFields({}).endTime, "Bitte gib eine Endzeit an.", "missing end time message");
assertEq(Object.keys(calValidateCreateFields({})).length, 6, "all six fields reported missing");
assertEq(Object.keys(calValidateCreateFields({ subject: "Test", calendar: "cal-home", startDate: "2026-12-20", startTime: "09:00", endDate: "2026-12-20", endTime: "10:00", allDay: false })).length, 0, "valid timed event passes");
assertEq(Object.keys(calValidateCreateFields({ subject: "Ferien", calendar: "cal-home", startDate: "2026-12-21", startTime: "", endDate: "2026-12-23", endTime: "", allDay: true })).length, 0, "valid multi-day all-day event passes");
assertEq(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-23", startTime: "", endDate: "2026-12-21", endTime: "", allDay: true }).endDate, "Das Ende darf nicht vor dem Beginn liegen.", "all-day end before start");
var sameTime = calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-20", startTime: "10:00", endDate: "2026-12-20", endTime: "10:00", allDay: false });
assertEq(sameTime.endTime, "Das Ende muss nach dem Beginn liegen.", "same-day zero-length timed event rejected");
var earlierEnd = calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-20", startTime: "10:00", endDate: "2026-12-20", endTime: "09:00", allDay: false });
assertEq(earlierEnd.endTime, "Das Ende muss nach dem Beginn liegen.", "same-day earlier end time rejected");
assertEq(Object.keys(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-22", startTime: "23:00", endDate: "2026-12-23", endTime: "01:30", allDay: false })).length, 0, "cross-day earlier clock end allowed");
assertEq(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-02-30", startTime: "09:00", endDate: "2026-12-20", endTime: "10:00", allDay: false }).startDate, "Bitte wähle ein Startdatum.", "invalid calendar date rejected");
assertEq(Object.keys(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2024-02-29", startTime: "09:00", endDate: "2024-02-29", endTime: "10:00", allDay: false })).length, 0, "leap day input valid");
assertEq(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-20", startTime: "9:00", endDate: "2026-12-20", endTime: "10:00", allDay: false }).startTime, undefined, "single-digit hour accepted like HTML time input");
assertEq(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-20", startTime: "09:0", endDate: "2026-12-20", endTime: "10:00", allDay: false }).startTime, "Bitte gib eine Startzeit an.", "malformed time rejected");
assertEq(calValidateCreateFields({ subject: "X", calendar: "cal-home", startDate: "2026-12-20", startTime: "09:60", endDate: "2026-12-20", endTime: "10:00", allDay: false }).startTime, "Bitte gib eine Startzeit an.", "minute 60 rejected");

var createErrJson = {
    subject: "Bitte gib einen Betreff ein.",
    calendar: "Bitte wähle einen Kalender.",
    startDate: "Bitte wähle ein Startdatum.",
    startTime: "Bitte gib eine Startzeit an.",
    endDate: "Das Ende darf nicht vor dem Beginn liegen.",
    endTime: "Das Ende muss nach dem Beginn liegen."
};
var createErrHtml = calRenderRootContent(baseState({
    createOpen: true,
    create: {
        fields: { subject: "<b>X</b>", calendar: "cal-missing", startDate: "2026-12-20", startTime: "09:00", endDate: "2026-12-19", endTime: "08:00", allDay: false },
        errors: createErrJson,
        serverError: "<i>Serverfehler</i>",
        busy: false
    }
}));
has(createErrHtml, 'value="&lt;b&gt;X&lt;/b&gt;"', "create field value escaped");
has(createErrHtml, "Bitte gib einen Betreff ein.", "subject inline error");
has(createErrHtml, "Bitte wähle einen Kalender.", "calendar inline error");
has(createErrHtml, "Bitte wähle ein Startdatum.", "start date inline error");
has(createErrHtml, "Bitte gib eine Startzeit an.", "start time inline error");
has(createErrHtml, "Das Ende darf nicht vor dem Beginn liegen.", "end date inline error");
has(createErrHtml, "Das Ende muss nach dem Beginn liegen.", "end time inline error");
has(createErrHtml, "&lt;i&gt;Serverfehler&lt;/i&gt;", "server error escaped");
lacks(createErrHtml, "<i>Serverfehler</i>", "no raw server html");
has(createErrHtml, 'class="cal-field is-invalid"', "invalid field styling");
assertEq(countOf(createErrHtml, 'aria-invalid="true"'), 6, "all invalid fields marked for accessibility");

var createBusyHtml = calRenderRootContent(baseState({
    createOpen: true,
    create: { fields: defaultFields, errors: {}, serverError: "", busy: true }
}));
has(createBusyHtml, 'data-cal-action="submit-create" disabled>Wird erstellt…</button>', "busy submit button");
has(createBusyHtml, 'data-cal-action="advanced-create" disabled', "busy disables advanced button");
has(createBusyHtml, 'data-cal-action="close-overlay" disabled>Abbrechen</button>', "busy disables cancel button");
has(createBusyHtml, 'data-autofocus disabled>×</button>', "busy disables sheet close button");

var createAllDayFields = { subject: "Ferien", calendar: "cal-home", startDate: "2026-12-21", startTime: "09:00", endDate: "2026-12-23", endTime: "10:00", allDay: true };
var createAllDayHtml = calRenderRootContent(baseState({
    createOpen: true,
    create: { fields: createAllDayFields, errors: {}, serverError: "", busy: false }
}));
assertEq(countOf(createAllDayHtml, 'data-cal-time-field style="display:none"'), 2, "all-day hides both time fields");
has(createAllDayHtml, 'id="cal-create-allday" data-cal-field="allDay" type="checkbox" checked', "all-day checkbox checked");

var noOverlayHtml = calRenderRootContent(baseState());
lacks(noOverlayHtml, "cal-sheet-layer", "no overlay layer by default");
lacks(noOverlayHtml, "cal-form-alert", "no alert by default");

/* ── Escaping, routes and misc helpers ── */
assertEq(calEscapeHtml("<a href=\"x\">&'</a>"), "&lt;a href=&quot;x&quot;&gt;&amp;&#39;&lt;/a&gt;", "html escape all special characters");
assertEq(calEscapeHtml(null), "", "escape null");
var stripped = calStripHtml("<ul><li>A</li><li>B</li></ul><p>C</p>");
has(stripped, "• A", "html list converted to bullet");
has(stripped, "• B", "second list item converted");
has(stripped, "C", "paragraph text kept");
assertEq(calStripHtml(""), "", "strip empty html");
assertEq(calNormalizePathname("/ISERV/Calendar///"), "/iserv/calendar", "path normalized lowercase without trailing slashes");
assertEq(calIsCalendarIndexPath("/iserv/calendar/"), true, "JS index path trailing slash");
assertEq(calIsCalendarFormPath("/iserv/calendar/edit"), true, "JS edit path");
assertEq(calIsCalendarFormPath("/iserv/calendar/create"), true, "JS create path");
assertEq(calIsCalendarRoutePath("/iserv/calendar"), true, "JS route index");
assertEq(calIsCalendarRoutePath("/iserv/calendar/delete"), false, "JS route delete rejected");
assertEq(calIsCalendarRoutePath("/iserv/calendar2"), false, "JS route lookalike rejected");
assertEq(calIsCalendarRoutePath("/iserv/login"), false, "JS route login rejected");
assertEq(calHashString("abc"), calHashString("abc"), "hash deterministic");
assert(calHashString("abc") !== calHashString("abd"), "hash distinguishes input");
assertEq(calEventPills({ cancelled: false, recurring: false, plugin: null, category: "", participants: [] }, 2), "", "no pills without metadata");
var pillsTrim = calEventPills({ cancelled: true, recurring: true, plugin: "x", category: "Kat", participants: [{}, {}] }, 2);
assertEq(countOf(pillsTrim, "cal-card-pill"), 2, "pills limited to requested max");
assertEq(calDaySummaryText([], false), "Keine Termine", "summary empty");
assertEq(calDaySummaryText([{ allDay: true }, { allDay: false }], true), "Heute · 2 Termine · 1 ganztägig", "summary with all-day and today prefix");
assertEq(calDaySummaryText([{ allDay: true }], false), "1 Termin · 1 ganztägig", "summary singular");

assertEq(calDaySegment(mathe, "2026-12-20").startMin, 585, "mathe segment start minutes");
assertEq(calDaySegment(mathe, "2026-12-20").endMin, 675, "mathe segment end minutes");
assertEq(calDaySegment(projekt, "2026-12-21"), null, "all-day event has no timed segment");

console.log("JS_TEST_OK calendar");
""".trimIndent()
    }

    @Test
    fun `pure calendar javascript passes fixture date validation render and safety checks`() {
        runNodeWithFixtures(behaviorNodeJs())
    }
}
