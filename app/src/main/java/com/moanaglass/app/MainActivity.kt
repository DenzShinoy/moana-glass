package com.moanaglass.app

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.view.WindowCompat
import com.moanaglass.app.engine.FishingSpot
import com.moanaglass.app.engine.ForecastReport
import com.moanaglass.app.engine.MarineDataRepository
import com.moanaglass.app.engine.NzPresetSpots
import com.moanaglass.app.engine.SpotType
import com.moanaglass.app.engine.TargetSpecies
import com.moanaglass.app.ui.components.SettingsBottomSheet
import com.moanaglass.app.ui.screens.ForecastScreen
import com.moanaglass.app.ui.screens.MapPickerScreen
import com.moanaglass.app.ui.theme.GlassScrim
import com.moanaglass.app.ui.theme.MoanaGlassTheme
import kotlinx.coroutines.launch

import java.util.function.Consumer

private enum class AppScreen { MAP, FORECAST }

class MainActivity : ComponentActivity() {

    private val prefs by lazy {
        // App-private SharedPreferences only — wiped completely on uninstall
        getSharedPreferences("moana_glass_prefs", Context.MODE_PRIVATE)
    }

    private var blurSupportedState = mutableStateOf(false)
    private var blurListener: Consumer<Boolean>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
        }

        val initialSupported = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { windowManager.isCrossWindowBlurEnabled }.getOrDefault(false)
        } else {
            false
        }
        blurSupportedState.value = initialSupported
        applyHardwareBlur(initialSupported && prefs.getBoolean("blur_enabled", true))

        // Listen for runtime blur changes (e.g. vivo Funtouch OS / OriginOS Battery Saver or Reduce Transparency)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = Consumer<Boolean> { supported ->
                runOnUiThread {
                    blurSupportedState.value = supported
                    applyHardwareBlur(supported && prefs.getBoolean("blur_enabled", true))
                }
            }
            blurListener = listener
            runCatching { windowManager.addCrossWindowBlurEnabledListener(listener) }
        }

        setContent {
            val blurSupported by blurSupportedState
            MoanaGlassTheme {
                MoanaGlassApp(
                    prefs = prefs,
                    blurSupported = blurSupported,
                    onBlurChange = { enabled -> applyHardwareBlur(enabled && blurSupportedState.value) },
                )
            }
        }
    }

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            blurListener?.let { listener ->
                runCatching { windowManager.removeCrossWindowBlurEnabledListener(listener) }
            }
            blurListener = null
        }
        super.onDestroy()
    }

    private fun applyHardwareBlur(enabled: Boolean) {
        runCatching {
            if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                window.setBackgroundBlurRadius(76)
                window.attributes = window.attributes.apply {
                    blurBehindRadius = 64
                }
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    window.setBackgroundBlurRadius(0)
                    window.attributes = window.attributes.apply {
                        blurBehindRadius = 0
                    }
                }
            }
        }
    }
}

