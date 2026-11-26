package app.mutadio.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.mutadio.core.geo.MapSample
import app.mutadio.core.geo.MapSampler
import app.mutadio.core.geo.MapViewport
import app.mutadio.core.geo.StationCluster
import app.mutadio.core.geo.WorldDots
import app.mutadio.core.geo.WorldProjection
import app.mutadio.ui.common.terminalClickable
import app.mutadio.ui.theme.LocalMutadioPalette
import app.mutadio.ui.theme.MutadioType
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
    val samples = remember(dots, viewport) { MapSampler.sample(dots, viewport) }
    val hitRadiusPx = with(LocalDensity.current) { 24.dp.toPx() }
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
        val frameWidth = 1.dp.toPx()
        drawLine(
            color = palette.line,
            start = Offset(0f, map.top),
            end = Offset(size.width, map.top),
            strokeWidth = frameWidth,
        )
        drawLine(
            color = palette.line,
            start = Offset(0f, map.bottom),
            end = Offset(size.width, map.bottom),
            strokeWidth = frameWidth,
        )
        drawLandDots(samples = samples, color = palette.dim.copy(alpha = 0.55f), map = map)
        drawClusters(
            clusters = clusters,
            viewport = viewport,
            accent = palette.accent,
            bright = palette.bright,
            selected = selected,
            map = map,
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
            val dot = 1.4.dp.toPx()
            samples.forEach { sample ->
                drawRect(
                    color = landColor,
                    topLeft = Offset(
                        sample.x * size.width - dot / 2f,
                        sample.y * size.height - dot / 2f,
                    ),
                    size = Size(dot, dot),
                )
            }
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

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLandDots(
    samples: List<MapSample>,
    color: Color,
    map: Rect,
) {
    val dot = 1.4.dp.toPx()
    samples.forEach { sample ->
        drawRect(
            color = color,
            topLeft = Offset(
                map.left + sample.x * map.width - dot / 2f,
                map.top + sample.y * map.height - dot / 2f,
            ),
            size = Size(dot, dot),
        )
    }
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
        if (x !in -0.05f..1.05f || y !in -0.05f..1.05f) return@forEach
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
        if (x !in -0.1f..1.1f || y !in -0.1f..1.1f) return@forEach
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
