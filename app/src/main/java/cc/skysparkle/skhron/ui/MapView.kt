package cc.skysparkle.skhron.ui

import android.content.Context
import android.graphics.PointF
import android.graphics.RectF
import android.view.Gravity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cc.skysparkle.skhron.Layer
import cc.skysparkle.skhron.Place
import cc.skysparkle.skhron.PlaceType
import cc.skysparkle.skhron.Point
import java.util.Locale
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.expressions.Expression.coalesce
import org.maplibre.android.style.expressions.Expression.get
import org.maplibre.android.style.expressions.Expression.has
import org.maplibre.android.style.expressions.Expression.literal
import org.maplibre.android.style.expressions.Expression.not
import org.maplibre.android.style.expressions.Expression.step
import org.maplibre.android.style.expressions.Expression.stop
import org.maplibre.android.style.expressions.Expression.toColor
import org.maplibre.android.style.expressions.Expression.toString
import org.maplibre.android.style.layers.CircleLayer
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory.circleColor
import org.maplibre.android.style.layers.PropertyFactory.circleRadius
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeColor
import org.maplibre.android.style.layers.PropertyFactory.circleStrokeWidth
import org.maplibre.android.style.layers.PropertyFactory.iconAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.iconIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.iconImage
import org.maplibre.android.style.layers.PropertyFactory.textAllowOverlap
import org.maplibre.android.style.layers.PropertyFactory.textAnchor
import org.maplibre.android.style.layers.PropertyFactory.textColor
import org.maplibre.android.style.layers.PropertyFactory.textField
import org.maplibre.android.style.layers.PropertyFactory.textFont
import org.maplibre.android.style.layers.PropertyFactory.textHaloColor
import org.maplibre.android.style.layers.PropertyFactory.textHaloWidth
import org.maplibre.android.style.layers.PropertyFactory.textIgnorePlacement
import org.maplibre.android.style.layers.PropertyFactory.textMaxWidth
import org.maplibre.android.style.layers.PropertyFactory.textOffset
import org.maplibre.android.style.layers.PropertyFactory.textSize
import org.maplibre.android.style.layers.SymbolLayer
import org.maplibre.android.style.sources.GeoJsonOptions
import org.maplibre.android.style.sources.GeoJsonSource
import org.maplibre.geojson.Point as GeoPoint

/** Outlives the map view, so coming back from a place keeps the camera. */
class MapState(start: Point?, zoom: Double) {
    var center by mutableStateOf(start ?: Point(54.9, 25.0))
    var zoom by mutableStateOf(if (start == null) 5.0 else zoom)
    var bounds by mutableStateOf<LatLngBounds?>(null)
    var map by mutableStateOf<MapLibreMap?>(null)
    var failed by mutableStateOf(false)
    var attempt by mutableStateOf(0)
    var moving by mutableStateOf(false)

    fun go(p: Point, zoom: Double = maxOf(this.zoom, 14.0)) {
        center = p
        this.zoom = zoom
        map?.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(p.lat, p.lon), zoom), 700)
    }
    fun zoomBy(d: Double) { map?.animateCamera(CameraUpdateFactory.zoomBy(d), 250) }
}

private const val PLACES = "skhron-places"
private const val DOTS = "skhron-dots"
private const val CLUSTERS = "skhron-clusters"
private const val ME = "skhron-me"

private const val TOPO = """{"version":8,"glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf","sources":{"t":{"type":"raster","tileSize":256,"maxzoom":17,
"tiles":["https://a.tile.opentopomap.org/{z}/{x}/{y}.png","https://b.tile.opentopomap.org/{z}/{x}/{y}.png","https://c.tile.opentopomap.org/{z}/{x}/{y}.png"],
"attribution":"© OpenStreetMap, SRTM | © OpenTopoMap (CC-BY-SA)"}},"layers":[{"id":"t","type":"raster","source":"t"}]}"""

/** Offline fallback: an empty background that still shows places and the user. */
private fun blank(dark: Boolean) = """{"version":8,"glyphs":"https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf","sources":{},
"layers":[{"id":"bg","type":"background","paint":{"background-color":"${if (dark) "#161616" else "#EEEEEC"}"}}]}"""

