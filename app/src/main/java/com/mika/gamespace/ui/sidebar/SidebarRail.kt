package com.mika.gamespace.ui.sidebar

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Hexagon
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.ui.state.SidebarTabId
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.MikaMotion
import com.mika.gamespace.ui.theme.tilePressScale
import com.mika.gamespace.ui.theme.LocalThemePalette

@Composable
fun SidebarRail(
    selectedTab: SidebarTabId,
    accent: Color,
    reduceEffects: Boolean,
    shortcutPackages: List<String?> = listOf(null, null, null),
    shortcutIcons: List<ImageBitmap?> = listOf(null, null, null),
    onSelectTab: (SidebarTabId) -> Unit,
    onShortcutClick: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .width(62.dp)
            .clip(LocalThemePalette.current.shape(20))
            .background(LocalThemePalette.current.panelSurface.copy(alpha = 0.88f))
            .border(1.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(20))
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SidebarTabId.entries.forEach { tab ->
            val selected = tab == selectedTab
            val tint by animateColorAsState(
                targetValue = if (selected) accent else MikaColors.TextPrimary.copy(alpha = 0.85f),
                animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
                label = "railTint_${tab.name}"
            )
            val pillBg by animateColorAsState(
                targetValue = if (selected) accent.copy(alpha = 0.16f) else Color.Transparent,
                animationSpec = MikaMotion.accentCrossfadeSpec(reduceEffects),
                label = "railBg_${tab.name}"
            )
            val iconScale by animateFloatAsState(
                targetValue = if (selected && !reduceEffects) 1.12f else 1f,
                animationSpec = spring(dampingRatio = 0.58f, stiffness = 500f),
                label = "railScale_${tab.name}"
            )
            val icon = when (tab) {
                SidebarTabId.PERFORMANCE -> Icons.Rounded.Hexagon
                SidebarTabId.TOOLS -> Icons.Rounded.GridView
                SidebarTabId.ME -> Icons.Rounded.Person
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .tilePressScale(reduceEffects = reduceEffects, pressedScale = 0.92f)
                    .clip(LocalThemePalette.current.shape(12))
                    .background(pillBg)
                    .clickable { onSelectTab(tab) }
                    .padding(vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = tab.name,
                    tint = tint,
                    modifier = Modifier
                        .size(23.dp)
                        .graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        }
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = tab.title,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.5.sp,
                        lineHeight = 11.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = tint
                    ),
                    textAlign = TextAlign.Center
                )
            }
        }

        HorizontalDivider(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            thickness = 1.dp,
            color = LocalThemePalette.current.cardBorder
        )

        // 3 user-selectable app shortcuts
        repeat(3) { index ->
            val pkg = shortcutPackages.getOrNull(index)
            val iconBitmap = shortcutIcons.getOrNull(index)
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .tilePressScale(reduceEffects = reduceEffects, pressedScale = 0.9f)
                    .clip(CircleShape)
                    .background(Color(0x662A3038))
                    .border(
                        1.dp,
                        if (pkg != null) accent.copy(alpha = 0.55f) else LocalThemePalette.current.cardBorder,
                        CircleShape
                    )
                    .clickable { onShortcutClick(index) },
                contentAlignment = Alignment.Center
            ) {
                when {
                    iconBitmap != null -> Image(
                        bitmap = iconBitmap,
                        contentDescription = pkg,
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                    )
                    pkg != null -> Icon(
                        imageVector = Icons.Rounded.Apps,
                        contentDescription = pkg,
                        tint = accent,
                        modifier = Modifier.size(18.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add shortcut ${index + 1}",
                        tint = MikaColors.TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
