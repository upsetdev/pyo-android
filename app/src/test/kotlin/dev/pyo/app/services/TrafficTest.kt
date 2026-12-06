package dev.pyo.app.services

import dev.pyo.app.data.Deployment
import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.VercelDeployment
import dev.pyo.app.ui.components.deployTitle
import dev.pyo.app.ui.services.ServiceTraffic
import dev.pyo.app.ui.services.compact
import dev.pyo.app.ui.services.trafficHealth
import dev.pyo.app.ui.services.trafficTotals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficTest {
    private fun traffic(json: String) = PyoJson.decodeFromString(ServiceTraffic.serializer(), json)

    @Test
    fun decodesTheDashboardsShape() {
        val t = traffic(
            """{"cluster":"cl_1","mode":"region","domains":[],"warnings":[],"statsAvailable":true,"statsHours":24,"inRegionRouting":true,
              "regions":[{"name":"Frankfurt","servers":[{"name":"server-1","ips":["203.0.113.10"],"ipv4":"203.0.113.10","ipv6":null,"ready":true,
              "publicTraffic":true,"pointedBy":["shop.example.com"],"sendsTo":{"how":"region","replicas":["web-1"]},"stats":{"requests":10,"errors":0,"p95Ms":40}}],
              "replicas":[{"name":"web-1","server":"server-1","ready":true}],"stats":{"requests":182000,"errors":500,"avgMs":30,"p95Ms":140},
              "series":[1,2,3]}]}""",
        )
        assertEquals("server-1", t.regions.single().servers.single().name)
        assertEquals(182000L, t.regions.single().stats?.requests)
        assertEquals("running" to "All good", trafficHealth(t))
    }

    @Test
    fun healthSaysWhatsWrong() {
        val oneDown = traffic("""{"regions":[{"replicas":[{"name":"a","ready":true},{"name":"b","ready":false}]}]}""")
        assertEquals("pending" to "1 replica not ready", trafficHealth(oneDown))
        val allDown = traffic("""{"regions":[{"replicas":[{"name":"a","ready":false}]}]}""")
        assertEquals("failed" to "No healthy replica", trafficHealth(allDown))
        val warned = traffic("""{"warnings":["DNS points elsewhere","DNS points elsewhere"],"regions":[{"replicas":[{"name":"a","ready":true}]}]}""")
        assertEquals("pending" to "1 thing worth a look", trafficHealth(warned))
    }

    @Test
    fun numbersReadShort() {
        assertEquals("950", compact(950))
        assertEquals("1.5k", compact(1500))
        assertEquals("182k", compact(182_000))
        assertEquals("2.4M", compact(2_400_000))
    }

    @Test
    fun deploysAndVercelDeploymentsHaveNamesNotIds() {
        val d = Deployment(id = "dpl_x", teamId = "t", serviceId = "s", revisionLabel = "", trigger = "manual", createdAt = 1_764_900_000_000)
        assertTrue(deployTitle(d).startsWith("Manual deploy, "))
        val v = PyoJson.decodeFromString(
            VercelDeployment.serializer(),
            """{"uid":"dpl_abc","name":"landing","url":"landing-abc.vercel.app","state":"READY","meta":{"githubCommitMessage":"Update hero image\n\nmore","githubPrId":12}}""",
        )
        assertEquals("Update hero image", v.title)
    }

    @Test
    fun totalsComeFromEachServerWhenTheRegionSaysZero() {
        // As Pyo 0.53 sends it: the servers' counts are right, the region's are 0.
        val t = traffic(
            """{"statsAvailable":true,"regions":[{"name":"Frankfurt",
              "servers":[{"name":"server-1","publicTraffic":true,"stats":{"requests":120000,"errors":300,"p95Ms":140.0}},
                         {"name":"server-2","publicTraffic":true,"stats":{"requests":62000,"errors":100,"p95Ms":180.5}}],
              "replicas":[{"name":"web-1","server":"server-1","ready":true}],
              "stats":{"requests":0,"errors":0,"avgMs":0.0,"p95Ms":180.5},"series":[1000,2000]}]}""",
        )
        val (requests, errors, p95) = trafficTotals(t)
        assertEquals(182000L, requests)
        assertEquals(400L, errors)
        assertEquals(180.5, p95!!, 0.0)
    }
}
