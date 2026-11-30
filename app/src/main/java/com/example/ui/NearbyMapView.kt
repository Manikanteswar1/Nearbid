package com.example.ui

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.view.MotionEvent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.Bounty
import com.example.data.GeoUtils
import com.example.data.NearbyRadiusFilter
import com.example.data.formatCurrency
import com.example.ui.theme.NearBidThemeTokens
import com.example.viewmodel.UserLocationState
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.tileprovider.tilesource.ITileSource
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.BoundingBox
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon
import org.osmdroid.views.overlay.Polyline
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val DEFAULT_MAP_CENTER = GeoPoint(12.9716, 77.5946)

internal enum class OsmMapStyle(
    val label: String,
    val attribution: String
) {
    STREET("OpenStreetMap", "© OpenStreetMap contributors"),
    TOPO("Topo", "© OpenTopoMap • OSM"),
    SATELLITE("Satellite", "© Esri World Imagery");

    fun next(): OsmMapStyle = when (this) {
        STREET -> TOPO
        TOPO -> SATELLITE
        SATELLITE -> STREET
    }

    fun toTileSource(): ITileSource = when (this) {
        STREET -> TileSourceFactory.MAPNIK
        TOPO -> TileSourceFactory.OpenTopo
        SATELLITE -> object : OnlineTileSourceBase(
            "EsriWorldImagery",
            0,
            18,
            256,
            ".jpg",
            arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/"),
            attribution
        ) {
            override fun getTileURLString(pMapTileIndex: Long): String {
                val z = MapTileIndex.getZoom(pMapTileIndex)
                val x = MapTileIndex.getX(pMapTileIndex)
                val y = MapTileIndex.getY(pMapTileIndex)
                return "$baseUrl$z/$y/$x"
            }
        }
    }
}

internal object OsmMapUtils {
    fun zoomForRadius(radiusFilter: NearbyRadiusFilter): Double = when (radiusFilter) {
        NearbyRadiusFilter.KM_2 -> 14.5
        NearbyRadiusFilter.KM_5 -> 13.2
        NearbyRadiusFilter.KM_15 -> 11.6
        NearbyRadiusFilter.ALL -> 13.0
    }

    /**
     * Applies a tiny deterministic spiral offset (~20m) if multiple tasks share the exact
     * same latitude/longitude so every task pin remains individually visible and tappable.
     */
    fun deoverlapCoordinates(coords: List<Pair<Double, Double>>): List<Pair<Double, Double>> {
        val placed = mutableListOf<Pair<Double, Double>>()
        return coords.map { (lat, lng) ->
            val duplicateCount = placed.count { (pLat, pLng) ->
                abs(pLat - lat) < 0.00008 && abs(pLng - lng) < 0.00008
            }
            val adjusted = if (duplicateCount == 0) {
                lat to lng
            } else {
                val angleRad = duplicateCount * 2.0 * PI / 6.0
                val radiusDeg = 0.00022 * ((duplicateCount + 5) / 6)
                (lat + sin(angleRad) * radiusDeg) to (lng + cos(angleRad) * radiusDeg)
            }
            placed.add(adjusted)
            adjusted
        }
    }
}

private fun ensureOsmConfigured(context: Context) {
    val appContext = context.applicationContext
    val config = Configuration.getInstance()
    config.userAgentValue = "NearBid/1.0 (${appContext.packageName})"
    // Store tile cache inside internal cacheDir so zero external storage permissions are required
    val baseDir = File(appContext.cacheDir, "osmdroid_free").apply { mkdirs() }
    val tileDir = File(baseDir, "tiles").apply { mkdirs() }
    // Clean up any legacy tile cache from prior versions
    runCatching { File(appContext.cacheDir, "osmdroid").deleteRecursively() }
    config.osmdroidBasePath = baseDir
    config.osmdroidTileCache = tileDir
    config.tileFileSystemCacheMaxBytes = 40L * 1024L * 1024L
    config.tileFileSystemCacheTrimBytes = 25L * 1024L * 1024L
}

