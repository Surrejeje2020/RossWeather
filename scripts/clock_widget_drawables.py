#!/usr/bin/env python3
"""Genera i vector drawable del widget orologio (res/drawable/clock_*.xml, fx_*.xml, ic_clock_*.xml).

Misure dal brief (widget di riferimento 280x280): quadrante analogico, lancette, effetti statici sopra le foto
e icone meteo. I numeri del quadrante sono i tracciati del font Ubuntu Sans Light (un vector drawable
non può contenere testo). Uso: python3 scripts/clock_widget_drawables.py  (richiede fonttools)
"""
import math
import random
from pathlib import Path

from fontTools.pens.svgPathPen import SVGPathPen
from fontTools.pens.transformPen import TransformPen
from fontTools.ttLib import TTFont

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res/drawable"
FONT = ROOT / "app/src/main/res/font/ubuntu_sans_light.ttf"
S = 280
C = S / 2
NS = 'xmlns:android="http://schemas.android.com/apk/res/android"'
AAPT = 'xmlns:aapt="http://schemas.android.com/aapt"'


# Grandi di proposito: il disegno scala con il widget (fino a ~364dp) e va reso nitido.
def vector(body, comment, size=S, aapt=False):
    extra = f"\n    {AAPT}" if aapt else ""
    return f'''<?xml version="1.0" encoding="utf-8"?>
<!-- {comment} Generato da scripts/clock_widget_drawables.py: non modificare a mano. -->
<vector {NS}{extra}
    xmlns:tools="http://schemas.android.com/tools"
    tools:ignore="VectorRaster,VectorPath"
    android:width="{size}dp"
    android:height="{size}dp"
    android:viewportWidth="{size}"
    android:viewportHeight="{size}">
{body}</vector>
'''


def path(d, fill=None, stroke=None, width=None, alpha=None, cap="round"):
    a = [f'android:pathData="{d}"']
    a.append(f'android:fillColor="{fill or "#00000000"}"')
    if stroke:
        a += [f'android:strokeColor="{stroke}"', f'android:strokeWidth="{width}"', f'android:strokeLineCap="{cap}"',
              'android:strokeLineJoin="round"']
    if alpha is not None:
        a.append(f'android:{"strokeAlpha" if stroke else "fillAlpha"}="{alpha:.2f}"')
    return "    <path\n        " + "\n        ".join(a) + " />\n"


def circle(cx, cy, r):
    return f"M{cx - r:.2f},{cy:.2f}a{r:.2f},{r:.2f} 0 1,0 {2 * r:.2f},0a{r:.2f},{r:.2f} 0 1,0 {-2 * r:.2f},0z"


def write(name, text):
    (RES / f"{name}.xml").write_text(text)


# ---------- Quadrante: 60 tacche a raggio 121, 12 spesse; numeri 1-12 a raggio 88, corpo 19, peso 300 ----------
def dial():
    thin, thick = [], []
    for i in range(60):
        a = math.radians(i * 6)
        long = i % 5 == 0
        r1, r2 = 121, 121 - (12 if long else 6)
        x1, y1 = C + r1 * math.sin(a), C - r1 * math.cos(a)
        x2, y2 = C + r2 * math.sin(a), C - r2 * math.cos(a)
        (thick if long else thin).append(f"M{x1:.2f},{y1:.2f}L{x2:.2f},{y2:.2f}")
    body = path("".join(thin), stroke="#FFFFFFFF", width=1.2, alpha=0.85)
    body += path("".join(thick), stroke="#FFFFFFFF", width=3)
    font = TTFont(FONT)
    cmap = font.getBestCmap()
    glyphs = font.getGlyphSet()
    upm = font["head"].unitsPerEm
    scale = 19 / upm
    cap = font["OS/2"].sCapHeight * scale
    numbers = []
    for n in range(1, 13):
        a = math.radians(n * 30)
        cx, cy = C + 88 * math.sin(a), C - 88 * math.cos(a)
        names = [cmap[ord(ch)] for ch in str(n)]
        width = sum(glyphs[g].width for g in names) * scale
        x = cx - width / 2
        for g in names:
            pen = SVGPathPen(glyphs, ntos=lambda v: f"{v:.2f}")
            # y del font verso l'alto: si capovolge e si centra sull'altezza delle maiuscole.
            glyphs[g].draw(TransformPen(pen, (scale, 0, 0, -scale, x, cy + cap / 2)))
            numbers.append(pen.getCommands())
            x += glyphs[g].width * scale
    body += path("".join(numbers), fill="#FFFFFFFF")
    write("clock_dial", vector(body, "Quadrante dello stile analogico: tacche e numeri, senza disco."))


# ---------- Lancette (centro 140,140). Il perno sta su minuti e secondi: sotto Android 12 non c'è la lancetta dei secondi. ----------
def pin():
    return path(circle(C, C, 7.5), fill="#FFFFFFFF") + path(circle(C, C, 3), fill="#FF1B1B1B")


