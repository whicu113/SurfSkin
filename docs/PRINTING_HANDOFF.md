# Übergabedokumentation: SurfSkin Druckmodul (Arbeitsstand `freebuff/next-task-for-github-repo`)

Stand: **19.12.2026**

Branch: `freebuff/next-task-for-github-repo` (HEAD `d3eafe6`, `Docs: Printing project handoff`)

Dieser Klon hat **kein Git-Remote** und **keinen lokalen oder entfernten `feat/printing`-Ref**. Der Branch enthält die bisherigen Printing- und Tagesband/Freundesprofil-Commits; alle Korrekturen vom 19.12.2026 liegen als nicht committeter Arbeitsstand vor. Eine Integration in einen `feat/printing`-Branch ist noch nicht erfolgt. Basis-Commit: `6151946` (nicht `main`; `main` ist hier nicht ausgecheckt und wurde nicht verändert).

> **Oberste Sicherheitsregel:** In Tests und manueller Prüfung wird **niemals** ein Druckauftrag ausgelöst. Der Button `#print_actions_print` bzw. „Druckauftrag senden“ wird nicht geklickt. Live-Untersuchungen sind ausschließlich lesend.

---

## A. Projektziel

SurfSkin verbessert die bestehende IServ-Druckfunktion, ohne ein eigenes Drucksystem zu bauen:

- **Übersichtliche Gruppierung:** Zusammengehörige IServ-Druckprofile werden als vorschlagsweise Profilfamilien unter einer kompakten Karte dargestellt.
- **Vollständige Fähigkeitsanzeige:** Zusätzliche technische Druckerfähigkeiten (Papierformate, Papierarten, Fächer/Einzug, Farbe, Duplex, Ausrichtung, Qualität, Auflösung, Finishings, Ausgabefächer) werden mit eindeutiger Herkunftskennzeichnung angezeigt.
- **Bestehende IServ-Sitzung:** Verwendet ausschließlich die vorhandene angemeldete `WebView` in `MainScreen.kt` (keine zweite `WebView`, kein Auslesen von `CookieManager`, keine Passwortspeicherung).
- **Verantwortlichkeit bei IServ:** IServ bleibt allein verantwortlich für Login, Berechtigungen, Guthaben, Kosten, Kontingente und den eigentlichen Druckauftrag (`#print_actions_print`).
- **IPP ausschließlich lesend:** `Get-Printer-Attributes` dient nur zur optionalen Ermittlung zusätzlicher technischer Informationen bei ausdrücklicher manueller Zuordnung. Keine IPP-Druckjobs, keine Discovery.

---

## B. Entwicklungsstand (Commit-Verlauf)

| Commit | Inhalt |
|---|---|
| `4c59971` | `Printing: Phase 3 - lesende IPP-Abfrage, TOFU-Pinning, Testbildschirm` (IPP-Unterbau) |
| `4cad711` | `Printing: Phase 3b - Anzeige` (Druckerfähigkeiten & Formatierung) |
| `dcfd092` | `Printing: Phase 3c - Korrekturen` |
| `53095cf` | `Printing: Diagnose` (redigierte Diagnosefunktion) |
| `5e18981` | `Fix: QR-Flake` |
| `cf4ec77` | `Fix: IServ-Drucker nicht mehr ausblenden` (anonymisierte IServ-Fixtures + CSS-Konflikt `.isp-hide` behoben) |
| `d4f4082` | `Printing: IServ-Druckerübersicht und Profilgruppen` (Compose-Druckoberfläche, Gruppierung, IPP-Policy, Debug-Panel, MainScreen-Einstieg) |
| `6ad4272` | `Fix: Printing UI Fixture Preview and Device QA` (`debug/assets/iserv_print/profiles.json`, scrollbarer Leerzustand, `PrintSubmitGate`, Screenshots auf `A142`) |
| `a8a1074` | `Printing: Live IServ WebView Integration` (Top-Frame- & `/iserv/job/`-Context-Guard, `SubmitConfirmationToken`, URL-abhängiger Live-Refresh, Datenquellen-Diagnose) |
| `d3eafe6` | `Docs: Printing project handoff` |
| Arbeitsstand 19.12.2026 (nicht committet) | Navigation/Druckmodus-Fixes, sichtbare Files-Zeilen, exakte Timetable-Routen, sichere Display-Wiederherstellung, 189 JVM-Tests und A142-Verifikation |

