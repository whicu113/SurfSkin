# AGENTS.md — AI Agent Handoff Guide for SurfSkin

This file documents the architecture, implemented features, critical constraints, verification status, and known unverified edge cases for `SurfSkin` (GitHub: `https://github.com/whicu113/SurfSkin`). Read this before modifying code.

---

## 1. Project Overview & Tech Stack

- **Purpose:** Android app (`com.monkee.iservplan`) acting as a personalized timetable viewer, smart school alarm, break reminder, and optional Wikipedia feed around a school's IServ portal.
- **Language & UI:** Kotlin, Jetpack Compose (BOM `2024.09.03`, Material 3, `material-icons-extended`), `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **Key Dependencies (`app/build.gradle.kts`):** `androidx.webkit:webkit:1.12.0`, `androidx.work:work-runtime-ktx:2.9.1`, `junit:junit:4.13.2`, `org.json:json:20240303`. No image-loading library (feed thumbnails use `HttpURLConnection` + `LruCache`).
- **Git Branches (current workspace, 19.12.2026):**
  - **Checked-out branch:** `freebuff/next-task-for-github-repo` at `d3eafe6` (`Docs: Printing project handoff`). This clone has **no Git remote** and **no local or remote `feat/printing` ref**. The branch contains the previous printing commits and the Tagesband/friend-profile commits (`9a6f3e9`, `bca8721`). All fixes from 19.12.2026 are uncommitted working-tree changes. Integration into a `feat/printing` branch has not been done.
  - **Base commit:** `6151946` (`refs/freebuff/landing/.../base`). `main` is not checked out in this clone and was not modified.

---

## 2. File & Package Map

```text
app/src/main/
├── AndroidManifest.xml                  # Permissions + AlarmRingingActivity, AlarmService, SchoolAlarmReceiver
├── java/com/monkee/iservplan/
│   ├── MainActivity.kt                  # Single-activity entry; switches between SetupScreen & MainScreen
│   ├── model/Models.kt                  # Lesson, LessonStatus, UserCourse, CourseSuggestion
│   ├── data/
│   │   ├── JsInjector.kt                # CSP-safe CSS/JS injection, DOM filtering, extraction, AndroidBridge calls
│   │   ├── PlanParser.kt                # JSON parsing, autocomplete ranking, default time lookup, alarm & break math
│   │   └── PrefsManager.kt              # SharedPreferences wrapper (courses, cached plan, alarm & break settings)
│   ├── alarm/
│   │   ├── SchoolAlarmScheduler.kt      # AlarmManager.setAlarmClock, evening/morning/break scheduling, notifications
│   │   ├── SchoolAlarmReceiver.kt       # BroadcastReceiver for triggers, evening/morning goAsync() sync, boot/time
│   │   ├── AlarmService.kt              # Foreground service (mediaPlayback) playing USAGE_ALARM audio + vibration
│   │   ├── AlarmRingingActivity.kt      # Lockscreen full-screen Compose ringing UI (Stop / Snooze 10m)
│   │   └── BackgroundPlanSyncWorker.kt  # WorkManager CoroutineWorker + HeadlessPlanFetcher (off-screen WebView)
│   └── ui/
│       ├── theme/{Color,DesignTokens,Theme}.kt  # Cobalt/Slate palette, AppSpacing/AppRadius/AppSizes/AppAnim
│       ├── components/AppComponents.kt  # AppStatusPill, AppSegmentedSwitch, AppStateCard, AppSkeletonSchedule, AppSettingsToggleRow
│       └── screens/
│           ├── SetupScreen.kt           # Course search, live autocomplete with teacher/room, LF vs BF badges
│           ├── MainScreen.kt            # 3-tab host (Mein Plan / IServ / Feed), WebView, SettingsSheet, Debug menu
│           └── DoomscrollFeed.kt        # Endless German Wikipedia summary feed + hoisted DoomscrollFeedState
└── test/java/com/monkee/iservplan/
    └── PlanParserAndInjectorTest.kt     # 11 JVM unit tests
