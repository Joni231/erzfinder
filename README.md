# Erzfinder (Seed) 1.1.0

Fabric-Mod für **Minecraft 1.21.11, 26.1, 26.2 und 26.3 (Java Edition)**.

Berechnet aus dem Welt-Seed, wo Erze generiert wurden, zeigt die nächsten an und prüft, ob sie noch da sind.

## ⬇️ Download

Wähle deine Minecraft-Version:

| Minecraft | Download |
|---|---|
| **26.3** | [Version 1.1.0 für 26.3](https://github.com/Joni231/erzfinder/releases/tag/v1.1.0-mc26.3) |
| **26.2** | [Version 1.1.0 für 26.2](https://github.com/Joni231/erzfinder/releases/tag/v1.1.0-mc26.2) |
| **26.1** | [Version 1.1.0 für 26.1](https://github.com/Joni231/erzfinder/releases/tag/v1.1.0-mc26.1) |
| **1.21.11** | [Version 1.1.0 für 1.21.11](https://github.com/Joni231/erzfinder/releases/tag/v1.1.0-mc1.21.11) |

Im Release findest du zwei Dateien – nimm **nur eine** davon:
- `erzfinder-1.1.0+mc….jar` → die normale Mod
- `erzfinder-meteor-1.1.0+mc….jar` → das Meteor-Addon (siehe unten)

Alle Versionen: [Releases](https://github.com/Joni231/erzfinder/releases)

## Meteor-Addon

Du nutzt **[Meteor Client](https://meteorclient.com)**? Dann nimm statt der normalen Mod die **Meteor-Addon-Version** (`erzfinder-meteor-….jar`, gleicher Download-Link oben unter „Releases“). Im Meteor-Menü findest du sie in der Kategorie **„Erzfinder“** als Modul **`erzfinder`**. Modul an = Erze werden berechnet und angezeigt, aus = Pause. Den Seed setzt du wie gewohnt mit `/erzfinder seed <seed>`.

Für das Addon brauchst du Meteor Client für deine Minecraft-Version und die Fabric API im Mods-Ordner. Nicht zusammen mit der normalen Mod benutzen. Die passende Meteor-Version heißt so wie deine Minecraft-Version (bei 26.1: Meteor 26.1.2).

## Updates

Ab dieser Version prüft die Mod beim Start selbst, ob es auf GitHub eine neuere Version für deine Minecraft-Version gibt. Wenn ja, fragt sie dich im Hauptmenü, ob du aktualisieren willst. Die neue Datei wird heruntergeladen und ersetzt die alte, sobald du Minecraft beendest – beim nächsten Start ist das Update aktiv.

## Installieren

1. [Fabric Loader](https://fabricmc.net/use/installer/) für deine Minecraft-Version installieren.
2. [Fabric API](https://modrinth.com/mod/fabric-api) für deine Minecraft-Version herunterladen.
3. Die heruntergeladene `.jar` und die Fabric-API-Datei in den Ordner `%appdata%\.minecraft\mods` legen.
4. Im Minecraft-Launcher das Fabric-Profil starten.

Benötigt Java 21 (für 1.21.11) bzw. Java 25 (für 26.x) – der Minecraft-Launcher bringt das automatisch mit.

Ausführliche Beschreibung aller Funktionen: [BESCHREIBUNG.md](BESCHREIBUNG.md)

## Selbst bauen

```
gradlew.bat build -Pmc=26.2
```

Statt `26.2` geht auch `1.21.11`, `26.1` oder `26.3`.

Die fertige Mod liegt danach in `build/libs/`.

> Hinweis: Viele Server verbieten Bots und Client-Hilfen. Nutzung auf eigene Verantwortung.
