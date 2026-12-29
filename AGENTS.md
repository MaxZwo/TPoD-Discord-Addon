# TPoD-Discord-Addon – Absprachen und Updateablauf

## Auftrag und Zuständigkeit

Für ein Update genügen der Pluginname und die gewünschte Änderung. Diese Datei gilt für das gesamte Repository. Ein aktueller ausdrücklicher Auftrag hat Vorrang. Alte Chatverläufe, erneute JAR-Uploads oder ein lokaler Build sind für normale Updates nicht nötig.

- [TPoD-Core](https://github.com/MaxZwo/TPoD-Core) betreut den Hauptserver einschließlich der dort integrierten Funktionen.
- [TPoD-SMP-Core](https://github.com/MaxZwo/TPoD-SMP-Core) betreut den separaten SMP-Server mit Bauwelt, PvP und Infuse-Anbindung.
- [TPoD-Discord-Addon](https://github.com/MaxZwo/TPoD-Discord-Addon) betreut die gemeinsame Discord-Anbindung über DiscordSRV.

Nur das beauftragte Projekt ändern. Ein anderes Plugin als optische Vorlage zu nennen, gibt keinen Auftrag für Änderungen dort. Bei Überschneidungen zuerst die zuständige Implementierung ermitteln. Bei einer reinen Frage nur antworten. Nur nachfragen, wenn eine wesentliche Entscheidung offen bleibt.

## Ablauf bei Updates

1. Direkt auf GitHub den aktuellen `main`-Commit lesen. Diese Anleitung, [plugin.yml](src/main/resources/plugin.yml), [Änderungen](CHANGELOG.md), [Build](build.gradle.kts) und [Release-Workflow](.github/workflows/release.yml) für die Aufgabe heranziehen. Den tatsächlichen Stand aus den Dateien bestimmen. Historische Versionsnummern und Beispiele sind keine Vorgabe für den nächsten Build.
2. Credits sparen. Nur betroffene Stellen lesen, ändern und gezielt prüfen. Keine Vollreviews, zusätzlichen Tests, Nebenänderungen, Umformatierungen oder ungefragten Abhängigkeitsupdates. Bestehende Funktionen, Daten, Rechte, Konfigurationen und Menügestaltung außerhalb des Auftrags erhalten. Bei widersprüchlichen Wünschen gilt die letzte Klarstellung. Beispiele und Screenshots für Farben, Leerzeichen, Lore und Slots genau beachten.
3. Änderungen und Dokumentation über GitHub pflegen. Ausschließlich GitHub Actions kompiliert mit JDK 26, Java-Ziel 25 und Paper 26.3. Kein Build in ChatGPT oder auf einem lokalen Rechner. Keine Zugangsdaten, Bot-Tokens, privaten Chatverläufe, produktiven Konfigurationen oder Spielerdaten veröffentlichen.
4. Bei einem regulären Plugin-Update die nächste freie fortlaufende Patchversion verwenden, sofern keine Version vorgegeben ist. In `src/main/resources/plugin.yml` eintragen und in `CHANGELOG.md` ganz oben unter der exakt passenden Überschrift wie `## 1.0.123` kurze deutsche Stichpunkte ergänzen. Neue dauerhafte Absprachen hier nachführen. Reine Dokumentationsänderungen ohne Versionssprung, Build oder Release einchecken.
5. Zusammengehörige Änderungen gemeinsam auf `main` übernehmen. Fremde Änderungen bewahren und bei zwischenzeitlichen Commits den Stand neu lesen. Keine veröffentlichten Tags oder Releases ersetzen. Der Workflow erstellt nach erfolgreichem Build das öffentliche stabile Latest-Release mit Tag `v<Version>`, Titel `<Pluginname> v<Version>` und echter `<Pluginname>-<Version>.jar` als Asset. Keine Dateinamenzusätze, kein Prerelease.
6. Den GitHub-Lauf bis zum Ergebnis verfolgen. Bei Fehlern den betroffenen Schritt prüfen und innerhalb des Auftrags korrigieren. Build, Veröffentlichung und Ingame-Test getrennt beurteilen. Nur bestätigte Ergebnisse melden. Bei fehlendem Zugriff den konkreten Blocker nennen.
7. Kurz auf Deutsch antworten, wenig Zwischenmeldungen. Version, Änderungen, Release-Link und direkten JAR-Download angeben. Nötige Installationsschritte oder Einschränkungen nennen. Den Ingame-Test übernimmt der Betreiber.

## Was zusätzlich gesichert werden muss

GitHub hält den eingecheckten Projektstand und die Releases fest. Live-Daten, private Servereinstellungen, externe Dienste und nur im Chat besprochene Entwürfe sind dadurch nicht automatisch gesichert. Vor Datenmigrationen den Sicherungsbedarf benennen. Keine Welten, Konten oder produktiven Daten ungefragt zurücksetzen.

## Discord-Anbindung

- Quellen unter `src/main/java/de/maxzwo/tpoddiscord/` und Standardressourcen unter `src/main/resources/` pflegen. Eine JAR für Hauptserver und SMP. Den Modus anhand des geladenen Core-Plugins erkennen. Die integrierten Discord-Funktionen des Hauptservers bei der Zuständigkeit berücksichtigen.
- DiscordSRV muss auf dem Server installiert sein. Der Workflow bezieht die Abhängigkeit zum Kompilieren. Die Version 1.0.18 verwendete einmalig das Original aus `dist/`. Neue Versionen aus dem Quellcode veröffentlichen. Kein eigenes Minecraft-Ressourcenpaket erforderlich.
- `tpoddiscord status` ist ein Konsolenbefehl. Setup, Aktivierung und Änderungen am laufenden Discord-Server sind eigenständige Aufträge. Vorhandene Kanal- und Rollen-IDs, Berechtigungen, Einladung und Bot-Avatar nur gezielt ändern. Bot-Token und produktive Konfiguration verbleiben auf dem Server.

## Vereinbarte Abläufe auf Discord

Diese Vorgaben beschreiben das gewünschte Verhalten. Bei Änderungen prüfen, welcher Teil im Addon, im Core, in DiscordSRV oder direkt auf Discord eingerichtet ist. Eine Vorgabe ist kein Auftrag, beim nächsten Update fehlende Funktionen nachzurüsten.

- Verifizierung mit fünfstelligem Code, Rolle „Verifiziert“ und Rücknahme der Verknüpfung. Unverifizierte Nutzer sehen nur den Verifizierungsbereich. Den Zugriff des Inhabers erhalten.
- Tickets mit mindestens 50 Zeichen, grünem „Beanspruchen“ und sichtbarem Bearbeitungsstatus. Angeforderten Voice-Chat unter dem Ticket mit passenden Zugriffsrechten anlegen und die Anforderung im Ticket melden. Schließgrund mit Standard „Anliegen geklärt“, Löschung nach 24 Stunden ohne zusätzliches Archiv.
- Voice-Support und Teambesprechungen getrennt lassen. Besprechungen ab Supporter. Voicezeiten mit offenem oder geschlossenem Schloss kennzeichnen. Online-Anzeigen für SMP, PvP und Citybuild im Minutentakt aktualisieren.
- Feedback und Item-Ideen als normale Textkanäle ohne Formular. Medien unter Off-Topic, Teamchat über Voice-Support und Laberecken unten. Keine unerwünschten Systemnachrichten oder doppelte Chat-Ausgaben. Bestehende Giveaway-Bedienung über `/giveaway` berücksichtigen.
