#!/usr/bin/env python3
"""Rechnet fehlende Rohaufnahmen mit Qwen3-TTS Base und qwentts.cpp."""

import argparse
import ctypes as C
import subprocess
import sys
import wave
from pathlib import Path

import numpy as np

from klang import SR, rein
from stimmen import HIER, sprueche

# Die Reihenfolge der Felder gibt qwentts.cpp vor (f7e9ad5).
f, i, s, b, v = C.c_float, C.c_int, C.c_char_p, C.c_bool, C.c_void_p


class Init(C.Structure):
    _fields_ = [("abi", i), ("talker", s), ("codec", s), ("fa", b), ("clamp", b),
                ("max_batch", i), ("chunk", f), ("device", s)]


class Ton(C.Structure):
    _fields_ = [("samples", C.POINTER(f)), ("n", i), ("rate", i), ("ch", i)]


class Ref(C.Structure):
    _fields_ = [("spk", C.POINTER(f)), ("dim", i), ("codes", C.POINTER(C.c_int32)), ("T", i), ("K", i)]


class Par(C.Structure):
    _fields_ = [("abi", i), ("text", s), ("lang", s), ("instruct", s), ("speaker", s),
                ("ref_audio", C.POINTER(f)), ("ref_n", i), ("ref_text", s),
                ("seed", C.c_int64), ("max_new", i), ("temp", f), ("top_k", i), ("top_p", f), ("rep", f),
                ("stemp", f), ("stop_k", i), ("stop_p", f), ("dump", s),
                ("cancel", v), ("cancel_u", v), ("on_chunk", v), ("on_chunk_u", v),
                ("spk", C.POINTER(f)), ("dim", i), ("codes", C.POINTER(C.c_int32)), ("T", i)]


# Der Text entspricht jeweils dem gesprochenen Teil der Vorlage.
VORLAGEN = {
    "1": ("gerold",
          "Nu pass uff, isch hab dem Gunden gesacht, das wird heide nischt mehr mit der Dreppe. "
          "Das Holz muss sisch erscht ma setzen. Und isch ooch."),
    "2": ("rosel",
          "Na kiek ma eener an, ick hab dit allet uffjeschrieben. Drei Brote, een Eimer und meene "
          "Jeduld. Die krieg ick ooch nich wieder, wa."),
    "3": ("hinnerk",
          "Jo, dat Wasser is noch da. Ob da Fisch in is, weiß ich nich, hab ich nich gefragt. "
          "Denn sitzt man hier eben so, ne."),
    "4": ("albrecht",
          "Ich halte fest: Das Tor ist zu, die Laterne ist an und ich bin anwesend. Moment, nein, "
          "das Tor ist offen."),
}


def laden(bibliothek, talker, codec):
    q = C.CDLL(str(bibliothek.resolve()))
    q.qt_init_default_params.argtypes = [C.POINTER(Init)]
    q.qt_init.argtypes = [C.POINTER(Init)]
    q.qt_init.restype = v
    q.qt_last_error.restype = s
    q.qt_extract_voice_ref.argtypes = [v, C.POINTER(f), i, C.POINTER(Ref)]
    q.qt_tts_default_params.argtypes = [C.POINTER(Par)]
    q.qt_synthesize.argtypes = [v, C.POINTER(Par), C.POINTER(Ton)]
    q.qt_audio_free.argtypes = [C.POINTER(Ton)]
    ini = Init()
    q.qt_init_default_params(C.byref(ini))
    ini.talker = str(talker).encode()
    ini.codec = str(codec).encode()
    ini.chunk = 4.0
    modell = q.qt_init(C.byref(ini))
    if not modell:
        sys.exit(q.qt_last_error().decode())
    return q, modell


def vorlage(q, modell, name):
    pfad = HIER / "vorlagen" / f"{name}.flac"
    pcm = subprocess.check_output(["ffmpeg", "-v", "error", "-nostdin", "-i", pfad,
                                   "-ar", str(SR), "-ac", "1", "-f", "f32le", "-"])
    x = np.frombuffer(pcm, "<f4")
    ref = Ref()
    if q.qt_extract_voice_ref(modell, x.ctypes.data_as(C.POINTER(f)), len(x), C.byref(ref)):
        sys.exit(f"{name}: {q.qt_last_error().decode()}")
    return ref


def sprechen(q, modell, ref, vorlagetext, text, ziel):
    p = Par()
    q.qt_tts_default_params(C.byref(p))
    p.text, p.lang, p.seed = text.encode(), b"german", 1
    p.max_new = max(40, len(text) * 2)
    p.spk, p.dim = ref.spk, ref.dim
    p.codes, p.T, p.ref_text = ref.codes, ref.T, vorlagetext.encode()
    ton = Ton()
    if q.qt_synthesize(modell, C.byref(p), C.byref(ton)):
        sys.exit(f"{ziel.stem}: {q.qt_last_error().decode()}")
    try:
        if ton.rate != SR or ton.ch != 1 or ton.n <= 0:
            sys.exit(f"{ziel.stem}: erwartet Ton mit 24 kHz, mono")
        x = np.ctypeslib.as_array(ton.samples, (ton.n,))
        pcm = (np.clip(x, -1, 1) * 32767).astype("<i2").tobytes()
    finally:
        q.qt_audio_free(C.byref(ton))

    tmp = ziel.with_suffix(".tmp")
    with wave.open(str(tmp), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(SR)
        w.writeframes(pcm)
    tmp.replace(ziel)
    print(f"{ziel.stem}: {len(pcm) / (2 * SR):.1f} s", flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bibliothek", type=Path, required=True, help="libqwen.so")
    parser.add_argument("--talker", type=Path, required=True, help="qwen-talker-1.7b-base-Q4_K_M.gguf")
    parser.add_argument("--codec", type=Path, required=True, help="qwen-tokenizer-12hz-Q8_0.gguf")
    parser.add_argument("--roh", type=Path, required=True, metavar="ORDNER")
    parser.add_argument("kennungen", nargs="*")
    args = parser.parse_args()

    figuren, aussprache = sprueche(args.kennungen)
    args.roh.mkdir(parents=True, exist_ok=True)
    offen = [k for k in args.kennungen or figuren if not (args.roh / f"{k}.wav").exists()]
    if not offen:
        return
    q, modell = laden(args.bibliothek, args.talker, args.codec)
    stimmen = {}
    for k in offen:
        name, text = VORLAGEN[figuren[k][0]]
        if name not in stimmen:
            stimmen[name] = vorlage(q, modell, name)
        sprechen(q, modell, stimmen[name], text, rein(aussprache[k]), args.roh / f"{k}.wav")


if __name__ == "__main__":
    main()
