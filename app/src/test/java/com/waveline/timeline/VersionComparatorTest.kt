package com.waveline.timeline

import com.waveline.timeline.update.VersionComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionComparatorTest {
    @Test
    fun isNewer_handlesSemVerPrefixAndMultiDigitSegments() {
        assertTrue(VersionComparator.isNewer("v3.2.0", "3.1.0"))
        assertTrue(VersionComparator.isNewer("v3.10.0", "3.2.0"))
        assertTrue(VersionComparator.isNewer("3.1.1", "3.1.0"))
        assertTrue(VersionComparator.isNewer("v4.0", "3.9.9"))
        assertTrue(VersionComparator.isNewer("v3.1.0", "3.1.0-beta.1"))

        assertFalse(VersionComparator.isNewer("v3.1.0", "3.1.0"))
        assertFalse(VersionComparator.isNewer("v3.0.9", "3.1.0"))
        assertFalse(VersionComparator.isNewer("v3.1.0-rc1", "3.1.0"))
    }

    @Test
    fun normalizeRepoSlug_acceptsSlugAndFullGithubUrls() {
        assertEquals("wenziji-hub" to "WaveLine", VersionComparator.normalizeRepoSlug("wenziji-hub/WaveLine"))
        assertEquals(
            "wenziji-hub" to "WaveLine",
            VersionComparator.normalizeRepoSlug("https://github.com/wenziji-hub/WaveLine.git")
        )
        assertEquals(
            "wenziji-hub" to "WaveLine",
            VersionComparator.normalizeRepoSlug("https://github.com/wenziji-hub/WaveLine/releases")
        )
        assertNull(VersionComparator.normalizeRepoSlug("invalid-only-one-part"))
    }

    @Test
    fun applyDownloadMirror_formatsCleanly() {
        val raw = "https://github.com/wenziji/WaveLine/releases/download/v3.2.0/WaveLine-v3.2.0.apk"
        assertEquals(raw, VersionComparator.applyDownloadMirror(raw, ""))
        assertEquals(
            "https://gh-proxy.com/$raw",
            VersionComparator.applyDownloadMirror(raw, "https://gh-proxy.com/")
        )
    }
}
