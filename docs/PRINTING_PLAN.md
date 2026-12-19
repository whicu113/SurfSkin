# Druckmodul-Status & Architektur (Arbeitsstand `freebuff/next-task-for-github-repo`)

Stand: **19.12.2026**

Branch: `freebuff/next-task-for-github-repo` (HEAD `d3eafe6`; Arbeitsstand nicht committet). Dieser Klon hat kein Git-Remote und keinen `feat/printing`-Ref; `main` ist nicht ausgecheckt und wurde nicht verändert. Basis-Commit: `6151946`.

Status: **umgesetzt als Verbesserung der bestehenden IServ-Druckseite; Live-Prüfung gegen `/iserv/job/...` steht aus.**

> **Sicherheitsregel für Entwicklung und Tests:** Es wird niemals ein Druckauftrag ausgelöst. Der IServ-Druckbutton (`#print_actions_print`) und „Druckauftrag senden“ werden in Tests oder manueller Prüfung nicht geklickt. Es gibt keine IPP-`Print-Job`-Anfrage und keine Testdokumente an echte Drucker. Live-Untersuchungen sind ausschließlich lesend.

---

## 1. Was umgesetzt ist

### 1.1 Einbindung in die bestehende IServ-Sitzung

- Die App nutzt die vorhandene angemeldete `WebView` in `MainScreen.kt` über `IservPrintSession`. Es gibt **keine** zweite `WebView`, **kein** Auslesen von `CookieManager`, **keine** gespeicherten Passwörter und **keine** eigene Anmeldung.
- Alle lesenden Skripte (`IservPrintExtractor`) lesen nur die bestehende `/iserv/job/...`-Seite: Druckerprofile, Räume, Kopienbereich, Seitenzahl, `data-unknown`, Warnung, Kosten-/Guthaben-Präsenz. Sie lesen weder `document.cookie` noch `#print__token`, `#jobname` oder Benutzernamen.
- Alle schreibenden Skripte (Profil-Radio setzen, Kopien setzen, „Alle Drucker anzeigen“, nativer Druckbutton) prüfen `window.top === window.self`, den Pfad `/iserv/job/`, `table.printerchoice` und das IServ-Druckformular.
- IServ bleibt allein verantwortlich für Login, Berechtigungen, Guthaben, Kosten, Kontingente und den eigentlichen Druckauftrag. Es werden keine IServ-Endpunkte erfunden und keine HTTP-POSTs selbst gebaut.

### 1.2 Einstiegspunkt und Navigation

- Einstieg: **Mehr → Drucken** im „Mehr“-Bottom-Sheet (`MainScreen.kt`), Ansichtsmodus `VIEW_MODE_PRINT = 5`.
- In `VIEW_MODE_PRINT` werden die äußere `TopAppBar`, die Modus-Umschaltleiste (`Plan / IServ / Feed / Inventar / Sammlung`) und die untere `TagesbandBottomTabBar` ausgeblendet (`MainChromePolicy`). Die Druckansicht bringt ihre eigene Kopfzeile mit Zurück-Pfeil und Debug-Symbol mit.
- System-Zurück in der Druckübersicht führt zu `VIEW_MODE_NATIVE`; in der Profil-Detailansicht zuerst zurück zur Übersicht (`BackHandler`). Alle anderen Ansichten behalten ihr bisheriges Verhalten.

### 1.3 Druckerprofile, Suche und Profilfamilien

- `IservPrintParser` parst Live-JSON und anonymisierte Fixtures (`app/src/test/resources/iserv_print/`).
- `PrinterProfileFamilyGrouper` gruppiert nur innerhalb desselben Raums anhand bekannter Namensvarianten (`A3`, `A4`, `doppelseitig`, `einseitig`, `MP-Fach`, `EinzugVorne`). Mehrdeutige identische Einträge (3× `Oki AirPrint`) bleiben getrennt. Gruppen sind als „Drucker-Gruppe (ungeprüft)“ gekennzeichnet.
- Fixture-Ergebnis: 24 Profile in 8 Räumen, 6 vorgeschlagene Familien, 11 Einzelprofile.
- `IservPrintScreen` bietet Suche nach Drucker, Raum und Variante sowie Karten- und Detailansicht. Profile ohne `runtimeValue` werden verworfen.

### 1.4 Fähigkeiten und optionale lesende IPP-Abfrage

