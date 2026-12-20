#!/usr/bin/env python3
"""Genera gli elenchi delle stazioni di Arpa Piemonte inclusi nell'app:
- app/src/main/assets/river_stations.json: idrometri (livelli dei fiumi);
- app/src/main/assets/weather_stations.json: stazioni meteo (temperatura, umidità, pioggia, vento).

Uso: python3 scripts/arpa_stations.py sensors.geojson
dove sensors.geojson è https://www.arpa.piemonte.it/rischi_naturali/data/tr/sensors.geojson
(l'elenco cambia di rado: si rigenera a mano quando serve). Le soglie non stanno qui: arrivano
ogni volta con i dati della stazione.
"""
import json
import re
import sys
from pathlib import Path

SMALL = {"d", "di", "del", "della", "dei", "delle", "da", "al", "alla", "e", "in", "sul", "sulla", "sotto"}


ACCENT = {"A": "à", "E": "è", "I": "ì", "O": "ò", "U": "ù"}


def nice(text: str) -> str:
    # Arpa scrive gli accenti con l'apostrofo: "VIU'" -> "Viù".
    text = re.sub(r"([AEIOUaeiou])'(?=\s|$)", lambda m: ACCENT[m.group(1).upper()], text.strip())
    words = re.split(r"(\s+|-|')", text.lower())
    out = []
    for i, w in enumerate(words):
        if w in SMALL and i > 0:
            out.append(w)
        else:
            out.append(w[:1].upper() + w[1:])
    return "".join(out)


def place(name: str, river: str | None) -> str:
    """"TORINO MURAZZI PO" con fiume "PO" -> "Torino Murazzi"."""
    n = name.strip()
    if river:
        r = river.strip()
        if n.endswith(" " + r):
            n = n[: -len(r) - 1]
        else:
            # Spesso il nome finisce con la prima parola del fiume ("BORGONE SUSA DORA" per "DORA RIPARIA").
            first = r.split()[0]
            if n.endswith(" " + first):
                n = n[: -len(first) - 1]
    return nice(n)


# Sensori usati per le misure in Oggi: termometro, igrometro, pluviometro, anemometro (velv o vels, raffica, direzione).
WEATHER = {"terma", "igro", "pluv", "velv", "vels", "velr", "dirv"}


def weather(src: dict, assets: Path) -> None:
    stations = []
    for f in src["features"]:
        p = f["properties"]
        sensors = sorted(WEATHER & set((p.get("sensors") or {}).keys()))
        if not sensors:
            continue
        lon, lat = f["geometry"]["coordinates"][:2]
        stations.append({
            "id": p["sensor"],
            "name": nice(p["name"]),
            "lat": round(lat, 5),
            "lon": round(lon, 5),
            "alt": p.get("quote"),
            "sensors": sensors,
        })
    stations.sort(key=lambda s: s["id"])
    out = assets / "weather_stations.json"
    out.write_text(json.dumps({"source": "Arpa Piemonte, sensors.geojson", "stations": stations}, ensure_ascii=False, separators=(",", ":")))
    print(f"{len(stations)} stazioni meteo -> {out} ({out.stat().st_size} byte)")


def main() -> None:
    src = json.loads(Path(sys.argv[1]).read_text())
    assets = Path(__file__).resolve().parent.parent / "app/src/main/assets"
    weather(src, assets)
    stations = []
    for f in src["features"]:
        p = f["properties"]
        if "idro" not in (p.get("sensors") or {}):
            continue
        lon, lat = f["geometry"]["coordinates"][:2]
        river = p.get("river")
        stations.append({
            "id": p["sensor"],
            "river": nice(river) if river else nice(p["name"]),
            "place": place(p["name"], river),
            "lat": round(lat, 5),
            "lon": round(lon, 5),
        })
    stations.sort(key=lambda s: s["id"])
    out = assets / "river_stations.json"
    out.write_text(json.dumps({"source": "Arpa Piemonte, sensors.geojson", "stations": stations}, ensure_ascii=False, separators=(",", ":")))
    print(f"{len(stations)} stazioni -> {out} ({out.stat().st_size} byte)")


if __name__ == "__main__":
    main()
