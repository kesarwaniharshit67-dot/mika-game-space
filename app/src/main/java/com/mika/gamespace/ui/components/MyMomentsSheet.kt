package com.mika.gamespace.ui.components

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mika.gamespace.ui.theme.MikaColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.mika.gamespace.ui.theme.LocalThemePalette
import com.mika.gamespace.ui.theme.liquidGlassSurface

@Immutable
data class MomentItem(
    val uri: Uri,
    val name: String,
    val sizeBytes: Long,
    val dateAddedMs: Long,
    val isVideo: Boolean
)

/**
 * Moto Gametime-inspired "My Moments" gallery reading real app-owned screenshots
 * (Pictures/MikaGameSpace) and recordings (Movies/MikaGameSpace) from MediaStore.
 * No extra storage permission required on Android 10-14 for our own created media.
 */
@Composable
fun MyMomentsSheetContent(
    accent: Color,
    onShowMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var items by remember { mutableStateOf<List<MomentItem>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        items = loadMikaMoments(context)
        loading = false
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, tint = accent)
                Spacer(modifier = Modifier.width(8.dp))
                Text("My Moments", style = MaterialTheme.typography.titleLarge)
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = MikaColors.TextSecondary)
            }
        }

        val needsLegacyStorage = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.READ_EXTERNAL_STORAGE
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        when {
            loading -> Text("Loading saved captures…", style = MaterialTheme.typography.bodySmall)
            needsLegacyStorage -> Text(
                "Android 8/9 par saved screenshots aur recordings dekhne ke liye Storage permission allow karein (Settings > Apps > Mika Game Space > Permissions).",
                style = MaterialTheme.typography.bodySmall
            )
            items.isEmpty() -> Text(
                "Abhi koi screenshot ya recording nahi hai. Side bar ke Screenshot / Record tile se capture karo — sab yahan dikhega!",
                style = MaterialTheme.typography.bodySmall
            )
            else -> {
                val maxMomentsHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.56f)
                    .coerceIn(150f, 360f).dp
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(maxMomentsHeight),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(items, key = { it.uri.toString() }) { item ->
                        MomentRow(
                            item = item,
                            accent = accent,
                            onOpen = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW)
                                            .setDataAndType(item.uri, if (item.isVideo) "video/*" else "image/*")
                                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }.onFailure {
                                    onShowMessage("Is file ko open karne ke liye viewer app nahi mila.")
                                }
                            },
                            onShare = {
                                runCatching {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = if (item.isVideo) "video/*" else "image/*"
                                        putExtra(Intent.EXTRA_STREAM, item.uri)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(
                                        Intent.createChooser(share, "Share moment")
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    )
                                }
                            },
                            onDelete = {
                                val deleted = runCatching {
                                    context.contentResolver.delete(item.uri, null, null) > 0
                                }.getOrDefault(false)
                                if (deleted) {
                                    items = items.filterNot { it.uri == item.uri }
                                    onShowMessage("Deleted ${item.name}")
                                } else {
                                    onShowMessage("Delete failed (open Gallery app to remove).")
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MomentRow(
    item: MomentItem,
    accent: Color,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit
) {
    val ctx = LocalContext.current
    val tp = LocalThemePalette.current
    var thumb by remember(item.uri) { mutableStateOf<ImageBitmap?>(null) }

    LaunchedEffect(item.uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            thumb = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.loadThumbnail(item.uri, Size(144, 144), null).asImageBitmap()
                }.getOrNull()
            }
        }
    }

    val dateStr = remember(item.dateAddedMs) {
        SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(item.dateAddedMs))
    }
    val sizeMb = String.format(Locale.US, "%.1f MB", item.sizeBytes / (1024f * 1024f))

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .liquidGlassSurface(
                shape = tp.shape(14),
                baseColor = tp.cardSolid,
                accent = accent,
                alpha = 0.54f
            )
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(LocalThemePalette.current.shape(10))
                .background(Color(0xFF0E1116)),
            contentAlignment = Alignment.Center
        ) {
            val bmp = thumb
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp)
                )
            } else {
                Icon(
                    imageVector = if (item.isVideo) Icons.Rounded.Videocam else Icons.Rounded.Image,
                    contentDescription = null,
                    tint = accent
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${if (item.isVideo) "Video" else "Photo"} • $sizeMb • $dateStr",
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, color = MikaColors.TextMuted)
            )
        }
        IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.Share, contentDescription = "Share", tint = accent, modifier = Modifier.size(18.dp))
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = MikaColors.ModeProGamer, modifier = Modifier.size(18.dp))
        }
    }
}

private suspend fun loadMikaMoments(context: Context): List<MomentItem> = withContext(Dispatchers.IO) {
    val result = mutableListOf<MomentItem>()
    val cr = context.contentResolver

    fun queryCollection(collection: Uri, isVideo: Boolean) {
        runCatching {
            val isScoped = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
            if (!isScoped && androidx.core.content.ContextCompat.checkSelfPermission(
                    context,
                    android.Manifest.permission.READ_EXTERNAL_STORAGE
                ) != android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                return@runCatching
            }
            @Suppress("DEPRECATION")
            val pathCol = if (isScoped) {
                MediaStore.MediaColumns.RELATIVE_PATH
            } else {
                MediaStore.MediaColumns.DATA
            }
            val proj = arrayOf(
                MediaStore.MediaColumns._ID,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_ADDED,
                pathCol
            )
            val sel = "$pathCol LIKE ?"
            val args = arrayOf("%MikaGameSpace%")
            cr.query(collection, proj, sel, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(idCol)
                    val name = cursor.getString(nameCol) ?: "Capture"
                    val size = cursor.getLong(sizeCol)
                    val addedSec = cursor.getLong(dateCol)
                    val uri = ContentUris.withAppendedId(collection, id)
                    result.add(MomentItem(uri, name, size, addedSec * 1000L, isVideo))
                }
            }
        }
    }

    queryCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, isVideo = false)
    queryCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, isVideo = true)
    result.sortByDescending { it.dateAddedMs }
    result
}
