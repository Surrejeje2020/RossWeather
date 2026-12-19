#!/usr/bin/env python3
"""Genera app/src/main/assets/alert_zones.json: le zone di allerta della Protezione Civile, semplificate.

Le zone cambiano di rado; l'app scarica ogni giorno solo il bollettino CAP (pochi KB) e cerca qui
in quale zona cade la località. Il codice di zona (es. "Piem-B") non è nella mappa: si ricava dai CAP.

Uso:
  python3 scripts/alert_zones.py <AAAAMMGG_HHMM_today.json (topojson)> <cartella con gli zip xml> [uscita]
Fonte: github.com/pcm-dpc/DPC-Bollettini-Criticita-Idrogeologica-Idraulica (files/topojson, files/xml), CC BY 4.0.
"""
import glob
import json
import sys
import unicodedata
import xml.etree.ElementTree as ET
import zipfile

TOLERANCE = 0.004  # gradi, circa 400 m: abbastanza per sapere in che zona si è
CAP = {"c": "urn:oasis:names:tc:emergency:cap:1.2"}


def norm(name):
    """Solo lettere e cifre: la mappa a volte ha "?" al posto dell'apostrofo, o spazi diversi."""
    s = unicodedata.normalize("NFKD", name.lower())
    return "".join(c for c in s if c.isascii() and c.isalnum())


def decode_arcs(topo):
    sx, sy = topo["transform"]["scale"]
    tx, ty = topo["transform"]["translate"]
    arcs = []
    for arc in topo["arcs"]:
        x = y = 0
        pts = []
        for dx, dy in arc:
            x += dx
            y += dy
            pts.append((x * sx + tx, y * sy + ty))
        arcs.append(pts)
    return arcs


def ring(arcs, idx):
    pts = []
    for i in idx:
        a = arcs[i] if i >= 0 else list(reversed(arcs[~i]))
        pts.extend(a if not pts else a[1:])
    return pts


def simplify(pts, tol):
    if len(pts) < 5:
        return pts
    keep = [False] * len(pts)
    keep[0] = keep[-1] = True
    stack = [(0, len(pts) - 1)]
    while stack:
        a, b = stack.pop()
        (x1, y1), (x2, y2) = pts[a], pts[b]
        dx, dy = x2 - x1, y2 - y1
        norm2 = dx * dx + dy * dy
        best, idx = 0.0, -1
        for i in range(a + 1, b):
            px, py = pts[i]
            if norm2 == 0:
                d = ((px - x1) ** 2 + (py - y1) ** 2) ** 0.5
            else:
                d = abs(dy * px - dx * py + x2 * y1 - y2 * x1) / norm2 ** 0.5
            if d > best:
                best, idx = d, i
        if best > tol:
            keep[idx] = True
            stack += [(a, idx), (idx, b)]
    out = [p for p, k in zip(pts, keep) if k]
    return out if len(out) >= 4 else pts


def cap_codes(folder):
    codes = {}
    for path in sorted(glob.glob(f"{folder}/*.zip")):
        try:
            z = zipfile.ZipFile(path)
        except zipfile.BadZipFile:
            continue
        for n in z.namelist():
            if n.startswith("Cap_"):
                try:
                    root = ET.fromstring(z.read(n))
                except ET.ParseError:
                    continue  # qualche archivio vecchio ha XML non valido
                for area in root.iterfind(".//c:area", CAP):
                    desc = area.findtext("c:areaDesc", namespaces=CAP)
                    code = area.findtext("c:geocode/c:value", namespaces=CAP)
                    if desc and code:
                        codes[norm(desc)] = (code.strip(), desc.strip())
    return codes


def main():
    topo = json.load(open(sys.argv[1]))
    codes = cap_codes(sys.argv[2])
    out_path = sys.argv[3] if len(sys.argv) > 3 else "app/src/main/assets/alert_zones.json"
    arcs = decode_arcs(topo)
    zones = []
    for obj in topo["objects"].values():
        for g in obj["geometries"]:
            name = g["properties"]["Nome zona"]
            polys = g["arcs"] if g["type"] == "MultiPolygon" else [g["arcs"]]
            polygons = []
            for poly in polys:
                rings = []
                for r in poly:
                    pts = simplify(ring(arcs, r), TOLERANCE)
                    rings.append([round(v, 4) for p in pts for v in p])
                polygons.append(rings)
            code, cap_name = codes.get(norm(name), (None, name))
            # Il nome del CAP è quello giusto: nella mappa alcuni apostrofi sono diventati "?".
            zones.append({"code": code, "name": cap_name, "polygons": polygons})
    zones.sort(key=lambda z: (z["code"] or "~", z["name"]))
    data = {"source": "Dipartimento della Protezione Civile, CC BY 4.0", "bulletin": sys.argv[1].split("/")[-1][:13], "zones": zones}
    with open(out_path, "w") as f:
        json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    missing = [z["name"] for z in zones if not z["code"]]
    print(f"{len(zones)} zone, {sum(len(r) // 2 for z in zones for p in z['polygons'] for r in p)} punti, senza codice: {missing}")


if __name__ == "__main__":
    main()
