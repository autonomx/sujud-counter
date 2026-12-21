package dev.sujudcounter.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import dev.sujudcounter.R
import dev.sujudcounter.qibla.Qibla
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.CopyrightOverlay
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import org.osmdroid.views.overlay.gestures.RotationGestureOverlay
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * OpenStreetMap with the great-circle line from the user's position to the Kaaba.
 * Building outlines on the map are far more trustworthy than an indoor compass: the user
 * reads off which wall or corner the line crosses. Long-press moves the start point (GPS
 * can be tens of metres off indoors; that shifts the line sideways but not its direction).
 */
@Composable
fun QiblaMapTab(lat: Double, lon: Double) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    // Map rotation in degrees (the map is drawn turned clockwise by this much), for the needle.
    var orientation by remember { mutableFloatStateOf(0f) }
    val map = remember { createMap(context, lat, lon) { orientation = it } }

    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> map.onResume()
                Lifecycle.Event.ON_PAUSE -> map.onPause()
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        map.onResume()
        onDispose {
            lifecycle.removeObserver(observer)
            map.onPause()
            map.onDetach()
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.map_help), color = Palette.TextDim, fontSize = 14.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds()) {
            AndroidView(factory = { map }, modifier = Modifier.fillMaxSize())
            Column(Modifier.align(Alignment.TopEnd).padding(12.dp)) {
                NorthNeedle(orientation) {
                    map.controller.animateTo(map.mapCenter, map.zoomLevelDouble, 400L, 0f)
                }
                Gap(8)
                MapButton(stringResource(R.string.update_location), onClick = {
                    setStart(map, GeoPoint(lat, lon)); map.controller.animateTo(GeoPoint(lat, lon), 18.5, 600L)
                }) {
                    Icon(Icons.Filled.MyLocation, null, tint = Palette.Teal)
                }
            }
        }
    }
}

/** Reports every change of the map's rotation (gestures and animations both go through here). */
private class RotationAwareMapView(context: Context) : MapView(context) {
    // Set after construction: MapView's own constructor may already set the orientation.
    var onRotate: ((Float) -> Unit)? = null

    override fun setMapOrientation(degrees: Float, forceRedraw: Boolean) {
        super.setMapOrientation(degrees, forceRedraw)
        onRotate?.invoke(mapOrientation)
    }
}

/**
 * Round compass button: the red half of the needle always points to north on the map.
 * Tapping turns the map back to north up.
 */
@Composable
private fun NorthNeedle(orientation: Float, onClick: () -> Unit) {
    val label = stringResource(R.string.map_north_up)
    MapButton(label, onClick) {
        Box(Modifier.fillMaxSize().rotate(orientation), contentAlignment = Alignment.TopCenter) {
            Text(
                stringResource(R.string.map_north_letter), color = NeedleRed, fontSize = 10.sp,
                fontWeight = FontWeight.Bold, lineHeight = 10.sp, modifier = Modifier.padding(top = 3.dp),
            )
            // Slim needle centred on the button, so it turns about its middle.
            Canvas(Modifier.fillMaxSize().padding(horizontal = 21.dp, vertical = 15.dp)) {
                val cx = size.width / 2
                val mid = size.height / 2
                drawPath(Path().apply {
                    moveTo(cx, 0f); lineTo(size.width, mid); lineTo(0f, mid); close()
                }, NeedleRed)
                drawPath(Path().apply {
                    moveTo(cx, size.height); lineTo(size.width, mid); lineTo(0f, mid); close()
                }, Palette.Text)
            }
        }
    }
}

private val NeedleRed = Color(0xFFE5484D)

