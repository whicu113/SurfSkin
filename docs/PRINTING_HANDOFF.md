# Übergabedokumentation: SurfSkin Druckmodul (`feat/printing`)

Stand: **18.12.2026**  
Branch: `feat/printing` (`main` unverändert bei `bca8721`)  
Letzter Code-Commit: `a8a1074` (`Printing: Live IServ WebView Integration`)

---

## A. Projektziel

SurfSkin verbessert die bestehende IServ-Druckfunktion, ohne ein eigenes Drucksystem zu bauen:

- **Übersichtliche Gruppierung:** Zusammengehörige IServ-Druckprofile werden sinnvoll als vorschlagsweise Profilfamilien unter einer kompakten Karte dargestellt.
- **Vollständige Fähigkeitsanzeige:** Zusätzliche technische Druckerfähigkeiten (Papierformate, Papierarten, Fächer/Einzug, Farbe, Duplex, Ausrichtung, Qualität, Auflösung, Finishings, Ausgabefächer) können mit eindeutiger Herkunftskennzeichnung angezeigt werden.
- **Bestehende IServ-Sitzung:** Verwendet ausschließlich die vorhandene angemeldete `WebView` in `MainScreen.kt` (keine zweite `WebView`, kein Auslesen von `CookieManager`, keine Passwortspeicherung).
- **Verantwortlichkeit bei IServ:** IServ bleibt allein verantwortlich für Login, Berechtigungen, Guthaben, Kosten, Kontingente und den eigentlichen Druckauftrag (`#print_actions_print`).
- **IPP ausschließlich lesend:** `Get-Printer-Attributes` dient nur zur optionalen Ermittlung zusätzlicher technischer Informationen bei ausdrücklicher manueller Zuordnung. Keine IPP-Druckjobs, keine Discovery.

---

## B. Aktueller Entwicklungsstand (Commit-Verlauf)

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

---

## C. Aktuelle Architektur (`app/src/main/java/com/monkee/iservplan/printing/`)

- **`iserv/IservPrintExtractor.kt`:** Erzeugt eng begrenzte JS-Snippets für die bestehende `/iserv/job/...`-Seite. Alle mutierenden Skripte prüfen verbindlich `window.top === window.self`, URL-Pfad `/iserv/job/`, `table.printerchoice` und `form[name="print"], .print-job form`. Liest weder `document.cookie`, noch `#print__token`, noch `#jobname`.
- **`iserv/IservPrintParser.kt`:** Parst sowohl Live-JSON aus `WebView.evaluateJavascript` als auch anonymisierte Fixtures (`profiles.json`, `print_page_initial.html`, `print_page_all_visible.html`). Setzt `costText` ohne belegte Kostenangabe strikt auf `"Kosten nicht ermittelbar"`.
- **`iserv/IservPrintSession.kt`:** Dünne Brücke (`IservPrintWebBridge`) zur bestehenden `WebView` ohne zweite `WebView` und ohne HTTP-POSTs. Enthält `PrintSubmitGate` und `SubmitConfirmationToken(runtimeValue, copies, contextEpoch)` (einmalige, kontextgebundene Bestätigung, blockiert Doppelklicks, Abbruch, Fixture-Modus, deaktivierte Profile und veraltete Bestätigungen).
- **`core/ProfileLabelHints.kt` & `core/PrinterProfileFamilyGrouper.kt`:** Deterministische Extraktion bekannter Varianten-Suffixe (`A3`, `A4`, `doppelseitig`, `einseitig`, `MP-Fach`, `EinzugVorne`) und verlustfreie Gruppierung ausschließlich innerhalb desselben Raums. Identische mehrdeutige Einträge (z. B. 3× `Oki AirPrint`) bleiben strikt getrennt.
- **`core/CapabilitiesEngine.kt`:** Mappt gelesene IPP-Attribute inkl. `media-type-supported`, `media-source-supported`, `print-quality-supported` und `printer-resolution-supported` auf die getrennten Status `SUPPORTED`, `NOT_REPORTED` und `UNKNOWN` (`SchoolApprovalState.UNKNOWN`).
- **`core/PrinterCapabilityDisplayPolicy.kt`:** Erstellt Fähigkeitszeilen mit expliziter Herkunft (*Vom Drucker gemeldet*, *Im IServ-Profilnamen angegeben*, *Nicht gemeldet*, *Nicht ermittelbar*, *IPP-Ziel nicht zugeordnet*).
- **`ipp/IppClient.kt`:** Ausschließlich lesender IPP-/IPPS-Client (`Get-Printer-Attributes`) mit `IppAddressPolicy` und `TofuPinning`.
- **`ui/IservPrintScreen.kt` & zugehörige UI-Dateien:** Compose-Oberfläche unter **Mehr → Drucken** in `MainScreen.kt` (`VIEW_MODE_PRINT`) mit Raumstruktur, Suchfeld, Profilfamilien-Karten (`IservPrinterCards.kt`), Detailansicht (`PrinterProfileDetailScreen.kt`), verbindlichem Bestätigungsdialog (`PrintConfirmDialog.kt`) und Debug-Panel (`IservPrintDebugPanel.kt`, nur `FLAG_DEBUGGABLE`).

