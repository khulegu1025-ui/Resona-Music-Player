package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.AudioOutputStatus
import com.example.data.model.EqualizerPresetEntity
import com.example.data.model.FormatUtils
import com.example.playback.EqHardwareState
import com.example.ui.components.AudioOutputBadge
import com.example.ui.components.FormatBadge
import com.example.ui.theme.MonoTimeStyle

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun EqualizerScreen(
    eqState: EqHardwareState,
    activePresetName: String,
    presets: List<EqualizerPresetEntity>,
    audioOutput: AudioOutputStatus,
    onToggleEnabled: (Boolean) -> Unit,
    onBandChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onVirtualizerChange: (Int) -> Unit,
    onSelectPreset: (EqualizerPresetEntity) -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (EqualizerPresetEntity) -> Unit,
    bottomPadding: PaddingValues,
) {
    var showSaveDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = bottomPadding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("equalizer_screen"),
    ) {
        // Header + Master bypass
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(
                        text = "Equalizer",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Preset: $activePresetName",
                        style = MonoTimeStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = if (eqState.enabled) "ON" else "BYPASS",
                        style = MonoTimeStyle,
                        color = if (eqState.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Switch(
                        checked = eqState.enabled,
                        onCheckedChange = onToggleEnabled,
                        modifier = Modifier.testTag("eq_master_switch"),
                    )
                }
            }
        }

        // Output & DSP badge row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AudioOutputBadge(status = audioOutput)
                FormatBadge(
                    label = if (eqState.isHardwareAttached) "HW DSP ACTIVE" else "STUDIO PROFILE",
                    accent = if (eqState.isHardwareAttached) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                    container = if (eqState.isHardwareAttached) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
        }

        // Live Frequency Response Curve Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Frequency Response",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = "${eqState.minLevelMb / 100}dB to +${eqState.maxLevelMb / 100}dB",
                            style = MonoTimeStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    FrequencyCurveCanvas(
                        bandLevelsMb = eqState.bandLevelsMb,
                        minMb = eqState.minLevelMb,
                        maxMb = eqState.maxLevelMb,
                        enabled = eqState.enabled,
                        accentColor = MaterialTheme.colorScheme.primary,
                        glowColor = MaterialTheme.colorScheme.secondary,
                        gridColor = MaterialTheme.colorScheme.outlineVariant,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(132.dp),
                    )
                }
            }
        }

        // Curated Presets shelf
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sound Profiles",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                TextButton(
                    onClick = { showSaveDialog = true },
                    modifier = Modifier.testTag("eq_save_preset_btn"),
                ) {
                    Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Save Custom")
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(presets, key = { "preset_${it.id}" }) { preset ->
                    val selected = activePresetName.equals(preset.name, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .border(
                                1.dp,
                                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(14.dp),
                            )
                            .combinedClickable(
                                onClick = { onSelectPreset(preset) },
                                onLongClick = { if (!preset.isBuiltIn) onDeleteCustomPreset(preset) },
                            )
                            .testTag("eq_preset_${preset.name.lowercase().replace(" ", "_")}"),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                            Text(
                                text = preset.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = if (preset.isBuiltIn) "Curated" else "Custom (hold to delete)",
                                style = MonoTimeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Multi-band EQ Rack sliders
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${eqState.bandCenterHz.size}-Band Console",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            onClick = {
                                presets.firstOrNull { it.name.equals("Flat", ignoreCase = true) }
                                    ?.let(onSelectPreset)
                            },
                        ) {
                            Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset Flat")
                        }
                    }

                    eqState.bandCenterHz.forEachIndexed { idx, hz ->
                        val level = eqState.bandLevelsMb.getOrElse(idx) { 0 }
                        EqBandRow(
                            freqLabel = FormatUtils.formatHz(hz),
                            levelMb = level,
                            minMb = eqState.minLevelMb,
                            maxMb = eqState.maxLevelMb,
                            enabled = eqState.enabled,
                            onValueChange = { onBandChange(idx, it) },
                            tag = "eq_band_$idx",
                        )
                    }
                }
            }
        }

        // Bass Boost & Spatial Virtualizer
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(22.dp)),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "Analog Enhancers",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    EffectSliderRow(
                        title = "Bass Boost",
                        percent = eqState.bassBoost / 10,
                        value = eqState.bassBoost.toFloat(),
                        enabled = eqState.enabled,
                        onValueChange = { onBassBoostChange(it.toInt()) },
                        tag = "eq_bass_boost_slider",
                    )
                    EffectSliderRow(
                        title = "Stereo Virtualizer",
                        percent = eqState.virtualizer / 10,
                        value = eqState.virtualizer.toFloat(),
                        enabled = eqState.enabled,
                        onValueChange = { onVirtualizerChange(it.toInt()) },
                        tag = "eq_virtualizer_slider",
                    )
                }
            }
        }
    }

    if (showSaveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Custom Preset") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Preset name (e.g. Commute IEMs)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                Button(
                    enabled = name.isNotBlank(),
                    onClick = {
                        onSaveCustomPreset(name)
                        showSaveDialog = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun FrequencyCurveCanvas(
    bandLevelsMb: List<Int>,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    accentColor: Color,
    glowColor: Color,
    gridColor: Color,
    modifier: Modifier = Modifier,
) {
    val activeColor = if (enabled) accentColor else gridColor
    val span = (maxMb - minMb).coerceAtLeast(1).toFloat()

    Canvas(modifier = modifier.clip(RoundedCornerShape(14.dp))) {
        val w = size.width
        val h = size.height
        val padX = 16.dp.toPx()
        val padY = 18.dp.toPx()
        val usableW = w - padX * 2
        val usableH = h - padY * 2
        val midY = padY + usableH / 2f

        // Subtle horizontal dB grid lines
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
            val y = padY + usableH * frac
            drawLine(
                color = gridColor.copy(alpha = if (frac == 0.5f) 0.9f else 0.35f),
                start = Offset(padX, y),
                end = Offset(w - padX, y),
                strokeWidth = if (frac == 0.5f) 1.5.dp.toPx() else 1.dp.toPx(),
            )
        }

        val count = bandLevelsMb.size.coerceAtLeast(2)
        val points = bandLevelsMb.mapIndexed { idx, mb ->
            val x = padX + (usableW * idx / (count - 1).coerceAtLeast(1))
            val norm = ((mb - minMb).toFloat() / span).coerceIn(0f, 1f)
            val y = padY + usableH * (1f - norm)
            Offset(x, y)
        }

        val curvePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.lastIndex) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val cx = (p0.x + p1.x) / 2f
                cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(curvePath)
            lineTo(points.last().x, h)
            lineTo(points.first().x, h)
            close()
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(activeColor.copy(alpha = 0.28f), activeColor.copy(alpha = 0.02f)),
                startY = 0f,
                endY = h,
            ),
        )

        drawPath(
            path = curvePath,
            color = activeColor,
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
        )

        points.forEach { pt ->
            drawCircle(color = activeColor.copy(alpha = 0.28f), radius = 8.dp.toPx(), center = pt)
            drawCircle(color = if (enabled) glowColor else gridColor, radius = 4.dp.toPx(), center = pt)
        }
    }
}

@Composable
private fun EqBandRow(
    freqLabel: String,
    levelMb: Int,
    minMb: Int,
    maxMb: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = freqLabel,
            style = MonoTimeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(52.dp),
        )
        Slider(
            value = levelMb.toFloat(),
            onValueChange = { onValueChange(it.toInt()) },
            valueRange = minMb.toFloat()..maxMb.toFloat(),
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .weight(1f)
                .testTag(tag),
        )
        Text(
            text = "${FormatUtils.formatDb(levelMb)} dB",
            style = MonoTimeStyle,
            color = if (enabled && levelMb != 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(62.dp),
        )
    }
}

@Composable
private fun EffectSliderRow(
    title: String,
    percent: Int,
    value: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    tag: String,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
            Text(text = "$percent%", style = MonoTimeStyle, color = MaterialTheme.colorScheme.primary)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = 0f..1000f,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = MaterialTheme.colorScheme.primary,
                activeTrackColor = MaterialTheme.colorScheme.primary,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(tag),
        )
    }
}