private fun geoJson(points: List<Triple<Point, String, Map<String, String>>>) = buildJsonObject {
    put("type", "FeatureCollection")
    putJsonArray("features") {
        for ((p, id, props) in points) addJsonObject {
            put("type", "Feature")
            putJsonObject("geometry") { put("type", "Point"); put("coordinates", JsonArray(listOf(JsonPrimitive(p.lon), JsonPrimitive(p.lat)))) }
            putJsonObject("properties") { put("id", id); props.forEach { (k, v) -> put(k, v) } }
        }
    }
}.toString()

private fun placesJson(places: List<Place>) = geoJson(places.map {
    Triple(Point(it.lat, it.lon), it.id, mapOf("title" to it.title, "icon" to "skhron-${PlaceType.of(it.type).key}", "color" to "#%06X".format(PlaceType.of(it.type).color and 0xFFFFFF)))
})
private fun meJson(me: Point?) = geoJson(listOfNotNull(me?.let { Triple(it, "me", emptyMap()) }))

/** Map labels in the phone's language where available. */
private fun Style.localize() {
    val name = "name:${Locale.getDefault().language}"
    for (l in layers) if (l is SymbolLayer && "name" in l.textField.expression?.toString().orEmpty())
        l.setProperties(textField(coalesce(get(name), get("name"))))
}

private fun Style.addIcons(context: Context) {
    val px = (18 * context.resources.displayMetrics.density).toInt()
    for (t in PlaceType.entries) context.getDrawable(t.icon)?.mutate()?.let { d ->
        d.setTint(android.graphics.Color.WHITE)
        addImage("skhron-${t.key}", d.toBitmap(px, px))
    }
}

private fun Style.addMarkers(dark: Boolean) {
    val ink = if (dark) "#FFFFFF" else "#0A0A0A"
    val paper = if (dark) "#0A0A0A" else "#FFFFFF"
    val font = textFont(arrayOf("Noto Sans Regular"))
    addSource(GeoJsonSource(PLACES, geoJson(emptyList()), GeoJsonOptions().withCluster(true).withClusterRadius(56).withClusterMaxZoom(14)))
    addSource(GeoJsonSource(ME, geoJson(emptyList())))
    addLayer(CircleLayer("skhron-me-halo", ME).withProperties(circleRadius(17f), circleColor("rgba(37,99,235,0.18)")))
    addLayer(CircleLayer(ME, ME).withProperties(circleRadius(7f), circleColor("#2563EB"), circleStrokeColor("#FFFFFF"), circleStrokeWidth(3f)))
    addLayer(CircleLayer(DOTS, PLACES).withFilter(not(has("point_count"))).withProperties(
        circleRadius(14f), circleColor(toColor(get("color"))), circleStrokeColor("#FFFFFF"), circleStrokeWidth(2.5f)))
    addLayer(SymbolLayer("skhron-icons", PLACES).withFilter(not(has("point_count"))).withProperties(
        iconImage(get("icon")), iconAllowOverlap(true), iconIgnorePlacement(true)))
    addLayer(SymbolLayer("skhron-titles", PLACES).withFilter(not(has("point_count"))).withProperties(
        font, textField(get("title")), textSize(12f), textAnchor(Property.TEXT_ANCHOR_TOP), textOffset(arrayOf(0f, 1.5f)), textMaxWidth(9f),
        textColor(ink), textHaloColor(paper), textHaloWidth(1.6f)).apply { minZoom = 12.5f })
    addLayer(CircleLayer(CLUSTERS, PLACES).withFilter(has("point_count")).withProperties(
        circleRadius(step(get("point_count"), literal(18f), stop(10, 22f), stop(100, 27f))), circleColor(ink), circleStrokeColor(paper), circleStrokeWidth(2.5f)))
    addLayer(SymbolLayer("skhron-counts", PLACES).withFilter(has("point_count")).withProperties(
        font, textField(toString(get("point_count_abbreviated"))), textSize(14f), textColor(paper), textAllowOverlap(true), textIgnorePlacement(true)))
}

