#!/usr/bin/env python3
"""Baut die Klänge, sounds.json und rauchen/stimmen.csv. Siehe ANLEITUNG.md.

    python3 stimmen.py --roh roh
    python3 stimmen.py --roh roh g_holz taxi2
    python3 stimmen.py --eigene
"""

import argparse
import json
import re
import subprocess
import sys
import tempfile
import wave
import zlib
from pathlib import Path

HIER = Path(__file__).resolve().parent
SPRUECHE = HIER.parent / "src/main/resources/rauchen/sprueche.csv"
AUSSPRACHE = HIER / "aussprache.csv"
ZEITEN = SPRUECHE.with_name("stimmen.csv")
EIGENE = HIER / "eigene"
ASSETS = HIER / "paket/assets/serverplugin"
KLAENGE = ASSETS / "sounds/rauchen"

MAX_SEKUNDEN = 12
LAUTHEIT = -18.0
UNTERTITEL = {
    "1": "Dorfbewohner brummt",
    "2": "Dorfbewohnerin erzählt",
    "3": "Dorfbewohner murmelt",
    "4": "Dorfbewohner meldet",
}


def zeilen(pfad, felder):
    for zeile in pfad.read_text(encoding="utf-8").splitlines():
        if zeile.strip() and not zeile.startswith(("#", "Kennung;")):
            yield zeile.split(";", felder - 1)


def sprueche(kennungen):
    figuren = {k: (figur, text) for k, figur, _, _, text in zeilen(SPRUECHE, 5)}
    if falsch := set(kennungen) - figuren.keys():
        sys.exit(f"Unbekannte Kennung: {', '.join(sorted(falsch))}")
    aussprache = dict(zeilen(AUSSPRACHE, 2))
    if fehlt := figuren.keys() - aussprache.keys():
        sys.exit(f"Fehlt in aussprache.csv: {', '.join(sorted(fehlt))}")
    return figuren, aussprache


def ffmpeg(*args, ton=None):
    out = subprocess.run(["ffmpeg", "-hide_banner", "-nostdin", "-y", *map(str, args)], input=ton,
                         capture_output=True, check=True)
    return out.stderr.decode()


def ogg(ziel, eingang, filter, rate, ton=None):
    # bitexact lässt Datum und zufällige Nummern weg
    ffmpeg(*eingang, "-af", f"{filter},alimiter=limit=0.8:level=0:latency=1,apad=pad_dur=0.05",
           "-map_metadata", "-1", "-flags", "+bitexact", "-fflags", "+bitexact",
           "-ac", "1", "-ar", rate, "-c:a", "libvorbis", "-q:a", "3", ziel, ton=ton)
    dauer = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", ziel],
                                 check=True, capture_output=True, text=True).stdout)
    if dauer > MAX_SEKUNDEN:
        sys.exit(f"{ziel.stem}: {dauer:.2f} s ist zu lang, höchstens {MAX_SEKUNDEN} s")


def eigene(quelle, ziel):
    """Stille abschneiden, für die Messung kurze Aufnahmen wiederholen."""
    stille = "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.02"
    filter = ("aformat=channel_layouts=mono,aresample=22050,highpass=f=60,"
              f"{stille},areverse,{stille},afade=d=0.03,areverse,"
              "acompressor=threshold=-22dB:ratio=2.5:attack=8:release=120")
    bericht = ffmpeg("-i", quelle, "-af", f"{filter},aloop=loop=8:size=2e6,ebur128", "-f", "null", "-")
    gewinn = LAUTHEIT - float(bericht.rsplit("I:", 1)[1].split("LUFS")[0])
    ogg(ziel, ["-i", quelle], f"{filter},volume={gewinn:.2f}dB", 22050)


def kuenstlich(quelle, ziel, figur, text):
    """Nur für die Rohaufnahmen braucht es NumPy und SciPy."""
    import numpy as np
    from klang import EINGANG, SR, handy, pegel, schnitt

    with wave.open(str(quelle)) as w:
        if (w.getframerate(), w.getnchannels(), w.getsampwidth()) != (SR, 1, 2):
            sys.exit(f"{quelle}: erwartet WAV mit 24 kHz, mono, 16 Bit")
        x = np.frombuffer(w.readframes(w.getnframes()), "<i2") / 32768
    if len(x) < 480 or not x.any():
        sys.exit(f"{quelle}: keine Sprache")

    husten = []
    zufall = np.random.default_rng(zlib.crc32(ziel.stem.encode()))
    x, fehlt = schnitt(x, text, zufall, hustenstellen=husten)
    if fehlt:
        print(f"{ziel.stem}: {fehlt} Marke(n) ohne Lücke", file=sys.stderr)
    if "[hustet]" in text and not husten:
        sys.exit(f"{ziel.stem}: keine Lücke für das Husten")
    # Nach dem Schnitt bleibt der Anfang stehen, damit die Hustenzeit stimmt.
    x = handy(pegel(x, -20), figur)
    ogg(ziel, EINGANG, "anull", SR, pegel(x, LAUTHEIT).astype("<f4").tobytes())
    if husten:
        return tuple(round(i * 20 / SR) for i in husten[0])


