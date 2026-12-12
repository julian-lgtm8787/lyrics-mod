# LyricSky (Fabric, Minecraft 1.21.11)

Zeigt die Lyrics deines aktuellen Songs als schwebenden Text **im Himmel** (wie die Lyrics-Funktion der Valence-Mod) – nur diese eine Funktion, so leicht wie möglich.

## Funktionen
- Lyrics im Himmel: Wort für Wort eingeblendet, leicht schräg/gebogen, weiches Leuchten, sanftes Ausblenden
- Top-Bar mit Song, Interpret und der aktuellen Zeile (bereits gesungener Teil hervorgehoben) + Fortschrittsbalken
- Stile: Lavender, Dreamy, Sunset, Ice, Royal, Neon, Snow
- Modus „Himmel“ oder „Bildschirm“, Größe, Höhe, Leuchten, Sync-Offset
- Berge/Decken verdecken die Lyrics (abschaltbar)
- Funktioniert mit Spotify und jedem Player, der sich bei Windows anmeldet (Browser, usw.); optional „Nur Spotify“
- Lyrics von lrclib.net (kostenlos, ohne Account), werden lokal gecached

## Tasten (änderbar unter Steuerung)
- `K` – Einstellungen
- `J` – Lyrics an/aus

## Voraussetzungen
- Windows 10 (1809+) oder 11 für die Songerkennung
- Minecraft 1.21.11 mit Fabric Loader >= 0.20.1 und Fabric API

## Bauen
Java 21 installieren, dann im Projektordner:

    gradlew build          (Windows: gradlew.bat build)

Die Mod liegt danach in `build/libs/lyricsky-1.0.0.jar` (nicht die `-sources`-Datei) und kommt in den `mods`-Ordner.

## Performance
- Kein 3D-Mesh: jedes Wort wird nur berechnet und als normaler GUI-Text gedreht/skaliert gezeichnet (wenige Wörter pro Frame, keine Objekt-Allokation im Hot-Path)
- Songerkennung: ein einziger schlafender PowerShell-Prozess (alle ~0,7 s), nie auf dem Render-Thread
- Lyrics werden nur beim Songwechsel geladen und danach von der Platte gelesen
- Ist die Mod aus (`J`) oder läuft kein Song, gibt es keinen Hintergrundprozess bzw. kehrt das Rendering sofort zurück
