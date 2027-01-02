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
- `welten/`: Survival ist die Hauptwelt oder die Insel (`/insel`), `kreativ` ihre Kopie. Immer `SurvivalWorld.world()` nehmen, nie
  die erste Welt des Servers. Das Inventar wird in `WorldModule.onWorldChange` getauscht, außer es liegt gerade eine
  Spielsicherung (`SnapshotStore`) vor
- Umzug auf eine andere Karte: `Maps` tauscht den ganzen Ordner des Plugins. Was zum Server oder zu Personen gehört, steht in
  `Maps.SHARED`, Werte am Spieler, die an der Karte hängen, bekommen ihren Schlüssel über `Maps.key`. Ordner verschiebt dabei nur
  `MapSwap`, sonst ist ein Absturz mittendrin nicht mehr zu beheben. Alle Module gehen aus und wieder an, ohne dass
  `plugin.isEnabled()` falsch wird: Was nach dem Abschalten noch aus dem Hintergrund zurückkommt, muss jedes Modul selbst
  verwerfen. Was in `Maps.isResting` lebt, nicht anfassen
- Effekte liegen in `effekte/`: neue Show als Klasse, die `Effect` erweitert, und Zeile in `Show`. Nie echte Blöcke
  ändern, Entities nur über `box(...)`/`cube(...)`/`label(...)`, damit sie am Ende verschwinden
- Ausnahme sind aufgestellte Schneekanonen (`CannonModule`): Sie legen echten Schnee, aber nur über `SnowBed`. Gespeichert ist
  eine `Interaction` in der Welt. Haufen bestehen aus `SNOW` mit acht Schichten, nie `SNOW_BLOCK`, sonst wachsen sie endlos
- Skier: `ski/`, gerechnet wird ohne Bukkit in `SkiPhysics`. Während der Fahrt hängen die Bretter als Passagiere am Spieler. Wer
  Spieler teleportiert, ruft deshalb vorher `player.eject()` auf, sonst scheitert der Wechsel in eine andere Welt
- Kreaturen und Ereignisse liegen in `kreaturen/`: Abläufe in `gruppe/Plans`, Figuren bewegt nur der `Director`, was sie nie
  beschädigen dürfen, steht in `CreatureRules`. Werfer und Schützen halten Abstand über `Spacing`, sonst laufen sie davon
- Landschaften: `Zone` und `Decor`, Kisteninhalt: `Hoard`, Fundstücke: `Treasure` (Kennungen nie ändern)
- `Wilderness` rechnet die Landschaft aus dem Seed nach, damit sie beim Bauen nicht als gebaut gilt. Deshalb Muster und
  Zufallsreihenfolge in `Landscape` und `Decor` nicht ändern, sonst werden schon erzeugte Gebiete nicht mehr erkannt
- Klimagebiete der Insel: `klima.json`, geschrieben von `ClimatePack`. Namen nie ändern oder streichen, sie stehen in den Chunks der
  Karte. Welche Karte gilt, sagt `insel.properties`: `sha256`, `bytes` und `entpackt` immer zusammen eintragen, die Zip nie hier
  einchecken. Sie liegt in Stücken im Repo `TimGrunert/minecraft-insel-karte`, `adresse` nennt den genauen Commit dort
- Gebiete der Insel (offen, gesperrt, baustelle): Paket `gebiet/`. Was Spieler verändern oder auslösen, verbietet dort
  `BuildRules`, neue Wege dazu dort eintragen. Eigene Bauten des Plugins dürfen überall, wer für einen Spieler baut, fragt
  vorher `RegionModule.objection`, was wachsen kann, `crosses`. Regeln und Raster (`RegionMap`, `Regions`) bleiben ohne Bukkit und getestet
- Bauen mit Villagern, die Blöcke werfen: Paket `bautrupp/` (`Builder` mit `BuildPlan` und `Ground`), genutzt vom
  Weihnachtsmarkt. Für neue Bauwerke wiederverwenden, keine zweite Bau-Animation schreiben
- Häuser per Algorithmus: Paket `hausbau/`, bis auf `HouseModule`, `HouseCommand`, `Worksite` und `Terrain` ohne Bukkit. Neuer Stil:
  Eintrag in `Style` (Bauweise in `Habit`, Baustoffe in `Look`), neue Möbel als Text in `Program`. Zufall nur über `Dice` mit
  Schlüssel, sonst passen Ausbaustufen nicht mehr zusammen. Danach der Dauerlauf
  `gradle test --tests '*HouseTest' -Dhaeuser=1000`, der gewöhnliche Bau prüft nur einen Teil. Bilder zeichnet
  `hausbau/bild/Bildtafel`. Häuser an einer Straße nur über `Street.plan`, damit Nachbarn sich unterscheiden
