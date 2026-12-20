# AGENTS.md — AI Agent Handoff Guide for SurfSkin

This file documents the architecture, implemented features, critical constraints, verification status, and known unverified edge cases for `SurfSkin` (GitHub: `https://github.com/whicu113/SurfSkin`). Read this before modifying code.

---

## 1. Project Overview & Tech Stack

- **Purpose:** Android app (`com.monkee.iservplan`) acting as a personalized timetable viewer, smart school alarm, break reminder, optional Wikipedia/Reddit feed, IServ printing, Mail & Kanäle (demo + WebView fallback), and case-opening/trading game around a school's IServ portal.
- **Language & UI:** Kotlin, Jetpack Compose (BOM `2024.09.03`, Material 3, `material-icons-extended`), `minSdk = 26`, `compileSdk = 35`, `targetSdk = 35`.
- **Key Dependencies (`app/build.gradle.kts`):** `androidx.webkit:webkit:1.12.0`, `androidx.work:work-runtime-ktx:2.9.1`, `junit:junit:4.13.2`, `org.json:json:20240303`. No image-loading library (feed thumbnails use `HttpURLConnection` + `LruCache`).
- **Git Branches (current workspace, 20.12.2026):**
  - **Checked-out branch:** `feat/integration`, created from `origin/feat/communication-modern` (`631fe86`) with `feat/calendar-2` (`73aeec4`, `b672f91`) cherry-picked cleanly (`7c4d032`, `400fa61`), plus direct **Kalender** in **Mehr** (`c7b151b`), read-only Matrix `IservMatrixChatRepository`, and shared Tagesband UI helpers for Mail/Kanäle/Printing. `main` (`4019fca`) is untouched.
