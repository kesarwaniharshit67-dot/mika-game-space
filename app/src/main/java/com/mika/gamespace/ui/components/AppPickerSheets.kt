package com.mika.gamespace.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.data.AppLibraryLoader
import com.mika.gamespace.data.GameEntry
import com.mika.gamespace.data.InstalledAppInfo
import com.mika.gamespace.ui.theme.MikaColors
import com.mika.gamespace.ui.theme.accentColor

@Composable
fun LazyAppIcon(
    packageName: String,
    modifier: Modifier = Modifier,
    fallbackTint: Color = MikaColors.TextSecondary
) {
    val context = LocalContext.current
    var bitmap by remember(packageName) {
        mutableStateOf(AppLibraryLoader.getCachedIcon(packageName))
    }

    LaunchedEffect(packageName) {
        if (bitmap == null) {
            bitmap = AppLibraryLoader.loadAppIcon(context, packageName)
        }
    }

    val current = bitmap
    if (current != null) {
        Image(
            bitmap = current,
            contentDescription = null,
            modifier = modifier.clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0x5530363F)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.SportsEsports,
                contentDescription = null,
                tint = fallbackTint,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun AppPickerSheetContent(
    title: String,
    subtitle: String,
    addedPackages: Set<String>,
    allowClearLabel: String? = null,
    onClear: (() -> Unit)? = null,
    onPick: (InstalledAppInfo) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledAppInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        loading = true
        apps = AppLibraryLoader.loadLauncherApps(context)
        loading = false
    }

    val filtered = remember(apps, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) apps else apps.filter {
            it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(subtitle, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search apps / games...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MikaColors.HomeNeonGreen,
                unfocusedBorderColor = MikaColors.CardBorderSubtle,
                focusedTextColor = MikaColors.TextPrimary,
                unfocusedTextColor = MikaColors.TextPrimary,
                cursorColor = MikaColors.HomeNeonGreen
            )
        )

        if (allowClearLabel != null && onClear != null) {
            TextButton(onClick = onClear) {
                Text(allowClearLabel, color = MikaColors.ModeProGamer)
            }
        }

        if (loading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = MikaColors.HomeNeonGreen)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Apps background mein load ho rahe hain...", style = MaterialTheme.typography.bodySmall)
                }
            }
        } else if (filtered.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("Koi app nahi mila.", style = MaterialTheme.typography.bodyMedium)
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 4.dp)
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    val added = app.packageName in addedPackages
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (added) MikaColors.HomeNeonGreen.copy(alpha = 0.12f) else Color(0xFF1A1E24))
                            .border(
                                1.dp,
                                if (added) MikaColors.HomeNeonGreen.copy(alpha = 0.65f) else MikaColors.CardBorderSubtle,
                                RoundedCornerShape(14.dp)
                            )
                            .clickable { onPick(app) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyAppIcon(
                            packageName = app.packageName,
                            modifier = Modifier.size(40.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = app.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (app.isLikelyGame) {
                                    Text(
                                        text = "Game",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = MikaColors.HomeNeonGreen,
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                }
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall.copy(color = MikaColors.TextMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = if (added) Icons.Rounded.Check else Icons.Rounded.Add,
                            contentDescription = null,
                            tint = if (added) MikaColors.HomeNeonGreen else MikaColors.TextSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun AllGamesSheetContent(
    games: List<GameEntry>,
    playTimeMinutes: Map<String, Int>?,
    onAddClick: () -> Unit,
    onSelect: (GameEntry) -> Unit,
    onLaunch: (GameEntry) -> Unit,
    onRemove: (GameEntry) -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 26.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("All games (${games.size})", style = MaterialTheme.typography.titleLarge)
            Row {
                IconButton(onClick = onAddClick) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add game", tint = MikaColors.HomeNeonGreen)
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
                }
            }
        }

        if (games.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Abhi koi game add nahi kiya hai.", style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onAddClick) {
                    Text("+ Game add karo", color = MikaColors.HomeNeonGreen)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(games, key = { it.packageName }) { game ->
                    val min = playTimeMinutes?.get(game.packageName)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFF1A1E24))
                            .border(1.dp, MikaColors.CardBorderSubtle, RoundedCornerShape(16.dp))
                            .clickable { onSelect(game) }
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LazyAppIcon(packageName = game.packageName, modifier = Modifier.size(44.dp))
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = game.label,
                                style = MaterialTheme.typography.titleMedium.copy(fontSize = 15.sp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Played ${min ?: "--"} min • ${game.mode.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = game.mode.accentColor().copy(alpha = 0.9f)
                            )
                        }
                        IconButton(onClick = { onLaunch(game) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Launch", tint = MikaColors.HomeNeonGreen)
                        }
                        IconButton(onClick = { onRemove(game) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove", tint = MikaColors.ModeProGamer)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PermissionRationaleDialog(
    title: String,
    reason: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MikaColors.CardSurfaceSolid,
        titleContentColor = MikaColors.TextPrimary,
        textContentColor = MikaColors.TextSecondary,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(reason, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = MikaColors.HomeNeonGreen, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Not now", color = MikaColors.TextSecondary)
            }
        }
    )
}