- Pokerraum im Haus: `hausbau/BackRoom`, nur wenn `Commission.den` gesetzt ist. Ohne die Angabe darf sich an keinem Haus ein
  Block ändern, das prüft `KnownHousesTest` gegen `hausbau/bekannt.txt` (nie neu erzeugen). Seine Lage darf nie von der Stufe
  abhängen, darin nie Fässer, Betten oder Arbeitsblöcke, sonst zieht jemand ein. Wer ein Haus baut, meldet den Raum mit `Dens.remember`
- Umbau eines Hauses: Nur `Extension.removed`, `placed` und die Spalten aus `Extension.plan()` anfassen, alles andere gehört den
  Bewohnern. Was Fremdes ist, entscheidet `Worksite.isForeign`. Ob eine Arbeit auf der Platte ist, zeigt nur die Notiz im Chunk
  (`Worksite.mark`), erst danach Sicherung und alte Zustände in `Lot` wegwerfen
- Dorfbewohner: `bewohner/`. Neue Handlung: eine Zeile in einer Liste `verstand/*Deeds`. Braucht sie einen Ort oder eine
  Bedingung (Tier, Gefahr, Keks), wird das ein `Where`, das `Senses` füllt: ohne Ort keine Handlung. Besonderes zusätzlich
  als kleine Klasse in `koerper/` und Zeile in `Acts`. Für Gruppen in `antworten.txt` `runde.<Handlung>`. `verstand/`
  kennt kein Bukkit. Bewegt wird nur über `Stagehand`, Gedächtnis und Freundschaft ändern sich nur über `Chronicle` mit
  einem `Actor` aus `RealPlay`
- Reden mit Bewohnern: `bewohner/miteinander/`. Sätze nur in `resources/bewohner/antworten.txt`, nie im Code, Marken dazu in
  `Tags`. Bitten: Art in `Favor.Kind`, Einfall in `FavorIdeas`, Ablauf in `FavorDesk`. Jede Grenze steht im `FavorBook`, nach
  jeder Änderung `Residents.remember()`. Belohnungen und Geschenke nur aus `Gifts`. Worum es in getippten Sätzen geht,
  erkennt `Understanding`, zu jedem neuen Thema gehören mehrere Zeilen im Antwortbuch. `TalkWindow` prüft Seite und Knopf.
  `History` hält je Spieler und Bewohner nur den aktuellen Dorftag im Speicher, nie speichern oder loggen. Nur die Anzeige
  kürzt ältere Sätze, für `Talk.before` gelten weiterhin `Prompt` und `Masks`
- Freie Antworten der Bewohner: `bewohner/sprache`, Aufruf nur über `ki/AiTalks`, fester Text in `bewohner/gespraech.txt`. Das
  Modell wählt nur aus den erlaubten Geschäften und Besorgungen. Jede Antwort geht durch `ReplyRules`
  (Anstand in `Manners`, Waren, Preise und Geschenke in `Fairness`),
  sonst antwortet das Buch. Neue Regeln mit harmlosen Gegenbeispielen in `ReplyRulesTest`. Namen von Spielern nur über
  `Masks` (Getipptes über `hideTyped`), nie Koordinaten oder UUIDs. Geschäfte kommen fertig aus `Bargains`, abgeschlossen
  wird nur mit dem Knopf. Eine Zustimmungsabfrage soll es nicht geben, nur den Ausschalter `OptOut`. Was ein Bewohner
  sonst noch weiß, sagt `Prompter.knows`, dort nie etwas Geheimes hineingeben
- Handeln mit dem Dorf: `bewohner/handel/`. Regeln ohne Bukkit (`Offers`, `Haggling`, `TradeBook`), neue Ware in `Wares`, dann
  prüfen `ResaleTest`, `MarketResaleTest` und `VillageResaleTest` sie mit. Umwandlungen und Smaragde mitprüfen. Das Dorf
  verkauft Fertiges und kauft Rohes. Vorräte nur über `VillageStock`. Die zweite Ware für Freunde würfelt `Dice`, Besorgungen
  stehen pro Spieler und Bewohner im `TradeBook` und brauchen einen `Actor`. `TradeMenu` hält das Gespräch bis zum Schließen
  der Kiste. Nur `Bargains.close` schließt ab, `TradeDesk` rechnet beim Klick neu