@Composable
private fun MapButton(label: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier.size(52.dp).shadow(4.dp, CircleShape).clip(CircleShape)
            .background(Palette.Card.copy(alpha = 0.92f))
            .clickable(onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { content() }
}

private const val LINE_TAG = "qibla-line"
private const val MARKER_TAG = "me"

private fun createMap(context: Context, lat: Double, lon: Double, onRotate: (Float) -> Unit): MapView {
    Configuration.getInstance().apply {
        load(context, context.getSharedPreferences("osmdroid", Context.MODE_PRIVATE))
        // OSM's tile policy requires an identifying user agent.
        userAgentValue = context.packageName
    }
    val start = GeoPoint(lat, lon)
    return RotationAwareMapView(context).apply {
        this.onRotate = onRotate
        clipToOutline = true
        outlineProvider = android.view.ViewOutlineProvider.BOUNDS
        setTileSource(TileSourceFactory.MAPNIK)
        setMultiTouchControls(true)
        zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
        maxZoomLevel = 20.0
        controller.setZoom(18.5)
        controller.setCenter(start)
        overlays.add(RotationGestureOverlay(this).apply { isEnabled = true })
        overlays.add(CopyrightOverlay(context))
        overlays.add(MapEventsOverlay(object : MapEventsReceiver {
            override fun singleTapConfirmedHelper(p: GeoPoint?) = false
            override fun longPressHelper(p: GeoPoint?): Boolean {
                p?.let { setStart(this@apply, it) }
                return true
            }
        }))
        setStart(this, start)
    }
}

/** (Re)draws the Qibla line and the position marker from [start]. */
private fun setStart(map: MapView, start: GeoPoint) {
    map.overlays.removeAll { (it is Polyline && it.id == LINE_TAG) || (it is Marker && it.id == MARKER_TAG) }
    val line = Polyline(map).apply {
        id = LINE_TAG
        setPoints(greatCircle(start.latitude, start.longitude, Qibla.KAABA_LAT, Qibla.KAABA_LON))
        outlinePaint.color = android.graphics.Color.rgb(0, 163, 131)
        outlinePaint.strokeWidth = 10f
        outlinePaint.strokeCap = android.graphics.Paint.Cap.ROUND
        infoWindow = null
    }
    val marker = Marker(map).apply {
        id = MARKER_TAG
        position = start
        icon = positionDot(map.context)
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        infoWindow = null
    }
    map.overlays.add(line)
    map.overlays.add(marker)
    map.invalidate()
}

/** White dot with a teal ring, the same teal as the line. */
private fun positionDot(context: Context) = android.graphics.drawable.GradientDrawable().apply {
    val px = (18 * context.resources.displayMetrics.density).toInt()
    shape = android.graphics.drawable.GradientDrawable.OVAL
    setColor(android.graphics.Color.WHITE)
    setStroke(px / 4, android.graphics.Color.rgb(0, 163, 131))
    setSize(px, px)
}

/**
 * Points along the great circle. Dense near the start (where the user reads the direction
 * against buildings), sparser further out.
 */
private fun greatCircle(lat1: Double, lon1: Double, lat2: Double, lon2: Double): List<GeoPoint> {
    val p1 = Math.toRadians(lat1); val l1 = Math.toRadians(lon1)
    val p2 = Math.toRadians(lat2); val l2 = Math.toRadians(lon2)
    val d = 2 * asin(kotlin.math.sqrt(
        sin((p2 - p1) / 2).let { it * it } + cos(p1) * cos(p2) * sin((l2 - l1) / 2).let { it * it }
    ))
    val fractions = (0..50).map { it / 50.0 * 0.0005 } + (1..400).map { 0.0005 + it / 400.0 * 0.9995 }
    return fractions.map { f ->
        val a = sin((1 - f) * d) / sin(d)
        val b = sin(f * d) / sin(d)
        val x = a * cos(p1) * cos(l1) + b * cos(p2) * cos(l2)
        val y = a * cos(p1) * sin(l1) + b * cos(p2) * sin(l2)
        val z = a * sin(p1) + b * sin(p2)
        GeoPoint(Math.toDegrees(atan2(z, kotlin.math.sqrt(x * x + y * y))), Math.toDegrees(atan2(y, x)))
    }
}