def hands():
    write("clock_hand_hour", vector(path(f"M{C},{C}L{C},{C - 50}", stroke="#FFFFFFFF", width=6), "Lancetta delle ore."))
    write("clock_hand_minute", vector(path(f"M{C},{C}L{C},{C - 78}", stroke="#FFFFFFFF", width=4) + pin(), "Lancetta dei minuti, con il perno."))
    write("clock_hand_second", vector(path(f"M{C},36L{C},160", stroke="#FFFF4A3D", width=2) + pin(), "Lancetta dei secondi (Android 12+), con il perno."))


# ---------- Effetti statici sopra la foto ----------
def rain_strokes(rnd, count=22):
    out = []
    dx, dy = 14 * math.sin(math.radians(10)), 14 * math.cos(math.radians(10))
    for i in range(count):
        x, y = rnd.uniform(0, S), rnd.uniform(-10, S)
        out.append(path(f"M{x:.1f},{y:.1f}l{-dx:.2f},{dy:.2f}", stroke="#FFFFFFFF", width=1.5, alpha=rnd.uniform(0.35, 0.55)))
    return "".join(out)


def glow(cx, cy, r, color, alpha_center):
    return f'''    <path android:pathData="{circle(cx, cy, r)}">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="{cx}" android:centerY="{cy}" android:gradientRadius="{r}"
                android:startColor="#{int(alpha_center * 255):02X}{color}" android:endColor="#00{color}" />
        </aapt:attr>
    </path>
'''


def effects():
    rnd = random.Random(19)
    write("fx_rain", vector(rain_strokes(rnd), "Pioggia: 22 strisce 1,5x14 inclinate di 10 gradi."))
    # Neve: due strati di puntini, 3 px e 2 px, opacità bassa.
    dots = "".join(path(circle(rnd.uniform(0, S), rnd.uniform(0, S), 1.5), fill="#FFFFFFFF", alpha=0.55) for _ in range(26))
    dots += "".join(path(circle(rnd.uniform(0, S), rnd.uniform(0, S), 1.0), fill="#FFFFFFFF", alpha=0.4) for _ in range(34))
    write("fx_snow", vector(dots, "Neve: due strati di puntini."))
    # Nuvoloso: ellissi sfumate (cerchi radiali schiacciati).
    clouds = ""
    for cx, cy, r, a in [(70, 60, 90, 0.16), (220, 95, 80, 0.12), (150, 30, 70, 0.10)]:
        clouds += f'    <group android:pivotX="{cx}" android:pivotY="{cy}" android:scaleY="0.45">\n' + glow(cx, cy, r, "FFFFFF", a) + "    </group>\n"
    write("fx_clouds", vector(clouds, "Nuvoloso: ellissi chiare sfumate.", aapt=True))
    # Sereno di giorno: alone di sole in alto a destra.
    write("fx_sun", vector(glow(232, 34, 70, "FFF3C4", 0.55) + glow(232, 34, 26, "FFFBEA", 0.75), "Sereno di giorno: alone del sole.", aapt=True))
    # Sereno di notte: stelle nella parte alta.
    stars = "".join(path(circle(rnd.uniform(0, S), rnd.uniform(0, S * 0.65), rnd.choice([0.7, 0.9, 1.2])), fill="#FFFFFFFF", alpha=rnd.uniform(0.35, 0.9)) for _ in range(34))
    write("fx_stars", vector(stars, "Sereno di notte: stelle."))
    # Temporale: pioggia più bagliore del lampo e una saetta sottile.
    storm = glow(60, 40, 130, "DDE6FF", 0.30) + rain_strokes(random.Random(7))
    storm += path("M52,8L44,46L60,50L40,104", stroke="#FFFFFFFF", width=1.4, alpha=0.6)
    write("fx_storm", vector(storm, "Temporale: lampo, saetta e pioggia.", aapt=True))


# ---------- Icone meteo dell'appendice: 24x24, contorno bianco ----------
CLOUD_RAIN = "M7 15h10.5a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.4 6.6 4.2 4.2 0 0 0 7 15z"
ICONS = {
    "ic_clock_sun": ["M7.8,12a4.2,4.2 0 1,0 8.4,0a4.2,4.2 0 1,0 -8.4,0z",
                     "M12 2.5v2.4M12 19.1v2.4M2.5 12h2.4M19.1 12h2.4M5.3 5.3l1.7 1.7M17 17l1.7 1.7M18.7 5.3L17 7M7 17l-1.7 1.7"],
    "ic_clock_moon": ["M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5z"],
    "ic_clock_cloud": ["M7 18h10.5a4 4 0 0 0 .5-7.97A6 6 0 0 0 6.4 9.6 4.2 4.2 0 0 0 7 18z"],
    "ic_clock_rain": [CLOUD_RAIN, "M8 18.5l-1 2.5M12 18.5l-1 2.5M16 18.5l-1 2.5"],
    "ic_clock_thunder": [CLOUD_RAIN, "M12.5 15l-2.5 3.5h3l-1.5 3"],
    "ic_clock_snow": ["M12 3v18M4.2 7.5l15.6 9M4.2 16.5l15.6-9"],
}


def icons():
    for name, paths in ICONS.items():
        body = "".join(path(d, stroke="#FFFFFFFF", width=1.6) for d in paths)
        write(name, vector(body, "Icona meteo del widget orologio.", size=24))


if __name__ == "__main__":
    dial()
    hands()
    effects()
    icons()
    print("ok")
