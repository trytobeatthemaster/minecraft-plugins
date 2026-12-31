#!/usr/bin/env python3
"""Erzeugt die Klänge und die sounds.json des Ressourcenpakets und die stimmen.csv des Plugins, siehe ANLEITUNG.md.

    python3 stimmen.py                  alles: künstliche Stimmen, eigene Aufnahmen gehen vor
    python3 stimmen.py g_keller zaun2   nur diese Kennungen
    python3 stimmen.py --eigene         nur eigene Aufnahmen einlegen, braucht bloß ffmpeg
"""

import argparse
import json
import re
import subprocess
import sys
import tempfile
import wave
from pathlib import Path

HIER = Path(__file__).resolve().parent
SPRUECHE = HIER.parent / "src/main/resources/rauchen/sprueche.csv"
AUSSPRACHE = HIER / "aussprache.csv"
ZEITEN = SPRUECHE.with_name("stimmen.csv")
EIGENE = HIER / "eigene"
ASSETS = HIER / "paket/assets/serverplugin"
KLAENGE = ASSETS / "sounds/rauchen"

RATE = 22050
MAX_SEKUNDEN = 6.0
LAUTHEIT = -18.0

# hoehe: unter 1 wird die Stimme samt Klangfarbe tiefer. tempo: über 1 spricht langsamer. rau: 0 bis 1.
# kehle: Größe des Rachens fürs Husten.
# Gerold, Rosel, Hinnerk, Albrecht. name ist der Untertitel im Spiel.
FIGUREN = {
    "1": dict(name="Dorfbewohner brummt", modell="de_DE-thorsten-medium", hoehe=0.86, tempo=1.12, rau=0.45, kehle=0.92,
              klang="equalizer=f=170:t=q:w=1:g=3,equalizer=f=2800:t=q:w=1:g=2"),
    "2": dict(name="Dorfbewohnerin erzählt", modell="de_DE-kerstin-medium", hoehe=0.96, tempo=1.06, rau=0.3, kehle=1.12,
              klang="equalizer=f=250:t=q:w=1:g=2,equalizer=f=3200:t=q:w=1:g=1"),
    "3": dict(name="Dorfbewohner murmelt", modell="de_DE-thorsten_emotional-medium", sprecher=5, hoehe=0.91, tempo=0.78,
              rau=0.2, kehle=0.88, klang="equalizer=f=140:t=q:w=1:g=4,equalizer=f=3000:t=q:w=1:g=3"),
    "4": dict(name="Dorfbewohner meldet", modell="de_DE-thorsten-medium", hoehe=1.1, tempo=1.13, rau=0.12, kehle=1.0,
              klang="highpass=f=130,equalizer=f=1100:t=q:w=1:g=3"),
}


def zeilen(pfad, felder):
    for zeile in pfad.read_text(encoding="utf-8").splitlines():
        if zeile.strip() and not zeile.startswith("#"):
            yield zeile.split(";", felder - 1)


def sprueche():
    return {kennung: (figur, text) for kennung, figur, _, _, text in list(zeilen(SPRUECHE, 5))[1:]}


def lautschrift(text, woerter):
    """Wörter aus der Liste ersetzen, Steuerzeichen und vorhandene Lautschrift bleiben."""
    def ersatz(fund):
        # Das Satzzeichen muss mit in die Klammer, sonst überhört Piper es
        laut = woerter.get(fund[1].lower())
        return f"{laut[:-2]}{fund[2]}]]" if laut else fund[0]

    teile = re.split(r"(\[\[.*?\]\]|\{\w+\}|\|[0-9.]+\|)", text)
    return "".join(t if i % 2 else re.sub(r"(\w+)([.,:?!]*)", ersatz, t) for i, t in enumerate(teile))


def ffmpeg(*args):
    return subprocess.run(["ffmpeg", "-hide_banner", "-nostdin", "-y", *map(str, args)], check=True,
                          capture_output=True, text=True).stderr


def lautheit(quelle, filter):
    """Lautheit in LUFS. Kurzes wird dafür wiederholt, sonst misst der Filter nichts."""
    bericht = ffmpeg("-i", quelle, "-af", f"{filter},aloop=loop=8:size=2e6,ebur128", "-f", "null", "-")
    return float(bericht.rsplit("I:", 1)[1].split("LUFS")[0])


def fertig(quelle, kennung, klang):
    """Stille abschneiden, gleiche Lautheit, mono, ogg vorbis."""
    stille = "silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.02"
    filter = (f"aformat=channel_layouts=mono,aresample={RATE},highpass=f=60,{klang},"
              f"{stille},areverse,{stille},afade=d=0.03,areverse,"
              "acompressor=threshold=-22dB:ratio=2.5:attack=8:release=120")
    gewinn = LAUTHEIT - lautheit(quelle, filter)
    ziel = KLAENGE / f"{kennung}.ogg"
    # bitexact lässt Datum und zufällige Nummern weg, gleicher Klang ergibt gleiche Datei
    ffmpeg("-i", quelle, "-af", f"{filter},volume={gewinn:.2f}dB,alimiter=limit=0.8:level=0:latency=1,apad=pad_dur=0.05",
           "-map_metadata", "-1", "-flags", "+bitexact", "-fflags", "+bitexact",
           "-ac", "1", "-ar", RATE, "-c:a", "libvorbis", "-q:a", "3", ziel)
    # Nie still kürzen, sonst fehlt die Pointe
    dauer = float(subprocess.run(["ffprobe", "-v", "error", "-show_entries", "format=duration", "-of", "csv=p=0", ziel],
                                 check=True, capture_output=True, text=True).stdout)
    if dauer > MAX_SEKUNDEN:
        print(f"{kennung}: {dauer:.1f} s ist zu lang, höchstens {MAX_SEKUNDEN:.0f} s", file=sys.stderr)


