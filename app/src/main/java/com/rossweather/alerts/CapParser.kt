package com.rossweather.alerts

import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Bollettino in formato CAP 1.2 (dentro lo zip "files/xml/AAAAMMGG_HHMM.zip" del repository DPC).
 * Ogni <info> è un rischio con un livello ("MODERATA CRITICITA' PER RISCHIO TEMPORALI / ALLERTA ARANCIONE:"),
 * un inizio di validità (da cui il giorno) e le zone, con codice ("Piem-L") e nome.
 */
object CapParser {
    private const val NS = "urn:oasis:names:tc:emergency:cap:1.2"

    fun fromZip(bytes: ByteArray, sha: String?): Bulletin {
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.substringAfterLast('/').startsWith("Cap_")) return parse(zip.readBytes(), sha)
            }
        }
        throw IllegalArgumentException("No CAP file in the bulletin archive")
    }

    fun parse(xml: ByteArray, sha: String?): Bulletin {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            isExpandEntityReferences = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        }
        val root = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml)).documentElement
        val infos = root.getElementsByTagNameNS(NS, "info")
        val warnings = (0 until infos.length).mapNotNull { i -> warning(infos.item(i) as Element) }
        return Bulletin(
            id = root.text("identifier").orEmpty(),
            sent = root.text("sent").orEmpty(),
            sha = sha,
            warnings = warnings,
        )
    }

    private fun warning(info: Element): Warning? {
        val event = info.text("event")?.uppercase() ?: return null
        val hazard = when {
            "IDROGEOLOGIC" in event -> Hazard.HYDROGEOLOGICAL
            "IDRAULIC" in event -> Hazard.HYDRAULIC
            "TEMPORAL" in event -> Hazard.THUNDERSTORMS
            else -> return null
        }
        val level = when {
            "ROSSA" in event -> AlertLevel.RED
            "ARANCION" in event -> AlertLevel.ORANGE
            "GIALL" in event -> AlertLevel.YELLOW
            else -> return null
        }
        val date = info.text("onset")?.take(10)?.takeIf { it.length == 10 } ?: return null
        val areas = info.getElementsByTagNameNS(NS, "area")
        val codes = mutableListOf<String>()
        val names = mutableListOf<String>()
        for (i in 0 until areas.length) {
            val area = areas.item(i) as Element
            area.text("areaDesc")?.let { names += it }
            val values = area.getElementsByTagNameNS(NS, "value")
            if (values.length > 0) values.item(0).textContent?.trim()?.takeIf { it.isNotEmpty() }?.let { codes += it }
        }
        return Warning(hazard, level, date, codes, names)
    }

    private fun Element.text(tag: String): String? {
        val list = getElementsByTagNameNS(NS, tag)
        // Solo figli diretti per i campi dell'<alert>: <info> ha campi con lo stesso nome più in basso.
        for (i in 0 until list.length) {
            val node = list.item(i)
            if (node.parentNode == this) return node.textContent?.trim()
        }
        return null
    }
}
