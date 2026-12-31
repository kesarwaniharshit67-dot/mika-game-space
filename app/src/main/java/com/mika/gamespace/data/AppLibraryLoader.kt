package com.mika.gamespace.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Queries launcher apps lazily on Dispatchers.IO using <queries> (no QUERY_ALL_PACKAGES).
 * Scales icons down to 80px and keeps them in a tiny LruCache to protect low-end RAM.
 */
object AppLibraryLoader {

    private const val ICON_SIZE_PX = 80
    private const val MAX_CACHED_ICONS = 48
    private val iconCache = LruCache<String, ImageBitmap>(MAX_CACHED_ICONS)

    fun trimCache(evictAll: Boolean) {
        if (evictAll) {
            iconCache.evictAll()
        } else {
            iconCache.trimToSize(MAX_CACHED_ICONS / 2)
        }
    }

    suspend fun loadLauncherApps(context: Context): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val selfPkg = context.packageName
            val queryIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    queryIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(queryIntent, 0)
            }

            resolved
                .asSequence()
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (pkg == selfPkg) return@mapNotNull null
                    val appInfo = info.activityInfo.applicationInfo
                    val label = runCatching { info.loadLabel(pm).toString() }.getOrDefault(pkg)
                    val isGame = isLikelyGame(appInfo)
                    InstalledAppInfo(
                        packageName = pkg,
                        label = label,
                        isLikelyGame = isGame,
                        icon = null // icons load lazily on demand
                    )
                }
                .distinctBy { it.packageName }
                .sortedWith(
                    compareByDescending<InstalledAppInfo> { it.isLikelyGame }
                        .thenBy { it.label.lowercase() }
                )
                .toList()
        }

    suspend fun loadAppIcon(context: Context, packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache.get(packageName)?.let { return@withContext it }
            val pm = context.packageManager
            val drawable = runCatching { pm.getApplicationIcon(packageName) }.getOrNull()
                ?: return@withContext null
            val bitmap = drawableToScaledBitmap(drawable, ICON_SIZE_PX)
            val img = bitmap.asImageBitmap()
            iconCache.put(packageName, img)
            img
        }
    }

    fun getCachedIcon(packageName: String): ImageBitmap? = iconCache.get(packageName)

    fun launchApp(context: Context, packageName: String): Boolean {
        return runCatching {
            val intent = context.packageManager.getLaunchIntentForPackage(packageName)
                ?: return false
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    private fun isLikelyGame(appInfo: ApplicationInfo?): Boolean {
        if (appInfo == null) return false
        return appInfo.category == ApplicationInfo.CATEGORY_GAME
    }

    private fun drawableToScaledBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bitmap
    }
}
