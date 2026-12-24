package com.monkee.iservplan.calendar

/**
 * WebView client for the Calendar 2.0 overlay (calendar index route).
 *
 * Runs after [CalendarJsCore] inside the same IIFE. Uses adoptedStylesheets only, boots a single
 * idempotent controller (`window.__surfskinCalendar`), and delegates rendering to pure functions.
 * The form-page skin hook `createFormPageController` is provided by CalendarJsFormPage.
 */
object CalendarJsClient {

    const val JS: String = """
function createCalendarController() {
    var STORAGE_KEY = 'surfskin.calendar.state.v2';
    var state = {
        mode: 'none',
        bypassed: false,
        destroyed: false,
        root: null,
        sheet: null,
        observer: null,
        observerTimer: null,
        bootObserver: null,
        bootTimer: null,
        bootDeadline: null,
        bootStartedAt: 0,
        config: null,
        events: [],
        cache: null,
        loaded: false,
        loading: false,
        error: '',
        view: 'day',
        selectedDate: '',
        todayKey: '',
        nowMinutes: 0,
        detailKey: null,
        seriesDialog: null,
        deleteKey: null,
        deleting: false,
        deleteError: '',
        createOpen: false,
        create: null,
        calendars: [],
        eventsources: [],
        eventsourcesLoaded: false,
        eventsourcesPromise: null,
        requestId: 0,
        abort: null,
        toast: null,
        toastTimer: null,
        focusSelector: null,
        focusInvalid: false,
        scrollWeek: false,
        scrollStrip: false,
        docHandlers: [],
        formCleanup: null,
        touchStart: null
    };

    function nowKey() { return calDateKey(new Date()); }
    function updateClock() {
        var now = new Date();
        state.todayKey = calDateKey(now);
        state.nowMinutes = now.getHours() * 60 + now.getMinutes();
    }

    function loadSession() {
        var today = nowKey();
        state.selectedDate = today;
        state.view = 'day';
        try {
            var raw = window.sessionStorage.getItem(STORAGE_KEY);
            if (raw) {
                var parsed = JSON.parse(raw);
                if (parsed && calIsValidDateKey(parsed.selectedDate)) state.selectedDate = parsed.selectedDate;
                if (parsed && (parsed.view === 'day' || parsed.view === 'week' || parsed.view === 'month')) state.view = parsed.view;
            }
        } catch (e) {}
    }

    function saveSession() {
        try {
            window.sessionStorage.setItem(STORAGE_KEY, JSON.stringify({
                selectedDate: state.selectedDate,
                view: state.view
            }));
        } catch (e) {}
    }

    function routeMode() {
        var p = location.pathname || '';
        if (calIsCalendarIndexPath(p)) return 'index';
        if (calIsCalendarFormPath(p)) return 'form';
        return 'none';
    }

    function ensureStyleSheet() {
        try {
            if (!('adoptedStyleSheets' in document) || typeof CSSStyleSheet !== 'function') return null;
            if (!state.sheet) {
                var sheet = new CSSStyleSheet();
                sheet.replaceSync(CAL_CSS);
                state.sheet = sheet;
            }
            var current = Array.prototype.slice.call(document.adoptedStyleSheets || []);
            if (current.indexOf(state.sheet) === -1) {
                current.push(state.sheet);
                document.adoptedStyleSheets = current;
            }
            return state.sheet;
        } catch (e) {
            return null;
        }
    }

    function removeStyleSheet() {
        if (!state.sheet) return;
        try {
            if ('adoptedStyleSheets' in document) {
                var current = Array.prototype.slice.call(document.adoptedStyleSheets || []);
                var next = current.filter(function (s) { return s !== state.sheet; });
                if (next.length !== current.length) document.adoptedStyleSheets = next;
            }
        } catch (e) {}
    }

    function removeToastElement() {
        var el = document.getElementById('surfskin-cal-toast');
        if (el && el.parentNode) el.parentNode.removeChild(el);
    }

    function clearToastTimer() {
        if (state.toastTimer) {
            clearTimeout(state.toastTimer);
            state.toastTimer = null;
        }
    }

    function showToast(message, kind) {
        clearToastTimer();
        state.toast = { message: message, kind: kind || 'success' };
        if (state.toastTimer) clearTimeout(state.toastTimer);
        state.toastTimer = setTimeout(function () {
            state.toast = null;
            state.toastTimer = null;
            removeToastElement();
        }, 4200);
    }

    function routeUrl(key, fallback) {
        try {
            var routes = state.config && state.config.routes ? state.config.routes : {};
            var value = routes[key];
            if (typeof value === 'string' && value.length > 0) return value;
        } catch (e) {}
        return fallback;
    }

    function readCalendarConfig() {
        try {
            var data = document.getElementById('calendar-data');
            var routesEl = document.getElementById('calendar-routes');
            var calendarEl = document.getElementById('calendar');
            if (!data || !routesEl || !calendarEl) return null;
            var routes = JSON.parse(routesEl.textContent || '{}');
            if (!routes || typeof routes !== 'object') return null;
            var nativeForm = document.querySelector('#new-event-modal form') || document.querySelector('form[action*="/create_simple"]');
            if (!nativeForm) return null;
            var homeId = data.getAttribute('data-home-calendar-id') || '';
            var select = nativeForm.querySelector('[name="eventForm[calendar]"]');
            var calendars = [];
            if (select) {
                for (var i = 0; i < select.options.length; i++) {
                    var opt = select.options[i];
                    if (!opt || !opt.value) continue;
                    calendars.push({
                        id: opt.value,
                        label: String(opt.textContent || '').replace(/\s+/g, ' ').trim() || 'Kalender',
                        isHome: opt.value === homeId
                    });
                }
            }
            if (!calendars.length) return null;
            var boxes = document.querySelectorAll('#calendar-groups input[type="checkbox"][data-id]');
            var sources = [];
            for (var b = 0; b < boxes.length; b++) {
                var box = boxes[b];
                sources.push({
                    id: box.getAttribute('data-id') || '',
                    type: String(box.getAttribute('data-type') || 'cal').toLowerCase(),
                    active: !!box.checked,
                    color: box.getAttribute('data-color') || ''
                });
            }
            return {
                homeId: homeId,
                routes: routes,
                form: nativeForm,
                formAction: nativeForm.getAttribute('action') || routes.calendar_create_simple_event || '/iserv/calendar/create_simple',
                calendars: calendars,
                sources: sources
            };
        } catch (e) {
            return null;
        }
    }

    function readActiveSources() {
        var boxes = Array.prototype.slice.call(document.querySelectorAll('#calendar-groups input[type="checkbox"][data-id]'));
        var esType = {};
        if (Array.isArray(state.eventsources)) {
            for (var e = 0; e < state.eventsources.length; e++) {
                var es = state.eventsources[e];
                if (es && es.id != null) esType[String(es.id)] = String(es.type || '').toLowerCase();
            }
        }
        var calIds = [];
        var pluginIds = [];
        var keyParts = [];
        for (var i = 0; i < boxes.length; i++) {
            var b = boxes[i];
            var type = String(b.getAttribute('data-type') || '').toLowerCase();
            var id = b.getAttribute('data-id') || '';
            var resolved = esType[id] || '';
            keyParts.push((b.checked ? '1' : '0') + ':' + (resolved || type) + ':' + id);
            if (!b.checked) continue;
            // IServ renders all #calendar-groups boxes with data-type="CalendarInfo", including
            // plugin sources. Plugin status comes from the eventsources id, never from data-type.
            if (resolved === 'plugin' || (!resolved && (type === 'plugin' || type.indexOf('plugin') !== -1))) {
                pluginIds.push(id);
            } else {
                calIds.push(id);
            }
        }
        if (!boxes.length && state.config && Array.isArray(state.config.sources)) {
            for (var s = 0; s < state.config.sources.length; s++) {
                var src = state.config.sources[s];
                var stype = esType[src.id] || String(src.type || '').toLowerCase();
                keyParts.push((src.active ? '1' : '0') + ':' + stype + ':' + src.id);
                if (!src.active) continue;
                if (stype === 'plugin' || stype.indexOf('plugin') !== -1) pluginIds.push(src.id);
                else calIds.push(src.id);
            }
        }
        return {
            hasGroups: boxes.length > 0 || (state.config && state.config.sources && state.config.sources.length > 0),
            boxes: boxes,
            calIds: calIds,
            pluginIds: pluginIds,
            key: keyParts.join('|') || '*'
        };
    }

    function pluginSourceActive(source, active) {
        // readActiveSources is the only owner of source classification. If the page exposes no
        // source groups at all, keep the plugin fetch enabled as before.
        if (!active || !active.hasGroups) return true;
        return active.pluginIds.indexOf(String(source.id)) !== -1;
    }

    function rangeForView() {
        if (state.view === 'week') {
            var wk = calBuildWeekKeys(state.selectedDate);
            return { start: wk[0], end: wk[6] };
        }
        if (state.view === 'month') {
            var d = calParseDateKey(state.selectedDate);
            var weeks = calBuildMonthGrid(d.getFullYear(), d.getMonth());
            return { start: weeks[0][0], end: weeks[weeks.length - 1][6] };
        }
        return { start: state.selectedDate, end: state.selectedDate };
    }

    function cacheCovers(range, activeKey) {
        return !!(state.cache && state.cache.activeKey === activeKey && state.cache.start <= range.start && state.cache.end >= range.end);
    }

    async function apiJson(url, options) {
        var opts = options || {};
        var headers = { 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json' };
        if (opts.headers) {
            Object.keys(opts.headers).forEach(function (k) { headers[k] = opts.headers[k]; });
        }
        var request = {
            method: opts.method || 'GET',
            headers: headers,
            credentials: 'same-origin'
        };
        if (opts.body != null) request.body = opts.body;
        if (opts.signal) request.signal = opts.signal;
        var response = await fetch(url, request);
        if (!response.ok) {
            var err = new Error('HTTP ' + response.status);
            err.status = response.status;
            throw err;
        }
        var text = await response.text();
        try {
            return JSON.parse(text);
        } catch (e) {
            var err2 = new Error('Ungültige Antwort');
            err2.invalidJson = true;
            throw err2;
        }
    }

    function ensureEventSources() {
        if (state.eventsourcesLoaded) return Promise.resolve(state.eventsources);
        if (state.eventsourcesPromise) return state.eventsourcesPromise;
        var url = routeUrl('calendar_eventsources', '/iserv/calendar/api/eventsources');
        state.eventsourcesPromise = apiJson(url).then(function (res) {
            state.eventsources = Array.isArray(res) ? res : [];
            state.eventsourcesLoaded = true;
            return state.eventsources;
        }).catch(function () {
            state.eventsources = [];
            state.eventsourcesLoaded = true;
            return state.eventsources;
        });
        return state.eventsourcesPromise;
    }

    function fetchPluginGroups(active, fromKey, toKey, signal) {
        var list = Array.isArray(state.eventsources) ? state.eventsources : [];
        var tasks = [];
        for (var i = 0; i < list.length; i++) {
            var src = list[i];
            if (!src || src.type !== 'plugin' || typeof src.url !== 'string') continue;
            if (!pluginSourceActive(src, active)) continue;
            var url = src.url;
            var sep = url.indexOf('?') === -1 ? '?' : '&';
            url += sep + 'start=' + encodeURIComponent(fromKey) + '&end=' + encodeURIComponent(toKey);
            tasks.push(apiJson(url, { signal: signal }).then(function (arr) {
                return { plugin: src.id, events: Array.isArray(arr) ? arr : [] };
            }).catch(function () {
                return { plugin: src.id, events: [] };
            }));
        }
        return Promise.all(tasks);
    }

    async function fetchAll(range, active, signal) {
        var fromKey = calAddDaysKey(range.start, -2);
        var toKey = calAddDaysKey(range.end, 2);
        var multiUrl = routeUrl('calendar_multi_appointments', '/iserv/calendar/api/calendar-multi-appointments');
        var sep = multiUrl.indexOf('?') === -1 ? '?' : '&';
        multiUrl += sep + 'start=' + encodeURIComponent(fromKey) + '&end=' + encodeURIComponent(toKey);
        var multi = await apiJson(multiUrl, { signal: signal });
        if (!multi || Array.isArray(multi) || typeof multi !== 'object') {
            throw new Error('Ungültige Kalenderdaten');
        }
        var pluginGroups = [];
        try {
            pluginGroups = await fetchPluginGroups(active, fromKey, toKey, signal);
        } catch (e) {
            pluginGroups = [];
        }
        var sources = Array.isArray(state.eventsources) ? state.eventsources.slice() : [];
        var known = {};
        for (var s = 0; s < sources.length; s++) if (sources[s] && sources[s].id) known[String(sources[s].id)] = true;
        if (state.config && Array.isArray(state.config.sources)) {
            for (var cs = 0; cs < state.config.sources.length; cs++) {
                var csrc = state.config.sources[cs];
                if (!csrc || !csrc.id || known[csrc.id]) continue;
                sources.push(csrc);
                known[csrc.id] = true;
            }
        }
        var labels = {};
        for (var c = 0; c < state.calendars.length; c++) labels[state.calendars[c].id] = state.calendars[c].label;
        var events = calNormalizeEvents(multi, {
            sources: sources,
            calendarLabels: labels,
            activeCalendarIds: active.hasGroups ? active.calIds : null,
            pluginEvents: pluginGroups
        });
        return { events: events, from: fromKey, to: toKey };
    }

    function render(preserveScroll) {
        if (!state.root) return;
        var oldScroller = state.root.querySelector('[data-cal-scroll]');
        var keepTop = oldScroller && preserveScroll ? oldScroller.scrollTop : 0;
        state.root.innerHTML = calRenderRootContent(state);
        var scroller = state.root.querySelector('[data-cal-scroll]');
        if (scroller) {
            if (preserveScroll) scroller.scrollTop = keepTop;
            if (state.view === 'week' && state.scrollWeek) {
                var weekScroll = scroller.querySelector('[data-cal-week-scroll]');
                if (weekScroll) {
                    // Keep the week header (range, seven-day strip, all-day row) visible; only scroll
                    // the timeline horizontally so the selected day column is readable on phones.
                    var targetCol = weekScroll.querySelector('.cal-week-col.is-selected') || weekScroll.querySelector('.cal-week-col.is-today');
                    if (targetCol && weekScroll.clientWidth) {
                        var colW = targetCol.offsetWidth || 112;
                        var gutterEl = weekScroll.querySelector('.cal-week-gutter');
                        var gutterW = gutterEl ? gutterEl.offsetWidth : 0;
                        var maxScroll = Math.max(0, weekScroll.scrollWidth - weekScroll.clientWidth);
                        var wanted = targetCol.offsetLeft + colW / 2 - (weekScroll.clientWidth - gutterW) / 2;
                        weekScroll.scrollLeft = Math.max(0, Math.min(maxScroll, wanted));
                    }
                    state.scrollWeek = false;
                }
            } else if (state.view === 'week') {
                state.scrollWeek = false;
            }
            if (state.view === 'day' && state.scrollStrip) {
                var strip = scroller.querySelector('[data-cal-strip]');
                var selectedTile = strip ? strip.querySelector('.cal-day-tile.is-selected') : null;
                if (strip && selectedTile) strip.scrollLeft = Math.max(0, selectedTile.offsetLeft - 12);
                state.scrollStrip = false;
            } else if (state.view !== 'day') {
                state.scrollStrip = false;
            }
        }
        if (state.focusInvalid) {
            var invalid = state.root.querySelector('.cal-field.is-invalid [data-cal-field], [aria-invalid="true"]');
            if (invalid && invalid.focus) {
                try { invalid.focus({ preventScroll: true }); } catch (e) { try { invalid.focus(); } catch (e2) {} }
            }
            state.focusInvalid = false;
        } else if (state.focusSelector) {
            var target = state.root.querySelector(state.focusSelector);
            if (target && target.focus) {
                try { target.focus({ preventScroll: true }); } catch (e) { try { target.focus(); } catch (e2) {} }
            }
            state.focusSelector = null;
        }
    }

    async function loadData(force) {
        if (state.mode !== 'index' || state.destroyed) return;
        var token = ++state.requestId;
        if (state.abort) {
            try { state.abort.abort(); } catch (e) {}
            state.abort = null;
        }
        state.loading = true;
        state.error = '';
        updateClock();
        if (!state.loaded) render(false);
        else render(true);
        await ensureEventSources();
        if (token !== state.requestId || state.mode !== 'index' || state.destroyed) return;
        // Classify sources only after eventsources is loaded so the cache key and plugin filter
        // use the same resolved types on the first request and on later navigation.
        var active = readActiveSources();
        var range = rangeForView();
        if (!force && cacheCovers(range, active.key)) {
            state.events = state.cache.events;
            state.loading = false;
            state.loaded = true;
            state.error = '';
            updateClock();
            render(false);
            return;
        }
        var controllerAbort = (typeof AbortController === 'function') ? new AbortController() : null;
        state.abort = controllerAbort;
        try {
            var result = await fetchAll(range, active, controllerAbort ? controllerAbort.signal : undefined);
            if (token !== state.requestId || state.mode !== 'index' || state.destroyed) return;
            state.events = result.events;
            state.cache = { start: result.from, end: result.to, activeKey: active.key, events: result.events };
            state.loading = false;
            state.loaded = true;
            state.error = '';
            updateClock();
            render(true);
        } catch (err) {
            if (err && err.name === 'AbortError') return;
            if (token !== state.requestId || state.mode !== 'index' || state.destroyed) return;
            state.loading = false;
            state.loaded = false;
            state.events = [];
            state.cache = null;
            state.error = 'Die IServ-Kalenderdaten konnten nicht geladen werden. Bitte prüfe deine Verbindung und versuche es erneut.';
            render(false);
        }
    }

    function findEvent(key) {
        for (var i = 0; i < state.events.length; i++) {
            if (state.events[i].key === key) return state.events[i];
        }
        return null;
    }

    function setView(view) {
        if (view !== 'day' && view !== 'week' && view !== 'month') return;
        if (state.view === view) return;
        state.view = view;
        state.detailKey = null;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.createOpen = false;
        state.create = null;
        state.scrollWeek = view === 'week';
        state.scrollStrip = view === 'day';
        state.error = '';
        saveSession();
        var range = rangeForView();
        var active = readActiveSources();
        var covered = cacheCovers(range, active.key);
        state.loading = !covered;
        state.loaded = covered;
        if (covered) {
            state.events = state.cache.events;
        }
        updateClock();
        loadData(false);
    }

    function selectDate(key) {
        if (!calIsValidDateKey(key)) return;
        state.selectedDate = key;
        state.view = 'day';
        state.detailKey = null;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.createOpen = false;
        state.create = null;
        state.scrollStrip = true;
        state.error = '';
        saveSession();
        var range = rangeForView();
        var active = readActiveSources();
        var covered = cacheCovers(range, active.key);
        state.loading = !covered;
        state.loaded = covered;
        if (covered) state.events = state.cache.events;
        updateClock();
        loadData(false);
    }

    function goToday() {
        state.selectedDate = nowKey();
        state.scrollWeek = state.view === 'week';
        state.scrollStrip = state.view === 'day';
        state.error = '';
        saveSession();
        updateClock();
        var range = rangeForView();
        var active = readActiveSources();
        var covered = cacheCovers(range, active.key);
        state.loading = !covered;
        state.loaded = covered;
        if (covered) state.events = state.cache.events;
        loadData(false);
    }

    function navigatePeriod(delta) {
        if (state.detailKey || state.createOpen || state.deleteKey || state.seriesDialog) return;
        state.selectedDate = calShiftDateKey(state.selectedDate, state.view, delta);
        state.scrollWeek = state.view === 'week';
        state.scrollStrip = state.view === 'day';
        state.error = '';
        saveSession();
        updateClock();
        var range = rangeForView();
        var active = readActiveSources();
        var covered = cacheCovers(range, active.key);
        state.loading = !covered;
        state.loaded = covered;
        if (covered) state.events = state.cache.events;
        loadData(false);
    }

    function closeOverlays() {
        state.detailKey = null;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.deleting = false;
        state.createOpen = false;
        state.create = null;
        state.focusSelector = null;
        state.focusInvalid = false;
    }

    function openDetail(key) {
        var ev = findEvent(key);
        if (!ev) return;
        state.detailKey = key;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.createOpen = false;
        state.create = null;
        state.focusSelector = '[data-autofocus]';
        render(true);
    }

    function openCreate() {
        state.detailKey = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.seriesDialog = null;
        state.createOpen = true;
        state.create = {
            fields: calDefaultCreateFields(state),
            errors: {},
            serverError: '',
            busy: false
        };
        state.focusSelector = '#cal-create-subject';
        render(true);
    }

    function currentPageHash() {
        var h = String(location.hash || '');
        if (/^#(month|week|day)\/\d{4}\/\d{1,2}\/\d{1,2}/.test(h)) return h;
        var d = calParseDateKey(state.selectedDate);
        if (!d) return '';
        return '#month/' + d.getFullYear() + '/' + (d.getMonth() + 1) + '/1';
    }

    function buildEditUrl(ev, mode, series) {
        if (!ev) return '';
        var base = routeUrl('calendar_edit_event', '/iserv/calendar/edit');
        var start = ev.allDay
            ? calFormatGermanDateTime(ev.startKey, '00:00')
            : calFormatGermanDateTime(ev.startKey, calFormatClock(ev.start));
        var end = ev.allDay
            ? calFormatGermanDateTime(ev.lastDayKey, '00:00')
            : calFormatGermanDateTime(ev.endKey, calFormatClock(ev.end));
        var params = new URLSearchParams();
        params.set('cal', ev.calendarId || '');
        params.set('uid', ev.uid || '');
        params.set('hash', ev.hash || '');
        params.set('start', start);
        params.set('end', end);
        params.set('lastPageHash', currentPageHash());
        params.set('subscription', ev.subscription ? 'true' : 'false');
        params.set('action', mode === 'copy' ? 'create' : 'update');
        if (mode === 'copy') params.set('actionContext', 'copy');
        params.set('isOrganizer', ev.isOrganizer ? 'true' : 'false');
        params.set('hasOrganizer', ev.hasOrganizer ? 'true' : 'false');
        params.set('isParticipant', ev.isParticipant ? 'true' : 'false');
        if (ev.recurring) params.set('edit_series', series || 'series');
        return base + '?' + params.toString();
    }

    function buildCreateUrl(fields) {
        var base = routeUrl('calendar_create_event', '/iserv/calendar/create');
        var params = new URLSearchParams();
        var subject = String(fields.subject == null ? '' : fields.subject).trim();
        if (subject) params.set('subject', subject);
        params.set('calendar', fields.calendar || '');
        params.set('start', fields.startDate || '');
        params.set('end', fields.endDate || '');
        params.set('startTime', fields.allDay ? '' : (fields.startTime || ''));
        params.set('endTime', fields.allDay ? '' : (fields.endTime || ''));
        params.set('allDay', fields.allDay ? 'true' : 'false');
        params.set('lastPageHash', currentPageHash());
        return base + '?' + params.toString();
    }

    function navigateToEdit(ev, mode, series) {
        var url = buildEditUrl(ev, mode, series);
        if (!url) {
            showToast('Der Termin konnte nicht geöffnet werden.', 'error');
            render(true);
            return;
        }
        window.location.href = url;
    }

    function syncCreateFieldsFromDom() {
        if (!state.root || !state.create) return;
        var fields = state.root.querySelectorAll('[data-cal-field]');
        for (var i = 0; i < fields.length; i++) {
            var el = fields[i];
            var name = el.getAttribute('data-cal-field');
            if (!name) continue;
            if (el.type === 'checkbox') state.create.fields[name] = !!el.checked;
            else state.create.fields[name] = el.value;
        }
    }

    function updateCreateFieldDom(el) {
        if (!state.create || !el) return;
        var name = el.getAttribute('data-cal-field');
        if (!name) return;
        state.create.fields[name] = el.type === 'checkbox' ? !!el.checked : el.value;
        if (state.create.errors && state.create.errors[name]) {
            state.create.errors[name] = '';
        }
        var holder = el.closest('.cal-field');
        if (holder) {
            holder.classList.remove('is-invalid');
            var errs = holder.querySelectorAll('.cal-field-error');
            for (var i = 0; i < errs.length; i++) errs[i].parentNode.removeChild(errs[i]);
        }
        el.removeAttribute('aria-invalid');
        if (name === 'allDay') {
            var timeFields = state.root.querySelectorAll('[data-cal-time-field]');
            for (var t = 0; t < timeFields.length; t++) {
                timeFields[t].style.display = el.checked ? 'none' : '';
            }
        }
    }

    async function submitCreate() {
        if (!state.create || state.create.busy) return;
        syncCreateFieldsFromDom();
        var fields = state.create.fields;
        var errors = calValidateCreateFields(fields);
        if (Object.keys(errors).length > 0) {
            state.create.errors = errors;
            state.create.serverError = '';
            state.focusInvalid = true;
            render(true);
            return;
        }
        state.create.errors = {};
        state.create.serverError = '';
        state.create.busy = true;
        render(true);
        var nativeForm = state.config ? state.config.form : null;
        if (!nativeForm) {
            state.create.busy = false;
            state.create.serverError = 'Das IServ-Formular ist nicht verfügbar. Bitte lade die Seite neu.';
            render(true);
            return;
        }
        var clone = nativeForm.cloneNode(true);
        function setCloneField(name, value, checked) {
            var el = clone.querySelector('[name="' + name + '"]');
            if (!el) return;
            if (el.type === 'checkbox') el.checked = !!checked;
            else el.value = value;
        }
        setCloneField('eventForm[subject]', String(fields.subject).trim());
        setCloneField('eventForm[calendar]', fields.calendar);
        setCloneField('eventForm[startDate]', fields.startDate);
        setCloneField('eventForm[startTime]', fields.allDay ? '' : fields.startTime);
        setCloneField('eventForm[endDate]', fields.endDate);
        setCloneField('eventForm[endTime]', fields.allDay ? '' : fields.endTime);
        setCloneField('eventForm[isAllDayLong]', '', fields.allDay);
        var body;
        try {
            body = new URLSearchParams(new FormData(clone)).toString();
        } catch (e) {
            body = '';
        }
        if (!body) {
            state.create.busy = false;
            state.create.serverError = 'Das Formular konnte nicht vorbereitet werden.';
            render(true);
            return;
        }
        var action = (state.config && state.config.formAction) ? state.config.formAction : routeUrl('calendar_create_simple_event', '/iserv/calendar/create_simple');
        try {
            var data = await apiJson(action, {
                method: 'POST',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
                body: body
            });
            if (!data || !data.status) throw new Error('invalid');
            if (data.status === 'success') {
                var createdTitle = data.subject ? String(data.subject) : String(fields.subject).trim();
                closeOverlays();
                state.cache = null;
                showToast('„' + createdTitle + '“ wurde erstellt.');
                updateClock();
                render(true);
                loadData(true);
            } else if (data.status === 'error') {
                state.create.busy = false;
                state.create.serverError = calStripHtml(data.message || '') || 'Der Termin konnte nicht erstellt werden. Bitte prüfe deine Eingaben.';
                render(true);
            } else {
                throw new Error('invalid');
            }
        } catch (e) {
            if (!state.create) return;
            state.create.busy = false;
            state.create.serverError = 'Der Termin konnte nicht erstellt werden. Bitte prüfe deine Eingaben und die Verbindung.';
            render(true);
        }
    }

    function advancedCreate() {
        if (!state.create) return;
        syncCreateFieldsFromDom();
        window.location.href = buildCreateUrl(state.create.fields);
    }

    async function performDelete(ev, series) {
        if (!ev || state.deleting) return;
        state.deleting = true;
        state.deleteError = '';
        render(true);
        var params = new URLSearchParams();
        params.set('uid', ev.uid || '');
        params.set('hash', ev.hash || '');
        params.set('cal', ev.calendarId || '');
        params.set('start', ev.allDay
            ? calFormatGermanDateTime(ev.startKey, '00:00')
            : calFormatGermanDateTime(ev.startKey, calFormatClock(ev.start)));
        if (ev.recurring) params.set('edit_series', series || 'single');
        var url = routeUrl('calendar_delete_event', '/iserv/calendar/delete');
        try {
            var data = await apiJson(url, {
                method: 'POST',
                headers: { 'Content-Type': 'application/x-www-form-urlencoded; charset=UTF-8' },
                body: params.toString()
            });
            if (!data || !data.status) throw new Error('invalid');
            if (data.status === 'success') {
                var title = ev.title;
                state.events = state.events.filter(function (item) {
                    if (item.key === ev.key) return false;
                    if (series && series !== 'single' && ev.uid && item.uid === ev.uid) return false;
                    return true;
                });
                closeOverlays();
                state.cache = null;
                state.deleteKey = null;
                showToast('„' + title + '“ wurde gelöscht.');
                render(true);
                loadData(true);
            } else if (data.status === 'error') {
                state.deleting = false;
                state.deleteError = calStripHtml(data.message || '') || 'Der Termin konnte nicht gelöscht werden.';
                render(true);
            } else {
                throw new Error('invalid');
            }
        } catch (e) {
            if (!state.deleteKey) return;
            state.deleting = false;
            state.deleteError = 'Der Termin konnte nicht gelöscht werden. Bitte prüfe deine Verbindung und versuche es erneut.';
            render(true);
        }
    }

    function handleBack() {
        if (state.mode !== 'index' || state.bypassed) return false;
        if (state.createOpen) {
            if (state.create && state.create.busy) return true;
            closeOverlays();
            render(true);
            return true;
        }
        if (state.deleteKey) {
            if (state.deleting) return true;
            state.deleteKey = null;
            state.deleteError = '';
            render(true);
            return true;
        }
        if (state.seriesDialog) {
            state.seriesDialog = null;
            render(true);
            return true;
        }
        if (state.detailKey) {
            state.detailKey = null;
            render(true);
            return true;
        }
        if (state.view === 'week' || state.view === 'month') {
            setView('day');
            return true;
        }
        return false;
    }

    function onRootClick(e) {
        if (!state.root) return;
        var target = e.target && e.target.closest ? e.target.closest('[data-cal-action]') : null;
        if (!target || !state.root.contains(target)) return;
        var action = target.getAttribute('data-cal-action');
        if (action === 'close-overlay') {
            if ((state.create && state.create.busy) || state.deleting) return;
            closeOverlays();
            render(true);
        } else if (action === 'set-view') {
            setView(target.getAttribute('data-view'));
        } else if (action === 'prev-period') {
            navigatePeriod(-1);
        } else if (action === 'next-period') {
            navigatePeriod(1);
        } else if (action === 'today') {
            goToday();
        } else if (action === 'select-date') {
            selectDate(target.getAttribute('data-date'));
        } else if (action === 'open-event') {
            openDetail(target.getAttribute('data-event-key'));
        } else if (action === 'open-create') {
            openCreate();
        } else if (action === 'choose-edit-series') {
            state.seriesDialog = { kind: 'edit', eventKey: target.getAttribute('data-event-key') };
            state.focusSelector = '[data-cal-action="edit-series"]';
            render(true);
        } else if (action === 'cancel-series') {
            state.seriesDialog = null;
            render(true);
        } else if (action === 'edit-series') {
            var seriesEv = findEvent(target.getAttribute('data-event-key'));
            if (seriesEv) navigateToEdit(seriesEv, 'update', target.getAttribute('data-series') || 'single');
        } else if (action === 'edit-event') {
            var editEv = findEvent(target.getAttribute('data-event-key'));
            if (editEv) navigateToEdit(editEv, 'update', null);
        } else if (action === 'duplicate-event') {
            var dupEv = findEvent(target.getAttribute('data-event-key'));
            if (dupEv) navigateToEdit(dupEv, 'copy', dupEv.recurring ? 'series' : null);
        } else if (action === 'ask-delete') {
            var delEv = findEvent(target.getAttribute('data-event-key'));
            if (!delEv) return;
            state.deleteKey = delEv.key;
            state.deleteError = '';
            state.seriesDialog = null;
            state.focusSelector = '[data-cal-action="cancel-delete"]';
            render(true);
        } else if (action === 'cancel-delete') {
            if (state.deleting) return;
            state.deleteKey = null;
            state.deleteError = '';
            render(true);
        } else if (action === 'confirm-delete') {
            var confirmEv = findEvent(target.getAttribute('data-event-key'));
            if (confirmEv) performDelete(confirmEv, target.getAttribute('data-series'));
        } else if (action === 'submit-create') {
            submitCreate();
        } else if (action === 'advanced-create') {
            advancedCreate();
        } else if (action === 'retry') {
            state.eventsourcesPromise = null;
            state.eventsourcesLoaded = false;
            state.error = '';
            state.loaded = false;
            updateClock();
            render(false);
            loadData(true);
        } else if (action === 'show-original') {
            state.bypassed = true;
            teardownMode();
        }
    }

    function onRootInput(e) {
        var el = e.target && e.target.closest ? e.target.closest('[data-cal-field]') : null;
        if (!el || !state.create) return;
        updateCreateFieldDom(el);
    }

    function onRootSubmit(e) {
        if (e.target && e.target.closest && e.target.closest('[data-cal-create-form]')) {
            e.preventDefault();
            submitCreate();
        }
    }

    function closeTopOverlayByKeyboard() {
        if (state.createOpen) {
            if (state.create && state.create.busy) return;
            closeOverlays();
            render(true);
        } else if (state.deleteKey) {
            if (state.deleting) return;
            state.deleteKey = null;
            state.deleteError = '';
            render(true);
        } else if (state.seriesDialog) {
            state.seriesDialog = null;
            render(true);
        } else if (state.detailKey) {
            state.detailKey = null;
            render(true);
        }
    }

    function onRootKeydown(e) {
        if (!state.root) return;
        var key = e.key || '';
        var t = e.target;
        if (key === 'Escape') {
            if (state.detailKey || state.createOpen || state.deleteKey || state.seriesDialog) {
                e.preventDefault();
                closeTopOverlayByKeyboard();
            }
            return;
        }
        if (key === 'Enter' && t && t.getAttribute) {
            if (t.matches('[data-cal-create-form] input:not([type="checkbox"])')) {
                e.preventDefault();
                submitCreate();
                return;
            }
            if (t.getAttribute('role') === 'button' && t.getAttribute('data-cal-action')) {
                e.preventDefault();
                t.click();
                return;
            }
        }
        if ((key === 'ArrowLeft' || key === 'ArrowRight') && !state.detailKey && !state.createOpen && !state.deleteKey && !state.seriesDialog) {
            if (t && t.closest && t.closest('input, select, textarea, [contenteditable="true"]')) return;
            if (key === 'ArrowLeft') navigatePeriod(-1);
            else navigatePeriod(1);
        }
    }

    function onTouchStart(e) {
        if (!e.touches || e.touches.length !== 1) {
            state.touchStart = null;
            return;
        }
        var t = e.target;
        if (t && t.closest && t.closest('[data-cal-sheet], .cal-sheet-layer, [data-cal-week-scroll], [data-cal-strip]')) {
            state.touchStart = null;
            return;
        }
        state.touchStart = { x: e.touches[0].clientX, y: e.touches[0].clientY, time: Date.now() };
    }

    function onTouchEnd(e) {
        if (!state.touchStart || !e.changedTouches || e.changedTouches.length !== 1) {
            state.touchStart = null;
            return;
        }
        var start = state.touchStart;
        state.touchStart = null;
        if (state.detailKey || state.createOpen || state.deleteKey || state.seriesDialog) return;
        var dx = e.changedTouches[0].clientX - start.x;
        var dy = e.changedTouches[0].clientY - start.y;
        if (Math.abs(dx) < 64 || Math.abs(dx) < Math.abs(dy) * 1.5) return;
        navigatePeriod(dx < 0 ? 1 : -1);
    }

    function onDocumentKeydown(e) {
        if (e.key === 'Escape' && state.mode === 'index' && state.root) {
            if (state.detailKey || state.createOpen || state.deleteKey || state.seriesDialog) {
                e.preventDefault();
                closeTopOverlayByKeyboard();
            }
        }
    }

    function addDocListener(type, fn) {
        document.addEventListener(type, fn);
        state.docHandlers.push({ type: type, fn: fn });
    }

    function removeDocListeners() {
        for (var i = 0; i < state.docHandlers.length; i++) {
            try { document.removeEventListener(state.docHandlers[i].type, state.docHandlers[i].fn); } catch (e) {}
        }
        state.docHandlers = [];
    }

    function disconnectBootObserver() {
        if (state.bootObserver) {
            try { state.bootObserver.disconnect(); } catch (e) {}
            state.bootObserver = null;
        }
        if (state.bootTimer) {
            clearTimeout(state.bootTimer);
            state.bootTimer = null;
        }
        if (state.bootDeadline) {
            clearTimeout(state.bootDeadline);
            state.bootDeadline = null;
        }
        state.bootStartedAt = 0;
    }

    // IServ mounts the native calendar DOM asynchronously after onPageFinished. Wait for it with a
    // mutation observer (no polling) and activate as soon as the expected structure exists.
    function ensureBootObserver() {
        if (state.destroyed || state.bypassed) return;
        if (state.bootObserver) return;
        if (typeof MutationObserver !== 'function') return;
        if (!state.bootStartedAt) state.bootStartedAt = Date.now();
        function runBootAttempt() {
            state.bootTimer = null;
            if (state.destroyed || state.bypassed) {
                disconnectBootObserver();
                return;
            }
            var mode = routeMode();
            var activated = false;
            if (mode === 'index') {
                if (state.mode === 'index' && state.root) {
                    disconnectBootObserver();
                    return;
                }
                if (state.mode !== 'none' && state.mode !== 'index') teardownMode();
                activated = activateIndex();
            } else if (mode === 'form') {
                if (state.mode === 'form' && document.getElementById('surfskin-cal-form-bar')) {
                    disconnectBootObserver();
                    return;
                }
                activated = activateForm();
            } else {
                disconnectBootObserver();
                return;
            }
            if (activated) {
                disconnectBootObserver();
                return;
            }
            // Try the ready DOM once even at the end of the window before giving up.
            if (Date.now() - state.bootStartedAt > 12000) disconnectBootObserver();
        }
        try {
            state.bootObserver = new MutationObserver(function () {
                if (state.bootTimer) return;
                state.bootTimer = setTimeout(runBootAttempt, 90);
            });
            state.bootObserver.observe(document.documentElement || document.body, { childList: true, subtree: true });
            state.bootDeadline = setTimeout(function () {
                state.bootDeadline = null;
                if (state.bootTimer) {
                    clearTimeout(state.bootTimer);
                    state.bootTimer = null;
                }
                runBootAttempt();
            }, 12100);
        } catch (e) {
            disconnectBootObserver();
        }
    }

    function scheduleSync() {
        if (state.destroyed) return;
        if (state.observerTimer) clearTimeout(state.observerTimer);
        state.observerTimer = setTimeout(function () {
            state.observerTimer = null;
            if (state.destroyed) return;
            if (state.mode === 'index') {
                if (!calIsCalendarIndexPath(location.pathname)) {
                    controller.destroy();
                    return;
                }
                if (state.root && !document.body.contains(state.root)) {
                    document.body.appendChild(state.root);
                    render(true);
                }
            } else if (state.mode === 'form') {
                if (!calIsCalendarFormPath(location.pathname)) {
                    controller.destroy();
                    return;
                }
                if (!document.getElementById('surfskin-cal-form-bar')) {
                    teardownMode();
                    controller.sync();
                }
            } else {
                controller.sync();
            }
        }, 80);
    }

    function activateIndex() {
        if (state.bypassed) return false;
        var config = readCalendarConfig();
        if (!config) {
            ensureBootObserver();
            return false;
        }
        if (!ensureStyleSheet()) {
            ensureBootObserver();
            return false;
        }
        state.mode = 'index';
        state.config = config;
        state.calendars = config.calendars;
        state.events = [];
        state.cache = null;
        state.loaded = false;
        state.loading = true;
        state.error = '';
        state.detailKey = null;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleteError = '';
        state.deleting = false;
        state.createOpen = false;
        state.create = null;
        state.toast = null;
        state.eventsources = [];
        state.eventsourcesLoaded = false;
        state.eventsourcesPromise = null;
        loadSession();
        updateClock();
        document.documentElement.classList.add('surfskin-cal-active');
        var root = document.createElement('div');
        root.id = 'surfskin-calendar';
        root.setAttribute('role', 'region');
        root.setAttribute('aria-label', 'SurfSkin Kalender');
        document.body.appendChild(root);
        state.root = root;
        root.addEventListener('click', onRootClick);
        root.addEventListener('input', onRootInput);
        root.addEventListener('change', onRootInput);
        root.addEventListener('submit', onRootSubmit);
        root.addEventListener('keydown', onRootKeydown);
        root.addEventListener('touchstart', onTouchStart, { passive: true });
        root.addEventListener('touchend', onTouchEnd, { passive: true });
        addDocListener('keydown', onDocumentKeydown);
        addDocListener('popstate', scheduleSync);
        addDocListener('hashchange', scheduleSync);
        if (typeof MutationObserver === 'function') {
            state.observer = new MutationObserver(function () { scheduleSync(); });
            try { state.observer.observe(document.body, { childList: true, subtree: false }); } catch (e) {}
        }
        state.scrollStrip = state.view === 'day';
        state.scrollWeek = state.view === 'week';
        disconnectBootObserver();
        render(false);
        loadData(true);
        return true;
    }

    function activateForm() {
        if (state.bypassed) return false;
        if (!ensureStyleSheet()) {
            ensureBootObserver();
            return false;
        }
        if (typeof createFormPageController !== 'function') return false;
        var formCleanup = createFormPageController({
            state: state,
            ensureStyleSheet: ensureStyleSheet,
            removeStyleSheet: removeStyleSheet,
            saveSession: saveSession
        });
        if (!formCleanup) {
            ensureBootObserver();
            return false;
        }
        state.mode = 'form';
        state.formCleanup = formCleanup;
        document.documentElement.classList.add('surfskin-cal-form-page');
        disconnectBootObserver();
        return true;
    }

    function teardownMode() {
        disconnectBootObserver();
        removeDocListeners();
        if (state.observer) {
            try { state.observer.disconnect(); } catch (e) {}
            state.observer = null;
        }
        if (state.observerTimer) {
            clearTimeout(state.observerTimer);
            state.observerTimer = null;
        }
        if (state.requestId) state.requestId++;
        if (state.abort) {
            try { state.abort.abort(); } catch (e) {}
            state.abort = null;
        }
        clearToastTimer();
        state.toast = null;
        if (state.mode === 'form' && typeof state.formCleanup === 'function') {
            try { state.formCleanup(); } catch (e) {}
            state.formCleanup = null;
            document.documentElement.classList.remove('surfskin-cal-form-page');
        }
        if (state.root) {
            try { state.root.remove(); } catch (e) {}
            state.root = null;
        }
        document.documentElement.classList.remove('surfskin-cal-active');
        state.mode = 'none';
        state.config = null;
        state.events = [];
        state.cache = null;
        state.loaded = false;
        state.loading = false;
        state.error = '';
        state.detailKey = null;
        state.seriesDialog = null;
        state.deleteKey = null;
        state.deleting = false;
        state.deleteError = '';
        state.createOpen = false;
        state.create = null;
        state.touchStart = null;
    }

    function destroy() {
        if (state.destroyed) return;
        state.destroyed = true;
        teardownMode();
        removeDocListeners();
        removeStyleSheet();
        if (window.__surfskinCalendar === controller) window.__surfskinCalendar = null;
    }

    var controller = {
        version: CAL_VERSION,
        isDestroyed: function () { return state.destroyed; },
        isBypassed: function () { return state.bypassed; },
        handleBack: handleBack,
        sync: function () {
            if (state.destroyed || state.bypassed) return;
            var mode = routeMode();
            if (mode === 'none') {
                destroy();
                return;
            }
            if (mode === 'index') {
                if (state.mode === 'index' && state.root && document.body.contains(state.root)) return;
                if (state.mode !== 'none') teardownMode();
                activateIndex();
                return;
            }
            if (mode === 'form') {
                if (state.mode === 'form' && document.getElementById('surfskin-cal-form-bar')) return;
                if (state.mode !== 'none') teardownMode();
                activateForm();
            }
        },
        destroy: destroy
    };

    return controller;
}
/* CAL_CLIENT_END */
"""
}
