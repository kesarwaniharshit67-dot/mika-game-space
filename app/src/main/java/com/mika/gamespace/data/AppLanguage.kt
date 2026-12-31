package com.mika.gamespace.data

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Runtime multi-language system (Hinglish, English, Hindi).
 * Persisted locally in SharedPreferences and applied instantly without restarting the app.
 */
enum class AppLanguage(val code: String, val displayName: String) {
    HINGLISH("hi-Latn", "Hinglish"),
    ENGLISH("en", "English"),
    HINDI("hi", "हिन्दी");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: HINGLISH
    }
}

data class AppStrings(
    val languageLabel: String,
    val menuTitle: String,
    val overlayActive: String,
    val noGameAdded: String,
    val playedIn30Days: (String) -> String,
    val allowUsageHint: String,
    val modeLabel: (String) -> String,
    val perfSettings: String,
    val launch: String,
    val addGame: String,
    val menuMikaTitle: String,
    val menuMikaSub: String,
    val menuPerfTitle: String,
    val menuPerfSub: String,
    val menuChecklistTitle: String,
    val menuChecklistSub: String,
    val menuMomentsTitle: String,
    val menuMomentsSub: String,
    val menuTimersTitle: String,
    val menuTimersSub: String,
    val menuNotesTitle: String,
    val menuNotesSub: String,
    val menuOverlayStart: String,
    val menuOverlayShow: String,
    val menuOverlayAllowed: String,
    val menuOverlayNeeded: String,
    val menuLogsTitle: String,
    val menuLogsSub: String,
    val menuSidebarPreviewTitle: String,
    val menuSidebarPreviewSub: String,
    val menuSetupTitle: String,
    val menuSetupSub: String,
    val menuFeedbackTitle: String,
    val menuFeedbackSub: String,
    val menuUsageTitle: String,
    val menuUsageSub: String,
    val themeSection: String,
    val meTitle: String,
    val meFeedbackTitle: String,
    val meFeedbackSub: String,
    val feedbackTitle: String,
    val feedbackSubtitle: String,
    val feedbackCategoryLabel: String,
    val feedbackHint: String,
    val feedbackIncludeDevice: String,
    val feedbackIncludeCrash: String,
    val feedbackPreviewLabel: String,
    val feedbackPrivacyNote: String,
    val feedbackOpenGithub: String,
    val feedbackShare: String,
    val feedbackCopy: String,
    val feedbackCopied: String,
    val feedbackNoBrowser: String,
    val crashDialogTitle: String,
    val crashDialogBody: String,
    val crashDialogReport: String,
    val crashDialogCopy: String,
    val crashDialogDismiss: String,
    val crashActivityTitle: String,
    val crashActivitySubtitle: String,
    val crashActivityGithub: String,
    val crashActivityShare: String,
    val crashActivityCopy: String,
    val crashActivityRestart: String,
    val catBug: String,
    val catGraphics: String,
    val catVoice: String,
    val catSuggestion: String
)

