# SurfSkin – Honest Status & Retest Guide

Stand: 20.12.2026. Dieses Dokument ist für den nächsten Agenten, der alle Funktionen erneut
prüfen muss. Statusangaben sind bewusst konservativ: Was nicht auf A142 beobachtet wurde,
steht nicht als „verified on device“.

## Branch-Kontext (wichtig!)

- `main` (`6151946`) enthält die Basis-App (Stundenplan, Tagesband, Alarm/Pausen, Feed, Cases,
  Recap, UI-Cleanup). Die Feature-Branches mit Printing, Tagesband-Profilen und Mail/Kanälen
  konnten wegen nicht-trivialer Konflikte **nicht** in `main` gemergt werden (siehe
  `docs/BRANCHES.md`).
- Derzeit vollständigster getesteter Stand: `feat/communication-modern` (`631fe86`), Basis für
  `feat/calendar-2`. Alle Statusangaben unten beziehen sich, sofern nicht anders gesagt, auf
  diesen Stand. Auf `main` fehlen Printing, Mail/Kanäle und das Tagesband-Profil-Redesign.
- Kein Merge in `main`, kein Force-Push, kein History-Rewrite.

## Build, Test, Lint, Install

```bash
# Immer JDK 17 für lintDebug/testDebugUnitTest verwenden.
# gradle/gradle-daemon-jvm.properties erzwingt Java 25 und muss für den Lauf
# temporär entfernt und danach wiederhergestellt werden:
mv gradle/gradle-daemon-jvm.properties /tmp/gradle-daemon-jvm.properties
trap 'mv /tmp/gradle-daemon-jvm.properties gradle/gradle-daemon-jvm.properties' EXIT
export JAVA_HOME="$(cygpath -w /tmp/jdk17dl/jdk-17.0.21.1+2)"
export ANDROID_HOME=/c/Users/minec/AppData/Local/Android/Sdk
export ANDROID_SDK_ROOT="$ANDROID_HOME"
./gradlew testDebugUnitTest --console=plain
./gradlew lintDebug --console=plain
./gradlew assembleDebug installDebug --console=plain
```

- JDK 17 liegt in dieser Umgebung unter `/tmp/jdk17dl/jdk-17.0.21.1+2`.
- ADB: `/c/Users/minec/AppData/Local/Android/Sdk/platform-tools/adb.exe`
  (Git Bash; A142 = `adb-00048146I002103-QTMPDT._adb-tls-connect._tcp`, wireless ADB,
  nach Reboot ggf. mehrere Minuten bis zur Wiederverbindung).
- WorkManager-Datenbank: `no_backup/androidx.work.workdb` (+ `-wal`/`-shm`), nicht `databases/`.
  Zustände: `0 ENQUEUED`, `1 RUNNING`, `2 SUCCEEDED`, `3 FAILED`, `4 BLOCKED`, `5 CANCELLED`.
- Gerätetest-Beispiele (Screenshots/XML nur in temporären Ordnern außerhalb des Repos):
  `adb shell am start -n com.monkee.iservplan/.MainActivity`,
  `adb shell uiautomator dump /sdcard/window.xml && adb pull /sdcard/window.xml <tmp>`,
  `adb exec-out screencap -p > <tmp>/shot.png`.
- Kein `sudo`, keine produktiven Daten löschen. Vor jedem Gerätetest `adb devices -l` prüfen.

## Baseline (A2, `feat/communication-modern` `631fe86`, 20.12.2026 auf JDK 17)

- Unit-Tests: **263/263 grün** (34 Klassen, 0 Fehler/Fehlschläge/übersprungen).
- `lintDebug`: **0 Fehler, 27 Warnungen** (vorbestehend/out of scope, u. a. `AppStateCard`-
  ModifierReihenfolge, Abhängigkeitsversionen, Printing, BatteryLife).
