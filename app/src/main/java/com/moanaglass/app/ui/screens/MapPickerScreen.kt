package com.moanaglass.app.ui.screens

import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.OvalShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.moanaglass.app.engine.FishingSpot
import com.moanaglass.app.engine.MarineDataRepository
import com.moanaglass.app.engine.NzPresetSpots
import com.moanaglass.app.engine.SpotType
import com.moanaglass.app.ui.components.LiquidGlassCard
import com.moanaglass.app.ui.components.LiquidGlassPill
import com.moanaglass.app.ui.components.PulsingStatusDot
import com.moanaglass.app.ui.theme.GlassCyan
import com.moanaglass.app.ui.theme.GlassEmerald
import com.moanaglass.app.ui.theme.GlassTextMuted
import com.moanaglass.app.ui.theme.GlassTextPrimary
import com.moanaglass.app.ui.theme.GlassTextSecondary
import kotlinx.coroutines.launch
import org.osmdroid.config.Configuration
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.util.Locale

import androidx.compose.runtime.rememberUpdatedState
import org.osmdroid.tileprovider.MapTileProviderBasic
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.overlay.TilesOverlay

private fun createEsriDarkBaseTileSource(): OnlineTileSourceBase = object : OnlineTileSourceBase(
    "EsriDarkGrayBase",
    2,
    15,
    256,
    ".jpg",
    arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Base/MapServer/tile/"),
    "© Esri, HERE, Garmin, OpenStreetMap contributors"
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "$baseUrl$z/$y/$x"
    }
}

private fun createEsriDarkReferenceTileSource(): OnlineTileSourceBase = object : OnlineTileSourceBase(
    "EsriDarkGrayRef",
    2,
    15,
    256,
    ".png",
    arrayOf("https://services.arcgisonline.com/ArcGIS/rest/services/Canvas/World_Dark_Gray_Reference/MapServer/tile/"),
    "© Esri"
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        val z = MapTileIndex.getZoom(pMapTileIndex)
        val y = MapTileIndex.getY(pMapTileIndex)
        val x = MapTileIndex.getX(pMapTileIndex)
        return "$baseUrl$z/$y/$x"
    }
}