---

## C. Aktuelle Architektur (`app/src/main/java/com/monkee/iservplan/printing/`)

- **`iserv/IservPrintExtractor.kt`:** Erzeugt eng begrenzte JS-Snippets für die bestehende `/iserv/job/...`-Seite. Alle mutierenden Skripte prüfen verbindlich `window.top === window.self`, URL-Pfad `/iserv/job/`, `table.printerchoice` und `form[name="print"], .print-job form`. Liest weder `document.cookie`, noch `#print__token`, noch `#jobname`.
- **`iserv/IservPrintParser.kt`:** Parst Live-JSON aus `WebView.evaluateJavascript` und anonymisierte Fixtures (`profiles.json`, `print_page_initial.html`, `print_page_all_visible.html`). Profile ohne nutzbaren `runtimeValue` werden verworfen, damit Gruppierung und Auswahl keine leeren Identitäten erhalten. `costText` bleibt ohne belegte Kostenangabe strikt `"Kosten nicht ermittelbar"`.
- **`iserv/IservPrintSession.kt`:** Dünne Brücke (`IservPrintWebBridge`) zur bestehenden `WebView` ohne zweite `WebView` und ohne HTTP-POSTs. `PrintSubmitGate` verlangt eine zuvor per `prepareConfirmation` erzeugte, einmalige `SubmitConfirmationToken`-Bestätigung (Profil, Kopien, Context-Epoch). Ohne gültige Bestätigung, im Fixture-Modus, bei deaktivierten/leeren Profilen, ungültigen Kopien, Abbruch, Doppeltipp oder veralteter Bestätigung wird nichts ausgeführt.
- **`core/ProfileLabelHints.kt` & `core/PrinterProfileFamilyGrouper.kt`:** Deterministische Extraktion bekannter Varianten-Suffixe (`A3`, `A4`, `doppelseitig`, `einseitig`, `MP-Fach`, `EinzugVorne`) und verlustfreie Gruppierung ausschließlich innerhalb desselben Raums. Identische mehrdeutige Einträge (z. B. 3× `Oki AirPrint`) bleiben strikt getrennt.
- **`core/CapabilitiesEngine.kt`:** Mappt gelesene IPP-Attribute inkl. `media-type-supported`, `media-source-supported`, `print-quality-supported` und `printer-resolution-supported` auf die getrennten Status `SUPPORTED`, `NOT_REPORTED` und `UNKNOWN` (`SchoolApprovalState.UNKNOWN`).
- **`core/PrinterCapabilityDisplayPolicy.kt`:** Erstellt Fähigkeitszeilen mit expliziter Herkunft (*Vom Drucker gemeldet*, *Im IServ-Profilnamen angegeben*, *Nicht gemeldet*, *Nicht ermittelbar*, *IPP-Ziel nicht zugeordnet*). Fehlende Attribute werden nicht als „nicht unterstützt“ dargestellt und nicht erfunden.
- **`ipp/IppClient.kt`:** Ausschließlich lesender IPP-/IPPS-Client (`Get-Printer-Attributes`) mit `IppAddressPolicy` (nur private/Link-Local-Adressen) und `TofuPinning`.
- **`security/TofuPinning.kt`:** TOFU-Pins werden in der Druckansicht jetzt über `SharedPreferencesTofuPinStore` (`surfskin_printing_tofu_pins`) pro `host:port` gespeichert. Die manuelle IPP-URI und Abfrageergebnisse bleiben sitzungslokal.
- **`ui/IservPrintScreen.kt` & zugehörige UI-Dateien:** Compose-Oberfläche unter **Mehr → Drucken** in `MainScreen.kt` (`VIEW_MODE_PRINT`) mit Raumstruktur, Suchfeld, Profilfamilien-Karten (`IservPrinterCards.kt`), Detailansicht (`PrinterProfileDetailScreen.kt`), verbindlichem Bestätigungsdialog (`PrintConfirmDialog.kt`) und Debug-Panel (`IservPrintDebugPanel.kt`, nur `FLAG_DEBUGGABLE`).
  - Im Zertifikatsdialog der Detailansicht werden Host, Subjekt und der vollständige SHA-256-Fingerabdruck angezeigt, bevor der Nutzer bestätigt. Bei einem Pin-Mismatch werden erwarteter und erhaltener Fingerabdruck angezeigt; der gespeicherte Pin bleibt erhalten.
  - Die Detailansicht fängt die System-Zurück-Taste ab und kehrt zur Druckübersicht zurück.
