# Stimmen für die Raucherpause

Die Sprüche stehen in `../src/main/resources/rauchen/sprueche.csv`, vorne die Kennung, zum Beispiel `g_keller`.

## Eigene Aufnahmen einlegen

1. Spruch aussuchen und mit dem Handy aufnehmen. Ruhiger Raum, eine Handbreit Abstand, höchstens 6 Sekunden.
   Langsam sprechen, vor der Pointe eine Pause. Husten ist erlaubt.
2. Datei nach der Kennung benennen: `g_keller.m4a`. Es gehen auch `mp3`, `wav`, `ogg` und `opus`.
3. In den Ordner `eigene/` legen.
4. `python3 stimmen.py --eigene` ausführen. Das schneidet Stille ab, gleicht die Lautstärke an und ersetzt die
   künstliche Stimme. Außerdem misst es, wann geredet und gehustet wird (`rauchen/stimmen.csv`), danach nickt die
   Figur. Nötig sind nur Python und ffmpeg.
5. `gradle ressourcenpaket build` ausführen. Das packt die Zip neu und prüft sie. Meldet der Test, eine Aufnahme oder
   ein Wortwechsel sei zu lang, etwas zügiger sprechen.
6. Die neuen Dateien aus `eigene/` und `paket/`, die `stimmen.csv` und die `Raucherpause.zip` einchecken.

Alles andere behält die künstliche Stimme. Wer seine Aufnahme wieder loswerden will, löscht sie aus `eigene/` und
erzeugt den Spruch neu. Nur Stimmen einlegen, deren Besitzer einverstanden ist, das Repo und das Paket kann jeder laden.

## Künstliche Stimmen neu erzeugen

    python3 -m venv venv
    venv/bin/pip install piper-tts==1.9.3 numpy
    venv/bin/python -m piper_tts.download_voices --download-dir modelle \
      de_DE-thorsten-medium de_DE-thorsten_emotional-medium de_DE-kerstin-medium
    venv/bin/python stimmen.py            # alle
    venv/bin/python stimmen.py g_keller   # nur einer

Neuer Spruch: Zeile in `sprueche.csv`, dazu eine in `aussprache.csv`. Dort steht, wie der Computer ihn sprechen soll,
also nach Gehör geschrieben. Klang, Höhe und Tempo der Figuren stehen oben in `stimmen.py`.

## Zip

`gradle ressourcenpaket` packt `paket/` in die `Raucherpause.zip` hier im Ordner. Sie wird eingecheckt, denn genau dort
laden die Spieler sie. `gradle build` packt nicht neu, prüft aber Zip und Klänge und schreibt ihren SHA-1 in die Jar. Der
Server bietet nur eine Zip an, die dazu passt. Nach einem Push gibt es die Stimmen also erst wieder, wenn er die neue Jar hat.
