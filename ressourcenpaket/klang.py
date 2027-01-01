"""Pausen und Geräusche nach Regie, danach der Handyklang der Figur."""

import re
import subprocess

import numpy as np
from scipy.signal import butter, fftconvolve, sosfilt

SR = 24000
MARKE = r"\[(\w+)[^\]\d]*([\d.]*)\]"


def db(d):
    return 10 ** (d / 20)


def band(x, lo, hi, o=2):
    return sosfilt(butter(o, [lo, hi], "band", fs=SR, output="sos"), x)


def spitze(x, d):
    return x / (np.abs(x).max() + 1e-9) * db(d)


def huelle(n, *punkte):
    return np.interp(np.linspace(0, 1, n), *zip(*punkte))


def zug(z, d=0.55):
    n = int(d * SR)
    luft = band(z.standard_normal(n), 1300, 6500) * huelle(n, (0, 0), (0.35, 0.7), (0.85, 1), (1, 0))
    knistern = np.zeros(n)
    wo = z.integers(int(0.2 * n), int(0.95 * n), 26)
    knistern[wo] = z.uniform(-1, 1, 26) * 3
    knistern = band(knistern, 2500, 9000)
    lippe = np.zeros(n)
    k = int(0.012 * SR)
    lippe[-k:] = band(z.standard_normal(k * 4), 700, 3500)[-k:] * np.linspace(1, 0, k) * 0.8
    return spitze(luft + 0.6 * knistern + lippe, -28)


def pusten(z, d=0.75):
    n = int(d * SR)
    x = z.standard_normal(n)
    luft = band(x, 350, 1500) + 0.55 * band(x, 1500, 5200)
    return spitze(luft * huelle(n, (0, 0), (0.10, 1), (0.4, 0.65), (1, 0)), -25)


def husten(z, k=0.92):
    """Zwei trockene Stöße mit kurzem Stimmrest."""
    aus = []
    for d, staerke in ((0.24, 1.0), (0.28, 0.8)):
        t = np.arange(int(d * SR)) / SR
        grund = 118 * k * np.exp(-t * 1.6)
        stimme = np.sign(np.sin(2 * np.pi * np.cumsum(grund) / SR)) * np.exp(-((t - d * 0.6) / 0.06) ** 2)
        q = z.standard_normal(len(t)) * (np.exp(-t / 0.028) + 0.16 * np.exp(-t / 0.15)) + 0.16 * stimme
        w, f = np.fft.rfft(q), np.fft.rfftfreq(len(q), 1 / SR)
        resonanzen = ((620 * k, 160, 1.0), (1350 * k, 260, 0.7), (2700 * k, 500, 0.35))
        q = np.fft.irfft(w * sum(g / (1 + ((f - o) / b) ** 2) for o, b, g in resonanzen), len(q))
        aus.append(staerke * q / np.abs(q).max() * np.minimum(1, t / 0.004) * np.minimum(1, (d - t) / 0.03))
        aus.append(np.zeros(int(0.09 * SR)))
    return spitze(np.concatenate(aus[:-1]), -8)


def luecken(x, mind=0.12):
    """Stille in Schritten von 10 ms suchen."""
    n = 240
    e = np.array([np.sqrt((x[i:i+n] ** 2).mean()) for i in range(0, len(x) - n, n)])
    e = np.convolve(e, np.ones(3) / 3, "same")
    still = e < max(np.percentile(e, 95) * 0.045, 5e-4)
    grenzen, start = [], None
    for i, leise in enumerate(list(still) + [False]):
        if leise and start is None:
            start = i
        if not leise and start is not None:
            if (i - start) * 0.01 >= mind:
                grenzen.append((start * n, i * n))
            start = None
    return grenzen


def rein(text):
    """Nur die Wörter und Satzzeichen für das Sprachmodell."""
    text = re.sub(r"\s+", " ", re.sub(MARKE, " ", text))
    return re.sub(r"\s+([,.?!])", r"\1", text).strip()


def regie(text):
    """Stelle als Anteil am gesprochenen Text, Geräusche und Pause je Lücke."""
    gesamt, aus, pos = max(1, len(rein(text))), [], 0
    for teil in re.split(r"((?:\[[^\]]*\]\s*)+)", text):
        if teil.startswith("["):
            marken = re.findall(MARKE, teil)
            pause = sum(float(z) for art, z in marken if art == "pause")
            aus.append((pos / gesamt, [art for art, _ in marken if art != "pause"], pause))
        elif teil.strip():
            pos += len(teil.strip()) + 1
    return aus


def zuordnen(mitte, innen, anf, end):
    """Reihenfolge erhalten, Abstand zur erwarteten Stelle und kurze Lücken bestrafen."""
    k, j = len(mitte), len(innen)
    kosten = np.full((k + 1, j + 1), 1e9)
    kosten[0] = 0
    nehmen = set()
    for m, (anteil, _, _) in enumerate(mitte, 1):
        stelle = anf + anteil * (end - anf)
        for i, (a, b) in enumerate(innen, 1):
            aufwand = abs((a + b) / 2 - stelle) / (end - anf) - 0.12 * min(1, (b - a) / SR)
            mit = kosten[m - 1, i - 1] + aufwand
            kosten[m, i] = min(kosten[m, i - 1], mit)
            if mit < kosten[m, i - 1]:
                nehmen.add((m, i))

    wahl = {}
    while k and j:
        if (k, j) in nehmen:
            wahl[j - 1] = mitte[k - 1]
            k -= 1
        j -= 1
    return wahl


