# Erzfinder (Seed) 1.0.0

Fabric-Mod für **Minecraft 26.2 (Java Edition)**.

Berechnet aus dem Welt-Seed, wo Erze generiert wurden, zeigt die nächsten an und prüft, ob sie noch da sind.

## ⬇️ Download

**[Alle Downloads (Mod + Meteor-Addon)](https://github.com/Joni231/erzfinder/releases/latest)**

Direkt die normale Mod:
**[erzfinder-1.0.0.jar herunterladen](https://github.com/Joni231/erzfinder/raw/main/download/erzfinder-1.0.0.jar)**

(Die Datei liegt im Ordner [`download/`](download/).)

## Meteor-Addon

Du nutzt **[Meteor Client](https://meteorclient.com)**? Dann nimm statt der normalen Mod die **Meteor-Addon-Version** (`erzfinder-meteor-….jar`, gleicher Download-Link oben unter „Releases“). Im Meteor-Menü findest du sie in der Kategorie **„Erzfinder“** als Modul **`erzfinder`**. Modul an = Erze werden berechnet und angezeigt, aus = Pause. Den Seed setzt du wie gewohnt mit `/erzfinder seed <seed>`.

Für das Addon brauchst du Meteor Client für 26.2 und die Fabric API im Mods-Ordner. Nicht zusammen mit der normalen Mod benutzen.

## Installieren

1. [Fabric Loader](https://fabricmc.net/use/installer/) für Minecraft 26.2 installieren.
2. [Fabric API](https://modrinth.com/mod/fabric-api) für 26.2 herunterladen.
3. `erzfinder-1.0.0.jar` und die Fabric-API-Datei in den Ordner `%appdata%\.minecraft\mods` legen.
4. Im Minecraft-Launcher das Fabric-Profil starten.

Benötigt Java 25.

Ausführliche Beschreibung aller Funktionen: [BESCHREIBUNG.md](BESCHREIBUNG.md)

## Selbst bauen

```
gradlew.bat build
```

Die fertige Mod liegt danach in `build/libs/`.

> Hinweis: Viele Server verbieten Bots und Client-Hilfen. Nutzung auf eigene Verantwortung.