@Composable
fun MapPickerScreen(
    initialSpot: FishingSpot,
    selectedSpotType: SpotType,
    onSpotTypeChange: (SpotType) -> Unit,
    onOpenSettings: () -> Unit,
    onConfirmSpot: (FishingSpot) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val latestSpotType by rememberUpdatedState(selectedSpotType)

    var pinnedSpot by remember { mutableStateOf(initialSpot) }
    var searchQuery by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf<List<FishingSpot>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }

    // Configure OSMDroid strictly inside app-private cacheDir (ZERO external storage!)
    val mapView = remember {
        val osmBase = File(context.cacheDir, "osmdroid_v3").apply { mkdirs() }
        val osmTiles = File(osmBase, "tiles").apply { mkdirs() }
        val osmPrefs = context.getSharedPreferences("osmdroid_prefs", android.content.Context.MODE_PRIVATE)
        Configuration.getInstance().apply {
            load(context, osmPrefs)
            userAgentValue = context.packageName
            osmdroidBasePath = osmBase
            osmdroidTileCache = osmTiles
            tileFileSystemCacheMaxBytes = 40L * 1024L * 1024L
        }

        MapView(context).apply {
            setTileSource(createEsriDarkBaseTileSource())
            setUseDataConnection(true)
            setMultiTouchControls(true)
            isTilesScaledToDpi = true
            isHorizontalMapRepetitionEnabled = true
            isVerticalMapRepetitionEnabled = false
            setBackgroundColor(AndroidColor.parseColor("#181C22"))
            overlayManager.tilesOverlay.loadingBackgroundColor = AndroidColor.parseColor("#181C22")
            overlayManager.tilesOverlay.loadingLineColor = AndroidColor.parseColor("#242B35")
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            minZoomLevel = 5.0
            maxZoomLevel = 15.0
            controller.setZoom(9.0)
            val startPt = GeoPoint(initialSpot.lat, initialSpot.lon)
            controller.setCenter(startPt)

            // Transparent dark-mode place/beach labels overlay
            val refProvider = MapTileProviderBasic(context, createEsriDarkReferenceTileSource())
            val refOverlay = TilesOverlay(refProvider, context).apply {
                loadingBackgroundColor = AndroidColor.TRANSPARENT
                loadingLineColor = AndroidColor.TRANSPARENT
            }
            overlays.add(refOverlay)

            val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint): Boolean {
                    focusManager.clearFocus()
                    searchResults = emptyList()
                    val tapped = FishingSpot(
                        name = "NZ Coast (${"%.2f".format(Locale.US, p.latitude)}, ${"%.2f".format(Locale.US, p.longitude)})",
                        lat = p.latitude,
                        lon = p.longitude,
                        defaultSpotType = latestSpotType,
                    )
                    pinnedSpot = tapped
                    updatePinMarker(this@apply, p, tapped.name)
                    return true
                }

                override fun longPressHelper(p: GeoPoint): Boolean = false
            })
            overlays.add(tapOverlay)
            updatePinMarker(this, startPt, initialSpot.name)
        }
    }

    fun movePinTo(spot: FishingSpot, zoom: Double? = null) {
        pinnedSpot = spot
        val pt = GeoPoint(spot.lat, spot.lon)
        mapView.controller.animateTo(pt)
        if (zoom != null) mapView.controller.setZoom(zoom)
        updatePinMarker(mapView, pt, spot.name)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Full-Bleed Native Dark-Mode Interactive NZ Map (no graphicsLayer/alpha wrapper to avoid GPU corruption)
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { mapView },
        )

        // Subtle glass top/bottom vignette over map so floating Liquid Glass pills stay crisp
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0x99050912),
                        0.22f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1.0f to Color(0xB8050912),
                    )
                )
        )

        // 2. Top Floating Glass Search Pill & Quick-Pick NZ Spots
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassCard(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    cornerRadius = 24.dp,
                    elevated = true,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search NZ coast",
                            tint = GlassTextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    "Search any NZ beach or tap map",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = GlassTextMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            BasicTextField(
                                value = searchQuery,
                                onValueChange = { q ->
                                    searchQuery = q
                                    if (q.length >= 2) {
                                        scope.launch {
                                            isSearching = true
                                            searchResults = try {
                                                MarineDataRepository.searchNzLocations(q)
                                            } catch (_: Exception) {
                                                emptyList()
                                            }
                                            isSearching = false
                                        }
                                    } else {
                                        searchResults = emptyList()
                                    }
                                },
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = GlassTextPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                                cursorBrush = SolidColor(GlassCyan),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 1.8.dp,
                                color = GlassCyan,
                            )
                        } else if (searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = GlassTextSecondary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable {
                                        searchQuery = ""
                                        searchResults = emptyList()
                                    },
                            )
                        }
                    }
                }

                LiquidGlassPill(
                    modifier = Modifier.size(48.dp),
                    onClick = onOpenSettings,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = "Settings",
                        tint = GlassTextPrimary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Search Dropdown Results (Frosted Glass)
            AnimatedVisibility(
                visible = searchResults.isNotEmpty(),
                enter = fadeIn() + slideInVertically { -12 },
                exit = fadeOut() + slideOutVertically { -12 },
            ) {
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = 22.dp,
                    elevated = true,
                ) {
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        searchResults.take(5).forEach { spot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        searchQuery = ""
                                        searchResults = emptyList()
                                        focusManager.clearFocus()
                                        movePinTo(spot, zoom = 11.2)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    Icons.Rounded.Place,
                                    contentDescription = null,
                                    tint = GlassCyan,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    spot.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }

            // Quick-Pick NZ Coastal Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                NzPresetSpots.featured.forEach { preset ->
                    val isSel = pinnedSpot.name == preset.name
                    LiquidGlassPill(
                        selected = isSel,
                        accentColor = GlassCyan,
                        onClick = {
                            onSpotTypeChange(preset.defaultSpotType)
                            movePinTo(preset, zoom = 11.2)
                        },
                        modifier = Modifier.height(34.dp),
                    ) {
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isSel) GlassTextPrimary else GlassTextSecondary,
                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 14.dp),
                        )
                    }
                }
            }
        }

        // 3. Bottom Floating Confirmation Glass Card
        AnimatedVisibility(
            visible = true,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 22.dp, vertical = 22.dp),
            enter = fadeIn() + slideInVertically(
                animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessLow)
            ) { it / 2 },
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = 26.dp,
                elevated = true,
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                PulsingStatusDot(color = GlassEmerald)
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "SELECTED SPOT",
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = pinnedSpot.name,
                                style = MaterialTheme.typography.headlineSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${"%.3f".format(Locale.US, pinnedSpot.lat)}°, ${"%.3f".format(Locale.US, pinnedSpot.lon)}°",
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }

                        Spacer(Modifier.width(12.dp))

                        LiquidGlassPill(
                            selected = true,
                            accentColor = GlassEmerald,
                            onClick = { onConfirmSpot(pinnedSpot) },
                            modifier = Modifier.height(46.dp),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 18.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "Forecast",
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                        color = GlassTextPrimary,
                                    ),
                                )
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Open Forecast",
                                    tint = GlassTextPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    // Spot Type Micro-Pills
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpotType.entries.forEach { st ->
                            val active = st == selectedSpotType
                            LiquidGlassPill(
                                selected = active,
                                accentColor = GlassCyan,
                                onClick = { onSpotTypeChange(st) },
                                modifier = Modifier.height(30.dp),
                            ) {
                                Text(
                                    text = st.shortLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (active) GlassTextPrimary else GlassTextSecondary
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            when (event) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> mapView.onResume()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }
}

private fun updatePinMarker(mapView: MapView, point: GeoPoint, title: String) {
    mapView.overlays.removeAll { it is Marker }
    val dot = ShapeDrawable(OvalShape()).apply {
        intrinsicWidth = 42
        intrinsicHeight = 42
        paint.color = AndroidColor.parseColor("#38BDF8")
        paint.style = Paint.Style.FILL
        paint.isAntiAlias = true
    }
    val marker = Marker(mapView).apply {
        position = point
        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
        icon = dot
        this.title = title
    }
    mapView.overlays.add(marker)
    mapView.invalidate()
}