@SuppressLint("ClickableViewAccessibility")
@Composable
fun NearbyMapView(
    bounties: List<Bounty>,
    locationState: UserLocationState,
    radiusFilter: NearbyRadiusFilter,
    onRequestLocation: () -> Unit,
    onOpenBounty: (Bounty) -> Unit,
    isFullScreen: Boolean = false,
    onToggleFullScreen: (() -> Unit)? = null,
    onMapTouchStateChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val onSecondaryColor = MaterialTheme.colorScheme.onSecondary
    val surfaceColor = MaterialTheme.colorScheme.surface
    val onSurfaceColor = MaterialTheme.colorScheme.onSurface

    val primaryArgb = primaryColor.toArgb()
    val onPrimaryArgb = onPrimaryColor.toArgb()
    val secondaryArgb = secondaryColor.toArgb()
    val onSecondaryArgb = onSecondaryColor.toArgb()
    val surfaceArgb = surfaceColor.toArgb()
    val onSurfaceArgb = onSurfaceColor.toArgb()

    val geocodedBounties = remember(bounties) {
        bounties.filter { GeoUtils.hasValidCoordinates(it.latitude, it.longitude) }
    }
    val pinCoordinates = remember(geocodedBounties) {
        OsmMapUtils.deoverlapCoordinates(geocodedBounties.map { it.latitude to it.longitude })
    }
    val userGeoPoint = remember(locationState.hasGpsFix, locationState.latitude, locationState.longitude) {
        if (locationState.hasGpsFix && GeoUtils.hasValidCoordinates(locationState.latitude, locationState.longitude)) {
            GeoPoint(locationState.latitude, locationState.longitude)
        } else {
            null
        }
    }

    var selectedBountyId by remember(bounties) {
        mutableStateOf(
            geocodedBounties.firstOrNull()?.id ?: bounties.firstOrNull()?.id
        )
    }
    var showTasksCarousel by remember { mutableStateOf(true) }
    var mapStyle by remember { mutableStateOf(OsmMapStyle.STREET) }
    var hasAutoCenteredOnUser by remember { mutableStateOf(false) }
    var hasAutoFittedPins by remember { mutableStateOf(false) }
    val tasksListState = rememberLazyListState()

    val latestTouchCallback by rememberUpdatedState(onMapTouchStateChanged)

    val initialCenter = remember(userGeoPoint, geocodedBounties) {
        userGeoPoint
            ?: geocodedBounties.firstOrNull()?.let { GeoPoint(it.latitude, it.longitude) }
            ?: DEFAULT_MAP_CENTER
    }

    val mapView = remember(context) {
        ensureOsmConfigured(context)
        MapView(context).apply {
            setTileSource(OsmMapStyle.STREET.toTileSource())
            setUseDataConnection(true)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 4.0
            maxZoomLevel = 19.0
            isHorizontalMapRepetitionEnabled = false
            isVerticalMapRepetitionEnabled = false
            controller.setZoom(OsmMapUtils.zoomForRadius(radiusFilter))
            controller.setCenter(initialCenter)
            setOnTouchListener { view, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        latestTouchCallback(true)
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        view.parent?.requestDisallowInterceptTouchEvent(false)
                        latestTouchCallback(false)
                    }
                }
                false
            }
        }
    }

    // Properly tie OSMDroid lifecycle to Compose lifecycle owner
    DisposableEffect(lifecycleOwner, mapView) {
        mapView.onResume()
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            latestTouchCallback(false)
            mapView.onPause()
            mapView.onDetach()
        }
    }

    // Apply tile source changes when user switches map layers
    LaunchedEffect(mapStyle) {
        mapView.setTileSource(mapStyle.toTileSource())
        mapView.invalidate()
    }

    // Auto-center smoothly on the user's real location as soon as GPS resolves
    LaunchedEffect(userGeoPoint) {
        if (userGeoPoint != null && !hasAutoCenteredOnUser) {
            hasAutoCenteredOnUser = true
            mapView.controller.animateTo(
                userGeoPoint,
                OsmMapUtils.zoomForRadius(radiusFilter),
                650L
            )
        }
    }

    // Adjust zoom when radius filter changes
    LaunchedEffect(radiusFilter, userGeoPoint) {
        if (userGeoPoint != null && hasAutoCenteredOnUser) {
            mapView.controller.animateTo(
                userGeoPoint,
                OsmMapUtils.zoomForRadius(radiusFilter),
                500L
            )
        }
    }

    // Keep horizontal nearby-tasks carousel synced whenever a pin is tapped on the map
    LaunchedEffect(selectedBountyId, bounties) {
        val targetId = selectedBountyId ?: return@LaunchedEffect
        val idx = bounties.indexOfFirst { it.id == targetId }
        if (idx >= 0) {
            runCatching { tasksListState.animateScrollToItem(idx) }
        }
    }

    // Rebuild OSMDroid overlays whenever pins, selection, user location, or radius change
    LaunchedEffect(
        geocodedBounties,
        pinCoordinates,
        selectedBountyId,
        userGeoPoint,
        radiusFilter,
        primaryArgb,
        secondaryArgb,
        surfaceArgb
    ) {
        val density = context.resources.displayMetrics.density
        mapView.overlays.clear()

        // 1. Tap empty map space to toggle the bottom nearby tasks carousel
        mapView.overlays.add(
            MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                    showTasksCarousel = false
                    return true
                }

                override fun longPressHelper(p: GeoPoint?): Boolean = false
            })
        )

        // 2. Translucent search radius circle around user's current location
        if (userGeoPoint != null) {
            val radiusMeters = (radiusFilter.maxKm ?: 5.0) * 1000.0
            val radiusCircle = Polygon(mapView).apply {
                points = Polygon.pointsAsCircle(userGeoPoint, radiusMeters)
                fillPaint.color = withAlpha(primaryArgb, 24)
                outlinePaint.color = withAlpha(primaryArgb, 130)
                outlinePaint.strokeWidth = 2.5f * density
                infoWindow = null
                setOnClickListener { _, _, _ -> false }
            }
            mapView.overlays.add(radiusCircle)
        }

        // 3. Dashed route connector from user GPS to selected task pin
        val selectedIndex = geocodedBounties.indexOfFirst { it.id == selectedBountyId }
        if (userGeoPoint != null && selectedIndex >= 0) {
            val (sLat, sLng) = pinCoordinates[selectedIndex]
            val routeLine = Polyline(mapView).apply {
                setPoints(listOf(userGeoPoint, GeoPoint(sLat, sLng)))
                outlinePaint.color = secondaryArgb
                outlinePaint.strokeWidth = 3.5f * density
                outlinePaint.style = Paint.Style.STROKE
                outlinePaint.strokeCap = Paint.Cap.ROUND
                outlinePaint.pathEffect = DashPathEffect(floatArrayOf(14f * density, 9f * density), 0f)
                infoWindow = null
            }
            mapView.overlays.add(routeLine)
        }

        // 4. User GPS beacon ("YOU")
        if (userGeoPoint != null) {
            val userMarker = Marker(mapView).apply {
                position = userGeoPoint
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                icon = createUserBeaconDrawable(context, primaryArgb, onPrimaryArgb)
                title = "Your location"
                infoWindow = null
                setOnMarkerClickListener { _, _ ->
                    mapView.controller.animateTo(userGeoPoint, 15.0, 450L)
                    true
                }
            }
            mapView.overlays.add(userMarker)
        }

        // 5. Interactive service request price-tag pins (draw selected pin last so it sits on top)
        val orderedIndices = geocodedBounties.indices.sortedBy { idx ->
            if (geocodedBounties[idx].id == selectedBountyId) 1 else 0
        }
        orderedIndices.forEach { idx ->
            val bounty = geocodedBounties[idx]
            val (lat, lng) = pinCoordinates[idx]
            val isSelected = bounty.id == selectedBountyId
            val pinPoint = GeoPoint(lat, lng)
            val marker = Marker(mapView).apply {
                position = pinPoint
                setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                icon = createPricePinDrawable(
                    context = context,
                    priceLabel = formatCurrency(bounty.budgetAmount),
                    categoryBadge = bounty.categoryEnum.shortLabel.take(1).uppercase(),
                    isSelected = isSelected,
                    primaryArgb = primaryArgb,
                    secondaryArgb = secondaryArgb,
                    onSecondaryArgb = onSecondaryArgb,
                    surfaceArgb = surfaceArgb,
                    onSurfaceArgb = onSurfaceArgb
                )
                title = bounty.title
                infoWindow = null
                setOnMarkerClickListener { _, _ ->
                    selectedBountyId = bounty.id
                    showTasksCarousel = true
                    mapView.controller.animateTo(pinPoint)
                    true
                }
            }
            mapView.overlays.add(marker)
        }

        mapView.invalidate()
    }

    val fitAllPins: () -> Unit = {
        val points = buildList {
            if (userGeoPoint != null) add(userGeoPoint)
            pinCoordinates.forEach { (lat, lng) -> add(GeoPoint(lat, lng)) }
        }
        runCatching {
            when {
                points.size >= 2 -> {
                    val rawBox = BoundingBox.fromGeoPointsSafe(points)
                    val latSpan = (rawBox.latNorth - rawBox.latSouth).coerceAtLeast(0.008)
                    val lonSpan = (rawBox.lonEast - rawBox.lonWest).coerceAtLeast(0.008)
                    val paddedBox = BoundingBox(
                        (rawBox.latNorth + latSpan * 0.25).coerceAtMost(85.0),
                        (rawBox.lonEast + lonSpan * 0.25).coerceAtMost(180.0),
                        (rawBox.latSouth - latSpan * 0.35).coerceAtLeast(-85.0),
                        (rawBox.lonWest - lonSpan * 0.25).coerceAtLeast(-180.0)
                    )
                    mapView.zoomToBoundingBox(paddedBox, true, 96)
                }
                points.size == 1 -> {
                    mapView.controller.animateTo(points.first(), 14.5, 550L)
                }
                else -> {
                    mapView.controller.animateTo(DEFAULT_MAP_CENTER, 12.5, 550L)
                }
            }
        }
    }

    // Auto-fit all nearby task pins as soon as coordinates load so every pin is visible on map open
    LaunchedEffect(geocodedBounties.size, userGeoPoint) {
        if (!hasAutoFittedPins && geocodedBounties.isNotEmpty()) {
            hasAutoFittedPins = true
            mapView.post { fitAllPins() }
        }
    }

    val mapShape = if (isFullScreen) RoundedCornerShape(0.dp) else RoundedCornerShape(24.dp)
    val containerModifier = if (isFullScreen) {
        modifier.fillMaxSize()
    } else {
        modifier
            .fillMaxWidth()
            .height(500.dp)
    }

    Surface(
        shape = mapShape,
        border = if (isFullScreen) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = if (isFullScreen) 0.dp else 2.dp,
        modifier = containerModifier.testTag("nearby_interactive_map")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("osm_map_canvas")
            )

            // Top Floating Status Strip (Current Location + Task Count + Active Layer)
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NearMe,
                        contentDescription = null,
                        tint = primaryColor,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = buildString {
                            append("${geocodedBounties.size} pinned")
                            if (bounties.size > geocodedBounties.size) {
                                append(" (${bounties.size} total)")
                            }
                            if (locationState.areaName.isNotBlank()) {
                                append(" • ${locationState.areaName}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Right Side Floating Map Controls
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                if (onToggleFullScreen != null) {
                    FilledTonalIconButton(
                        onClick = onToggleFullScreen,
                        modifier = Modifier
                            .size(44.dp)
                            .shadow(3.dp, CircleShape)
                            .testTag("map_toggle_fullscreen")
                    ) {
                        Icon(
                            imageVector = if (isFullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                            contentDescription = if (isFullScreen) "Exit full screen map" else "Expand full screen map",
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                FilledTonalIconButton(
                    onClick = { mapStyle = mapStyle.next() },
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(3.dp, CircleShape)
                        .testTag("map_layer_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Layers,
                        contentDescription = "Switch map layer (${mapStyle.label})",
                        modifier = Modifier.size(20.dp)
                    )
                }
                FilledTonalIconButton(
                    onClick = { mapView.controller.zoomIn() },
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(3.dp, CircleShape)
                        .testTag("map_zoom_in")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Zoom in", modifier = Modifier.size(20.dp))
                }
                FilledTonalIconButton(
                    onClick = { mapView.controller.zoomOut() },
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(3.dp, CircleShape)
                        .testTag("map_zoom_out")
                ) {
                    Icon(Icons.Rounded.Remove, contentDescription = "Zoom out", modifier = Modifier.size(20.dp))
                }
                FilledTonalIconButton(
                    onClick = fitAllPins,
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(3.dp, CircleShape)
                        .testTag("map_fit_all")
                ) {
                    Icon(Icons.Rounded.FitScreen, contentDescription = "Fit all tasks on map", modifier = Modifier.size(20.dp))
                }
                FilledTonalIconButton(
                    onClick = {
                        onRequestLocation()
                        if (userGeoPoint != null) {
                            mapView.controller.animateTo(userGeoPoint, 15.0, 550L)
                        }
                    },
                    modifier = Modifier
                        .size(44.dp)
                        .shadow(3.dp, CircleShape)
                        .testTag("map_recenter")
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = "Center on my GPS location", modifier = Modifier.size(20.dp))
                }
            }

            // Bottom Overlay: OSM Attribution + Collapsible All Nearby Tasks Carousel
            if (bounties.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f)
                        ) {
                            Text(
                                text = "${mapStyle.label} • ${mapStyle.attribution}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                            )
                        }

                        Surface(
                            onClick = { showTasksCarousel = !showTasksCarousel },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
                            shadowElevation = 3.dp,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.testTag("map_toggle_tasks_list")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Nearby Tasks (${bounties.size})",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = if (showTasksCarousel) Icons.Rounded.ExpandMore else Icons.Rounded.ExpandLess,
                                    contentDescription = if (showTasksCarousel) "Hide nearby tasks list" else "Show nearby tasks list",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    if (showTasksCarousel) {
                        LazyRow(
                            state = tasksListState,
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("map_nearby_tasks_carousel")
                        ) {
                            itemsIndexed(bounties, key = { _, b -> b.id }) { index, bounty ->
                                val distKm = GeoUtils.distanceKm(
                                    locationState.latitude,
                                    locationState.longitude,
                                    bounty.latitude,
                                    bounty.longitude
                                )
                                val isSelected = bounty.id == selectedBountyId
                                MapBountyCarouselCard(
                                    bounty = bounty,
                                    distanceKm = distKm,
                                    positionIndex = index + 1,
                                    totalCount = bounties.size,
                                    isSelected = isSelected,
                                    onFocusPin = {
                                        selectedBountyId = bounty.id
                                        val pinIdx = geocodedBounties.indexOfFirst { it.id == bounty.id }
                                        if (pinIdx >= 0) {
                                            val (pLat, pLng) = pinCoordinates[pinIdx]
                                            mapView.controller.animateTo(GeoPoint(pLat, pLng), 15.0, 450L)
                                        }
                                    },
                                    onOpenBounty = { onOpenBounty(bounty) }
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, bottom = 10.dp)
                ) {
                    Text(
                        text = "${mapStyle.label} • ${mapStyle.attribution}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 16.dp, end = 16.dp, bottom = 38.dp)
                ) {
                    Text(
                        text = "No open tasks in this radius yet. Switch to All Nearby or post a task!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

private fun withAlpha(argb: Int, alpha: Int): Int {
    return AndroidColor.argb(
        alpha.coerceIn(0, 255),
        AndroidColor.red(argb),
        AndroidColor.green(argb),
        AndroidColor.blue(argb)
    )
}

private fun createUserBeaconDrawable(
    context: Context,
    primaryArgb: Int,
    onPrimaryArgb: Int
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val sizePx = (48f * d).toInt().coerceAtLeast(48)
    val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)
    val cx = sizePx / 2f
    val cy = sizePx / 2f

    // Soft outer pulse halo
    val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = withAlpha(primaryArgb, 55)
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 20f * d, haloPaint)

    // Crisp white border ring
    val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = AndroidColor.WHITE
        style = Paint.Style.FILL
        setShadowLayer(3f * d, 0f, 1.5f * d, AndroidColor.argb(70, 0, 0, 0))
    }
    canvas.drawCircle(cx, cy, 12.5f * d, borderPaint)

    // Inner primary GPS dot
    val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = primaryArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 9.5f * d, dotPaint)

    // Subtle center highlight
    val centerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = onPrimaryArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(cx, cy, 3f * d, centerPaint)

    return BitmapDrawable(context.resources, bitmap)
}

private fun createPricePinDrawable(
    context: Context,
    priceLabel: String,
    categoryBadge: String,
    isSelected: Boolean,
    primaryArgb: Int,
    secondaryArgb: Int,
    onSecondaryArgb: Int,
    surfaceArgb: Int,
    onSurfaceArgb: Int
): BitmapDrawable {
    val d = context.resources.displayMetrics.density
    val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = (if (isSelected) 13.5f else 12.5f) * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (isSelected) onSecondaryArgb else onSurfaceArgb
    }
    val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = 10.5f * d
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        color = if (isSelected) secondaryArgb else AndroidColor.WHITE
        textAlign = Paint.Align.CENTER
    }

    val textWidth = textPaint.measureText(priceLabel)
    val badgeRadius = 9f * d
    val padH = 10f * d
    val gap = 6f * d
    val pillHeight = (if (isSelected) 32f else 28f) * d
    val pillWidth = padH + badgeRadius * 2f + gap + textWidth + padH
    val pointerHeight = 7f * d
    val shadowPad = 5f * d

    val totalW = (pillWidth + shadowPad * 2f).toInt().coerceAtLeast(40)
    val totalH = (pillHeight + pointerHeight + shadowPad * 2f).toInt().coerceAtLeast(36)

    val bitmap = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(bitmap)

    val pillRect = RectF(
        shadowPad,
        shadowPad,
        shadowPad + pillWidth,
        shadowPad + pillHeight
    )
    val cornerR = pillHeight / 2f

    // Background pill + bottom pointer notch
    val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) secondaryArgb else surfaceArgb
        style = Paint.Style.FILL
        setShadowLayer(
            (if (isSelected) 4.5f else 3f) * d,
            0f,
            2f * d,
            AndroidColor.argb(if (isSelected) 115 else 80, 0, 0, 0)
        )
    }

    val pointerPath = Path().apply {
        val midX = totalW / 2f
        moveTo(midX - 6f * d, pillRect.bottom - 1.5f * d)
        lineTo(midX, pillRect.bottom + pointerHeight)
        lineTo(midX + 6f * d, pillRect.bottom - 1.5f * d)
        close()
    }
    canvas.drawPath(pointerPath, bgPaint)
    canvas.drawRoundRect(pillRect, cornerR, cornerR, bgPaint)

    // Crisp border outline
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) AndroidColor.WHITE else primaryArgb
        style = Paint.Style.STROKE
        strokeWidth = (if (isSelected) 2f else 1.5f) * d
    }
    canvas.drawRoundRect(pillRect, cornerR, cornerR, strokePaint)

    // Small circular category badge on the left
    val badgeCx = pillRect.left + padH + badgeRadius
    val badgeCy = pillRect.centerY()
    val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = if (isSelected) AndroidColor.WHITE else primaryArgb
        style = Paint.Style.FILL
    }
    canvas.drawCircle(badgeCx, badgeCy, badgeRadius, badgeBgPaint)
    val badgeMetrics = badgeTextPaint.fontMetrics
    val badgeBaseline = badgeCy - (badgeMetrics.ascent + badgeMetrics.descent) / 2f
    canvas.drawText(categoryBadge, badgeCx, badgeBaseline, badgeTextPaint)

    // Budget price label
    val textX = badgeCx + badgeRadius + gap
    val textMetrics = textPaint.fontMetrics
    val textBaseline = pillRect.centerY() - (textMetrics.ascent + textMetrics.descent) / 2f
    canvas.drawText(priceLabel, textX, textBaseline, textPaint)

    return BitmapDrawable(context.resources, bitmap)
}