- **Navigation (`MainScreen.kt`, `ui/screens/MainChromePolicy.kt`):** In `VIEW_MODE_PRINT` sind die normale Bottom-Navigation (`TagesbandBottomTabBar`), die obere `TopAppBar` und die Modus-Umschaltleiste ausgeblendet. Die reine `MainChromePolicy` ist per JVM-Test abgesichert. Die System-Zurück-Taste führt aus `VIEW_MODE_PRINT` zurück zu `VIEW_MODE_NATIVE`. In allen anderen Ansichten bleibt das bestehende Verhalten unverändert.
- **IServ-Seiten & Dateien-Navigation (`data/JsInjector.kt`, `ui/screens/IservWebPagePolicy.kt`, `MainScreen.kt`):** Timetable-Filterung läuft nur auf explizit erkannten Routen (`/iserv/timetable`, `/iserv/dsa-timetable/timetable`, `/iserv/plan`, `/iserv/vertretungsplan`, `/iserv/stundenplan`); andere Seiten werden bereinigt. Verstecken nutzt die Klasse `.isp-hide`; ein vorhandenes Inline-`display` wird nur bei `!important` überschrieben, mit Originalwert und Priorität gespeichert und beim Cleanup exakt wiederhergestellt. `Dokument in IServ öffnen` nutzt den echten Dateien-Link der bestehenden WebView (`/iserv/file/-/Files` als beobachteter Fallback, nie auf Login-Seiten).

---

## D. Bekannte Einschränkungen

1. In den anonymisierten IServ-Fixtures wurden **24 Profile** in **8 Räumen** gefunden.
2. Der Gruppierungsalgorithmus bildet **6 vorgeschlagene Profilfamilien** (`Canon LZ Links`: 2, `Canon LZ Rechts`: 3, `HP LJPro400 LZ`: 2, `HP P2055dn LZ`: 2, `OKI 650 LZ`: 2, `HP P2055dn Ch`: 2).
3. Die übrigen **11 Profile** bleiben eigenständig (`UNRESOLVED`).
4. Es existieren **keine** im IServ-DOM nachgewiesenen physischen Geräteidentitäten (`printer-uuid`, MAC, IP, Seriennummer).
5. Die **drei `Oki AirPrint`-Profile** in `IPADS-Lehrer` bleiben strikt getrennt.
6. **IPP-Ziele sind nicht automatisch zugeordnet**; ohne manuelle Zuordnung wird `IPP-Ziel nicht zugeordnet` angezeigt.
7. Es wurden **keine realen Druckaufträge** oder Formularübermittlungen getestet. Der Druck-Button wurde nie geklickt.
8. Die Live-Integration gegen eine aktuell offene `/iserv/job/...`-Seite wurde weiterhin **nicht** geprüft. Auf dem A142 wurden die Files-Seite, der Druck-Leerzustand, die Fixture-Vorschau (Übersicht/Detail) und die Timetable-Route geprüft.
9. IServ-Sichtbarkeit sowie Netzwerk-/Raumbeschränkungen (z. B. Externe-IP-Warnung) müssen vollständig respektiert werden.
10. Der Bestätigungsdialog wurde auf dem A142 **nicht geöffnet** (Testregel: keine Bestätigung öffnen oder senden); er ist nur per Quellcode und JVM-Tests geprüft. Das Label `Prüfe …` war beim schnellen Refresh nicht zuverlässig als Screenshot erfassbar; der deaktivierte Zwischenzustand und die Rückkehr in den Normalzustand wurden beobachtet.
11. Es gibt weiterhin keine automatische Druckererkennung (mDNS), keinen Datei-Import/Share-Intent und keinen Upload eigener Dokumente in die IServ-Druckseite.
12. Nach einem Kaltstart kann beim ersten WebView-Laden ein vorübergehender `net::ERR_NAME_NOT_RESOLVED`-Fehler auftreten; ein erneuter Versuch funktioniert. Der App-Logcat zeigte keinen Absturz.

---

## E. Nächster konkreter Arbeitsschritt / offene manuelle Prüfungen

**Nur lesende Live-Prüfung gegen `/iserv/job/...` – weiterhin niemals drucken**

