package com.monkee.iservplan.calendar

/**
 * Skin for the native IServ event form pages (`/iserv/calendar/create` and `/iserv/calendar/edit`).
 *
 * Keeps the real IServ form, its fields, validation, recurring logic, attendee search, alarms and
 * submit/delete handlers. Adds a SurfSkin header, a fixed action bar and inline validation, and
 * hides only the native chrome/action buttons. All native operations stay real.
 */
object CalendarJsFormPage {

    const val JS: String = """
function createFormPageController(ctx) {
    function findNativeEventForm() {
        var forms = document.querySelectorAll('form');
        for (var i = 0; i < forms.length; i++) {
            var f = forms[i];
            if (f.closest && f.closest('#new-event-modal')) continue;
            if (f.querySelector('[name="eventForm[subject]"]') && f.querySelector('[name="eventForm[startDate]"]') && f.querySelector('[name="eventForm[description]"]')) return f;
        }
        return null;
    }

    var form = findNativeEventForm();
    if (!form) return null;
    var isEdit = calNormalizePathname(location.pathname) === '/iserv/calendar/edit';
    var host = document.getElementById('content') || document.body;
    if (!host) return null;
    var hiddenEls = [];
    var listeners = [];
    var busy = false;
    var nativeSubmit = form.querySelector('#eventForm_submit') || form.querySelector('button[type="submit"], input[type="submit"]');
    var nativeDelete = document.getElementById('eventForm_delete') || form.querySelector('.event-form-action-delete');
    var saveBtn = null;

    function addListener(el, type, fn, opts) {
        el.addEventListener(type, fn, opts || false);
        listeners.push({ el: el, type: type, fn: fn, opts: opts || false });
    }

    function hideEl(el) {
        if (!el) return;
        el.classList.add('cal-native-hidden');
        hiddenEls.push(el);
    }

    hideEl(nativeSubmit);
    hideEl(nativeDelete);
    var links = document.querySelectorAll('#content a, form a');
    for (var l = 0; l < links.length; l++) {
        var link = links[l];
        if (link.closest && link.closest('#surfskin-cal-form-header')) continue;
        var text = String(link.textContent || '').replace(/\s+/g, ' ').trim();
        if (/abbrechen/i.test(text) || /zurück/i.test(text)) {
            if (link.getAttribute('href') && link.getAttribute('href').indexOf('/iserv/calendar') !== -1) hideEl(link);
        }
    }

    var header = document.createElement('div');
    header.id = 'surfskin-cal-form-header';
    header.setAttribute('role', 'banner');
    header.innerHTML = '<div class="cal-form-head-row">' +
        '<button type="button" class="cal-form-back" aria-label="Zurück">&#8592;</button>' +
        '<div><div class="cal-form-kicker">IServ Kalender</div>' +
        '<h1 class="cal-form-title">' + (isEdit ? 'Termin bearbeiten' : 'Neuer Termin') + '</h1></div>' +
        '</div>' +
        '<div class="cal-form-sub">' + (isEdit ? 'Änderungen werden direkt in IServ gespeichert.' : 'Fülle die Felder aus und erstelle den Termin in IServ.') + '</div>';

    var errorBox = document.createElement('div');
    errorBox.id = 'surfskin-cal-form-error';
    errorBox.setAttribute('role', 'alert');

    host.insertBefore(header, host.firstChild);
    host.insertBefore(errorBox, header.nextSibling);

    var bar = document.createElement('div');
    bar.id = 'surfskin-cal-form-bar';

    var cancelBtn = document.createElement('button');
    cancelBtn.type = 'button';
    cancelBtn.className = 'cal-form-cancel';
    cancelBtn.textContent = 'Abbrechen';

    if (isEdit) {
        var deleteBtn = document.createElement('button');
        deleteBtn.type = 'button';
        deleteBtn.className = 'cal-form-delete';
        deleteBtn.textContent = 'Löschen';
        deleteBtn.addEventListener('click', function () {
            if (!nativeDelete) {
                showError('Löschen ist in IServ nicht verfügbar.');
                return;
            }
            nativeDelete.click();
        });
        bar.appendChild(deleteBtn);
    }

    saveBtn = document.createElement('button');
    saveBtn.type = 'button';
    saveBtn.className = 'cal-form-save';
    saveBtn.textContent = isEdit ? 'Speichern' : 'Erstellen';
    bar.appendChild(saveBtn);
    bar.appendChild(cancelBtn);
    document.body.appendChild(bar);

    function showError(message) {
        var text = String(message || '').trim();
        if (!text) {
            hideError();
            return;
        }
        errorBox.textContent = text;
        errorBox.classList.add('is-visible');
    }

    function hideError() {
        errorBox.classList.remove('is-visible');
        errorBox.textContent = '';
    }

    function setBusy(value) {
        busy = !!value;
        if (!saveBtn) return;
        saveBtn.disabled = busy;
        if (busy) {
            saveBtn.textContent = isEdit ? 'Wird gespeichert…' : 'Wird erstellt…';
        } else {
            saveBtn.textContent = isEdit ? 'Speichern' : 'Erstellen';
        }
        if (nativeDelete) nativeDelete.disabled = busy;
    }

    function goBackToCalendar() {
        if (busy) return;
        try {
            if (document.referrer && document.referrer.indexOf('/iserv/calendar') !== -1 && history.length > 1) {
                history.back();
                return;
            }
        } catch (e) {}
        window.location.href = '/iserv/calendar/';
    }

    function collectNativeErrors() {
        var nodes = document.querySelectorAll('.has-error .help-block, .help-block.error, .invalid-feedback, .alert-danger');
        var out = [];
        for (var i = 0; i < nodes.length; i++) {
            var node = nodes[i];
            if (node.closest && node.closest('#surfskin-cal-form-header, #surfskin-cal-form-bar, #surfskin-cal-form-error')) continue;
            if (node.closest && node.closest('.cal-native-hidden')) continue;
            var t = String(node.textContent || '').replace(/\s+/g, ' ').trim();
            if (t && out.indexOf(t) === -1) out.push(t);
            if (out.length >= 3) break;
        }
        if (!out.length) {
            var groups = document.querySelectorAll('.has-error');
            for (var g = 0; g < groups.length; g++) {
                var grp = groups[g];
                if (grp.closest && grp.closest('#surfskin-cal-form-header, #surfskin-cal-form-bar, #surfskin-cal-form-error')) continue;
                if (grp.getAttribute('data-cal-invalid') === '1') {
                    out.push('Bitte prüfe die markierten Felder.');
                    break;
                }
            }
        }
        return out;
    }

    function markInvalid(fieldName, invalid) {
        var el = form.querySelector('[name="' + fieldName + '"]');
        if (!el) return;
        var group = el.closest('.form-group') || el.parentNode;
        if (!group) return;
        if (invalid) {
            group.classList.add('has-error');
            group.setAttribute('data-cal-invalid', '1');
            el.setAttribute('aria-invalid', 'true');
        } else if (group.getAttribute('data-cal-invalid') === '1') {
            group.classList.remove('has-error');
            group.removeAttribute('data-cal-invalid');
            el.removeAttribute('aria-invalid');
        }
    }

    function readFormFields() {
        function val(name) {
            var el = form.querySelector('[name="' + name + '"]');
            return el ? el.value : '';
        }
        var allDayEl = form.querySelector('[name="eventForm[isAllDayLong]"]');
        return {
            subject: val('eventForm[subject]'),
            calendar: val('eventForm[calendar]'),
            startDate: val('eventForm[startDate]'),
            startTime: val('eventForm[startTime]'),
            endDate: val('eventForm[endDate]'),
            endTime: val('eventForm[endTime]'),
            allDay: allDayEl ? !!allDayEl.checked : false
        };
    }

    function validateForm() {
        var fields = readFormFields();
        var errors = calValidateCreateFields(fields);
        var names = ['subject', 'calendar', 'startDate', 'startTime', 'endDate', 'endTime'];
        for (var i = 0; i < names.length; i++) markInvalid('eventForm[' + names[i] + ']', !!errors[names[i]]);
        var messages = [];
        if (errors.subject) messages.push(errors.subject);
        if (errors.calendar) messages.push(errors.calendar);
        if (errors.startDate) messages.push(errors.startDate);
        if (errors.startTime) messages.push(errors.startTime);
        if (errors.endDate) messages.push(errors.endDate);
        if (errors.endTime) messages.push(errors.endTime);
        return { ok: messages.length === 0, messages: messages, fields: fields };
    }

    function focusFirstInvalid() {
        var el = form.querySelector('[aria-invalid="true"]');
        if (el && el.focus) {
            try {
                el.focus({ preventScroll: true });
                if (el.scrollIntoView) el.scrollIntoView({ block: 'center' });
            } catch (e) {}
        }
    }

    function onSaveClick() {
        if (busy) return;
        hideError();
        var result = validateForm();
        if (!result.ok) {
            showError(result.messages[0] || 'Bitte prüfe deine Eingaben.');
            focusFirstInvalid();
            return;
        }
        if (!nativeSubmit) {
            showError('Das IServ-Formular konnte nicht abgeschickt werden.');
            return;
        }
        setBusy(true);
        try {
            nativeSubmit.click();
        } catch (e) {
            setBusy(false);
            showError('Das IServ-Formular konnte nicht abgeschickt werden.');
            return;
        }
        setTimeout(function () {
            if (!busy || !form.isConnected) return;
            var nativeErrors = collectNativeErrors();
            if (nativeErrors.length) {
                setBusy(false);
                showError(nativeErrors.join(' '));
                focusFirstInvalid();
                return;
            }
            var invalidEl = form.querySelector(':invalid');
            if (invalidEl) {
                setBusy(false);
                try {
                    invalidEl.focus();
                    if (invalidEl.scrollIntoView) invalidEl.scrollIntoView({ block: 'center' });
                } catch (e) {}
                showError('Bitte fülle alle Pflichtfelder korrekt aus.');
            }
        }, 550);
    }

    function onNativeSubmit(e) {
        if (e && e.defaultPrevented) return;
        hideError();
        setBusy(true);
    }

    function onFieldEdit(e) {
        var el = e.target;
        if (!el || !el.closest) return;
        var group = el.closest('.form-group');
        if (group && group.getAttribute('data-cal-invalid') === '1') {
            group.classList.remove('has-error');
            group.removeAttribute('data-cal-invalid');
            el.removeAttribute('aria-invalid');
        }
        var errs = collectNativeErrors();
        if (errs.length) showError(errs.join(' '));
    }

    header.querySelector('.cal-form-back').addEventListener('click', goBackToCalendar);
    cancelBtn.addEventListener('click', goBackToCalendar);
    saveBtn.addEventListener('click', onSaveClick);
    addListener(form, 'submit', onNativeSubmit);
    addListener(form, 'input', onFieldEdit);
    addListener(form, 'change', onFieldEdit);

    // Progressive sync: if the user edits while kept on the page after a native validation error,
    // surface that error in the SurfSkin banner as well.
    var nativeErrorsOnLoad = collectNativeErrors();
    if (nativeErrorsOnLoad.length) {
        showError(nativeErrorsOnLoad.join(' '));
        var existingInvalid = form.querySelector('.has-error');
        if (existingInvalid && existingInvalid.scrollIntoView) {
            try { existingInvalid.scrollIntoView({ block: 'center' }); } catch (e) {}
        }
    }

    return function cleanupFormPage() {
        for (var i = 0; i < listeners.length; i++) {
            try { listeners[i].el.removeEventListener(listeners[i].type, listeners[i].fn, listeners[i].opts); } catch (e) {}
        }
        listeners = [];
        for (var h = 0; h < hiddenEls.length; h++) {
            try { hiddenEls[h].classList.remove('cal-native-hidden'); } catch (e) {}
        }
        hiddenEls = [];
        if (header && header.parentNode) header.parentNode.removeChild(header);
        if (errorBox && errorBox.parentNode) errorBox.parentNode.removeChild(errorBox);
        if (bar && bar.parentNode) bar.parentNode.removeChild(bar);
        busy = false;
    };
}
/* CAL_FORM_END */
"""
}
