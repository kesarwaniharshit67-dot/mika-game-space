package com.mika.gamespace.ui.sidebar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddBox
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ColorLens
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.overlay.ScreenFilterMath
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.ToolTileId
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.tilePressScale
import com.mika.gamespace.ui.theme.LocalThemePalette
import kotlin.math.roundToInt

@Composable
fun SidebarToolsTab(
    state: Phase1UiState,
    accent: Color,
    tileOrder: List<ToolTileId> = ToolTileId.entries.toList(),
    hiddenTiles: Set<ToolTileId> = emptySet(),
    customiseMode: Boolean = false,
    onBrightnessChange: (Float) -> Unit,
    onToggleBrightnessLock: () -> Unit,
    onScreenDimChange: (Float) -> Unit = {},
    onToggleMore: () -> Unit,
    onMoveTile: (ToolTileId, Int) -> Unit = { _, _ -> },
    onToggleTileHidden: (ToolTileId) -> Unit = {},
    onResetTileLayout: () -> Unit = {},
    onTileClick: (ToolTileId) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = if (state.reduceEffects) spring(stiffness = 1200f) else spring(dampingRatio = 0.78f, stiffness = 360f)
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Top strip: Ping, Screen Hz, Temperature (semantic colors: green = good, red = warning only)
        val pingCol = com.mika.gamespace.ui.theme.pingStatusColor(state.pingMs)
        val tempCol = com.mika.gamespace.ui.theme.tempStatusColor(state.temperatureCelsius?.toFloat())
        val hzCol = when {
            state.screenHz == null -> MikaColors.TextSecondary
            state.screenHz >= 90 -> MikaColors.StatusGoodGreen
            else -> MikaColors.TextPrimary
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            StripMetric("Ping", state.pingMs?.let { "$it ms" } ?: "-- ms", pingCol, Alignment.Start)
            StripMetric("Screen Hz", state.screenHz?.let { "$it Hz" } ?: "-- Hz", hzCol, Alignment.CenterHorizontally)
            StripMetric("Temperature", state.temperatureCelsius?.let { "$it °C" } ?: "-- °C", tempCol, Alignment.End)
        }

        // Compact active game/respawn timers readout
        val activeTimers = com.mika.gamespace.data.GameTimersManager.timers.collectAsState().value
        if (activeTimers.isNotEmpty() && !customiseMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(LocalThemePalette.current.shape(10))
                    .background(accent.copy(alpha = 0.14f))
                    .border(0.8.dp, accent.copy(alpha = 0.5f), LocalThemePalette.current.shape(10))
                    .clickable { onTileClick(ToolTileId.TIMERS) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = activeTimers.take(2).joinToString(" • ") {
                        "${it.label} ${com.mika.gamespace.data.GameTimersManager.formatDuration(it.remainingSec)}"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold, fontSize = 10.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (activeTimers.size > 2) {
                    Text("+${activeTimers.size - 2}", style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextPrimary, fontSize = 9.sp))
                }
            }
        }

        // Inline Customise mode: reorder & hide/show tiles right inside the panel
        if (customiseMode) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Customise tiles", style = MaterialTheme.typography.titleMedium.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Reset",
                        style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary),
                        modifier = Modifier.clickable(onClick = onResetTileLayout)
                    )
                    Text(
                        text = "Done",
                        style = MaterialTheme.typography.labelSmall.copy(color = accent, fontWeight = FontWeight.Bold),
                        modifier = Modifier.clickable { onTileClick(ToolTileId.CUSTOMISE) }
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                tileOrder.forEachIndexed { idx, tile ->
                    val hidden = tile in hiddenTiles
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(LocalThemePalette.current.shape(10))
                            .background(Color(0x66242A32))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(tileIcon(tile), contentDescription = null, tint = if (hidden) MikaColors.TextMuted else accent, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = tile.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (hidden) MikaColors.TextMuted else MikaColors.TextPrimary
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (idx > 0) {
                            Icon(
                                Icons.Rounded.ArrowUpward,
                                contentDescription = "Move up",
                                tint = MikaColors.TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onMoveTile(tile, -1) }
                                    .padding(2.dp)
                            )
                        }
                        if (idx < tileOrder.lastIndex) {
                            Icon(
                                Icons.Rounded.ArrowDownward,
                                contentDescription = "Move down",
                                tint = MikaColors.TextSecondary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onMoveTile(tile, 1) }
                                    .padding(2.dp)
                            )
                        }
                        if (tile != ToolTileId.CUSTOMISE) {
                            Icon(
                                imageVector = if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = if (hidden) "Show" else "Hide",
                                tint = if (hidden) MikaColors.TextMuted else MikaColors.TextPrimary,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clickable { onToggleTileHidden(tile) }
                                    .padding(2.dp)
                            )
                        }
                    }
                }
            }
            return@Column
        }

        // Brightness slider with lock icon
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(Color(0x78242A32))
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.14f else 0.24f), LocalThemePalette.current.shape(14))
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .tilePressScale(reduceEffects = state.reduceEffects)
                    .clip(LocalThemePalette.current.shape(10))
                    .background(if (state.brightnessLocked) accent.copy(alpha = 0.25f) else Color.Transparent)
                    .clickable(onClick = onToggleBrightnessLock),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.BrightnessHigh,
                        contentDescription = "Brightness lock",
                        tint = if (state.brightnessLocked) accent else MikaColors.TextPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Icon(
                        imageVector = if (state.brightnessLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                        contentDescription = null,
                        tint = if (state.brightnessLocked) accent else MikaColors.TextSecondary,
                        modifier = Modifier.size(10.dp)
                    )
                }
            }
            Slider(
                value = state.brightnessPreview,
                onValueChange = { if (!state.brightnessLocked) onBrightnessChange(it) },
                enabled = !state.brightnessLocked,
                modifier = Modifier.weight(1f).height(28.dp),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color(0x38FFFFFF),
                    disabledThumbColor = accent.copy(alpha = 0.7f),
                    disabledActiveTrackColor = accent.copy(alpha = 0.6f)
                )
            )
        }

        // Compact non-root Screen Dimmer slider (0–40%)
        val dimPct = (state.screenDimLevel * 100f).roundToInt()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(LocalThemePalette.current.shape(14))
                .background(Color(0x661C222B))
                .border(0.8.dp, Color.White.copy(alpha = if (state.reduceEffects) 0.12f else 0.20f), LocalThemePalette.current.shape(14))
                .padding(horizontal = 10.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.BrightnessLow,
                contentDescription = "Screen dimmer",
                tint = if (dimPct > 0) accent else MikaColors.TextSecondary,
                modifier = Modifier.size(17.dp)
            )
            Text(
                text = "Dim",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    color = MikaColors.TextSecondary,
                    fontWeight = FontWeight.Medium
                )
            )
            Slider(
                value = state.screenDimLevel.coerceIn(0f, ScreenFilterMath.MAX_DIM_LEVEL),
                onValueChange = onScreenDimChange,
                valueRange = 0f..ScreenFilterMath.MAX_DIM_LEVEL,
                modifier = Modifier.weight(1f).height(24.dp),
                colors = SliderDefaults.colors(
                    thumbColor = if (dimPct > 0) accent else MikaColors.TextPrimary,
                    activeTrackColor = accent,
                    inactiveTrackColor = Color(0x33FFFFFF)
                )
            )
            Text(
                text = "$dimPct%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (dimPct > 0) accent else MikaColors.TextSecondary
                )
            )
        }

        // Filtered & ordered 3-column grid of tool tiles + More/Less
        val orderedVisible = tileOrder.filterNot { it in hiddenTiles && it != ToolTileId.CUSTOMISE }
        val showMoreToggle = orderedVisible.size > 9
        val displayed = if (state.toolsExpanded || !showMoreToggle) orderedVisible else orderedVisible.take(9)
        val allItems: List<ToolTileId?> = if (showMoreToggle) displayed + listOf(null) else displayed

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            allItems.chunked(3).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    rowItems.forEach { tile ->
                        if (tile == null) {
                            MoreLessTile(
                                expanded = state.toolsExpanded,
                                reduceEffects = state.reduceEffects,
                                modifier = Modifier.weight(1f),
                                onClick = onToggleMore
                            )
                        } else {
                            val active = tile in state.activeToolTiles ||
                                (tile == ToolTileId.CHAMPIONSHIP_MODE && state.championshipModeActive) ||
                                (tile == ToolTileId.MISTOUCH_LOCK && state.mistouchLockEnabled) ||
                                (tile == ToolTileId.DND && state.blockNotificationsEnabled) ||
                                (tile == ToolTileId.SCREEN_FILTER && state.screenFilterLabel != "Off")
                            val tileAccent = if (tile == ToolTileId.SCREEN_RECORDING && active) {
                                MikaColors.ModeProGamer
                            } else accent
                            val labelOverride = when {
                                tile == ToolTileId.SCREEN_RECORDING && active -> "Stop rec"
                                tile == ToolTileId.SCREEN_FILTER && state.screenFilterLabel != "Off" -> state.screenFilterLabel
                                else -> tile.label
                            }

                            ToolGridTile(
                                tile = tile,
                                labelOverride = labelOverride,
                                active = active,
                                accent = tileAccent,
                                reduceEffects = state.reduceEffects,
                                modifier = Modifier.weight(1f),
                                onClick = { onTileClick(tile) }
                            )
                        }
                    }
                    repeat(3 - rowItems.size) { Spacer(modifier = Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun StripMetric(
    label: String,
    value: String,
    accent: Color,
    alignment: Alignment.Horizontal
) {
    Column(horizontalAlignment = alignment) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = MikaColors.TextPrimary.copy(alpha = 0.85f)
            )
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
        )
    }
}

