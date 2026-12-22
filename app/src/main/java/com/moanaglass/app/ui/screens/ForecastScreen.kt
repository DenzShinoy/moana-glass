package com.moanaglass.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moanaglass.app.R
import com.moanaglass.app.engine.DayForecast
import com.moanaglass.app.engine.ForecastReport
import com.moanaglass.app.engine.HourForecast
import com.moanaglass.app.ui.components.LiquidGlassCard
import com.moanaglass.app.ui.components.LiquidGlassPill
import com.moanaglass.app.ui.components.PulsingStatusDot
import com.moanaglass.app.ui.components.QuietAccentRail
import com.moanaglass.app.ui.components.SpecularSheenSweep
import com.moanaglass.app.ui.components.StaggeredGlassEntrance
import com.moanaglass.app.ui.theme.GlassCyan
import com.moanaglass.app.ui.theme.GlassTextMuted
import com.moanaglass.app.ui.theme.GlassTextPrimary
import com.moanaglass.app.ui.theme.GlassTextSecondary
import com.moanaglass.app.ui.theme.scoreAccentColor
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val TIDE_TIME_FMT = DateTimeFormatter.ofPattern("h:mma", Locale.ENGLISH)
private val HOUR_SHORT_FMT = DateTimeFormatter.ofPattern("ha", Locale.ENGLISH)

