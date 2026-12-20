# Mail & Kanäle – Übergabe (Handoff)

Stand: 20.12.2026, Branch `feat/communication-modern` (gestapelt auf `feat/printing`).
Dieses Dokument beschreibt Architektur, Sicherheitsgrenzen, den geprüften Gerätestand und
die noch offenen Schritte für native Mail-/Kanal-Anbindung.

## 1. Kurzfassung

- **Demo-Modus** (`communication_demo_mode=true`): vollständige native UI für Mail und Kanäle
  mit Beispieldaten (`FakeSchoolData.kt`), lokalem Demo-Versand, geplantem Versand, Snooze,
  Erinnerungen, Suche, Entwürfen und Anhängen. Es verlässt keine Nachricht das Gerät.
- **Echter IServ-Modus** (`communication_demo_mode=false`): WebView-Fallback. Die App öffnet
  die bereits angemeldete IServ-Webansicht; native Funktionen sind über
  `CommunicationCapabilities.WEBVIEW_FALLBACK` sichtbar begrenzt. Es gibt keinen geratenen
  IMAP-/SMTP-/Matrix-Endpunkt.
- **Sicherheit:** Keine Zugangsdaten, Tokens oder Nachrichteninhalte werden geloggt. Es gibt
  derzeit keine IMAP-/SMTP-Zugangsdaten in der App; die WebView nutzt die bestehende
  IServ-Sitzung. Für einen späteren nativen Modus sind Keystore/EncryptedSharedPreferences
  und ausdrückliche Nutzerfreigabe vorgesehen.
- **Geplanter Versand ist lokal at-most-once:** `SENDING`/`UNKNOWN` werden nie automatisch
  erneut gesendet. Details in `docs/COMMUNICATION_REDTEAM.md`.

## 2. Dateien

| Bereich | Datei(en) |
|---|---|
| UI | `ui/screens/MailScreen.kt`, `ChannelsScreen.kt`, `CommunicationShared.kt`, `MainScreen.kt` |
| Modelle & Verträge | `data/communication/CommunicationModels.kt` (inkl. `MailRepository`, `ChatRepository`, `CommunicationCapabilities`) |
| Demo-Daten/-Transport | `data/communication/FakeSchoolData.kt` |
| Echter Fallback | `data/communication/IservCommunicationRepository.kt` |
| Zustand & Planung | `CommunicationRuntime.kt`, `SchedulingLogic.kt`, `SnoozeLogic.kt`, `DigestLogic.kt`, `DateDetector.kt`, `OutboxStateMachine.kt`, `CommunicationCodec.kt` |
| Hintergrund-Policies | `data/communication/CommunicationBackgroundPolicy.kt`, `CommunicationExecution.kt` |
| Worker & Receiver | `alarm/CommunicationWorkers.kt`, `alarm/SchoolAlarmReceiver.kt` |
| Einstellungen | `data/PrefsManager.kt` (`communication_demo_mode`, `communication_fault_mode`, Undo-Fenster u. a.) |
| Tests | `CommunicationOutboxTest.kt`, `CommunicationSchedulingTest.kt`, `CommunicationSnoozeDigestDateTest.kt`, `CommunicationBackgroundPolicyTest.kt` |

## 3. Modi und Fähigkeiten

`CommunicationCapabilities` beschreibt jede Funktion explizit als `NATIVE`, `WEBVIEW`,
`LOCAL_ONLY` oder `UNSUPPORTED`.

- **Demo:** `DEMO_NATIVE` — Mail-Eingang, Senden, geplanter Versand, Snooze, Suche sowie
  Kanäle, Senden, Antworten, Reaktionen, Anheften, Stummschalten und Suche sind nativ.
- **Echt:** `WEBVIEW_FALLBACK` — Posteingang, Senden, Kanalliste, Kanal-Senden und Antworten
  laufen über die WebView; Snooze ist `LOCAL_ONLY`; geplanter Versand, Suche und native
  Kanal-Zusatzfunktionen sind `UNSUPPORTED`. Die UI blendet nicht verfügbare Aktionen aus
  oder erklärt sie über `CommunicationFallbackScreen`.

## 4. Persistenz und Hintergrundausführung

- Ablage in `filesDir` als atomare JSON-Dateien mit `.bak`-Fallback:
  - `communication_outbox_v1.json`
  - `communication_snooze_v1.json`
  - `communication_reminders_v1.json`
- WorkManager-Unique-Names:
  - `communication_outbox_<id>` (`ScheduledSendWorker`, Constraint `NetworkType.CONNECTED`)
  - `communication_snooze_<id>` (`SnoozeRestoreWorker`)
  - `communication_reminder_<id>` (`ReminderNotifyWorker`)