```

---

## 3. How Core Systems Work (and Critical Gotchas)

### A. IServ DOM Filtering & Strict CSP (`JsInjector.kt`)
- **Strict CSP:** The IServ portal sends `Content-Security-Policy: default-src 'self' 'unsafe-eval'` on authenticated pages. Inline `<style>` tags (`document.createElement('style')`) are **blocked** by Chromium.
  - **Solution in place:** Always inject CSS via `doc.adoptedStyleSheets` (`new CSSStyleSheet()`). Timetable hiding uses the SurfSkin class `.isp-hide`; inline `display` is only overridden when the element already has an inline `display` with `!important`, and the original inline value and priority are saved in `data-isp-orig-display` / `data-isp-orig-display-priority` with a `data-isp-display-saved` marker. Cleanup restores those values and removes the markers/classes without touching unaffected IServ elements. **Never** revert to `<style>` injection.
- **Page-scoped timetable filtering:** Timetable filtering runs only on explicit IServ routes: `/iserv/timetable`, `/iserv/dsa-timetable/timetable`, `/iserv/plan`, `/iserv/vertretungsplan`, `/iserv/stundenplan` (exact path match, trailing slash ignored). Login, print, Files and all other pages run cleanup. Never use substring matching for `/plan` or `/timetable`.
- **Kotlin Raw String Escaping:** `JsInjector.kt` embeds JS inside Kotlin `"""..."""`. Any literal JS `$` (regex anchors, `$1`, etc.) **must** be written as `${'$'}` or Kotlin will interpolate/fail compilation.
- **Case-Strict Course Matching (`checkSubjectMatch`):**
  - On the target school's timetable, **UPPERCASE** = Leistungsfach (`E1`, `M3`, `PH`, `EK`) and **lowercase** = Basisfach (`e 1`, `ph`, `d3`, `s3`, `mu2`). Never make subject matching case-insensitive!
  - Teacher disambiguation is supported (`s3 (Mr)` vs `s3 (Hr)`). `parseUserCourseEntry` splits subject vs teacher (`"s3 mr"` or `"s3 (Mr)"`), matching against `.teacher` / `.substitutionTeacher` / card tokens.
- **Left-Side Period + Time Columns (`buildCombinedPeriodLabel`):**
  - The IServ timetable tables have **3 left columns** (`Stunde | Beginn | Ende`) with `rowspan="2"` on `09:45`/`11:15` (periods 03–04) and `16:05`/`17:35` (periods 10–11).
  - `JsInjector.kt` tracks `activeSpanTexts` across `rowspan` rows and combines all left-column parts (e.g. `"01 07:55 08:40"`, `"3-4 09:45 11:15"`) instead of overwriting `rowPeriodLabel` with the last column (`Ende`).
- **Inactive Hidden Tabs:** IServ keeps inactive tab tables in the DOM (`offsetParent === null` / `display: none`). `JsInjector.kt` still filters hidden tables visually, but only counts visible tables in `total`/`cancelled`/`weeklyLessons` so totals aren't doubled.

### B. Native Schedule, Default Time Table & Day Selection (`PlanParser.kt`, `MainScreen.kt`)
- **Default Landing View:** `MainScreen` defaults to `VIEW_MODE_NATIVE` (`Plan`), except when `isAuthPage == true` (`/login` or `/auth/auth`), so the WebView login screen stays visible until signed in.
- **Default Period Lookup (`resolvePeriodTime`):** Extracts explicit `HH:MM` times from DOM `period` text and falls back to the default bell schedule (`01`: `07:55–08:40`, `02`: `08:45–09:30`, `03`: `09:45–10:30`, `04`: `10:30–11:15`, `05`: `11:30–12:15`, `06`: `12:20–13:05`, `07/Mittagspause`: `13:05–14:20`, `08`: `14:20–15:05`, `09`: `15:10–15:55`, `10`: `16:05–16:50`, `11`: `16:50–17:35`).
- **School Start Summary (`summarizeDayStart`):** Computes the earliest non-cancelled lesson on the selected day (`DayStartSummaryCard`) so cancelled morning classes immediately show the delayed arrival time.
- **Weekday Selection (`buildAvailableDays`, `resolvePreferredDay`):** Keeps all 5 core weekdays (`Montag`–`Freitag`) whenever standard weekdays exist, and auto-selects today (`LocalDate.now()`, weekend → `Montag`) until the user taps another day tab.

### C. Smart School Alarm, Evening Check, Morning Sync & Break Reminders (`alarm/`)
- **Why `AlarmManager.setAlarmClock` instead of System Clock Intent:** Android's `AlarmClock.ACTION_SET_ALARM` cannot modify or delete existing alarms in the system Clock app without creating duplicates on every schedule change. `SchoolAlarmScheduler` manages a single exact `setAlarmClock` alarm (with an optional *"In System-Uhr anlegen"* shortcut).
- **Alarm Lifecycle:**
  - `calculateNextWakeAlarm`: Finds the next future wake time (`firstActiveStart - alarmLeadMinutes`, default `90` min) across `0..7` days, skipping fully cancelled days and weekends.
  - `AlarmService` runs as a `mediaPlayback` foreground service using `AudioAttributes.USAGE_ALARM` + `VibrationEffect` + `FullScreenIntent` (`AlarmRingingActivity` over lockscreen). Stopping an alarm automatically triggers `syncAlarm` for the next school day.
  - **22:00 Evening Check (`ACTION_EVENING_CHECK`):** Configurable (`20:00`–`23:00`, default `22:00`). Uses `goAsync()` + partial `WakeLock` + `HeadlessPlanFetcher` (10s timeout) to refresh IServ, re-sync the alarm, verify `isAlarmArmedInSystem`, and post a `VISIBILITY_PUBLIC` confirmation notification with tomorrow's wake time, school start, and first subject.
  - **Pre-Alarm Morning Sync (`ACTION_MORNING_SYNC`):** Scheduled 40 minutes before `wakeEpochMillis` so overnight cancellations can still postpone the alarm before it rings.
  - **Periodic Background Sync (`BackgroundPlanSyncWorker`):** `WorkManager` periodic job every 4 hours (`NetworkType.CONNECTED`) only when `alarmEnabled || breakNotificationsEnabled`, running an off-screen `WebView` (`HeadlessPlanFetcher`, `loadsImagesAutomatically = false`) that reuses persisted WebView cookies and destroys itself in `finally`.
- **Break Reminders (`calculateNextBreakNotification`):**
  - Opt-in toggle (`breakNotificationsEnabled`) in `SettingsSheet`.
  - Fires **only** when at least one active (`!= CANCELLED`) lesson occurred earlier that same day (`i >= 1` in sorted active lessons).
  - Skips `0`-minute back-to-back Doppelstunden (`gapMinutes <= 0`). For `1..20` min breaks, notifies at `prevLesson.endTime`; for longer gaps (`Mittagspause` / `Freistunde`), notifies `15 min` before `nextLesson.startTime`.
  - Auto-deletes **5 minutes after `nextStartTime`** via both `NotificationCompat.Builder.setTimeoutAfter(...)` and a backup `ACTION_BREAK_EXPIRE` alarm, while chaining the next break immediately on fire.
- **Settings vs Developer Options Separation:** All user-facing alarm/break toggles and missing-permission prompts (`SCHEDULE_EXACT_ALARM`, `USE_FULL_SCREEN_INTENT` on API 34+, `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`) live in `SettingsSheet`; **Developer Options** (formerly `Debug-Menü`) inside `SettingsSheet` holds the `FEED & REDDIT MEMES` controls (`redditMemesEnabled` toggle, removable subreddit `InputChip`s, custom subreddit input), live diagnostics, and test triggers (*5s Test-Wecker*, *Abend-Bestätigung testen*, *Pausen-Erinnerung testen*, *Hintergrund-Plan-Sync jetzt starten*).

### D. Doomscroll Feed (`DoomscrollFeed.kt`)
- **Default Behavior (Wikipedia-only):** Fetches random German Wikipedia summaries via a single MediaWiki Action API batch request (`WIKI_BATCH_URL`, `grnlimit=15`), avoiding HTTP 429 rate limits; filters out disambiguations, invalid `pageid <= 0`, and short stubs (`extract.length < 70`).
- **Opt-in Reddit Memes (`PrefsManager.redditMemesEnabled`, `PrefsManager.memeSubreddits`):** Disabled by default (`false`). When enabled in **Developer Options**, interleaves static image memes (`.jpg`/`.jpeg`/`.png`, no NSFW/spoiler/stickied/quarantine, `BLOCKED_WORDS` title filter) from configured subreddits (default `wholesomememes`, `memes`, plus any user-added subreddits).
  - Tries `https://old.reddit.com/r/<sub >/hot.json?limit=30&raw_json=1` first and automatically falls back to `https://meme-api.com/gimme/<sub>/15` when Reddit returns non-200 (e.g., 403/404 on mobile/unauthenticated requests).
  - Memes render uncropped (`ContentScale.FillWidth`) once loaded, while Wikipedia thumbnails use a fixed `180.dp` `ContentScale.Crop` container. `imageCache` is memory-sized (`1/8` max heap in KB) with `RGB_565` decoding.
