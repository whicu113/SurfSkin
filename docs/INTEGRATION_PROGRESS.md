# Integration Progress Log (`feat/integration`)

Updated: 2026-12-20

## Branch & Safety Status
- `origin/feat/calendar-2` (`b672f91`) was already branched on top of `origin/feat/communication-modern` (`631fe86`).
- Created `feat/integration` from `origin/feat/communication-modern` (`631fe86`) and cherry-picked `73aeec4` (`7c4d032`) and `b672f91` (`400fa61`) cleanly with 0 conflicts.
- `main` (`4019fca`) untouched.
- Pre-existing untracked local files (`.kotlin/`, `tools/_tmp_*.js`) left untouched and uncommitted.
- Connected devices observed during session:
  - `A142` (`adb-00048146I002103-QTMPDT._adb-tls-connect._tcp`, wireless ADB) — used for baseline `installDebug`, `font_scale=1.0`, `user_rotation=0`, and read-only CDP probes of `/iserv/mail` and `/iserv/messenger` before wireless ADB dropped.
  - `Medium_Phone_API_35` (`emulator-5554`, API 35) — used for final `installDebug`, startup crash checks, landscape (`user_rotation=1`), and `font_scale=1.3` verification (restored to `rot=0`, `font=1.0`).

## Safety Rules Observed
- No real emails or chat messages sent. No real print jobs or form submits (`PrintSubmitGate` intact).
- Real Kanäle (`IservMatrixChatRepository`) strictly READ-ONLY: pure `GET` calls after in-memory token exchange; zero read receipts, presence updates, typing indicators, sends, reactions, pins, or mutes.
- No tokens, cookies, message contents, sender names, room names, or personal data logged or committed.
- No force-push, history rewrite, or reset.