- **Progress log:** [docs/INTEGRATION_PROGRESS.md](docs/INTEGRATION_PROGRESS.md). Real Mail/Kanäle CDP findings: [docs/MAILCHANNELS_REAL_FINDINGS.md](docs/MAILCHANNELS_REAL_FINDINGS.md).
  - `gradle/gradle-daemon-jvm.properties` forces Java 25 in this workspace; for `lintDebug` on JDK 17 it must be temporarily removed/restored (never commit a change to it).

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
│   │   ├── PrefsManager.kt              # SharedPreferences wrapper (courses, cached plan, alarm, feed, communication prefs)
│   │   └── communication/               # Mail & Kanäle: models, fake data, WebView fallback, outbox, snooze, reminders, date detection, policies
│   ├── alarm/
│   │   ├── SchoolAlarmScheduler.kt      # AlarmManager.setAlarmClock, evening/morning/break scheduling, notifications
│   │   ├── SchoolAlarmReceiver.kt       # BroadcastReceiver for triggers, evening/morning goAsync() sync, boot/time re-arm
│   │   ├── AlarmService.kt              # Foreground service (mediaPlayback) playing USAGE_ALARM audio + vibration
│   │   ├── AlarmRingingActivity.kt      # Lockscreen full-screen Compose ringing UI (Stop / Snooze 10m)
│   │   ├── BackgroundPlanSyncWorker.kt  # WorkManager CoroutineWorker + HeadlessPlanFetcher (off-screen WebView)
│   │   └── CommunicationWorkers.kt      # ScheduledSendWorker, SnoozeRestoreWorker, ReminderNotifyWorker
│   ├── printing/                        # IServ printing module (see docs/PRINTING_HANDOFF.md)
│   ├── cases/                           # Case opening, inventory, QR trading, backups (see docs/CASE_SYSTEM.md)
│   └── ui/
│       ├── theme/{Color,DesignTokens,Theme}.kt  # Cobalt/Slate palette, AppSpacing/AppRadius/AppSizes/AppAnim
│       ├── components/AppComponents.kt  # Shared cards, badges, section headers, bottom nav, toggles
│       └── screens/
│           ├── SetupScreen.kt           # Course search, live autocomplete with teacher/room, LF vs BF badges
│           ├── MainScreen.kt            # Tab host (Plan / Mail / Kanäle / Feed / Mehr), WebView, sheets, Developer Options
│           ├── MailScreen.kt            # Native demo mail + WebView fallback, compose, scheduled, snooze, search
│           ├── ChannelsScreen.kt        # Native demo Kanäle + WebView fallback, reactions, replies, pin/mute
│           ├── CommunicationShared.kt   # Shared communication UI components/fallback screen
│           └── DoomscrollFeed.kt        # Endless German Wikipedia summary feed + Reddit memes (Developer Options opt-in)
└── test/java/com/monkee/iservplan/      # 34 JVM test classes (263 tests)
```

---

## 3. How Core Systems Work (and Critical Gotchas)

### A. IServ DOM Filtering & Strict CSP (`JsInjector.kt`)
- **Strict CSP:** The IServ portal sends `Content-Security-Policy: default-src 'self' 'unsafe-eval'` on authenticated pages. Inline `<style>` tags are **blocked** by Chromium.
  - **Solution in place:** Always inject CSS via `doc.adoptedStyleSheets` (`new CSSStyleSheet()`). Timetable hiding uses the SurfSkin class `.isp-hide`; inline `display` is only overridden when the element already has an inline `display` with `!important`, and the original inline value and priority are saved in `data-isp-orig-display` / `data-isp-orig-display-priority` with a `data-isp-display-saved` marker.
- **Page-scoped timetable filtering:** Runs only on explicit IServ routes: `/iserv/timetable`, `/iserv/dsa-timetable/timetable`, `/iserv/plan`, `/iserv/vertretungsplan`, `/iserv/stundenplan` (exact path match, trailing slash ignored). Never use substring matching for `/plan` or `/timetable`.
- **Kotlin Raw String Escaping:** Any literal JS `$` in `JsInjector.kt` must be written as `${'$'}`.
- **Case-Strict Course Matching (`checkSubjectMatch`):** UPPERCASE = Leistungsfach, lowercase = Basisfach. Never make subject matching case-insensitive. Teacher disambiguation is supported (`s3 (Mr)` vs `s3 (Hr)`).
- **Left-Side Period + Time Columns:** Combine all left-column parts across `rowspan` rows (`buildCombinedPeriodLabel`).
- **Inactive Hidden Tabs:** Still filter hidden tables visually, but only count visible tables in totals.

### B. Native Schedule, Default Time Table & Day Selection (`PlanParser.kt`, `MainScreen.kt`)
- **Default Landing View:** `MainScreen` defaults to `VIEW_MODE_NATIVE` (`Plan`), except when `isAuthPage == true`.
- **Default Period Lookup (`resolvePeriodTime`):** Extracts explicit `HH:MM` from DOM `period` text and falls back to the bell schedule (`01`: `07:55–08:40`, `02`: `08:45–09:30`, `03`: `09:45–10:30`, `04`: `10:30–11:15`, `05`: `11:30–12:15`, `06`: `12:20–13:05`, `07/Mittagspause`: `13:05–14:20`, `08`: `14:20–15:05`, `09`: `15:10–15:55`, `10`: `16:05–16:50`, `11`: `16:50–17:35`).
- **School Start Summary, Weekdays:** earliest non-cancelled lesson; core weekdays Montag–Freitag with today auto-selected (weekend → Montag).

### C. Smart School Alarm, Evening Check, Morning Sync & Break Reminders (`alarm/`)
- **Exact alarm (`AlarmManager.setAlarmClock`)** managed by `SchoolAlarmScheduler`; `AlarmService` runs as `mediaPlayback` foreground service with USAGE_ALARM audio + vibration + full-screen `AlarmRingingActivity`.
- **Evening Check (`22:00`, configurable `20:00–23:00`)** and **Morning Sync (`wake - 40m`)** via `goAsync()` + partial `WakeLock` + `HeadlessPlanFetcher`; **Periodic Background Sync** every 4 hours via WorkManager when alarm/break notifications are enabled.
- **Break Reminders:** opt-in; only after at least one active lesson earlier that day; skips 0-minute breaks; auto-deletes 5 minutes after `nextStartTime` via `setTimeoutAfter` + `ACTION_BREAK_EXPIRE`.
- **Settings vs Developer Options:** user-facing toggles in `SettingsSheet`; **Developer Options** holds feed controls, diagnostics, alarm/sync tests, `Geplante Nachricht (5 s) testen`, and debug-only `Hintergrund-Test planen (120 s)` plus `FAULT-INJECTION` chips.

### D. Doomscroll Feed (`DoomscrollFeed.kt`)
- **Wikipedia-only default:** random German Wikipedia summaries via one batch request (`grnlimit=15`), filters disambiguations, invalid pageids and stubs (<70 chars).
- **Opt-in Reddit memes:** disabled by default; interleaves image memes from configured subreddits (old.reddit.com then meme-api.com fallback), `BLOCKED_WORDS` filter. State hoisted in `MainScreen`. HTTPS only (`usesCleartextTraffic="false"`).

### E. Mail & Kanäle (`data/communication/`, `ui/screens/MailScreen.kt`, `ChannelsScreen.kt`)
- **Two modes:** `communication_demo_mode=true` → `DEMO_NATIVE` with local demo data/transport (`FakeSchoolData.kt`), nothing leaves the device. Default `false` → `WEBVIEW_FALLBACK`: the existing authenticated IServ WebView handles mail/channels; capabilities mark scheduled send, search and native extras as `UNSUPPORTED`; snooze is `LOCAL_ONLY`. No external IMAP/SMTP/Matrix endpoints are guessed.
- **Real repositories:** `IservMailRepository` / `IservChatRepository` return `WEBVIEW_FALLBACK` capabilities, empty lists and `SendResult.NotSupported`; they never pretend success. `CommunicationExecution` in non-demo mode marks a stray scheduled item `FAILED` with a clear message.
- **Persistence:** atomic JSON files in `filesDir` (+ `.bak` fallback): `communication_outbox_v1.json`, `communication_snooze_v1.json`, `communication_reminders_v1.json`.
- **Background work:** WorkManager unique names `communication_outbox_<id>` (`ScheduledSendWorker`, `NetworkType.CONNECTED`), `communication_snooze_<id>` (`SnoozeRestoreWorker`), `communication_reminder_<id>` (`ReminderNotifyWorker`). `ScheduledSendWorker` handles at-most-once state machine: early runs defer/re-arm (never send before `scheduledAtMillis`), interrupted `SENDING` → `UNKNOWN`, `UNKNOWN` never auto-retried, confirmed failure retried only up to `MAX_RETRIES = 3`.
- **Background policies (`CommunicationBackgroundPolicy.kt`):** `CommunicationWorkPolicy` gives pure, unit-tested rules for deferral, re-arm after boot/start/time change, snooze/reminder rescheduling, debug fault outcomes and notification retention. `CommunicationRuntime.rearmPendingWork()` re-enqueues pending outbox/snooze/reminder work; called from `SchoolAlarmReceiver` (`BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET`, `TIMEZONE_CHANGED`) and `MainScreen` start. For `SENDING` outbox items re-arm uses `ExistingWorkPolicy.KEEP` so an in-flight worker is not cancelled; only `SCHEDULED` items are replaced. Worker-side reschedules use `ExistingWorkPolicy.APPEND_OR_REPLACE`; cancel/delete cancels unique work.
- **Debug fault injection:** `PrefsManager.communicationFaultMode` (`communication_fault_mode`), chips in Developer Options. Honoured only if `FLAG_DEBUGGABLE` **and** `communicationDemoMode`; never affects real sends. `FAILED` → `Fault-Injection: Versand fehlgeschlagen`; `UNKNOWN` → `Fault-Injection: Zustellung unklar`.
- **Security:** no credentials/tokens/message contents in logs. No real IMAP/SMTP credentials are stored in the app today. Never log secrets or message bodies; any future credentials go only in Keystore/EncryptedSharedPreferences with opt-in.
- **Notifications:** channels `communication_outbox`, `communication_snooze`, `communication_digest`, `communication_reminder`; deep-link destinations `mail`, `channels`, `scheduled` (`CommunicationDestinations`). Posting returns `Boolean`; delivered reminders are removed only after posting succeeded, and undelivered snoozes/reminders stay persisted when `POST_NOTIFICATIONS` is missing.
- **Docs:** `docs/MAILCHANNELS_HANDOFF.md` (architecture, device verification, IMAP/SMTP plan, Messenger spike) and `docs/COMMUNICATION_REDTEAM.md` (failure-mode table).

---

## 4. Verification Status

- Branch-Inventur, Archiv-Tags und Merge-Entscheidung: [docs/BRANCHES.md](docs/BRANCHES.md).
- Ehrliche Feature-Matrix mit Retest-Rezepten und offenen Punkten: [docs/STATUS.md](docs/STATUS.md).

### Confirmed Working (after final edits, 20.12.2026)

1. **Unit tests (`testDebugUnitTest` on JDK 17):** `263/263` passing across 34 test classes, including all parser/alarm/break/case/printing suites plus communication suites (`CommunicationOutboxTest`, `CommunicationSchedulingTest`, `CommunicationSnoozeDigestDateTest`, and `CommunicationBackgroundPolicyTest` with 12 regression tests for early-send deferral, re-arm, SENDING keep policy, notification retention, snooze/reminder clock bugs and fault injection).
2. **Lint (`lintDebug` on JDK 17):** `0 errors, 27 warnings`; all remaining warnings are pre-existing/out of scope (e.g. `AppStateCard` ModifierParameter, dependency versions, targetSdk 35, printing, battery-life, obsolete lint check).
3. **Build/install:** `assembleDebug` and `installDebug` succeeded on the connected `A142` (Android 17, wireless ADB) and kept app data.
4. **Device verification of communication background behavior (`A142`, Android 17, 20.12.2026, demo mode, `POST_NOTIFICATIONS` granted, `Europe/Berlin`):**
   - **FAILED injection (5 s):** outbox `FAILED`, `attempts=1`, `lastError=Fault-Injection: Versand fehlgeschlagen`; UI `Fehlgeschlagen` + error; no auto-retry.
   - **UNKNOWN injection (5 s):** outbox `UNKNOWN`, `attempts=1`, `lastError=Fault-Injection: Zustellung unklar`; still `UNKNOWN` after 12 s (no auto-retry); UI `Status unbekannt` with `Angekommen` / `Nicht angekommen`.
   - **Fault mode `Aus`:** normal 5-s test → `SENT`.
   - **Reboot:** 120-s background test (outbox + snooze + reminder) planned, device rebooted before due, app **not** opened after boot. All three jobs were delivered after boot: outbox `SENT attempts=1`; snooze and reminder removed from stores; notifications `Geplant gesendet`, `Termin: Test-Erinnerung`, `Zurückgestellt: Klausur am 14.01. – Raum und Hilfsmittel` present. Pending old snooze/reminder/periodic jobs were re-armed in `dumpsys jobscheduler`; `BREAK_NOTIFY` was re-armed in `dumpsys alarm`.
   - **Force-stop:** after scheduling the 120-s test and `am force-stop`, no package jobs remained in jobscheduler, no process ran, and outbox stayed `SCHEDULED attempts=0` 98 s past due (no delivery). After opening the app, overdue work was re-armed and delivered (`SENT attempts=1`, snooze/reminder removed). In an earlier run reopened before due, the remaining 40 s delay was re-armed and delivered at target. Force-stop is an OS limitation: the app cannot wake until reopened.
   - **Doze:** scheduled test, app backgrounded, battery unplugged, `dumpsys deviceidle force-idle`; 20 s after due in deep Doze (`mWakefulness=Dozing`, `mScreenOn=false`, `mState=IDLE`) outbox was still `SCHEDULED attempts=0` with snooze/reminder pending. After `dumpsys deviceidle unforce` + `battery reset`, deep state became `ACTIVE` and all three jobs were delivered (`SENT attempts=1`, snooze/reminder removed). Delivery is deferred in Doze (documented limitation).
   - **Timezone/clock:** switched to `Asia/Tokyo` (`auto_time_zone=0`; `TIMEZONE_CHANGED` broadcast observed) with target epoch unchanged and outbox `SCHEDULED`; moved clock 10 min back (`auto_time=0`) with no early send (`SCHEDULED attempts=0`); moved clock to target + 5 s → `SENT attempts=1` within ~9 s, snooze/reminder removed. Restored `Europe/Berlin`, `auto_time=1`, `auto_time_zone=1`, device time within 1 s of host.
   - **UI:** Developer Options showed the debug-only background-test button and fault chips; status screens reflected `FAILED`/`UNKNOWN`/`SENT` correctly.
5. **Printing/previous work:** see `docs/PRINTING_HANDOFF.md` and git history; no regressions expected from communication-only changes.

### Not Yet End-to-End Verified / Open (honest list)

1. **Real IMAP/SMTP (steps 3/4):** blocked until the user confirms the school's IMAP/SMTP host works and provides host/credentials plus an explicit test recipient/content. No real endpoint was invented and no real message was sent. Setup screen, `ImapMailRepository` and SMTP wiring are not implemented yet.
2. **Real IServ WebView fallback:** implemented and capability-gated, but no real mail/chat action was triggered on the device (safety rule: no real sends without explicit confirmation).
3. **Messenger/Matrix spike (step 5, report-only):** IServ Messenger uses Matrix; an unofficial SDK (`YONN2222/IservAPI`) obtains a token via session cookies + undocumented `POST /iserv/messenger/authenticate` returning `access_token`, then uses `https://<host>/_matrix/client/v3`. Not an official/stable API; token lifecycle, consent and E2EE are unresolved; not live-tested against a real school host. Recommendation: keep WebView fallback. See `docs/MAILCHANNELS_HANDOFF.md` section 7.
4. **Long-duration real-time runs:** overnight alarm/evening check/morning sync and 4h periodic sync with screen off were not waited out in real time; see printing handoff for printing-specific gaps.
5. **Printing-specific unverified items:** no real print job, no IServ print form submission, no live `/iserv/job/...` DOM check; see `docs/PRINTING_HANDOFF.md`. Never click `#print_actions_print` or "Druckauftrag senden".

