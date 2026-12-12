# SurfSkin Truhen-, Inventar-, Sammlungs- & QR-Trading-System

## 1. Überblick
SurfSkin erweitert `IServPlan` (`com.monkee.iservplan`) um ein vollständig lokales Truhen-, Inventar-, Sammlungs-, QR-Trading- und Backup-System ohne Server, ohne Backend und ohne laufende Kosten. Die gesamte Geschäftslogik liegt als reines Kotlin ohne `android.*`-Abhängigkeiten im Package `com.monkee.iservplan.cases` und wird über injizierte Zeitstempel (`nowEpochMs`) deterministisch per JVM-Unit-Tests geprüft.

## 2. Speicherorte & Datenstruktur (Schema 1 bis 4)
- **Hauptspeicher:** `filesDir/surfskin_case_v1.json` (Single-Writer via `AtomicFile` + automatische `.bak`-Kopie in `CaseRepository`).
- **Automatische Sicherheitskopien vor Restore:** `filesDir/locker_backups/pre_restore_<timestamp>.json` (maximal die letzten 2 Kopien).
- **Einstellungen & Erinnerungen:** `PrefsManager` (`iservplan_prefs`), u. a. `caseSoundEnabled`, `caseSoundVolume`, `caseReducedMotion`, `lastLockerBackupEpochMs`, `backupReminderDismissedUntilMs`. Locker-Backups enthalten **niemals** `iservplan_prefs`, IServ-Kurse oder Zugangsdaten.

### Schema-Historie (`PlayerDataSerializer`)
- **Schema 1:** Basis-Locker mit `playerId`, `lastDailyClaimEpochMs`, `pendingReveal`, `instances` (`ItemInstance`) und `openingHistory` (`OpeningRecord`).
- **Schema 2:** Ergänzt `ItemInstance.reservedByTradeId`, `openTrades`, `processedTradeIds` (auf 500 Einträge begrenzt) und `tradeHistory` für den 4-Scan-Tausch (`SECURE`).
- **Schema 3:** Ergänzt `OpenTrade.lastOutgoingPayload` und `TradeHistoryRecord.receiptPayload`, damit ausgehende QR-Codes und Quittungen nach App-Neustart erneut angezeigt werden können.
- **Schema 4:** Ergänzt `TradeMode` (`SECURE` / `QUICK`) und `TradeWant(itemId, quantity)` auf `openTrades` und `tradeHistory` für den 2-Scan-Schnelltausch.

## 3. Erweiterung von Katalog, Drop-Chancen & Sounds
- **Neue Waffen, Skins, Messer, Handschuhe oder Sticker:** In `ItemCatalog.kt` (`ITEMS` und ggf. `COLLECTIONS`) neue `ItemDef`-Einträge mit eindeutiger `id` ergänzen.
- **Drop-Wahrscheinlichkeiten anpassen:** In `DropTable.kt` (`DEFAULT_WEIGHTS`) die Gewichte je `Rarity` anpassen (die Summen und Prozentwerte werden automatisch normiert).
- **Sounds neu erzeugen:** Das Skript `tools/sounds/generate_sounds.py` synthetisiert alle 12 `.wav`-Dateien unter `app/src/main/res/raw/` lokal ohne externe Audio-Quellen (siehe `docs/LICENSES.md`).

## 4. QR-Trading (`TradeProtocol` & `TradeEngine`)
Kompaktes `v=1`-Wire-Format: `Base64url( Deflate(JSON) || SHA-256(deflated)[0..7] )`, max. 5 Items pro Seite, Standard-Ablaufzeit 15 Minuten (`prevHash`-Verkettung, Replay-Schutz über `processedTradeIds`). Alternative ohne Kamera über `ShareHelper` (Share Sheet, SAF-Datei, Zwischenablage).
- **Modus `SECURE` (4 Scans):** `OFFER` (A) → `COUNTER` (B) → `ACCEPT` (A) → `RECEIPT` (B wendet bei Schritt 4 sofort an, A nach Quittungs-Scan bei Schritt 5).
- **Modus `QUICK` (Schnelltausch, 2 Scans):** `OFFER` mit `wants` (A) → B prüft, liefert älteste unreservierte Nicht-Debug-Instanzen, wendet sofort an und zeigt `RECEIPT` → A prüft `prevHash` sowie exakte `wants`-Erfüllung und schließt ab.

## 5. Lokales Backup & Wiederherstellen (`LockerBackup` & `BackupOverlay`)
- **Sichern:** Exportiert nur Locker-Daten (`surfskin_backup_YYYY-MM-DD.json`) über SAF `CreateDocument` oder Share Sheet.
- **Wiederherstellen:** Validiert Größe, Schema 1–4, doppelte Instanz-IDs und zeigt vorab eine Vorschau. Vor dem Überschreiben wird eine Sicherheitskopie in `filesDir/locker_backups/` angelegt. Offene Trades und Sperren werden verworfen, `processedTradeIds` vereinigt, und beim Daily-Claim-Zeitpunkt gewinnt der **spätere** Wert.

## 6. Bekannte Einschränkungen (ehrlich)
- **Lokale Zeit & Daten:** Der 24h-Daily-Lock und das lokale Inventar können durch Verstellen der Geräteuhr oder Bearbeiten lokaler App-Daten manipuliert werden.
- **Nicht-atomares Trading & Fälschungssicherheit:** Ohne zentralen Server gibt es keinen atomaren Tausch. Im Modus `QUICK` tauscht B sofort beim ersten Scan und A erst nach dem Scan der Quittung; scannt A die Quittung nie, besitzt B die Items von A und A erhält seine Items nach Ablauf wieder frei (Duplikat). Auch die 8-Byte-SHA-256-Prüfsumme erkennt nur Übertragungsfehler, beweist aber keinen echten Besitz.
- **Backup-Replay:** Alte Backups können eingespielt werden, um Items nach einem Tausch lokal wiederherzustellen; ohne Server lässt sich das nicht verhindern.
- **Grafik & Assets:** Es gibt keinen 3D-Betrachter (nur 2D-Karten mit Compose-gezeichneten Silhouetten). Es wurden keine RETROFLESHED-Assets importiert, da deren Lizenzdatei nicht geprüft wurde.
- **Audio & QR-Praxis:** Alle Soundeffekte sind synthetisiert (`tools/sounds/generate_sounds.py`). Das Scannen sehr dichter QR-Codes wurde bisher nur mit wenigen Geräten getestet; bei Bedarf steht die Datei-/Text-Alternative bereit.