---

## D. Bekannte Einschränkungen

1. In den anonymisierten IServ-Fixtures wurden **24 Profile** in **8 Räumen** gefunden.
2. Der Gruppierungsalgorithmus bildet **6 vorgeschlagene Profilfamilien** (`Canon LZ Links`: 2, `Canon LZ Rechts`: 3, `HP LJPro400 LZ`: 2, `HP P2055dn LZ`: 2, `OKI 650 LZ`: 2, `HP P2055dn Ch`: 2).
3. Die übrigen **11 Profile** bleiben eigenständig (`UNRESOLVED`).
4. Es existieren **keine** im IServ-DOM nachgewiesenen physischen Geräteidentitäten (`printer-uuid`, MAC, IP, Seriennummer).
5. Die **drei `Oki AirPrint`-Profile** in `IPADS-Lehrer` bleiben strikt getrennt.
6. **IPP-Ziele sind nicht automatisch zugeordnet**; ohne manuelle Zuordnung wird `IPP-Ziel nicht zugeordnet` angezeigt.
7. Es wurden **keine realen Druckaufträge** oder Formularübermittlungen getestet.
8. Die Live-Integration konnte in Phase 3 noch **nicht** gegen eine aktuell offene `/iserv/job/...`-Seite überprüft werden (die WebView stand auf `/iserv/timetable`).
9. IServ-Sichtbarkeit sowie Netzwerk-/Raumbeschränkungen (z. B. Externe-IP-Warnung) müssen vollständig respektiert werden.
10. Kosmetischer Hinweis: Die obere Tab-Leiste von `MainScreen` (`Plan / IServ / Feed / Inventar / Sammlung`) bleibt im `VIEW_MODE_PRINT` noch sichtbar.

---

## E. Nächster konkreter Arbeitsschritt

**`Phase 3b – Live-Verifikation und Prüfung der IServ-Druckerfreigaben`**

1. Der Nutzer öffnet ein Dokument über den regulären IServ-Druckweg manuell in der bestehenden `WebView` (`/iserv/job/...`).
2. Live-DOM ausschließlich lesend untersuchen.
3. Tatsächliche Profile, Raumzuordnungen sowie sichtbare/versteckte Profile erfassen.
4. Live-Daten mit den anonymisierten Fixtures unter `app/src/test/resources/iserv_print/` vergleichen.
5. Profilzuordnung, veraltete Bestätigungen und `PrintSubmitGate` gegen den Live-Kontext prüfen (weiterhin **keine** Formularübermittlung und **keine** echten Druckaufträge).

---

## F. Zuletzt berichtete Testergebnisse (nicht erneut ausgeführt)

- **JVM-Unit-Tests:** `166/166` bestanden (`0` Fehler, `0` übersprungen).
- **Geräte-Build:** Debug-APK auf `A142` installiert.
- **Letzter Code-Commit:** `a8a1074` auf `feat/printing`.
- **Branch `main`:** unverändert (`bca8721`).
- **Fixtures & QA-Screenshots:** versioniert unter `app/src/test/resources/iserv_print/`, `app/src/debug/assets/iserv_print/` und `docs/printing_qa/`.
