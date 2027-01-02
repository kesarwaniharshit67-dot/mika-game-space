package com.mika.gamespace.ui.performance

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.DeviceStats
import com.mika.gamespace.data.PermissionsSnapshot
import com.mika.gamespace.ui.state.GamingMode
import com.mika.gamespace.ui.state.HandleSide
import com.mika.gamespace.ui.state.PerformanceTabId
import com.mika.gamespace.ui.state.Phase1UiState
import com.mika.gamespace.ui.state.RefreshRateChoice
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.accentColor
import com.mika.gamespace.ui.theme.backgroundColors
import com.mika.gamespace.ui.theme.liquidAmbientMesh
import com.mika.gamespace.ui.theme.liquidGlassPill
import com.mika.gamespace.ui.theme.liquidPressGlow
import com.mika.gamespace.ui.theme.tilePressScale

@Composable
fun PerformanceScreen(
    state: Phase1UiState,
    stats: DeviceStats,
    permissions: PermissionsSnapshot,
    overlayRunning: Boolean,
    livePingEnabled: Boolean,
    silenceAllIfNoContacts: Boolean,
    warnTempC: Int,
    strongWarnTempC: Int,
    onBack: () -> Unit,
    onSelectTab: (PerformanceTabId) -> Unit,
    onSelectMode: (GamingMode) -> Unit,
    onSelectRefreshChoice: (RefreshRateChoice) -> Unit,
    onToggleMistouch: (Boolean) -> Unit,
    dimmedClockMode: Boolean,
    statsPillEnabled: Boolean,
    launchIntroEnabled: Boolean,
    callPromptEnabled: Boolean,
    callPromptVoiceEnabled: Boolean,
    onToggleDimmedClock: (Boolean) -> Unit,
    onToggleStatsPill: (Boolean) -> Unit,
    onToggleLaunchIntro: (Boolean) -> Unit,
    onToggleCallPrompt: (Boolean) -> Unit,
    onToggleCallPromptVoice: (Boolean) -> Unit,
    onRequestPhonePermissions: () -> Unit,
    onSelectHandleSide: (HandleSide) -> Unit,
    onHandleSizeChange: (Float) -> Unit,
    onHandleOpacityChange: (Float) -> Unit,
    onToggleAutoOpen: (Boolean) -> Unit,
    onTempThresholdsChange: (Int, Int) -> Unit,
    onOpenSessionLogs: () -> Unit,
    onStartOverlay: () -> Unit,
    onStopOverlay: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestDndAccess: () -> Unit,
    onRequestCallScreeningRole: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onToggleLivePing: (Boolean) -> Unit,
    netGuardEnabled: Boolean,
    onToggleNetGuard: (Boolean) -> Unit,
    onToggleBlockNotifications: (Boolean) -> Unit,
    onToggleCallSilencer: (Boolean) -> Unit,
    onToggleSilenceAllNoContacts: (Boolean) -> Unit,
    onShowMessage: (String) -> Unit
) {
    val tp = com.mika.gamespace.ui.theme.LocalThemePalette.current
    val isLandscape = androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
        android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val accent by animateColorAsState(
        targetValue = state.selectedMode.accentColor(),
        animationSpec = MikaMotion.accentCrossfadeSpec(state.reduceEffects),
        label = "perfScreenAccent"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(tp.bgTop, tp.bgMid, tp.bgBottom)))
            .liquidAmbientMesh(primary = tp.primary, secondary = tp.secondary, enabled = !state.reduceEffects)
            .safeDrawingPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = if (isLandscape) 6.dp else 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(if (isLandscape) 38.dp else 44.dp)
                    .liquidPressGlow(reduceEffects = state.reduceEffects)
                    .liquidGlassPill(
                        shape = CircleShape,
                        accent = accent,
                        tintFill = tp.cardSolid,
                        reduceEffects = state.reduceEffects
                    )
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MikaColors.TextPrimary,
                    modifier = Modifier.size(if (isLandscape) 20.dp else 22.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = "My gaming performance",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = if (isLandscape) 18.sp else 21.sp,
                    fontWeight = FontWeight.Bold
                )
            )
        }

        SlidingPerformanceTabs(
            selectedTab = state.selectedTab,
            reduceEffects = state.reduceEffects,
            onSelectTab = onSelectTab
        )

        Spacer(modifier = Modifier.height(6.dp))

        AnimatedContent(
            targetState = state.selectedTab,
            transitionSpec = {
                val dur = if (state.reduceEffects) 80 else 220
                val forward = targetState.ordinal >= initialState.ordinal
                val dir = if (forward) 1 else -1
                (slideInHorizontally(tween(dur)) { dir * it / 5 } + fadeIn(tween(dur))) togetherWith
                    (slideOutHorizontally(tween(dur / 2)) { -dir * it / 6 } + fadeOut(tween(dur / 2)))
            },
            label = "perfTabContent",
            modifier = Modifier.weight(1f)
        ) { tab ->
            when (tab) {
                PerformanceTabId.PERFORMANCE -> PerformanceTab(
                    state = state,
                    stats = stats,
                    accent = accent,
                    warnTempC = warnTempC,
                    onSelectMode = onSelectMode
                )
                PerformanceTabId.DISPLAY -> DisplayTab(
                    state = state,
                    stats = stats,
                    accent = accent,
                    onSelectChoice = onSelectRefreshChoice,
                    onShowMessage = onShowMessage
                )
                PerformanceTabId.CONTROLS -> ControlsTab(
                    state = state,
                    permissions = permissions,
                    overlayRunning = overlayRunning,
                    warnTempC = warnTempC,
                    strongWarnTempC = strongWarnTempC,
                    accent = accent,
                    onToggleMistouch = onToggleMistouch,
                    dimmedClockMode = dimmedClockMode,
                    statsPillEnabled = statsPillEnabled,
                    launchIntroEnabled = launchIntroEnabled,
                    onToggleDimmedClock = onToggleDimmedClock,
                    onToggleStatsPill = onToggleStatsPill,
                    onToggleLaunchIntro = onToggleLaunchIntro,
                    onSelectHandleSide = onSelectHandleSide,
                    onHandleSizeChange = onHandleSizeChange,
                    onHandleOpacityChange = onHandleOpacityChange,
                    onToggleAutoOpen = onToggleAutoOpen,
                    onTempThresholdsChange = onTempThresholdsChange,
                    onOpenSessionLogs = onOpenSessionLogs,
                    onStartOverlay = onStartOverlay,
                    onStopOverlay = onStopOverlay,
                    onRequestOverlayPermission = onRequestOverlayPermission,
                    onRequestUsageAccess = onRequestUsageAccess
                )
                PerformanceTabId.NETWORK -> NetworkTab(
                    state = state,
                    stats = stats,
                    livePingEnabled = livePingEnabled,
                    netGuardEnabled = netGuardEnabled,
                    accent = accent,
                    onToggleLivePing = onToggleLivePing,
                    onToggleNetGuard = onToggleNetGuard,
                    onShowMessage = onShowMessage
                )
                PerformanceTabId.FOCUS -> FocusTab(
                    state = state,
                    permissions = permissions,
                    silenceAllIfNoContacts = silenceAllIfNoContacts,
                    accent = accent,
                    onToggleBlockNotifications = onToggleBlockNotifications,
                    onToggleCallSilencer = onToggleCallSilencer,
                    onToggleSilenceAllNoContacts = onToggleSilenceAllNoContacts,
                    callPromptEnabled = callPromptEnabled,
                    callPromptVoiceEnabled = callPromptVoiceEnabled,
                    onToggleCallPrompt = onToggleCallPrompt,
                    onToggleCallPromptVoice = onToggleCallPromptVoice,
                    onRequestPhonePermissions = onRequestPhonePermissions,
                    onRequestDndAccess = onRequestDndAccess,
                    onRequestCallScreeningRole = onRequestCallScreeningRole,
                    onRequestContactsPermission = onRequestContactsPermission
                )
            }
        }
    }
}