- Technische Fähigkeiten werden nur angezeigt, wenn sie der Drucker per IPP meldet, oder klar als Herkunft „Im IServ-Profilnamen angegeben“ gekennzeichnet. Fehlende Attribute erscheinen als „Nicht gemeldet“ oder „Nicht ermittelbar“, nie als „nicht unterstützt“ und nie erfunden.
- Die IPP-Abfrage ist rein lesend (`Get-Printer-Attributes`, `IppEncoder` kennt nur diesen Vorgang), manuell pro Gruppe auslösbar und nur für private/Link-Local-Adressen erlaubt (`IppAddressPolicy`). Öffentliche Adressen, Loopback (im Produktivbetrieb), Multicast und unspezifizierte Adressen werden abgelehnt.
- `ipps://` wird bevorzugt; `ipp://` zeigt einen Klartext-Hinweis. Selbstsignierte Zertifikate werden über einen verbindungslokalen TOFU-Trust-Manager mit SHA-256-Pinning geprüft. Pins werden in `SharedPreferencesTofuPinStore` (`surfskin_printing_tofu_pins`) pro `host:port` gespeichert.
- Vor der Bestätigung eines unbekannten Zertifikats zeigt die Detailansicht Host, Subjekt und den vollständigen SHA-256-Fingerabdruck. Bei geändertem Fingerabdruck wird die Verbindung abgebrochen und der gespeicherte Pin bleibt erhalten.
- Ein IPP-Fehler liefert `UNKNOWN`-Fähigkeiten und bricht das normale IServ-Drucken nicht.

### 1.5 Bestätigungsdialog und `PrintSubmitGate`

- Ein Druckauftrag kann nur über `PrintConfirmDialog` und ausdrückliche Bestätigung ausgelöst werden. Der Dialog zeigt Profil, Raum, Varianten, Seitenzahl, Kopien, Kosten und ggf. die Externe-IP-Warnung.
- `PrintSubmitGate.prepareConfirmation` erzeugt einen einmaligen `SubmitConfirmationToken` (Profil, Kopien, Context-Epoch), nur wenn kein Fixture-Modus, Profil nicht deaktiviert/nicht leer und Kopien ≥ 1.
- `requestSubmit` verlangt genau diesen Token und lehnt sonst ab: ohne Bestätigung, nach Abbruch (`cancelConfirmation`), bei Fixture-Vorschau, deaktiviertem/leerem Profil, ungültigen Kopien, Doppeltipp während eines laufenden Vorgangs, geändertem Profil/Kopien und veraltetem Context-Epoch (z. B. nach Seitenwechsel/Refresh). Ein Token ist strikt einmalig verwendbar.
- Die Fixture-Vorschau (nur Debug-Build) setzt `isFixturePreview = true`, deaktiviert den Senden-Button und blockiert im Gate. Beim Laden der Vorschau werden offene Bestätigungen und IPP-Ergebnisse verworfen.
- Der native Druckbutton der bestehenden IServ-Seite (`#print_actions_print`) wird nur als letzter Schritt nach bestandener Gate-Prüfung geklickt.

---

## 2. Paketstruktur (`app/src/main/java/com/monkee/iservplan/printing/`)

```text
printing/
├── core/
│   ├── CapabilitiesEngine.kt              # IPP-Attribute → CapabilityAssessment (SUPPORTED/NOT_REPORTED/UNKNOWN)
│   ├── PrintDisplayFormatter.kt           # Formatierung, anonymisierte Zusammenfassung/Diagnose
│   ├── PrintModels.kt                     # Modelle für PrinterInfo, Capabilities, PrintJob, Enums
│   ├── PrinterCapabilityDisplayPolicy.kt  # Herkunfts-Zeilen für Fähigkeiten
│   ├── PrinterProfileFamilyGrouper.kt     # Vorschlags-Gruppierung je Raum
│   └── ProfileLabelHints.kt               # Namenshinweise (A3, doppelseitig, …)
├── iserv/
│   ├── IservPrintExtractor.kt             # eng begrenzte JS-Snippets
│   ├── IservPrintModels.kt                # IservPrintProfile, IservPrintPageState, Diagnostics
│   ├── IservPrintParser.kt                # JSON/HTML-Fixture-Parser
│   └── IservPrintSession.kt               # WebView-Brücke, PrintSubmitGate, SubmitConfirmationToken
├── ipp/
│   ├── IppAddressPolicy.kt                # private/Link-Local-Prüfung
│   ├── IppClient.kt                        # lesender Get-Printer-Attributes-Client
│   ├── IppDecoder.kt / IppEncoder.kt       # RFC-8010/8011-Codec (nur Get-Printer-Attributes)
│   ├── IppModels.kt
│   └── IppTransport.kt                     # Socket/SSL-Transport, Größenlimits, TOFU-Hook
├── security/
│   └── TofuPinning.kt                      # TOFU-TrustManager, InMemory-/SharedPreferences-PinStore
└── ui/
    ├── IservPrintDebugPanel.kt             # Debug-Diagnose (nur FLAG_DEBUGGABLE)
    ├── IservPrintScreen.kt                 # Übersicht, Suche, Raumkarten, Demo-Vorschau
    ├── IservPrinterCards.kt                # Familien-/Einzelkarten
    ├── PrintConfirmDialog.kt               # Pflicht-Bestätigung
    ├── PrinterProfileDetailScreen.kt       # Detailansicht, Fähigkeiten, manuelle IPP-Zuordnung
    └── PrinterTestScreen.kt                # Debug-Testdialog für lesende IPP-Abfragen
```

Navigation: `ui/screens/MainChromePolicy.kt` (reine Sichtbarkeitsregeln) und `MainScreen.kt` (`VIEW_MODE_PRINT`).