- `CommunicationWorkPolicy` (`CommunicationBackgroundPolicy.kt`) ist die reine, testbare
  Planungslogik:
  - Senden erst, wenn `now >= scheduledAtMillis`; zu frühes Aufwachen plant neu statt zu senden.
  - Re-Arm nach Boot, App-Start, Paket-Update und Uhrzeit-/Zeitzonenwechsel über
    `CommunicationRuntime.rearmPendingWork()`; `SchoolAlarmReceiver` ruft dies für
    `BOOT_COMPLETED`, `MY_PACKAGE_REPLACED`, `TIME_SET` und `TIMEZONE_CHANGED` auf,
    `MainScreen` beim Start. Für Items im Status `SENDING` nutzt das Re-Arm
    `ExistingWorkPolicy.KEEP`, damit ein laufender Sende-Worker nicht abgebrochen wird;
    nur `SCHEDULED`-Items werden mit neu berechneter Verzögerung ersetzt.
  - Snooze- und Erinnerungs-Worker planen bei zu frühem Lauf neu (`APPEND_OR_REPLACE`),
    statt fälschlich eine Erinnerung anzulegen oder zu früh zu feuern.
  - Eine zugestellte Erinnerung wird nur dann aus dem Store entfernt, wenn die
    Benachrichtigung tatsächlich gepostet wurde (`postReminder` liefert `Boolean`). Fehlt
    `POST_NOTIFICATIONS`, bleiben Erinnerung und fällige Snoozes gespeichert, statt still
    verloren zu gehen.
- **Debug-Fault-Injection:** Developer Options → `FAULT-INJECTION` (`Aus`/`FAILED`/`UNKNOWN`).
  Wird nur in `FLAG_DEBUGGABLE`-Builds **und** nur im Demo-Modus angewandt; ein echter Versand
  kann dadurch nie beeinflusst werden. `FAILED` erzeugt `Fault-Injection: Versand fehlgeschlagen`,
  `UNKNOWN` erzeugt `Fault-Injection: Zustellung unklar` und wird nie automatisch wiederholt.
- **Debug-Hintergrundtest:** Developer Options → `Hintergrund-Test planen (120 s)` (nur in
  Debug-Builds sichtbar) plant gemeinsam einen Demo-Versand, eine Snooze-Wiederherstellung
  und eine lokale Erinnerung. `Geplante Nachricht (5 s) testen` plant nur einen Demo-Versand.
  Die Fault-Chips gelten für alle folgenden Demo-Versände, bis `Aus` gewählt wird.

## 5. Geräteprüfung (A142, Android 17, 20.12.2026)

Geprüft mit `assembleDebug`/`installDebug`, `communication_demo_mode=true`,
`POST_NOTIFICATIONS` erteilt, Zeitzone `Europe/Berlin`. Alle Tests nutzen ausschließlich
Demo-Daten; es wurde keine echte Mail und keine echte Chat-Nachricht gesendet.

### Beobachtet und bestätigt

1. **Fault-Injection FAILED (5 s):** WorkManager-Lauf `SUCCEEDED`, Outbox `status=FAILED`,
   `attempts=1`, `lastError=Fault-Injection: Versand fehlgeschlagen`; UI zeigte
   `Fehlgeschlagen` samt Fehlertext; keine automatische Wiederholung beobachtet.
2. **Fault-Injection UNKNOWN (5 s):** Outbox `status=UNKNOWN`, `attempts=1`,
   `lastError=Fault-Injection: Zustellung unklar`; nach 12 s weiterhin `UNKNOWN` (kein Auto-Retry);
   UI zeigte `Status unbekannt` mit `Angekommen` / `Nicht angekommen`.
3. **Fault-Modus `Aus`:** normaler 5-s-Test wurde `SENT`.
4. **Reboot:** 120-s-Hintergrundtest (Versand + Snooze + Erinnerung) geplant, Gerät vor
   Fälligkeit neu gestartet, App danach **nicht** geöffnet. Nach dem Hochfahren wurden alle drei
   Jobs ohne App-Öffnen zugestellt: Outbox `SENT attempts=1`, Snooze und Erinnerung aus den
   JSON-Stores entfernt, Benachrichtigungen `Geplant gesendet`, `Termin: Test-Erinnerung` und
   `Zurückgestellt: Klausur am 14.01. – Raum und Hilfsmittel` vorhanden. Offene Alt-Jobs
   (Snooze, Erinnerung, periodischer Sync) waren in `dumpsys jobscheduler` wieder eingeplant;
   der `BREAK_NOTIFY`-Wecker war in `dumpsys alarm` wieder gesetzt.
