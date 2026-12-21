package com.monkee.iservplan.calendar

/**
 * Pure JavaScript helpers and HTML renderers for Calendar 2.0.
 *
 * This segment has no DOM, window or network access. It is embedded into the WebView script and is
 * also executed directly in Node by `CalendarSkinScriptBehaviorTest` against offline fixtures.
 * Markers CAL_PURE_START / CAL_PURE_END delimit the testable unit.
 */
object CalendarJsCore {

    private val JS_PART1: String = """
/* CAL_PURE_START */
var CAL_PALETTE = ['lime', 'pink', 'blue', 'violet', 'orange', 'green', 'cyan'];
var CAL_MONTHS = ['Januar', 'Februar', 'März', 'April', 'Mai', 'Juni', 'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'];
var CAL_MONTHS_SHORT = ['Jan.', 'Feb.', 'März', 'Apr.', 'Mai', 'Juni', 'Juli', 'Aug.', 'Sept.', 'Okt.', 'Nov.', 'Dez.'];
var CAL_WEEKDAYS_LONG = ['Sonntag', 'Montag', 'Dienstag', 'Mittwoch', 'Donnerstag', 'Freitag', 'Samstag'];
var CAL_WEEKDAYS_SHORT = ['So', 'Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa'];
var CAL_WEEK_START = 1;

function calPad2(n) {
    n = Number(n);
    return (n < 10 ? '0' : '') + n;
}

function calDateKey(d) {
    return d.getFullYear() + '-' + calPad2(d.getMonth() + 1) + '-' + calPad2(d.getDate());
}

function calIsValidDateKey(key) {
    if (typeof key !== 'string' || !/^\d{4}-\d{2}-\d{2}${'$'}/.test(key)) return false;
    var p = key.split('-');
    var y = parseInt(p[0], 10), m = parseInt(p[1], 10), d = parseInt(p[2], 10);
    if (y < 1900 || y > 2200 || m < 1 || m > 12 || d < 1) return false;
    var probe = new Date(y, m - 1, d, 12, 0, 0, 0);
    return probe.getFullYear() === y && probe.getMonth() === m - 1 && probe.getDate() === d;
}

function calParseDateKey(key) {
    if (typeof key !== 'string') return null;
    var p = key.split('-');
    if (p.length !== 3) return null;
    var y = parseInt(p[0], 10), m = parseInt(p[1], 10), d = parseInt(p[2], 10);
    if (!y || !m || !d) return null;
    return new Date(y, m - 1, d, 12, 0, 0, 0);
}

function calStartOfDay(d) {
    return new Date(d.getFullYear(), d.getMonth(), d.getDate(), 0, 0, 0, 0);
}

function calAddDays(d, amount) {
    var out = new Date(d.getFullYear(), d.getMonth(), d.getDate(), 12, 0, 0, 0);
    out.setDate(out.getDate() + amount);
    return out;
}

function calAddDaysKey(key, amount) {
    var d = calParseDateKey(key);
    if (!d) return key;
    return calDateKey(calAddDays(d, amount));
}

function calDaysInMonth(year, monthIndex) {
    return new Date(year, monthIndex + 1, 0, 12, 0, 0, 0).getDate();
}

function calStartOfWeek(key) {
    var d = calParseDateKey(key);
    if (!d) return key;
    var day = d.getDay();
    var diff = day === 0 ? -6 : (CAL_WEEK_START - day);
    return calDateKey(calAddDays(d, diff));
}

function calEndOfWeek(key) {
    return calAddDaysKey(calStartOfWeek(key), 6);
}

function calBuildWeekKeys(selectedKey) {
    var start = calStartOfWeek(selectedKey);
    var out = [];
    for (var i = 0; i < 7; i++) out.push(calAddDaysKey(start, i));
    return out;
}

function calBuildDateStrip(selectedKey, before, after) {
    var out = [];
    for (var i = -before; i <= after; i++) out.push(calAddDaysKey(selectedKey, i));
    return out;
}

function calBuildMonthGrid(year, monthIndex) {
    var first = new Date(year, monthIndex, 1, 12, 0, 0, 0);
    var last = new Date(year, monthIndex + 1, 0, 12, 0, 0, 0);
    var cursor = calParseDateKey(calStartOfWeek(calDateKey(first)));
    var endKey = calEndOfWeek(calDateKey(last));
    var weeks = [];
    var guard = 0;
    while (guard < 8) {
        guard++;
        var week = [];
        for (var i = 0; i < 7; i++) {
            week.push(calDateKey(cursor));
            cursor = calAddDays(cursor, 1);
        }
        weeks.push(week);
        if (calDateKey(calAddDays(cursor, -1)) >= endKey) break;
    }
    return weeks;
}

function calShiftDateKey(key, view, delta) {
    var d = calParseDateKey(key);
    if (!d) return key;
    if (view === 'day') return calAddDaysKey(key, delta);
    if (view === 'week') return calAddDaysKey(key, delta * 7);
    var target = new Date(d.getFullYear(), d.getMonth() + delta, 1, 12, 0, 0, 0);
    var day = Math.min(d.getDate(), calDaysInMonth(target.getFullYear(), target.getMonth()));
    return calDateKey(new Date(target.getFullYear(), target.getMonth(), day, 12, 0, 0, 0));
}

function calWeekdayLong(key) {
    var d = calParseDateKey(key);
    return d ? CAL_WEEKDAYS_LONG[d.getDay()] : '';
}

function calWeekdayShort(key) {
    var d = calParseDateKey(key);
    return d ? CAL_WEEKDAYS_SHORT[d.getDay()] : '';
}

function calFormatLongDate(key) {
    var d = calParseDateKey(key);
    if (!d) return '';
    return d.getDate() + '. ' + CAL_MONTHS[d.getMonth()] + ' ' + d.getFullYear();
}

function calFormatShortDate(key) {
    var d = calParseDateKey(key);
    if (!d) return '';
    return calPad2(d.getDate()) + '.' + calPad2(d.getMonth() + 1) + '.' + d.getFullYear();
}

function calFormatMonthYear(key) {
    var d = calParseDateKey(key);
    if (!d) return '';
    return CAL_MONTHS[d.getMonth()] + ' ' + d.getFullYear();
}

function calFormatWeekRange(startKey, endKey) {
    var a = calParseDateKey(startKey), b = calParseDateKey(endKey);
    if (!a || !b) return '';
    if (a.getFullYear() === b.getFullYear() && a.getMonth() === b.getMonth()) {
        return a.getDate() + '.–' + b.getDate() + '. ' + CAL_MONTHS[a.getMonth()] + ' ' + a.getFullYear();
    }
    if (a.getFullYear() === b.getFullYear()) {
        return a.getDate() + '. ' + CAL_MONTHS_SHORT[a.getMonth()] + ' – ' + b.getDate() + '. ' + CAL_MONTHS_SHORT[b.getMonth()] + ' ' + a.getFullYear();
    }
    return a.getDate() + '. ' + CAL_MONTHS_SHORT[a.getMonth()] + ' ' + a.getFullYear() + ' – ' + b.getDate() + '. ' + CAL_MONTHS_SHORT[b.getMonth()] + ' ' + b.getFullYear();
}

function calFormatClock(d) {
    if (!d || isNaN(d.getTime())) return '';
    return calPad2(d.getHours()) + ':' + calPad2(d.getMinutes());
}

function calParseTimeToMinutes(value) {
    if (typeof value !== 'string' || !/^\d{1,2}:\d{2}${'$'}/.test(value)) return null;
    var p = value.split(':');
    var h = parseInt(p[0], 10), m = parseInt(p[1], 10);
    if (h < 0 || h > 23 || m < 0 || m > 59) return null;
    return h * 60 + m;
}

function calMinutesToClock(mins) {
    if (mins == null || isNaN(mins)) return '';
    mins = Math.round(Number(mins));
    if (mins >= 1440) return '24:00';
    if (mins < 0) mins = 0;
    return calPad2(Math.floor(mins / 60)) + ':' + calPad2(mins % 60);
}

function calEscapeHtml(value) {
    return String(value == null ? '' : value)
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;')
        .replace(/"/g, '&quot;')
        .replace(/'/g, '&#39;');
}

function calStripHtml(html) {
    if (!html) return '';
    var s = String(html);
    s = s.replace(/<script[\s\S]*?<\/script>/gi, ' ');
    s = s.replace(/<style[\s\S]*?<\/style>/gi, ' ');
    s = s.replace(/<br\s*\/?>/gi, '\n');
    s = s.replace(/<\/(p|div|li|tr|h[1-6])>/gi, '\n');
    s = s.replace(/<li[^>]*>/gi, '• ');
    s = s.replace(/<[^>]+>/g, '');
    s = s.replace(/&nbsp;/gi, ' ')
        .replace(/&amp;/gi, '&')
        .replace(/&lt;/gi, '<')
        .replace(/&gt;/gi, '>')
        .replace(/&quot;/gi, '"')
        .replace(/&#39;|&apos;/gi, "'");
    s = s.replace(/[ \t]+\n/g, '\n').replace(/\n{3,}/g, '\n\n');
    return s.trim();
}

function calHashString(str) {
    var h = 2166136261;
    var s = String(str || '');
    for (var i = 0; i < s.length; i++) {
        h ^= s.charCodeAt(i);
        h = Math.imul ? Math.imul(h, 16777619) : ((h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24));
    }
    return h >>> 0;
}

function calColorForEvent(ev) {
    var seed = String((ev && (ev.category || '')) || '') + '|' + String((ev && ev.title) || '') + '|' + String((ev && ev.calendarId) || '');
    return CAL_PALETTE[calHashString(seed) % CAL_PALETTE.length];
}

function calIsCancelledStatus(status) {
    return /cancel|abgesagt|entfallen/i.test(String(status || ''));
}

function calParticipantName(p) {
    if (p == null) return 'Teilnehmer';
    if (typeof p === 'string') return p;
    if (typeof p !== 'object') return String(p);
    if (typeof p.name === 'string' && p.name.trim()) return p.name.trim();
    if (typeof p.displayName === 'string' && p.displayName.trim()) return p.displayName.trim();
    if (typeof p.display_name === 'string' && p.display_name.trim()) return p.display_name.trim();
    if (typeof p.label === 'string' && p.label.trim()) return p.label.trim();
    if (typeof p.email === 'string' && p.email.trim()) return p.email.trim();
    if (typeof p.mail === 'string' && p.mail.trim()) return p.mail.trim();
    if (typeof p.text === 'string' && p.text.trim()) return p.text.trim();
    var joined = [p.firstName || p.first_name || '', p.lastName || p.last_name || ''].join(' ').trim();
    return joined || 'Teilnehmer';
}

function calParticipantStatus(p) {
    if (p == null || typeof p !== 'object') return { label: 'Offen', cls: 'is-open' };
    var raw = String(p.partstat || p.status || p.state || p.response || '').toUpperCase();
    if (raw.indexOf('ACCEPT') !== -1 || raw === 'YES') return { label: 'Zugesagt', cls: 'is-accepted' };
    if (raw.indexOf('DECLINE') !== -1 || raw === 'NO') return { label: 'Abgesagt', cls: 'is-declined' };
    if (raw.indexOf('TENTATIVE') !== -1) return { label: 'Vielleicht', cls: 'is-tentative' };
    if (raw.indexOf('NEEDS') !== -1 || raw.indexOf('PENDING') !== -1) return { label: 'Offen', cls: 'is-open' };
    return { label: raw ? raw.slice(0, 14) : 'Offen', cls: 'is-open' };
}

function calNormalizeParticipants(raw) {
    if (!Array.isArray(raw)) return [];
    var out = [];
    for (var i = 0; i < raw.length; i++) {
        var p = raw[i];
        var st = calParticipantStatus(p);
        out.push({ name: calParticipantName(p), status: st.label, statusClass: st.cls });
    }
    return out;
}

function calIsoAllDayLastKey(startKey, endIso) {
    var endKey = String(endIso || '').slice(0, 10);
    if (!calIsValidDateKey(endKey) || endKey < startKey) return startKey;
    if (endKey > startKey && /T00:00:00/.test(String(endIso || ''))) {
        return calAddDaysKey(endKey, -1);
    }
    return endKey;
}

function calNormalizeApiEvent(raw, calendarId, calendarLabel, source, seq) {
    if (!raw || typeof raw !== 'object') return null;
    var allDay = raw.allDay === true;
    var title = String(raw.title == null ? '' : raw.title).replace(/\s+/g, ' ').trim() || 'Ohne Titel';
    var startObj = null, endObj = null, startKey = '', endKey = '', lastDayKey = '';
    if (allDay) {
        startKey = String(raw.start || '').slice(0, 10);
        if (!calIsValidDateKey(startKey)) return null;
        lastDayKey = calIsoAllDayLastKey(startKey, raw.end);
        endKey = lastDayKey;
        startObj = calStartOfDay(calParseDateKey(startKey));
        endObj = calStartOfDay(calParseDateKey(calAddDaysKey(lastDayKey, 1)));
    } else {
        startObj = raw.start ? new Date(raw.start) : null;
        if (!startObj || isNaN(startObj.getTime())) return null;
        endObj = raw.end ? new Date(raw.end) : null;
        if (!endObj || isNaN(endObj.getTime()) || endObj.getTime() <= startObj.getTime()) {
            endObj = new Date(startObj.getTime() + 30 * 60000);
        }
        startKey = calDateKey(startObj);
        endKey = calDateKey(endObj);
        if (endObj.getHours() === 0 && endObj.getMinutes() === 0 && endKey > startKey) {
            lastDayKey = calAddDaysKey(endKey, -1);
        } else {
            lastDayKey = endKey;
        }
        if (lastDayKey < startKey) lastDayKey = startKey;
    }
    var desc = (typeof raw.description === 'string' && raw.description.trim())
        ? raw.description.replace(/\r\n/g, '\n').trim()
        : calStripHtml(raw.descriptionHtml || '');
    var category = String(raw.category || '').trim();
    var location = String(raw.location || '').trim();
    if (!location && raw.locationHtml) location = calStripHtml(raw.locationHtml);
    var participants = calNormalizeParticipants(raw.participantsWithStatus);
    var rawId = raw.id || raw.uid || (calendarId + ':' + startKey + ':' + title + ':' + seq);
    var ev = {
        key: 'e:' + String(rawId),
        id: rawId,
        uid: raw.uid || '',
        hash: raw.hash || '',
        recurrenceId: raw.recurrenceId || null,
        kind: 'event',
        plugin: null,
        title: title,
        startISO: raw.start || '',
        endISO: raw.end || '',
        start: startObj,
        end: endObj,
        startKey: startKey,
        endKey: endKey,
        lastDayKey: lastDayKey,
        allDay: allDay,
        recurring: raw.recurring === true,
        editable: raw.editable === true,
        deletable: raw.deletable === true,
        isOrganizer: raw.isOrganizer === true,
        hasOrganizer: raw.organizer != null && raw.organizer !== '',
        isParticipant: raw.isParticipant === true || (raw.currentUserPartstat != null && raw.currentUserPartstat !== ''),
        calendarId: calendarId || raw.calendarId || '',
        calendarLabel: calendarLabel || raw.calendarLabel || 'Kalender',
        category: category,
        location: location,
        description: desc,
        descriptionHtml: raw.descriptionHtml || '',
        organizer: typeof raw.organizer === 'string' ? raw.organizer : '',
        creator: typeof raw.creator === 'string' ? raw.creator : '',
        createdAt: typeof raw.createdAt === 'string' ? raw.createdAt : '',
        status: typeof raw.status === 'string' ? raw.status : '',
        cancelled: calIsCancelledStatus(raw.status),
        timezone: raw.timezone || '',
        whenText: raw.when || '',
        participants: participants,
        alarms: Array.isArray(raw.alarms) ? raw.alarms : [],
        displayFields: [],
        subscription: !!(source && source.subscription)
    };
    ev.color = calColorForEvent(ev);
    return ev;
}

function calNormalizePluginEvent(raw, pluginId, source, seq) {
    if (!raw || typeof raw !== 'object') return null;
    var allDay = raw.allDay === true;
    var title = String(raw.title == null ? '' : raw.title).replace(/\s+/g, ' ').trim() || 'Ohne Titel';
    var startObj = null, endObj = null, startKey = '', endKey = '', lastDayKey = '';
    if (allDay) {
        startKey = String(raw.start || '').slice(0, 10);
        if (!calIsValidDateKey(startKey)) return null;
        lastDayKey = calIsoAllDayLastKey(startKey, raw.end);
        endKey = lastDayKey;
        startObj = calStartOfDay(calParseDateKey(startKey));
        endObj = calStartOfDay(calParseDateKey(calAddDaysKey(lastDayKey, 1)));
    } else {
        startObj = raw.start ? new Date(raw.start) : null;
        if (!startObj || isNaN(startObj.getTime())) return null;
        endObj = raw.end ? new Date(raw.end) : null;
        if (!endObj || isNaN(endObj.getTime()) || endObj.getTime() <= startObj.getTime()) {
            endObj = new Date(startObj.getTime() + 30 * 60000);
        }
        startKey = calDateKey(startObj);
        endKey = calDateKey(endObj);
        lastDayKey = (endObj.getHours() === 0 && endObj.getMinutes() === 0 && endKey > startKey) ? calAddDaysKey(endKey, -1) : endKey;
        if (lastDayKey < startKey) lastDayKey = startKey;
    }
    var fields = [];
    if (Array.isArray(raw.displayFields)) {
        for (var i = 0; i < raw.displayFields.length; i++) {
            var f = raw.displayFields[i] || {};
            fields.push({ label: String(f.label || 'Info'), text: String(f.text || '') });
        }
    }
    var pid = raw.plugin || pluginId || 'plugin';
    var rawId = raw.id || (pid + ':' + startKey + ':' + title + ':' + seq);
    var ev = {
        key: 'p:' + String(rawId),
        id: rawId,
        uid: '',
        hash: '',
        recurrenceId: null,
        kind: 'plugin',
        plugin: pid,
        title: title,
        startISO: raw.start || '',
        endISO: raw.end || '',
        start: startObj,
        end: endObj,
        startKey: startKey,
        endKey: endKey,
        lastDayKey: lastDayKey,
        allDay: allDay,
        recurring: false,
        editable: false,
        deletable: false,
        isOrganizer: false,
        hasOrganizer: false,
        isParticipant: false,
        calendarId: pluginId || pid,
        calendarLabel: (source && source.label) ? source.label : String(pluginId || pid),
        category: '',
        location: '',
        description: '',
        descriptionHtml: '',
        organizer: '',
        creator: '',
        createdAt: '',
        status: '',
        cancelled: false,
        timezone: '',
        whenText: '',
        participants: [],
        alarms: [],
        displayFields: fields,
        subscription: false
    };
    ev.color = calColorForEvent(ev);
    return ev;
}

function calNormalizeEvents(multi, opts) {
    opts = opts || {};
    var sources = Array.isArray(opts.sources) ? opts.sources : [];
    var sourceById = {};
    for (var s = 0; s < sources.length; s++) {
        if (sources[s] && sources[s].id != null) sourceById[String(sources[s].id)] = sources[s];
    }
    var labels = opts.calendarLabels || {};
    var activeCal = Array.isArray(opts.activeCalendarIds) ? opts.activeCalendarIds : null;
    var events = [];
    var seq = 0;
    var multiObj = multi && typeof multi === 'object' ? multi : {};
    var calIds = Object.keys(multiObj);
    for (var c = 0; c < calIds.length; c++) {
        var calId = calIds[c];
        if (activeCal && activeCal.indexOf(calId) === -1) continue;
        var arr = multiObj[calId];
        if (!Array.isArray(arr)) continue;
        var src = sourceById[calId] || {};
        var label = labels[calId] || src.label || 'Kalender';
        for (var i = 0; i < arr.length; i++) {
            var ev = calNormalizeApiEvent(arr[i], calId, label, src, seq++);
            if (ev) events.push(ev);
        }
    }
    var groups = Array.isArray(opts.pluginEvents) ? opts.pluginEvents : [];
    for (var g = 0; g < groups.length; g++) {
        var group = groups[g] || {};
        var pluginId = group.plugin || group.id || '';
        var pArr = Array.isArray(group.events) ? group.events : (Array.isArray(group) ? group : []);
        var pSrc = sourceById[pluginId] || {};
        for (var j = 0; j < pArr.length; j++) {
            var pev = calNormalizePluginEvent(pArr[j], pluginId, pSrc, seq++);
            if (pev) events.push(pev);
        }
    }
    events.sort(function (a, b) {
        if (a.allDay !== b.allDay) return a.allDay ? -1 : 1;
        var diff = a.start.getTime() - b.start.getTime();
        if (diff !== 0) return diff;
        return String(a.title).localeCompare(String(b.title), 'de');
    });
    return events;
}

function calEventOccursOnDay(ev, key) {
    if (!ev || !key) return false;
    if (ev.allDay) {
        return key >= ev.startKey && key <= ev.lastDayKey;
    }
    var d = calParseDateKey(key);
    if (!d) return false;
    var from = calStartOfDay(d);
    var to = new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1, 0, 0, 0, 0);
    return ev.start.getTime() < to.getTime() && ev.end.getTime() > from.getTime();
}

function calEventsOnDay(events, key) {
    var out = [];
    if (!Array.isArray(events)) return out;
    for (var i = 0; i < events.length; i++) {
        if (calEventOccursOnDay(events[i], key)) out.push(events[i]);
    }
    out.sort(function (a, b) {
        if (a.allDay !== b.allDay) return a.allDay ? -1 : 1;
        var diff = a.start.getTime() - b.start.getTime();
        if (diff !== 0) return diff;
        return String(a.title).localeCompare(String(b.title), 'de');
    });
    return out;
}

function calDaySegment(ev, key) {
    if (!ev || ev.allDay) return null;
    var d = calParseDateKey(key);
    if (!d) return null;
    var from = calStartOfDay(d);
    var to = new Date(d.getFullYear(), d.getMonth(), d.getDate() + 1, 0, 0, 0, 0);
    var s = Math.max(ev.start.getTime(), from.getTime());
    var e = Math.min(ev.end.getTime(), to.getTime());
    if (e <= s) return null;
    var startMin = (s - from.getTime()) / 60000;
    var endMin = (e - from.getTime()) / 60000;
    return {
        startMin: startMin,
        endMin: endMin,
        startText: calMinutesToClock(startMin),
        endText: calMinutesToClock(endMin)
    };
}

function calTimedSegmentsOnDay(events, key) {
    var out = [];
    if (!Array.isArray(events)) return out;
    for (var i = 0; i < events.length; i++) {
        var ev = events[i];
        if (!ev || ev.allDay) continue;
        var seg = calDaySegment(ev, key);
        if (!seg) continue;
        if (seg.endMin - seg.startMin < 1) continue;
        out.push({ ev: ev, startMin: seg.startMin, endMin: seg.endMin, startText: seg.startText, endText: seg.endText });
    }
    out.sort(function (a, b) {
        if (a.startMin !== b.startMin) return a.startMin - b.startMin;
        if (a.endMin !== b.endMin) return b.endMin - a.endMin;
        return String(a.ev.title).localeCompare(String(b.ev.title), 'de');
    });
    return out;
}

function calLayoutSegments(segments) {
    var sorted = (Array.isArray(segments) ? segments : []).slice().sort(function (a, b) {
        if (a.startMin !== b.startMin) return a.startMin - b.startMin;
        if (a.endMin !== b.endMin) return b.endMin - a.endMin;
        return String(a.ev && a.ev.title).localeCompare(String(b.ev && b.ev.title), 'de');
    });
    var clusters = [];
    var current = null;
    var clusterEnd = -Infinity;
    for (var i = 0; i < sorted.length; i++) {
        var seg = sorted[i];
        if (!current || seg.startMin >= clusterEnd) {
            current = { items: [] };
            clusters.push(current);
            clusterEnd = seg.startMin;
        }
        var copy = {
            ev: seg.ev,
            startMin: seg.startMin,
            endMin: seg.endMin,
            startText: seg.startText,
            endText: seg.endText,
            lane: 0,
            laneCount: 1
        };
        current.items.push(copy);
        if (copy.endMin > clusterEnd) clusterEnd = copy.endMin;
    }
    for (var c = 0; c < clusters.length; c++) {
        var items = clusters[c].items;
        var laneEnds = [];
        for (var k = 0; k < items.length; k++) {
            var item = items[k];
            var lane = -1;
            for (var l = 0; l < laneEnds.length; l++) {
                if (laneEnds[l] <= item.startMin) {
                    lane = l;
                    break;
                }
            }
            if (lane < 0) {
                lane = laneEnds.length;
                laneEnds.push(0);
            }
            laneEnds[lane] = item.endMin;
            item.lane = lane;
        }
        for (var m = 0; m < items.length; m++) items[m].laneCount = Math.max(1, laneEnds.length);
    }
    var out = [];
    for (var cc = 0; cc < clusters.length; cc++) {
        for (var ii = 0; ii < clusters[cc].items.length; ii++) out.push(clusters[cc].items[ii]);
    }
    return out;
}

function calBuildDayGapRows(dayEvents, key) {
    var timed = [];
    for (var i = 0; i < (dayEvents || []).length; i++) {
        var ev = dayEvents[i];
        if (!ev || ev.allDay) continue;
        var seg = calDaySegment(ev, key);
        if (seg) timed.push({ ev: ev, seg: seg });
    }
    timed.sort(function (a, b) {
        if (a.seg.startMin !== b.seg.startMin) return a.seg.startMin - b.seg.startMin;
        return a.seg.endMin - b.seg.endMin;
    });
    var rows = [];
    var lastEnd = -1;
    for (var t = 0; t < timed.length; t++) {
        var item = timed[t];
        if (lastEnd >= 0 && item.seg.startMin - lastEnd >= 60) {
            rows.push({
                type: 'gap',
                fromMin: lastEnd,
                toMin: item.seg.startMin,
                minutes: Math.round(item.seg.startMin - lastEnd),
                fromText: calMinutesToClock(lastEnd),
                toText: calMinutesToClock(item.seg.startMin)
            });
        }
        rows.push({ type: 'event', ev: item.ev, seg: item.seg });
        if (item.seg.endMin > lastEnd) lastEnd = item.seg.endMin;
    }
    return rows;
}

function calWeekHourRange(events, weekKeys) {
    var startHour = 7;
    var endHour = 19;
    var minMin = null, maxMin = null;
    for (var d = 0; d < (weekKeys || []).length; d++) {
        var segs = calTimedSegmentsOnDay(events, weekKeys[d]);
        for (var i = 0; i < segs.length; i++) {
            if (minMin === null || segs[i].startMin < minMin) minMin = segs[i].startMin;
            if (maxMin === null || segs[i].endMin > maxMin) maxMin = segs[i].endMin;
        }
    }
    if (minMin !== null && minMin < startHour * 60) startHour = Math.max(0, Math.floor(minMin / 60));
    if (maxMin !== null && maxMin > endHour * 60) endHour = Math.min(24, Math.ceil(maxMin / 60));
    if (endHour <= startHour) endHour = Math.min(24, startHour + 1);
    return { startHour: startHour, endHour: endHour, hours: endHour - startHour };
}

function calFormatDuration(minutes) {
    minutes = Math.max(0, Math.round(Number(minutes) || 0));
    var h = Math.floor(minutes / 60);
    var m = minutes % 60;
    if (h > 0 && m > 0) return h + ' Std. ' + calPad2(m) + ' Min.';
    if (h > 0) return h + ' Std.';
    return m + ' Min.';
}

function calFormatEventTimeShort(ev) {
    if (!ev) return '';
    if (ev.allDay) return 'Ganztägig';
    if (ev.startKey === ev.endKey) return calFormatClock(ev.start) + '–' + calFormatClock(ev.end);
    return calFormatShortDate(ev.startKey) + ' ' + calFormatClock(ev.start) + ' – ' + calFormatShortDate(ev.endKey) + ' ' + calFormatClock(ev.end);
}

function calFormatEventWhen(ev) {
    if (!ev) return '';
    if (ev.allDay) {
        if (ev.startKey === ev.lastDayKey) return calFormatLongDate(ev.startKey) + ' · Ganztägig';
        return calFormatLongDate(ev.startKey) + ' – ' + calFormatLongDate(ev.lastDayKey) + ' · Ganztägig';
    }
    if (ev.startKey === ev.endKey) {
        return calFormatLongDate(ev.startKey) + ' · ' + calFormatClock(ev.start) + '–' + calFormatClock(ev.end);
    }
            return calFormatLongDate(ev.startKey) + ' ' + calFormatClock(ev.start) + ' – ' + calFormatLongDate(ev.endKey) + ' ' + calFormatClock(ev.end);
}

function calDaySummaryText(dayEvents, isToday) {
    var count = (dayEvents || []).length;
    var allDayCount = 0;
    for (var i = 0; i < (dayEvents || []).length; i++) {
        if (dayEvents[i] && dayEvents[i].allDay) allDayCount++;
    }
    var text;
    if (count === 0) {
        text = 'Keine Termine';
    } else {
        text = count + (count === 1 ? ' Termin' : ' Termine');
        if (allDayCount > 0) text += ' · ' + allDayCount + ' ganztägig';
    }
    return (isToday ? 'Heute · ' : '') + text;
}

function calEventPills(ev, limit) {
    var pills = [];
    if (ev.cancelled) pills.push('<span class="cal-card-pill">Abgesagt</span>');
    if (ev.recurring) pills.push('<span class="cal-card-pill">Serie</span>');
    if (ev.plugin) pills.push('<span class="cal-card-pill">Plugin</span>');
    if (ev.category && !ev.cancelled) pills.push('<span class="cal-card-pill">' + calEscapeHtml(ev.category) + '</span>');
    if (ev.participants && ev.participants.length > 0) {
        pills.push('<span class="cal-card-pill">' + ev.participants.length + ' Teiln.</span>');
    }
    var max = limit || 2;
    if (pills.length > max) pills = pills.slice(0, max);
    return pills.join('');
}

function calRenderLoading() {
    return '<div class="cal-skeleton" aria-label="Kalender wird geladen">' +
        '<div class="cal-skel cal-skel-title"></div>' +
        '<div class="cal-skel cal-skel-sub"></div>' +
        '<div class="cal-skel cal-skel-card"></div>' +
        '<div class="cal-skel cal-skel-card"></div>' +
        '<div class="cal-skel cal-skel-card"></div>' +
        '</div>';
}

function calRenderError(message) {
    return '<div class="cal-error" role="alert">' +
        '<div class="cal-empty-icon">!</div>' +
        '<h2 class="cal-error-title">Kalender konnte nicht geladen werden</h2>' +
        '<p class="cal-error-text">' + calEscapeHtml(message || 'Die IServ-Kalenderdaten sind gerade nicht erreichbar. Bitte versuche es erneut.') + '</p>' +
        '<div class="cal-error-actions">' +
        '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="retry">Erneut versuchen</button>' +
        '<button type="button" class="cal-btn cal-btn-ghost" data-cal-action="show-original">Original IServ anzeigen</button>' +
        '</div></div>';
}

function calRenderEmpty(title, text, showToday) {
    return '<div class="cal-empty">' +
        '<div class="cal-empty-icon" aria-hidden="true">+</div>' +
        '<h2 class="cal-empty-title">' + calEscapeHtml(title) + '</h2>' +
        '<p class="cal-empty-text">' + calEscapeHtml(text) + '</p>' +
        '<div class="cal-empty-actions">' +
        '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="open-create">Neuer Termin</button>' +
        (showToday ? '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="today">Zu heute</button>' : '') +
        '</div></div>';
}

function calRenderErrorBanner(state) {
    if (!state.error || !state.loaded) return '';
    return '<div class="cal-error-banner" role="alert"><span>' + calEscapeHtml(state.error) + '</span>' +
        '<button type="button" data-cal-action="retry">Erneut</button></div>';
}

function calRenderTopbar(state) {
    var selectedKey = state.selectedDate;
    var view = state.view;
    var d = calParseDateKey(selectedKey);
    var monthLabel = d ? CAL_MONTHS[d.getMonth()] : '';
    var yearLabel = d ? String(d.getFullYear()) : '';
    var prevLabel = view === 'day' ? 'Vorheriger Tag' : (view === 'week' ? 'Vorherige Woche' : 'Vorheriger Monat');
    var nextLabel = view === 'day' ? 'Nächster Tag' : (view === 'week' ? 'Nächste Woche' : 'Nächster Monat');
    var loadingBar = state.loading ? '<div class="cal-refresh-bar"><span></span></div>' : '';
    return '<div class="cal-topbar" role="banner">' +
        '<div class="cal-brand-row">' +
        '<div class="cal-month-nav">' +
        '<button type="button" class="cal-nav-btn" data-cal-action="prev-period" aria-label="' + prevLabel + '">‹</button>' +
        '<button type="button" class="cal-period-label" data-cal-action="today" aria-label="' + calEscapeHtml(calFormatMonthYear(selectedKey)) + ', zu heute springen">' +
        '<span class="cal-month-label">' + calEscapeHtml(monthLabel) + '</span>' +
        '<span class="cal-year-label">' + calEscapeHtml(yearLabel) + '</span>' +
        '</button>' +
        '<button type="button" class="cal-nav-btn" data-cal-action="next-period" aria-label="' + nextLabel + '">›</button>' +
        '</div>' +
        '<div class="cal-top-actions">' +
        '<button type="button" class="cal-today-btn" data-cal-action="today">Heute</button>' +
        '<button type="button" class="cal-add-btn" data-cal-action="open-create">+ Termin</button>' +
        '</div>' +
        '</div>' +
        '<div class="cal-view-switch" role="tablist" aria-label="Kalenderansicht">' +
        '<button type="button" role="tab" class="cal-view-btn" aria-selected="' + (view === 'day' ? 'true' : 'false') + '" data-cal-action="set-view" data-view="day">Tag</button>' +
        '<button type="button" role="tab" class="cal-view-btn" aria-selected="' + (view === 'week' ? 'true' : 'false') + '" data-cal-action="set-view" data-view="week">Woche</button>' +
        '<button type="button" role="tab" class="cal-view-btn" aria-selected="' + (view === 'month' ? 'true' : 'false') + '" data-cal-action="set-view" data-view="month">Monat</button>' +
        '</div>' + loadingBar + '</div>';
}

function calRenderDayCard(ev, seg) {
    var cls = 'cal-card cal-c-' + ev.color + (ev.cancelled ? ' cal-card--cancelled' : '');
    var timeText = seg ? (seg.startText + '–' + seg.endText) : calFormatEventTimeShort(ev);
    var locationHtml = '';
    if (ev.location) {
        locationHtml = '<span class="cal-card-loc"><span>Ort</span><strong>' + calEscapeHtml(ev.location) + '</strong></span>';
    }
    return '<button type="button" class="' + cls + '" data-cal-action="open-event" data-event-key="' + calEscapeHtml(ev.key) + '" aria-label="' + calEscapeHtml(ev.title + ', ' + calFormatEventWhen(ev)) + '">' +
        '<div class="cal-card-top">' +
        '<span class="cal-card-title">' + calEscapeHtml(ev.title) + '</span>' +
        locationHtml +
        '</div>' +
        '<div class="cal-card-bottom">' +
        '<span class="cal-card-meta">' + calEventPills(ev, 2) + '</span>' +
        '<span class="cal-card-time">' + calEscapeHtml(timeText) + '</span>' +
        '</div></button>';
}

"""

