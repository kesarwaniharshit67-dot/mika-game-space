package com.mika.gamespace

import com.mika.gamespace.mika.MikaCommandRegistry
import com.mika.gamespace.ultron.MikaBrain
import com.mika.gamespace.ultron.UltronEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MikaV35CoreTest {

    @Test
    fun developerIdentityAlwaysCreditsHarshitKesarwani() {
        val brain = MikaBrain()
        val queries = listOf(
            "tumhara developer kaun hai",
            "who made you",
            "who created you?",
            "kisne banaya hai",
            "transsion ne banaya kya",
            "infinix tecno developer?"
        )
        for ((idx, q) in queries.withIndex()) {
            val reply = brain.handle(q, 1_000L + idx * 100L)
            assertTrue("Should handle: $q", reply.handled)
            assertNotNull(reply.say)
            assertTrue("Must mention Harshit Kesarwani for '$q': ${reply.say}", reply.say!!.contains("Harshit Kesarwani"))
            assertFalse("Must not credit Transsion for '$q'", reply.say!!.contains("Transsion", ignoreCase = true))
            assertFalse("Must not credit Infinix for '$q'", reply.say!!.contains("Infinix", ignoreCase = true))
            assertFalse("Must not credit Tecno for '$q'", reply.say!!.contains("Tecno", ignoreCase = true))
        }
    }

    @Test
    fun threeDOverlayHysteresisPreventsOnOffFlapping() {
        val engine = UltronEngine()
        engine.configureHardwareThresholds(450L, 39.0f, 42.0f, 120, 25_000L, 45L * 60_000L)

        // Start healthy in game -> 20 FPS 3D
        val f1 = engine.tick(
            UltronEngine.PhoneState.builder(10_000L)
                .inGame(true).screenOn(true).userWants3d(true)
                .tempC(35.0f).freeRamMb(900L).batteryPct(80)
                .gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertEquals(UltronEngine.RenderMode.GAME_3D_20FPS, f1.renderMode)

        // RAM dips briefly to 440 MB -> auto-pauses to SUBTITLE_ONLY
        val f2 = engine.tick(
            UltronEngine.PhoneState.builder(12_000L)
                .inGame(true).screenOn(true).userWants3d(true)
                .tempC(35.0f).freeRamMb(440L).batteryPct(80)
                .gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertEquals(UltronEngine.RenderMode.SUBTITLE_ONLY, f2.renderMode)
        assertTrue(engine.isThreeDAutoPaused)

        // 2s later RAM bounces slightly to 470 MB -> MUST stay paused (no flapping!)
        val f3 = engine.tick(
            UltronEngine.PhoneState.builder(14_000L)
                .inGame(true).screenOn(true).userWants3d(true)
                .tempC(35.0f).freeRamMb(470L).batteryPct(80)
                .gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertEquals(UltronEngine.RenderMode.SUBTITLE_ONLY, f3.renderMode)

        // Even at 10s with high RAM -> MUST stay paused until 30s cooldown finishes
        val f4 = engine.tick(
            UltronEngine.PhoneState.builder(22_000L)
                .inGame(true).screenOn(true).userWants3d(true)
                .tempC(35.0f).freeRamMb(800L).batteryPct(80)
                .gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertEquals(UltronEngine.RenderMode.SUBTITLE_ONLY, f4.renderMode)

        // After 30s cooldown AND full recovery margins -> cleanly re-enables!
        val f5 = engine.tick(
            UltronEngine.PhoneState.builder(45_000L)
                .inGame(true).screenOn(true).userWants3d(true)
                .tempC(35.0f).freeRamMb(800L).batteryPct(80)
                .gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertFalse(engine.isThreeDAutoPaused)
        assertEquals(UltronEngine.RenderMode.GAME_3D_20FPS, f5.renderMode)
    }

    @Test
    fun eliteUltronDoesNotSelfKillNormalWebViewPss() {
        val brain = MikaBrain()
        val input = com.mika.gamespace.ultron.EliteUltron.EliteTelemetryInput(
            10_000L, 36.0f, 0.3f, 500, 900L, 420L, 40, 90, 20, -1, false, true, "com.example.game"
        )
        val dir = brain.elite.supervise(input)
        assertFalse(
            "Normal 420MB 64-bit Compose+WebView+VRM PSS must not trigger UNLOAD_3D_WEBVIEW_NOW",
            dir.recoveryActions.contains(com.mika.gamespace.ultron.EliteUltron.RecoveryAction.UNLOAD_3D_WEBVIEW_NOW)
        )
    }

    @Test
    fun threeDOverlayBackoffStopsRepeatedLoops() {
        val engine = UltronEngine()
        engine.configureHardwareThresholds(450L, 39.0f, 42.0f, 120, 25_000L, 45L * 60_000L)

        // Pause #1 -> recovers after 30s
        engine.notifyExternal3dPause(10_000L)
        engine.tick(
            UltronEngine.PhoneState.builder(45_000L).inGame(true).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertFalse(engine.isThreeDAutoPaused)

        // Pause #2 -> must wait 120s (still paused at +45s, recovers at +125s)
        engine.notifyExternal3dPause(50_000L)
        engine.tick(
            UltronEngine.PhoneState.builder(95_000L).inGame(true).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertTrue(engine.isThreeDAutoPaused)
        engine.tick(
            UltronEngine.PhoneState.builder(175_000L).inGame(true).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertFalse(engine.isThreeDAutoPaused)

        // Pause #3 -> stays paused until user toggles 3D OFF -> ON
        engine.notifyExternal3dPause(180_000L)
        engine.tick(
            UltronEngine.PhoneState.builder(500_000L).inGame(true).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertTrue(engine.isThreeDAutoPaused)

        // User toggles OFF then ON -> resets cleanly
        engine.tick(
            UltronEngine.PhoneState.builder(501_000L).inGame(true).screenOn(true).userWants3d(false)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        val back = engine.tick(
            UltronEngine.PhoneState.builder(502_000L).inGame(true).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertFalse(engine.isThreeDAutoPaused)
        assertEquals(UltronEngine.RenderMode.GAME_3D_20FPS, back.renderMode)

        // Outside a game -> floating 3D MUST stay OFF to prevent background GPU/battery drain
        val outOfGame = engine.tick(
            UltronEngine.PhoneState.builder(504_000L).inGame(false).screenOn(true).userWants3d(true)
                .tempC(34.0f).freeRamMb(900L).batteryPct(80).gameMode(UltronEngine.GameMode.BALANCED).build()
        )
        assertEquals(UltronEngine.RenderMode.OFF, outOfGame.renderMode)
    }

    @Test
    fun brainOfflineMathHandlesExpressionsSafely() {
        val brain = MikaBrain()
        val ok = brain.handle("12 * (3 + 4)", 5_000L)
        assertTrue(ok.handled)
        assertEquals("Jawab hai 84.", ok.say)

        val divZero = brain.handle("10 / 0", 6_000L)
        assertTrue(divZero.handled)
        assertEquals("Ye hisaab nahi ho paaya.", divZero.say)
    }

    @Test
    fun voiceCommandRegistryCoversAllKeyGameSpaceControls() {
        val expected = mapOf(
            "developer kaun hai" to "developer_info",
            "call silencer on" to "call_silencer_on",
            "brightness 70" to "brightness_set",
            "brightness unlock" to "brightness_lock_off",
            "90 hz karo" to "refresh_rate_set",
            "net guard on" to "netguard_on",
            "mobile data panel" to "internet_panel",
            "wifi panel" to "wifi_panel",
            "mika badi karo" to "float3d_size",
            "mika lock karo" to "float3d_lock",
            "rog crimson theme lagao" to "theme_set",
            "english language" to "language_set",
            "side bar kholo" to "sidebar_open",
            "full status" to "status_all",
            "bgmi kholo" to "launch_game"
        )
        for ((phrase, id) in expected) {
            val hit = MikaCommandRegistry.findMatch(phrase)
            assertEquals("Phrase '$phrase' should match '$id'", id, hit?.id)
        }
    }
}
