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
- Next: implement dedicated `com.monkee.iservplan.calendar` module + isolated MainScreen hooks.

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

## Milestone 3 – Device QA, visual review, docs (next)

- Build + installDebug on A142; verify real calendar injection/cleanup, real quick-create/edit/
  delete with new `SURFSKIN-TEST` events only and full cleanup.
- Fixture-based visual review (portrait, landscape, large font) via CDP; fix issues.
- Run full unit tests, lintDebug (JDK 17), assembleDebug, installDebug; regressions check.
- Update `docs/STATUS.md`, `docs/CALENDAR_*`, `AGENTS.md`; final audit; push; handover.

## Open problems

- `main` still lacks Printing/Mail/Kanäle/Tagesband-Profile (documented conflict).
- Real recurring/attendee edit/delete must not be tested on this real account; fixture-only,
  documented as unverified on real data.
- IServ calendar has no attachments field; detail sheet cannot show attachments.