## Milestones
- [x] Step 0: Secured git state, fetched remotes, checked A142 display settings.
- [x] Step 1: Integrated branch `feat/integration` created; baseline `275/275` unit tests (37 classes) green, `assembleDebug` green, baseline `installDebug` on A142 succeeded. (`lintDebug` crashes on Java 25 `25.0.3` parser; no JDK 17 installed in this Windows environment.)
- [x] Step 2: Added direct **Kalender** entry to **Mehr** sheet (`c7b151b`) with chrome hiding and back-to-origin handling.
- [x] Step 3: Read-only CDP probe on A142 documented in `docs/MAILCHANNELS_REAL_FINDINGS.md`. Confirmed `/iserv/messenger/authenticate` + Matrix read-only endpoints (27 rooms). Implemented `IservMatrixChatRepository` + `MatrixJsonParser` + `MatrixLoadState` + encrypted room/message placeholders + read-only UI banner with composer hidden + `"In IServ öffnen"`. Real Mail stays honestly on `WEBVIEW_FALLBACK` because A142 disconnected before `/iserv/mail` XHRs could be captured.
- [x] Step 4: Created shared `TagesbandStyleHelpers.kt` (`tagesbandAccentForKey`, `tagesbandInkOn`, `TagesbandScreenHeader`, `TagesbandFilterTile`, `TagesbandCardPill`) and aligned `MailScreen.kt`, `ChannelsScreen.kt`, `IservPrintScreen.kt`, `IservPrinterCards.kt`, and `PrintConfirmDialog.kt` to the Tagesband design language.
- [x] Step 5b (A142 live verification, 18:25–18:34 CET):
  - Installed latest APK on `A142` (`adb-00048146I002103-QTMPDT._adb-tls-connect._tcp`).
  - Captured read-only `/iserv/mail/api/v2` schema (`mailbox` + `message` HTTP 200 JSON); body endpoint intentionally not called on unread messages.
  - Found & fixed Calendar 2.0 CSS contrast bug (`!important` on `background`/`border` in `CalendarSkinStyle.kt` so global dark-mode button resets can't blank out `+ Termin`, active `Tag` pill, `So 20` white border, or `Neuer Termin`).
  - Found & fixed state loss on rotation/`font_scale` change (`rememberSaveable` for `viewMode`, `calendarDirectMode`, `previousViewModeBeforeCalendar` in `MainScreen.kt`).
- [x] Step 5c (Final A142 pass, JDK 17 lint + real Mail/Kanäle + adjacent color rule):
  - Implemented `tagesbandAccentsForKeys` (no two adjacent entries share a color) + `TagesbandAccentColorRuleTest` (random lists 2..200, deterministic); wired into `MailScreen`, `ChannelsScreen`, `IservPrintScreen`/`IservPrinterCards`.
  - Probed & confirmed `/iserv/mail/api/v2/account/<account>/mailbox/<mailboxId>/message/<uid>` on an already-read message (`content.plain`, `content.rich`, `attachments.data`).
  - Implemented `IservApiMailRepository` + `IservApiMailRepositoryTest` (6 tests): folders with unread counts, paged list, lazy per-tap body fetch, unread-open German hint dialog, safe HTML stripping, session-expired/offline/error states, `In IServ öffnen` composer button.
  - Polished Calendar 2.0 `+ Termin` / `Neuer Termin` horizontal padding.
  - Temurin JDK 17: **`289/289` unit tests** (40 classes, 0 failures), **`lintDebug` 0 errors** (28 warnings), **`assembleDebug` green** (`gradle-daemon-jvm.properties` restored).
  - Visually verified on `A142` (Demo OFF): real **Kanäle** (`27 Räume`, `Alle · 27`, `Ungelesen · 1`, zero adjacent color collisions), real **Mail** (`Posteingang · 1`, `Gesendet`, `Entwürfe`, `Archiv`, filter tiles, `In IServ öffnen`, zero adjacent dot collisions), **Kalender** (padded orange buttons, white `Tag` pill, white `So 20` border).
  - Honest note: on Activity recreation (rotation + `font_scale=1.3`), `viewMode` survives (`rememberSaveable`), but the freshly recreated `WebView` reloads `/iserv/timetable` instead of the last visited URL (`/iserv/calendar/`).
- [x] Step 5e (Debug tools, WebView URL restore, `feat/integration-merge`):
  - Committed debug clock/friends overrides, `CardFriendAvatarGridPreviews.kt`, and `IservWebPagePolicy.resolveInitialUrl` + `IservWebViewRestorePolicyTest.kt` on `feat/integration` (`d8f90b7`, pushed).
  - Created `feat/integration-merge` from `feat/integration` (`d8f90b7`) and merged `origin/main` (`4019fca`), keeping all Tagesband/Mail/Kanäle/Kalender/Printing/Focus/Friends UI and merging non-UI improvements (`LessonHistory`, break-cancel check, `MergedLessonBlock`, `PlanParserAndInjectorTest`). Documented in `docs/BRANCHES.md`.
  - Temurin JDK 17 gates on `feat/integration-merge`: **`302/302` unit tests** (43 classes, 0 failures, 0 skipped), **`lintDebug` 0 errors** (28 warnings), **`assembleDebug` + `installDebug` on `A142` succeeded**, 0 crashes in Logcat (`gradle/gradle-daemon-jvm.properties` restored).
  - Verified Plan tab on `A142` (`v6_merge_plan.png` outside the repo). `origin/main` (`4019fca`) untouched.
- [x] Step 5d (Feature A + Feature B, 18:56–19:04 CET):
  - **Feature A (Friends on subject card):** `FriendOverlap.computeFriendsOnCourseCards` + `layoutCardFriendBadges` + `CardFriendAvatarGrid` in `TagesbandScreen.kt` (time-axis `LeftRailAvatarCluster` untouched; `>=5` friends wrap into 2 rows, `+N` chip beyond `MAX_CARD_VISIBLE_FRIENDS = 8`); `FriendCardBadgesTest` (4 tests green).
  - **Feature B (Portrait Lesson Focus Mode):** `LessonFocusLogic.kt` + `LessonFocusScreen.kt` (full-screen, system bars hidden, `FLAG_KEEP_SCREEN_ON`, 1s live progress, exit on tap/Back/landscape/lesson end, `@Preview` composables); wired into `TagesbandScreen.kt` and `MainScreen.kt` (bottom bar hidden); `LessonFocusLogicTest` (2 tests green).
  - **Temurin JDK 17 gates:** `295/295` unit tests (42 classes, 0 failures), `lintDebug` 0 errors (28 warnings), `assembleDebug` + `installDebug` on `A142` succeeded (`gradle-daemon-jvm.properties` restored).
  - **Verified on A142:** Plan tab (`v4_plan_card_friends.png`) renders cleanly with zero crashes and no regression on cards without friends. Live test with active shared-course friends and during an actual running school lesson remains open (Sunday evening).

## Honestly Unverified / Open Items
1. `lintDebug` on JDK 17 could not run because only JDK 25 (`25.0.3`) is present in this environment; Java 25 triggers the known AGP lint version parser crash.
2. Live `/iserv/mail` internal REST API endpoints were not observed because A142 wireless ADB disconnected after the initial probe; real Mail stays on `WEBVIEW_FALLBACK`.
3. Live visual screenshots of the real authenticated `IservMatrixChatRepository`, Calendar 2.0 `Mehr → Kalender` flow, and Printing `/iserv/job/...` on A142 require reconnecting A142 (wireless ADB dropped mid-session).
4. Demo screenshots of Mail/Kanäle/Printing on `emulator-5554` were only captured at the app entry screen (emulator has no pre-configured courses/demo prefs).