@Composable
private fun MapBountyCarouselCard(
    bounty: Bounty,
    distanceKm: Double?,
    positionIndex: Int,
    totalCount: Int,
    isSelected: Boolean,
    onFocusPin: () -> Unit,
    onOpenBounty: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val travelEst = GeoUtils.formatTravelEstimate(distanceKm)
    val hasTaskCoords = GeoUtils.hasValidCoordinates(bounty.latitude, bounty.longitude)
    val statusColors = NearBidThemeTokens.statusColors

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isSelected) 8.dp else 4.dp,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = modifier
            .width(296.dp)
            .clickable(onClick = onFocusPin)
            .testTag("map_task_card_${bounty.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = bounty.categoryEnum.shortLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (hasTaskCoords) statusColors.successContainer else MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = if (hasTaskCoords) {
                                buildString {
                                    append(GeoUtils.formatDistance(distanceKm))
                                    if (travelEst != null) append(" • $travelEst")
                                }
                            } else {
                                "Area only"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (hasTaskCoords) statusColors.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "$positionIndex/$totalCount",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(6.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                    Text(
                        text = bounty.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Rounded.LocationOn,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(2.dp))
                        Text(
                            text = bounty.areaName.ifBlank { "Local area" },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (bounty.bidCount > 0L) {
                        Text(
                            text = "${bounty.bidCount} bid${if (bounty.bidCount == 1L) "" else "s"} • Best ${formatCurrency(bounty.lowestBidAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (hasTaskCoords) {
                        FilledTonalIconButton(
                            onClick = {
                                val geoUri = Uri.parse(
                                    "geo:${bounty.latitude},${bounty.longitude}?q=${bounty.latitude},${bounty.longitude}(${Uri.encode(bounty.title)})"
                                )
                                val opened = runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, geoUri))
                                }.isSuccess
                                if (!opened) {
                                    val osmWebUri = Uri.parse(
                                        "https://www.openstreetmap.org/directions?to=${bounty.latitude},${bounty.longitude}"
                                    )
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, osmWebUri))
                                    }
                                }
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("map_directions_button_${bounty.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Directions,
                                contentDescription = "Open directions in map app",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Button(
                        onClick = onOpenBounty,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("map_open_bounty_button_${bounty.id}")
                    ) {
                        Text(formatCurrency(bounty.budgetAmount), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.width(3.dp))
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowForward,
                            contentDescription = "Open task",
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}
