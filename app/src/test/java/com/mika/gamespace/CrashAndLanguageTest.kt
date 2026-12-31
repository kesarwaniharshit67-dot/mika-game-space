package com.mika.gamespace

import com.mika.gamespace.data.AppLanguage
import com.mika.gamespace.data.AppLanguageStore
import com.mika.gamespace.data.CrashReportStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashAndLanguageTest {

    @Test
    fun redactSecrets_scrubsCommonApiKeyPatterns() {
        val raw = "Failed calling https://api.example?key=AIzaSyDummyKey1234567890 " +
            "and sk-1234567890abcdef and Authorization: Bearer tok_1234567890abcdef"
        val clean = CrashReportStore.redactSecrets(raw)
        assertFalse(clean.contains("AIzaSyDummyKey"))
        assertFalse(clean.contains("sk-1234567890abcdef"))
        assertFalse(clean.contains("tok_1234567890abcdef"))
        assertTrue(clean.contains("[REDACTED"))
    }

    @Test
    fun buildGitHubIssueUrl_capsLengthAndRedactsSecrets() {
        val hugeBody = "AIzaSySecretKey9876543210\n" + "line of crash trace\n".repeat(1200)
        val url = CrashReportStore.buildGitHubIssueUrl("[Bug] Crash", hugeBody, "bug_report.yml")
        assertTrue(url.startsWith(CrashReportStore.GITHUB_REPO_ISSUES_URL))
        assertTrue("Expected URL under 6000 chars, got ${url.length}", url.length <= 5900)
        assertFalse(url.contains("AIzaSySecretKey"))
        assertTrue(url.contains("template=bug_report.yml"))
    }

    @Test
    fun appLanguage_lookupAndStringsArePopulated() {
        assertEquals(AppLanguage.HINGLISH, AppLanguage.fromCode(null))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromCode("en"))
        assertEquals(AppLanguage.HINDI, AppLanguage.fromCode("hi"))
        assertEquals(AppLanguage.HINGLISH, AppLanguage.fromCode("unknown"))

        AppLanguage.entries.forEach { lang ->
            val s = AppLanguageStore.stringsFor(lang)
            assertTrue(s.feedbackTitle.isNotBlank())
            assertTrue(s.feedbackPrivacyNote.isNotBlank())
            assertTrue(s.crashActivityGithub.isNotBlank())
            assertTrue(s.playedIn30Days("42").contains("42"))
        }
    }
}
