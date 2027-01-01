package com.mika.gamespace.data

import android.os.Build
import java.util.Locale

enum class OemFamily(val displayName: String) {
    OPPO_COLOROS("OPPO (ColorOS)"),
    ONEPLUS_OXYGENOS("OnePlus (OxygenOS)"),
    REALME_UI("Realme (Realme UI)"),
    XIAOMI_HYPEROS("Xiaomi / Redmi / POCO (HyperOS / MIUI)"),
    SAMSUNG_ONEUI("Samsung (One UI)"),
    VIVO_FUNTOUCH_ORIGIN("vivo / iQOO (Funtouch / OriginOS)"),
    TRANSSION_XOS_HIOS("Infinix / Tecno / itel (XOS / HiOS)"),
    HUAWEI_HONOR("Huawei / Honor (EMUI / MagicOS)"),
    STOCK_OTHER("Pixel / Motorola / Nothing / Lava / Stock")
}

data class BrandGuide(
    val family: OemFamily,
    val skinLabel: String,
    val restrictedSettingsSteps: String,
    val missingDotsTip: String,
    val batteryKeepAliveSteps: String,
    val refreshRateSteps: String,
    val extraInstallNote: String? = null
)

/**
 * Multi-brand compatibility guide covering Android 13–17 sideloaded "Restricted settings",
 * OEM background app killers, and high-refresh-rate (90/120/144 Hz) per-app caps.
 *
 * Honest security note: Android 13+ blocks apps from programmatically bypassing
 * Restricted Settings on sideloaded APKs; these steps help the user unlock it safely themselves.
 */
object BrandCompatibilityGuide {

    fun classifyOem(manufacturer: String, brand: String = ""): OemFamily {
        val blob = "$manufacturer $brand".lowercase(Locale.ROOT)
        return when {
            "oppo" in blob -> OemFamily.OPPO_COLOROS
            "oneplus" in blob -> OemFamily.ONEPLUS_OXYGENOS
            "realme" in blob -> OemFamily.REALME_UI
            "xiaomi" in blob || "redmi" in blob || "poco" in blob -> OemFamily.XIAOMI_HYPEROS
            "samsung" in blob -> OemFamily.SAMSUNG_ONEUI
            "vivo" in blob || "iqoo" in blob -> OemFamily.VIVO_FUNTOUCH_ORIGIN
            "infinix" in blob || "tecno" in blob || "itel" in blob -> OemFamily.TRANSSION_XOS_HIOS
            "huawei" in blob || "honor" in blob -> OemFamily.HUAWEI_HONOR
            else -> OemFamily.STOCK_OTHER
        }
    }

    fun forCurrentDevice(socFamily: SocFamily = SocFamily.GENERIC_ARM): BrandGuide {
        return forDevice(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            socFamily = socFamily
        )
    }

