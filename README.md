# minecraft-plugins

Paper-Plugin für den Minecraft-Server. Jeder Push auf `main` baut die Jar und veröffentlicht sie als Release.

## Ablauf

1. Code in `src/main/java/...` ändern und auf `main` pushen
2. GitHub Actions baut `ServerPlugin.jar` und legt ein neues Release an
3. Den Minecraft-Service in Coolify neu starten. Beim Start lädt der Server die neueste Jar von
   `https://github.com/trytobeatthemaster/minecraft-plugins/releases/latest/download/ServerPlugin.jar`

## Lokal entwickeln

Voraussetzung: Gradle 9.1 oder neuer. Das JDK 25 lädt Gradle bei Bedarf selbst herunter.

    gradle build       # baut build/libs/ServerPlugin.jar
    gradle runServer   # startet einen lokalen Paper-Testserver mit dem Plugin

## Leistung des Servers

`/free` (auch `/leistung` oder `/ram`) zeigt jedem freien Arbeitsspeicher, CPU-Auslastung, TPS und wie viele Chunks und
Entities geladen sind. Java räumt erst auf, wenn es eng wird. Viel belegter RAM bei Minecraft allein ist deshalb kein
Problem, erst zusammen mit sinkenden TPS. Die CPU-Werte sind höchstens drei Sekunden alt.

## Können

Beim normalen Spielen in Survival lernst du nach und nach neue Handgriffe. Du hörst einen leisen Ton und bekommst eine kurze
Nachricht, sobald du wieder sicheren Boden unter den Füßen hast. Mit `/koennen` liest du nach, was du kannst und wie es geht.
Manchmal geben dir auch die Leute im Dorf einen Hinweis. Wenn du stirbst, behältst du alles, was du gelernt hast.

Zeit zählt für Bergbau, Holz, Feld und Tiere, Angeln, Bauen, Reisen, Kampf, Handwerk und Leute. Wenn du dich mit mehreren Dingen
zugleich beschäftigst, teilen sie sich die Zeit. Abwechslung lohnt sich. In Kreativ, in der Spielwelt und in den Arenen ruht das Können.

In `config.yml` schaltet `koennen.aktiv` das Ganze ein oder aus. `koennen.erste` und `koennen.zweite` stehen auf 5 und 15 Stunden.
Pro Kalendertag in Berlin lernst du höchstens eine Fähigkeit. Alles Weitere wartet. Die Dateien unter `koennen/` gehören zur Karte.
Neben dem aktuellen Stand liegt nach dem nächsten Speichern die vorige Fassung mit der Endung `.alt`. Bei Lesefehlern ruht das
Können der betroffenen Person, bis die Datei wieder lesbar ist und neu geladen wird.

Als OP mit `koennen.admin` siehst du mit `/koennen pruefen <Spieler>` die Stunden. Zum Ausprobieren setzt
`/koennen setzen <Spieler> <Bereich> <Stunden>` die Zeit eines Bereichs. Die Ergänzung mit Tab zeigt die Namen an,
`feld` umfasst auch die Tiere. Die Tagesgrenze bleibt bestehen und bereits Gelerntes bleibt erhalten.

## Weihnachtstaler

Jeder hat ein Konto mit Weihnachtstalern, zum Start sind 100 drauf. Es gibt keine Münzen, also geht beim Tod nichts
verloren. Taler braucht man nur für Spaß, nie zum Überleben.

| Befehl | Zweck |
| - | - |
| `/taler` | Konto öffnen, auch `/geld` und `/konto`. Alles Weitere geht auch dort im Menü |
| `/taler verkaufen` | Rohstoffe und Weihnachtliches verkaufen |
| `/laden` | Baupläne, Schmuck, Raketen und Geschenke kaufen, auch `/ausgeben` |
| `/weihnachtsmarkt` | Wo der Markt steht, für alle, auch `/markt` |
| `/taler senden <Spieler> <Betrag>` | Taler verschicken, auch an Leute, die offline sind |
| `/taler verlauf` | Die letzten 20 Buchungen |
| `/taler geben <Spieler> <Betrag>`, `/taler setzen <Spieler> <Betrag>` | Konto ändern (Admins, `geld.verwalten`) |

Taler gehören zur Survival-Welt, auch in Nether und Ende. In der Kreativwelt und im Kreativmodus kann man das Konto nur
ansehen. Minispiele laufen in der Kreativwelt und bringen deshalb keine Taler.

### Taler verdienen

| Womit | Wie viel | Höchstens am Tag |
| - | - | - |
| Verkaufen | Je nach Ware, auf dem Weihnachtsmarkt 10 % mehr, dazu Rohstoffe an ein Dorf | 120 |
| Entdecken | Je Sorte Bauwerk 15, je Sorte Fundstück 10, für jeden Spieler einmal, nur in der Oberwelt | 90 |
| Tagesgruß | 20 für jeden Tag, an dem man in Survival spielt | 20 |
| Gefallen | 4 oder 8 je erfüllter Bitte eines Dorfbewohners | 24 |

Zum Verkaufen im eigenen Inventar anklicken, was weg soll, der Preis steht sofort da. Wer am selben Tag viel von einer
Sache verkauft, bekommt weniger. Fundstücke, Gekauftes, Beschriftetes, Verzaubertes und Gefülltes werden nicht angekauft.

Im Konto steht bei jeder Quelle, was man dafür tun muss, und wo der Weihnachtsmarkt ist.

Ankaufspreise stehen in `geld/PriceList`, Tagesgrenzen in `geld/Source`. `ResaleTest` und `MarketResaleTest` rechnen
nach, dass sich Kaufen und wieder Verkaufen nie lohnt, auch nicht nach dem Umwandeln.

### Am Weihnachtsmarkt

- Rechtsklick auf einen Verkäufer nennt Preis und Ausrede, ein zweiter Klick binnen 5 Sekunden kauft, jeder weitere
  kauft noch eins zum angezeigten Preis. Gedrückthalten kauft nichts. Der Preis steht auch vorn am Tresen
- Preise schwanken über den Tag, steigen bei Andrang und fallen wieder. Eine Bude nimmt heute Standmiete, welche, steht
  auf den Tafeln vor dem Baum. Alle Aufschläge zusammen machen höchstens 30 Prozent aus, an der Bude mit Standmiete 50
- Glühwein und Kakao kosten 3 Taler Becherpfand. Leeren Becher in die Hand nehmen und an einer beliebigen Bude klicken,
  dann nimmt der Verkäufer alle zurück
- Neun Glühwein bezahlt, der zehnte ist gratis. Die Stempel merkt sich der Server
- Schleichen und Klick: feilschen, einmal je Bude und Tag, gilt für den nächsten Kauf dort
- Klick auf die Taler-Kasse neben der Tafel öffnet das Konto. Das Geschenk des Weihnachtsmanns bleibt gratis

Grundpreise und Pfand stehen in `Goods`, die Ware in `Treats`, Aufschläge und Feilschen in `Prices`, alle Sprüche in
`Sayings`.

### Im Laden

- **Baupläne** für alle Weihnachtsbauten, auch ohne Admin-Recht. Rechtsklick auf den Platz, bestätigen, und Villager
  bauen es auf. Ein bezahlter Plan baut genau einmal. Wer das Papier verliert, bekommt es im Laden noch einmal. Gebaut
  wird nur, wo auch acht Blöcke ringsum nichts Gebautes steht. Die Kisten sind leer. Kosten: 550 bis 1.600 Taler,
  Schneekugel wegen des Goldes 2.700