---

## 5. Build, Test & Deploy Commands (Windows, Git Bash)

```bash
# Always use JDK 17 for lint/unit tests. If gradle/gradle-daemon-jvm.properties exists,
# temporarily move it aside, run, then restore it:
mv gradle/gradle-daemon-jvm.properties /tmp/gradle-daemon-jvm.properties
trap 'mv /tmp/gradle-daemon-jvm.properties gradle/gradle-daemon-jvm.properties' EXIT
JAVA_HOME="$(cygpath -w /tmp/jdk17dl/jdk-17.0.21.1+2)" ./gradlew testDebugUnitTest --console=plain
JAVA_HOME="$(cygpath -w /tmp/jdk17dl/jdk-17.0.21.1+2)" ./gradlew lintDebug --console=plain
JAVA_HOME="$(cygpath -w /tmp/jdk17dl/jdk-17.0.21.1+2)" ./gradlew assembleDebug installDebug --console=plain
```

- ADB: `/c/Users/minec/AppData/Local/Android/Sdk/platform-tools/adb.exe` (device `A142`, wireless ADB; may take minutes to reconnect after reboot).
- WorkManager DB: `no_backup/androidx.work.workdb` (+ `-wal`/`-shm`), not `databases/`. States: `0 ENQUEUED`, `1 RUNNING`, `2 SUCCEEDED`, `3 FAILED`, `4 BLOCKED`, `5 CANCELLED`.
- Keep `usesCleartextTraffic="false"` and CSP-safe `adoptedStyleSheets`. Never log credentials, tokens or message content.

