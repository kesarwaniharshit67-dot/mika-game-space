package com.mika.gamespace.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class DetectedGame(
    val packageName: String,
    val label: String
)

data class HiResIconBundle(
    val bitmap: ImageBitmap,
    val accentHex: Long
)

/**
 * Real, non-root automatic game detector using only standard <queries> launcher intents
 * (zero QUERY_ALL_PACKAGES):
 *  1) Android 8.0+ ApplicationInfo.CATEGORY_GAME
 *  2) Legacy FLAG_IS_GAME bit
 *  3) Curated well-known game package allowlist (covers sideloaded / missing-category APKs)
 */
object GameAutoDetector {

    private const val HIRES_ICON_SIZE_PX = 192
    private val hiResCache = LruCache<String, HiResIconBundle>(24)

    fun trimCache(evictAll: Boolean) {
        if (evictAll) hiResCache.evictAll() else hiResCache.trimToSize(12)
    }

    private val KNOWN_EXACT_PACKAGES = setOf(
        "com.dts.freefireth",
        "com.dts.freefiremax",
        "com.pubg.imobile",
        "com.tencent.ig",
        "com.pubg.krmobile",
        "com.vng.pubgmobile",
        "com.rekoo.pubgm",
        "com.tencent.tmgp.pubgmhd",
        "com.activision.callofduty.shooter",
        "com.activision.callofduty.warzone",
        "com.garena.game.codm",
        "com.mihoyo.genshinimpact",
        "com.hoyoverse.hkrpgoversea",
        "com.hoyoverse.nap",
        "com.kurogame.wutheringwaves.global",
        "com.mobile.legends",
        "com.riotgames.league.wildrift",
        "com.riotgames.teamfighttactics",
        "com.epicgames.fortnite",
        "com.mojang.minecraftpe",
        "com.roblox.client",
        "com.innersloth.spacemafia",
        "com.kiloo.subwaysurf",
        "com.imangi.templerun2",
        "com.miniclip.eightballpool",
        "com.miniclip.carrom",
        "com.ludo.king",
        "com.gametion.ludoking",
        "com.nianticlabs.pokemongo",
        "jp.konami.pesam",
        "com.nekki.shadowfight3",
        "com.nekki.shadowfight",
        "com.vectorunit.red",
        "com.ansangha.drdriving",
        "com.fingersoft.hillclimb",
        "com.fingersoft.hcr2",
        "com.firsttouchgames.dls7",
        "com.ea.gp.fifamobile",
        "com.ea.game.pvzfree_row",
        "com.madfingergames.deadtrigger2",
        "com.stumbleguys.games",
        "com.kitkagames.fallbuddies",
        "com.krafton.roadtovalor",
        "com.pubg.newstate"
    )

    private val KNOWN_PREFIXES = listOf(
        "com.supercell.",
        "com.gameloft.",
        "com.ea.gp.",
        "com.ea.game.",
        "com.rockstargames.",
        "com.mihoyo.",
        "com.hoyoverse.",
        "com.dts.freefire",
        "com.garena.game.",
        "com.tencent.ig",
        "com.krafton.",
        "com.rovio.",
        "com.zynga.",
        "com.king.",
        "com.miniclip.",
        "com.nekki.",
        "com.madfingergames.",
        "com.wb.goog."
    )

    /** Pure JVM-testable game classifier. */
    fun isLikelyGame(
        packageName: String,
        androidCategory: Int,
        hasLegacyGameFlag: Boolean,
        ownPackageName: String = "com.mika.gamespace"
    ): Boolean {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        if (pkg.isEmpty() || pkg == ownPackageName.lowercase(Locale.ROOT)) return false
        if (pkg == "com.mika.gamespace" || pkg == "com.mika.gamespace.console") return false
        if (androidCategory == ApplicationInfo.CATEGORY_GAME) return true
        if (hasLegacyGameFlag) return true
        if (pkg in KNOWN_EXACT_PACKAGES) return true
        if (KNOWN_PREFIXES.any { pkg.startsWith(it) }) return true
        return false
    }

