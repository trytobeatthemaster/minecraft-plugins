# Hinweise für Claude

Dieses Repo enthält das Paper-Plugin `ServerPlugin` für den Minecraft-Server.

- Zielplattform: Paper 26.3, Java 25, Gradle (Kotlin DSL)
- Code liegt in `src/main/java/io/github/trytobeatthemaster/serverplugin/`
- Neue Befehle, Berechtigungen und Abhängigkeiten in `src/main/resources/plugin.yml` eintragen
- Texte an Spieler mit Adventure-Components (`Component.text(...)`), keine `§`-Farbcodes
- Listener in `onEnable()` registrieren; lange Aufgaben nie im Haupt-Thread ausführen
- MCP-Zugang für KIs liegt in `mcp/`: neue Werkzeuge in `ServerTools.all()` eintragen. Handler laufen außerhalb des
  Haupt-Threads, Zugriffe auf die Bukkit-API nur über `onMainThread(...)`
- Weihnachtsstrukturen liegen in `weihnachten/`: neue als Klasse in `strukturen/` und Zeile in `Designs`. Der Code in
  `ChristmasPopulator`, `Site` und `Area` läuft in Threads der Weltgenerierung, also nur `RegionAccessor` benutzen
- `welten/`: Survival ist die Hauptwelt, `kreativ` ihre Kopie. Das Inventar wird in `WorldModule.onWorldChange` getauscht,
  außer es liegt gerade eine Spielsicherung (`SnapshotStore`) vor
- Effekte liegen in `effekte/`: neue Show als Klasse, die `Effect` erweitert, und Zeile in `Show`. Nie echte Blöcke
  ändern, Entities nur über `box(...)`/`cube(...)`, damit sie am Ende verschwinden
- Landschaften: `Zone` und `Decor`, Kisteninhalt: `Hoard`, Fundstücke: `Treasure` (Kennungen nie ändern)
- `Wilderness` rechnet die Landschaft aus dem Seed nach, damit sie beim Bauen nicht als gebaut gilt. Deshalb Muster und
  Zufallsreihenfolge in `Landscape` und `Decor` nicht ändern, sonst werden schon erzeugte Gebiete nicht mehr erkannt
- Bauen mit Villagern, die Blöcke werfen: Paket `bautrupp/` (`Builder` mit `BuildPlan` und `Ground`), genutzt vom
  Weihnachtsmarkt. Für neue Bauwerke wiederverwenden, keine zweite Bau-Animation schreiben
- `rauchen/`: Raucherpausen starten nur über `SmokeModule.start(...)`, der Ablauf steht ohne Bukkit in `Script`. Sprüche in
  `resources/rauchen/sprueche.csv`, Kennungen nie ändern, daran hängen die Klänge
- Stimmen zu den Sprüchen liegen in `ressourcenpaket/` (Anleitung dort): Zu jeder Zeile in `rauchen/sprueche.csv` gehören eine
  Zeile in `aussprache.csv` und ein Klang aus `stimmen.py`, sonst schlägt `VoicePackTest` fehl. Danach `gradle ressourcenpaket` und die Zip
  mit einchecken, Spieler laden sie direkt aus dem Repo (`VoicePack`). Keine Sprachmodelle einchecken
- `MCP_TOKEN` und `ANTHROPIC_API_KEY` nie ins Repo schreiben oder loggen. Den Schlüssel fürs Sprachmodell und das gewählte Modell
  liefert `ki/AiModule`, Modelle stehen in `ki/AiModel`
- Bauen: `gradle build`, lokaler Testserver: `gradle runServer`
- Jeder Push auf `main` baut die Jar und veröffentlicht sie als Release. Der Server lädt
  beim nächsten Neustart automatisch `releases/latest/download/ServerPlugin.jar`
- Die Paper-API-Version in `build.gradle.kts` (`mcVersion`) und `api-version` in `plugin.yml`
  müssen zur `MINECRAFT_VERSION` des Servers passen