private val HINGLISH_STRINGS = AppStrings(
    languageLabel = "Language / Bhasha",
    menuTitle = "Mika Game Space",
    overlayActive = "Overlay active",
    noGameAdded = "No game added",
    playedIn30Days = { m -> "Played $m min in last 30 days" },
    allowUsageHint = "Play time ke liye Usage access allow karo",
    modeLabel = { m -> "Mode: $m" },
    perfSettings = "Performance settings",
    launch = "Launch",
    addGame = "Add game",
    menuMikaTitle = "Mika AI companion",
    menuMikaSub = "Lively 3D avatar (360°), floating 3D, outfits, voice & Keystore AI key",
    menuPerfTitle = "My gaming performance",
    menuPerfSub = "Live Triangle stats, Display, Controls, Network, Focus & Call Prompt",
    menuChecklistTitle = "Esports pre-match checklist",
    menuChecklistSub = "DND, Call Silencer, Call Prompt, Clock & thermal check karo",
    menuMomentsTitle = "My Moments gallery",
    menuMomentsSub = "Mika Game Space ke saved screenshots & recordings",
    menuTimersTitle = "Game / respawn timers (4 slots)",
    menuTimersSub = "Voice aur notification alert ke saath countdown timers",
    menuNotesTitle = "Notes & match counter",
    menuNotesSub = "Per-game notes, manual Kills/Wins/Losses tally, coin & dice",
    menuOverlayStart = "Start system side bar overlay",
    menuOverlayShow = "Show floating MIKA BOOST handle",
    menuOverlayAllowed = "Display over other apps: Allowed",
    menuOverlayNeeded = "Permission needed: Display over other apps",
    menuLogsTitle = "Session logs & graphs",
    menuLogsSub = "Temperature, free RAM, battery & warnings dekho",
    menuSidebarPreviewTitle = "In-app side bar preview",
    menuSidebarPreviewSub = "App se bahar jaye bina MIKA BOOST layout test karo",
    menuSetupTitle = "Run setup again",
    menuSetupSub = "Mic, Phone, Notifications & special permissions review karo",
    menuFeedbackTitle = "Feedback & bug report",
    menuFeedbackSub = "GitHub issue, Share ya Copy — sirf aapke permission se",
    menuUsageTitle = "Allow Usage access",
    menuUsageSub = "30-day play time & game auto-open ke liye chahiye",
    themeSection = "Theme (8 brand styles)",
    meTitle = "Me",
    meFeedbackTitle = "Feedback & bug report",
    meFeedbackSub = "Bug/lag report bhejo (public GitHub ya Share)",
    feedbackTitle = "Feedback & Bug Report",
    feedbackSubtitle = "Apne phone par koi bug, crash ya lag dikha ho to yahan se share karo.",
    feedbackCategoryLabel = "Category",
    feedbackHint = "Kya hua? (Steps, game naam, screen size, ya suggestion likho)",
    feedbackIncludeDevice = "Device info attach karo (no personal data)",
    feedbackIncludeCrash = "Last crash log attach karo",
    feedbackPreviewLabel = "Report preview (ye hi bheja jayega)",
    feedbackPrivacyNote = "Koi bhi data background mein chupke se upload nahi hota. Report sirf tab bheja jata hai jab aap khud button tap karte ho.",
    feedbackOpenGithub = "GitHub Issue kholo",
    feedbackShare = "Share",
    feedbackCopy = "Copy",
    feedbackCopied = "Report copy ho gaya!",
    feedbackNoBrowser = "Browser nahi mila — Report copy karke share karo.",
    crashDialogTitle = "Pichhli baar app crash hua tha",
    crashDialogBody = "Crash log aapke phone par locally saved hai. Koi data chupke se upload nahi hua. Kya aap report bhejna chahte ho?",
    crashDialogReport = "View & Report",
    crashDialogCopy = "Copy Log",
    crashDialogDismiss = "Band karo",
    crashActivityTitle = "Mika Game Space ruk gaya",
    crashActivitySubtitle = "Ek error aa gaya. Neeche log save hai — aap copy, share ya GitHub par report kar sakte ho:",
    crashActivityGithub = "GitHub Report",
    crashActivityShare = "Share Log",
    crashActivityCopy = "Copy Log",
    crashActivityRestart = "Restart App",
    catBug = "Bug / Crash",
    catGraphics = "Graphics / Lag",
    catVoice = "Voice / Mika",
    catSuggestion = "Suggestion"
)

