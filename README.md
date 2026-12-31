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

## Weihnachtstaler

Jeder hat ein Konto mit Weihnachtstalern, zum Start sind 100 drauf. Es gibt keine Münzen, also geht beim Tod nichts
verloren. Taler braucht man nur für Spaß, nie zum Überleben.

| Befehl | Zweck |
| - | - |
| `/taler` | Konto öffnen, auch `/geld` und `/konto`. Alles Weitere geht auch dort im Menü |
| `/taler verkaufen` | Rohstoffe und Weihnachtliches verkaufen |
| `/laden` | Baupläne, Schmuck und Geschenke kaufen, auch `/ausgeben` |
| `/taler senden <Spieler> <Betrag>` | Taler verschicken, auch an Leute, die offline sind |
| `/taler verlauf` | Die letzten 20 Buchungen |
| `/taler geben <Spieler> <Betrag>`, `/taler setzen <Spieler> <Betrag>` | Konto ändern (Admins, `geld.verwalten`) |

Im Kreativmodus ruht das Konto: ansehen geht, kaufen, verkaufen, senden und verdienen nicht. Verkaufen, Entdecken,
Geschenke und gekaufte Baupläne gibt es nur in der Survival-Welt (`survival-welt` in der `config.yml`).

### Taler verdienen

| Womit | Wie viel | Höchstens am Tag |
| - | - | - |
| Spiele (`/spiel`) zu Ende spielen | 10, für die ersten drei Plätze 10, 6 oder 3 dazu. Allein 5, bei Abbruch nichts | 150 |
| Verkaufen | Je nach Ware, auf dem Weihnachtsmarkt 10 % mehr | 120 |
| Entdecken | Je Sorte Bauwerk 15, je Sorte Fundstück 10, für jeden Spieler einmal | 90 |
| Tagesgruß | 10 für jeden Tag, an dem man da ist | 10 |

Zum Verkaufen im eigenen Inventar anklicken, was weg soll, der Preis steht sofort da. Wer am selben Tag viel von einer
Sache verkauft, bekommt weniger. Fundstücke, Gekauftes, Beschriftetes, Verzaubertes und Gefülltes werden nicht angekauft.

Ankaufspreise stehen in `geld/PriceList`, Tagesgrenzen in `geld/Source`. `ResaleTest` und `MarketResaleTest` rechnen
nach, dass sich Kaufen und wieder Verkaufen nie lohnt, auch nicht nach dem Umwandeln.

### Am Weihnachtsmarkt

- Rechtsklick auf einen Verkäufer nennt Preis und Ausrede, ein zweiter Klick binnen 5 Sekunden kauft. Der Preis steht
  auch vorn am Tresen
- Preise schwanken über den Tag, steigen bei Andrang und fallen wieder. Eine Bude nimmt heute Standmiete, welche, steht
  auf den Tafeln vor dem Baum. Alle Aufschläge zusammen machen höchstens 30 Prozent aus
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
  wird nur, wo auch acht Blöcke ringsum nichts Gebautes steht. Die Kisten sind leer
- **Schmuck**: Banner, Lichterkette, Adventskranz und der eigene Kopf
- **Geschenk verschicken**: verpackt den Gegenstand in der Hand, mit Nachricht. Es kommt an, sobald der andere da ist
  und Platz im Inventar hat
- **Feuerwerk**, **Schneefall** (nur Flocken, das Wetter bleibt) und eine **Durchsage** des Marktschreiers

Die Preise der Baupläne rechnet `ShopRules` aus der Größe aus, alle anderen stehen in `Fun`, `GiftPost` und
`Decoration`.

### Dateien

In `plugins/ServerPlugin/`: Konten in `taler.tsv`, bezahlte Pläne in `weihnachten/gekaufte-bauplaene.txt`, Geschenke
unterwegs in `geschenke/`. Nur bearbeiten, wenn der Server aus ist.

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

## KI-Zugang (MCP)

Das Plugin enthält einen MCP-Server. Darüber kann eine KI wie Claude live auf den Minecraft-Server zugreifen.
Ohne `MCP_TOKEN` ist er aus.

| Werkzeug | Zweck |
| - | - |
| `server_status` | Version, TPS, Speicher, Welten, Plugins, wer online ist |
| `get_player` | Position, Leben, Effekte und Inventar eines Spielers |
| `get_events` | Chat, Beitritte, Tode, Fortschritte, auch live mitlesen |
| `read_log` | Server-Log, IP-Adressen ausgeblendet |
| `read_area` | Blöcke in einem Bereich lesen |
| `send_message` | In den Chat schreiben, als `[KI Tom]` |
| `run_command` | Befehle mit Konsolenrechten ausführen |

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

## Versionen

Server und Plugin laufen auf Paper 26.3. Bei einem Versionswechsel drei Stellen anpassen:
`MINECRAFT_VERSION` in Coolify, `mcVersion` in `build.gradle.kts` und `api-version` in `plugin.yml`.