- Aufträge an Figuren: Paket `auftrag/`, ohne Bukkit. Wer Figuren führt, schreibt einen `Body` und meldet eine `Troupe` an,
  Ablauf und Rückmeldung macht `Agenda`. Neue Handlung: `Action`, `Skill` und `Notation` zusammen ergänzen
- Aufträge an Bewohner: Schritte führt `bewohner/OrderBody` aus, weite Wege nur über `koerper/Route`, Ablehnungen stehen
  in `verstand/Objections`, Beispiele zum Ausprobieren in `Sample`. Was Spieler zu Bewohnern sagen, geht nur durch
  `Hearing`, wer ihnen eine Antwort vorsagen will, setzt einen `Prompter`
- Gruppenleitung in `bewohner/leitung` ohne Bukkit, Spielanschluss in `GroupGuide`, Anfragen und Tageskonto über `ki/AiLeader`
- Zählt eine Tat an Bewohnern oder war es Ausprobieren? Das entscheidet nur `Happenings.encounter`. Den Ruf von Vanilla schützt
  `Repute`, Tote liegen 30 Tage im Archiv des `MindStore`
- Eine Figur gehört immer nur einem: Wer Dorfbewohner führt (Raucherpause, Förster, Bewohner), holt sie nur über
  `Director.assign(owner, ...)` und sucht Kandidaten mit `Director.available`. Der Bautrupp hat eigene Figuren ohne KI,
  die nie dazugehören. Ob ein Bewohner abkömmlich ist, sagt `Residents.spares`. Dauerhafte neue Kennung an einem Villager:
  danach `CreatureModule.changed`, dann ist er kein Bewohner mehr. Andere Kennungen, die daran nichts ändern, in
  `Residents` bei `new Handlings(...)` eintragen
- Siedlungen: `siedlung/regeln` rechnet ohne Bukkit einen Dorftag und ist die Wahrheit, die Welt zieht dem Soll aus `Realm.goals`
  nach. Regeln nie woanders nachbauen, Felder in `State` nie umbenennen. Die Teile kennen sich nur über `siedlung/Grounds`,
  `Works`, `Draftsman` und `bewohner/Labour`
- Sammeln in Siedlungen: `siedlung/sammeln` ändert nur die sichtbare Welt. Vor jedem Abbau wartet die Grube auf `sammeln.json` im Ortsordner.
  Gearbeitet wird sichtbar nur bis 40 Blöcke um einen Spieler, außer Sicht macht dasselbe `quiet`. Plätze meldet `Grounds.keep`
- Falltüren hält die Wegsuche von Minecraft für begehbar, auch aufgeklappte an Häusern. `kreaturen/Trapdoors` schickt Figuren
  außen herum, das gilt nur für Figuren, die der `Director` führt
- Bauen in Siedlungen: `siedlung/bau`. Neue Gebäudeart: Zeile in `anleitung/Instructions`, gezeichnet über `Sheet` je Stufe. Jeder
  Stand wird als `Drawing` abgelegt, jede Änderung ist der Unterschied zweier Zeichnungen (`Rework`). Den Stand je Chunk merkt sich
  `Marks`, danach wird nach einem Absturz weitergebaut. Wie sichtbar gebaut wird, entscheidet nur `Audience`: unter 48 Blöcken
  bauen nur Bewohner. Bewegt werden sie über `bautrupp/Hand`, was Spieler gesetzt haben, erkennt `Premises`. Ob ein Haus einen
  Pokerraum bekommt, wird einmal vor dem ersten Spatenstich gefragt und steht in `Deed.den`. Gärten (`State.garden`) bessert niemand aus
- Leben in Siedlungen: `SettlementModule` gründet von selbst und rechnet jeden Dorftag, `siedlung/leute` zeigt die Bürger (Ankunft, Arbeit,
  Kleidung), `lager` das Lager, `rat` Aushang und Mithelfen. Was Spieler bewirken, geht nur durch `regeln/Hands`. Zum Ausprobieren
  `/siedlung tag <n>` und `/siedlung tempo <n>`, mit `/tick rate` dazu `/bewohner zeit`
