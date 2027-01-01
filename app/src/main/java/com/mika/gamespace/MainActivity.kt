package com.mika.gamespace

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mika.gamespace.data.AppLanguageStore
import com.mika.gamespace.data.LocalAppLanguage
import com.mika.gamespace.data.LocalAppStrings
import com.mika.gamespace.overlay.SidebarOverlayService
import com.mika.gamespace.ui.navigation.MikaGameSpaceApp
import com.mika.gamespace.ui.theme.MikaTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val pendingOverlayAction = MutableStateFlow<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        AppLanguageStore.load(this)
        handleIncomingIntent(intent)

        setContent {
            val lang by AppLanguageStore.language.collectAsState()
            val strings = AppLanguageStore.stringsFor(lang)
            val repo = androidx.compose.runtime.remember {
                com.mika.gamespace.data.GameSpaceRepository.get(applicationContext)
            }
            val appPrefs by repo.state.collectAsState()
            androidx.compose.runtime.LaunchedEffect(appPrefs.refreshRateChoice) {
                com.mika.gamespace.profile.SystemControlHelper.applyWindowRefreshRate(
                    this@MainActivity,
                    appPrefs.refreshRateChoice
                )
            }
            CompositionLocalProvider(
                LocalAppLanguage provides lang,
                LocalAppStrings provides strings
            ) {
                MikaTheme(themeOption = appPrefs.themeOption) {
                    MikaGameSpaceApp(
                        pendingOverlayAction = pendingOverlayAction,
                        onConsumeOverlayAction = { pendingOverlayAction.value = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val action = when {
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_SETTINGS, false) ->
                SidebarOverlayService.EXTRA_OPEN_SETTINGS
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_FOCUS, false) ->
                SidebarOverlayService.EXTRA_OPEN_FOCUS
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_MIKA, false) ->
                SidebarOverlayService.EXTRA_OPEN_MIKA
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_ADD_GAME, false) ->
                SidebarOverlayService.EXTRA_OPEN_ADD_GAME
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_SHORTCUT_PICKER, false) ->
                SidebarOverlayService.EXTRA_OPEN_SHORTCUT_PICKER
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_TIMERS, false) ->
                SidebarOverlayService.EXTRA_OPEN_TIMERS
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_NOTES, false) ->
                SidebarOverlayService.EXTRA_OPEN_NOTES
            intent.getBooleanExtra(SidebarOverlayService.EXTRA_OPEN_GALLERY, false) ->
                SidebarOverlayService.EXTRA_OPEN_GALLERY
            else -> null
        }
        if (action != null) {
            pendingOverlayAction.value = action
        }
    }
}
