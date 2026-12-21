# Calendar 2.0 – Real IServ Calendar Findings

Read-only inspection on A142 (AMGS IServ, debug WebView via CDP) on 20.12.2026. No personal event
titles, descriptions, attendees, calendar IDs, tokens or e-mails are recorded here.

## Route and page structure

- Calendar index: `/iserv/calendar/` (also `/iserv/calendar`), document title `Kalender - IServ - ...`.
  IServ renders FullCalendar v6 (`.fc`, `#calendar`, toolbar buttons `.fc-prev-button`,
  `.fc-today-button`, `.fc-next-button`, views `fc-timeGridDay-button`, `fc-timeGridWeek-button`,
  `fc-dayGridMonth-button`, `fc-listMonth-button`). The native page uses hash routing
  (`#month/2026/12/1`).
- Other Calendar pages observed: `/iserv/calendar/create?...` (full form), `/iserv/calendar/edit?...`
  (edit form), `/iserv/calendar/delete` (POST endpoint).
- Relevant DOM nodes present on the index page:
  - `#calendar-data` – `data-home-calendar-id`, `data-user-uuid` (must not be logged).
  - `#calendar-routes` – JSON script (`type="application/json"`) with 29 named routes. Used keys:
    `calendar_multi_appointments`, `calendar_create_simple_event`, `calendar_create_event`,
    `calendar_edit_event`, `calendar_delete_event`, `calendar_eventsources`, `calendar_index`.
    Templates look like `/iserv/calendar/api/calendar-multi-appointments`.
  - `#calendar-groups` – 18 checkboxes with `data-id`, `data-type`, `data-color`; 14 calendar
    sources, 3 plugin sources (`exercise`, `holiday`, `exam-plan`). Real IServ marks every checkbox
    `data-type="CalendarInfo"`, including plugin sources. Source type must come from
    `/iserv/calendar/api/eventsources` matched by `id`; never classify by checkbox `data-type` or
    by id substrings. The DOM checkboxes still control which sources are active (`checked`).
  - The native calendar DOM mounts asynchronously after page load. The overlay waits for it with a
    MutationObserver (12 s cap, no polling) and activates when the structure appears, including
    after reload or in-app navigation.
  - `#new-event-modal` – Bootstrap modal with a quick form posting `eventForm[subject]`,
    `eventForm[calendar]` (15 options, first = home), `eventForm[startDate]`,
    `eventForm[startTime]`, `eventForm[endDate]`, `eventForm[endTime]`,
    `eventForm[isAllDayLong]`, `eventForm[_token]` to `/iserv/calendar/create_simple` (`post`).
  - `#show-event-modal` – native detail modal (title "Termine", buttons Bearbeiten / Duplizieren /
    Löschen / Schließen), populated from FullCalendar JS data, not from an XHR.
  - Sidebar/sidebar mini calendar/modals (`#calendar-mini`, `#calendar-list`, `#import-modal`) are
    part of the native page.

## Data API (observed, authenticated, read-only except own test events)

- `GET /iserv/calendar/api/eventsources` → JSON array (17 entries) with keys
  `label, id, subscription, color, textColor, url, type, droppable`. Types `cal` (url =
  `/iserv/calendar/api/calendar-appointments?cal=<id>`) and `plugin` (url =
  `/iserv/calendar/api/plugin?plugin=<plugin>`).
- `GET /iserv/calendar/api/calendar-multi-appointments?start=YYYY-MM-DD&end=YYYY-MM-DD`
  (header `X-Requested-With: XMLHttpRequest`, same-origin cookies) → JSON object keyed by calendar
  id; each value is an array of event objects:
  `id, title, start, end, calendarId, uid, recurrenceId, hash, description, descriptionHtml,
  category, category_color, timezone, editable, deletable, allDay, recurring, location, locationHtml,
  when, organizer, creator, createdAt, status, participantsWithStatus, currentUserPartstat,
  showAttendanceButtons, isOrganizer, alarms`.
  `start`/`end` are ISO strings with UTC offset (`YYYY-MM-DDTHH:mm:ss+01:00`); `allDay` boolean;
  `recurring` boolean; `alarms` array. Empty ranges return the same calendar keys with `[]`.
- `GET /iserv/calendar/api/plugin?plugin=<plugin>&start=YYYY-MM-DD&end=YYYY-MM-DD` → JSON array of
  read-only plugin events with `id, title, start, end, allDay, editable, plugin, displayFields`
  (`displayFields`: array of `{label, text}`). `holiday` returned school-holiday entries; other
  plugin sources (`exercise`, `exam-plan`) are typically empty or read-only.
- The tested account had no pre-existing appointment events in the 2026/27 school year; plugin
  holiday entries populated the native calendar. Our own test events were the only appointment data
  created; after cleanup the API check found 0 test events left.

## Create / edit / delete flows (verified with self-created test events)

All test events were titled `SURFSKIN-TEST <timestamp>`, created in the home calendar without
attendees/invitations, then deleted. Final check: 0 test events left on the account.

