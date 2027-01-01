# Stimmen für die Raucherpause

Alle Python-Befehle laufen hier im Ordner `ressourcenpaket`. Du brauchst Python 3, ffmpeg und ffprobe.
Für die künstlichen Stimmen brauchst du auch NumPy und SciPy.

## Texte

In `../src/main/resources/rauchen/sprueche.csv` steht der Text für die Sprechblase.
Zu jeder Kennung gehört eine Zeile in `aussprache.csv`. Schreibe dort nach Gehör.
`[pause 0.5]` setzt eine halbe Sekunde Pause. Dazu kommen `[zieht]`, `[pustet]`, `[seufzt]` und `[hustet]`.
Zum Husten gehört `*hust*` an derselben Stelle in der Sprechblase.

## Rohaufnahmen rechnen

Wenn du die WAV-Dateien schon hast, gehe gleich zum Schnitt.
Sonst brauchst du qwentts.cpp und die beiden Modelldateien. Passe die Pfade an.

    python3 sprechen.py --bibliothek bau/libqwen.so \
      --talker modelle/qwen-talker-1.7b-base-Q4_K_M.gguf \
      --codec modelle/qwen-tokenizer-12hz-Q8_0.gguf \
      --roh ../build/roh

`sprechen.py` liest die vier FLAC-Vorlagen mit ffmpeg und lässt Qwen3-TTS Base den Text ohne Marken sprechen.
Für jeden Spruch entsteht eine Datei wie `g_holz.wav` mit 24 kHz, mono, 16 Bit.
Vorhandene Dateien bleiben erhalten. Entferne die alte WAV, wenn sich der gesprochene Text ändert.
Für einzelne Sprüche hänge die Kennungen an den Befehl an.

## Schnitt

    python3 stimmen.py --roh ../build/roh
    python3 stimmen.py --roh ../build/roh g_holz taxi2

Der erste Befehl baut alle Klänge, der zweite nur zwei. Eigene Aufnahmen gehen vor.
Für die übrigen Sprüche muss im angegebenen Ordner je eine WAV liegen.
`klang.py` setzt Pausen und Geräusche ein und gibt jeder Stimme ihren Handyklang.
Fehlt für eine Marke eine Lücke, höre dir den Spruch an und rechne ihn bei Bedarf neu.

`stimmen.py` gleicht die Lautheit an und schreibt die OGG-Dateien und `sounds.json` unter `paket/`.
In `../src/main/resources/rauchen/stimmen.csv` stehen die Zeiten für Nicken und Husten.
Ein fertiger Klang darf höchstens 12 Sekunden dauern. Zu lange Sprüche werden gemeldet und nicht abgeschnitten.

## Eigene Aufnahmen

Nimm den Spruch in einem ruhigen Raum auf. Sprich aus einer Handbreit Abstand und huste an der markierten Stelle.
Lege die Datei mit der Kennung als Namen in `eigene/`, etwa `eigene/g_holz.m4a`.
Auch MP3, WAV, OGG und Opus gehen. Verwende nur Aufnahmen mit Zustimmung der Sprecher. Das Paket ist öffentlich.

    python3 stimmen.py --eigene

Der Befehl schneidet Stille am Rand ab und gleicht die Lautheit an. Die anderen Klänge bleiben erhalten.
Für die künstliche Stimme entferne die eigene Aufnahme und baue den Spruch mit `--roh` neu.

## Paket prüfen

Erst wenn alle Klänge da sind, im Stammordner `./gradlew ressourcenpaket build` ausführen.
Das packt `Raucherpause.zip`, prüft die Klänge und schreibt die Prüfsumme in die Jar.
Spieler brauchen die Zip, die zur Jar passt.