5. **Force-Stop (strikt):** Hintergrundtest (Ziel 13:55:06) geplant, App um 13:53:13 per
   `am force-stop` beendet. Um 13:56:44 – rund 98 s nach dem Ziel – waren weiterhin 0 Jobs der
   App im Jobscheduler, kein Prozess lief und die Outbox stand auf `SCHEDULED attempts=0`
   (keine Zustellung). Nach dem Öffnen der App um 13:56:46 wurde der überfällige Lauf sofort
   neu eingeplant und war um 13:56:56 `SENT attempts=1`; Snooze und Erinnerung waren entfernt.
   In einem ersten Durchlauf wurde die App vor Fälligkeit wieder geöffnet; der verbleibende
   Lauf wurde mit Restzeit (40 s) neu enqueued und exakt zum Ziel zugestellt. Force-Stop ist
   eine Android-Grenze: Vor dem erneuten Öffnen kann die App nicht aufwachen.
6. **App-Start-Re-Arm:** Beim Öffnen nach Force-Stop wurden offene Outbox-/Snooze-/
   Erinnerungs-Jobs mit Restzeit bzw. bei Überfälligkeit mit Delay 0 neu enqueued und danach
   zugestellt.
7. **Doze (`dumpsys deviceidle force-idle`):** Test `135e4228` (Ziel 14:09:24) geplant, App per
   Home in den Hintergrund, Akku per `dumpsys battery unplug` getrennt, ab 14:07:33 im Idle.
   Um 14:09:44 (20 s nach Fälligkeit) war das Gerät im echten Doze (`mWakefulness=Dozing`,
   `mScreenOn=false`, `mState=IDLE`): Outbox `SCHEDULED attempts=0`, Snooze und Erinnerung noch
   offen. Nach `dumpsys deviceidle unforce` um 14:09:46 und `dumpsys battery reset` war der
   Tiefzustand um 14:10:11 `ACTIVE`, die Outbox `SENT attempts=1`, Snooze und Erinnerung waren
   entfernt. Zustellung wird in Doze also verzögert (dokumentierte Android-Grenze); es wird
   kein Exact-Alarm für Nachrichten genutzt.
8. **Zeitzone/Uhrzeit:** Test `774eccd3` (Ziel 14:16:48 CET) geplant. Umstellung auf
   `Asia/Tokyo` (`auto_time_zone=0`): `TIMEZONE_CHANGED`-Broadcast in der Broadcast-Historie
   beobachtet, Ziel-Epoch unverändert, Outbox weiter `SCHEDULED`. Uhr um 10 Minuten
   zurückgestellt (`auto_time=0`): kein Frühversand, Outbox blieb `SCHEDULED attempts=0`.
   Uhr auf Ziel + 5 s vorgestellt: Zustellung innerhalb von ~9 s, Outbox `SENT attempts=1`,
   Snooze und Erinnerung entfernt (Re-Arm über `TIME_SET` und Fälligkeitsprüfung). Danach
   `Europe/Berlin`, `auto_time=1`, `auto_time_zone=1` wiederhergestellt; Gerätezeit lag
   innerhalb 1 s zur Host-Zeit. Presets nutzen explizit `Europe/Berlin`; Epoch-Ziele bleiben
   absolut (Unit-Tests decken DST/Zeitzonen zusätzlich ab).
9. **Notifications:** Die Nachrichtenkanäle `communication_outbox`,
   `communication_snooze`, `communication_digest`, `communication_reminder` werden angelegt;
   Deep-Link-Ziele `mail`, `channels`, `scheduled` sind in `CommunicationRuntime.kt` definiert.

### Noch nicht beobachtet / offen

- **Echte IMAP-/SMTP-Anbindung (Schritt 3/4):** blockiert, bis der Nutzer bestätigt, dass der
  IMAP-/SMTP-Host der Schule funktioniert, und Host/Zugangsdaten sowie einen ausdrücklichen
  Test-Empfänger/-Inhalt freigibt. Es wurden keine Endpunkte erfunden und keine echten
  Nachrichten gesendet.
- **Echter Messenger-/Matrix-Zugriff:** nur Analyse, siehe Abschnitt 7; nicht implementiert.
- **Echte IServ-WebView-Sitzung:** Der WebView-Fallback ist implementiert, aber ohne
  Nutzerbestätigung wurde keine echte Mail-/Chat-Aktion ausgelöst.

