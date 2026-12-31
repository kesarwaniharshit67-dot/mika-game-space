package com.mika.gamespace

import com.mika.gamespace.ultron.MikaScreenWatcher
import com.mika.gamespace.ultron.UltronEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests verifying Phase 4 logic:
 * - Screen capture dimensions stay strictly landscape (w >= h), even, and <= 720px long edge
 * - Custom OCR banner words configured via setBannerWords() trigger the expected UltronEngine.Event
 * - HTTP 503/429/403 AI Vision failures back off silently without throwing or speaking errors
 */
class Phase4WatcherTest {

    @Test
    fun portraitScreenYieldsLandscapeCaptureDimensions() {
        val (w, h) = MikaScreenWatcher.computeLandscapeCaptureDimensions(720, 1600, 720)
        assertTrue("Expected landscape w >= h, got ${w}x$h", w >= h)
        assertEquals(720, w)
        assertEquals(324, h)
        assertEquals(0, w % 2)
        assertEquals(0, h % 2)
    }

    @Test
    fun landscapeScreenStaysLandscapeUnder720() {
        val (w, h) = MikaScreenWatcher.computeLandscapeCaptureDimensions(1600, 720, 720)
        assertEquals(720, w)
        assertEquals(324, h)
    }

    @Test
    fun customBannerWordsTriggerMatchingEvents() {
        val engine = UltronEngine()
        engine.setBannerWords(UltronEngine.Event.KILL, "ELIMINATED", "SHIKAR")
        engine.setBannerWords(UltronEngine.Event.HEADSHOT, "BOOMHEAD")
        engine.setBannerWords(UltronEngine.Event.KNOCKED_DOWN, "DOWNED")
        engine.setBannerWords(UltronEngine.Event.WIN, "BOOYAH")
        engine.setBannerWords(UltronEngine.Event.LOSS, "DEFEATED")

        assertEquals(UltronEngine.Event.KILL, engine.ingestOcrText("You shikar enemy", 1000L))
        assertEquals(UltronEngine.Event.HEADSHOT, engine.ingestOcrText("BOOMHEAD!", 5000L))
        assertEquals(UltronEngine.Event.KNOCKED_DOWN, engine.ingestOcrText("Player downed", 9000L))
        assertEquals(UltronEngine.Event.WIN, engine.ingestOcrText("BOOYAH!!", 13000L))
        assertEquals(UltronEngine.Event.LOSS, engine.ingestOcrText("Defeated", 17000L))
    }

    @Test
    fun http503And429And403TriggerSilentBackoff() {
        val engine = UltronEngine()
        val backoff503 = engine.reportAiFailure(503, 1_000L)
        val backoff429 = engine.reportAiFailure(429, 2_000L)
        val backoff403 = engine.reportAiFailure(403, 3_000L)
        assertTrue("Expected positive backoff for 503", backoff503 > 0L)
        assertTrue("Expected positive backoff for 429", backoff429 > 0L)
        assertTrue("Expected positive backoff for 403", backoff403 > 0L)
    }
}
