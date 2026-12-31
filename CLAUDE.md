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
- Landschaften: `Zone` und `Decor`, Kisteninhalt: `Hoard`, Fundstücke: `Treasure` (Kennungen nie ändern)
- Bauen mit Villagern, die Blöcke werfen: Paket `bautrupp/` (`Builder` mit `BuildPlan` und `Ground`), genutzt vom
  Weihnachtsmarkt. Für neue Bauwerke wiederverwenden, keine zweite Bau-Animation schreiben
- Geld: Paket `geld/`. Kaufen und Verdienen nur über `Purse` (bucht und meldet es dem Spieler), Quellen mit
  Tagesgrenze stehen in `Source`. Nichts verkaufen, was sich teurer zurückgeben lässt
- Weihnachtsmarkt: Grundpreise in `Goods`, Aufschläge in `Prices` (ohne Bukkit, getestet), Sprüche nur in `Sayings`,
  Ablauf beim Klick in `Counter`. Gekaufte Ware trägt die Kennung `gekauft` und darf nie verkäuflich sein
- Taler verdienen: `purse.earn` mit einer `Source`, Ankaufspreise in `geld/PriceList`. Dort nichts aufnehmen, was man
  für Taler kaufen und mit Gewinn zurückverkaufen könnte
- Laden: `geld/Shop`, neuer Schmuck ist eine Zeile in `Decoration`. Gekaufte Baupläne zählen nur in `BoughtPlans`, nie
  dem Gegenstand glauben
- `MCP_TOKEN` nie ins Repo schreiben oder loggen
- Bauen: `gradle build`, lokaler Testserver: `gradle runServer`
- Jeder Push auf `main` baut die Jar und veröffentlicht sie als Release. Der Server lädt
  beim nächsten Neustart automatisch `releases/latest/download/ServerPlugin.jar`
- Die Paper-API-Version in `build.gradle.kts` (`mcVersion`) und `api-version` in `plugin.yml`
  müssen zur `MINECRAFT_VERSION` des Servers passen
