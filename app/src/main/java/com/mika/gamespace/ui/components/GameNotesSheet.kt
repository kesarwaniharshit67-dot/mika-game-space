package com.mika.gamespace.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.GameNoteData
import com.mika.gamespace.data.GameNotesStore
import com.mika.gamespace.ui.theme.MikaColors
import kotlin.random.Random
import com.mika.gamespace.ui.theme.LocalThemePalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameNotesSheet(
    games: List<GameEntry>,
    initialGamePackage: String?,
    accent: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { GameNotesStore.get(context) }
    val allData by store.all.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedPkg by remember(games, initialGamePackage) {
        mutableStateOf(
            initialGamePackage?.takeIf { p -> games.any { it.packageName == p } }
                ?: games.firstOrNull()?.packageName
                ?: "_general"
        )
    }
    var luckResult by remember { mutableStateOf<String?>(null) }

    val entry = allData[selectedPkg] ?: GameNoteData()
    val selectedLabel = games.firstOrNull { it.packageName == selectedPkg }?.label ?: "General Notes"

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF13171D),
        contentColor = MikaColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Notes & Match Counter", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = "Manual tally only • Saved offline on device",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Close",
                    tint = MikaColors.TextSecondary,
                    modifier = Modifier.clickable(onClick = onDismiss).padding(6.dp)
                )
            }

            if (games.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    games.forEach { game ->
                        val active = game.packageName == selectedPkg
                        Box(
                            modifier = Modifier
                                .clip(LocalThemePalette.current.shape(10))
                                .background(if (active) accent.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface)
                                .border(1.dp, if (active) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(10))
                                .clickable { selectedPkg = game.packageName }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = game.label,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (active) accent else MikaColors.TextPrimary,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                                ),
                                maxLines = 1
                            )
                        }
                    }
                    val generalActive = selectedPkg == "_general"
                    Box(
                        modifier = Modifier
                            .clip(LocalThemePalette.current.shape(10))
                            .background(if (generalActive) accent.copy(alpha = 0.2f) else LocalThemePalette.current.tileSurface)
                            .border(1.dp, if (generalActive) accent else LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(10))
                            .clickable { selectedPkg = "_general" }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "General",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (generalActive) accent else MikaColors.TextPrimary,
                                fontWeight = if (generalActive) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }

            // Counter cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CounterCard(
                    title = "Kills",
                    value = entry.kills,
                    accent = Color(0xFFF59E0B),
                    modifier = Modifier.weight(1f),
                    onMinus = { store.adjustKills(selectedPkg, -1) },
                    onPlus = { store.adjustKills(selectedPkg, 1) }
                )
                CounterCard(
                    title = "Wins",
                    value = entry.wins,
                    accent = MikaColors.StatusGoodGreen,
                    modifier = Modifier.weight(1f),
                    onMinus = { store.adjustWins(selectedPkg, -1) },
                    onPlus = { store.adjustWins(selectedPkg, 1) }
                )
                CounterCard(
                    title = "Losses",
                    value = entry.losses,
                    accent = MikaColors.ModeProGamer,
                    modifier = Modifier.weight(1f),
                    onMinus = { store.adjustLosses(selectedPkg, -1) },
                    onPlus = { store.adjustLosses(selectedPkg, 1) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val winRate = if (entry.wins + entry.losses > 0) {
                    "${(entry.wins * 100) / (entry.wins + entry.losses)}% win rate"
                } else "Win rate: --"
                Text(winRate, style = MaterialTheme.typography.labelMedium.copy(color = accent))
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(LocalThemePalette.current.tileSurface)
                        .clickable { store.resetCounters(selectedPkg) }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = MikaColors.TextSecondary, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset tally", style = MaterialTheme.typography.labelSmall)
                }
            }

            // Quick Coin / Dice helper
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                QuickLuckChip(
                    label = "Coin Toss",
                    icon = Icons.Rounded.MonetizationOn,
                    accent = accent,
                    modifier = Modifier.weight(1f)
                ) {
                    luckResult = if (Random.nextBoolean()) "Coin: Heads!" else "Coin: Tails!"
                }
                QuickLuckChip(
                    label = "Roll Dice",
                    icon = Icons.Rounded.Casino,
                    accent = accent,
                    modifier = Modifier.weight(1f)
                ) {
                    luckResult = "Dice: ${Random.nextInt(1, 7)}"
                }
            }
            if (luckResult != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(LocalThemePalette.current.shape(10))
                        .background(accent.copy(alpha = 0.14f))
                        .border(1.dp, accent.copy(alpha = 0.45f), LocalThemePalette.current.shape(10))
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = luckResult.orEmpty(),
                        style = MaterialTheme.typography.labelMedium.copy(color = accent, fontWeight = FontWeight.Bold)
                    )
                }
            }

            Text(
                text = "Strategy notes for $selectedLabel",
                style = MaterialTheme.typography.labelMedium.copy(color = MikaColors.TextSecondary)
            )
            OutlinedTextField(
                value = entry.note,
                onValueChange = { store.updateNote(selectedPkg, it) },
                placeholder = { Text("Sensitivity codes, squad callouts, loadouts...") },
                minLines = 4,
                maxLines = 8,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = LocalThemePalette.current.cardBorder,
                    focusedTextColor = MikaColors.TextPrimary,
                    unfocusedTextColor = MikaColors.TextPrimary,
                    cursorColor = accent
                ),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun CounterCard(
    title: String,
    value: Int,
    accent: Color,
    modifier: Modifier = Modifier,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(LocalThemePalette.current.shape(14))
            .background(Color(0xFF1B2028))
            .border(1.dp, accent.copy(alpha = 0.35f), LocalThemePalette.current.shape(14))
            .padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextSecondary))
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.headlineMedium.copy(
                fontSize = 24.sp,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0x44FFFFFF))
                    .clickable(onClick = onMinus),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Remove, contentDescription = "Minus", tint = MikaColors.TextPrimary, modifier = Modifier.size(16.dp))
            }
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.28f))
                    .clickable(onClick = onPlus),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Plus", tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun QuickLuckChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(LocalThemePalette.current.shape(12))
            .background(LocalThemePalette.current.tileSurface)
            .border(0.8.dp, LocalThemePalette.current.cardBorder, LocalThemePalette.current.shape(12))
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}