private val ENGLISH_STRINGS = AppStrings(
    languageLabel = "Language",
    menuTitle = "Mika Game Space",
    overlayActive = "Overlay active",
    noGameAdded = "No game added",
    playedIn30Days = { m -> "Played $m min in last 30 days" },
    allowUsageHint = "Tap to allow Usage access for play time",
    modeLabel = { m -> "Mode: $m" },
    perfSettings = "Performance settings",
    launch = "Launch",
    addGame = "Add game",
    menuMikaTitle = "Mika AI companion",
    menuMikaSub = "Lively 3D avatar (360°), floating 3D, outfits, voice & Keystore AI key",
    menuPerfTitle = "My gaming performance",
    menuPerfSub = "Live Triangle stats, Display, Controls, Network, Focus & Call Prompt",
    menuChecklistTitle = "Esports pre-match checklist",
    menuChecklistSub = "Verify DND, Call Silencer, Call Prompt, Clock & thermal before playing",
    menuMomentsTitle = "My Moments gallery",
    menuMomentsSub = "Screenshots & recordings saved by Mika Game Space",
    menuTimersTitle = "Game / respawn timers (4 slots)",
    menuTimersSub = "Simultaneous countdown timers with voice & notification alert",
    menuNotesTitle = "Notes & match counter",
    menuNotesSub = "Per-game notes, manual Kills/Wins/Losses tally, coin & dice",
    menuOverlayStart = "Start system side bar overlay",
    menuOverlayShow = "Show floating MIKA BOOST handle",
    menuOverlayAllowed = "Display over other apps: Allowed",
    menuOverlayNeeded = "Permission needed: Display over other apps",
    menuLogsTitle = "Session logs & graphs",
    menuLogsSub = "View temperature, free RAM, battery & warnings (incl. last 2 min)",
    menuSidebarPreviewTitle = "In-app side bar preview",
    menuSidebarPreviewSub = "Test MIKA BOOST layout without leaving the app",
    menuSetupTitle = "Run setup again",
    menuSetupSub = "Review Mic, Phone, Notifications & special permissions",
    menuFeedbackTitle = "Feedback & bug report",
    menuFeedbackSub = "Open GitHub issue, Share, or Copy — only when you choose",
    menuUsageTitle = "Allow Usage access",
    menuUsageSub = "Needed for 30-day play time & auto-open in games",
    themeSection = "Theme (8 brand styles)",
    meTitle = "Me",
    meFeedbackTitle = "Feedback & bug report",
    meFeedbackSub = "Report bugs/lag via public GitHub or Share",
    feedbackTitle = "Feedback & Bug Report",
    feedbackSubtitle = "Found a bug, crash, or lag on your device? Send a transparent report here.",
    feedbackCategoryLabel = "Category",
    feedbackHint = "What happened? (Include steps, game name, or feature idea)",
    feedbackIncludeDevice = "Attach device info (no personal data)",
    feedbackIncludeCrash = "Attach last saved crash log",
    feedbackPreviewLabel = "Report preview (exact text to send)",
    feedbackPrivacyNote = "Nothing is ever uploaded silently in the background. Reports are sent only when you tap a button below.",
    feedbackOpenGithub = "Open GitHub Issue",
    feedbackShare = "Share",
    feedbackCopy = "Copy",
    feedbackCopied = "Report copied!",
    feedbackNoBrowser = "No browser found — report copied, please paste or share.",
    crashDialogTitle = "Last session crashed",
    crashDialogBody = "The crash log was saved locally on your phone. Nothing was uploaded automatically. Would you like to report it?",
    crashDialogReport = "View & Report",
    crashDialogCopy = "Copy Log",
    crashDialogDismiss = "Dismiss",
    crashActivityTitle = "Mika Game Space stopped",
    crashActivitySubtitle = "An error occurred. The log is saved locally — you can copy, share, or report it on GitHub:",
    crashActivityGithub = "GitHub Report",
    crashActivityShare = "Share Log",
    crashActivityCopy = "Copy Log",
    crashActivityRestart = "Restart App",
    catBug = "Bug / Crash",
    catGraphics = "Graphics / Lag",
    catVoice = "Voice / Mika",
    catSuggestion = "Suggestion"
)

