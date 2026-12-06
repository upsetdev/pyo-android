package dev.pyo.app.services

import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.wholeNumbers
import dev.pyo.app.ui.analytics.AnalyticsResponse
import dev.pyo.app.ui.analytics.change
import dev.pyo.app.ui.analytics.flag
import dev.pyo.app.ui.analytics.ms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebAnalyticsTest {
    @Test
    fun observabilityResponseDecodes() {
        val a = PyoJson.decodeFromJsonElement(
            AnalyticsResponse.serializer(),
            wholeNumbers(PyoJson.parseToJsonElement(
                """{"summary":{"range":"7d","requests":182000,"estimatedVisitors":5400,"bandwidthMb":812.4,"errorRate":0.003,
                  "latency":{"p50":40,"p95":140.5,"p99":600},
                  "statusCodes":[{"code":"2xx","count":170000},{"code":"5xx","count":500}],
                  "topPaths":[{"path":"/","requests":9000}],"referrers":[{"source":"google.com","views":800}],
                  "countries":[{"code":"DE","requests":4000},{"code":"??","requests":10}],
                  "pages":[{"host":"shop.example.com","url":"/cart?x=1","path":"/cart","views":300},{"host":"shop.example.com","url":"/cart","path":"/cart","views":200}],
                  "pageviews":20000,"devices":[{"label":"Mobile","views":12000}],"browsers":[{"label":"Chrome","views":9000}],"queryParams":[]},
                  "series":[{"at":1764900000000,"requests":100,"pageviews":10,"visitors":5,"bandwidthMb":1.5,"errors":0,"p50":40,"p95":120,"p99":300}],
                  "previous":{"requests":91000,"estimatedVisitors":5000,"pageviews":0,"errorRate":0.01,"latency":{"p95":150}}}""",
            )),
        )
        assertEquals(182000.0, a.summary.requests, 0.0)
        assertEquals(140.5, a.summary.latency.p95, 0.0)
        assertEquals("DE", a.summary.countries.first().code)
        assertEquals(1, a.series.size)
        assertEquals(1.0, change(a.summary.requests, a.previous.requests)!!, 0.001)
        assertNull(change(a.summary.pageviews, a.previous.pageviews))
    }

    @Test
    fun helpersReadPlainly() {
        assertEquals("140 ms", ms(140.4))
        assertEquals("1.2 s", ms(1200.0))
        assertEquals("🇩🇪", flag("DE"))
        assertEquals("🌐", flag("??"))
    }
}