---

## 6. Implemented Case Opening, Inventory, Collection, QR Trading & Backup System
- See [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md) for architecture, Schema 1–4 migrations (`filesDir/surfskin_case_v1.json` + `.bak` + `filesDir/locker_backups/`), `SECURE`/`QUICK` QR trading protocols, backup/restore merge rules and honest security limitations.
- See [docs/CASE_SYSTEM_PLAN.md](docs/CASE_SYSTEM_PLAN.md) for the original phased integration plan.

---

## 7. Printing Module (`feat/printing`, stacked into this branch)
- **Entry point:** **Mehr → Drucken** in `MainScreen.kt` (`VIEW_MODE_PRINT = 5`). `MainChromePolicy` hides outer chrome in print mode; Back returns to `VIEW_MODE_NATIVE`.
- **IServ integration (`printing/iserv/`):** uses only the existing authenticated WebView via `IservPrintWebBridge`/`IservPrintSession`; no second WebView, no `CookieManager` reads, no login, no HTTP POST. Extractor never reads `document.cookie`, `#print__token`, `#jobname` or usernames. `PrintSubmitGate` requires an explicit single-use token; fixture mode is rejected.
- **Grouping/capabilities (`printing/core/`):** `ProfileLabelHints`, `PrinterProfileFamilyGrouper`, `CapabilitiesEngine`, `PrinterCapabilityDisplayPolicy` (missing data never becomes "unsupported").
- **Read-only IPP (`printing/ipp/`, `printing/security/`):** only `Get-Printer-Attributes`; `IppAddressPolicy` restricts to private/link-local; connection-scoped TOFU pinning persisted in `surfskin_printing_tofu_pins`.
- **Safety invariant:** never click `#print_actions_print`, never submit a print form, never send an IPP Print-Job, never test with real printers/school accounts. See [docs/PRINTING_HANDOFF.md](docs/PRINTING_HANDOFF.md) and [docs/PRINTING_PLAN.md](docs/PRINTING_PLAN.md).

---

## 8. Communication Safety Rules & Handoff
- Never send real mail or chat messages except to the user's own address and only after explicit confirmation of recipient and content in the session. No real send was performed in the work described here.
- Credentials only in Keystore/EncryptedSharedPreferences, opt-in; never log credentials, tokens or message content.
- Do not merge `feat/communication-modern` into `main` unless asked. Do not touch `printing/` except unavoidable shared edits.
- Full architecture, device-verification evidence, remaining steps and the Messenger spike report: [docs/MAILCHANNELS_HANDOFF.md](docs/MAILCHANNELS_HANDOFF.md). Risk table: [docs/COMMUNICATION_REDTEAM.md](docs/COMMUNICATION_REDTEAM.md).