@Composable
private fun SlidingPerformanceTabs(
    selectedTab: PerformanceTabId,
    reduceEffects: Boolean,
    onSelectTab: (PerformanceTabId) -> Unit
) {
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val tabBounds = remember { mutableStateMapOf<PerformanceTabId, Pair<Float, Float>>() }
    val selectedBounds = tabBounds[selectedTab] ?: (0f to 0f)

    val indicatorXPx by animateFloatAsState(
        targetValue = selectedBounds.first,
        animationSpec = if (reduceEffects) tween(90) else spring(stiffness = 500f, dampingRatio = 0.82f),
        label = "tabIndicatorXPx"
    )
    val indicatorW by animateDpAsState(
        targetValue = with(density) { selectedBounds.second.toDp() },
        animationSpec = if (reduceEffects) tween(90) else spring(stiffness = 500f, dampingRatio = 0.82f),
        label = "tabIndicatorW"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(scrollState)
            .padding(horizontal = 20.dp)
    ) {
        val tabTp = com.mika.gamespace.ui.theme.LocalThemePalette.current
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PerformanceTabId.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 17.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) tabTp.primary else MikaColors.TextSecondary.copy(alpha = 0.8f)
                    ),
                    modifier = Modifier
                        .onGloballyPositioned { coords ->
                            tabBounds[tab] = coords.positionInParent().x to coords.size.width.toFloat()
                        }
                        .clickable { onSelectTab(tab) }
                        .padding(vertical = 8.dp)
                )
            }
        }
        Box(modifier = Modifier.height(3.dp)) {
            if (selectedBounds.second > 0f) {
                Box(
                    modifier = Modifier
                        .graphicsLayer { translationX = indicatorXPx }
                        .width(indicatorW)
                        .height(3.dp)
                        .clip(tabTp.pillShape())
                        .background(Brush.horizontalGradient(listOf(tabTp.primary, tabTp.secondary)))
                )
            }
        }
    }
}
