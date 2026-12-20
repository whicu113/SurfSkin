# Fixture-Index: IServ-Druckseite (`app/src/test/resources/iserv_print/`)

## Übersicht der Dateien

| Datei | Beschreibung |
|---|---|
| `print_page_initial.html` | Anonymisierter HTML-Snapshot im initialen Zustand (`.other-room` per CSS ausgeblendet, Button `Alle Drucker anzeigen` sichtbar, ohne SurfSkin-Injektionen). |
| `print_page_all_visible.html` | Anonymisierter HTML-Snapshot nach `o()` (alle 8 Raumzeilen und 24 Druckerzeilen mit `style="display: table-row;"`, Button ausgeblendet). |
| `profiles.json` | Strukturierte Übersicht aller 24 Profile (`PROFILE_01` bis `PROFILE_24`) mit Raum, Label, Status, Reihenfolge, Radio-Attributen, aus dem Namen abgeleiteten Optionen und Gruppierungshinweisen. |
| `network_and_dynamic_notes.md` | Nachweis der `.isp-hide`-CSS-Ursache, Analyse von `o()`, Event-Handlern, vorhandenen/fehlenden Druckoptionen sowie Kosten-/Guthabenstatus. |
| `fixture_index.md` | Diese Index- und Zuordnungsübersicht. |
| `screenshot_initial.png` | Anonymisierter Screenshot des initialen Zustands. |
| `screenshot_all_printers.png` | Anonymisierter Screenshot mit allen 24 sichtbaren Druckerprofilen. |
| `screenshot_profile_selected.png` | Anonymisierter Screenshot mit ausgewähltem Beispielprofil (`PROFILE_06`). |

*(Es wurde keine zweite Session untersucht; daher wurde gemäß Vorgabe keine zweite Session-HTML-Datei erstellt. Da alle 24 Profile dieselbe Formularstruktur teilen, wurden keine 24 redundanten HTML-Seiten erzeugt.)*

---

## Die 24 Profile (`PROFILE_01` bis `PROFILE_24`)

> Hinweis: `PROFILE_01` bis `PROFILE_24` sind rein sequentielle Anonymisierungs-Platzhalter in DOM-Reihenfolge und kein Nachweis stabiler IServ-IDs.

| Platzhalter | Pos. | Raum | Label | Status | Kodierte Optionen im Label |
|---|---|---|---|---|---|
| `PROFILE_01` | 1 | `Kueche-U02` | `BR-2150-7B` | verfügbar | — |
| `PROFILE_02` | 2 | `Klasse7c` | `BR_2150_7C` | verfügbar | — |
| `PROFILE_03` | 3 | `Informatikraum` | `BR_2150_INF` | verfügbar | — |
| `PROFILE_04` | 4 | `Lehrerzimmer` | `BR_2150_LZ` | verfügbar | — |
| `PROFILE_05` | 5 | `Lehrerzimmer` | `BR_2150_R203` | verfügbar | — |
| `PROFILE_06` | 6 | `Lehrerzimmer` | `Canon-LZ-links-A3` | verfügbar | `A3` |
| `PROFILE_07` | 7 | `Lehrerzimmer` | `Canon-LZ-links-A3-doppelseitig` | verfügbar | `A3`, `doppelseitig` |
| `PROFILE_08` | 8 | `Lehrerzimmer` | `Canon-LZ-rechts-A3` | verfügbar | `A3` |
| `PROFILE_09` | 9 | `Lehrerzimmer` | `Canon-LZ-rechts-A3-doppelseitig` | verfügbar | `A3`, `doppelseitig` |
| `PROFILE_10` | 10 | `Lehrerzimmer` | `Canon-LZ-rechts-MP-Fach` | verfügbar | `MP-Fach` |
| `PROFILE_11` | 11 | `Lehrerzimmer` | `HP-LJPro400-LZ-doppelseitig` | verfügbar | `doppelseitig` |
| `PROFILE_12` | 12 | `Lehrerzimmer` | `HP-LJPro400-LZ-einseitig` | verfügbar | `einseitig` |
| `PROFILE_13` | 13 | `Lehrerzimmer` | `HP_P2055dn-LZ` | verfügbar | — |
| `PROFILE_14` | 14 | `Lehrerzimmer` | `HP_P2055dn-LZ-doppelseitig` | verfügbar | `doppelseitig` |
| `PROFILE_15` | 15 | `Lehrerzimmer` | `Oki650_LZ_doppelseitig` | verfügbar | `doppelseitig` |
| `PROFILE_16` | 16 | `Lehrerzimmer` | `Oki650_LZ_EinzugVorne` | verfügbar | `EinzugVorne` |
| `PROFILE_17` | 17 | `Lehrerzimmer` | `Test` | verfügbar | — |
| `PROFILE_18` | 18 | `VUN` | `BR_2150_VUN` | verfügbar | — |
| `PROFILE_19` | 19 | `Naturwissenschaften` | `Hp-P2055dn-Ch` | verfügbar | — |
| `PROFILE_20` | 20 | `Naturwissenschaften` | `Hp-P2055dn-Ch-doppelseitig` | verfügbar | `doppelseitig` |
| `PROFILE_21` | 21 | `IPADS-Lehrer` | `Oki AirPrint` | verfügbar | — |
| `PROFILE_22` | 22 | `IPADS-Lehrer` | `Oki AirPrint` | verfügbar | — |
| `PROFILE_23` | 23 | `IPADS-Lehrer` | `Oki AirPrint` | verfügbar | — |
| `PROFILE_24` | 24 | `Weitere` | `OKI DATA CORP C650` | verfügbar | — |

---

## Gruppierungsanalyse (ohne Vorwegnahme)

- **Nachgewiesene Gemeinsamkeit:** **Keine.** Im DOM existiert bei keinem der 24 Profile eine separate Geräte-ID, MAC-Adresse, IP oder Seriennummer.
- **Plausible Vermutung (auf Basis von Raum- und Namensähnlichkeit):**
  - `PROFILE_06` & `PROFILE_07` (`Canon-LZ-links-A3` / `-doppelseitig`)
  - `PROFILE_08`, `PROFILE_09` & `PROFILE_10` (`Canon-LZ-rechts-A3` / `-doppelseitig` / `-MP-Fach`)
  - `PROFILE_11` & `PROFILE_12` (`HP-LJPro400-LZ-doppelseitig` / `-einseitig`)
  - `PROFILE_13` & `PROFILE_14` (`HP_P2055dn-LZ` / `-doppelseitig`)
  - `PROFILE_15` & `PROFILE_16` (`Oki650_LZ_doppelseitig` / `_EinzugVorne`)
  - `PROFILE_19` & `PROFILE_20` (`Hp-P2055dn-Ch` / `-doppelseitig`)
- **Unbekannte physische Identität:**
  - Insbesondere `PROFILE_21`, `PROFILE_22` und `PROFILE_23` (`Oki AirPrint` im Raum `IPADS-Lehrer`) bleiben drei getrennte Profile, da keine gemeinsame physische Geräteidentität nachgewiesen ist.
  - Ebenso `PROFILE_01`–`PROFILE_05`, `PROFILE_17`, `PROFILE_18` und `PROFILE_24`.

---

## Anonymisierungsbestätigung

Alle Dateien in `app/src/test/resources/iserv_print/` wurden auf Hostnamen, Benutzernamen, UUIDs, CSRF-/Session-Tokens, Dateinamen und Original-Profil-IDs geprüft und vollständig anonymisiert.
