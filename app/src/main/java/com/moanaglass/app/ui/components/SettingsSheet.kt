package com.moanaglass.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moanaglass.app.R
import com.moanaglass.app.engine.SpotType
import com.moanaglass.app.engine.TargetSpecies
import com.moanaglass.app.ui.theme.GlassCyan
import com.moanaglass.app.ui.theme.GlassEmerald
import com.moanaglass.app.ui.theme.GlassTextMuted
import com.moanaglass.app.ui.theme.GlassTextPrimary
import com.moanaglass.app.ui.theme.GlassTextSecondary

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsBottomSheet(
    spotType: SpotType,
    species: TargetSpecies,
    blurEnabled: Boolean,
    blurSupported: Boolean,
    niwaKey: String,
    onSpotTypeChange: (SpotType) -> Unit,
    onSpeciesChange: (TargetSpecies) -> Unit,
    onBlurToggle: (Boolean) -> Unit,
    onNiwaKeyChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        scrimColor = Color(0x6602060D),
        dragHandle = null,
    ) {
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
                .navigationBarsPadding()
                .imePadding(),
            cornerRadius = 28.dp,
            elevated = true,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                // Drag indicator pill
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.28f))
                        .height(4.dp)
                        .fillMaxWidth(0.14f)
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    LiquidGlassCard(
                        modifier = Modifier.size(58.dp),
                        cornerRadius = 18.dp,
                        elevated = true,
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_tai_logo),
                            contentDescription = "Tai Logo",
                            modifier = Modifier
                                .padding(5.dp)
                                .align(Alignment.Center),
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text("Conditions & Calibration", style = MaterialTheme.typography.headlineSmall)
                        Text("Tai · NZ Saltwater Forecast", style = MaterialTheme.typography.labelSmall)
                    }
                }

                // Target Species
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("TARGET SPECIES (SST THERMAL MODEL)", style = MaterialTheme.typography.labelSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TargetSpecies.entries.forEach { sp ->
                            val sel = sp == species
                            LiquidGlassPill(
                                selected = sel,
                                accentColor = GlassEmerald,
                                onClick = { onSpeciesChange(sp) },
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(
                                    sp.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (sel) GlassTextPrimary else GlassTextSecondary,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                            }
                        }
                    }
                }

                // Spot Archetype
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("COASTAL SPOT TYPE", style = MaterialTheme.typography.labelSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SpotType.entries.forEach { st ->
                            val sel = st == spotType
                            LiquidGlassPill(
                                selected = sel,
                                accentColor = GlassCyan,
                                onClick = { onSpotTypeChange(st) },
                                modifier = Modifier.height(34.dp),
                            ) {
                                Text(
                                    st.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (sel) GlassTextPrimary else GlassTextSecondary,
                                        fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    ),
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                )
                            }
                        }
                    }
                }

                // Hardware Blur-Behind Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Live Wallpaper Blur", style = MaterialTheme.typography.titleMedium)
                        Text(
                            if (blurSupported) {
                                "Real-time hardware FLAG_BLUR_BEHIND"
                            } else {
                                "Using adaptive obsidian glass scrim on this device"
                            },
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    LiquidGlassToggle(
                        checked = blurEnabled,
                        onCheckedChange = onBlurToggle,
                        accentColor = GlassCyan,
                    )
                }

                // Optional Free NIWA Tide API Key
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("OPTIONAL NIWA TIDE API KEY (FREE AT DEVELOPER.NIWA.CO.NZ)", style = MaterialTheme.typography.labelSmall)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.08f))
                            .border(1.dp, Color.White.copy(alpha = 0.22f), RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        if (niwaKey.isEmpty()) {
                            Text(
                                "Leave empty to use built-in Open-Meteo tides",
                                style = MaterialTheme.typography.bodyMedium,
                                color = GlassTextMuted,
                            )
                        }
                        BasicTextField(
                            value = niwaKey,
                            onValueChange = onNiwaKeyChange,
                            singleLine = true,
                            textStyle = TextStyle(color = GlassTextPrimary, fontSize = 13.5.sp),
                            cursorBrush = SolidColor(GlassCyan),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }

                Text(
                    "Weather & Marine: Open-Meteo.com (CC BY 4.0) · Map: © Esri & OpenStreetMap contributors · Tides: Open-Meteo / optional NIWA.\nAll data is stored strictly inside app-private storage; uninstalling removes everything.",
                    style = MaterialTheme.typography.labelSmall,
                    color = GlassTextMuted,
                )
                Spacer(Modifier.height(2.dp))
            }
        }
    }
}