## 6. Nächste Schritte für natives Mail (falls freigegeben)

1. Bestätigung des Nutzers einholen: IMAP-/SMTP-Host, Ports, TLS, Benutzername und Passwort
   (Passwort nur über Keystore/EncryptedSharedPreferences, opt-in, niemals loggen).
2. Setup-Screen für Host/Port/Benutzername/Passwort mit Verbindungstest (IMAP-Login read-only).
3. `ImapMailRepository` hinter `MailRepository` implementieren und über eine Capability-Flag
   freischalten: Ordnerliste, Nachrichtenliste, Detail, Anhänge, Suche; Demo-Modus bleibt
   unverändert verfügbar.
4. Erst nach erfolgreichem Read-only-Test den SMTP-Versand anbinden und geplanten Versand,
   Undo und Snooze auf das echte Repository umstellen; Test nur an die eigene Adresse mit
   ausdrücklicher Bestätigung von Empfänger und Inhalt.
5. Sicherheitsregeln einhalten: keine Zugangsdaten/Tokens/Inhalte in Logs; bei unklarer
   Zustellung `UNKNOWN` belassen und nie automatisch erneut senden.

## 7. Messenger-Spike (Step 5, nur Bericht)

**Frage:** Ist ein Matrix-Token legitim aus der bestehenden IServ-WebView-Sitzung erhältlich?

**Befund:**

- IServ dokumentiert den Messenger funktional (`https://doku.iserv.de/modules/messenger`), aber
  ohne öffentliche API-/Token-Spezifikation.
- Der Messenger basiert auf Matrix. Das inoffizielle Projekt `YONN2222/IservAPI` (GitHub,
  TypeScript-SDK, nicht von IServ) zeigt den Ablauf:
  1. Login über das IServ-Webformular mit Benutzername/Passwort und Session-Cookies.
  2. `GET https://<host>/iserv/messenger/`.
  3. `POST https://<host>/iserv/messenger/authenticate` mit denselben Cookies; Antwort enthält
     `access_token` und `user_id`.
  4. Matrix-Client-API unter `https://<host>/_matrix/client/v3` mit
     `Authorization: Bearer <access_token>`.
- Damit ist ein Token technisch über einen **undokumentierten internen Web-Endpunkt** aus
  einer angemeldeten IServ-Sitzung erhältlich (auch aus der WebView desselben Ursprungs
  denkbar). Es ist **keine** offizielle, stabile oder zugesicherte API; Token-Ablauf,
  Einwilligung, E2EE (`m.room.encrypted` kann ohne Schlüssel nicht gelesen werden) und
  Serverkonfiguration sind ungeklärt. Ohne echten Schulhost/Login wurde der Endpunkt nicht
  live geprüft.

**Empfehlung:** WebView-Fallback beibehalten. Keine Implementierung auf Basis des
undokumentierten Endpunkts, solange IServ keine offizielle API zusichert und der Nutzer
dem nicht ausdrücklich zustimmt.

## 8. Bauen, Testen, Installieren

```bash
# Im Projekt (Git Bash, Android SDK muss gesetzt sein)
JAVA_HOME=/pfad/zu/jdk-17 ./gradlew testDebugUnitTest --console=plain
JAVA_HOME=/pfad/zu/jdk-17 ./gradlew lintDebug --console=plain
JAVA_HOME=/pfad/zu/jdk-17 ./gradlew assembleDebug installDebug --console=plain
```

Hinweis: `gradle/gradle-daemon-jvm.properties` kann in dieser Umgebung Java 25 erzwingen und
`lintDebug` auf JDK 17 stören; die Datei darf nicht dauerhaft geändert werden. Der letzte
vollständige Lauf auf JDK 17 ergab `263/263` Unit-Tests grün, `lintDebug` mit 0 Fehlern
(27 vorbestehende Warnungen, u. a. `AppStateCard`-ModifierReihenfolge und Abhängigkeitsversionen)
und `assembleDebug`/`installDebug` erfolgreich (Details im Abschlussbericht).

## 9. Bekannte Grenzen

- Keine Exactly-once-Zustellung: nach unklarer Zustellung nur `UNKNOWN` und manuelle Klärung.
- Force-Stop und Doze können Zustellungen verzögern oder bis zum nächsten App-Start aussetzen.
- Native Funktionen im echten Modus sind bewusst nicht vorgetäuscht; sie sind über
  Capabilities als WebView/lokal/nicht unterstützt gekennzeichnet.
- Siehe `docs/COMMUNICATION_REDTEAM.md` für die vollständige Risikotabelle.