@Composable
fun MapBox(
    state: MapState, layer: Layer, places: List<Place>, me: Point?, modifier: Modifier = Modifier, interactive: Boolean = true,
    bottomInset: Dp = 0.dp, onPlace: (String) -> Unit = {}, onLongPress: (Point) -> Unit = {},
) {
    // No native map in previews and tests.
    if (LocalInspectionMode.current) { Box(modifier.background(c.line)); return }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val density = LocalDensity.current
    val tapPlace by rememberUpdatedState(onPlace)
    val longPress by rememberUpdatedState(onLongPress)
    var style by remember { mutableStateOf<Style?>(null) }

    val view = remember {
        val options = MapLibreMapOptions.createFromAttributes(context)
            .camera(CameraPosition.Builder().target(LatLng(state.center.lat, state.center.lon)).zoom(state.zoom).build())
            // TextureView clips to rounded corners and doesn't flicker in transitions.
            .textureMode(true).foregroundLoadColor(if (layer.dark) 0xFF161616.toInt() else 0xFFEEEEEC.toInt()).logoEnabled(false).compassEnabled(false).attributionGravity(Gravity.BOTTOM or Gravity.START)
        MapView(context, options).apply { onCreate(null) }
    }

    DisposableEffect(view) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> view.onStart()
                Lifecycle.Event.ON_RESUME -> view.onResume()
                Lifecycle.Event.ON_PAUSE -> view.onPause()
                Lifecycle.Event.ON_STOP -> view.onStop()
                else -> Unit
            }
        }
        view.addOnDidFailLoadingMapListener { state.failed = true }
        view.getMapAsync { map ->
            state.map = map
            map.uiSettings.apply {
                isTiltGesturesEnabled = false
                isRotateGesturesEnabled = false
                if (!interactive) setAllGesturesEnabled(false)
            }
            map.setMaxZoomPreference(19.0)
            if (interactive) {
                fun moved() {
                    val p = map.cameraPosition
                    p.target?.let { state.center = Point(it.latitude, it.longitude) }
                    state.zoom = p.zoom
                    state.bounds = map.projection.visibleRegion.latLngBounds
                }
                map.addOnCameraMoveStartedListener { state.moving = true }
                map.addOnCameraIdleListener { state.moving = false; moved() }
                map.addOnMapClickListener { at ->
                    val s = map.projection.toScreenLocation(at)
                    val r = 22 * context.resources.displayMetrics.density
                    val hit = map.queryRenderedFeatures(RectF(s.x - r, s.y - r, s.x + r, s.y + r), DOTS, CLUSTERS).minByOrNull {
                        val g = it.geometry() as? GeoPoint ?: return@minByOrNull Float.MAX_VALUE
                        val q = map.projection.toScreenLocation(LatLng(g.latitude(), g.longitude()))
                        PointF.length(q.x - s.x, q.y - s.y)
                    } ?: return@addOnMapClickListener false
                    if (hit.hasProperty("point_count")) {
                        val g = hit.geometry() as GeoPoint
                        val zoom = map.style?.getSourceAs<GeoJsonSource>(PLACES)?.getClusterExpansionZoom(hit) ?: (map.cameraPosition.zoom + 2).toInt()
                        map.animateCamera(CameraUpdateFactory.newLatLngZoom(LatLng(g.latitude(), g.longitude()), zoom + 0.3), 500)
                    } else tapPlace(hit.getStringProperty("id"))
                    true
                }
                map.addOnMapLongClickListener { longPress(Point(it.latitude, it.longitude)); true }
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            state.map = null
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) view.onPause()
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) view.onStop()
            view.onDestroy()
        }
    }

    val map = state.map
    LaunchedEffect(map, layer, state.attempt) { state.failed = false }
    LaunchedEffect(map, layer, state.attempt, state.failed) {
        style = null
        val source = when {
            state.failed -> Style.Builder().fromJson(blank(layer.dark))
            layer.url != null -> Style.Builder().fromUri(layer.url)
            else -> Style.Builder().fromJson(TOPO)
        }
        map?.setStyle(source) {
            it.localize()
            it.addIcons(context)
            it.addMarkers(layer.dark)
            style = it
        }
    }
    LaunchedEffect(map, bottomInset) {
        val px = with(density) { bottomInset.toPx() }.toInt()
        val edge = with(density) { 8.dp.toPx() }.toInt()
        map?.uiSettings?.setAttributionMargins(edge, 0, 0, px + edge)
    }
    LaunchedEffect(style, places) { style?.getSourceAs<GeoJsonSource>(PLACES)?.setGeoJson(placesJson(places)) }
    LaunchedEffect(style, me) { style?.getSourceAs<GeoJsonSource>(ME)?.setGeoJson(meJson(me)) }

    AndroidView({ view }, modifier)
}