1. Der Nutzer öffnet ein Dokument über den regulären IServ-Druckweg manuell in der bestehenden `WebView` (`/iserv/job/...`). **Nicht** auf „Drucken“ / „Druckauftrag senden“ tippen.
2. In der App **Mehr → Drucken** öffnen und prüfen, dass Bottom-Navigation, obere `TopAppBar` und Modus-Umschaltleiste auch mit echtem Druckkontext ausgeblendet sind.
3. Live-DOM ausschließlich lesend untersuchen: tatsächliche Profile, Raumzuordnungen sowie sichtbare/versteckte Profile erfassen.
4. Live-Daten mit den anonymisierten Fixtures unter `app/src/test/resources/iserv_print/` vergleichen (24 Profile, 8 Räume, 6 vorgeschlagene Familien, 11 Einzelprofile).
5. Suche, Detailansicht und Zurück-Navigation gegen den Live-Kontext prüfen. Den Bestätigungsdialog nur nach ausdrücklicher separater Freigabe und weiterhin ohne Bestätigung/Senden prüfen; aktuell auf dem Gerät nicht geöffnet.
6. Optional bei Debug-Build: Fixture-Vorschau laden und prüfen, dass der Senden-Button deaktiviert bleibt (auf A142 bereits geprüft).
7. Keine Formularübermittlung und keine echten Druckaufträge; keinen echten IPP-Drucker verwenden.

---

## F. Testergebnisse dieses Arbeitsstands (tatsächlich ausgeführt am 19.12.2026)

- **JVM-Unit-Tests:** `189/189` bestanden (`0` Fehler, `0` Fehlschläge, `0` übersprungen, 30 Testklassen).
  - Befehl: `.\gradlew.bat testDebugUnitTest --console=plain` (Windows Git Bash, JDK aus Android Studio JBR, Android SDK 35).
  - Enthalten: `IservPrintParserTest`, `PrintSubmitGateTest`, `MainChromePolicyTest`, `PrinterCapabilityDisplayPolicyTest`, `PrinterProfileFamilyGrouperTest`, `IppClientAndPolicyTest`, `IppCodecAndCapabilitiesTest`, `PrintDisplayFormatterTest`, `PrintDiagnosticFormatterTest`, `PrintConfirmationFormatterTest`, `IservWebPagePolicyTest` sowie `JsInjectorScriptBehaviorTest` (führt die erzeugten JS-Helfer in Node.js aus: Display-Wiederherstellung und exakte Routen).
- **Debug-Build:** `assembleDebug` erfolgreich (`BUILD SUCCESSFUL`, `app/build/outputs/apk/debug/app-debug.apk`, 22.862.669 Bytes, ca. 22 MB).
- **Gerätetests auf `A142`:** `adb install -r` erfolgreich; Anmelde-/App-Daten blieben erhalten. Geprüft: Tagesband inkl. Tageswechsel, `Freunde & Profile`, **Mehr → Drucken** mit neuem Leerzustand, `Dokument in IServ öffnen` → `/iserv/file/-/Files`, sichtbare Dateizeilen (DOM: 14/14 sichtbar, `ispHideCount=0`, `savedDisplayCount=0`, kein Banner), Timetable-Route mit `Mein Stundenplan`/Kursleiste/Filter, System-Zurück zur nativen Ansicht, Fixture-Vorschau mit Übersicht/Detail/Kopien/Technische Details, App-Logcat ohne Fatals/Exceptions/Print-Job. Der Bestätigungsdialog wurde nicht geöffnet; `/iserv/job/...` wurde nicht live geöffnet.
- **Screenshots:** neue Safety-Run-Screenshots unter `C:\Users\minec\AppData\Local\Temp\ux\safety_*.png` (temporär); ältere `after_*.png`/`before_files_fix.png` ebenda.
- **Live-IServ `/iserv/job/...`:** nicht durchgeführt; nur Dateien-/Timetable-Seiten und Fixture-Vorschau geprüft.
- **Kein Druckauftrag ausgelöst, kein Formular übermittelt, kein Print-Job gesendet.**
- **Git:** Arbeitsstand nicht committet auf `freebuff/next-task-for-github-repo`; kein Remote, kein `feat/printing`-Ref; `main` nicht verändert.

Fixtures & QA-Screenshots: versioniert unter `app/src/test/resources/iserv_print/`, `app/src/debug/assets/iserv_print/` und `docs/printing_qa/`.
