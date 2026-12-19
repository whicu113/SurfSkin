# SurfSkin

Inoffizielle Android-App mit eigenem Design für Schulen, die IServ nutzen: persönlicher Stundenplan, Schulwecker, Pausen-Erinnerungen und ein optionaler Wikipedia-Feed.

> **Hobbyprojekt, kein offizielles Produkt.**
> SurfSkin ist ein unabhängiges Projekt einer Privatperson. Es steht in keiner Verbindung zur IServ GmbH und wird von ihr weder entwickelt, unterstützt, empfohlen noch gesponsert. „IServ“ ist eine Marke der IServ GmbH. Der Name wird hier nur genannt, um zu beschreiben, mit welcher Schulsoftware die App zusammenarbeitet. Alle weiteren Marken gehören ihren jeweiligen Inhabern.

*English summary: SurfSkin is an unofficial, independent hobby project. It is not affiliated with, endorsed by or sponsored by IServ GmbH. “IServ” is a trademark of IServ GmbH and is used only to describe compatibility. The app runs entirely on your device, has no server and no tracking, and is provided “as is” without warranty. Check whether your school allows its use.*

## Wichtige Hinweise vor der Nutzung

- **Schulregeln beachten:** Prüfe vor der Nutzung, ob die Nutzungsordnung deiner Schule die Verwendung von Zusatz-Apps für IServ erlaubt. Die Nutzung erfolgt auf eigene Verantwortung.
- **Keine Umgehung von Schutzmaßnahmen:** Die App meldet dich nur mit deinem eigenen Konto auf der normalen IServ-Webseite deiner Schule an und stellt Inhalte dar, die du dort ohnehin sehen darfst. Sie umgeht keine Anmeldung, keine Zugriffsbeschränkung und keine Abrechnung.
- **Keine Gewähr:** Die App wird „wie besehen“ bereitgestellt. Sie kann jederzeit nicht mehr funktionieren, zum Beispiel wenn IServ oder deine Schule etwas ändern. Angezeigte Stundenpläne können unvollständig oder veraltet sein. Maßgeblich sind immer die Angaben von IServ und deiner Schule.
- **Wecker und Erinnerungen:** Verlasse dich nicht allein auf den Schulwecker oder die Pausen-Erinnerungen. Energiesparfunktionen und Herstellereinstellungen deines Geräts können Alarme verzögern oder verhindern. Das Verhalten über Nacht ist noch nicht auf allen Geräten getestet.
- **Schulspezifisch:** Die App wurde für das Stundenplan-Layout einer einzelnen Schule entwickelt. An anderen Schulen ist sie nicht getestet und funktioniert möglicherweise nicht richtig.

## Funktionen

- **Mein Plan:** Native Material-3-Ansicht deines Stundenplans, gefiltert nach deinen Kursen (mit Unterscheidung von Leistungs- und Basisfach sowie Lehrkraft), mit Schulbeginn-Übersicht und Ausfall-Hinweisen.
- **IServ-WebView:** Die Stundenplan-Seite deiner Schule mit angepasstem Design. Die Anpassung nutzt `adoptedStyleSheets`, weil die Seite eine strenge Content-Security-Policy sendet.
- **Druckübersicht (Arbeitsstand auf `freebuff/next-task-for-github-repo`, noch nicht in `main`):** Zeigt die IServ-Druckprofile je Raum als kompakte Karten mit vorgeschlagenen Profilfamilien, Suche und Detailansicht. Bekannte Varianten aus dem Profilnamen (z. B. A3, doppelseitig) werden klar als Namenshinweis gekennzeichnet. Optional lässt sich pro Drucker manuell eine rein lesende IPP-Abfrage der technischen Fähigkeiten starten.
- **Schulwecker und Pausen-Erinnerungen:** Wecker auf Basis deiner ersten tatsächlich stattfindenden Stunde, Abend-Bestätigung und optionale Pausen-Benachrichtigungen.
- **Feed:** Endlose Wikipedia-Zusammenfassungen. Optional (standardmäßig aus) können in den Entwickleroptionen Bilder aus Reddit-Communities eingeblendet werden.
- **Case Opening, Sammlung & QR-Tausch (lokal):** Rein lokales Sammel- und Tauschsystem (Inventar, Sammlung, lokales JSON-Backup und Offline-Tausch per QR-Code; siehe [docs/CASE_SYSTEM.md](docs/CASE_SYSTEM.md)).

## Datenschutz

SurfSkin hat keinen eigenen Server, kein Tracking, keine Analyse-Dienste und keine Werbung. Der Entwickler erhält keine Daten von dir.

**Anmeldung:** Du meldest dich in der IServ-Webseite deiner Schule an. Die App speichert dein Passwort nicht. Die Sitzung wird über die normalen WebView-Cookies auf deinem Gerät gehalten.