- Wie schnell ein Ort wächst, sagt `Settlement.pace` in Prozent, geändert nur über `SettlementModule.setPace` (Befehl und MCP). Es
  gilt für Rat, Bauen, Baustoff und Zuzug, nie für Hunger, Winter oder Streit. 100 muss genau den gewöhnlichen Ablauf ergeben.
  Wartezeiten zwischen Bauten nur über `Settlement.patience`
- Stadtplanung: Nur der normale Dorftag stößt Sonnet an. Modell und MCP gehen durch `siedlung/planer/PlanRules`, übernommen wird nur
  über `SettlementModule.settle`: Es prüft gegen den Stand von jetzt, sichert erst `plan.json` und fängt neu an, wenn sich der Ort
  dabei ändert. Die Grundfassung zählt nur bei neuen Grundplänen weiter
- Was im Plan auf einem Platz mit Lage `anlage` steht (Mole, Leuchtfeuer, Wall), entsteht erst, wenn alles aus `nach` steht, dafür auch im
  vollen Ort (`Intents`). Was ein Ort unbedingt fertig bauen soll, bekommt im Plan das Gewicht `kern`
- Haustüren: `Parcel.curb` sagt dem Haus, wie hoch die Straße vor jedem Feld liegt (`Site.curbed`), die Treppe baut `Groundwork`. Vor der
  Straßenseite bleibt ein Vorplatz frei (`Line.FORECOURT`), auf ihm nie pflastern oder Laternen stellen
- In Siedlungen entstehen nachts keine Monster (`Township.guards`), sonst verliert ein Ort jede Nacht jemanden. Gegner für Ereignisse
  mit `SpawnReason.CUSTOM` setzen, die dürfen hinein
- Ein Ort entsteht, sobald sein Plan in `siedlung/orte/<Kennung>` im Plugin-Ordner liegt. Bei der Insel kommt er mit der Karte, dafür gehört er
  in der Zip nach `stand/siedlung/orte/<Kennung>/`
- Neue Fassungen eines Stadtplans bringt das Plugin mit: `resources/siedlung/orte/<Kennung>/` mit `stadtentwurf.json` und `zielplan.json`, beide
  mit derselben höheren `fassung`. `Drafts` nimmt sie, wenn `stand` zur Karte passt. Das Repo ist öffentlich und die Spieler lesen mit, deshalb nur
  Orte, die alle kennen dürfen, und nie `ortsblatt.json` oder `gelaende.txt`, die liegen nur bei der Karte. Für Tests gibt es den
  erfundenen Ort in `src/test/resources/siedlung/beispiel`, echte misst man mit `gradle test -Dsiedlung.plan=<Ordner>`
- Wald: Paket `wald/`. Formen aus Setzlingen in `TreeKind`, einzelne Bäume für feste Orte in `Landmark`, gezeichnet mit
  `Sketch`, beides ohne Bukkit. Laub höchstens 6 Schritte vom Stamm, sonst zerfällt es (`TreePlanTest`). In der
  Weltgenerierung nur über `Planting` setzen, stückweise je Chunk. Wo Bäume wachsen dürfen, sagt `Surroundings`
- Von Spielern gesetzte Stämme merkt sich `wald/PlacedLogs` beim Chunk. Wer Stämme ohne Ereignis setzt, trägt sie mit `remember`
  ein und beim Abreißen mit `forget` aus, wie `hausbau/Worksite`. Sonst erkennt sie nur `TreeScan` an fehlendem Laub
  und der Form. Neuen Schmuck an Bäumen auch in `Area.hangsInTrees` eintragen
- Förster: `wald/Foresters` ist die Schnittstelle, auch für Siedlungen und die Karte (`establish`, `employ`, `felled`,
  `dismiss`). Ob an einem Stumpf gepflanzt werden darf, entscheidet nur `ForestFloor.judge`. Der Bewohner bleibt technisch ein
  Nitwit mit der Kennung `foerster`. Gehen über den `Director` mit eigenem Besitzer (`assign(owner, ...)`)
- `rauchen/`: Raucherpausen starten nur über `SmokeModule.start(...)`, der Ablauf steht ohne Bukkit in `Script`. Sprüche in
  `resources/rauchen/sprueche.csv`, Kennungen nie ändern, daran hängen die Klänge. In Wortwechseln niemanden mit Namen
  anreden, wer wen trifft, ist Zufall. Welche Figur zu welchem Beruf passt, steht in `Figures`
