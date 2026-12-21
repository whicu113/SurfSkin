# Calendar 2.0 – Progress Log

Branch: `feat/calendar-2` (based on `feat/communication-modern` `631fe86`, the last fully tested
state; `main` stays at `6151946` + Part-A docs commit `4019fca` because of documented merge conflicts).

## Milestone 0 – Part A / setup (done, 20.12.2026)

- Part A1/A2/A3 documented in `docs/BRANCHES.md`: branch inventory, archive tags pushed,
  merge attempt into `main` aborted due to non-trivial conflicts, baseline on `631fe86`:
  263/263 tests, lint 0 errors / 27 warnings, assembleDebug + installDebug green.
- Part A4: `docs/STATUS.md` written; `AGENTS.md` points to both docs; docs synced onto this
  branch (`73aeec4`, pushed).
- Part B docs drafted: `docs/CALENDAR_PROTECTED.md`, `docs/CALENDAR_DESIGN_DNA.md`,
  `docs/CALENDAR_ISERV_FINDINGS.md`.

## Milestone 1 – Real IServ inspection & design reference (done, 20.12.2026)

- Captured dark Tagesband reference on A142; tokens from `Color.kt`/`DesignTokens.kt`.
- Inspected real calendar read-only via WebView CDP: route `/iserv/calendar/`, FullCalendar DOM,
  routes JSON, API `calendar-multi-appointments`, plugin API, eventsources, quick/full create form,
  edit URL parameters, delete endpoint.
- Real-safety check: created two own test events `SURFSKIN-TEST …` in home calendar without
  attendees, verified quick-create JSON and edit/delete flows, deleted both; API check confirmed
  0 remaining test events. No real recurring/shared/attendee operations were run.
- Implemented dedicated `com.monkee.iservplan.calendar` module + isolated MainScreen hooks
  (see Milestone 2).

## Milestone 2 – Implementation (done, 20.12.2026)

- Implemented isolated package `app/src/main/java/com/monkee/iservplan/calendar/`:
  - `CalendarRoutes.kt` – exact route policy (index, create, edit).
  - `CalendarSkinStyle.kt` – CSP-safe CSS via adoptedStyleSheets, palette mirrored from Color.kt.
  - `CalendarJsCore.kt` – pure JS date math, normalization, layout, validation, renderers for
    day/week/month, detail, delete, create, series dialogs, toast/loading/error/empty states.
  - `CalendarJsClient.kt` – single idempotent controller (`window.__surfskinCalendar`), API
    loading (`calendar-multi-appointments`, `eventsources`, plugin endpoints) with caching and
    AbortController, live checkbox filtering, event delegation, real quick-create POST to
    `create_simple`, delete POST to `/iserv/calendar/delete`, edit/duplicate navigation to real
    IServ URLs, Android back handling (`handleBack`), swipe/arrow navigation, sessionStorage
    persistence, MutationObserver re-sync, complete cleanup.
  - `CalendarJsFormPage.kt` – skin for native `/iserv/calendar/create` and `/edit`: keeps all
    native fields, recurrence, attendee search, alarms and real submit/delete handlers; adds
    header, fixed action bar, inline validation, error banner, jconfirm styling.
  - `CalendarSkin.kt` – entry point `buildScript()`, `buildCleanupScript()`, JS string escaping,
    route guards, versioned idempotent boot, CSP cleanup.
- MainScreen minimal hooks only: sync injection/cleanup on page start/commit/finished and
  visited-history updates, skip autoNav on calendar routes, calendar-aware BackHandler
  (JS `handleBack()` first, WebView back fallback). Original IServ Mode and JsInjector untouched.
- Tests added: `CalendarRoutesTest`, `CalendarSkinPaletteTest` (CSS vars == Color.kt),
  `CalendarSkinScriptBehaviorTest` (Node runs pure JS against offline fixtures in
  `app/src/test/resources/calendar/`): empty/single/multi/all-day/multi-day/recurring/overlap/
  cross-midnight/missing fields/long text/HTML/XSS fixtures, day/week/month renderers, leap and
  year boundaries, validation, CSP/idempotence/cleanup markers. All Calendar tests green on JDK 17.

## Milestone 3 – Device QA, visual review, docs (in progress, 20.12.2026)

Done on A142:

- Real-data QA with self-created test events only (`SURFSKIN-TEST <timestamp>`, own calendar, no
  attendees): quick-create via overlay returned success, event visible on the day; detail sheet
  showed the correct actions; real edit form `/iserv/calendar/edit` was skinned; saving unchanged
  returned to `/iserv/calendar/` with the event present; delete through the confirm dialog
  succeeded. API check after cleanup: 0 test events remain.
- Found and fixed a real source bug: all `#calendar-groups` checkboxes, including plugins, use
  `data-type="CalendarInfo"`. Source types are now resolved through `eventsources` by id.
- Fixed activation after reload/async mount (MutationObserver boot, no polling), phone week view
  (7-day strip + horizontally scrollable timeline with sticky gutter), month pill wrapping and
  `+N` overflow, large-font topbar, landscape compact header, German created-at formatting,
  and series-box secondary button contrast. JS core split into three strings to stay under the
  JVM 64 KB string-constant limit.
- Fixture-based QA via CDP mock: day (incl. empty day, overlap, all-day), week (7 days,
  all-day row, selected-day centering), month (overflow `+N`), detail sheet, series dialog,
  delete confirm, create validation, loading, error/retry, empty month, selected-date
  preservation, Android back, and navigation away cleanup (timetable page unaffected).
- Large-font (1.3) and landscape layout were checked before the last CSS tweaks.
- Post-audit fixes on top of `27ca257`: `eventsources` is now the single owner of source
  classification (plugin fetch uses exact ids only), `loadData` waits for eventsources before
  computing the cache key, the boot observer makes a final activation attempt at its 12 s
  deadline and always disconnects, and dead landscape/max-width CSS overrides were corrected.
  Calendar unit tests and a Node `--check` on client/form JS pass.

Still pending:

- Rebuild/install after the final CSS tweaks; re-check landscape and large font on the final
  build; check the series secondary button.
- Verify Original IServ Mode on/off on the device and leave the preference off.
- Run full `testDebugUnitTest`, `lintDebug` (JDK 17), `assembleDebug`, `installDebug`; compare
  against baseline 263 tests / lint 0 errors 27 warnings.
- Add fixture-only screenshots, finish `docs/STATUS.md` / `AGENTS.md`, commit and push, final
  audit, final handover.

## Open problems

- `main` still lacks Printing/Mail/Kanäle/Tagesband-Profile (documented conflict).
- Real recurring/attendee edit/delete must not be tested on this real account; fixture-only,
  documented as unverified on real data.
- IServ calendar has no attachments field; detail sheet cannot show attachments.