- **State Hoisting:** `DoomscrollFeedState` and `LazyListState` are hoisted in `MainScreen` so switching tabs (`Plan` ↔ `IServ` ↔ `Feed`) preserves loaded cards and scroll offset; `updateFeedConfig` refreshes the feed when Developer Options change.
- **Security:** `AndroidManifest.xml` sets `usesCleartextTraffic="false"`; `ensureHttpsUrl` upgrades any `http://`/`//` URLs to `https://`.

---

## 4. Verification Status

### Confirmed Working (Verified After Final Edits, 19.12.2026)
1. **Unit Tests (`.\gradlew.bat testDebugUnitTest --console=plain`, Windows Git Bash via `cmd //c`, JDK from Android Studio JBR, Android SDK 35, working tree on `freebuff/next-task-for-github-repo`):** `189/189` passing (`0` failures, `0` errors, `0` skipped) across 30 test classes. This includes the existing parser/alarm/break, case/trade, history/recap and Tagesband tests plus the printing suites (`MainChromePolicyTest`, `IservPrintParserTest`, `PrintSubmitGateTest`, `PrinterCapabilityDisplayPolicyTest`, `PrinterProfileFamilyGrouperTest`, `IppClientAndPolicyTest`, `IppCodecAndCapabilitiesTest`, `PrintDisplayFormatterTest`, `PrintDiagnosticFormatterTest`, `PrintConfirmationFormatterTest`), `IservWebPagePolicyTest`, and `JsInjectorScriptBehaviorTest` (runs the generated JS visibility and route helpers in Node.js).
2. **Android Debug Build (`.\gradlew.bat assembleDebug --console=plain`, 19.12.2026):** `BUILD SUCCESSFUL` (`app-debug.apk`, 22,862,669 bytes, ca. 22 MB); no compile errors. `adb install -r` on the connected `A142` succeeded and kept app data and the authenticated IServ session.
3. **Live Device UI (`adb` + `uiautomator dump` + read-only CDP DOM on `A142`, final APK):**
   - Verified 3-tab bar (`Plan (32)`, `IServ`, `Feed`) and Tagesband `Mein Plan`: lessons, start/end times, cancellation badges and day switching (`Montag` → `Dienstag`) work.
   - Verified `Freunde & Profile` sheet lists `Ich`, existing friend profiles and `Freund hinzufügen`.
   - Verified printing flow: **Mehr → Drucken** shows the exact empty state `Kein Dokument zum Drucken` / `Öffne in IServ ein Dokument und starte dort den Druckvorgang.` / `Dokument in IServ öffnen`; the button opens `/iserv/file/-/Files` directly.
   - Verified Files page header `Dateien` + `IServ` subtitle, no timetable course strip and no SurfSkin banner; DOM `table#files` has 14 rows, all visible, `ispHideCount=0`, `savedDisplayCount=0`, `bannerPresent=false`.
   - Verified timetable route `/iserv/dsa-timetable/timetable` renders `Mein Stundenplan`, course strip and filter icon; the timetable banner/filter remain active only on that route. The page showed IServ's school restriction message for that route (`Der Stundenplan wurde von der Schule derzeit nicht für Eltern und Schüler freigegeben.`).
   - Verified printing overview/detail fixture flow: search, `Einzelner Drucker` / `Drucker-Gruppe (ungeprüft)` labels, selected-printer summary, copies 1 → 3, collapsed/expanded `Technische Details`, and single-line `Demo deaktiviert`; debug-only `data-unknown` appears only inside expanded diagnostics.
   - Verified Android Back: printer detail → overview, print overview → native Tagesband, WebView timetable → native app.
   - Verified app process logcat: no `FATAL EXCEPTION`, app `AndroidRuntime` crash, `Exception`, `PrintSubmit` or `Print-Job` entries.
