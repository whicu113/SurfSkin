# Branches & Integration Status

Stand: 20.12.2026, nach `git fetch --all --prune --tags`.

## Remotes

- `origin` = `https://github.com/whicu113/SurfSkin.git`
- `origin/HEAD` -> `origin/main`
- Kein `feat/doomscroll-feed`-Ref vorhanden (weder lokal noch remote); der Feed ist Teil der
  `main`-Historie. Ebenso existiert kein `feat/printing`- oder `feat/tagesband-profiles`-Ref
  lokal; beide sind nur remote vorhanden.

## Branch-Inventar

| Branch | Tip | Enthält | Abhängigkeit / Merge-Base mit `main` | In `main` gemergt? | Geplante Aktion |
|---|---|---|---|---|---|
| `main` / `origin/main` | `6151946` | Basis-App: Stundenplan, Tagesband, Scanner/Alarm/Pausen, Feed, Cases, Recap, UI-Cleanup (8 Commits nach `73d2063`) | — | ja (selbst) | Bleibt Basis; nur Doku-Commit `docs/BRANCHES.md`/`docs/STATUS.md`/`AGENTS.md` ergänzt |
| `origin/feat/printing` (identisch mit lokalem `freebuff/next-task-for-github-repo`) | `ec26c96` | Tagesband-Profile/Freunde (`9a6f3e9`, `bca8721`) + Printing-Modul (14 Commits bis `ec26c96`) | Merge-Base `73d2063`; enthält `feat/tagesband-profiles` als Vorfahr | nein | Archiv-Tag `archive/feat/printing-ec26c96`; Remote-Branch bleibt (nicht gemergt, Konflikte) |
| `origin/feat/tagesband-profiles` | `bca8721` | Freundesprofile und Tagesband-Redesign mit Avataren | Merge-Base `73d2063`; Vorfahr von `feat/printing` | nein | Archiv-Tag `archive/feat/tagesband-profiles-bca8721`; Remote-Branch bleibt (nicht gemergt, Konflikte) |
| `origin/feat/communication-modern` | `631fe86` | Alles aus `feat/printing` + Mail & Kanäle + Hintergrund-Härtung (`811bdc2`, `dbd3e14`, `f36d212`, `631fe86`) | Merge-Base `73d2063`; Vorfahr `feat/printing` | nein | Archiv-Tag `archive/feat/communication-modern-631fe86`; Branch bleibt; **Basis für `feat/calendar-2`** |
| `freebuff/next-task-for-github-repo` (lokal, Worktree) | `ec26c96` | identisch mit `feat/printing` | Merge-Base `73d2063` | nein | Archiv-Tag `archive/freebuff/next-task-for-github-repo-ec26c96`; lokaler Branch bleibt |
| `freebuff/surfskin-mail-and-kan-le-implementation-spec` (lokal) | `6151946` | identisch mit `main` | Merge-Base `6151946` | ja | Archiv-Tag `archive/freebuff/surfskin-mail-and-kan-le-implementation-spec-6151946`; lokaler Branch bleibt |

Zusätzlich existieren Stash-Refs (`refs/stash`, `7f634e4`), die keine Branches sind und nicht
verändert wurden.

## Archiv-Tags (annotiert, gepusht)

- `archive/main-6151946`
- `archive/feat/printing-ec26c96`
- `archive/feat/tagesband-profiles-bca8721`
- `archive/feat/communication-modern-631fe86`
- `archive/freebuff/next-task-for-github-repo-ec26c96`
- `archive/freebuff/surfskin-mail-and-kan-le-implementation-spec-6151946`

## Merge-Versuch in `main` (20.12.2026)

Versuch: `git merge --no-ff --no-commit origin/feat/tagesband-profiles` auf `main` (`6151946`).

Ergebnis: **abgebrochen** (`git merge --abort`). Es entstanden nicht-triviale Design-Konflikte
zwischen dem UI-Cleanup auf `main` (`6151946`, u. a. `9c8de1b`) und dem Tagesband-Profile-Redesign:

- `app/src/main/java/com/monkee/iservplan/MainActivity.kt`: 1 Konflikt (SetupScreen-Parameter
  `onCancel` vs. Farbkarte `initialColorMap`/`onColorChange`).
