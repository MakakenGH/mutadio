package app.mutadio.ui.map

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import app.mutadio.R
import app.mutadio.core.geo.MapSample
import app.mutadio.core.geo.MapSampler
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.geo.WorldProjection
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The interactive dot world. Land is drawn as a field of 1.4 dp squares in
 * [app.mutadio.ui.theme.AccentPalette.dim]; stations are filled accent circles
 * whose radius grows with the square root of the cluster count. A tap within
 * 24 dp of a cluster reports it, blank taps report null, one-finger drag pans
 * and two-finger pinch zooms. Double-tap zooms around the tapped point.
 *
 * The caller owns [viewport] and must feed [onViewportChange] back in; the
 * canvas itself is stateless and survives edge wrapping without side effects.
 */
@Composable
fun WorldMapCanvas(
    dots: WorldDots,
    clusters: List<StationCluster>,
    viewport: MapViewport,
    onViewportChange: (MapViewport) -> Unit,
    onTapCluster: (StationCluster?) -> Unit,
    modifier: Modifier = Modifier,
    selected: StationCluster? = null,
) {
    val palette = LocalMutadioPalette.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val safeDrawing = WindowInsets.safeDrawing
    val safeLeft = safeDrawing.getLeft(density, layoutDirection).toFloat()
    val safeTop = safeDrawing.getTop(density).toFloat()
    val safeRight = safeDrawing.getRight(density, layoutDirection).toFloat()
    val safeBottom = safeDrawing.getBottom(density).toFloat()
    val samples = remember(dots, viewport) { MapSampler.sample(dots, viewport) }
    val hitRadiusPx = with(density) { 24.dp.toPx() }
    val labelPaint = remember(context, palette.dim, density) {
        Paint().apply {
            isAntiAlias = true
            typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono_regular)
                ?: Typeface.MONOSPACE
            color = palette.dim.toArgb()
            textSize = with(density) { 10.sp.toPx() }
        }
    }
    val currentViewport by rememberUpdatedState(viewport)
    val currentClusters by rememberUpdatedState(clusters)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnTap by rememberUpdatedState(onTapCluster)

    Canvas(
        modifier = modifier
            .testTag("world-map-canvas")
            .semantics {
                contentDescription = "World map, ${clusters.size} station clusters"
            }
            .pointerInput(Unit) {
                detectTransformGestures { centroid, pan, zoom, _ ->
                    if (size.width == 0 || size.height == 0) return@detectTransformGestures
                    val map = worldRect(size.width.toFloat(), size.height.toFloat())
                    val focusX = ((centroid.x - map.left) / map.width).coerceIn(0f, 1f)
                    val focusY = ((centroid.y - map.top) / map.height).coerceIn(0f, 1f)
                    var next = currentViewport
                    if (zoom != 1f) {
                        next = WorldProjection.zoomAround(next, zoom, focusX, focusY)
                    }
                    if (pan != Offset.Zero) {
                        next = WorldProjection.pan(
                            next,
                            dxFraction = pan.x / map.width,
                            dyFraction = pan.y / map.height,
                        )
                    }
                    if (next != currentViewport) currentOnViewportChange(next)
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { offset ->
                        if (size.width == 0 || size.height == 0) return@detectTapGestures
                        val map = worldRect(size.width.toFloat(), size.height.toFloat())
                        // The letterbox is console chrome, not map: a tap on an
                        // edge cluster's overhang must not open the sheet.
                        if (!map.contains(offset)) return@detectTapGestures
                        val hit = nearestCluster(
                            tap = offset,
                            map = map,
                            viewport = currentViewport,
                            clusters = currentClusters,
                            radiusPx = hitRadiusPx,
                        )
                        currentOnTap(hit)
                    },
                    onDoubleTap = { offset ->
                        if (size.width == 0 || size.height == 0) return@detectTapGestures
                        val map = worldRect(size.width.toFloat(), size.height.toFloat())
                        if (!map.contains(offset)) return@detectTapGestures
                        val next = WorldProjection.zoomAround(
                            currentViewport,
                            factor = 2f,
                            focusX = (offset.x - map.left) / map.width,
                            focusY = (offset.y - map.top) / map.height,
                        )
                        if (next != currentViewport) currentOnViewportChange(next)
                    },
                )
            },
    ) {
        val map = worldRect(size.width, size.height)
        // The whole screen is a dot-matrix console; the brighter land field is
        // the instrument's viewport inside it.
        drawLattice(color = palette.dim.copy(alpha = 0.30f))
        drawRect(
            color = palette.line,
            topLeft = map.topLeft,
            size = map.size,
            style = Stroke(width = 1.dp.toPx()),
        )
        drawLandField(
            samples = samples,
            map = map,
            color = palette.dim.copy(alpha = 0.55f),
        )
        clipRect(left = map.left, top = map.top, right = map.right, bottom = map.bottom) {
            drawClusters(
                clusters = clusters,
                viewport = viewport,
                accent = palette.accent,
                bright = palette.bright,
                selected = selected,
                map = map,
            )
        }
        drawBandLabels(
            map = map,
            viewport = viewport,
            paint = labelPaint,
            safeLeft = safeLeft,
            safeTop = safeTop,
            safeRight = safeRight,
            safeBottom = safeBottom,
        )
    }
}