    private val JS_PART2: String = """
function calRenderDayView(state) {
    var events = Array.isArray(state.events) ? state.events : [];
    var selectedKey = state.selectedDate;
    var todayKey = state.todayKey;
    var isToday = selectedKey === todayKey;
    var stripKeys = calBuildDateStrip(selectedKey, 3, 10);
    var tiles = '';
    for (var i = 0; i < stripKeys.length; i++) {
        var key = stripKeys[i];
        var dayEvents = calEventsOnDay(events, key);
        var bars = '';
        var seen = {};
        var colors = [];
        for (var e = 0; e < dayEvents.length && colors.length < 3; e++) {
            var col = dayEvents[e].color || 'blue';
            colors.push(col);
        }
        for (var b = 0; b < colors.length; b++) {
            bars += '<span class="cal-tile-bar cal-c-' + colors[b] + '"></span>';
        }
        var sel = key === selectedKey;
        tiles += '<button type="button" class="cal-day-tile' + (sel ? ' is-selected' : '') + (key === todayKey ? ' is-today' : '') + '" data-cal-action="select-date" data-date="' + key + '" aria-label="' + calEscapeHtml(calWeekdayLong(key) + ', ' + calFormatLongDate(key) + ', ' + dayEvents.length + (dayEvents.length === 1 ? ' Termin' : ' Termine')) + '"' + (sel ? ' aria-current="date"' : '') + '>' +
            '<span class="cal-tile-weekday">' + calWeekdayShort(key) + '</span>' +
            '<span class="cal-tile-num">' + calParseDateKey(key).getDate() + '</span>' +
            '<span class="cal-tile-bars" aria-hidden="true">' + bars + '</span>' +
            '</button>';
    }
    var dayEvents = calEventsOnDay(events, selectedKey);
    var allDayEvents = [], timedEvents = [];
    for (var d = 0; d < dayEvents.length; d++) {
        if (dayEvents[d].allDay) allDayEvents.push(dayEvents[d]);
        else timedEvents.push(dayEvents[d]);
    }
    var html = '<section class="cal-day-view" aria-label="Tagesansicht">' +
        '<div class="cal-day-strip-wrap"><div class="cal-day-strip" data-cal-strip role="group" aria-label="Datum auswählen">' + tiles + '</div></div>' +
        '<div class="cal-day-head">' +
        '<h1 class="cal-day-name">' + calEscapeHtml(calWeekdayLong(selectedKey)) + '</h1>' +
        '<div class="cal-day-full-date">' + calEscapeHtml(calFormatLongDate(selectedKey)) + '</div>' +
        '<div class="cal-day-summary">' + calEscapeHtml(calDaySummaryText(dayEvents, isToday)) + '</div>' +
        '</div>' +
        calRenderErrorBanner(state);

    if (state.loading && !state.loaded) {
        html += calRenderLoading();
        html += '</section>';
        return html;
    }
    if (state.error && !state.loaded) {
        html += calRenderError(state.error);
        html += '</section>';
        return html;
    }
    if (dayEvents.length === 0) {
        html += calRenderEmpty('Keine Termine', 'An diesem Tag ist nichts geplant. Leg einen neuen Termin an oder wähle ein anderes Datum.', !isToday);
        html += '</section>';
        return html;
    }
    if (allDayEvents.length > 0) {
        html += '<section class="cal-allday" aria-label="Ganztägige Termine"><div class="cal-section-label">Ganztägig</div><div class="cal-allday-list">';
        for (var a = 0; a < allDayEvents.length; a++) {
            var aev = allDayEvents[a];
            var meta = [];
            if (aev.calendarLabel) meta.push(aev.calendarLabel);
            if (aev.location) meta.push(aev.location);
            if (aev.plugin) meta.push('Plugin');
            html += '<button type="button" class="cal-allday-card cal-c-' + aev.color + (aev.cancelled ? ' cal-card--cancelled' : '') + '" data-cal-action="open-event" data-event-key="' + calEscapeHtml(aev.key) + '" aria-label="' + calEscapeHtml(aev.title + ', ' + calFormatEventWhen(aev)) + '">' +
                '<span class="cal-allday-stripe" aria-hidden="true"></span>' +
                '<span class="cal-allday-main"><span class="cal-allday-title">' + calEscapeHtml(aev.title) + '</span>' +
                (meta.length ? '<span class="cal-allday-meta">' + calEscapeHtml(meta.join(' · ')) + '</span>' : '') +
                '</span>' +
                '<span class="cal-allday-chip">' + (aev.cancelled ? 'Abgesagt' : 'Ganztägig') + '</span>' +
                '</button>';
        }
        html += '</div></section>';
    }
    html += '<section class="cal-timeline" aria-label="Zeitlicher Ablauf"><div class="cal-section-label cal-timeline-head">Tagesablauf</div>';
    if (timedEvents.length === 0) {
        html += '<div class="cal-detail-note">Nur ganztägige Termine an diesem Tag.</div>';
    } else {
        var rows = calBuildDayGapRows(dayEvents, selectedKey);
        for (var r = 0; r < rows.length; r++) {
            var row = rows[r];
            if (row.type === 'gap') {
                html += '<div class="cal-gap-row" aria-hidden="true">' +
                    '<div class="cal-gap-time">' + row.fromText + '</div>' +
                    '<div class="cal-rail-col"></div>' +
                    '<div class="cal-gap-pill">' + calFormatDuration(row.minutes) + ' frei</div>' +
                    '</div>';
            } else {
                html += '<div class="cal-tl-row">' +
                    '<div class="cal-time-col"><span class="cal-time-start">' + row.seg.startText + '</span><span class="cal-time-end">' + row.seg.endText + '</span></div>' +
                    '<div class="cal-rail-col" aria-hidden="true"><span class="cal-rail-dot"></span></div>' +
                    calRenderDayCard(row.ev, row.seg) +
                    '</div>';
            }
        }
    }
    html += '</section></section>';
    return html;
}

function calRenderWeekView(state) {
    var events = Array.isArray(state.events) ? state.events : [];
    var selectedKey = state.selectedDate;
    var todayKey = state.todayKey;
    var weekKeys = calBuildWeekKeys(selectedKey);
    var weekStart = weekKeys[0], weekEnd = weekKeys[6];
    var html = '<section class="cal-week" aria-label="Wochenansicht">' +
        '<div class="cal-week-range">' + calEscapeHtml(calFormatWeekRange(weekStart, weekEnd)) + '</div>' +
        calRenderErrorBanner(state);

    if (state.loading && !state.loaded) {
        html += calRenderLoading();
        html += '</section>';
        return html;
    }
    if (state.error && !state.loaded) {
        html += calRenderError(state.error);
        html += '</section>';
        return html;
    }
    if (!state.loading && events.length === 0) {
        html += '<div class="cal-month-hint"><span>Keine Termine in dieser Woche.</span>' +
            '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="open-create">Neuer Termin</button></div>';
    }

    var heads = '<div class="cal-week-days">';
    for (var d = 0; d < weekKeys.length; d++) {
        var key = weekKeys[d];
        var dayDots = calEventsOnDay(events, key).length;
        heads += '<button type="button" class="cal-week-day-head' + (key === selectedKey ? ' is-selected' : '') + (key === todayKey ? ' is-today' : '') + '" data-cal-action="select-date" data-date="' + key + '" aria-label="' + calEscapeHtml(calWeekdayLong(key) + ', ' + calFormatLongDate(key) + ', ' + dayDots + (dayDots === 1 ? ' Termin' : ' Termine')) + '">' +
            '<span class="cal-week-dayname">' + calWeekdayShort(key) + '</span>' +
            '<span class="cal-week-daynum">' + calParseDateKey(key).getDate() + '</span>' +
            (dayDots > 0 ? '<span class="cal-week-daydot" aria-hidden="true"></span>' : '') +
            '</button>';
    }
    heads += '</div>';

    var colHeads = '<div class="cal-week-row cal-week-colhead-row">' +
        '<div class="cal-week-gutter cal-week-corner" aria-hidden="true"></div>' +
        '<div class="cal-week-colheads">';
    for (var ch = 0; ch < weekKeys.length; ch++) {
        var chey = weekKeys[ch];
        colHeads += '<button type="button" class="cal-week-colhead' + (chey === selectedKey ? ' is-selected' : '') + (chey === todayKey ? ' is-today' : '') + '" data-cal-action="select-date" data-date="' + chey + '" aria-label="' + calEscapeHtml(calWeekdayLong(chey) + ', ' + calFormatLongDate(chey)) + '">' +
            '<span>' + calWeekdayShort(chey) + '</span><b>' + calParseDateKey(chey).getDate() + '</b></button>';
    }
    colHeads += '</div></div>';

    var allDayCells = '';
    for (var ad = 0; ad < weekKeys.length; ad++) {
        var akey = weekKeys[ad];
        var aEvents = calEventsOnDay(events, akey).filter(function (e) { return e.allDay; });
        allDayCells += '<div class="cal-week-allday-col' + ((akey === todayKey && aEvents.length > 0) ? ' is-today' : '') + '">';
        for (var ai = 0; ai < aEvents.length; ai++) {
            var aev = aEvents[ai];
            allDayCells += '<button type="button" class="cal-week-allday-item cal-c-' + aev.color + (aev.cancelled ? ' cal-card--cancelled' : '') + '" data-cal-action="open-event" data-event-key="' + calEscapeHtml(aev.key) + '" aria-label="' + calEscapeHtml(aev.title + ', ' + calFormatEventWhen(aev)) + '">' + calEscapeHtml(aev.title) + '</button>';
        }
        allDayCells += '</div>';
    }
    var allDayRow = '<div class="cal-week-row cal-week-allday cal-week-allday-row">' +
        '<div class="cal-week-gutter cal-week-allday-label">Ganztägig</div>' +
        '<div class="cal-week-allday-cols">' + allDayCells + '</div>' +
        '</div>';

    var hourRange = calWeekHourRange(events, weekKeys);
    var hourHeight = 54;
    var gridHeight = hourRange.hours * hourHeight;
    var pxPerMin = hourHeight / 60;
    var gutter = '<div class="cal-week-gutter cal-week-hour-gutter" style="height:' + gridHeight + 'px">';
    for (var h = hourRange.startHour; h < hourRange.endHour; h++) {
        var top = (h - hourRange.startHour) * hourHeight;
        gutter += '<span class="cal-hour-label" style="top:' + Math.max(8, top) + 'px">' + calPad2(h) + ':00</span>';
    }
    gutter += '</div>';

    var cols = '';
    var hasAnyTimed = false;
    for (var c = 0; c < weekKeys.length; c++) {
        var ckey = weekKeys[c];
        var daySegs = calTimedSegmentsOnDay(events, ckey);
        if (daySegs.length) hasAnyTimed = true;
        var laidOut = calLayoutSegments(daySegs);
        cols += '<div class="cal-week-col' + (ckey === todayKey ? ' is-today' : '') + (ckey === selectedKey ? ' is-selected' : '') + '" data-week-day="' + ckey + '">';
        for (var s = 0; s < laidOut.length; s++) {
            var seg = laidOut[s];
            var rangeStartMin = hourRange.startHour * 60;
            var topPx = (seg.startMin - rangeStartMin) * pxPerMin;
            var rawHeight = (seg.endMin - seg.startMin) * pxPerMin;
            var heightPx = Math.max(24, rawHeight);
            if (topPx < 0) topPx = 0;
            if (topPx + heightPx > gridHeight) topPx = Math.max(0, gridHeight - heightPx);
            var widthPct = 100 / seg.laneCount;
            var leftPct = seg.lane * widthPct;
            var evCls = 'cal-week-event cal-c-' + seg.ev.color + (seg.ev.cancelled ? ' cal-card--cancelled' : '');
            cols += '<button type="button" class="' + evCls + '" data-cal-action="open-event" data-event-key="' + calEscapeHtml(seg.ev.key) + '" style="top:' + topPx.toFixed(1) + 'px;height:' + heightPx.toFixed(1) + 'px;left:calc(' + leftPct.toFixed(2) + '% + 2px);width:calc(' + widthPct.toFixed(2) + '% - 4px)" aria-label="' + calEscapeHtml(seg.ev.title + ', ' + seg.startText + ' bis ' + seg.endText) + '">' +
                '<span class="cal-week-event-time">' + seg.startText + '</span>' +
                '<span class="cal-week-event-title">' + calEscapeHtml(seg.ev.title) + '</span>' +
                '</button>';
        }
        cols += '</div>';
    }

    var nowLine = '';
    if (todayKey >= weekStart && todayKey <= weekEnd && state.nowMinutes != null) {
        var nowMin = Number(state.nowMinutes);
        if (nowMin >= hourRange.startHour * 60 && nowMin <= hourRange.endHour * 60) {
            var nowTop = (nowMin - hourRange.startHour * 60) * pxPerMin;
            nowLine = '<div class="cal-now-line" style="top:' + nowTop.toFixed(1) + 'px" aria-hidden="true"></div>';
        }
    }

    html += heads +
        '<div class="cal-week-scroll" data-cal-week-scroll data-cal-start-hour="' + hourRange.startHour + '">' +
        '<div class="cal-week-canvas" style="--cal-hour-h:' + hourHeight + 'px">' +
        colHeads +
        allDayRow +
        '<div class="cal-week-row cal-week-time-row">' +
        gutter +
        '<div class="cal-week-cols" style="height:' + gridHeight + 'px">' + cols + nowLine + '</div>' +
        '</div>' +
        '</div></div>';
    if (!hasAnyTimed && !state.loading) {
        html += '<div class="cal-detail-note" style="margin:12px 20px 0">Keine zeitgebundenen Termine in dieser Woche.</div>';
    }
    html += '</section>';
    return html;
}

function calRenderMonthView(state) {
    var events = Array.isArray(state.events) ? state.events : [];
    var selectedKey = state.selectedDate;
    var todayKey = state.todayKey;
    var selectedDate = calParseDateKey(selectedKey);
    if (!selectedDate) return '';
    var year = selectedDate.getFullYear();
    var monthIndex = selectedDate.getMonth();
    var weeks = calBuildMonthGrid(year, monthIndex);
    var html = '<section class="cal-month" aria-label="Monatsansicht">' + calRenderErrorBanner(state);
    if (state.loading && !state.loaded) {
        html += calRenderLoading();
        html += '</section>';
        return html;
    }
    if (state.error && !state.loaded) {
        html += calRenderError(state.error);
        html += '</section>';
        return html;
    }
    var weekdays = '<div class="cal-month-weekdays">';
    for (var wd = 1; wd <= 7; wd++) {
        weekdays += '<div class="cal-month-weekday">' + CAL_WEEKDAYS_SHORT[wd % 7] + '</div>';
    }
    weekdays += '</div>';
    var monthEventCount = 0;
    var grid = '<div class="cal-month-grid">';
    for (var w = 0; w < weeks.length; w++) {
        grid += '<div class="cal-month-week">';
        for (var d = 0; d < 7; d++) {
            var key = weeks[w][d];
            var kd = calParseDateKey(key);
            var dayEvents = calEventsOnDay(events, key);
            var inMonth = kd.getFullYear() === year && kd.getMonth() === monthIndex;
            if (inMonth) monthEventCount += dayEvents.length;
            var cls = 'cal-month-cell' + (inMonth ? '' : ' is-outside') + (key === todayKey ? ' is-today' : '') + (key === selectedKey ? ' is-selected' : '');
            grid += '<div class="' + cls + '" role="button" tabindex="0" data-cal-action="select-date" data-date="' + key + '" aria-label="' + calEscapeHtml(calWeekdayLong(key) + ', ' + calFormatLongDate(key) + ', ' + dayEvents.length + (dayEvents.length === 1 ? ' Termin' : ' Termine')) + '">' +
                '<span class="cal-month-daynum">' + kd.getDate() + '</span><div class="cal-month-events">';
            var maxPills = 3;
            for (var e = 0; e < dayEvents.length && e < maxPills; e++) {
                var ev = dayEvents[e];
                var timePrefix = '';
                if (!ev.allDay) {
                    var seg = calDaySegment(ev, key);
                    if (seg) timePrefix = seg.startText + ' ';
                }
                grid += '<button type="button" class="cal-month-pill cal-c-' + ev.color + (ev.allDay ? ' is-allday' : '') + (ev.cancelled ? ' cal-card--cancelled' : '') + '" data-cal-action="open-event" data-event-key="' + calEscapeHtml(ev.key) + '" aria-label="' + calEscapeHtml(ev.title + ', ' + calFormatEventWhen(ev)) + '">' +
                    '<span class="cal-month-pill-text">' + calEscapeHtml(timePrefix + ev.title) + '</span></button>';
            }
            if (dayEvents.length > maxPills) {
                var extraCount = dayEvents.length - maxPills;
                grid += '<span class="cal-month-more" aria-label="+' + extraCount + ' weitere Termine">+' + extraCount + '</span>';
            }
            grid += '</div></div>';
        }
        grid += '</div>';
    }
    grid += '</div>';
    if (!state.loading && monthEventCount === 0) {
        html += '<div class="cal-month-hint"><span>Keine Termine in diesem Monat.</span>' +
            '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="open-create">Neuer Termin</button></div>';
    }
    html += weekdays + grid + '</section>';
    return html;
}

"""