GERAEUSCHE = {"zieht": zug, "pustet": pusten, "seufzt": lambda z: pusten(z, 0.5), "hustet": husten}


def schnitt(x, text, z, kappe=0.55, hustenstellen=None):
    """Pausen auf das Maß der Regie bringen, Geräusche in die Lücken legen."""
    x = x / np.abs(x).max() * 0.7
    g = luecken(x)
    anf = g[0][1] if g and g[0][0] < 480 else 0
    end = g[-1][0] if g and g[-1][1] > len(x) - 960 else len(x)
    anf, end = max(0, anf - 960), min(len(x), end + 2400)
    innen = [q for q in g if q[0] > anf and q[1] < end]
    marken = regie(text)
    vorn = [m for m in marken if m[0] < 0.02]
    hinten = [m for m in marken if m[0] > 0.97]
    mitte = [m for m in marken if 0.02 <= m[0] <= 0.97]
    wahl = zuordnen(mitte, innen, anf, end)
    teile = []

    def einfuegen(art):
        ton = GERAEUSCHE[art](z)
        if art == "hustet" and hustenstellen is not None:
            start = sum(map(len, teile))
            hustenstellen.append((start, start + len(ton)))
        teile.append(ton)

    for _, arten, _ in vorn:
        for art in arten:
            if art in GERAEUSCHE:
                einfuegen(art)
                teile.append(np.zeros(int(0.12 * SR)))
    pos = anf
    for i, (a, b) in enumerate(innen):
        marke = wahl.get(i)
        ist = (b - a) / SR
        soll = max(0.25, marke[2]) if marke else min(ist, kappe)
        arten = [art for art in marke[1] if art in GERAEUSCHE] if marke else []
        rand = int(min(ist / 2, soll / 2, 0.12) * SR)
        teile.append(x[pos:a + rand])
        rest = int(soll * SR) - 2 * rand
        if arten:
            teile.append(np.zeros(int(0.08 * SR)))
            for art in arten:
                einfuegen(art)
                teile.append(np.zeros(int(0.05 * SR)))
            rest = max(0, int(rest * 0.6))
        teile.append(np.zeros(max(0, rest)))
        pos = b - rand
    teile.append(x[pos:end])
    for _, arten, _ in hinten:
        for art in arten:
            if art in GERAEUSCHE:
                teile.append(np.zeros(int(0.1 * SR)))
                einfuegen(art)

    # Weiche Kanten
    f = 96
    aus = []
    for teil in teile:
        t = np.array(teil, dtype=float)
        if len(t) > 2 * f:
            t[:f] *= np.linspace(0, 1, f)
            t[-f:] *= np.linspace(1, 0, f)
        aus.append(t)
    return np.concatenate(aus), len(mitte) - len(wahl)


# Hochpass, Mulde, dB, Präsenz, dB, Höhen, Tiefpass, Schwelle, Verhältnis, an, ab
PROFIL = {
    "1": (82, 280, -2.4, 2450, 2, 4.5, 11900, 0.1, 3, 9, 105),
    "2": (108, 410, -1.8, 2150, 1.4, 2.5, 11900, 0.125, 2.6, 6, 85),
    "3": (72, 215, -2, 2900, 2.5, 5, 11200, 0.089, 2.4, 13, 145),
    "4": (92, 350, -1.6, 2650, 1.8, 3.5, 11900, 0.112, 2.8, 8, 100),
}

EINGANG = ["-f", "f32le", "-ar", str(SR), "-ac", "1", "-i", "-"]


def handy(x, figur):
    """Eine frühe Reflexion und Handyklang mit Kompressor je Figur."""
    ir = np.zeros(int(0.12 * SR))
    ir[0] = 1
    ir[int(0.023 * SR)] = db(-21)
    n = len(ir)
    r = np.random.default_rng(5).standard_normal(n) * np.exp(-np.arange(n) / SR / 0.035)
    r[:int(0.012 * SR)] = 0
    x = fftconvolve(x, ir + band(r, 300, 5000) * 0.006)
    p = PROFIL[figur]
    filter = (f"highpass=f={p[0]},equalizer=f={p[1]}:t=q:w=1.1:g={p[2]},equalizer=f={p[3]}:t=q:w=0.9:g={p[4]},"
              f"highshelf=f=4200:t=q:w=0.7:g={p[5]},lowpass=f={p[6]},acompressor=threshold={p[7]}:ratio={p[8]}:"
              f"attack={p[9]}:release={p[10]}:knee=2.5:makeup=1.4")
    out = subprocess.run(["ffmpeg", "-v", "error", *EINGANG, "-af", filter, "-f", "f32le", "-"],
                         input=x.astype("<f4").tobytes(), capture_output=True, check=True)
    return np.frombuffer(out.stdout, "<f4").astype(float)


def pegel(x, ziel):
    """Für die Messung kurze Aufnahmen wiederholen."""
    ton = np.tile(x, max(1, int(np.ceil(6 * SR / len(x)))))
    out = subprocess.run(["ffmpeg", "-hide_banner", *EINGANG, "-af", "ebur128=peak=true", "-f", "null", "-"],
                         input=ton.astype("<f4").tobytes(), capture_output=True, check=True)
    lufs = float(out.stderr.decode().rsplit("I:", 1)[1].split("LUFS")[0])
    return x * db(ziel - lufs)