- `assembleDebug` + `installDebug`: erfolgreich, A142 (Android 17), App-Daten erhalten.
- Jede Regression in einem Test oder eine Erhöhung der Fehlerzahl ist ein Blocker.

## Sicherheitsregeln (immer gültig)

- **Niemals echte Mail oder Chat-Nachrichten senden** – außer an die eigene Adresse und nur
  nach ausdrücklicher Bestätigung von Empfänger und Inhalt in derselben Sitzung.
- **Niemals drucken:** `#print_actions_print` / „Druckauftrag senden“ nie klicken, kein
  IServ-Druckformular absenden, kein IPP-Print-Job.
- Keine Zugangsdaten, Tokens, Nachrichteninhalte, Event-Titel/Beschreibungen/Teilnehmer in Logs
  oder Commits. Credentials nur in Keystore/EncryptedSharedPreferences, opt-in.
- Kalender-Gerätetests mit echten IServ-Daten: nur lesen oder selbst erstellte Testtermine
  „SURFSKIN-TEST <timestamp>“ im eigenen persönlichen Kalender ohne Teilnehmer; nur diese
  wieder löschen. Keine bestehenden Termine ändern/löschen.
- Debug-Fault-Injection und Hintergrund-Testbutton sind auf Debug-Builds begrenzt;
  Fault-Injection wirkt nur im Demo-Modus.

## Feature-Matrix

Statuswerte: **VERIFIED ON DEVICE**, **UNIT-TESTED ONLY**, **DEMO-MODE ONLY**,
**NOT VERIFIED**, **KNOWN BROKEN**.