/**
 * The largest centred 2:1 equirectangular field that fits the canvas. A phone
 * is much taller than the world, so stretching the dot field to the full
 * height would turn continents into vertical bars; letterboxing keeps the
 * deliberate dot-matrix geography (and the preview) truthful. The surrounding
 * screen remains map chrome and gesture surface.
 */
private fun worldRect(width: Float, height: Float): Rect {
    val mapWidth = if (width <= height * 2f) width else height * 2f
    val mapHeight = mapWidth / 2f
    val left = (width - mapWidth) / 2f
    val top = (height - mapHeight) / 2f
    return Rect(left = left, top = top, right = left + mapWidth, bottom = top + mapHeight)
}

/**
 * The Explore preview: the same baked world with a fixed whole-world view,
 * stride 4, no gestures and no clusters. Tapping it opens the full map.
 */
@Composable
fun WorldMapPreview(
    dots: WorldDots,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalMutadioPalette.current
    val samples = remember(dots) {
        MapSampler.sample(dots, MapViewport(), stride = 4)
    }
    val landColor = palette.dim.copy(alpha = 0.55f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(160.dp)
            .background(palette.surface)
            .border(width = 1.dp, color = palette.line)
            .semantics { contentDescription = "Open world map" }
            .terminalClickable(onClick = onOpenMap)
            .testTag("map-preview"),
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            // Keep the preview's land field at the same 2:1 aspect as the
            // full map instead of stretching it into the 160 dp card.
            drawLandField(
                samples = samples,
                map = worldRect(size.width, size.height),
                color = landColor,
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .heightIn(min = 40.dp)
                .background(palette.surface)
                .padding(horizontal = 12.dp),
            verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
        ) {
            Text(
                text = "THE WORLD",
                style = MutadioType.title,
                color = palette.accent,
            )
            Text(
                text = "TAP TO EXPLORE",
                style = MutadioType.micro,
                color = palette.dim,
            )
        }
        Text(
            text = "MAP",
            style = MutadioType.micro,
            color = palette.dim,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(12.dp),
        )
    }
}

/** A faint fixed-pitch dot lattice so the letterbox is a console, not a void. */
private fun DrawScope.drawLattice(color: Color) {
    val step = 16.dp.toPx()
    val dot = 1.2.dp.toPx()
    val points = ArrayList<Offset>()
    var x = step / 2f
    while (x < size.width) {
        var y = step / 2f
        while (y < size.height) {
            points += Offset(x, y)
            y += step
        }
        x += step
    }
    // One draw call for the whole console lattice, batched like the land
    // field, so the extra chrome dots stay cheap to render.
    drawPoints(
        points = points,
        pointMode = PointMode.Points,
        color = color,
        strokeWidth = dot,
        cap = StrokeCap.Square,
    )
}

/** Shared land-dot field for the full map and the Explore preview. */
private fun DrawScope.drawLandField(
    samples: List<MapSample>,
    map: Rect,
    color: Color,
) {
    val dot = 1.4.dp.toPx()
    val points = ArrayList<Offset>(samples.size)
    samples.forEach { sample ->
        points += Offset(
            map.left + sample.x * map.width,
            map.top + sample.y * map.height,
        )
    }
    drawPoints(
        points = points,
        pointMode = PointMode.Points,
        color = color,
        strokeWidth = dot,
        cap = StrokeCap.Square,
    )
}

