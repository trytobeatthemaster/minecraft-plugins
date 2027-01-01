#!/usr/bin/env python3
"""Erzeugt Modelle und Gegenstandsdateien mit dem Original aus Vanilla als Rückfall."""

import argparse
import json
from pathlib import Path

ASSETS = Path(__file__).resolve().parent / "paket/assets"
FUNDSTUECKE = {
    "cookie": ["sternplaetzchen"],
    "pumpkin_pie": ["lebkuchenmann"],
    "potion": ["heisser_kakao"],
    "coal": ["kohle_frostkoenig"],
    "firework_star": ["christbaumkugel"],
    "stick": ["zuckerstange"],
    "leather_boots": ["klirr_socken"],
    "leather_helmet": ["wichtelmuetze"],
    "red_bundle": ["geschenk_rot"],
    "iron_shovel": ["schneeschippe"],
    "iron_boots": ["schlittschuhe"],
    "iron_sword": ["nussknacker_saebel"],
    "prismarine_crystals": ["sternsplitter"],
    "gold_nugget": ["rentiergloeckchen"],
    "paper": ["fahrkarte", "ball_einladung"],
    "clock": ["zahnrad_gold"],
    "rabbit_hide": ["warme_handschuhe"],
    "goat_horn": ["krampushorn"],
}
HANDHELD = {"zuckerstange", "schneeschippe", "nussknacker_saebel"}

# Schlüssel, erlaubte Werte und Textur
KENNUNGEN = {
    "potion": [("markt_getraenk", ["gluehwein"], "glutwein_becher"),
               ("markt_getraenk", ["kakao"], "heisser_kakao")],
    "end_rod": [("zigarette", range(1, 7), "zigarette")],
    "red_shulker_box": [("zigarettenschachtel", range(1, 9), "zigarettenschachtel")],
}


def schreiben(pfad, daten):
    pfad.parent.mkdir(parents=True, exist_ok=True)
    pfad.write_bytes((json.dumps(daten, indent=2) + "\n").encode("utf-8"))


def modell(name):
    return {"type": "minecraft:model", "model": "serverplugin:item/" + name}


def auswahl(item, vanilla):
    zweig = vanilla
    for schluessel, werte, name in reversed(KENNUNGEN.get(item, [])):
        for wert in reversed(werte):
            daten = {"PublicBukkitValues": {"serverplugin:" + schluessel: wert}}
            # In SNBT bleibt auch eine kleine Zahl ein Int wie bei PersistentDataType.INTEGER.
            if isinstance(wert, int):
                daten = json.dumps(daten, separators=(",", ":"))
            zweig = {
                "type": "minecraft:condition", "property": "minecraft:component",
                "predicate": "minecraft:custom_data", "value": daten,
                "on_true": modell(name), "on_false": zweig,
            }
    if item == "end_rod":
        # In der Hand und am Kopf bleibt die Zigarette ein Endstab.
        return {
            "type": "minecraft:select", "property": "minecraft:display_context",
            "cases": [{"when": ["gui", "ground", "fixed", "on_shelf"], "model": zweig}],
            "fallback": vanilla,
        }
    if item in FUNDSTUECKE:
        return {
            "type": "minecraft:select", "property": "minecraft:custom_model_data", "index": 0,
            "cases": [{"when": name, "model": modell(name)} for name in FUNDSTUECKE[item]],
            "fallback": zweig,
        }
    return zweig


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("vanilla", type=Path, help="Ordner assets/minecraft/items aus Vanilla")
    vanilla = parser.parse_args().vanilla
    for item in sorted(FUNDSTUECKE.keys() | KENNUNGEN.keys()):
        namen = set(FUNDSTUECKE.get(item, []))
        namen.update(name for _, _, name in KENNUNGEN.get(item, []))
        for name in sorted(namen):
            parent = "handheld" if name in HANDHELD else "generated"
            schreiben(ASSETS / f"serverplugin/models/item/{name}.json", {
                "parent": "minecraft:item/" + parent, "textures": {"layer0": "serverplugin:item/" + name},
            })
        daten = json.loads((vanilla / f"{item}.json").read_text(encoding="utf-8"))
        daten["model"] = auswahl(item, daten["model"])
        schreiben(ASSETS / f"minecraft/items/{item}.json", daten)


if __name__ == "__main__":
    main()
