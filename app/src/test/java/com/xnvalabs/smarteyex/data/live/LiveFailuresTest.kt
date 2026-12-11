package com.xnvalabs.smarteyex.data.live

import com.xnvalabs.smarteyex.data.live.LiveFailure.Kind
import org.junit.Assert.assertEquals
import org.junit.Test

class LiveFailuresTest {
    private fun kind(status: Int, code: String) = LiveFailures.classify(status, code, "pesan").kind

    @Test
    fun networkProblemsAreTransient() {
        assertEquals(Kind.TRANSIENT, kind(0, "network"))
        assertEquals(Kind.TRANSIENT, kind(0, "bad_response"))
        assertEquals(Kind.TRANSIENT, kind(502, "xnai_unreachable"))
        assertEquals(Kind.TRANSIENT, kind(503, "http_503"))
        assertEquals(Kind.TRANSIENT, kind(504, "http_504"))
        assertEquals(Kind.TRANSIENT, kind(500, "internal_error"))
    }

    @Test
    fun perMinuteLimiterIsTransientButDailyQuotaStops() {
        assertEquals(Kind.TRANSIENT, kind(429, "rate_limited"))
        assertEquals(Kind.QUOTA, kind(429, "quota_exceeded"))
    }

    @Test
    fun configurationAndPermissionProblemsAreFatal() {
        for (code in listOf("no_server", "not_logged_in", "session_expired", "cloud_processing_disabled", "disabled_by_policy", "wrong_realm")) {
            assertEquals(code, Kind.FATAL, kind(401, code))
        }
        assertEquals(Kind.FATAL, kind(503, "xnai_not_configured"))
        assertEquals(Kind.FATAL, kind(0, "no_server"))
    }

    @Test
    fun rejectedRequestsAreFatalSoTheyAreNotRetriedForever() {
        assertEquals(Kind.FATAL, kind(400, "validation_error"))
        assertEquals(Kind.FATAL, kind(404, "http_404"))
        assertEquals(Kind.FATAL, kind(413, "http_413"))
        assertEquals(Kind.FATAL, kind(403, "http_403"))
    }

    @Test
    fun unknownCodesFallBackToStatus() {
        assertEquals(Kind.TRANSIENT, kind(0, "something_new"))
        assertEquals(Kind.TRANSIENT, kind(429, "something_new"))
        assertEquals(Kind.TRANSIENT, kind(408, "http_408"))
        assertEquals(Kind.FATAL, kind(422, "something_new"))
    }

    @Test
    fun messageIsKeptVerbatim() {
        assertEquals("Tidak dapat terhubung ke server.", LiveFailures.classify(0, "network", "Tidak dapat terhubung ke server.").message)
    }
}