@Composable
private fun ToolGridTile(
    tile: ToolTileId,
    labelOverride: String,
    active: Boolean,
    accent: Color,
    reduceEffects: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        targetValue = if (active) accent.copy(alpha = 0.24f) else LocalThemePalette.current.tileSurface,
        animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
        label = "tileBg_${tile.name}"
    )
    val fg by animateColorAsState(
        targetValue = if (active) accent else MikaColors.TextPrimary.copy(alpha = 0.9f),
        animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
        label = "tileFg_${tile.name}"
    )
    val iconPop = remember { Animatable(1f) }
    LaunchedEffect(active) {
        if (!reduceEffects && active) {
            iconPop.snapTo(0.82f)
            iconPop.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = 560f))
        }
    }

    Column(
        modifier = modifier
            .height(66.dp)
            .tilePressScale(reduceEffects = reduceEffects)
            .clip(LocalThemePalette.current.shape(13))
            .background(bg)
            .border(
                width = if (active) 1.dp else 0.8.dp,
                color = if (active) accent.copy(alpha = 0.78f) else Color.White.copy(alpha = if (reduceEffects) 0.14f else 0.24f),
                shape = LocalThemePalette.current.shape(13)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = tileIcon(tile),
            contentDescription = labelOverride,
            tint = fg,
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    scaleX = iconPop.value
                    scaleY = iconPop.value
                }
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = labelOverride,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 9.5.sp,
                lineHeight = 11.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = fg
            ),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoreLessTile(
    expanded: Boolean,
    reduceEffects: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f),
        label = "moreLessRot"
    )
    Column(
        modifier = modifier
            .height(66.dp)
            .tilePressScale(reduceEffects = reduceEffects)
            .clip(LocalThemePalette.current.shape(13))
            .background(Color(0x55242A32))
            .border(0.8.dp, Color.White.copy(alpha = if (reduceEffects) 0.12f else 0.22f), LocalThemePalette.current.shape(13))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.ExpandMore,
            contentDescription = if (expanded) "Less" else "More",
            tint = MikaColors.TextPrimary,
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer { rotationZ = rotation }
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = if (expanded) "Less" else "More",
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                color = MikaColors.TextPrimary
            )
        )
    }
}