    private val JS_PART3: String = """
function calRenderDetailRows(ev) {
    var rows = [];
    function row(label, value) {
        if (value == null || value === '') return;
        rows.push('<div class="cal-detail-row"><div class="cal-detail-label">' + calEscapeHtml(label) + '</div><div class="cal-detail-value">' + calEscapeHtml(value) + '</div></div>');
    }
    row('Zeit', calFormatEventWhen(ev));
    row('Ort', ev.location);
    row('Kalender', ev.calendarLabel);
    row('Kategorie', ev.category);
    if (ev.plugin && ev.displayFields && ev.displayFields.length) {
        for (var i = 0; i < ev.displayFields.length; i++) {
            var f = ev.displayFields[i];
            if (f && f.text) row(f.label || 'Info', f.text);
        }
    }
    if (ev.organizer) row('Organisator', ev.organizer);
    if (ev.creator) row('Ersteller', ev.creator);
    if (ev.createdAt) row('Erstellt am', calFormatIsoDateTime(ev.createdAt));
    if (ev.alarms && ev.alarms.length > 0) {
        row('Erinnerungen', ev.alarms.length === 1 ? '1 Erinnerung' : ev.alarms.length + ' Erinnerungen');
    }
    if (ev.recurring) row('Wiederholung', 'Wiederkehrender Termin');
    if (ev.cancelled) row('Status', 'Abgesagt');
    return rows.join('');
}

function calRenderSeriesBox(state, ev) {
    var dialog = state.seriesDialog;
    if (!dialog || dialog.eventKey !== ev.key || dialog.kind !== 'edit') return '';
    return '<div class="cal-series-box" role="group" aria-label="Wiederkehrenden Termin bearbeiten">' +
        '<div class="cal-series-box-title">Wiederkehrender Termin</div>' +
        '<div class="cal-series-box-text">Dieser Termin ist Teil einer Serie. Welche Termine möchtest du bearbeiten?</div>' +
        '<div class="cal-series-options">' +
        '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="edit-series" data-series="single" data-event-key="' + calEscapeHtml(ev.key) + '">Nur dieser Termin</button>' +
        '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="edit-series" data-series="ongoing" data-event-key="' + calEscapeHtml(ev.key) + '">Dieser und alle folgenden</button>' +
        '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="edit-series" data-series="series" data-event-key="' + calEscapeHtml(ev.key) + '">Alle Termine</button>' +
        '<button type="button" class="cal-btn cal-btn-ghost" data-cal-action="cancel-series">Abbrechen</button>' +
        '</div></div>';
}

function calRenderDetailSheet(state) {
    if (!state.detailKey) return '';
    var events = Array.isArray(state.events) ? state.events : [];
    var ev = null;
    for (var i = 0; i < events.length; i++) {
        if (events[i].key === state.detailKey) { ev = events[i]; break; }
    }
    if (!ev) return '';
    var badges = '';
    if (ev.allDay) badges += '<span class="cal-badge">Ganztägig</span>';
    if (ev.recurring) badges += '<span class="cal-badge">Serie</span>';
    if (ev.cancelled) badges += '<span class="cal-badge is-alert">Abgesagt</span>';
    if (ev.plugin) badges += '<span class="cal-badge is-plugin">Plugin-Termin</span>';
    var attendeeHtml = '';
    if (ev.participants && ev.participants.length > 0) {
        attendeeHtml = '<div class="cal-detail-section"><div class="cal-detail-section-title">Teilnehmer (' + ev.participants.length + ')</div><div class="cal-attendee-list">';
        for (var p = 0; p < ev.participants.length; p++) {
            var part = ev.participants[p];
            attendeeHtml += '<div class="cal-attendee"><span class="cal-attendee-name">' + calEscapeHtml(part.name) + '</span>' +
                '<span class="cal-attendee-status ' + calEscapeHtml(part.statusClass) + '">' + calEscapeHtml(part.status) + '</span></div>';
        }
        attendeeHtml += '</div></div>';
    }
    var descHtml = '';
    if (ev.description) {
        descHtml = '<div class="cal-detail-section"><div class="cal-detail-section-title">Beschreibung</div>' +
            '<div class="cal-detail-description">' + calEscapeHtml(ev.description) + '</div></div>';
    }
    var actions = '';
    var note = '';
    if (ev.plugin) {
        note = '<div class="cal-detail-note">Dieser Termin stammt aus einem IServ-Plugin und ist hier schreibgeschützt.</div>';
    } else {
        if (ev.editable) {
            actions += '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="' + (ev.recurring ? 'choose-edit-series' : 'edit-event') + '" data-event-key="' + calEscapeHtml(ev.key) + '">Bearbeiten</button>';
            actions += '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="duplicate-event" data-event-key="' + calEscapeHtml(ev.key) + '">Duplizieren</button>';
        }
        if (ev.deletable) {
            actions += '<button type="button" class="cal-btn cal-btn-danger" data-cal-action="ask-delete" data-event-key="' + calEscapeHtml(ev.key) + '">Löschen</button>';
        }
        if (!ev.editable && !ev.deletable) {
            note = '<div class="cal-detail-note">Für diesen Termin hast du keine Bearbeitungsrechte.</div>';
        }
    }
    var sheet = '<div class="cal-sheet-layer" data-cal-layer>' +
        '<div class="cal-sheet-backdrop" data-cal-action="close-overlay"></div>' +
        '<section class="cal-sheet cal-detail" role="dialog" aria-modal="true" aria-labelledby="cal-detail-title" data-cal-sheet="detail">' +
        '<div class="cal-sheet-handle" aria-hidden="true"></div>' +
        '<div class="cal-sheet-head">' +
        '<div><div class="cal-sheet-kicker">Termin</div><h2 class="cal-sheet-title" id="cal-detail-title">' + calEscapeHtml(ev.title) + '</h2></div>' +
        '<button type="button" class="cal-sheet-close" data-cal-action="close-overlay" aria-label="Schließen" data-autofocus>×</button>' +
        '</div>' +
        '<div class="cal-detail-accent cal-c-' + ev.color + '"></div>' +
        (badges ? '<div class="cal-detail-badges">' + badges + '</div>' : '') +
        '<div class="cal-detail-grid">' + calRenderDetailRows(ev) + '</div>' +
        descHtml + attendeeHtml + note +
        (actions ? '<div class="cal-detail-actions">' + actions + '</div>' : '') +
        calRenderSeriesBox(state, ev) +
        '</section></div>';
    return sheet;
}

function calRenderDeleteSheet(state) {
    if (!state.deleteKey) return '';
    var events = Array.isArray(state.events) ? state.events : [];
    var ev = null;
    for (var i = 0; i < events.length; i++) {
        if (events[i].key === state.deleteKey) { ev = events[i]; break; }
    }
    if (!ev) return '';
    var deleting = state.deleting === true;
    var buttons = '';
    if (ev.recurring) {
        buttons += '<button type="button" class="cal-btn cal-btn-danger" data-cal-action="confirm-delete" data-series="single" data-event-key="' + calEscapeHtml(ev.key) + '"' + (deleting ? ' disabled' : '') + '>Nur dieser Termin</button>';
        buttons += '<button type="button" class="cal-btn cal-btn-danger" data-cal-action="confirm-delete" data-series="series" data-event-key="' + calEscapeHtml(ev.key) + '"' + (deleting ? ' disabled' : '') + '>Alle Termine</button>';
    } else {
        buttons += '<button type="button" class="cal-btn cal-btn-danger" data-cal-action="confirm-delete" data-event-key="' + calEscapeHtml(ev.key) + '"' + (deleting ? ' disabled' : '') + '>' + (deleting ? 'Wird gelöscht…' : 'Löschen') + '</button>';
    }
    buttons += '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="cancel-delete"' + (deleting ? ' disabled' : '') + '>Abbrechen</button>';
    var err = state.deleteError ? '<div class="cal-form-alert" role="alert" style="margin-top:12px">' + calEscapeHtml(state.deleteError) + '</div>' : '';
    return '<div class="cal-sheet-layer" data-cal-layer>' +
        '<div class="cal-sheet-backdrop" data-cal-action="cancel-delete"></div>' +
        '<section class="cal-sheet cal-confirm" role="alertdialog" aria-modal="true" aria-labelledby="cal-delete-title" data-cal-sheet="delete">' +
        '<div class="cal-sheet-handle" aria-hidden="true"></div>' +
        '<div class="cal-sheet-head"><div><div class="cal-sheet-kicker">Termin löschen</div><h2 class="cal-sheet-title" id="cal-delete-title">Termin löschen?</h2></div></div>' +
        '<p class="cal-confirm-text">Möchtest du „' + calEscapeHtml(ev.title) + '“ wirklich löschen?</p>' +
        (ev.recurring ? '<div class="cal-series-box-text" style="margin-top:8px">Dieser Termin ist Teil einer Serie. Wähle, was gelöscht werden soll.</div>' : '') +
        '<div class="cal-confirm-warning">Dieser Schritt kann nicht rückgängig gemacht werden.</div>' + err +
        '<div class="cal-confirm-actions">' + buttons + '</div>' +
        '</section></div>';
}

function calDefaultCreateFields(state) {
    var calendars = state.calendars || [];
    var calId = '';
    for (var i = 0; i < calendars.length; i++) {
        if (calendars[i].isHome) { calId = calendars[i].id; break; }
    }
    if (!calId && calendars.length) calId = calendars[0].id;
    return {
        subject: '',
        calendar: calId,
        startDate: state.selectedDate,
        startTime: '09:00',
        endDate: state.selectedDate,
        endTime: '10:00',
        allDay: false
    };
}

function calValidateCreateFields(fields) {
    var errors = {};
    fields = fields || {};
    var subject = String(fields.subject == null ? '' : fields.subject).trim();
    if (!subject) errors.subject = 'Bitte gib einen Betreff ein.';
    if (!fields.calendar) errors.calendar = 'Bitte wähle einen Kalender.';
    var startDateOk = calIsValidDateKey(fields.startDate);
    var endDateOk = calIsValidDateKey(fields.endDate);
    if (!startDateOk) errors.startDate = 'Bitte wähle ein Startdatum.';
    if (!endDateOk) errors.endDate = 'Bitte wähle ein Enddatum.';
    if (fields.allDay) {
        if (startDateOk && endDateOk && fields.endDate < fields.startDate) {
            errors.endDate = 'Das Ende darf nicht vor dem Beginn liegen.';
        }
    } else {
        var startMin = calParseTimeToMinutes(fields.startTime);
        var endMin = calParseTimeToMinutes(fields.endTime);
        if (startMin == null) errors.startTime = 'Bitte gib eine Startzeit an.';
        if (endMin == null) errors.endTime = 'Bitte gib eine Endzeit an.';
        if (startDateOk && endDateOk) {
            if (fields.endDate < fields.startDate) {
                errors.endDate = 'Das Ende darf nicht vor dem Beginn liegen.';
            } else if (startMin != null && endMin != null && fields.endDate === fields.startDate && endMin <= startMin) {
                errors.endTime = 'Das Ende muss nach dem Beginn liegen.';
            }
        }
    }
    return errors;
}

function calRenderCreateSheet(state) {
    if (!state.createOpen) return '';
    var create = state.create || {};
    var fields = create.fields || {};
    var errors = create.errors || {};
    var calendars = state.calendars || [];
    var busy = create.busy === true;
    var calOptions = '';
    for (var i = 0; i < calendars.length; i++) {
        var c = calendars[i];
        calOptions += '<option value="' + calEscapeHtml(c.id) + '"' + (String(c.id) === String(fields.calendar) ? ' selected' : '') + '>' + calEscapeHtml(c.label) + '</option>';
    }
    function fieldError(key) {
        if (!errors[key]) return '';
        return '<span class="cal-field-error" role="alert">' + calEscapeHtml(errors[key]) + '</span>';
    }
    function fieldCls(key, base) {
        return base + (errors[key] ? ' is-invalid' : '');
    }
    var allDay = fields.allDay === true;
    return '<div class="cal-sheet-layer" data-cal-layer>' +
        '<div class="cal-sheet-backdrop" data-cal-action="close-overlay"></div>' +
        '<section class="cal-sheet cal-create" role="dialog" aria-modal="true" aria-labelledby="cal-create-title" data-cal-sheet="create">' +
        '<div class="cal-sheet-handle" aria-hidden="true"></div>' +
        '<div class="cal-sheet-head">' +
        '<div><div class="cal-sheet-kicker">Kalender</div><h2 class="cal-sheet-title" id="cal-create-title">Neuer Termin</h2></div>' +
        '<button type="button" class="cal-sheet-close" data-cal-action="close-overlay" aria-label="Schließen" data-autofocus' + (busy ? ' disabled' : '') + '>×</button>' +
        '</div>' +
        '<form class="cal-create-form" data-cal-create-form novalidate>' +
        (create.serverError ? '<div class="cal-form-alert" role="alert">' + calEscapeHtml(create.serverError) + '</div>' : '') +
        '<div class="cal-field' + (errors.subject ? ' is-invalid' : '') + '">' +
        '<label for="cal-create-subject">Betreff *</label>' +
        '<input class="cal-input" id="cal-create-subject" data-cal-field="subject" type="text" maxlength="200" autocomplete="off" placeholder="z. B. Elternabend" value="' + calEscapeHtml(fields.subject || '') + '"' + (errors.subject ? ' aria-invalid="true"' : '') + '>' +
        fieldError('subject') + '</div>' +
        '<div class="cal-field' + (errors.calendar ? ' is-invalid' : '') + '">' +
        '<label for="cal-create-calendar">Kalender *</label>' +
        '<select class="cal-select" id="cal-create-calendar" data-cal-field="calendar"' + (errors.calendar ? ' aria-invalid="true"' : '') + '>' + calOptions + '</select>' +
        fieldError('calendar') + '</div>' +
        '<div class="cal-field' + (errors.startDate ? ' is-invalid' : '') + '">' +
        '<label for="cal-create-start-date">Beginn</label>' +
        '<div class="cal-field-row">' +
        '<div class="cal-field"><input class="cal-input" id="cal-create-start-date" data-cal-field="startDate" type="date" value="' + calEscapeHtml(fields.startDate || '') + '" aria-label="Startdatum"' + (errors.startDate ? ' aria-invalid="true"' : '') + '></div>' +
        '<div class="cal-field" data-cal-time-field' + (allDay ? ' style="display:none"' : '') + '><input class="cal-input" id="cal-create-start-time" data-cal-field="startTime" type="time" value="' + calEscapeHtml(fields.startTime || '') + '" aria-label="Startzeit"' + (errors.startTime ? ' aria-invalid="true"' : '') + '></div>' +
        '</div>' + fieldError('startDate') + fieldError('startTime') + '</div>' +
        '<div class="cal-field' + (errors.endDate || errors.endTime ? ' is-invalid' : '') + '">' +
        '<label for="cal-create-end-date">Ende</label>' +
        '<div class="cal-field-row">' +
        '<div class="cal-field"><input class="cal-input" id="cal-create-end-date" data-cal-field="endDate" type="date" value="' + calEscapeHtml(fields.endDate || '') + '" aria-label="Enddatum"' + (errors.endDate ? ' aria-invalid="true"' : '') + '></div>' +
        '<div class="cal-field" data-cal-time-field' + (allDay ? ' style="display:none"' : '') + '><input class="cal-input" id="cal-create-end-time" data-cal-field="endTime" type="time" value="' + calEscapeHtml(fields.endTime || '') + '" aria-label="Endzeit"' + (errors.endTime ? ' aria-invalid="true"' : '') + '></div>' +
        '</div>' + fieldError('endDate') + fieldError('endTime') + '</div>' +
        '<label class="cal-switch-row" for="cal-create-allday">' +
        '<span>Ganztägig</span>' +
        '<input class="cal-switch-input" id="cal-create-allday" data-cal-field="allDay" type="checkbox"' + (allDay ? ' checked' : '') + '>' +
        '<span class="cal-switch" aria-hidden="true"></span>' +
        '</label>' +
        '<div class="cal-create-actions">' +
        '<div class="cal-create-actions-row">' +
        '<button type="button" class="cal-btn cal-btn-secondary" data-cal-action="close-overlay"' + (busy ? ' disabled' : '') + '>Abbrechen</button>' +
        '<button type="button" class="cal-btn cal-btn-primary" data-cal-action="submit-create"' + (busy ? ' disabled' : '') + '>' + (busy ? 'Wird erstellt…' : 'Erstellen') + '</button>' +
        '</div>' +
        '<button type="button" class="cal-btn cal-btn-ghost cal-create-more" data-cal-action="advanced-create"' + (busy ? ' disabled' : '') + '>Mehr Optionen: Ort, Beschreibung, Teilnehmer, Wiederholung …</button>' +
        '<div class="cal-create-hint">Der Termin wird direkt in IServ erstellt. Mit „Mehr Optionen“ öffnet sich das vollständige IServ-Formular.</div>' +
        '</div></form></section></div>';
}

function calRenderOverlays(state) {
    var html = '';
    html += calRenderDetailSheet(state);
    html += calRenderDeleteSheet(state);
    html += calRenderCreateSheet(state);
    return html;
}

function calRenderRootContent(state) {
    var viewHtml = '';
    if (state.view === 'week') viewHtml = calRenderWeekView(state);
    else if (state.view === 'month') viewHtml = calRenderMonthView(state);
    else viewHtml = calRenderDayView(state);
    var toast = state.toast ? '<div class="cal-toast' + (state.toast.kind === 'error' ? ' is-error' : '') + '" id="surfskin-cal-toast" role="status" aria-live="polite">' + calEscapeHtml(state.toast.message) + '</div>' : '';
    return '<div class="cal-root-inner">' +
        calRenderTopbar(state) +
        '<div class="cal-scroll is-' + calEscapeHtml(state.view) + '" data-cal-scroll>' +
        viewHtml +
        '</div>' +
        calRenderOverlays(state) +
        toast +
        '</div>';
}

function calNormalizePathname(pathname) {
    var p = String(pathname || '').toLowerCase();
    while (p.length > 1 && p.charAt(p.length - 1) === '/') p = p.slice(0, -1);
    return p;
}

function calIsCalendarIndexPath(pathname) {
    return calNormalizePathname(pathname) === '/iserv/calendar';
}

function calIsCalendarFormPath(pathname) {
    var p = calNormalizePathname(pathname);
    return p === '/iserv/calendar/create' || p === '/iserv/calendar/edit';
}

function calIsCalendarRoutePath(pathname) {
    var p = calNormalizePathname(pathname);
    return p === '/iserv/calendar' || p === '/iserv/calendar/create' || p === '/iserv/calendar/edit';
}

function calFormatGermanDateTime(key, time) {
    var d = calParseDateKey(key);
    if (!d) return '';
    return calPad2(d.getDate()) + '.' + calPad2(d.getMonth() + 1) + '.' + d.getFullYear() + ' ' + (time || '00:00');
}

function calFormatIsoDateTime(value) {
    var s = String(value || '');
    var m = s.match(/^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/);
    if (m) return m[3] + '.' + m[2] + '.' + m[1] + ' ' + m[4] + ':' + m[5];
    return s;
}
/* CAL_PURE_END */
"""

    val JS: String = JS_PART1 + JS_PART2 + JS_PART3
}