- **Schmuck und Raketen**: Banner, Lichterkette, Adventskranz, der eigene Kopf und Feuerwerksraketen
- **Geschenk verschicken**: verpackt den Gegenstand in der Hand, mit Nachricht. Es kommt an, sobald der andere da ist
  und Platz im Inventar hat
- **Schneefall** (zehn Minuten Flocken für die ganze Welt, das Wetter bleibt) und eine **Durchsage** des Marktschreiers

Vor jedem Kauf wird einmal nachgefragt. Die Preise der Baupläne rechnet `ShopRules` aus der Größe aus, alle anderen
stehen in `Fun`, `GiftPost` und `Decoration`.

### Dateien

In `plugins/ServerPlugin/`: Konten in `taler.tsv`, bezahlte Pläne in `weihnachten/gekaufte-bauplaene.txt`, Geschenke
unterwegs in `geschenke/`. Nur bearbeiten, wenn der Server aus ist.

Ist `taler.tsv` nicht lesbar, bleibt die Bank geschlossen und die Datei unverändert. Der Grund steht im Server-Log, nach
dem Beheben neu starten.

## Weihnachtliche Strukturen

In neuen, noch nie besuchten Gebieten der Oberwelt entstehen von selbst Weihnachtsmarkt, Riesenbaum, Werkstatt,
Lebkuchenhaus, Schlitten, Riesenschneemann, Schneekugel, Eisbahn, Eispalast, Krippe, Nussknacker-Tor und
Geschenkeberg. In den Kisten liegen Geschenke. Gebaut wird nur auf natürlichem Boden, Häuser bleiben unberührt.

| Befehl | Zweck |
| - | - |
| `/weihnacht liste` | Alle Strukturen |
| `/weihnacht finde [Struktur]` | Nächste bekannte und nächste mögliche unerforschte Stelle |
| `/weihnacht bau <Struktur>` | Bauplan mit Umriss in die Hand (Admins), Rechtsklick auf den Platz und Villager bauen es live auf |
| `/weihnacht bau <Struktur> hier` oder `x z [Welt]` | Dasselbe an einem festen Ort |
| `/weihnacht sofort <Struktur> [hier] [x z] [Welt]` | Steht sofort fertig da (Admins) |
| `/weihnacht pos1`, `pos2`, `speichern <name>` | Eigenes Bauwerk speichern (Admins), es entsteht dann auch in neuen Gebieten |
| `/weihnacht entfernen <name>` | Eigene Struktur nicht mehr verwenden (Admins) |

Bei eigenen Bauwerken ist die unterste Schicht der Auswahl der Boden, höchstens 41 x 41 Blöcke und 49 hoch.
In neuen Gebieten liegen außerdem weihnachtliche Landschaften: Zuckerstangenwald, Lebkuchenhügel, Frostlichtwald und
Nordpolebene. `/weihnacht finde zuckerstangenwald` zeigt die nächste unerforschte. Passende Strukturen stehen dort öfter.

In den Kisten liegen je nach Struktur andere Dinge, dazu besondere Fundstücke (`Treasure`) und Bücher mit der Geschichte
(`Writing`). Kennungen von Fundstücken nie ändern, Quests erkennen sie daran.

Abstand, Biome und Häufigkeit stehen in `plugins/ServerPlugin/config.yml` unter `weihnachten`.

Eine neue eingebaute Struktur braucht eine Klasse in `weihnachten/strukturen/` und eine Zeile in `Designs.java`.
`DesignsTest` prüft sie dann automatisch mit.

## Häuser

Häuser entstehen per Algorithmus und passen sich dem Gelände an: Hang, Ufer, Moor, Ecke oder Lücke in der Zeile.

| Befehl (Admins) | Wirkung |
| --- | --- |
| `/haus bau <Stil> [Zweck] [Wohlstand] [Stufe] [Breite] [Seed]` | Villager bauen das Haus vor dir auf, die Tür zeigt zu dir |
| `/haus sofort <Stil> …` | Dasselbe ohne Villager. Ohne Stil wird der laufende Bau sofort fertig |
| `/haus ausbau [sofort]` | Nächste Ausbaustufe des Hauses, vor dem du stehst |
| `/haus schmuck an` oder `aus` | Weihnachtsschmuck, ebenfalls mit `sofort` |
| `/haus weg [trotzdem]` | Haus weg, die Landschaft sieht aus wie vorher. Liegt noch etwas in Truhen, geht es nur mit `trotzdem`, dann liegen die Sachen vor dem Haus auf der Straße |
| `/haus liste`, `/haus pruefen` | Stile, Zwecke und gebaute Häuser, Blöcke aller Baupläne prüfen |

Ausbauen und Schmücken lassen stehen, was ihr im Haus eingerichtet, ausgetauscht oder darunter gegraben habt. Steht etwas genau
dort, wo umgebaut wird, sagt der Befehl die Stelle und ändert nichts. Beim Wegnehmen verschwindet dagegen alles, was ihr in
und an das Haus gebaut habt.

## Wald

Aus gewöhnlichen Setzlingen wachsen in Survival und Kreativ auch eigene Bäume, mit und ohne Knochenmehl: krumme und
gegabelte Eichen, verschneite Fichten mit Zapfen, Hängebirken, Schirmakazien und viele mehr, zusammen 33 Formen. Knapp die
Hälfte der Setzlinge wird wie gewohnt.

- **Vier gleiche Setzlinge im Quadrat** ergeben immer einen großen Baum, bei jeder Holzart. Die größten sind über 40 Blöcke hoch
- Aus einem einzelnen Setzling wird nur ganz selten ein Riese oder eine Fichte mit Lichtern im Geäst
- Bäume ersetzen nur Luft, Pflanzen und Schnee und halten drei Blöcke Abstand zu allem Gebauten. Dazu zählen auch Fackeln,
  Wege und Häuser nur aus Stämmen. Ist es zu eng, wächst eine kleinere Form oder der gewohnte Baum
- In den weihnachtlichen Landschaften gelten Deko und bunter Boden hier als gebaut. Dort bleibt es meist beim gewohnten Baum

### Förster

Ein Förster pflanzt in der Survival-Welt gefällte Bäume nach. Dafür ein Schild mit `Förster` in der ersten Zeile an einen
Baumstamm hängen. Ein Dorfbewohner ohne Beruf im Umkreis von 32 Blöcken fängt tagsüber dort an, erkennbar am grünen Mantel.

- Beim Fällen eines gewachsenen Baums merkt sich das Plugin den Stumpf. Frühestens zehn Minuten nach dem letzten Schlag geht
  der Förster hin, räumt den Rest und setzt denselben Setzling, bei dicken Stämmen vier im Quadrat
- Sein Revier reicht 72 Blöcke weit, er schafft etwa acht Bäume am Minecraft-Tag. Was liegen bleibt, während niemand in der
  Gegend ist, holt er später nach
- **Neben Gebautem pflanzt er nie.** Dazu zählen auch eine Fackel, ein Weg, ein Acker oder eine Wand aus Stämmen im Umkreis
  von 6 Blöcken. Wer rodet, um zu bauen, stellt einfach eine Fackel an den Stumpf. Das sagt er auch selbst: Rechtsklick auf ihn
- Stämme, die ein Spieler gesetzt hat, merkt sich das Plugin und lässt sie immer stehen, auch direkt am Stumpf. Wo jemand den
  Boden unter dem Stamm ausgehoben hat, etwa für einen Keller, pflanzt er auch nicht
- Aus einer Kiste neben dem Schild nimmt er gelegentlich Setzlinge, hat aber immer eigene dabei. Er fällt nichts und gibt
  nichts her