4. **JS/CSP Behavior Tests:** `JsInjectorScriptBehaviorTest` runs the generated JS in Node.js and verified original `display:none` / `flex` / `block`, missing inline display, `!important` priority save/restore, repeated hide/cleanup, match restore, `unmarkAll`, dynamically added elements and legacy unsaved markers. Earlier headless Chromium CSP/DOM testing covered `adoptedStyleSheets`, case separation and rowspan extraction; the current `JsInjector.kt` safety changes are covered by the JVM and Node-backed tests above.

### Not Yet End-to-End Verified (Needs Real-World / Manual Testing)
1. **Overnight / Doze Real-Time Execution on Device:**
   - Real timed firing of `AlarmManager.setAlarmClock` after hours of deep Doze with the screen locked and app swiped from Recents has **not** been waited out in real time (only calculation unit tests + 5s test-alarm plumbing were built).
   - `ACTION_EVENING_CHECK` (22:00), `ACTION_MORNING_SYNC` (`wake - 40m`), and `BackgroundPlanSyncWorker` (`4h` WorkManager periodic run) while the app is killed & screen off have **not** been end-to-end verified on device; in particular, `HeadlessPlanFetcher` assumes IServ WebView session cookies are still valid and `/iserv/timetable` finishes AJAX within `10–14s`.
   - `BreakReminder` real-time 5-minute `setTimeoutAfter` + `ACTION_BREAK_EXPIRE` auto-dismissal on lockscreen has only been unit-tested (`calculateNextBreakNotification`), not waited out in real time on device.
