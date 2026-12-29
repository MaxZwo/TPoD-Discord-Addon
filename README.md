# TPoD-Discord-Addon

[Absprachen und Updateablauf für neue Chats und Entwickler](AGENTS.md)

Discord-Anbindung für den Hauptserver und den SMP-Server von TPoD. Das Addon benötigt DiscordSRV. Es erkennt den Servermodus anhand des geladenen Core-Plugins.

[Releases](https://github.com/MaxZwo/TPoD-Discord-Addon/releases) · [GitHub Actions](https://github.com/MaxZwo/TPoD-Discord-Addon/actions) · [Änderungen](CHANGELOG.md)

## Betrieb

Die JAR gehört in den plugins-Ordner des jeweiligen Paper-Servers. Bot-Token und produktive Konfigurationen bleiben auf dem Server. Das Addon enthält projektspezifische Discord-IDs und den im Spiel angezeigten SMP-Einladungslink. Der Konsolenbefehl `tpoddiscord status` zeigt den Status an.

## Veröffentlichung

GitHub Actions kompiliert die Java-Quellen mit JDK 26 für Paper 26.3. DiscordSRV wird nur zum Kompilieren eingebunden. Für neue Releases die Version in `src/main/resources/plugin.yml` erhöhen und die Änderungen in `CHANGELOG.md` unter einer passenden Versionsüberschrift dokumentieren. Nach erfolgreichem Build auf main veröffentlicht der Workflow die JAR. Bereits veröffentlichte Versionen bleiben unverändert.

Für 1.0.18 enthält das Release die ursprüngliche JAR aus `dist/`. Der separate Neubau ist als Actions-Artefakt verfügbar.