- Ist das Schild oder der Stamm weg, ist er wieder ein Bewohner ohne Beruf

Für die feste Karte liest das Plugin beim Start `plugins/ServerPlugin/wald/waelder.json`, falls es die Datei gibt. Jeder
Hochwald mit Eintrag `foerster` bekommt eine Försterstelle, sobald jemand dort vorbeikommt, und der Förster betreut den ganzen
Wald. `"stelle": [x, z]` im Eintrag legt den Platz fest, sonst liegt er an dem Waldrand, der zum Start zeigt. Findet sich dort
kein Bewohner ohne Beruf, kommt einer von auswärts. Eine abgebaute Stelle kommt nicht wieder.

Abschalten: `wald.foerster: false` in der `config.yml`. Wer Stellen einrichten darf, regelt die Berechtigung `wald.foerster`,
normalerweise alle. Stellen und Stümpfe stehen in `wald/foerster.json` und gelten nur für diese Welt. Nach einem Umzug auf eine
andere Karte legt das Plugin die alte Datei als `foerster-<Welt>.json` daneben und fängt neu an.

In den weihnachtlichen Landschaften pflanzt der Förster nicht nach: Ihre Deko kann er nicht von Gebautem unterscheiden.

## Siedlungen

Was ein Ort einlagert, entscheidet die Rechnung am Morgen. Wer in der Nähe ist, kann den Bewohnern danach bei der Arbeit
zusehen. Steht jemand im Wald oder an der Grube, kommen bis zu zwei Leute auch von weiter her. Sieht niemand hin, geht die
Arbeit dort von selbst weiter. Fehlt ein passendes Ziel, spielen sie den Gang wie bisher vor. In beiden Fällen bleibt die Tagesmenge gleich.

- Holzfäller schlagen bis zu sechs gewachsene Bäume am Tag und pflanzen dieselbe Art nach. Wo das nicht gleich geht,
  bleibt der Stumpf für die Förster vorgemerkt. Bei knappem Wald setzen sie täglich bis zu vier neue Bäumchen in eine Schonung.
- Für Stein und Metall teilen sie sich eine Grube mit Rampe. Nach dem letzten Abbau schließt sie sich in fünf Dorftagen,
  sobald die Umgebung frei ist. Wer dort baut oder gräbt, behält die Grube, und der Ort sucht
  nach fünf Dorftagen eine andere.
- Am Feldhof ernten die Leute reifes Getreide und Karotten und säen gleich wieder aus. Am Wasser angeln sie, an der
  Schäferei scheren sie ihre eigenen Schafe.

`/siedlung stand` zeigt die gefundenen Bäume und Setzlinge und den Stand der Grube. Mit `/siedlung tag <n>` lassen sich
Dorftage vorziehen. Mit `/bewohner zeit` folgt die Dorfzeit beim Ausprobieren dem Servertakt.

### Stadtplanung

Einmal am regulären Dorftag kann Sonnet bis zu zwei offene Vorhaben ergänzen, ändern, vorziehen oder streichen.
Oft bleibt alles beim Alten. Das Modell erhält eine kurze Lage und eine gezeichnete Karte mit der Glocke als Bezugspunkt.
Spielerbauten erscheinen als nummerierte Flächen. Die letzten drei Änderungen und ihre Gründe stehen im Aushang.

Die Dorfuhr zählt 20 Minuten Spielzeit in Survival. Bei Baupause, ruhendem Ort oder fehlendem Schlüssel entfällt
die Anfrage. Je Ort gelten mindestens 15 echte Minuten Abstand, auch nach einem Neustart. `/siedlung tag` löst
keine Anfrage aus. Mit `/siedlung planen [Ort]` können Admins die Wartezeit überspringen. `/siedlung stand` zeigt das Ergebnis.

In `config.yml` unter `ki.stadtplanung` gelten ab Werk `aktiv: true`, `modell: sonnet` und `hoechstens-dollar: 1.0`
je Kalendertag für alle Karten zusammen. `/ki` zeigt den Verbrauch, `/ki stadtplanung an|aus` schaltet die Planung um.
Nach einem abgelehnten Schlüssel ruht sie bis zum Neustart oder bis zum Einschalten. In `ki-stadtplanung.json`
wird vor dem Senden der Höchstpreis reserviert. Bei einer Antwort zählt der tatsächliche Verbrauch, auch wenn sie
verworfen wird. Geht die Verbindung ohne Abrechnung verloren, bleibt die Reservierung bestehen.

In `plan.json` bleibt die Grundfassung erhalten. `nachtraege.count` zählt Ergänzungen dazu. Für eine manuelle
`nachtrag.json` ist `zu_fassung` wie bisher die laufende Nummer, also Grundfassung plus Nachträge.
Ein neuerer Grundplan ersetzt offene Änderungen. Angefangene Bauten behalten ihren Platz.

## Kreaturen und Ereignisse

In der Survival-Welt werfen Dorfbewohner Schneebälle zurück, bedanken sich und schlagen Alarm. Der fahrende Händler lässt
mit sich feilschen (schleichen und Rechtsklick) und kennt Gerüchte über Weihnachtsstrukturen. Illager rufen mit dem Horn
Verstärkung und kämpfen als Gruppe, ein einzelner, schwer verletzter Pillager gibt auf und flieht. Dazu kommen Beißpaket,
Keksdieb und Frostling. Beim Wichteln zählt als Geschenk nur, was dicht an der Glocke landet.

Das **Lichterfest** beginnt abends, wenn jemand schleicht und mit 8 Keksen in der Hand auf eine Dorfglocke klickt. Der
**Geschenkeraub** beginnt nur, wenn ihn die Geschichte startet. Beide zählen nur Spieler im Überlebensmodus.

| Befehl (Admins) | Wirkung |
|---|---|
| `/kreatur fest`, `/kreatur raub` `[x y z] [Welt]` | Probe im Dorf mit Glocke, ohne Belohnung, auch im Kreativmodus |
| `/kreatur weiter`, `/kreatur ende` | Bei einer Probe eine Phase weiter, Ereignis ohne Wertung beenden |
| `/kreatur <beisspaket\|keksdieb\|frostling> [Anzahl] [x y z] [Welt]` | Mobs erzeugen |
| `/kreatur status`, `/kreatur weg` | Übersicht, alle freien Kreaturen entfernen |

Alles lässt sich in der `config.yml` unter `kreaturen` einzeln abschalten.

## Dorfbewohner mit eigenem Leben

In der Survival-Welt haben Dorfbewohner einen Namen, ein Wesen, Bedürfnisse, einen Tagesplan, ein Gedächtnis und
Freundschaften. Sie fegen vor der Tür, essen, plaudern, treffen sich mittags an der Glocke und erzählen sich, was sie
erlebt haben. Den größten Teil der Zeit bestimmt weiter Vanilla: Handel, Berufe, Schlaf und Vermehrung bleiben, wie sie sind.

| Wann | Was man sieht |
|---|---|
| Morgens | Strecken vor der Tür, grüßen, zur Arbeit gehen |
| Tagsüber | Je Beruf eigene Arbeit: Felder und Tiere ansehen, angeln, Golem flicken, Medizin bringen, vorlesen, ausliefern |
| Mittags | Gemeinsames Essen an der Glocke |
| Abends | Mit der Laterne nach Hause |
| Kinder | Fangen, Verstecken, jemandem nachlaufen, um einen Keks betteln |
| Regen | Unterstellen, am Feuer aufwärmen |
| Gefahr | Bei einem Monster in der Nähe schlägt jemand Alarm und holt die Kinder. Danach sieht einer nach, ob die Luft rein ist |
| Weihnachten | Haustüren schmücken, geschmückte Orte bestaunen, Plätzchen verteilen. Liegt Schnee, gibt es Schneeballschlachten und Schneemänner. Wer dabei einen Schneeball in der Hand hält, spielt mit |

