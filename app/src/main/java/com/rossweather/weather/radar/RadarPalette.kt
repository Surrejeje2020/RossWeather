package com.rossweather.weather.radar

import kotlin.math.max
import kotlin.math.min

/**
 * Ricolora i tile delle diverse fonti nella stessa scala a tre livelli del mockup
 * (Debole, Moderata, Forte), così legenda e aspetto non cambiano con la fonte.
 *
 * I colori sono ARGB non premoltiplicati (Int come in android.graphics.Color).
 */
object RadarPalette {
    const val LIGHT = 0xFFFFD2BF.toInt()
    const val MODERATE = 0xFFFF7A4D.toInt()
    const val HEAVY = 0xFFC7400F.toInt()

    private const val LEVEL_ALPHA = 225

    private fun withAlpha(rgb: Int, alpha: Int) = (alpha.coerceIn(0, 255) shl 24) or (rgb and 0xFFFFFF)

    /**
     * Radar-DPC, prodotto SRI: scala continua che parte da ciano trasparente (pioggia debole,
     * l'opacità cresce con l'intensità), passa per il verde e poi giallo, arancio, rosso, magenta.
     * Il nero al 20% è la maschera dell'area coperta dai radar: si toglie.
     * La soglia tra i livelli è ricavata dalla tinta: è un'approssimazione, non mm/h esatti.
     */
    fun recolorDpc(argb: Int): Int {
        val a = argb ushr 24
        if (a == 0) return 0
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        if (max(r, max(g, b)) < 40) return 0 // maschera di copertura
        val hue = hue(r, g, b)
        return when {
            // L'opacità della sorgente cresce con l'intensità: si conserva (un po' rinforzata),
            // così la pioggia debolissima resta una velatura e non copre la mappa.
            hue in 165f..200f -> if (a < 8) 0 else withAlpha(LIGHT, min(LEVEL_ALPHA, a * 7 / 5))
            hue in 70f..165f -> withAlpha(MODERATE, LEVEL_ALPHA)
            else -> withAlpha(HEAVY, LEVEL_ALPHA)
        }
    }

    /**
     * RainViewer, schema "Universal Blue" (l'unico rimasto): tabella ufficiale dBZ → colore.
     * Si prende la voce più vicina e si classifica: <30 dBZ debole, 30-39 moderata, ≥40 forte
     * (con Marshall-Palmer circa 2,7 e 11 mm/h).
     */
    fun recolorRainViewer(argb: Int): Int {
        val a = argb ushr 24
        if (a == 0) return 0
        val dbz = nearestDbz(argb)
        return when {
            dbz < 10 -> 0 // sotto 10 dBZ: disturbi e pioviggine impercettibile
            dbz < 15 -> withAlpha(LIGHT, 120)
            dbz < 30 -> withAlpha(LIGHT, LEVEL_ALPHA)
            dbz < 40 -> withAlpha(MODERATE, LEVEL_ALPHA)
            else -> withAlpha(HEAVY, LEVEL_ALPHA)
        }
    }

    fun recolor(source: RadarSource, pixels: IntArray) {
        for (i in pixels.indices) {
            pixels[i] = when (source) {
                RadarSource.DPC -> recolorDpc(pixels[i])
                RadarSource.RAINVIEWER -> recolorRainViewer(pixels[i])
            }
        }
    }

    /** Universal Blue da https://www.rainviewer.com/files/rainviewer_api_colors_table.csv (RGBA). */
    private val universalBlue: List<Pair<Int, Long>> = listOf(
        -10 to 0x63615914, -5 to 0x726e612e, 0 to 0x827b6949, 5 to 0x92887164,
        10 to 0xcec08796, 15 to 0x88ddeeff, 20 to 0x00a3e0ff, 25 to 0x0077aaff,
        30 to 0x005588ff, 35 to 0xffee00ff, 40 to 0xffaa00ff, 45 to 0xff4400ff,
        50 to 0xc10000ff, 55 to 0xffaaffff, 60 to 0xff77ffff, 65 to 0xffffffff,
    )

    private fun nearestDbz(argb: Int): Int {
        val a = argb ushr 24
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        var best = 0
        var bestDist = Int.MAX_VALUE
        for ((dbz, rgba) in universalBlue) {
            val cr = ((rgba shr 24) and 0xFF).toInt()
            val cg = ((rgba shr 16) and 0xFF).toInt()
            val cb = ((rgba shr 8) and 0xFF).toInt()
            val ca = (rgba and 0xFF).toInt()
            val d = (r - cr) * (r - cr) + (g - cg) * (g - cg) + (b - cb) * (b - cb) + (a - ca) * (a - ca)
            if (d < bestDist) { bestDist = d; best = dbz }
        }
        return best
    }

    /** Tinta in gradi 0..360. */
    fun hue(r: Int, g: Int, b: Int): Float {
        val mx = max(r, max(g, b))
        val mn = min(r, min(g, b))
        if (mx == mn) return 0f
        val d = (mx - mn).toFloat()
        val h = when (mx) {
            r -> ((g - b) / d) % 6f
            g -> (b - r) / d + 2f
            else -> (r - g) / d + 4f
        } * 60f
        return if (h < 0) h + 360f else h
    }
}
