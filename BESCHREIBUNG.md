# Erzfinder (Seed) – Fabric-Mod für Minecraft 26.2

Seed eingeben → die Mod rechnet aus, wo Minecraft Erze generiert hat, prüft in der Welt,
ob sie noch da sind, und zeigt dir die nächsten an.

## Bauen (wie bei deinen anderen Mods)
1. Ordner entpacken und in IntelliJ öffnen (Gradle lädt alles automatisch, Java 25 nötig).
2. Rechts im Gradle-Fenster: `Tasks → build → build` doppelklicken
   (oder im Terminal: `gradlew build`).
3. Die fertige Datei liegt in `build/libs/erzfinder-1.0.0.jar` → in den `mods`-Ordner,
   zusammen mit der Fabric API.

## Benutzen
| Befehl | Was es macht |
|---|---|
| `/erzfinder seed <seed>` | Seed eingeben (wird pro Server gespeichert) |
| `/erzfinder liste [anzahl]` | die nächsten Erz-Adern mit Koordinaten |
| `/erzfinder erz <art>` | Erz-Art an/aus: diamant, smaragd, gold, eisen, kupfer, kohle, redstone, lapis, schutt, quarz, nethergold |
| `/erzfinder hud` | Live-Anzeige über der Hotbar an/aus |
| `/erzfinder modus` | alle noch vorhandenen ↔ nur sichtbar bestätigte |
| `/erzfinder radius <chunks>` | Suchradius (Standard 8) |
| `/erzfinder neu` | alles neu berechnen |
| `/erzfinder status` | Infos |

Im Einzelspieler wird der Seed automatisch erkannt.
Standardmäßig an: Diamant und Antiker Schutt.

**Anzeige:** `◆ Diamant ✔ 23 m ↗ ▼12 [x y z]`
- ✔ = du siehst dort wirklich das Erz
- ? = laut Seed ist dort Erz, der Server zeigt aber Stein (z. B. Anti-Xray) – noch nicht abgebaut
- Abgebaute Erze (Luft, Wasser, andere Blöcke) werden automatisch ausgeblendet.
- Pfeil = Richtung relativ zu deiner Blickrichtung, ▲/▼ = Blöcke höher/tiefer.

## Grenzen
- Berechnet nur geladene Chunks (Sichtweite), weil nur dort geprüft werden kann, ob das Erz noch da ist.
- Die großen Eisen-/Kupfer-Adern (Erzadern aus dem Gelände) werden nicht berechnet, nur normale Erz-Vorkommen.
- Auf Servern mit verändertem Weltgenerator oder Datapacks stimmen die Ergebnisse nicht.
- Läuft auf Servern mit Anti-Xray im Modus „alle“ – manche „?“-Treffer können dann trotzdem daneben liegen.