    fun forDevice(
        manufacturer: String,
        brand: String = "",
        socFamily: SocFamily = SocFamily.GENERIC_ARM
    ): BrandGuide {
        val family = classifyOem(manufacturer, brand)
        val mediatekNote = if (
            socFamily == SocFamily.MEDIATEK_DIMENSITY ||
            socFamily == SocFamily.MEDIATEK_HELIO ||
            socFamily == SocFamily.MEDIATEK_GENERIC
        ) {
            " (MediaTek phones par DuraSpeed bhi background service pause kar sakta hai.)"
        } else {
            ""
        }

        return when (family) {
            OemFamily.OPPO_COLOROS -> BrandGuide(
                family = family,
                skinLabel = "ColorOS 13–17",
                restrictedSettingsSteps =
                    "1. Pehle greyed-out toggle tap karke \"App was denied access\" dialog dekho.\n" +
                    "2. Neeche \"Open App Info (⋮)\" dabao → top-right 3 dots (⋮) → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Display over other apps aur Usage access ON karo.",
                missingDotsTip = "Agar ⋮ mein option na dikhe: Settings → Apps → App management → Mika Game Space kholo (toggle pehle ek baar tap hona zaroori hai).",
                batteryKeepAliveSteps =
                    "App Info → Battery usage → Allow background activity ON + Allow auto-launch ON. " +
                    "Phone Manager cleanup exceptions mein Mika Game Space add karo.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (120 Hz) choose karo. " +
                    "Kuch ColorOS 14–16 builds mein App-specific refresh rate milta hai; ColorOS 17 kuch non-whitelisted/WebView apps ko 60 Hz cap kar sakta hai.",
                extraInstallNote = "ColorOS Phone Manager scan par \"I understand the risk and continue installing\" choose karna padta hai."
            )

            OemFamily.ONEPLUS_OXYGENOS -> BrandGuide(
                family = family,
                skinLabel = "OxygenOS 13–17",
                restrictedSettingsSteps =
                    "1. Pehle greyed-out toggle tap karke \"App was denied access\" dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" dabao → top-right ⋮ → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Toggle ek baar tap karne ke baad hi App Info ke top-right ⋮ menu mein option dikhta hai.",
                batteryKeepAliveSteps =
                    "Settings → Apps → App management → Mika Game Space → Battery usage → Allow background activity + Allow auto-launch ON.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (120 Hz). " +
                    "Supported builds mein App-specific refresh rate → Mika Game Space → 120 Hz. Kuch ColorOS 17/OOS 17 builds 144/165 Hz per-app toggle limit kar sakte hain.",
                extraInstallNote = null
            )

            OemFamily.REALME_UI -> BrandGuide(
                family = family,
                skinLabel = "Realme UI 4–7",
                restrictedSettingsSteps =
                    "1. Pehle greyed-out toggle tap karke Restricted dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Settings → Apps → App management → Mika Game Space se ⋮ check karo.",
                batteryKeepAliveSteps =
                    "App Info → Battery usage → Allow background activity + Allow auto-launch ON rakho.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (90/120 Hz). " +
                    "App-specific refresh rate available ho to Mika Game Space ko High par rakho.",
                extraInstallNote = null
            )

            OemFamily.XIAOMI_HYPEROS -> BrandGuide(
                family = family,
                skinLabel = "MIUI / HyperOS",
                restrictedSettingsSteps =
                    "1. Greyed-out toggle tap karke dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → neeche ya top-right ⋮ → \"Allow restricted settings\" (kuch HyperOS versions par 10s countdown warning aata hai).\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "HyperOS mein App Info ke bottom bar mein \"More\"/\"⋮\" hota hai. Sideloaded apps par \"Display pop-up windows while running in background\" bhi Other permissions mein ON karo.",
                batteryKeepAliveSteps =
                    "Settings → Apps → Manage apps → Mika Game Space → Autostart ON + Battery saver → No restrictions. " +
                    "Recents mein app lock kar do.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display → Refresh rate → Custom → 120 Hz (Default mode mein OS kai apps ko 60 Hz par rakhta hai).",
                extraInstallNote = "HyperOS install ke time security scan (10–30s) complete hone tak Wait karo."
            )

            OemFamily.SAMSUNG_ONEUI -> BrandGuide(
                family = family,
                skinLabel = "One UI 5–8",
                restrictedSettingsSteps =
                    "1. Pehle greyed-out toggle tap karke Restricted dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → lockscreen confirm.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "One UI 6.1+ par agar APK install hi block ho, to Settings → Security and privacy → Auto Blocker temporarily OFF karke install karo.",
                batteryKeepAliveSteps =
                    "App Info → Battery → Unrestricted. Device care → Battery → Background usage limits → \"Never auto sleeping apps\" mein add karo.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display → Motion smoothness → Adaptive (120 Hz). Power saving ON hone par Samsung 60 Hz lock kar deta hai.",
                extraInstallNote = "One UI 6.1+ Auto Blocker sideloading rok sakta hai."
            )

            OemFamily.VIVO_FUNTOUCH_ORIGIN -> BrandGuide(
                family = family,
                skinLabel = "Funtouch / OriginOS",
                restrictedSettingsSteps =
                    "1. Greyed-out toggle tap karke dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Settings → Apps → See all apps → Mika Game Space → ⋮ check karo.",
                batteryKeepAliveSteps =
                    "App Info → Battery → Unrestricted / High background power usage allow karo. " +
                    "iManager → Security scan / Power management mein trustlist / Autostart ON rakho.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (120 Hz). Smart switch mode kuch static/WebView apps ko 60 Hz par drop kar deta hai.",
                extraInstallNote = "OriginOS external install par lock-screen password maang sakta hai."
            )

            OemFamily.TRANSSION_XOS_HIOS -> BrandGuide(
                family = family,
                skinLabel = "XOS / HiOS / itel OS",
                restrictedSettingsSteps =
                    "1. Greyed-out toggle tap karke Restricted dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Settings → Apps & notifications → Mika Game Space → top-right ⋮ check karo.",
                batteryKeepAliveSteps =
                    "Phone Master → Toolbox → Auto-start management → Mika Game Space ON. " +
                    "Battery → Power Consumption Behavior Control → No restrictions.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (90/120 Hz). Auto-switch static WebView ko 60 Hz kar sakta hai.",
                extraInstallNote = null
            )

            OemFamily.HUAWEI_HONOR -> BrandGuide(
                family = family,
                skinLabel = "EMUI / MagicOS",
                restrictedSettingsSteps =
                    "1. Greyed-out toggle tap karke dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → confirm.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Settings → Apps → Apps → Mika Game Space → ⋮ check karo.",
                batteryKeepAliveSteps =
                    "Settings → Apps → App launch → Mika Game Space → \"Manage manually\" OFF karke Auto-launch, Secondary launch aur Run in background teeno ON rakho.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display & brightness → Screen refresh rate → High (90/120 Hz).",
                extraInstallNote = "Agar install block ho, to Enhanced/Clean Mode check karo."
            )

            OemFamily.STOCK_OTHER -> BrandGuide(
                family = family,
                skinLabel = "Stock / Clean Android",
                restrictedSettingsSteps =
                    "1. Greyed-out toggle tap karke \"App was denied access\" dialog dekho.\n" +
                    "2. \"Open App Info (⋮)\" → top-right ⋮ → \"Allow restricted settings\" → PIN/Fingerprint.\n" +
                    "3. Wapas aake Overlay / Usage access ON karo.",
                missingDotsTip = "Toggle ek baar tap karne ke baad hi App Info mein ⋮ → Allow restricted settings unlock hota hai.",
                batteryKeepAliveSteps =
                    "App Info → App battery usage → Unrestricted choose karo aur \"Pause app activity if unused\" OFF rakho.$mediatekNote",
                refreshRateSteps =
                    "Settings → Display → Smooth Display / Screen refresh rate → High (90/120 Hz).",
                extraInstallNote = null
            )
        }
    }
}