2. **Doomscroll Offline / Error UI Live Check:**
   - Offline error `AppStateCard` and retry footer in `DoomscrollFeed.kt` were audited in code, not tested live on `A142` in Airplane Mode.
3. **Printing module live verification (working tree):**
   - **No real print job and no IServ form submission was ever tested or triggered.**
   - Live DOM verification against an open `/iserv/job/...` print preparation page has **not** been done. The A142 pass verified the Files page, empty print state, fixture preview overview/detail and timetable route only.
   - The print confirmation dialog was **not opened** on the A142 because device testing must not open or submit it. Its layout and gate wiring are covered by source review and JVM tests only.
   - The `Prüfe …` refresh label is implemented and covered by code/tests, but refresh completed too fast to reliably capture the exact label on the device; the disabled/transitional state was observed and returned to normal.
   - A transient `net::ERR_NAME_NOT_RESOLVED` can occur on the first WebView load after a cold start; retrying works. No app crash was logged.
   - Manual read-only verification steps are in `docs/PRINTING_HANDOFF.md` section E. Never click `#print_actions_print` or "Druckauftrag senden".
4. **Branch integration:**
   - All 19.12.2026 fixes remain uncommitted on `freebuff/next-task-for-github-repo`. No `feat/printing` ref exists in this clone; integration/commit requires explicit authorization.

---

## 5. Build, Test & Deploy Commands (Windows PowerShell)

```powershell
# Run unit tests + build & install debug APK on connected ADB device
.\gradlew.bat testDebugUnitTest installDebug --console=plain

# ADB binary location on this workstation
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices -l
```