| Feature | Status | Evidenz | Bekannte Grenzen | Retest-Rezept |
|---|---|---|---|---|
| Täglicher Stundenplan (Plan/Tagesband) | VERIFIED ON DEVICE | AGENTS/PRINTING_HANDOFF 19.12.2026: `Mein Plan` mit echten AMGS-Lektionen, Zeiten, Ausfällen, Tageswechsel; `PlanParserAndInjectorTest` | Hängt von gültiger IServ-WebView-Sitzung ab | App öffnen → `Plan`; Unterrichtszeiten/Ausfälle mit IServ vergleichen; Tag wechseln; `testDebugUnitTest` laufen lassen |
| Wochenansicht (NativeWeeklyPlanView) | UNIT-TESTED ONLY | Code + `PlanParserAndInjectorTest`/`TagesbandLayoutTest`; kein separater Geräte-Screenshot in den Handoffs | Kein dokumentierter A142-Nachweis für Wochenansicht | `Plan` → Wochenansicht öffnen; Wochenwechsel, Datumsbereich (`formatWeekDateRange`) prüfen; Screenshot |
| Tagesband / Tagesband-Redesign mit Freunden | VERIFIED ON DEVICE (Sheet/Anzeige); CRUD UNIT-TESTED ONLY | 19.12.2026: Tagesband, Tageswechsel, `Freunde & Profile`-Sheet; `ProfileSeparationTest`, `FriendOverlapTest`, `TagesbandLayoutTest` | Profil-Erstellung/-Umbenennung/-Löschung nicht als Gerätelauf dokumentiert; nur auf `feat/communication-modern`/`feat/printing` | App → `Plan`; Tagesband und Freunde-Sheet öffnen; Profil anlegen/umbenennen/löschen; Tests laufen lassen |
| Kursfilterung | VERIFIED ON DEVICE + UNIT-TESTED | 19.12.2026: Timetable-Route mit Kursleiste/Filter; Headless-/Node-Tests (`JsInjectorScriptBehaviorTest`) für Case-Matching (`E1` vs `e 1`, Lehrer) | Kein erneuter Live-Test nach Communication-Änderungen | IServ-Tab → Stundenplan; Kurse ab-/auswählen; Groß-/Kleinschreibung prüfen; `PlanParserAndInjectorTest` |
| Stundenplan-Synchronisation (manuell + periodisch 4 h) | UNIT-TESTED ONLY / teilweise unverifiziert | `BackgroundPlanSyncWorker`, `HeadlessPlanFetcher`; periodischer Lauf nicht end-to-end verifiziert; Developer-Option-Trigger vorhanden | Overnight/4-h-Lauf mit ausgeschaltetem Bildschirm nicht abgewartet; setzt gültige WebView-Cookies voraus | Developer Options → `Hintergrund-Plan-Sync jetzt starten`; Logcat auf Fehler prüfen; für 4-h-Lauf WorkManager-Job in `dumpsys jobscheduler` prüfen |
| Smart School Alarm | UNIT-TESTED ONLY (5-s-Plumbing vorhanden) | `PlanParserAndInjectorTest` (`calculateNextWakeAlarm`); `AlarmService`, `SchoolAlarmScheduler` | Echter Weckzeit-Lauf über Nacht/Doze nicht abgewartet | Developer Options → 5-s-Test-Wecker; danach echten Weckzeit-Alarm prüfen; `dumpsys alarm` auf `setAlarmClock` prüfen |
| Abend-Check (22:00) | NOT VERIFIED | Code/Trigger + Unit-Tests; kein beobachteter 22-Uhr-Lauf | Realer Lauf nicht abgewartet; Headless-Fetch kann an Cookies/Timeout scheitern | Developer Options → `Abend-Bestätigung testen` (Trigger); Benachrichtigung und `dumpsys alarm` prüfen; Uhrzeit-Alarm auf echten 22-Uhr-Lauf beobachten |
| Pausen-Erinnerungen | UNIT-TESTED ONLY | `calculateNextBreakNotification`-Tests; `setTimeoutAfter` + `ACTION_BREAK_EXPIRE` | 5-Minuten-Auto-Löschung nicht in Echtzeit auf dem Gerät abgewartet | Developer Options → `Pausen-Erinnerung jetzt testen`; Benachrichtigung ansehen; 5-min-Ablauf beobachten; Wecker in `dumpsys alarm` prüfen |
| Freunde & Profile | VERIFIED ON DEVICE (Anzeige); UNIT-TESTED ONLY (CRUD) | 19.12.2026: `Freunde & Profile`-Sheet; `ProfileSeparationTest`, `FriendOverlapTest` | Siehe Tagesband-Zeile; keine echte Freundesdaten-Interaktion mit Dritten testen | App → Mehr → `Freunde & Profile`; Profile anzeigen/anlegen/umbenennen/löschen; Tests |
| Collectibles / Locker / Cases | UNIT-TESTED ONLY | `Case*Test` (Inventar, Collection, Daily, Roulette, Sound, Persistence), `LockerBackupTest` | Kein dokumentierter A142-Gerätelauf für Case-Opening/QR-Handel; QR-Scanner braucht manuellen Gerätetest | Sammlung/Inventar öffnen, Case-Fixture öffnen (nur Debug-Tests), QR-Test nur mit Demo-Daten; Unit-Tests |
| QR-Trading | UNIT-TESTED ONLY | `TradeProtocolAndEngineTest`, `TradeUiLogicTest`, `QuickTradeTest`, `QrCodeGeneratorTest` | Zwei-Geräte-QR-Scan nicht dokumentiert; keine echten Tauschaktionen | Zwei Geräte oder Debug-QR-Testsektion; Tests; niemals echte Daten | 
| Wikipedia-Feed | VERIFIED ON DEVICE | 19.12.2026: Feed lädt Wikipedia-only standardmäßig (AGENTS) | Offline-/Fehler-UI nicht live in Flugmodus geprüft | Feed-Tab öffnen; Karten laden; Flugmodus → Fehlerzustand und Retry prüfen |
| Reddit-Memes (Opt-in) | VERIFIED ON DEVICE (online) | 19.12.2026: Interleaving mit `meme-api.com`-Fallback in Developer Options geprüft | Reddit-API-Rate-Limits/403 möglich; Offline nicht geprüft | Developer Options → Reddit-Memes aktivieren, Subreddit hinzufügen; Feed prüfen; wieder deaktivieren |
| Printing – Leerzustand/Files/Fixture-Preview | VERIFIED ON DEVICE | PRINTING_HANDOFF 19.12.2026: `Mehr → Drucken` Leerzustand, `Dokument in IServ öffnen` → `/iserv/file/-/Files`, Fixture-Übersicht/-Detail, Kopien, Diagnose; Tests `printing/*` | Nur Fixture-Vorschau, keine Live-Druckseite | `Mehr → Drucken`; Leerzustand prüfen; Debug-Fixture laden; Suche/Detail/Kopien prüfen; nie „Druckauftrag senden“ klicken |
| Printing – Live `/iserv/job/...` | NOT VERIFIED | Kein Live-Lauf; `IservPrintExtractor`/Parser-Tests vorhanden | **Kein echter Druckauftrag, kein Formular-Submit, kein IPP-Print-Job – jemals** | Nur lesend: IServ-Druckseite manuell öffnen, `Mehr → Drucken`; DOM/Diagnose prüfen; Bestätigungsdialog nicht absenden |
| Printing – UI Tagesband-Style | UNIT-TESTED + EMULATOR BUILD | `IservPrintScreen`, `IservPrinterCards`, `PrintConfirmDialog` aligned to Tagesband tokens/helpers (`TagesbandStyleHelpers`); `PrintSubmitGate` untouched | No real print job, no live `/iserv/job/...` DOM check | `Mehr → Drucken`; Fixture-Vorschau laden; Übersicht/Detail/Dialog bis Abbrechen prüfen |
| Mail – Demo-Modus | DEMO-MODE ONLY | Tagesband-Style (`TagesbandScreenHeader`, `TagesbandFilterTile`, neon cards); `Communication*Test` green | Kein echtes IMAP/SMTP; alles lokal | Demo-Modus an; Mail-Tab öffnen; Filter/Detail/Composer prüfen |
| Freunde auf der Fachkarte (`CardFriendAvatarGrid`) | UNIT-TESTED + NO-REGRESSION ON A142 | `FriendOverlap.computeFriendsOnCourseCards` & `layoutCardFriendBadges` (exakt dasselbe case-strikte Matching + Lehrer-Disambiguierung wie Zeitstrahl; ≥5 Freunde inkl. Umbruch/2 Zeilen/`+N`-Chip); `FriendCardBadgesTest` (4 Tests grün); `A142` zeigt Karten ohne Freunde identisch (`v4_plan_card_friends.png`) | Live-Test mit echten/Demo-Freundesdaten auf A142 (bei aktiver Kurs-Übereinstimmung) steht noch aus | `testDebugUnitTest --tests *FriendCardBadgesTest*`; auf A142 Plan mit Freunden im gleichen Kurs öffnen |
| Fokus-Modus laufende Stunde (`LessonFocusScreen`) | UNIT-TESTED + BUILD/INSTALL VERIFIED | `LessonFocusLogic` + `LessonFocusScreen` (vollflächig, Systemleisten aus, `FLAG_KEEP_SCREEN_ON`, sekundengenaues Live-Update, Exit per Tippen/Zurück/Querformat/Stundenende, nur Hochformat); `LessonFocusLogicTest` (2 Tests grün); `lintDebug` 0 Fehler | Live-Tap während einer laufenden Schulstunde auf A142 steht noch aus (Test am Sonntagabend außerhalb der Unterrichtszeit) | Während laufender Stunde im Hochformat auf die aktuelle Fachkarte tippen; Fortschritt beobachten; Tippen/Back/Rotation prüfen |
| Mail – Echt (API v2 Read-Only) | VERIFIED ON DEVICE | Auf A142 (Demo aus) verifiziert: `IservApiMailRepository` lädt echte Ordner (`Posteingang`, `Gesendet`, `Entwürfe`, `Archiv` inkl. Ungelesen-Zähler) und echte Mails über `/iserv/mail/api/v2`; Detail-Abruf erst beim Antippen; Hinweisdialog für ungelesene Mails; Nachbar-Farbregel aktiv; Versand über `In IServ öffnen` | Echter Mail-Versand/Composer-POST nicht implementiert (bewusst `In IServ öffnen`); HTML-Bodies werden sicher zu Plain-Text reduziert | A142 (Demo aus) → `Mail`-Tab öffnen; Ordner/Filter/Liste prüfen; Mail antippen |
| Kanäle – Echt (Matrix Read-Only) | VERIFIED ON DEVICE | Vom Nutzer bestätigt und auf A142 (Demo aus) verifiziert: `Nur Lesen · 27 Räume`, `Alle · 27`, `Ungelesen · 1`, echte Raumnamen/Vorschauen, Nachbar-Farbregel ohne Kollisionen; `IservMatrixChatRepositoryTest` grün | Strikt schreibgeschützt (keine Lesebestätigungen/Sends/Reaktionen); E2EE als gesperrter Platzhalter | A142 (Demo aus) → `Kanäle`-Tab öffnen; echte Räume & Filter prüfen |
| Nachbar-Farbregel (`tagesbandAccentsForKeys`) | VERIFIED ON DEVICE + UNIT-TESTED | `TagesbandAccentColorRuleTest` (Zufallslisten 2..200, deterministisch, 0 Kollisionen) + auf A142 in echten Kanälen und Mails bestätigt; auch in Druckerkarten aktiv | — | `testDebugUnitTest` + Listen in `Mail`/`Kanäle`/`Drucken` visuell prüfen |
| Kalender 2.0 in `Mehr` | VERIFIED ON DEVICE | Auf A142 verifiziert: `Mehr → Kalender` öffnet `/iserv/calendar/` direkt; Kontrast-Fix (`!important` auf `+ Termin`, `Tag`, `So 20`-Rahmen, `Neuer Termin`) + erweitertes Padding; Back kehrt exakt zur vorherigen Ansicht zurück (`Kanäle`) | Bei Activity-Recreation (Rotation/`font_scale=1.3`) bleibt `viewMode=WEB` dank `rememberSaveable`, aber die neu erzeugte WebView lädt zunächst wieder `/iserv/timetable` statt der letzten URL | A142 → `Mehr → Kalender`; Ansichten & Back prüfen |
| Geplanter Versand (Scheduled Send) | DEMO-MODE ONLY | 20.12.2026 A142: Reboot, Force-Stop, Doze, Zeitzone/Uhrzeit, FAILED/UNKNOWN Fault-Injection; 12 Regressionstests | Audit-Fixes (`SENDING`-KEEP, Benachrichtigungs-Retention) nicht erneut auf Gerät; im echten Modus `UNSUPPORTED` | Demo-Modus an; Developer Options → `Geplante Nachricht (5 s) testen`/`Hintergrund-Test planen (120 s)`; WorkManager/Outbox-Status per `run-as`/`dumpsys` prüfen; siehe `docs/MAILCHANNELS_HANDOFF.md` |
| Snooze | DEMO-MODE ONLY (Demo); im echten Modus LOCAL_ONLY | Gerätetests 20.12.2026: Snooze nach Reboot/Force-Stop/Doze wiederhergestellt; Tests `CommunicationSnoozeDigestDateTest` | Ohne `POST_NOTIFICATIONS` bleibt Snooze gespeichert (Policy-Test, nicht Gerät); echte Mail-Snooze nicht getestet | Demo-Modus an; Mail long-press → Snooze; Developer Background-Test; Store `communication_snooze_v1.json` und Benachrichtigung prüfen |
| Undo (Senden rückgängig) | UNIT-TESTED ONLY | `CommunicationOutboxTest`/`SchedulingLogic`; UI-Undo-Fenster in Demo | Kein separater Gerätelauf dokumentiert | Demo-Modus an; Mail senden, Undo im Zeitfenster tippen; Outbox-Status prüfen; Tests |
| Digest (Pausen-/Nachrichten-Digest) | UNIT-TESTED ONLY | `DigestLogicTest`/`CommunicationSnoozeDigestDateTest`; Demo-Trigger `Pausen-Digest testen` | Kein dokumentierter Gerätelauf der gruppierten Notification | Demo-Modus an; Developer Options → `Pausen-Digest testen`; Benachrichtigung prüfen; Unit-Tests |
| Einstellungen (`SettingsSheet`) | VERIFIED ON DEVICE | 19.12.2026/20.12.2026: SettingsSheet, Developer Options, Communication-Modus/Fault-Chips, Kursverwaltung, Undo-Fenster | Release-Ausblendung der Debug-Buttons nicht geprüft (nur Debug-APK) | App → Mehr → Einstellungen; Bereiche scrollen; Schalter setzen/zurücksetzen; Debug-Buttons nur im Debug-Build prüfen |
| Backup (Locker + Verlauf) | UNIT-TESTED ONLY | `LockerBackupTest`, `LessonHistoryTest` (Merge, 2-MB-Limit) | Dokument-Picker-Flow auf Gerät nicht dokumentiert | Settings → Sicherung; Backup exportieren/importieren mit Testdatei; Unit-Tests |
| Developer Diagnostics | VERIFIED ON DEVICE (UI) | 19.12.2026: Developer Options mit Live-Diagnose, Test-Auslösern; 20.12.2026: Fault-Chips/Testbutton; `PrintDiagnosticFormatterTest` | Release-Build blendet Debug-Buttons aus (nicht visuell geprüft) | Developer Options öffnen; Diagnose lesen; Tests nur im Debug-Build auslösen |
| Original IServ WebView | VERIFIED ON DEVICE | 19.12.2026: Dateien-Seite `/iserv/file/-/Files`, Session-Persistenz, Timetable-Route; kein Crash | Kann bei Kaltstart `ERR_NAME_NOT_RESOLVED` zeigen (Retry nötig) | IServ-Tab öffnen; Dateien/Timetable laden; Back prüfen; Logcat auf Fatals prüfen |
| Original IServ Mode | NOT VERIFIED | Toggle + `MainChromePolicy`/Code; kein dokumentierter Gerätelauf | Verhalten (Chrome ausblenden, Original-IServ-Ansicht) nicht auf A142 beobachtet | Settings → Original IServ Mode an; App neu öffnen; WebView-Vollbild/Chrome prüfen; aus schalten; `MainChromePolicyTest` |
| IServ-Kalender (Calendar 2.0) | PARTLY VERIFIED ON DEVICE (real + fixtures) | A142 20.12.2026: Overlay aktiviert nach Reload/async Mount; echte Quellen/Events sichtbar (Quelltyp kommt aus `eventsources`, Checkbox-`data-type` ist immer `CalendarInfo`); eigener Testtermin `SURFSKIN-TEST 20261220-1553` per Quick-Create erstellt, Detail, Edit-Form-Skin, Speichern ohne Änderung, Löschen; API danach 0 Testtermine. Fixture-QA: Tag/Woche/Monat, Detail, Serien-Dialog, Lösch-Bestätigung, Create-Validierung, Laden/Fehler/Leer, Zurück, Cleanup beim Verlassen; Calendar-Unit-Tests grün | Kein echter Serien-/Teilnehmer-Test (bewusst nicht auf echten Daten); IServ hat kein Anhang-Feld; Original-IServ-Mode-Test sowie Landschaft/Großschrift nach letzten CSS-Anpassungen und voller Test-/Lint-Lauf noch offen | App → Kalender öffnen; Reload; Quellen ab-/anhaken; Tag/Woche/Monat, Detail, Zurück und Verlassen prüfen; nur eigene Termine `SURFSKIN-TEST …` im eigenen Kalender ohne Teilnehmer anlegen und wieder löschen; danach per API 0 Testtermine prüfen; Details in `docs/CALENDAR_ISERV_FINDINGS.md` und `docs/CALENDAR_PROGRESS.md` |