Es geschieht von selbst und in Ruhe, ein Startbefehl ist nicht nötig. Sie nehmen nichts aus Kisten und verändern keine
Blöcke, nur Türen gehen auf und wieder zu. Laternen an Haustüren und Schneemänner sind reine Anzeige und verschwinden nach ein bis zwei Tagen.

- **Ganz normale Villager bleiben:** eingesperrte, angebundene, in Boot oder Lore, alle, die nach einer Farm aussehen, und
  jeder mit "Vanilla" im Namen (Namensschild). Ein neuer Villager lebt nach etwa einer Minute auf.
- **Nur echtes Spiel zählt:** Was im Kreativmodus, als Zuschauer oder per Befehl passiert, merkt sich niemand, und auch die
  Preise beim Handel ändern sich davon nicht. Stirbt dabei ein Bewohner, trauert keiner, und Admins bekommen einen Knopf zum
  Zurückholen.
- Der Zustand liegt in `plugins/ServerPlugin/bewohner`, eine Datei je Bewohner, und übersteht Neustart und Update.

### Mit ihnen reden

Rechtsklick öffnet ein Gespräch mit Knöpfen und einem Feld für eigene Sätze. Bei Händlern bleibt der normale Rechtsklick der
Handel, mit ihnen redet man schleichend. Die ersten Male steht das über der Schnellleiste. Was sie antworten, kommt aus
ihrem Gedächtnis, ihrer Laune und ihrem Beruf. Ein Sprachmodell braucht es dafür nicht.

Oben stehen Laune und Freundschaft. Darunter siehst du die letzten Sätze, auch die Fragen von den Knöpfen. Unter
„Plaudern …“ findest du Neuigkeiten, Fragen zum Alltag und Witze. Zum Schreiben nimmst du „Sagen“. Wenn du das Fenster
schließt, kannst du am selben Dorftag bei diesem Bewohner weiterlesen, im Fenster stehen die letzten vier Sätze. Der
Verlauf bleibt nur im Arbeitsspeicher, höchstens sechs Einträge pro Gespräch und 512 Gespräche insgesamt. Beim Abmelden,
beim Abschalten und am nächsten Dorftag wird er gelöscht. Er steht weder in einer Datei noch im Log.

