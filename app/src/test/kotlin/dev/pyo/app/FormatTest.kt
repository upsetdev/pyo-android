package dev.pyo.app

import dev.pyo.app.data.SignIn
import dev.pyo.app.ui.components.ago
import dev.pyo.app.ui.components.humanize
import dev.pyo.app.ui.infra.k3sVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FormatTest {
    @Test
    fun addressesBecomePyoUrls() {
        assertEquals("https://pyo.example.com", SignIn.normalize("pyo.example.com"))
        assertEquals("https://pyo.example.com", SignIn.normalize(" https://pyo.example.com/ "))
        assertEquals("http://203.0.113.10:8000", SignIn.normalize("http://203.0.113.10:8000"))
        assertEquals("https://pyo.example.com:8443", SignIn.normalize("pyo.example.com:8443"))
        assertNull(SignIn.normalize(""))
        assertNull(SignIn.normalize("   "))
    }

    @Test
    fun clusterVersionsDropTheBuildSuffix() {
        assertEquals("v1.36.5", k3sVersion("v1.36.5+k3s1"))
        assertEquals("v1.36.5", k3sVersion("v1.36.5"))
    }

    @Test
    fun statusWordsReadAsText() {
        assertEquals("Waiting ready", humanize("waiting_ready"))
        assertEquals("Restart service", humanize("restartService"))
    }

    @Test
    fun timesReadAsAgo() {
        val now = 10_000_000_000L
        assertEquals("just now", ago(now - 10_000, now))
        assertEquals("14m ago", ago(now - 14 * 60_000, now))
        assertEquals("3h ago", ago(now - 3 * 3_600_000, now))
        assertEquals("", ago(null, now))
    }
}