## Offene Punkte (explizit)

1. **Echte IMAP/SMTP-Anbindung und Echtversand:** blockiert, bis der Nutzer bestätigt, dass der
   IMAP-/SMTP-Host der Schule funktioniert, und Host/Zugangsdaten sowie genauen Test-Empfänger
   und -Inhalt freigibt. Keine Endpunkte erfunden, keine echte Nachricht gesendet.
2. **Messenger/Matrix:** nur Spike-Bericht (`docs/MAILCHANNELS_HANDOFF.md` Abschnitt 7).
   Token nur über undokumentierten Endpunkt `/iserv/messenger/authenticate`; nicht implementiert,
   WebView-Fallback bleibt.
3. **Audit-Fix-Pfade nicht erneut auf dem Gerät:** `SENDING` muss Re-Arm überleben
   (`ExistingWorkPolicy.KEEP`) und Snoozes/Erinnerungen müssen ohne `POST_NOTIFICATIONS`
   gespeichert bleiben. Nur Policy-Tests; finale APK installiert, aber diese Pfade nicht erneut
   auf A142 durchgespielt.
4. **Release-Build-Hiding der Debug-Buttons nicht geprüft:** 120-s-Hintergrundtest und
   Fault-Chips sind per `isDebuggable` gegated; Sichtbarkeit/Verhalten im Release-Build nicht
   getestet (nur Debug-Build auf A142).