private fun tileIcon(tile: ToolTileId): ImageVector = when (tile) {
    ToolTileId.ADD_GAME -> Icons.Rounded.AddBox
    ToolTileId.NETWORK -> Icons.Rounded.Public
    ToolTileId.WIFI -> Icons.Rounded.Wifi
    ToolTileId.SYSTEM_STATUS -> Icons.Rounded.Memory
    ToolTileId.CLEANUP -> Icons.Rounded.CleaningServices
    ToolTileId.SCREENSHOT -> Icons.Rounded.ContentCut
    ToolTileId.SCREEN_RECORDING -> Icons.Rounded.Videocam
    ToolTileId.MISTOUCH_LOCK -> Icons.Rounded.TouchApp
    ToolTileId.SCREEN_FILTER -> Icons.Rounded.ColorLens
    ToolTileId.DND -> Icons.Rounded.DoNotDisturbOn
    ToolTileId.CHAMPIONSHIP_MODE -> Icons.Rounded.MilitaryTech
    ToolTileId.STATS_PILL -> Icons.Rounded.Speed
    ToolTileId.TIMERS -> Icons.Rounded.Timer
    ToolTileId.GAME_NOTES -> Icons.Rounded.EditNote
    ToolTileId.GALLERY -> Icons.Rounded.PhotoLibrary
    ToolTileId.MIKA -> Icons.Rounded.AutoAwesome
    ToolTileId.CUSTOMISE -> Icons.Rounded.Edit
}