- Always keep `usesCleartextTraffic="false"` and CSP-safe `adoptedStyleSheets` in `JsInjector.kt`.
- When editing `MainScreen.kt` or `PlanParser.kt`, re-run `.\gradlew.bat testDebugUnitTest` to keep all parser/alarm/break tests green.

---

## 6. Implemented Case Opening, Inventory, Collection, QR Trading & Backup System
- See [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md) for the complete architecture, Schema 1–4 migrations (`filesDir/surfskin_case_v1.json` + `.bak` + `filesDir/locker_backups/`), `SECURE` (4-scan) and `QUICK` (2-scan) QR trading protocols, backup/restore merge rules, and honest security limitations.
- See [docs/CASE_SYSTEM_PLAN.md](docs/CASE_SYSTEM_PLAN.md) for the original phased integration plan (`feat/case-system`).

---

## 7. Printing Module (working tree on `freebuff/next-task-for-github-repo`; `feat/printing` integration pending)

- **Entry point:** **Mehr → Drucken** in `MainScreen.kt` (`VIEW_MODE_PRINT = 5`). In print mode `MainChromePolicy` hides the outer `TopAppBar`, the mode switch bar and the bottom `TagesbandBottomTabBar`. System Back in print mode returns to `VIEW_MODE_NATIVE`; `PrinterProfileDetailScreen` handles Back to return to the printer overview.
- **IServ integration (`printing/iserv/`):**
  - Uses only the existing authenticated `WebView` via `IservPrintWebBridge`/`IservPrintSession`. No second WebView, no `CookieManager` reads, no passwords, no own login, no HTTP POST construction.
  - `IservPrintExtractor` read script extracts profiles/rooms/copies/page metadata from `/iserv/job/...` without reading `document.cookie`, `#print__token`, `#jobname` or usernames. Mutating scripts guard `window.top === window.self`, `/iserv/job/`, `table.printerchoice` and the IServ print form.
  - `IservPrintParser` parses live JSON and anonymized fixtures; profiles with blank `runtimeValue` are skipped. `costText` is always `PrintJob.COST_UNKNOWN_LABEL` unless cost data is proven.
  - `PrintSubmitGate` requires an explicit, single-use `SubmitConfirmationToken` created by `prepareConfirmation(profile, copies, isFixturePreview)`; rejects missing/cancelled/stale/duplicate/in-flight tokens, fixture mode, disabled/blank profiles and `copies < 1`. The UI only opens `PrintConfirmDialog` when a token exists, and only the explicit confirm action calls `triggerNativePrintSubmit`.
- **Grouping & capabilities (`printing/core/`):** `ProfileLabelHints` extracts known suffix hints; `PrinterProfileFamilyGrouper` groups only inside the same room with variant evidence and keeps ambiguous duplicates (`Oki AirPrint`) separate. `CapabilitiesEngine` maps IPP attributes to SUPPORTED/NOT_REPORTED/UNKNOWN; `PrinterCapabilityDisplayPolicy` labels the origin of every row and never turns missing data into "unsupported".
- **Read-only IPP (`printing/ipp/`, `printing/security/`):** `IppClient` only encodes `Get-Printer-Attributes`; `IppAddressPolicy` allows only private/link-local targets; `IppTransport` has byte limits and no redirects. Self-signed certs use connection-scoped TOFU pinning; pins persist in `SharedPreferencesTofuPinStore` (`surfskin_printing_tofu_pins`). The detail UI displays host, subject and SHA-256 fingerprint before confirmation and shows expected/actual fingerprints on mismatch. Manual IPP URIs/results are session-only.
- **Safety invariant:** never click `#print_actions_print`, never submit a print form, never send an IPP Print-Job, never test with real printers or school accounts. Tests use JVM fakes/fixtures only. See [docs/PRINTING_HANDOFF.md](docs/PRINTING_HANDOFF.md) and [docs/PRINTING_PLAN.md](docs/PRINTING_PLAN.md).