5. **Langzeitläufe:** Nacht-Alarm, Abend-Check, Morgen-Sync, 4-h-Sync und 5-min-Pausen-Timeout
   nur teilweise bzw. nicht in Echtzeit verifiziert.
6. **Printing:** realer Druck nie getestet (bewusst verboten), Live-`/iserv/job/...`-DOM nicht
   geprüft; `docs/PRINTING_HANDOFF.md` beschreibt einen älteren Arbeitsstand (19.12.2026),
   nicht den aktuellen Branch-Stand.
7. **Branch-Konsolidierung:** `main` enthält Printing/Tagesband-Profile/Mail/Kanäle noch nicht;
   Merge-Konflikte dokumentiert in `docs/BRANCHES.md`.
8. **Kalender 2.0:** auf `feat/calendar-2` implementiert; Real- und Fixture-QA teilweise
   abgeschlossen (siehe Tabelle). Offen: Original-IServ-Mode-Gerätetest, Wiederholung der
   Landschafts-/Großschriftprüfung nach den letzten CSS-Anpassungen, voller
   `testDebugUnitTest`/`lintDebug`-Lauf, finale Doku/Screenshots. Echte Serien-/Teilnehmer-Flows
   und Anhänge bleiben ungetestet bzw. nicht vorhanden.

## Dokumente

- `docs/BRANCHES.md` – Branch-Inventar, Archiv-Tags, Merge-Versuch.
- `docs/MAILCHANNELS_HANDOFF.md` – Mail/Kanäle-Architektur, Geräte-Nachweise, Messenger-Spike.
- `docs/COMMUNICATION_REDTEAM.md` – Fehlerfälle und Grenzen der Kommunikation.
- `docs/PRINTING_HANDOFF.md`, `docs/PRINTING_PLAN.md` – Printing (älterer Stand).
- `docs/CASE_SYSTEM.md` – Collectibles/Locker/QR-Trading.
- `docs/DESIGN_DNA.md` – SurfSkin-Designsprache.
- `AGENTS.md` – Architektur- und Arbeitsanweisungen.
