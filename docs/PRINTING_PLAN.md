# Druckmodul-Architekturplan (`feat/printing`)

Status: **Phase 3 (Lesende IPP-Abfrage gegen vom Nutzer eingegebenen Drucker, TOFU-Pinning & Developer-Test-UI)**  
Branch: `feat/printing` (abgezweigt von `main`).

---

## 1. Analyse der bestehenden Codebasis

### 1.1 Login, Sitzung und Weiterverwendung (`WebView`, `CookieManager`, `HeadlessPlanFetcher`)
- **Anmeldung ([MainScreen.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/ui/screens/MainScreen.kt#L719-L721), [MainScreen.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/ui/screens/MainScreen.kt#L927)):**
  - `MainScreen` lädt `$baseUrl/iserv/login` in einer `WebView` (`javaScriptEnabled = true`, `domStorageEnabled = true`, `mixedContentMode = MIXED_CONTENT_NEVER_ALLOW`).
  - `CookieManager.getInstance()` verwaltet Session-Cookies (`setAcceptCookie(true)`, `setAcceptThirdPartyCookies(this, true)`). Passwörter werden **nicht** gespeichert; [JsInjector.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/data/JsInjector.kt#L68-L78) prüft lediglich per DOM-Selektor, ob eine Login-Seite aktiv ist.
- **Hintergrund-Sitzung ([BackgroundPlanSyncWorker.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/alarm/BackgroundPlanSyncWorker.kt#L119-L133)):**
  - `HeadlessPlanFetcher` erstellt eine Off-Screen-`WebView` und nutzt automatisch denselben `CookieManager`. Bei `/login` oder `/auth/auth` wird sauber abgebrochen.
- **Weiterverwendung für IServ-Druck (Weg A — zurückgestellt):**
  - Weg A ist **zurückgestellt**, bis echte HTML-Fixtures der Ziel-IServ-Druckseite vorliegen. Es werden keine IServ-Endpunkte erfunden.
  - Später wird eine dedizierte Druck-`WebView` (oder die bestehende Session über `CookieManager`) die reguläre IServ-Druckseite mit den vorhandenen Cookies laden, sodass Login, CSRF-Tokens, Druckguthaben, Kontingente und Druckerfreigaben exakt wie im Browser greifen. Cookies/Tokens werden nicht geloggt oder außerhalb der `WebView` persistiert.

### 1.2 Erreichbare IServ-Druckseiten und -Abläufe
- Im aktuellen Code existieren **noch keine** IServ-Druckpfade; bisher werden nur `$baseUrl/iserv/login` ([MainScreen.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/ui/screens/MainScreen.kt#L927)) und `${prefs.iservBaseUrl}/iserv/timetable` ([BackgroundPlanSyncWorker.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/alarm/BackgroundPlanSyncWorker.kt#L215)) aufgerufen.
- Der genaue Pfad und das DOM-Layout der IServ-Druckfunktion (z. B. `/iserv/print` oder modulare Druck-Endpunkte je nach IServ-Version) müssen über vom Nutzer bereitgestellte HTML-Fixtures/Screenshots modelliert und in Tests gemockt werden — **keine** Test-Requests gegen echte Schulserver.

### 1.3 Verankerung der Schul-URL (`amgsnet.de`) und Multi-Schul-Konfigurierbarkeit
- In [PrefsManager.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/data/PrefsManager.kt#L272-L274) existiert bereits `var iservBaseUrl: String` mit `DEFAULT_ISERV_URL = "https://amgsnet.de"` ([PrefsManager.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/data/PrefsManager.kt#L504)).
- `MainScreen` und `HeadlessPlanFetcher` lesen bereits `prefsManager.iservBaseUrl`.
- **Was konfigurierbar werden muss (für andere IServ-Schulen):**
  1. **UI-Eingabe für `iservBaseUrl`** in `SetupScreen` und/oder `SettingsSheet` (Normalisierung auf `https://...`, kein unsicheres `http://`).
  2. Für das Druckmodul reicht `prefsManager.iservBaseUrl` als Basis-URL; bestehende Stundenplan-/Stundenraster-Defaults bleiben unangetastet.

### 1.4 `usesCleartextTraffic="false"`, `ipp://` (Port 631) und selbstsignierte `ipps://`-Zertifikate
- `AndroidManifest.xml` setzt global `android:usesCleartextTraffic="false"`. **Das bleibt global bestehen.**
- **Kollision mit `ipp://` (Port 631):** `HttpURLConnection` / `WebView` blockieren `http://`- bzw. unverschlüsselte HTTP-Verbindungen, wenn `usesCleartextTraffic="false"` aktiv ist. Eine statische `network_security_config.xml` kann keine beliebigen LAN-IPs zur Laufzeit freigeben.
- **Sichere Lösung ohne globale Ausnahmen:**
  1. **`ipps://` (TLS, Port 631/443) immer bevorzugen.**
  2. **Selbstsignierte Zertifikate bei `ipps://`:** Statt globaler Deaktivierung der Zertifikatsprüfung (`HttpsURLConnection.setDefaultSSLSocketFactory`) wird ein **auf die einzelne Druckverbindung begrenzter** `X509TrustManager` mit **TOFU (Trust On First Use) + SHA-256-Fingerprint-Pinning pro Drucker** eingesetzt. Der Fingerabdruck wird pro Drucker gespeichert; bei einer Änderung wird ausdrücklich gewarnt, und es wird niemals global vertraut.
  3. **Unverschlüsseltes `ipp://`:** Nur über einen dedizierten, vom Nutzer explizit ausgewählten TCP-Socket (`java.net.Socket` für IPP RFC 8010/8011 auf Port 631) — **nicht** über globale Manifest-Flags — und **ausschließlich zu privaten Adressen** (RFC 1918: `10.0.0.0/8`, `172.16.0.0/12`, `192.168.0.0/16`, Link-Local `169.254.0.0/16` / `fe80::/10` sowie `.local`-mDNS-Namen). Öffentliche Adressen werden bei `ipp://` strikt abgelehnt; bei Nutzung erfolgt immer ein deutlicher Warnhinweis auf die unverschlüsselte Übertragung.

### 1.5 Benötigte Manifest-Berechtigungen & Intent-Filter
- Bereits vorhanden: `INTERNET`, `ACCESS_NETWORK_STATE` ([AndroidManifest.xml](file:///c:/Users/minec/IservSkin/app/src/main/AndroidManifest.xml#L4-L5)).
- Neu für Netzwerkdrucker-Erkennung (nur nach ausdrücklicher Nutzer-Zustimmung):
  - `ACCESS_WIFI_STATE` und `CHANGE_WIFI_MULTICAST_STATE` (für mDNS / `NsdManager` `_ipp._tcp` und `_ipps._tcp` im lokalen WLAN).
  - `NEARBY_WIFI_DEVICES` (`android:usesPermissionFlags="neverForLocation"` für API 33+), sofern die gewählte Discovery-API dies erfordert; bei reinem `NsdManager` + manueller Eingabe optional.
- Für Dokument-Empfang (Share-Ziel):
  - `<intent-filter>` für `android.intent.action.SEND` (MIME-Types `application/pdf`, `image/*`) auf `MainActivity` (`launchMode="singleTop"` + `onNewIntent`) oder einer separaten `PrintShareActivity`.

### 1.6 Einstiegspunkt in `MainScreen` und Dokumenten-Eingang
- **Einziger Einstiegspunkt im Bestand:** Im `"Mehr"`-Bottom-Sheet in [MainScreen.kt](file:///c:/Users/minec/IservSkin/app/src/main/java/com/monkee/iservplan/ui/screens/MainScreen.kt#L1294-L1327) als ein Eintrag `Drucken` (`Icons.Rounded.Print`).
  - *Begründung:* Die 3-Tab-Leiste (`Plan`, `IServ`, `Feed`) bleibt unverändert; alle Zusatzfunktionen (`Feed`, `Inventar`, `Sammlung`, `Rückblick`, `Einstellungen`) liegen bereits genau dort.
- **Dokumenten-Eingang:**
  1. Android Share-Sheet (`ACTION_SEND` für PDF und Bilder).
  2. In-App-Dateiauswahl (`ActivityResultContracts.OpenDocument` für `application/pdf` und `image/*`).
  - Eingehende `content://`-URIs werden nur für die Dauer des Auftrags in eine temporäre Datei im privaten Cache kopiert und direkt nach Abschluss/Abbruch gelöscht.

---

## 2. Vorgeschlagene Paketstruktur (`com.monkee.iservplan.printing`)

Passend zur bestehenden Struktur (`data/`, `alarm/`, `cases/`, `ui/`):

```text
app/src/main/java/com/monkee/iservplan/printing/
├── core/
│   ├── PrintModels.kt          # PrintDocument, PrintJob, PrinterTarget (IServ vs IPP), ThreeStateCapability
│   ├── PrintCostPolicy.kt      # Preis-/Guthaben-Darstellung ("Kosten nicht ermittelbar" bei Unklarheit)
│   └── TempDocumentStore.kt    # Temporäre Cache-Ablage + sicheres Löschen nach Auftrag/Abbruch
├── iserv/
│   ├── IservPrintSession.kt    # WebView/CookieManager-Anbindung ohne Passwortspeicherung
│   └── IservPrintParser.kt     # Auslesen von Druckern, Optionen, Guthaben/Kosten aus DOM-Fixtures
├── ipp/
│   ├── IppCodec.kt             # Minimaler RFC 8010/8011 Encoder/Decoder (Get-Printer-Attributes, Print-Job)
│   ├── IppClient.kt            # IPP/IPPS-Transport (nur an vom Nutzer gewählten Drucker)
│   └── IppCapabilityMapper.kt  # Mapping auf 3-Zustands-Fähigkeiten (gemeldet / freigegeben / nicht ermittelbar)
├── discovery/
│   └── LanPrinterDiscovery.kt  # Opt-in mDNS (NsdManager _ipps._tcp / _ipp._tcp) + manuelle Eingabe
├── security/
│   ├── TlsPinningManager.kt    # Scoped X509TrustManager mit TOFU SHA-256-Pinning für ipps://
│   └── PrintLogRedactor.kt     # Verhindert Logging von Cookies, Tokens, Dateinamen, Dokumentinhalten
└── ui/
    ├── PrintingScreen.kt       # Gemeinsame Oberfläche (Weg A IServ / Weg B IPP) + Schulregel-Hinweis
    └── PrintConfirmDialog.kt   # Pflicht-Bestätigung (Drucker, Seitenzahl, Optionen, Kosten)
```

---

## 3. Offene Fragen und Risiken

### Technische Risiken & offene Fragen
1. **IServ-Druck-Endpunkte variieren je nach Version/Schule:** Weg A ist zurückgestellt, bis reale HTML-Fixtures der Ziel-IServ-Instanz vorliegen (keine erfundenen Endpunkte).
2. **Berechtigungen für lokale Netzwerkzugriffe auf neueren Android-Versionen (belegt nach `developer.android.com`):**
   - **Android 13–15 (API 33–35):** Reguläre LAN-Socket-Verbindungen laufen weiterhin über `INTERNET` ohne zusätzliche LAN-Laufzeitberechtigung (`NEARBY_WIFI_DEVICES` mit `neverForLocation` ist nur für Wi-Fi-P2P/Aware/Local-Only-Hotspots nötig).
   - **Android 16:** Einführung von *Local Network Protections* als Opt-in-/Test-Feature (`RESTRICT_LOCAL_NETWORK`).
   - **Android 17+ (API 37+):** Für Apps mit `targetSdk >= 37` wird für LAN-Zugriffe die Laufzeitberechtigung `android.permission.ACCESS_LOCAL_NETWORK` (Gruppe *Nearby devices*) erforderlich. Bei aktuellem `targetSdk = 35` genügt `INTERNET`.
   - **Verbindliche Regel:** `targetSdk` darf **nicht** auf `37` angehoben werden, bevor `ACCESS_LOCAL_NETWORK` vollständig umgesetzt ist (Laufzeit-Berechtigungsabfrage, sauberer Umgang mit Ablehnung).
   - **Spätere Netzwerksuche:** Für spätere mDNS-Erkennung soll der System-Picker (`NsdManager` mit `FLAG_SHOW_PICKER`) geprüft werden.
3. **Ehrlichkeit der 3 Zustände:** Manche IPP-Drucker melden Fähigkeiten (z. B. `finishings-supported` für Heften/Lochen) nicht oder unvollständig. Die UI muss strikt zwischen *"Unterstützt"*, *"Nicht gemeldet"* und *"Nicht ermittelbar"* (sowie schulseitig *"Freigegeben"* / *"Unbekannt"* / *"Gesperrt"*) trennen, ohne *"Nicht gemeldet"* als *"nicht unterstützt"* darzustellen.
4. **Abgelaufene IServ-Sitzung bei Share-Intent:** Wenn der Nutzer ein PDF teilt, während die WebView-Session abgelaufen ist, muss zuerst der reguläre IServ-Login in der `WebView` durchlaufen werden, bevor ein IServ-Druckauftrag möglich ist.
5. **Bild-zu-PDF-Konvertierung:** Bei geteilten Bildern (`image/*`) muss geklärt werden, ob IServ/IPP diese direkt akzeptiert oder vorab lokal über `android.graphics.pdf.PdfDocument` in ein PDF gerendert werden.

### Rechtliche Hinweise (zur Klärung durch den Projektinhaber, nicht hier entschieden)
- **Schul-Nutzungsordnung:** Direkter IPP-Druck im Schul-WLAN sowie die Nutzung einer Dritt-App für IServ-Druck können durch die IT-Nutzungsordnung der Schule eingeschränkt oder untersagt sein (Hinweis in der UI erforderlich).
- **Datenschutz bei Minderjährigen:** Bei schulischen Nutzern unter 16 Jahren (DSGVO Art. 8) sollte geprüft werden, ob durch temporäre Dokumentverarbeitung oder IServ-WebView-Nutzung zusätzliche Informationspflichten oder Einwilligungen der Erziehungsberechtigten greifen.
- **Markenrecht:** Der bestehende Disclaimer (*„kein offizielles Produkt, nicht von der IServ GmbH unterstützt“*) bleibt unverändert sichtbar.

---

**Nächster Schritt:** Warte auf Freigabe dieses Plans, bevor Code unter `com.monkee.iservplan.printing` oder der Einstiegspunkt in `MainScreen` umgesetzt wird.