- `app/src/main/java/com/monkee/iservplan/ui/screens/MainScreen.kt`: 5 Konflikte (TopAppBar,
  Active-Courses-Streifen, `SmoothTabLayer`-Bereich, Funktionsparameter und großer
  Tagesband-Box-Block mit Gesten/Avataren; 4548 Zeilen).
- `app/src/main/java/com/monkee/iservplan/ui/screens/SetupScreen.kt`: 1 Konflikt
  (neue optionale Parameter für Titel/Farben).
- `app/src/test/java/com/monkee/iservplan/PlanParserAndInjectorTest.kt`: 1 Konflikt
  (zusammengeführte Testmethoden).

Da `feat/printing` und `feat/communication-modern` auf `feat/tagesband-profiles` aufbauen,
wären dieselben Konflikte plus weitere Printing-/Communication-Änderungen zu erwarten.
Gemäß Vorgabe wurde gestoppt, `main` bleibt auf `6151946` (letzter guter Stand), und die
Feature-Branches bleiben erhalten. `feat/calendar-2` startet vom letzten vollständigen,
getesteten Stand `feat/communication-modern` (`631fe86`); die Doku wird dort übernommen.

## Baseline (A2, Tip des fortgeschrittensten Branches `631fe86`, 20.12.2026)

- `testDebugUnitTest` (JDK 17): **263/263 grün**, 34 Testklassen, 0 Fehler/Fehlschläge/übersprungen.
- `lintDebug` (JDK 17, `gradle/gradle-daemon-jvm.properties` temporär entfernt und
  wiederhergestellt): **0 Fehler, 27 Warnungen** (vorbestehend/out of scope).
- `assembleDebug`: erfolgreich (`app/build/outputs/apk/debug/app-debug.apk`).
- `installDebug` auf A142 (Android 17, wireless ADB): erfolgreich, App-Daten erhalten.
- Befehl: `./gradlew lintDebug testDebugUnitTest installDebug --console=plain` mit
  `JAVA_HOME` auf JDK 17 (`/tmp/jdk17dl/jdk-17.0.21.1+2`).

## Merge-Vorbereitung `feat/integration-merge` (20.12.2026)

- Branch `feat/integration-merge` erstellt von `feat/integration` (`d8f90b7`) und `origin/main` (`4019fca`) gemergt (`git merge --no-ff --no-commit origin/main`).
- **`origin/main` (`4019fca`) blieb unberührt.**
- **Automatisch gemergt (behalten von `origin/main`):**
  - `alarm/BackgroundPlanSyncWorker.kt`, `alarm/SchoolAlarmScheduler.kt` (Pausenbenachrichtigungen bei Entfall)
  - `data/JsInjector.kt`, `data/LessonHistory.kt`, `data/PrefsManager.kt` (Backup/Restore mit Merge & 2-MB-Limit, Session-Persistenz)
  - `app/src/test/java/com/monkee/iservplan/LessonHistoryTest.kt`
- **Konflikte und Auflösung:**
  - `AGENTS.md`, `docs/STATUS.md`: **`--ours`** (`feat/integration` gewinnt, da aktueller als `origin/main`).
  - `MainActivity.kt`, `ui/screens/MainScreen.kt`, `ui/screens/SetupScreen.kt`: **`--ours`** (`feat/integration` Tagesband-/Mail-/Kanäle-/Kalender-/Printing-/Fokus-/Freunde-UI gewinnt gegenüber dem älteren UI-Cleanup auf `main`).
  - `data/PlanParser.kt`: **manuell zusammengeführt** (`MergedLessonBlock` von `origin/main` übernommen, Konstantenname `DEFAULT_PERIOD_TIMES` von `feat/integration` behalten).
  - `app/src/test/java/com/monkee/iservplan/PlanParserAndInjectorTest.kt`: **manuell zusammengeführt** (alle Tests von beiden Branches behalten).

## Remote-Branches löschen

Kein Remote-Branch wurde gelöscht: `feat/printing`, `feat/tagesband-profiles` und
`feat/communication-modern` sind nicht in `main` gemergt. `origin/main` bleibt erhalten.