def abschnitte(pfad):
    """Wann in der Aufnahme gesprochen wird, als Paare von Ticks. Danach nickt die Figur im Spiel."""
    bericht = ffmpeg("-i", pfad, "-af", "silencedetect=noise=-36dB:d=0.16", "-f", "null", "-")
    stunde, minute, sekunde = re.search(r"Duration: (\d+):(\d+):([\d.]+)", bericht).groups()
    grenzen = [0.0]
    for art, zeit in re.findall(r"silence_(start|end): (-?[\d.]+)", bericht):
        if art == "end" and float(zeit) < 0.1:
            grenzen = []
        grenzen.append(float(zeit))
    if len(grenzen) % 2:
        grenzen.append(int(stunde) * 3600 + int(minute) * 60 + float(sekunde))
    ticks = [round(zeit * 20) for zeit in grenzen]
    return [(a, b) for a, b in zip(ticks[::2], ticks[1::2]) if b > a]


def zeiten(figuren, neu):
    """Bei Teilläufen die genauen Hustenstellen der übrigen Klänge behalten."""
    if ZEITEN.exists():
        for k, _, husten in zeilen(ZEITEN, 3):
            if husten and k not in neu:
                neu[k] = tuple(map(int, husten.split("-")))
    ausgabe = ["# Aus stimmen.py, nicht von Hand ändern. Wann in der Aufnahme geredet und gehustet wird, in Ticks",
               "Kennung;Redet;Hustet"]
    for kennung, (_, text) in figuren.items():
        teile = abschnitte(KLAENGE / f"{kennung}.ogg")
        if not teile:
            sys.exit(f"{kennung}: kein hörbarer Abschnitt")
        husten = ""
        if "*hust*" in text:
            if stelle := neu.get(kennung):
                # Bei kurzer Stille erkennt ffmpeg Husten und Sprache als einen Abschnitt.
                start, ende = stelle
                davor = [(a, min(b, start)) for a, b in teile if a < start]
                danach = [(max(a, ende), b) for a, b in teile if b > ende]
                teile = davor + [(start, ende)] + danach
            else:
                # Bei eigenen Aufnahmen die Stelle aus dem Text schätzen
                stelle = 0 if text.startswith("*hust*") else (text.index("*hust*") + 3) / len(text) * teile[-1][1]
                start, ende = min(teile, key=lambda teil: max(teil[0] - stelle, stelle - teil[1], 0))
            husten = f"{start}-{ende}"
        ausgabe.append(f"{kennung};{' '.join('%d-%d' % teil for teil in teile)};{husten}")
    ZEITEN.write_text("\n".join(ausgabe) + "\n", encoding="utf-8")


def verzeichnis(figuren):
    """Der Untertitel ist fester Text, der volle Spruch steht in der Sprechblase."""
    eintraege = {f"rauchen.{kennung}": {
        "subtitle": UNTERTITEL[figur],
        "sounds": [f"serverplugin:rauchen/{kennung}"],
    } for kennung, (figur, _) in sorted(figuren.items())}
    (ASSETS / "sounds.json").write_text(json.dumps(eintraege, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    quelle = parser.add_mutually_exclusive_group(required=True)
    quelle.add_argument("--roh", type=Path, metavar="ORDNER")
    quelle.add_argument("--eigene", action="store_true")
    parser.add_argument("kennungen", nargs="*")
    args = parser.parse_args()

    figuren, aussprache = sprueche(args.kennungen)
    aufnahmen = {}
    for p in sorted(EIGENE.glob("*")):
        if p.is_file() and p.suffix != ".md" and not p.name.startswith("."):
            if p.stem not in figuren:
                sys.exit(f"Keine Kennung aus sprueche.csv: {p.name}")
            aufnahmen.setdefault(p.stem, p)
    auswahl = args.kennungen or figuren
    if args.roh:
        fehlt = [f"{k}.wav" for k in auswahl if k not in aufnahmen and not (args.roh / f"{k}.wav").is_file()]
        if fehlt:
            sys.exit(f"Fehlende Rohaufnahme in {args.roh}: {', '.join(fehlt)}")

    KLAENGE.mkdir(parents=True, exist_ok=True)
    neu = {}
    with tempfile.TemporaryDirectory(dir=KLAENGE) as ordner:
        for k in auswahl:
            ziel = Path(ordner) / f"{k}.ogg"
            if k in aufnahmen:
                eigene(aufnahmen[k], ziel)
                neu[k] = None
                print(f"{k}: eigene Aufnahme")
            elif args.roh:
                neu[k] = kuenstlich(args.roh / f"{k}.wav", ziel, figuren[k][0], aussprache[k])
                print(f"{k}: künstliche Stimme", flush=True)
        for k in neu:
            (Path(ordner) / f"{k}.ogg").replace(KLAENGE / f"{k}.ogg")

    if args.roh and not args.kennungen:
        for alt in KLAENGE.glob("*.ogg"):
            if alt.stem not in figuren:
                alt.unlink()
    vorhanden = {k: v for k, v in figuren.items() if (KLAENGE / f"{k}.ogg").is_file()}
    zeiten(vorhanden, neu)
    verzeichnis(vorhanden)


if __name__ == "__main__":
    main()