/**
 * Small viewport labels, drawn outside the frame only when that space is
 * clear of the top chrome and the safe-area bottom. Short/landscape canvases
 * omit the labels rather than draw them under chrome or a display cutout.
 *
 * The values are derived from the current camera: latitude on the top-left and
 * bottom-right, longitude on the top-right and bottom-left. They therefore stay
 * truthful while panning and zooming instead of repeating the zoom-1 poles.
 */
private fun DrawScope.drawBandLabels(
    map: Rect,
    viewport: MapViewport,
    paint: Paint,
    safeLeft: Float,
    safeTop: Float,
    safeRight: Float,
    safeBottom: Float,
) {
    if (map.width <= 0f || map.height <= 0f) return
    val gap = 6.dp.toPx()
    val pad = 6.dp.toPx()
    val chrome = 56.dp.toPx()
    val textSize = paint.textSize
    val leftEdge = maxOf(map.left + pad, safeLeft + pad)
    val rightEdge = minOf(map.right - pad, size.width - safeRight - pad)

    // Only place labels outside the band when that space is clear of the top
    // bar/status area and the navigation area. A short or landscape canvas
    // keeps the frame but omits the labels rather than drawing them under
    // chrome or a cutout.
    val topBaseline = map.top - gap
    val drawTop = topBaseline - textSize >= safeTop + chrome
    val bottomBaseline = map.bottom + gap + textSize
    val drawBottom = bottomBaseline <= size.height - safeBottom

    val topLat = formatLat(WorldProjection.unproject(viewport, 0.5f, 0f).lat)
    val bottomLat = formatLat(WorldProjection.unproject(viewport, 0.5f, 1f).lat)
    val leftLon = formatLon(WorldProjection.unproject(viewport, 0f, 0.5f).lon)
    val rightLon = formatLon(WorldProjection.unproject(viewport, 1f, 0.5f).lon)

    drawContext.canvas.nativeCanvas.apply {
        if (drawTop) {
            drawText(topLat, leftEdge, topBaseline, paint)
            drawText(rightLon, rightEdge - paint.measureText(rightLon), topBaseline, paint)
        }
        if (drawBottom) {
            drawText(leftLon, leftEdge, bottomBaseline, paint)
            drawText(bottomLat, rightEdge - paint.measureText(bottomLat), bottomBaseline, paint)
        }
    }
}

private fun formatLat(lat: Double): String {
    val rounded = lat.roundToInt().coerceIn(-90, 90)
    if (rounded == 0) return "0°"
    val hemisphere = if (rounded > 0) "N" else "S"
    return "${abs(rounded)}°$hemisphere"
}

private fun formatLon(lon: Double): String {
    val rounded = lon.roundToInt()
    if (rounded == 0) return "0°"
    val hemisphere = if (rounded > 0) "E" else "W"
    return "${abs(rounded)}°$hemisphere"
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawClusters(
    clusters: List<StationCluster>,
    viewport: MapViewport,
    accent: Color,
    bright: Color,
    selected: StationCluster?,
    map: Rect,
) {
    clusters.forEach { cluster ->
        val (x, y) = WorldProjection.normalized(viewport, cluster.centerLat, cluster.centerLon)
        if (x !in 0f..1f || y !in 0f..1f) return@forEach
        val radius = (3f + sqrt(cluster.count.toFloat())).dp.toPx()
            .coerceAtMost(14.dp.toPx())
        val center = Offset(map.left + x * map.width, map.top + y * map.height)
        drawCircle(color = accent, radius = radius, center = center)
        if (selected != null && selected == cluster) {
            drawCircle(
                color = bright,
                radius = radius + 2.dp.toPx(),
                center = center,
                style = Stroke(width = 1.dp.toPx()),
            )
        }
    }
}

private fun nearestCluster(
    tap: Offset,
    map: Rect,
    viewport: MapViewport,
    clusters: List<StationCluster>,
    radiusPx: Float,
): StationCluster? {
    var best: StationCluster? = null
    var bestDistanceSq = radiusPx * radiusPx
    clusters.forEach { cluster ->
        val (x, y) = WorldProjection.normalized(viewport, cluster.centerLat, cluster.centerLon)
        if (x !in 0f..1f || y !in 0f..1f) return@forEach
        val dx = map.left + x * map.width - tap.x
        val dy = map.top + y * map.height - tap.y
        val distanceSq = dx * dx + dy * dy
        if (distanceSq <= bestDistanceSq) {
            bestDistanceSq = distanceSq
            best = cluster
        }
    }
    return best
}