def eigene_aufnahme(kennung):
    return next((p for p in sorted(EIGENE.glob(f"{kennung}.*")) if p.stem == kennung), None)


class Sprecher:
    """Piper samt Husten und Ausatmen, wird nur für künstliche Stimmen geladen."""

    def __init__(self, modelle):
        import numpy
        import onnxruntime
        from piper_tts import PiperVoice, SynthesisConfig
        from piper_tts.config import PiperConfig
        self.np, self.ort = numpy, onnxruntime
        self.PiperVoice, self.SynthesisConfig, self.PiperConfig = PiperVoice, SynthesisConfig, PiperConfig
        self.modelle, self.geladen = modelle, {}

    def modell(self, name):
        if name not in self.geladen:
            pfad = self.modelle / f"{name}.onnx"
            opt = self.ort.SessionOptions()
            opt.intra_op_num_threads = 2
            opt.add_session_config_entry("session.intra_op.allow_spinning", "0")
            config = json.loads(Path(f"{pfad}.json").read_text(encoding="utf-8"))
            self.geladen[name] = self.PiperVoice(
                self.ort.InferenceSession(str(pfad), opt, providers=["CPUExecutionProvider"]),
                self.PiperConfig.from_dict(config))
        return self.geladen[name]

    def rede(self, text, figur, dehnung=1.0):
        np, hoehe = self.np, figur["hoehe"]
        config = self.SynthesisConfig(speaker_id=figur.get("sprecher"), length_scale=figur["tempo"] * hoehe * dehnung,
                                      volume=0.9)
        ton = np.concatenate([c.audio_float_array for c in self.modell(figur["modell"]).synthesize(text, config)])
        # Langsamer abspielen macht Stimme und Klangfarbe tiefer, das Tempo gleicht length_scale aus
        stellen = np.arange(0, len(ton) - 1, hoehe)
        ton = np.interp(stellen, np.arange(len(ton)), ton)
        laut = np.flatnonzero(np.abs(ton) > 0.012)
        return ton[max(0, laut[0] - 300):laut[-1] + 900] if len(laut) else ton

    def rau(self, ton, staerke, zufall):
        """Leichtes Flattern der Lautstärke und weiche Sättigung, klingt nach vielen Pausen."""
        np = self.np
        stuetzen = zufall.standard_normal(len(ton) // 400 + 2)
        flattern = np.interp(np.arange(len(ton)), np.arange(len(stuetzen)) * 400, stuetzen)
        ton = ton * (1 + 0.22 * staerke * np.clip(flattern, -1.5, 1.5))
        zug = 1 + 2 * staerke
        return np.tanh(ton * zug) / np.tanh(zug)

    def formanten(self, quelle, orte):
        """Rauschen und Stimmstöße durch einfache Resonatoren schicken."""
        np = self.np
        spektrum, freq = np.fft.rfft(quelle), np.fft.rfftfreq(len(quelle), 1 / RATE)
        huelle = sum(g / (1 + ((freq - f) / b) ** 2) for f, b, g in orte)
        return np.fft.irfft(spektrum * huelle, len(quelle))

    def husten(self, figur, zufall):
        np, k, teile = self.np, figur["kehle"], []
        for dauer, staerke in ((0.26, 1.0), (0.21, 0.75), (0.30, 0.9))[:int(zufall.integers(2, 4))]:
            t = np.arange(int(dauer * RATE)) / RATE
            grund = 125 * k * np.exp(-t * 1.6) * (1 + 0.05 * np.cumsum(zufall.standard_normal(len(t))) / 60)
            # Erst der harte Stoß, dann leises Rauschen, am Ende schließt sich die Stimme
            stimme = np.sign(np.sin(2 * np.pi * np.cumsum(grund) / RATE)) * np.exp(-((t - dauer * 0.6) / 0.06) ** 2)
            luft = zufall.standard_normal(len(t)) * (np.exp(-t / 0.028) + 0.16 * np.exp(-t / 0.15))
            stoss = self.formanten(luft + 0.16 * stimme,
                                   ((620 * k, 160, 1.0), (1350 * k, 260, 0.7), (2700 * k, 500, 0.35)))
            stoss *= np.minimum(1, t / 0.004) * np.minimum(1, (dauer - t) / 0.03)
            teile += [0.95 * staerke * stoss / np.abs(stoss).max(), np.zeros(int(zufall.uniform(0.05, 0.12) * RATE))]
        return np.concatenate(teile)

    def ausatmen(self, figur, zufall):
        np, dauer, k = self.np, 0.75, figur["kehle"]
        t = np.arange(int(dauer * RATE)) / RATE
        luft = self.formanten(zufall.standard_normal(len(t)), ((900 * k, 400, 1.0), (2300 * k, 900, 0.6)))
        return 0.16 * luft / np.abs(luft).max() * np.minimum(1, t / 0.09) * (1 - t / dauer) ** 1.3

    def sprich(self, kennung, aussprache, figur, ziel):
        np = self.np
        # Fester Zufall je Kennung, der Husten klingt damit jedes Mal gleich
        zufall = np.random.default_rng(list(kennung.encode()))
        teile, dehnung = [], 1.0
        for teil in re.split(r"(\|[0-9.]+\||\{hust\}|\{aus\}|\{langsam\})", aussprache):
            teil = teil.strip()
            if not teil:
                continue
            if teil == "{hust}":
                teile.append(self.husten(figur, zufall))
            elif teil == "{aus}":
                teile.append(self.ausatmen(figur, zufall))
            elif teil == "{langsam}":
                dehnung = 1.9
            elif teil.startswith("|"):
                teile.append(np.zeros(int(float(teil[1:-1]) * RATE)))
            else:
                teile.append(self.rau(self.rede(teil, figur, dehnung), figur["rau"], zufall))
                dehnung = 1.0
        ton = np.concatenate(teile)
        with wave.open(str(ziel), "wb") as datei:
            datei.setnchannels(1)
            datei.setsampwidth(2)
            datei.setframerate(RATE)
            datei.writeframes((np.clip(ton, -1, 1) * 32000).astype("<i2").tobytes())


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


def zeiten(figuren):
    """stimmen.csv für das Plugin. Das Husten ist der Abschnitt, der im Text an derselben Stelle steht."""
    ausgabe = ["# Aus stimmen.py, nicht von Hand ändern. Wann in der Aufnahme geredet und gehustet wird, in Ticks",
               "Kennung;Redet;Hustet"]
    for kennung, (_, text) in figuren.items():
        teile, husten = abschnitte(KLAENGE / f"{kennung}.ogg"), ""
        if "*hust*" in text:
            stelle = 0 if text.startswith("*hust*") else (text.index("*hust*") + 3) / len(text) * teile[-1][1]
            husten = "%d-%d" % min(teile, key=lambda teil: max(teil[0] - stelle, stelle - teil[1], 0))
        ausgabe.append(f"{kennung};{' '.join('%d-%d' % teil for teil in teile)};{husten}")
    ZEITEN.write_text("\n".join(ausgabe) + "\n", encoding="utf-8")


def verzeichnis(figuren):
    """sounds.json, sortiert. Der Untertitel ist fester Text, der volle Spruch steht in der Sprechblase."""
    eintraege = {f"rauchen.{kennung}": {
        "subtitle": FIGUREN[figur]["name"],
        "sounds": [f"serverplugin:rauchen/{kennung}"],
    } for kennung, (figur, _) in sorted(figuren.items())}
    (ASSETS / "sounds.json").write_text(json.dumps(eintraege, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("kennungen", nargs="*")
    parser.add_argument("--eigene", action="store_true")
    parser.add_argument("--modelle", type=Path, default=HIER / "modelle")
    args = parser.parse_args()

    figuren = sprueche()
    unbekannt = [p.name for p in EIGENE.iterdir() if p.suffix != ".md" and p.name[0] != "." and p.stem not in figuren]
    if unbekannt:
        sys.exit(f"Keine Kennung aus sprueche.csv: {', '.join(sorted(unbekannt))}")
    if falsch := set(args.kennungen) - set(figuren):
        sys.exit(f"Unbekannte Kennung: {', '.join(sorted(falsch))}")
    aussprache = dict(zeilen(AUSSPRACHE, 2))
    woerter = {k[1:].lower(): v for k, v in aussprache.items() if k.startswith("=")}
    if fehlt := [k for k in figuren if k not in aussprache]:
        sys.exit(f"Fehlt in aussprache.csv: {', '.join(fehlt)}")
    KLAENGE.mkdir(parents=True, exist_ok=True)
    for alt in KLAENGE.glob("*.ogg"):
        if alt.stem not in figuren:
            alt.unlink()

    sprecher = None
    with tempfile.TemporaryDirectory() as ordner:
        for kennung in args.kennungen or figuren:
            figur = FIGUREN[figuren[kennung][0]]
            if aufnahme := eigene_aufnahme(kennung):
                fertig(aufnahme, kennung, "anull")
                print(f"{kennung}: eigene Aufnahme")
            elif not args.eigene:
                sprecher = sprecher or Sprecher(args.modelle)
                roh = Path(ordner) / f"{kennung}.wav"
                sprecher.sprich(kennung, lautschrift(aussprache[kennung], woerter), figur, roh)
                fertig(roh, kennung, figur["klang"])
                print(f"{kennung}: künstliche Stimme", flush=True)
    verzeichnis(figuren)
    zeiten(figuren)


if __name__ == "__main__":
    main()