private val HINDI_STRINGS = AppStrings(
    languageLabel = "भाषा (Language)",
    menuTitle = "Mika Game Space",
    overlayActive = "ओवरले चालू है",
    noGameAdded = "कोई गेम नहीं जोड़ा गया",
    playedIn30Days = { m -> "पिछले 30 दिनों में $m मिनट खेला" },
    allowUsageHint = "प्ले टाइम देखने के लिए Usage access दें",
    modeLabel = { m -> "मोड: $m" },
    perfSettings = "परफॉर्मेंस सेटिंग्स",
    launch = "चलाएँ",
    addGame = "गेम जोड़ें",
    menuMikaTitle = "Mika AI साथी",
    menuMikaSub = "3D अवतार (360°), फ्लोटिंग 3D, आउटफिट, वॉइस और Keystore AI की",
    menuPerfTitle = "मेरी गेमिंग परफॉर्मेंस",
    menuPerfSub = "लाइव ट्रायंगल स्टैट्स, डिस्प्ले, कंट्रोल, नेटवर्क, फोकस",
    menuChecklistTitle = "प्री-मैच चेकलिस्ट",
    menuChecklistSub = "खेलने से पहले DND, कॉल साइलेंसर और तापमान जाँचें",
    menuMomentsTitle = "My Moments गैलरी",
    menuMomentsSub = "ऐप द्वारा सेव किए गए स्क्रीनशॉट और रिकॉर्डिंग",
    menuTimersTitle = "गेम / रिस्पॉन टाइमर (4 स्लॉट)",
    menuTimersSub = "वॉइस और नोटिफिकेशन अलर्ट के साथ काउंटडाउन टाइमर",
    menuNotesTitle = "नोट्स और मैच काउंटर",
    menuNotesSub = "गेम नोट्स, मैनुअल किल्स/जीत/हार काउंटर, कॉइन और डाइस",
    menuOverlayStart = "साइड बार ओवरले चालू करें",
    menuOverlayShow = "MIKA BOOST हैंडल दिखाएँ",
    menuOverlayAllowed = "Display over other apps: चालू",
    menuOverlayNeeded = "अनुमति चाहिए: Display over other apps",
    menuLogsTitle = "सेशन लॉग और ग्राफ",
    menuLogsSub = "तापमान, फ्री RAM, बैटरी और चेतावनियाँ देखें",
    menuSidebarPreviewTitle = "साइड बार प्रीव्यू",
    menuSidebarPreviewSub = "ऐप के अंदर ही MIKA BOOST लेआउट टेस्ट करें",
    menuSetupTitle = "सेटअप दोबारा चलाएँ",
    menuSetupSub = "माइक, फोन, नोटिफिकेशन और खास अनुमतियाँ जाँचें",
    menuFeedbackTitle = "फीडबैक और बग रिपोर्ट",
    menuFeedbackSub = "GitHub इश्यु, शेयर या कॉपी — सिर्फ आपकी मर्ज़ी से",
    menuUsageTitle = "Usage access की अनुमति दें",
    menuUsageSub = "30-दिन का प्ले टाइम और ऑटो-ओपन के लिए ज़रूरी",
    themeSection = "थीम (8 ब्रांड स्टाइल)",
    meTitle = "मैं (Me)",
    meFeedbackTitle = "फीडबैक और बग रिपोर्ट",
    meFeedbackSub = "बग या लैग रिपोर्ट भेजें (GitHub या शेयर)",
    feedbackTitle = "फीडबैक और बग रिपोर्ट",
    feedbackSubtitle = "आपके फोन पर कोई बग, क्रैश या लैग दिखे तो यहाँ से रिपोर्ट शेयर करें।",
    feedbackCategoryLabel = "श्रेणी",
    feedbackHint = "क्या हुआ? (स्टेप्स, गेम का नाम या सुझाव लिखें)",
    feedbackIncludeDevice = "डिवाइस जानकारी जोड़ें (कोई निजी डेटा नहीं)",
    feedbackIncludeCrash = "आखिरी क्रैश लॉग जोड़ें",
    feedbackPreviewLabel = "रिपोर्ट प्रीव्यू (यही भेजा जाएगा)",
    feedbackPrivacyNote = "बैकग्राउंड में चुपके से कोई डेटा अपलोड नहीं होता। रिपोर्ट सिर्फ तभी जाती है जब आप खुद बटन दबाते हैं।",
    feedbackOpenGithub = "GitHub इश्यु खोलें",
    feedbackShare = "शेयर",
    feedbackCopy = "कॉपी",
    feedbackCopied = "रिपोर्ट कॉपी हो गई!",
    feedbackNoBrowser = "ब्राउज़र नहीं मिला — रिपोर्ट कॉपी हो गई है, शेयर करें।",
    crashDialogTitle = "पिछली बार ऐप क्रैश हुआ था",
    crashDialogBody = "क्रैश लॉग आपके फोन में सेव है। कुछ भी अपने-आप अपलोड नहीं हुआ। क्या आप रिपोर्ट भेजना चाहते हैं?",
    crashDialogReport = "देखें और रिपोर्ट करें",
    crashDialogCopy = "लॉग कॉपी करें",
    crashDialogDismiss = "बंद करें",
    crashActivityTitle = "Mika Game Space बंद हो गया",
    crashActivitySubtitle = "एक त्रुटि आई। लॉग यहाँ सेव है — आप इसे कॉपी, शेयर या GitHub पर रिपोर्ट कर सकते हैं:",
    crashActivityGithub = "GitHub रिपोर्ट",
    crashActivityShare = "लॉग शेयर करें",
    crashActivityCopy = "लॉग कॉपी",
    crashActivityRestart = "ऐप दोबारा चलाएँ",
    catBug = "बग / क्रैश",
    catGraphics = "ग्राफिक्स / लैग",
    catVoice = "वॉइस / Mika",
    catSuggestion = "सुझाव"
)

object AppLanguageStore {
    private const val PREFS_NAME = "mika_language_prefs"
    private const val KEY_LANG = "app_language"

    private val _language = MutableStateFlow(AppLanguage.HINGLISH)
    val language: StateFlow<AppLanguage> = _language.asStateFlow()

    @Volatile
    private var loaded = false

    fun load(context: Context): AppLanguage {
        if (!loaded) {
            synchronized(this) {
                if (!loaded) {
                    val code = context.applicationContext
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .getString(KEY_LANG, AppLanguage.HINGLISH.code)
                    _language.value = AppLanguage.fromCode(code)
                    loaded = true
                }
            }
        }
        return _language.value
    }

    fun set(context: Context, lang: AppLanguage) {
        _language.value = lang
        loaded = true
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANG, lang.code)
            .apply()
    }

    fun stringsFor(lang: AppLanguage): AppStrings = when (lang) {
        AppLanguage.HINGLISH -> HINGLISH_STRINGS
        AppLanguage.ENGLISH -> ENGLISH_STRINGS
        AppLanguage.HINDI -> HINDI_STRINGS
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.HINGLISH }
val LocalAppStrings = staticCompositionLocalOf { AppLanguageStore.stringsFor(AppLanguage.HINGLISH) }