Mit einem Schlüssel fürs [Sprachmodell](#sprachmodell) antworten sie auf eigene Sätze auch mit eigenen Worten. **Was man
ihnen sagt, geht dann an Anthropic**, dazu der kurze Gesprächsverlauf, Wesen, Laune und Erinnerungen des Bewohners,
Wetter, Freundschaft, der Gegenstand in deiner Hand und die möglichen Geschäfte. Koordinaten und der übrige Chat bleiben
auf dem Server. Eigene Sätze werden auf 120 Zeichen gekürzt. Die Namen von Spielern, die gerade da sind oder die ein
Bewohner kennt, werden vorher ersetzt, auch Nicks und Abwandlungen wie `xTomx`. Abgelegte Nicks, Spitznamen, richtige
Namen oder Telefonnummern erkennt das Plugin nicht. Sie gehören also nicht ins Gespräch. Wer das alles nicht möchte, schaltet es für sich mit
`/bewohner ki aus` ab und mit `/bewohner ki an` wieder ein.

Das Modell kann zu seiner Antwort ein passendes Angebot aus der Auswahl des Bewohners nennen. Der Knopf dafür steht im
Gespräch neben „Alle Waren ansehen“. Gekauft wird erst mit dem Klick. Was etwas kostet, wer mitkommt und wem verziehen
wird, entscheiden immer die Regeln. Dauert die Antwort länger als sechs Sekunden, ist sie unflätig, verspricht sie
Geschenke oder falsche Preise oder fällt sie aus der Rolle, kommt der Satz aus dem Antwortbuch. Der Wortfilter fängt
viel, aber nicht jede Umschreibung.

- **Freundschaft** wächst durch Helfen, kleine Geschenke, erfüllte Bitten, Handel und Plaudern, an einem Tag aber nur ein
  Stück. Freunde rufen von weitem, bringen manchmal Kekse vorbei und kommen auf Wunsch mit.
- **Schläge und gebrochene Versprechen** sprechen sich herum. Wer sich entschuldigt, dem wird meistens verziehen.
- **Bitten:** etwas bringen, etwas ausrichten, ein verstecktes Kind finden, mitgehen, den Golem reparieren, abends in der
  Nähe bleiben oder Streit schlichten. Drei Spieltage Zeit, die nur laufen, solange man selbst mitspielt. Zurückgeben ist
  jederzeit erlaubt. Als Dank gibt es Kekse, eine Kleinigkeit aus dem Beruf und Taler, höchstens dreimal je Spieltag.
- **Dazustellen** reicht, um beim Singen, bei der Mittagsrunde oder bei der Abendwache mitzumachen.

`/bitten` (Recht `bewohner.reden`, haben alle) zeigt, was man versprochen hat, mit Weg dorthin und Knopf zum Zurückgeben.

### Mit dem Dorf handeln

„Handeln“ öffnet bei Erwachsenen ein Kistenmenü. Oben erfährst du am Symbol des Bewohners, was er dazu sagt, und am
Goldstück, wie viele Taler und Geschäfte dir bleiben. Zeige auf eine Ware, um Preis, Menge und mögliche Hindernisse zu
sehen. Ein Klick schließt das Geschäft zum angezeigten Preis ab, sofern das Angebot noch gilt. Du kannst zurück zum Gespräch
oder bei Händlern zum normalen Smaragdhandel wechseln. Wer keinen Beruf hat, nimmt nur Rohstoffe an.

- **Kaufen:** Fertiges aus dem Beruf, etwa Brote vom Bauern oder Ketten vom Waffenschmied. Ist der Vorrat knapp, kostet es
  mehr, ist reichlich da, weniger. Ist nichts mehr da, gibt es nichts.
- **Abgeben:** Baumstämme, Bruchstein, Feldfrüchte, weiße Wolle und Eisenbarren, paketweise für 1 bis 5 Taler. Je
  dringender das Dorf es braucht, desto mehr. Das zählt in die 120 Taler fürs Verkaufen.
- **Tauschen:** Ware gegen das, was dem Dorf am meisten fehlt, ganz ohne Taler.
- **Freunde** sehen neben der Stammware eine zweite Ware, die der Bewohner jeden Dorftag neu auswählt. Großzügige
  verlangen fünf Prozent weniger, Sparsame fünf Prozent mehr. Freundschaft und einmaliges Feilschen können den Preis
  weiter senken. In ganzen Talern bleibt er zwischen 85 und 105 Prozent des Listenpreises.
- **Für dich besorgt** steht an einer zusätzlichen Ware, nach der du im Gespräch fragst. Mit Sprachmodell kann auch
  die Erzählung vom Hausbau genügen. Jeder Bewohner kann dir einmal pro Dorftag etwas aus seinem Beruf besorgen,
  solange er dir mindestens neutral gegenübersteht. Das Angebot bleibt bis zum Tagesende, solange der Vorrat reicht.
  Wer sich mit jemandem verfeindet hat, bekommt bei ihm nichts.
- Pro Spieler und Dorf sind vier Geschäfte am Dorftag möglich. Nach höchstens 20 Minuten geht es weiter. Kinder
  handeln nicht, und im Kreativmodus gibt es keinen Handel.

Was das Dorf auf Lager hat, schätzt das Plugin aus den Berufen der Bewohner. Gekauftes trägt den Vermerk "Aus dem Dorf" und
lässt sich nicht wieder verkaufen.

Alle Sätze stehen in `src/main/resources/bewohner/antworten.txt`, dort ist auch erklärt, wie man neue schreibt.

### Verwalten

| Befehl (Recht `bewohner.admin`) | Wirkung |
|---|---|
| `/bewohner info [Name]` | Angesehener Bewohner: Zustand, Ziel und warum. Ohne Ziel eine Übersicht mit Rechenzeit |
| `/bewohner liste` | Alle Bewohner mit Ort und Tätigkeit |
| `/bewohner an`, `/bewohner aus` | Schaltet im Betrieb um, die Einstellung bleibt gespeichert |
| `/bewohner tu <Handlung> [Name]` | Führt eine Handlung vor |
| `/bewohner holen [Name]` | Bringt alle zurück, die per Befehl oder im Kreativmodus starben. Mit Namen auch jemanden, der im Spiel gestorben ist, 30 Tage lang |
| `/bewohner zeit` | Dorfzeit folgt `/tick sprint`, nur zum Testen |
| `/bewohner steckbrief [Name]` | Wesen, Lage, Ziel, Erinnerungen und Beziehungen in kurzen Sätzen |
| `/bewohner auftrag <Name>: <Schritt> ; <Schritt>` | Gibt einen Auftrag. Ohne alles weitere: alle Schritte, Bedingungen und Ziele |
| `/bewohner leitung [Ziel]` | Lässt eine Gruppe ein Ziel verfolgen oder zeigt laufende Leitungen |
| `/bewohner beispiel [Name]` | Fertige Szenen: Besuch, Suchtrupp, Aufführung, Wache, Verstecken |
| `/bewohner beenden [Auftrag]`, `/bewohner marke <Name>` | Bricht Aufträge ab, setzt eine Marke, auf die jemand wartet |
| `/bewohner sag <Name> <Text>` | Lässt einen Bewohner etwas sagen, mit "(Probe)" davor |

**Aufträge** gibt es zum Ausprobieren per Befehl. Ein Bewohner sucht sich seinen Weg selbst, öffnet Türen und schließt
sie wieder, wartet auf Nachzügler und geht danach heim. Handel, Schlaf und Gefahr gehen vor, dann macht er weiter.
Nachts geht er schlafen, wenn kein Spieler bei ihm ist, halb verletzt hört er auf, und nach 30 Minuten ist Schluss. Was
ihm gefährlich, zu weit oder mit jemandem zuwider ist, lehnt er mit Begründung ab. Fällt in einer Gruppe jemand aus,
springt der Nächste auf der Liste ein. In der Sprechblase steht "(Probe)", und niemand merkt sich etwas davon. Ein
Neustart oder Neuladen beendet laufende Aufträge.

```
/bewohner auftrag berta: geh spieler ; warte | bis angesprochen | höchstens 60 | sonst ende ; sag Da bist du ja!
/bewohner auftrag bote=berta,otto: geh zuhause ; melde da // wache?=kuno: warte | bis marke da ; geste nicken
```

Einstellungen in der `config.yml` unter `bewohner`:

| Einstellung | Bedeutung |
|---|---|
| `aktiv` | Alles an oder aus, im Betrieb auch mit `/bewohner an` und `/bewohner aus` |
| `reichweite` | So nah in Blöcken muss ein Spieler sein, damit sie voll aktiv sind (16 bis 96) |
| `hoechstens` | So viele sind höchstens zugleich aktiv. Kleiner stellen, falls der Server zu viel zu tun hat |
| `alltag` | Handlungen von allein. Aufträge, Gespräche und Gedächtnis gehen auch ohne |
| `bitten` | Kleine Bitten an Spieler mit Lohn |
| `besuche` | Von sich aus grüßen, Freunden etwas bringen, harmlose Späße |
| `deko` | Laternen an Türen und Schneemänner, reine Anzeige |

### Eine Gruppe leiten lassen

Als Admin im Spiel gibst du mit `/bewohner leitung` ein Ziel in höchstens 300 Zeichen vor. Sonnet verteilt die Rollen,
nennt Ersatz und erfährt, wie es der Gruppe ergeht. Bei einer vereinbarten Marke, einem Ausfall oder am Ende der Gruppe
kann es die Rollen neu verteilen, den Erfolg melden oder aufgeben.

```
/bewohner leitung Drei von euch suchen mit mir den Schlitten im Nordosten. Einer hält Wache und ruft uns bei Dunkelheit zurück.
/bewohner leitung Zwei begleiten mich zum Dorf. Einer geht vor, der andere wartet auf Nachzügler. Kommt am Ende zu mir zurück.
```

Das ist eine Probe. Eine Suche spielt das Absuchen der Gegend vor. Tragen ist nur zu sehen. Angreifen, Sammeln und Bauen
sind gesperrt. Pro Leitung gelten acht Figuren, fünf Runden und zwanzig Minuten. Zwischen Runden liegen mindestens zehn
Sekunden. Zwei Leitungen können gleichzeitig laufen, eine je Spieler. `/bewohner leitung` zeigt die Kennungen,
`/bewohner beenden l1` beendet eine Leitung und `/bewohner beenden` alle Leitungen und Aufträge. Ausloggen,
Kartenwechsel und Umschalten der KI beenden laufende Leitungen ebenfalls.

An Anthropic gehen das maskierte Ziel, die Lage mit Entfernungen und Richtungen und ein kurzer Verlauf.
`/ki leitung an|aus` schaltet die Leitung um, `/ki` zeigt den Verbrauch. Unter `ki.leitung` gelten auch bei alten
Konfigurationen `aktiv: true`, `modell: sonnet` und `hoechstens-dollar: 1.0` je Tag über alle Karten.
Das Konto liegt in `ki-leitung.json`. Über MCP startet `lead_group` mit `player` und `goal` eine Leitung.
`get_group_runs` zeigt laufende und die letzten fünf beendeten Leitungen mit Rollen und Rückmeldungen.

## Rauchen

Tagsüber machen erwachsene Dorfbewohner in der Survival-Welt ab und zu eine Raucherpause, allein oder zu zweit, mit einem
Spruch dazu. Welche der vier Figuren jemand ist, hängt am Beruf. Schaden, Gegner, Überfälle, Regen, Schlafenszeit oder ein
Klick beenden sie sofort, handeln geht also immer. Spieler
drehen sich Zigaretten aus Papier und Laub oder bauen eine Schachtel (3 Papier, 3 Laub, dann Papier, Wolle, Papier).
Anzünden geht mit Feuerzeug in der Tasche, Fackel, Lagerfeuer oder bei jemandem, der schon raucht. Rechtsklick halten
zieht, Schleichen macht Rauchringe. Vorteile gibt es keine, zu viele hintereinander machen schwindlig.

Das freiwillige Ressourcenpaket bringt die Stimmen der rauchenden Dorfbewohner, einen Winterhimmel und eigene Bilder
für Fundstücke, Glühwein, Kakao, Zigaretten und Schachteln. Wer es ablehnt, behält das gewohnte Aussehen, sieht
Sprechblasen und hört Dorfbewohner-Laute. Die Adresse steht in der `config.yml` unter `rauchen.stimmenpaket`.

Wer das frühere Stimmenpaket abgelehnt oder den Ton ausgeschaltet hat, bekommt das erweiterte Paket beim Beitreten
einmal angeboten. Der Ton bleibt aus. Nach einer Ablehnung lässt sich das Paket mit `/rauchen ton` erneut anfordern.
Wer nur die Stimmen ausschaltet, behält die Texturen auch beim nächsten Beitritt.

| Befehl | Wirkung |
|---|---|
| `/rauchen ton` | Stimmen für dich ein- oder ausschalten oder das fehlende Paket anfordern |
| `/rauchen` | Schachtel Zigaretten (Admins, auch alle folgenden) |
| `/rauchen pause`, `/rauchen allein` | Dorfbewohner in der Nähe zur Pause schicken, wenn möglich zu zweit, oder nur einen |
| `/rauchen mit` | Einer stellt sich mit seiner Zigarette zu dir |
| `/rauchen ende` | Alle Pausen beenden |

Häufigkeit und Abschalten stehen in der `config.yml` unter `rauchen`. Die Sprüche stehen in
`src/main/resources/rauchen/sprueche.csv`, Stimmen und Texturen mit [Anleitung](ressourcenpaket/ANLEITUNG.md) in `ressourcenpaket/`.

## Räume, über die niemand spricht

In wenigen größeren Häusern gibt es ein Hinterzimmer oder einen Keller, den die Bewohner nicht erwähnen. Was sie dort an manchen
Abenden treiben, findet man am besten selbst heraus. Zu holen gibt es dort nichts.

| Befehl (Admins) | Wirkung |
|---|---|
| `/haus sofort raureifhafen gasthaus 4 4 pokerraum` | Ein Haus mit so einem Raum bauen, das Wort `pokerraum` geht auch bei `/haus bau` |
| `/pokern wo` | Bekannte Räume in der Nähe |
| `/pokern start` | Die Bewohner gleich zusammenrufen, nicht erst am Abend |
| `/pokern ende` | Alle Runden beenden |

Häufigkeit und Abschalten stehen in der `config.yml` unter `pokern`, die Sprüche in `src/main/resources/pokern/sprueche.csv`.

## Roulette

Ein großer Tisch (12 x 4 Blöcke) mit Kessel und Setzfeld, an dem beliebig viele gleichzeitig spielen. `/roulette` legt ihn als
Gegenstand ins Inventar. In der Hand zeigt ein Umriss, wo er hinkommt, Rechtsklick stellt ihn auf: Der Bautrupp wirft die
Platten, dann klappen Felder und Kessel aus. Beim Abbauen klappt alles wieder ein, der Boden sieht danach aus wie vorher
und der Tisch liegt wieder im Inventar. Jeder darf einen Tisch je Welt haben, Admins beliebig viele.

| Am Tisch | Zweck |
| - | - |
| Rechtsklick auf ein Feld | Setzen. Auf einer Linie oder Ecke gilt der Einsatz für alle Zahlen, die sie berührt |
| Linksklick auf ein Feld | Eigenen Einsatz zurücknehmen |
| F, Schleichen + F | Größerer oder kleinerer Chip: 1, 5, 10, 25, 100 |
| Rechtsklick auf den Kessel | Fertig gesetzt. Sind es alle, rollt die Kugel sofort, sonst 25 Sekunden nach dem ersten Einsatz |
| Schleichen + Rechtsklick | Menü: Chips, letzte Zahlen, noch einmal dasselbe, Regeln, abbauen |

| Befehl | Zweck |
| - | - |
| `/roulette` | Tisch ins Inventar |
| `/roulette wo` | Den nächsten Tisch finden |
| `/roulette abbauen` | Den eigenen Tisch in der Nähe abbauen, Admins jeden |
| `/roulette regeln` | Regeln und Quoten |

Gespielt wird um Weihnachtstaler, mit einer Null und den echten Quoten: Auf Dauer behält die Bank 2,7 %. Höchstens 200 Taler je
Runde, auf einer einzelnen Zahl 50. In der Kreativwelt und im Kreativmodus geht es um Spielgeld. Geht der Server mitten in
einer Runde aus, kommen die Einsätze zurück. Die Tische stehen in `roulette.yml`.

## Survival, Kreativ und Punkte

| Befehl | Zweck |
| - | - |
| `/survival` | In die Survival-Welt samt Nether und Ende. Das ist die Hauptwelt des Servers, nach dem Umzug die Insel |
| `/creativ` | In die Kreativwelt |
| `/time night`, `/time day` | Nacht oder Tag, in der Kreativwelt für alle, in Survival nur für Admins |
| `/check` | Menü mit den eigenen Punkten: Linksklick teleportiert, Rechtsklick löscht |
| `/check <Name>` | Punkt mit diesem Namen setzen. Gibt es ihn schon, geht es direkt dorthin |

Beim ersten Start mit dieser Version kopiert das Plugin die Oberwelt nach `kreativ`, im Hintergrund. Danach verändern
sich beide unabhängig. Es muss so viel Platz frei sein, wie die Karte groß ist, plus 1 GB. Inventar, Endertruhe, Level,
Leben, Bett und Position sind je Modus getrennt und liegen in `plugins/ServerPlugin/modus-inventare`. Getauscht wird
bei jedem Weltwechsel, auch über `/tpa` oder `/check`. In der Kreativwelt sind Portale abgeschaltet.

Schneeballschlacht, Schlittenrennen und Rentierreiten gibt es nur in der Kreativwelt.

## Die Insel

Eine fertige Karte, die Survival übernehmen kann. Die alte Welt bleibt dabei unberührt liegen, zurück geht es jederzeit.
Alles läuft über `/insel` (Admins, `insel.verwalten`), ohne weitere Angabe sagt der Befehl den Stand und was noch fehlt.

1. **`/insel vorbereiten`:** lädt die Karte aus [minecraft-insel-karte](https://github.com/TimGrunert/minecraft-insel-karte) (1,9 GB), prüft sie
   und packt sie aus, alles im Hintergrund. Nach einem Abbruch geht es an derselben Stelle weiter. `/insel abbrechen` hält es an.
2. Kommt der Server nicht an GitHub heran, geht es auch von Hand: `insel.zip` nach `plugins/ServerPlugin/karten/download/insel.zip` legen, dann
   Schritt 1. Nach dem Auspacken wird sie gelöscht.
3. **Neustart**, falls `/insel` es sagt, siehe unten bei Klima.
4. **`/insel ansehen`:** als Zuschauer darüber schweben, noch einmal bringt zurück.
5. **`/insel umziehen`:** zeigt, was passiert, erst `/insel umziehen ja` macht es. Alle ziehen sofort um, wer gerade nicht da ist,
   beim nächsten Beitritt. Danach entsteht im Hintergrund die Kreativwelt neu, als Kopie der Insel.
6. **`/insel zurueck`:** genauso zurück in die alte Welt.

Adresse, Prüfsumme und Größe der Karte stehen in `src/main/resources/insel.properties`. Sind sie leer, kennt diese Fassung noch keine Karte,
dann sagt `/insel` das und ändert nichts. Auf dem Server braucht es vorher mindestens 6,5 GB, besser 8: für die Zip
(1,9 GB, wird nach dem Auspacken gelöscht), die ausgepackte Karte (2,7 GB), ihre Kopie für die Kreativwelt (noch einmal 2,7 GB) und
1 GB Reserve. Reicht es nicht, sagen `/insel vorbereiten` und `/insel umziehen`, wie viel fehlt, und ändern nichts.

Vor dem Umzug den Server sichern. Bleibt er genau beim Umziehen stehen, beendet der nächste Start den Umzug: Was wohin gehört, steht
so lange in `plugins/ServerPlugin/karten/umzug.txt`. Lässt er sich nicht beenden, fährt der Server herunter und nennt den Grund im Log.

Auf der Insel fängt alles bei null an: Inventar, Endertruhe, Level, Fortschritte, Taler, Entdeckungen, Punkte, Häuser, Bewohner mit
ihrem Gedächtnis, Förster, Weihnachtsmarkt und Kreativwelt. Der Stand der anderen Karte liegt so lange in
`plugins/ServerPlugin/karten` und kommt beim Zurückziehen genauso wieder. Gemeinsam bleiben Einstellungen, Nick und Skin, Rennrekorde,
eigene Weihnachtsstrukturen und der Verbrauch des Sprachmodells. Nether und Ende gibt es nur einmal. Nach dem Umzug sind sie zu,
`/insel nether auf` und `/insel ende auf` öffnen sie.

## Klima der Insel

Die Insel hat eigene Klimagebiete (Schwarzes Land, Moor, Hochwald und andere) mit eigenen Farben für Himmel, Nebel, Wasser und
Laub. Der Server kann sie nur beim Hochfahren lernen. Das Plugin legt sie deshalb bei jedem Start als Datenpaket
`inselklima` in den Ordner `datapacks` der Hauptwelt, niemand muss etwas hochladen. Sie gelten ab dem Start danach. Kommt die
Insel, bevor der Server sie kennt, sagt `/insel`, dass ein Neustart fehlt, und lässt niemanden auf die Karte.

Nach einem Versionswechsel von Minecraft passt das alte Paket nicht mehr. Der Server startet dann ohne die Gebiete, das Plugin
schreibt das Paket neu und startet ihn sofort noch einmal, bevor die Insel geladen wird. Ohne Startskript geht er dabei aus
und muss vom Anbieter oder von Hand wieder gestartet werden. Den Ordner nicht löschen und das
Plugin nicht entfernen, solange die Insel gespielt wird: Ohne Paket macht das Spiel aus allen Gebieten Ebenen.

## Gebiete der Insel

Die Insel wird in Etappen freigegeben. Ein Gebiet ist **offen** (alles normal), **gesperrt** (durchreisen und ansehen ja,
verändern nein) oder **Baustelle** (niemand hinein). In einem gesperrten Gebiet bleiben Blöcke, Kisten, Bilder und Tiere,
wie sie sind, damit sich dort noch Kartenstücke austauschen lassen. Boote dürfen mit und kommen beim Aussteigen zurück ins
Inventar, ein abgestelltes auch, sobald sein Besitzer weggeht. Wer dort stirbt, findet seine Sachen am nächsten Punkt der
Grenze, sie warten beliebig lange nur auf ihn. Wird ein Gebiet zur Baustelle, stehen Spieler und ihre Tiere danach am Rand.

| Befehl (Admins, `gebiet.verwalten`) | Zweck |
| - | - |
| `/gebiet` | Alle Gebiete mit Etappe und Zustand |
| `/gebiet oeffnen <Gebiet>` oder `etappe-2` | Vorschau, dann mit Klick oder `ja` am Ende öffnen. Gilt sofort, mit kleiner Feier für alle |
| `/gebiet sperren <Gebiet>`, `/gebiet baustelle <Gebiet>` | Wieder zumachen. Die Vorschau warnt, wenn dort schon jemand gebaut hat |
| `/gebiet bauen` | Selbst auch in gesperrten Gebieten und Baustellen bauen, bis zum Abmelden |

Auch wer Häuser, Weihnachtsbauten oder den Weihnachtsmarkt bauen lässt, kommt damit nicht in gesperrte Gebiete.

Die Gebiete stehen in `gebiete.json` im Kartenpaket, gelesen von `RegionMap`, der jetzige Zustand in
`plugins/ServerPlugin/gebiete-stand.json`. Ohne `gebiete.json`, in der alten Welt, in Kreativ und in den Spielen ist alles
offen. Ist sie kaputt, gilt ihre letzte gute Fassung weiter (`gebiete-letzte.json` im selben Ordner). Gibt es noch keine,
ist alles offen. Den Grund sehen Admins beim Beitritt und bei `/gebiet`, er steht auch im Log.

## Effekte und Shows

`/effekt` öffnet das Menü. Jede Show startet vor dir in Blickrichtung. Die Welt bleibt dabei unverändert, auch die
Schneedecke von `/effekt kanone` ist nur Schein und verschwindet am Ende wieder. Echten Schnee machen die
[Schneekanonen zum Aufstellen](#schneekanonen-zum-aufstellen).

| Befehl | Zweck |
| - | - |
| `/effekt kanone` | Schwenkende Schneekanone, die alles beschneit |
| `/effekt drohnen [Text]` | Drohnenshow, am Ende mit eigenem Text (höchstens 12 Zeichen, `<3` wird ein Herz) |
| `/effekt feuerwerk` | Feuerwerksshow mit Schneeflocken, Sternen, Herz und Finale |
| `/effekt silvester` | Countdown aus Drohnen, dann Jahreszahl und Feuerwerk. Null ist gut 14 Sekunden nach dem Start |
| `/effekt drache`, `wirbel`, `polarlicht`, `fontaenen` | Eisdrache, Schneewirbel, Polarlicht, tanzende Schneefontänen |
| `/effekt bazooka` | Schneebazooka für die Hand, Rechtsklick schießt |
| `/effekt kugelbombe` | Kugelbombe für die Hand: Rechtsklick legt sie hin, sie zählt von 10 herunter und geht als Riesenfeuerwerk hoch, auch im Haus. Bis zu 20 Shows und Bomben pro Spieler gleichzeitig. Kaputt geht nichts |
| `/effekt zuender` | Zünder: Rechtsklick startet die Show, Schleichen + Rechtsklick wechselt sie |
| `/effekt fluegel` | Schneeflügel an oder aus |
| `/effekt stop` | Eigene Shows beenden, Admins beenden alle |

Die Shows gehen auch in Befehlsblöcken, also per Knopf oder Redstone. Sie starten dann über dem Block in die Richtung,
in die er zeigt. Eine neue Show braucht eine Klasse in `effekte/` und eine Zeile in `Show.java`.

### Schneekanonen zum Aufstellen

`/schneekanone` legt eine Kanone ins Inventar. Damit lassen sich beliebig viele aufstellen, sie blasen in Blickrichtung.

| Aktion | Zweck |
| - | - |
| Rechtsklick auf den Boden | Kanone aufstellen, sie läuft sofort |
| Rechtsklick auf die Kanone | An und aus |
| Schleichen + Rechtsklick auf die Kanone | Zu dir drehen |
| Schleichen + Linksklick auf die Kanone | Abbauen, fremde nur als Admin |
| `/schneekanone an`, `aus` | Alle eigenen in der Nähe schalten, als Admin alle |

Der Schnee ist echt und bleibt liegen. Er türmt sich gut 12 Blöcke vor der Kanone zu Haufen bis dreieinhalb Blöcke hoch.
Er fällt nur ins Freie, ersetzt außer Gras nichts und lässt Wege, Felder, Türen und alle, die dort stehen, frei. In
gesperrte Gebiete schneit es nicht. Ohne Spieler im Umkreis von 96 Blöcken ruht eine Kanone.

## Skifahren

`/ski` zieht dir Skier an oder legt sie ins Inventar. Sie sitzen auf dem Platz der Schuhe, ausziehen heißt abschnallen.

| Taste | Zweck |
| - | - |
| W | Anschieben, in der Ebene schneller als Sprinten, bergauf langsam |
| Maus, A und D | Lenken. Enge Kurven kosten Tempo |
| Sprinten | Schusshocke: weniger Luftwiderstand, also schneller bergab |
| S | Bremsen |
| Leertaste | Springen, auf einer Schanze geht es weiter |

Bergab geht es von allein, je steiler, desto schneller. Auf Schnee und Eis gleiten die Skier, anderer Boden bremst
kräftig. Sprünge in den Schnee bis etwa 12 Blöcke tief tun nicht weh. In Wasser, beim Fliegen und in Spielen ruhen sie. Wer
unterwegs einen Befehl eingibt, hält kurz an.

## KI-Zugang (MCP)

Das Plugin enthält einen MCP-Server. Darüber kann eine KI wie Claude live auf den Minecraft-Server zugreifen.
Ohne `MCP_TOKEN` ist er aus.

| Werkzeug | Zweck |
| - | - |
| `server_status` | Version, TPS, Speicher, Welten, Plugins, wer online ist |
| `get_player` | Position, Leben, Effekte und Inventar eines Spielers |
| `get_events` | Chat, Beitritte, Tode, Fortschritte, auch live mitlesen |
| `get_foresters` | Försterstellen, wartende Stümpfe, gepflanzte Bäume |
| `read_log` | Server-Log, IP-Adressen ausgeblendet |
| `read_area` | Blöcke in einem Bereich lesen |
| `get_regions` | Gebiete der Insel mit Zustand, wer dort gebaut hat und wer dort ist |
| `set_region` | Gebiet oder Etappe öffnen, sperren oder zur Baustelle machen, ohne `confirm` nur Vorschau |
| `lead_group` | Eine Leitung für einen angemeldeten Admin starten, nur mit Schreibzugriff |
| `get_group_runs` | Laufende und zuletzt beendete Leitungen mit Runden, Rollen und Rückmeldungen |
| `get_settlements` | Wachsende Orte mit Rang, Leuten, Baustellen und Wachstum in Prozent |
| `get_settlement_plan` | Lage und offene Vorhaben eines Orts |
| `change_settlement_plan` | Bis zu zwei geprüfte Änderungen mit Grund, nur mit Schreibzugriff |
| `set_settlement_growth` | Wie schnell ein Ort wächst, 0 bis 300 Prozent, mit Grund fürs Protokoll |
| `send_message` | In den Chat schreiben, als `[KI Tom]` |
| `run_command` | Befehle mit Konsolenrechten ausführen |
| `set_forester_post`, `remove_forester_post` | Försterstelle setzen oder aufheben |

### Einrichten in Coolify

1. Für jede Person einen eigenen Schlüssel erzeugen: `openssl rand -hex 32`
2. Beim Minecraft-Service die Umgebungsvariable `MCP_TOKEN` setzen, mit Namen und Komma getrennt:
   `Tom:SCHLUESSEL1,Anna:SCHLUESSEL2`. Ein einzelner Schlüssel ohne Namen geht auch. Bei Docker Compose muss
   die Variable auch unter `environment` stehen: `MCP_TOKEN: '${MCP_TOKEN}'`
3. Dem Service eine Domain mit Port 8765 geben, z. B. `https://mcp.example.de:8765`. Coolify leitet dann
   `https://mcp.example.de` mit TLS an Port 8765 im Container weiter. Den Port nicht unter `ports` freigeben, sonst
   ist der Zugang unverschlüsselt erreichbar
4. Service neu starten. Im Log steht dann `MCP-Zugang läuft auf 0.0.0.0:8765/mcp für KI Tom, KI Anna`

### Verbinden

Mehrere Agenten können gleichzeitig verbunden sein, jede Person nimmt ihren eigenen Schlüssel.

Claude Code:

    claude mcp add --transport http minecraft https://mcp.example.de/mcp --header "Authorization: Bearer DEIN_TOKEN"

Claude im Web oder in der App: eigenen Connector mit der Adresse `https://mcp.example.de/mcp` hinzufügen, als
Anmeldung „API key“ mit „Authorization: Bearer“ wählen und den Schlüssel eintragen.

### Sicherheit

- Wer den Schlüssel hat, steuert den Server fast wie an der Konsole. Alle Schlüssel haben dieselben Rechte. Nie ins
  Repo oder in den Chat schreiben. Zum Sperren einer Person ihren Eintrag aus `MCP_TOKEN` löschen und neu starten
- `op`, `deop`, `stop`, `restart` und `reload` sind gesperrt, die Liste steht in `plugins/ServerPlugin/config.yml`
- `MCP_READ_ONLY=true` lässt die KI nur lesen
- Spieler können im Chat versuchen, der KI Anweisungen zu geben. Befehle deshalb in Claude einzeln bestätigen lassen
- Jeder ausgeführte Befehl steht mit dem Namen aus `MCP_TOKEN` im Server-Log
- Befehle wirken sofort. Vor größeren Umbauten die Welt sichern

## Sprachmodell

Ohne Schlüssel reden Dorfbewohner mit ihrem Antwortbuch. Mit Schlüssel kosten Stadtplanung, Gruppenleitung und
die folgenden Anfragen Geld.

- **Fragen von Admins** mit `/ki frag <Text>`. Was genau, steht unter jeder Antwort. `/ki neu` beginnt ein neues Gespräch.
- **Freie Antworten von Dorfbewohnern.** Schluss ist am Tag bei 80 je Spieler, 300 insgesamt oder 0,25 US-Dollar, danach
  antwortet das Antwortbuch. Die Grenzen stehen in `config.yml` unter `ki.gespraeche`. `/ki` zeigt den Verbrauch und wie viele
  Antworten warum verworfen wurden, aber nie den Text. Abschalten lassen sie sich mit `/ki gespräche aus`. Nach drei Fehlern
  hintereinander ist fünf Minuten Pause, nach einem abgelehnten Schlüssel, bis ein Admin sie wieder einschaltet.

1. In der [Claude Console](https://platform.claude.com/) einen API-Schlüssel nur für den Server anlegen, am besten in
   einem eigenen Workspace mit niedrigem Ausgabenlimit
2. Beim Minecraft-Service in Coolify die Umgebungsvariable `ANTHROPIC_API_KEY` setzen. Bei Docker Compose muss sie auch
   unter `environment` stehen: `ANTHROPIC_API_KEY: '${ANTHROPIC_API_KEY}'`
3. Service neu starten. Im Log und für Admins bei `/ki` steht dann `Schlüssel gefunden`. Ob Claude ihn annimmt,
   zeigt `/ki frag Hallo`

Beim ersten Start mit dieser Version lädt der Server einmalig die Bibliothek von Anthropic (etwa 60 MB) nach `libraries/`.

Das Modell wählen Admins im Spiel mit `/ki modell <haiku|sonnet|opus>`, das gilt sofort und bleibt nach einem Neustart.
Voreinstellung ist `haiku`. Neue Modelle und die Voreinstellung stehen im Code in `ki/AiModel`.

Der Schlüssel gehört nie in `config.yml`, ins Repo oder in den Chat. Das Plugin zeigt und loggt ihn nie.

## Versionen

Server und Plugin laufen auf Paper 26.3. Bei einem Versionswechsel drei Stellen anpassen:
`MINECRAFT_VERSION` in Coolify, `mcVersion` in `build.gradle.kts` und `api-version` in `plugin.yml`.