---

## 3. Teststand und Verifikation (19.12.2026)

### Ausgeführt

- **JVM-Unit-Tests:** `189/189` bestanden (`0` Fehler/Fehlschläge/übersprungen, 30 Testklassen) mit `.\gradlew.bat testDebugUnitTest --console=plain` (Windows Git Bash, JDK aus Android Studio JBR, Android SDK 35).
- Abgedeckt: Navigation-Sichtbarkeit in/außerhalb von `VIEW_MODE_PRINT`, `PrintSubmitGate` (Abbruch, Fixture, deaktiviert, ungültige Kopien, fehlender/veralteter/doppelter Token, Kontextwechsel), Parser-Extraktion (24 Profile/8 Räume, fehlende Runtime-Werte, geklemmte Kopien), Gruppierung (6 Familien/11 Einzelprofile, Oki AirPrint getrennt), Fähigkeiten (vollständig, teilweise, leer, fehlgeschlagen/unbekannt), IPP-Codec/Capabilities/Transport/TOFU-Policy, exakte IServ-Routen (`IservWebPagePolicyTest`), Display-Wiederherstellung in Node.js (`JsInjectorScriptBehaviorTest`) sowie JS-Sicherheitsinvarianten.
- **Debug-Build:** `assembleDebug` erfolgreich (`BUILD SUCCESSFUL`, `app-debug.apk` 22.862.669 Bytes, ca. 22 MB); `adb install -r` auf `A142` erfolgreich, App-/Anmeldedaten blieben erhalten.
- **A142-Geräteprüfung:** Tagesband/Tageswechsel, `Freunde & Profile`, Mehr → Drucken mit Leerzustand, `Dokument in IServ öffnen` → `/iserv/file/-/Files` mit sichtbaren Zeilen (DOM 14/14, keine `isp-hide`, keine gespeicherten Display-Attribute, kein Banner), Timetable-Route mit `Mein Stundenplan`/Kursleiste/Filter, System-Zurück, Fixture-Vorschau mit Übersicht/Detail/Kopien/Technische Details, App-Logcat ohne Fatals/Exceptions/Print-Job.

### Nicht ausgeführt / offene Verifikation

- **Keine echten Druckaufträge** und keine Formularübermittlung.
- **Keine Live-DOM-Prüfung** gegen eine echte `/iserv/job/...`-Seite; auf dem A142 wurden nur Files-/Timetable-Seiten und die Fixture-Vorschau geprüft.
- **Bestätigungsdialog nicht auf dem Gerät geöffnet** (Testregel); nur Quellcode und JVM-Tests. Das exakte Label `Prüfe …` war beim schnellen Refresh nicht zuverlässig als Screenshot erfassbar.
- **Kein echter IPP-/IPPS-Drucker** getestet; TOFU-Pinning ist mit Unit-Tests (Fake-Zertifikate, Fake-Server) geprüft, nicht mit Schul-Hardware.
- Nach Kaltstart kann beim ersten WebView-Laden ein vorübergehender DNS-Fehler auftreten; Retry funktioniert.
- Arbeitsstand bleibt uncommittet auf `freebuff/next-task-for-github-repo`; kein Remote, kein `feat/printing`-Ref; `main` unverändert.

### Nächste manuelle Schritte (nur lesend, niemals drucken)

1. Auf dem Gerät über den regulären IServ-Druckweg ein Druckdokument öffnen (`/iserv/job/...`), aber **nicht** senden.
2. In der App **Mehr → Drucken** öffnen: Navigation muss ausgeblendet sein; Zurück-Pfeil und System-Zurück müssen funktionieren.
3. Profile, Räume, Suche und Detailansicht mit den Fixtures vergleichen. Debug-Diagnose kann kopiert werden (redigiert).
4. Optional Debug-Build-Fixture-Vorschau: Senden muss deaktiviert bleiben (auf A142 bereits geprüft).
5. Keine Bestätigung „Druckauftrag senden“ antippen; Dialog ohne separate Freigabe nicht öffnen.

---

## 4. Bewusst nicht enthalten / bekannte Grenzen

- Kein eigener Druckdienst, kein Backend, keine Cloud, keine neue Abhängigkeit.
- Kein IPP-`Print-Job`, keine automatische Druckererkennung (mDNS), kein Datei-Import/Share-Intent und kein Dokument-Upload.
- Keine echte physische Geräteidentität: Profilfamilien sind nur Vorschläge auf Basis von Raum und Namensstamm; die drei `Oki AirPrint`-Profile bleiben getrennt.
- Kosten/Guthaben werden nicht erfunden: ohne belegte DOM-Angabe steht „Kosten nicht ermittelbar“.
- TOFU-Pins schützen nur lokal gegen nachträglichen Zertifikatstausch; sie beweisen keine Druckerauthentizität gegenüber einem Angreifer beim ersten Kontakt.
- Schul-Nutzungsordnung und Datenschutz bleiben Sache des Projektinhabers; der bestehende Marken-Disclaimer bleibt sichtbar.