- Stimmen zu den Sprüchen liegen in `ressourcenpaket/` (Anleitung dort): Zu jeder Zeile in `rauchen/sprueche.csv` gehören eine
  Zeile in `aussprache.csv`, eine Aufnahme aus `sprechen.py` und ein Klang aus `stimmen.py` (schreibt auch
  `rauchen/stimmen.csv`), sonst schlägt
  `VoicePackTest` fehl. Danach
  `gradle ressourcenpaket` und die Zip mit einchecken, Spieler laden sie direkt aus dem Repo (`VoicePack`). Keine
  Sprachmodelle einchecken
- `pokern/`: Bewohner pokern abends in Räumen, die `hausbau/Dens` kennt. Regeln und Spielweisen in `spiel/`, ohne Bukkit und
  allein aus dem Startwert, jede Entscheidung fällt nur aus der `View`. Ablauf in `Evening`, Anzeigen in `Table`. Gespielt wird um
  nichts Echtes, deshalb nie Taler, Vorräte oder Gegenstände anfassen. Sprüche in `resources/pokern/sprueche.csv`, Kennungen nie
  ändern, keine Namen, nie den Einsatz nennen. Mitspieler nie auf ein Fahrzeug setzen, dann wären sie keine Bewohner mehr. Den Weg zum
  Tisch sucht `WayIn`. Zwischenziele nie auf eine Tür legen, die Wegsuche von Minecraft geht dann ins Stockwerk darüber
- `roulette/`: Regeln, Felder und Lauf der Kugel in `spiel/`, ohne Bukkit. `Felt` sagt, wo welches Feld liegt, Anzeige und Zielen
  richten sich beide danach. Echte Blöcke sind nur die Platten, alles andere zeichnet `Furniture`. Einsätze nur über
  `Purse.stake` und `payOut`, danach `RouletteModule.changed()`: Was in `roulette.yml` als Einsatz steht, wird nach einem
  Absturz zurückgezahlt
- Geld: Paket `geld/`. Kaufen und Verdienen nur über `Purse` (bucht, meldet es dem Spieler und ruht
  außerhalb von Survival), Quellen mit Tagesgrenze stehen in `Source`, Ankaufspreise in `PriceList`
- Was Taler kostet, darf beim Verkaufen nie mehr bringen, auch nicht nach dem Umwandeln: `ResaleTest` und
  `MarketResaleTest`. Neue Ware des Marktes in `Treats.WARES`, neuer Schmuck in `Decoration`, dann prüfen sie es mit
- Weihnachtsmarkt: Grundpreise in `Goods`, Aufschläge in `Prices` (ohne Bukkit, getestet), Sprüche nur in `Sayings`,
  Ablauf beim Klick in `Counter`. Gekaufte Ware trägt die Kennung `gekauft`
- Laden: `geld/Shop`. Gekaufte Baupläne zählen nur in `BoughtPlans`, nie dem Gegenstand glauben
- Menüs: nur über `Menu`. Es sperrt Knöpfe kurz nach dem Öffnen, damit ein Doppelklick nichts im nächsten Menü kauft
- Wer für Taler etwas gibt oder nimmt, speichert danach mit `player.saveData()`: Das Konto ist nach einer Sekunde auf der
  Platte, das Inventar sonst erst Minuten später
- Können in `koennen/` über `Skills` abfragen. Kennungen in `Talent` nie ändern, Texte in `resources/koennen/`, Blockänderungen über `Changes`.
- Nur echtes Spielen ändert den Stand, die Prüfung dafür steht in `SurvivalWorld`
- `MCP_TOKEN` und `ANTHROPIC_API_KEY` nie ins Repo schreiben oder loggen. Den Schlüssel fürs Sprachmodell und das gewählte Modell
  liefert `ki/AiModule`, Modelle stehen in `ki/AiModel`
- Bauen: `gradle build`, lokaler Testserver: `gradle runServer`
- Jeder Push auf `main` baut die Jar und veröffentlicht sie als Release. Der Server lädt
  beim nächsten Neustart automatisch `releases/latest/download/ServerPlugin.jar`
- Die Paper-API-Version in `build.gradle.kts` (`mcVersion`) und `api-version` in `plugin.yml`
  müssen zur `MINECRAFT_VERSION` des Servers passen