    /** Convenience overload for Android ApplicationInfo (API 26+). */
    fun isLikelyGame(packageName: String, appInfo: ApplicationInfo?, ownPackageName: String): Boolean {
        if (appInfo == null) return isLikelyGame(packageName, ApplicationInfo.CATEGORY_UNDEFINED, false, ownPackageName)
        @Suppress("DEPRECATION")
        val legacyGame = (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
        return isLikelyGame(packageName, appInfo.category, legacyGame, ownPackageName)
    }

    /** Queries installed launcher games off the main thread. */
    suspend fun scanDetectedGames(context: Context): List<DetectedGame> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(intent, 0)
            }
        }.getOrDefault(emptyList())

        val seen = HashSet<String>()
        val out = ArrayList<DetectedGame>()
        for (ri in resolved) {
            val pkg = ri.activityInfo?.packageName ?: continue
            if (pkg == context.packageName || !seen.add(pkg)) continue
            val appInfo = ri.activityInfo.applicationInfo
            if (!isLikelyGame(pkg, appInfo, context.packageName)) continue
            val label = runCatching { ri.loadLabel(pm)?.toString() }.getOrNull()
                ?.trim().takeUnless { it.isNullOrBlank() } ?: pkg
            out.add(DetectedGame(pkg, label))
        }
        out.sortedBy { it.label.lowercase(Locale.ROOT) }
    }

    fun getCachedHiRes(packageName: String): HiResIconBundle? = hiResCache.get(packageName)

    /** Loads a crisp 192px icon + dominant vivid accent color for Console X cards. */
    suspend fun loadHiResIconAndAccent(context: Context, packageName: String): HiResIconBundle? {
        hiResCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            hiResCache.get(packageName)?.let { return@withContext it }
            val drawable = runCatching {
                context.packageManager.getApplicationIcon(packageName)
            }.getOrNull() ?: return@withContext null
            val bmp = drawableToBitmap(drawable, HIRES_ICON_SIZE_PX)
            val accent = extractDominantAccentHex(bmp)
            val bundle = HiResIconBundle(bmp.asImageBitmap(), accent)
            hiResCache.put(packageName, bundle)
            bundle
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(canvas)
        return bmp
    }

    /**
     * Extracts a vivid, readable accent color from a game's icon via 20x20 sampling.
     * Falls back to electric cyan if monochrome or unreadable.
     */
    fun extractDominantAccentHex(bitmap: Bitmap?): Long {
        if (bitmap == null) return 0xFF22E6FFL
        return runCatching {
            val scaled = Bitmap.createScaledBitmap(bitmap, 20, 20, true)
            var bestScore = -1f
            var bestR = 34
            var bestG = 230
            var bestB = 255
            val hsv = FloatArray(3)
            for (y in 0 until 20) {
                for (x in 0 until 20) {
                    val px = scaled.getPixel(x, y)
                    if (Color.alpha(px) < 180) continue
                    Color.colorToHSV(px, hsv)
                    val sat = hsv[1]
                    val valB = hsv[2]
                    if (sat < 0.28f || valB < 0.30f || valB > 0.98f) continue
                    val score = sat * 1.6f + valB * 0.7f
                    if (score > bestScore) {
                        bestScore = score
                        bestR = Color.red(px)
                        bestG = Color.green(px)
                        bestB = Color.blue(px)
                    }
                }
            }
            if (scaled !== bitmap) scaled.recycle()
            Color.colorToHSV(Color.rgb(bestR, bestG, bestB), hsv)
            hsv[1] = hsv[1].coerceAtLeast(0.55f).coerceAtMost(0.95f)
            hsv[2] = hsv[2].coerceAtLeast(0.82f)
            Color.HSVToColor(hsv).toLong() and 0xFFFFFFFFL
        }.getOrDefault(0xFF22E6FFL)
    }
}