@Composable
fun ForecastScreen(
    spotName: String,
    report: ForecastReport?,
    isLoading: Boolean,
    errorMsg: String?,
    onBackToMap: () -> Unit,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    var expandedDate by remember(report?.spot?.name, report?.days?.size) {
        mutableStateOf(report?.topPick?.dateStr ?: report?.days?.firstOrNull()?.dateStr)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Ultra-minimal Top Glass Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LiquidGlassPill(
                onClick = onBackToMap,
                modifier = Modifier.height(42.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Map",
                        tint = GlassTextPrimary,
                        modifier = Modifier.size(17.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text("Map", style = MaterialTheme.typography.titleMedium)
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = report?.spot?.name ?: spotName,
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (report != null) {
                    Text(
                        text = "${report.species.label} · ${report.spotType.shortLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            LiquidGlassPill(
                onClick = onOpenSettings,
                modifier = Modifier.size(42.dp),
            ) {
                Icon(
                    Icons.Rounded.Tune,
                    contentDescription = "Settings",
                    tint = GlassTextPrimary,
                    modifier = Modifier.size(19.dp),
                )
            }
        }

        // Content Body
        when {
            isLoading && report == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LiquidGlassCard(cornerRadius = 28.dp, elevated = true) {
                        Column(
                            modifier = Modifier.padding(horizontal = 34.dp, vertical = 28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            LiquidGlassCard(
                                modifier = Modifier.size(92.dp),
                                cornerRadius = 24.dp,
                                elevated = true,
                            ) {
                                SpecularSheenSweep(triggerKey = "loading_tai_logo")
                                Image(
                                    painter = painterResource(id = R.drawable.ic_tai_logo),
                                    contentDescription = "Tai Logo",
                                    modifier = Modifier
                                        .padding(7.dp)
                                        .align(Alignment.Center),
                                )
                            }
                            CircularProgressIndicator(
                                color = GlassCyan,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(24.dp),
                            )
                            Text("Pulling marine & tide models…", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            errorMsg != null && report == null -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    LiquidGlassCard(
                        modifier = Modifier.padding(24.dp),
                        cornerRadius = 26.dp,
                        elevated = true,
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Couldn't load forecast", style = MaterialTheme.typography.headlineSmall)
                            Text(errorMsg, style = MaterialTheme.typography.bodyMedium)
                            LiquidGlassPill(
                                selected = true,
                                accentColor = GlassCyan,
                                onClick = onRefresh,
                                modifier = Modifier.height(40.dp),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = GlassTextPrimary, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Retry", style = MaterialTheme.typography.titleMedium)
                                }
                            }
                        }
                    }
                }
            }

            report != null -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    // Hero Card with sweeping diagonal specular light sheen
                    item(key = "hero_${report.spot.name}_${report.species.id}") {
                        HeroForecastCard(report = report)
                    }

                    // 14-Day Staggered Expandable Glass Cards
                    itemsIndexed(
                        items = report.days,
                        key = { _, day -> day.dateStr }
                    ) { idx, day ->
                        StaggeredGlassEntrance(index = idx + 1) {
                            ExpandableDayCard(
                                day = day,
                                isExpanded = expandedDate == day.dateStr,
                                onToggle = {
                                    expandedDate = if (expandedDate == day.dateStr) null else day.dateStr
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroForecastCard(report: ForecastReport) {
    val best = report.topPick ?: report.days.firstOrNull() ?: return
    val accent = scoreAccentColor(best.rating10)

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 28.dp,
        elevated = true,
    ) {
        // Diagonal Specular Sheen sweeps across the Hero card on open
        SpecularSheenSweep(triggerKey = "${report.spot.name}_${report.species.id}_${report.spotType.id}")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PulsingStatusDot(color = accent)
                        Spacer(Modifier.width(6.dp))
                        Text("PEAK 14-DAY WINDOW", style = MaterialTheme.typography.labelSmall)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = best.dayLabel,
                        style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp),
                    )
                    Text(
                        text = best.bestWindowLabel,
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = accent,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }

                // Score Readout
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "%.1f".format(Locale.US, best.rating10),
                        style = MaterialTheme.typography.displaySmall.copy(
                            color = GlassTextPrimary,
                            fontWeight = FontWeight.Light,
                        ),
                    )
                    Text("/ 10", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Ultra-minimal 4-metric glass strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                HeroMetric("SST", report.currentSstC?.let { "${"%.1f".format(Locale.US, it)}°C" } ?: "—")
                HeroMetric("WIND", best.windSummary)
                HeroMetric("SWELL", best.waveSummary)
                HeroMetric("FACING", "${report.facingCompass}")
            }
        }
    }
}

@Composable
private fun HeroMetric(label: String, value: String) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(label, style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp))
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun ExpandableDayCard(
    day: DayForecast,
    isExpanded: Boolean,
    onToggle: () -> Unit,
) {
    val accent = scoreAccentColor(day.rating10)
    var selectedHour by remember(day.dateStr) {
        mutableStateOf(
            day.hours.firstOrNull { it.time.hour == day.bestStartHour } ?: day.hours.maxByOrNull { it.score }
        )
    }

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                )
            ),
        cornerRadius = 24.dp,
        elevated = isExpanded,
        onClick = onToggle,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Quiet colored accent rail replacing noisy badges
            QuietAccentRail(
                color = accent,
                modifier = Modifier.padding(start = 10.dp),
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp, end = 18.dp, top = 15.dp, bottom = 15.dp),
            ) {
                // Primary Collapsed Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Best ${day.bestWindowLabel}  ·  ${day.windSummary}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.5.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.width(10.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "%.1f".format(Locale.US, day.rating10),
                            style = MaterialTheme.typography.headlineSmall.copy(
                                color = accent,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        Text(
                            text = day.waveSummary,
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        )
                    }
                }

                // Smoothly Expanded Best-Times Hourly Timeline & Tides
                AnimatedVisibility(
                    visible = isExpanded,
                    enter = fadeIn() + expandVertically(
                        animationSpec = spring(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                    ),
                    exit = fadeOut() + shrinkVertically(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // Subtle glass divider
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(0.8.dp)
                                .background(Color.White.copy(alpha = 0.14f))
                        )

                        // Interactive Hourly Bite Timeline (4am - 10pm)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("HOURLY BITE TIMELINE (TAP ANY HOUR)", style = MaterialTheme.typography.labelSmall)
                            Text(
                                day.bestWindowLabel,
                                style = MaterialTheme.typography.labelSmall.copy(color = accent),
                            )
                        }

                        HourlyBiteBars(
                            hours = day.hours,
                            selectedHour = selectedHour,
                            bestStartHour = day.bestStartHour,
                            bestEndHour = day.bestEndHour,
                            onSelectHour = { selectedHour = it },
                        )

                        // Selected Hour Inspector Glass Pill
                        selectedHour?.let { hr ->
                            val hrAccent = scoreAccentColor(hr.score / 10.0)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White.copy(alpha = 0.07f))
                                    .border(0.8.dp, hrAccent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 13.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        text = "${hr.time.format(HOUR_SHORT_FMT).lowercase()}  ·  ${hr.tideState}",
                                        style = MaterialTheme.typography.titleMedium.copy(fontSize = 13.5.sp),
                                    )
                                    Text(
                                        text = "${"%.1f".format(Locale.US, hr.score / 10.0)} / 10",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = hrAccent,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.5.sp,
                                        ),
                                    )
                                }
                                val waveDetail = hr.waveM?.let { w ->
                                    val p = hr.wavePeriodS?.roundToInt()?.let { "/${it}s" } ?: ""
                                    "Swell ${"%.1f".format(Locale.US, w)}m$p"
                                } ?: "Swell est."
                                val sstDetail = hr.sstC?.let { " · SST ${"%.1f".format(Locale.US, it)}°C" } ?: ""
                                Text(
                                    text = "Wind ${hr.windKmh.roundToInt()} km/h ${hr.windCompass}  ·  $waveDetail$sstDetail",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                                )
                                if (hr.tags.isNotEmpty()) {
                                    Text(
                                        text = hr.tags.joinToString("  ·  "),
                                        style = MaterialTheme.typography.labelSmall.copy(color = hrAccent.copy(alpha = 0.9f)),
                                    )
                                }
                            }
                        }

                        // Tides & Maramataka Compact Footer
                        if (day.tides.isNotEmpty()) {
                            val tideText = day.tides.joinToString("   ") { t ->
                                val tag = if (t.isHigh) "H" else "L"
                                "$tag ${t.time.format(TIDE_TIME_FMT).lowercase()}"
                            }
                            Text(
                                text = "Tides   $tideText",
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                            )
                        }

                        Text(
                            text = "${day.solunar.maramatakaName} (${day.solunar.phaseName})  ·  ${day.tempRangeC}" +
                                if (day.rainMm > 0.2) "  ·  ${day.rainMm}mm rain" else "",
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HourlyBiteBars(
    hours: List<HourForecast>,
    selectedHour: HourForecast?,
    bestStartHour: Int,
    bestEndHour: Int,
    onSelectHour: (HourForecast) -> Unit,
) {
    if (hours.isEmpty()) return
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(64.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        hours.forEach { hr ->
            val isSelected = selectedHour?.time == hr.time
            val inBest = hr.time.hour in bestStartHour until bestEndHour
            val barColor = scoreAccentColor(hr.score / 10.0)
            val heightFrac = (hr.score / 100.0).toFloat().coerceIn(0.14f, 1.0f)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onSelectHour(hr) }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.76f)
                        .fillMaxHeight(heightFrac * 0.78f)
                        .clip(CircleShape)
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    barColor.copy(alpha = if (isSelected) 1.0f else if (inBest) 0.85f else 0.42f),
                                    barColor.copy(alpha = if (isSelected) 0.55f else 0.16f),
                                )
                            )
                        )
                        .then(
                            if (isSelected) Modifier.border(1.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                            else Modifier
                        )
                )
                Spacer(Modifier.height(4.dp))
                val showLbl = hr.time.hour % 3 == 0 || isSelected
                Text(
                    text = if (showLbl) "${hr.time.hour}" else "",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 8.5.sp,
                        color = if (isSelected) GlassTextPrimary else GlassTextMuted,
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}