**Lokal auf dem Gerät gespeichert:** ausgewählte Kurse/Profile, zwischengespeicherter Stundenplan, App-Einstellungen sowie lokale Inventar-/Sammlungsdaten. Du löschst alles über „App-Daten löschen“ in den Android-Einstellungen oder durch Deinstallieren.

**Netzwerkverbindungen:**

| Ziel | Wann | Zweck |
| --- | --- | --- |
| IServ-Server deiner Schule | bei Nutzung der App und beim Hintergrund-Abgleich | Stundenplan abrufen |
| IPP-/IPPS-Drucker im lokalen Netzwerk (nur private Adressen) | nur wenn du in der Druckansicht eine Adresse eingibst und „IPP-Fähigkeiten abfragen“ tippst | rein lesende Abfrage (`Get-Printer-Attributes`), kein Druckauftrag |
| `de.wikipedia.org` (inkl. `upload.wikimedia.org` für Vorschaubilder) | wenn du den Feed nutzt | Zusammenfassungen und Bilder laden |
| `old.reddit.com`, `meme-api.com` (sowie verlinkte Bild-Hosts wie `i.redd.it`) | nur wenn du es in den Entwickleroptionen einschaltest | Bilder für den Feed laden |

Bei diesen Anbietern können technische Daten wie deine IP-Adresse anfallen. Es gelten deren Datenschutzbestimmungen. Inhalte aus Drittquellen werden nur grob gefiltert und stehen nicht unter meiner Kontrolle.

## Berechtigungen

| Berechtigung | Wofür |
| --- | --- |
| Exakte Alarme | Schulwecker zur berechneten Zeit |
| Benachrichtigungen | Wecker-, Abend- und Pausen-Benachrichtigungen |
| Vollbild-Benachrichtigung | Weckanzeige auf dem Sperrbildschirm |
| Akku-Optimierung ignorieren (optional) | zuverlässigere Alarme und Hintergrund-Abgleich |
| Kamera (optional) | QR-Codes für den lokalen Item-Tausch scannen |
| Internet & Netzwerkstatus | Abruf von IServ und Feed |

## Druckfunktion (Arbeitsstand auf `freebuff/next-task-for-github-repo`, noch nicht in `main`)

Die Druckübersicht verbessert die Auswahl auf der bestehenden IServ-Druckseite:

- Sie nutzt ausschließlich die vorhandene angemeldete IServ-WebView. Login, Berechtigungen, Guthaben, Kosten, Kontingente und der eigentliche Druckauftrag bleiben vollständig bei IServ.
- Kein Druckauftrag ohne ausdrückliche Bestätigung im Bestätigungsdialog. Doppeltipps, abgebrochene Dialoge, deaktivierte Profile, veraltete Bestätigungen und die Demo-Vorschau sind gesperrt.
- Die IPP-Abfrage ist ausschließlich lesend (`Get-Printer-Attributes`), manuell ausgelöst und nur für private/link-lokale Adressen erlaubt. Es gibt keine IPP-Druckaufträge und keine automatische Druckererkennung.
- Zertifikats-Fingerabdrücke selbstsignierter Drucker (TOFU) werden lokal auf dem Gerät gespeichert (`surfskin_printing_tofu_pins`) und vor der Bestätigung angezeigt.
- Es wurden keine echten Druckaufträge getestet. Die Live-Prüfung gegen eine echte `/iserv/job/...`-Druckseite steht noch aus.
- Keine Speicherung von Passwörtern, Dokumenten oder Druckaufträgen durch das Druckmodul.

## Build und Test (Windows PowerShell)

Öffne das Projekt in Android Studio oder baue und teste über die Kommandozeile:

```powershell
# JVM-Unit-Tests ausführen und Debug-APK auf ein per ADB verbundenes Gerät installieren
.\gradlew.bat testDebugUnitTest installDebug --console=plain
```

## Für Entwickler und KI-Agenten

Lies vor Änderungen am Code die Datei [AGENTS.md](AGENTS.md). Sie beschreibt Architektur, CSP- und DOM-Einschränkungen, Alarm-Berechnung, Feed-Aufbau und den Teststand.

## Lizenz

Veröffentlicht unter der MIT-Lizenz, siehe [LICENSE](LICENSE). Die Software wird ohne jede Gewährleistung bereitgestellt. Die Haftung der Autoren ist im Rahmen der Lizenz ausgeschlossen.

## Bedenken melden

Wenn du Rechteinhaber, Vertreter einer Schule oder der IServ GmbH bist oder sonst Bedenken zu diesem Projekt hast, öffne bitte ein Issue in diesem Repository. Berechtigte Anliegen werden zeitnah geprüft.
