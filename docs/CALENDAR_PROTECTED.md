# Calendar 2.0 – Protected Functionality and Integration Boundary

Date: 20.12.2026. Branch: `feat/calendar-2` (base `feat/communication-modern` `631fe86`).

## Baseline

Part A2 on `631fe86`: `testDebugUnitTest` 263/263 in 34 classes, `lintDebug` (JDK 17) 0 errors /
27 warnings, `assembleDebug` and `installDebug` green on A142. Nothing in this list may be weakened.

## Existing architecture relevant to the calendar

- `MainScreen.kt` owns one persistent `WebView` (`AndroidView`) for the whole app. It keeps cookies
  and the IServ session alive while native screens (Plan, Mail, Kanäle, Feed, Locker, Print) are
  drawn over it.
- `viewMode` selects native Plan, Web, Feed, Inventory, Collection, Print, Mail, Channels. The bottom
  navigation is `Plan | Mail | Kanäle | Mehr`. IServ Web is reachable via Mehr → „IServ Web-Ansicht“
  and via `onOpenIservWeb`; Files via `openIservFiles`. We do not add or alter navigation entries.
- `originalIservMode` (Original IServ Mode) disables all injection and reloads the WebView. It must
  keep showing raw IServ, light native pages included.
- Timetable injection: `MainScreen.triggerFilter` evaluates `JsInjector.buildFilterScript(...)`. The
  script is a singleton `window.__isp`; `runAll()` returns after `cleanupTimetableUi()` when the route
  is not a timetable route. It never touches the calendar route (`/iserv/calendar` tested false).
- Other existing WebView mechanisms: `JsInjector.buildSmartNavigateToPlanScript()`,
  `buildSmartNavigateToFilesScript()`, `AndroidBridge` callbacks for lesson extraction, and
  `IservPrintSession` (Print uses native Android IPP, not WebView print).
- `IservWebPagePolicy` and `MainChromePolicy` are pure Kotlin policies with existing tests

## Files that must not be modified

- `app/src/main/java/com/monkee/iservplan/data/JsInjector.kt` (timetable CSS/JS, filter logic).
- `MainScreen.kt` except the smallest isolated calendar integration points listed below.
- `TagesbandScreen.kt`, `TagesbandLayout*.kt`, `SubjectColorManager.kt`, `PlanParser*`,
  `BackgroundSyncManager*`, alarm/evening/break scheduling, friend/profile code.
- Everything under Mail/Kanäle/Communication (`communication/`, `mail/`, `channels/`), scheduled
  send, snooze, digest, outbox, work manager.
- Everything under Printing (`printing/`, `IservPrintParser`, `PrintSubmitGate`, print UI/session).
- Locker/case/collectible/QR trade code, Wikipedia/Reddit feed code, backup code, settings and
  developer diagnostics.
- Shared theme (`ui/theme/Color.kt`, `DesignTokens.kt`, `Theme.kt`), `ui/components/AppComponents.kt`
  and global styling. We only read the tokens; we do not change them.
- `gradle/gradle-daemon-jvm.properties` (never commit a change).

## Planned isolated integration points (MainScreen.kt only)

1. `CalendarSkin` call on page lifecycle: after page finish / visible commit / history update, if
   `!originalIservMode` and not auth/print, evaluate `CalendarSkin.buildScript()` on a calendar route
   (`/iserv/calendar`, `/iserv/calendar/`, `/iserv/calendar/create`, `/iserv/calendar/edit`) and
   `CalendarSkin.buildCleanupScript()` on other routes (no-op unless our root exists). The calendar
   script itself has a route guard, so injection on a wrong page fails safe and cleans up.
2. Auto-navigation to Plan (`autoNav`) must not hijack a calendar route. A single extra condition
   `!CalendarSkin.isCalendarRoute(url)` prevents the existing redirect from pulling users out of
   the calendar during the first WebView load.
3. Android back in WebView mode: when the current URL is a calendar route, first ask
   `window.__surfskinCalendar.handleBack()`; only if it returns false, run the existing `goBack()`
   path. Back inside the calendar closes detail/create overlays or returns Week/Month to Day.
   All other pages keep the old back behavior.

Everything else is implemented inside the new dedicated package `com.monkee.iservplan.calendar`
(Kotlin) with an isolated WebView overlay root `#surfskin-calendar` and adopted stylesheets scoped to
`html.surfskin-cal-active` / `html.surfskin-cal-form-page`.

## Regression protection checklist

- Existing tests must stay at or above 263 passing; no test is deleted or weakened.
- `JsInjector` tests must still prove `/iserv/calendar` is not a timetable route.
- Original IServ Mode reloads the untouched native page; our root/sheets/classes are removed by
  `buildCleanupScript()` and a reload has no injection when `originalIservMode` is true.
- Navigating out of the calendar unloads the page; `buildCleanupScript()` additionally removes
  roots/sheets/classes if the page stays alive (SPA/history).
- Native create/edit form DOM is kept intact while restyled; all writes go through IServ's real
  POST endpoints/forms. No local success simulation.
