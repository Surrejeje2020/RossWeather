package com.rossweather.ui.radar

import android.graphics.Color
import androidx.core.graphics.toColorInt
import com.rossweather.weather.SavedLocation
import com.rossweather.weather.radar.RadarFrames
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
import org.maplibre.android.style.layers.RasterLayer
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.android.style.sources.RasterSource
import org.maplibre.android.style.sources.TileSet
import org.maplibre.geojson.Feature
import org.maplibre.geojson.Point

/**
 * Gestisce gli strati della mappa radar. Ogni fotogramma è una sorgente raster a sé, sempre
 * caricata ma visibile solo quando è quello corrente: così l'animazione non ricarica i tile.
 * Le chiamate fatte prima che lo stile sia pronto vengono applicate appena lo è.
 */
class RadarMapController {
    private var map: MapLibreMap? = null
    private var style: Style? = null

    private var frames: RadarFrames? = null
    private var shownFrames: RadarFrames? = null
    private var index: Int = 0
    private var location: SavedLocation? = null
    private var cameraFor: Long? = null

    fun attach(map: MapLibreMap, style: Style) {
        this.map = map
        this.style = style
        adaptBaseStyle(style)
        apply()
    }

    fun setFrames(frames: RadarFrames?, index: Int) {
        this.frames = frames
        this.index = index
        apply()
    }

    fun setLocation(location: SavedLocation?) {
        this.location = location
        apply()
    }

    private fun apply() {
        val style = style ?: return
        if (frames !== shownFrames) replaceFrames(style)
        frames?.frames?.indices?.forEach { i ->
            (style.getLayer(layerId(i)) as? RasterLayer)?.setProperties(
                PropertyFactory.rasterOpacity(if (i == index) RADAR_OPACITY else 0f),
            )
        }
        updateLocation(style)
    }

    private fun replaceFrames(style: Style) {
        shownFrames?.frames?.indices?.forEach { i ->
            style.removeLayer(layerId(i))
            style.removeSource(sourceId(i))
        }
        val f = frames
        shownFrames = f
        f ?: return
        f.frames.forEachIndexed { i, frame ->
            val tiles = TileSet("2.2.0", frame.tileUrl).apply {
                maxZoom = f.source.maxZoom.toFloat()
                attribution = f.source.attribution
            }
            style.addSource(RasterSource(sourceId(i), tiles, 256))
            val layer = RasterLayer(layerId(i), sourceId(i)).withProperties(
                PropertyFactory.rasterOpacity(0f),
                PropertyFactory.rasterFadeDuration(0f),
            )
            // Sotto confini ed etichette, sopra il resto della mappa.
            if (style.getLayer(BELOW_LAYER) != null) style.addLayerBelow(layer, BELOW_LAYER) else style.addLayer(layer)
        }
    }

    private fun updateLocation(style: Style) {
        val loc = location ?: return
        val point = Point.fromLngLat(loc.longitude, loc.latitude)
        val feature = Feature.fromGeometry(point).apply { addStringProperty("name", loc.name) }
        val source = style.getSourceAs<GeoJsonSource>(LOC_SOURCE)
        if (source == null) {
            style.addSource(GeoJsonSource(LOC_SOURCE, feature))
            style.addLayer(
                CircleLayer(LOC_DOT, LOC_SOURCE).withProperties(
                    PropertyFactory.circleRadius(6f),
                    PropertyFactory.circleColor("#E95420".toColorInt()),
                    PropertyFactory.circleStrokeColor(Color.WHITE),
                    PropertyFactory.circleStrokeWidth(3f),
                ),
            )
            style.addLayer(
                SymbolLayer(LOC_LABEL, LOC_SOURCE).withProperties(
                    PropertyFactory.textField("{name}"),
                    PropertyFactory.textFont(arrayOf("Noto Sans Regular")),
                    PropertyFactory.textSize(14f),
                    PropertyFactory.textColor(Color.WHITE),
                    PropertyFactory.textHaloColor(Color.BLACK),
                    PropertyFactory.textHaloWidth(1.5f),
                    PropertyFactory.textAnchor(Property.TEXT_ANCHOR_LEFT),
                    PropertyFactory.textOffset(arrayOf(0.9f, 0f)),
                    PropertyFactory.textAllowOverlap(true),
                ),
            )
        } else {
            source.setGeoJson(feature)
        }
        if (cameraFor != loc.id) {
            cameraFor = loc.id
            map?.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder().target(LatLng(loc.latitude, loc.longitude)).zoom(DEFAULT_ZOOM).build(),
                ),
            )
        }
    }

    /** Colori di fondo più vicini al mockup (grigio Yaru invece del nero dello stile). */
    private fun adaptBaseStyle(style: Style) {
        style.getLayer("background")?.setProperties(PropertyFactory.backgroundColor("#262626".toColorInt()))
        style.getLayer("water")?.setProperties(PropertyFactory.fillColor("#1A1A1A".toColorInt()))
    }

    private fun sourceId(i: Int) = "radar-src-$i"
    private fun layerId(i: Int) = "radar-layer-$i"

    companion object {
        /** Stile scuro di OpenFreeMap: gratuito, senza chiave, dati OpenStreetMap. */
        const val STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
        private const val BELOW_LAYER = "boundary_state"
        private const val LOC_SOURCE = "location"
        private const val LOC_DOT = "location-dot"
        private const val LOC_LABEL = "location-label"
        private const val RADAR_OPACITY = 0.85f
        private const val DEFAULT_ZOOM = 7.0
    }
}