- Quick create: `POST /iserv/calendar/create_simple` (form-urlencoded, `X-Requested-With:
  XMLHttpRequest`, session cookie, form `_token` copied from `#new-event-modal form`) →
  HTTP 200 JSON `{status: "success", calendar: <id>, subject: <title>}`. No page reload; the native
  page refreshes the calendar source. Our test used a detached clone of the native form and
  `URLSearchParams(new FormData(clone))`; the body contained `eventForm[subject]`,
  `eventForm[calendar]`, `eventForm[startDate]`, `eventForm[startTime]`, `eventForm[endDate]`,
  `eventForm[endTime]` (checkbox omitted when unchecked). Errors are expected as JSON
  `{status: "error", message: ...}` (native JS shows `message`).
- Full create page: `/iserv/calendar/create?calendar=&start=&end=&startTime=&endTime=&allDay=&lastPageHash=`
  (subject optionally). Contains a 43-field form posting to the current URL:
  `eventForm[uid|etag|hash|calendarOrg|startOrg|action|seriesAction|invited|subscription]`,
  `eventForm[subject]`, `eventForm[calendar]`, `eventForm[category]`, `eventForm[location]`,
  `eventForm[startDate]`, `eventForm[startTime]`, `eventForm[endDate]`, `eventForm[endTime]`,
  `eventForm[isAllDayLong]`, `eventForm[description]`, `eventForm[showMeAs]` (`TRANSPARENT`=Frei,
  `OPAQUE`=Beschäftigt), `eventForm[privacy]` (`PUBLIC`=Sichtbar, `CONFIDENTIAL`=Vertraulich,
  `PRIVATE`=Privat), `eventForm[participants][]` (selectize multi-select),
  `eventForm[recurring][intervalType]` (`NO`, `DAILY`, `WEEKDAYS`, `WEEKLY`, `MONTHLY`, `YEARLY`),
  `eventForm[recurring][interval]` (1–30), `eventForm[recurring][recurrenceDays][]` (Mo–So),
  `eventForm[recurring][monthlyIntervalType]`, `eventForm[recurring][monthDayInMonth]`,
  `eventForm[recurring][monthInterval]`, `eventForm[recurring][monthDay]`,
  `eventForm[recurring][endType]` (never/count/until), `eventForm[recurring][endInterval]`,
  `eventForm[recurring][untilDate]`, `eventForm[_token]`.
  Reminders widget `#eventForm_alarms` starts empty with `#collection_add_button` "Hinzufügen";
  adding a row inserts `eventForm[alarms][0][trigger][type]` (12 options), interval inputs
  (days/hours/minutes) and `before`. Buttons: `#eventForm_submit` "Erstellen",
  `#eventForm_deleteAllParticipantsButton`, cancel link.
- Edit page: `/iserv/calendar/edit?cal=<calendar>&uid=<uid>&hash=<hash>&start=DD.MM.YYYY HH:mm&end=DD.MM.YYYY HH:mm&lastPageHash=<hash>&subscription=false&action=update&isOrganizer=false&hasOrganizer=false&isParticipant=false`.
  Same 43-field form posting to the current URL, prefilled; buttons `#eventForm_submit`
  "Speichern", `#eventForm_delete` "Löschen", cancel link. Values observed for an own test event:
  `isOrganizer=false`, `hasOrganizer=false`, `isParticipant=false`, `subscription=false`,
  `action=update`, `start/end` formatted local `DD.MM.YYYY HH:mm`. For all-day events IServ
  subtracts one day from the exclusive end before formatting (bundle logic).
- Recurring events: the native bundle shows a confirmation chooser before editing
  (`edit_series=single|ongoing|series`, restricted for participants) and before deleting
  (`edit_series` passed in the delete POST). Direct test duplication/deletion on a real recurring
  series was not performed because it could affect pre-existing series; this remains
  fixture-verified and must be documented as not real-tested.
- Delete: `POST /iserv/calendar/delete` form-urlencoded `uid, hash, cal, start=DD.MM.YYYY HH:mm`
  (plus `edit_series` for recurring) with `X-Requested-With: XMLHttpRequest` → HTTP 200 JSON
  `{status: "success", subject, calendar, lastPageHash}` (observed for our own test event).
  Native bundle handles `{status: "error", message}`; non-JSON/HTTP errors must be shown, never
  treated as success. The edit page's delete button opens a jconfirm dialog ("Ja"/"Abbrechen");
  from the edit page it navigated back to the calendar after success.
- Duplicate: native detail "Duplizieren" navigates to the edit URL with `action=create`,
  `actionContext=copy` (and `edit_series=series` for recurring) prefilled from the source event.
- No attachments field or attachment API exists in this IServ calendar form/event object. The
  detail sheet will show all other available metadata (location, description, category, attendees,
  organizer/creator, created-at, alarms, recurring/status, calendar name from the native select).

## Compatibility / fail-safe rules

- All selectors are guarded; if `#calendar-data`, `#calendar-routes`, `#calendar` or the quick form
  is missing, the script does not hide/modify the native page and returns.
- On API errors the overlay shows a German error state with "Erneut versuchen" and "Original IServ
  anzeigen" (tears our overlay down for that page).
- Plugin events are read-only in our UI; no edit/delete controls are shown. Calendar events show
  edit/delete only when `editable`/`deletable` are true (or plugin is read-only).
- Original IServ Mode never gets calendar injection; native create/edit form pages keep all native
  fields/widgets (participants selectize, recurring, alarms, reminders) and submit through IServ's
  own form POST.