@Composable
private fun MoanaGlassApp(
    prefs: android.content.SharedPreferences,
    blurSupported: Boolean,
    onBlurChange: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val defaultSpot = NzPresetSpots.featured.first()

    var currentScreen by remember { mutableStateOf(AppScreen.MAP) }
    var activeSpot by remember {
        val savedName = prefs.getString("spot_name", defaultSpot.name) ?: defaultSpot.name
        val savedLat = prefs.getFloat("spot_lat", defaultSpot.lat.toFloat()).toDouble()
        val savedLon = prefs.getFloat("spot_lon", defaultSpot.lon.toFloat()).toDouble()
        val savedType = SpotType.fromId(prefs.getString("spot_type", defaultSpot.defaultSpotType.id))
        mutableStateOf(FishingSpot(savedName, savedLat, savedLon, savedType))
    }
    var spotType by remember {
        mutableStateOf(SpotType.fromId(prefs.getString("spot_type", SpotType.OPEN_SURF_BEACH.id)))
    }
    var species by remember {
        mutableStateOf(TargetSpecies.fromId(prefs.getString("species", TargetSpecies.ALL.id)))
    }
    var blurEnabled by remember { mutableStateOf(prefs.getBoolean("blur_enabled", true)) }
    var niwaKey by remember { mutableStateOf(prefs.getString("niwa_key", "") ?: "") }
    var showSettings by remember { mutableStateOf(false) }

    var report by remember { mutableStateOf<ForecastReport?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun loadForecast(spot: FishingSpot, type: SpotType, sp: TargetSpecies, key: String) {
        scope.launch {
            isLoading = true
            errorMsg = null
            try {
                report = MarineDataRepository.fetchForecast(
                    spot = spot,
                    spotType = type,
                    species = sp,
                    days = 14,
                    niwaApiKey = key,
                )
            } catch (e: Exception) {
                errorMsg = e.message ?: "Unable to reach Open-Meteo marine API"
            } finally {
                isLoading = false
            }
        }
    }

    // Re-run forecast automatically when calibration changes while on Forecast screen
    LaunchedEffect(activeSpot, spotType, species, niwaKey, currentScreen) {
        if (currentScreen == AppScreen.FORECAST) {
            loadForecast(activeSpot, spotType, species, niwaKey)
        }
    }

    BackHandler(enabled = currentScreen == AppScreen.FORECAST) {
        currentScreen = AppScreen.MAP
    }

    // Whisper-light scrim with hardware blur, deeper obsidian glass scrim on non-blur / older devices
    val scrimColor = if (blurSupported && blurEnabled) GlassScrim else androidx.compose.ui.graphics.Color(0xA6050912)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(scrimColor)
    ) {
        // Smooth fluid spring transition when diving from Map -> Specific Forecast (and back)
        AnimatedContent(
            targetState = currentScreen,
            transitionSpec = {
                if (targetState == AppScreen.FORECAST) {
                    (fadeIn(tween(320)) +
                        scaleIn(
                            initialScale = 0.92f,
                            animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)
                        ) +
                        slideInVertically(
                            animationSpec = spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow)
                        ) { it / 12 }) togetherWith
                        (fadeOut(tween(240)) + scaleOut(targetScale = 1.05f, animationSpec = tween(260)))
                } else {
                    (fadeIn(tween(300)) +
                        scaleIn(
                            initialScale = 1.05f,
                            animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                        )) togetherWith
                        (fadeOut(tween(220)) +
                            scaleOut(targetScale = 0.94f, animationSpec = tween(240)) +
                            slideOutVertically(tween(240)) { it / 14 })
                }
            },
            label = "mapToForecastTransition",
        ) { screen ->
            when (screen) {
                AppScreen.MAP -> {
                    MapPickerScreen(
                        initialSpot = activeSpot,
                        selectedSpotType = spotType,
                        onSpotTypeChange = { st ->
                            spotType = st
                            prefs.edit().putString("spot_type", st.id).apply()
                        },
                        onOpenSettings = { showSettings = true },
                        onConfirmSpot = { picked ->
                            activeSpot = picked
                            prefs.edit()
                                .putString("spot_name", picked.name)
                                .putFloat("spot_lat", picked.lat.toFloat())
                                .putFloat("spot_lon", picked.lon.toFloat())
                                .apply()
                            report = null
                            currentScreen = AppScreen.FORECAST
                        },
                    )
                }

                AppScreen.FORECAST -> {
                    ForecastScreen(
                        spotName = activeSpot.name,
                        report = report,
                        isLoading = isLoading,
                        errorMsg = errorMsg,
                        onBackToMap = { currentScreen = AppScreen.MAP },
                        onRefresh = { loadForecast(activeSpot, spotType, species, niwaKey) },
                        onOpenSettings = { showSettings = true },
                    )
                }
            }
        }

        if (showSettings) {
            SettingsBottomSheet(
                spotType = spotType,
                species = species,
                blurEnabled = blurEnabled,
                blurSupported = blurSupported,
                niwaKey = niwaKey,
                onSpotTypeChange = { st ->
                    spotType = st
                    prefs.edit().putString("spot_type", st.id).apply()
                },
                onSpeciesChange = { sp ->
                    species = sp
                    prefs.edit().putString("species", sp.id).apply()
                },
                onBlurToggle = { enabled ->
                    blurEnabled = enabled
                    prefs.edit().putBoolean("blur_enabled", enabled).apply()
                    onBlurChange(enabled)
                },
                onNiwaKeyChange = { k ->
                    niwaKey = k
                    prefs.edit().putString("niwa_key", k).apply()
                },
                onDismiss = { showSettings = false },
            )
        }
    }
}
