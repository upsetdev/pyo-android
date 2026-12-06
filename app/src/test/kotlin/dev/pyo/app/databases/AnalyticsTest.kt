package dev.pyo.app.databases

import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Service
import dev.pyo.app.data.wholeNumbers
import dev.pyo.app.ui.databases.DbAnalytics
import dev.pyo.app.ui.databases.latest
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AnalyticsTest {
    /** As pyo crates/pyo-api/src/database_analytics.rs builds it: connections and storage are series. */
    @Test
    fun analyticsReadsSeries() {
        val a = PyoJson.decodeFromString(
            DbAnalytics.serializer(),
            """{"range":"24h","stepMs":60000,"times":[1060000,1120000,1180000],"engine":"postgres",
              "members":[{"name":"pg-1","component":"instance","role":"primary","server":"s1","cpu":[0.2,0.3,null],"memoryMi":[512.0,520.5,530.0],
                          "diskUsedGi":null,"diskCapacityGi":null,"connections":[7.0,8.0,9.0],"lagSeconds":null}],
              "transactions":[10.0,12.0,null],"queries":null,"poolerQueries":null,"commands":null,
              "connections":{"primary":[7.0,8.0,9.0],"replicas":[3.0,3.0,null],"limit":200.0,"poolerActive":null,"poolerWaiting":null,
                             "poolerServersActive":null,"poolerServersIdle":null,"poolerMaxWaitSeconds":null},
              "cacheHitRatio":[0.95,0.96,0.99],"keyHitRatio":null,"evictions":null,
              "routing":{"replica":null,"primary":null,"fallbacks":null},
              "storage":{"sizeBytes":[1000.0,2000.0,3000.0],"memoryUsedBytes":null,"maxmemoryBytes":null,"keys":null}}""",
        )
        assertEquals(9.0, a.connections?.primary.latest()!!, 0.0)
        assertEquals(3.0, a.connections?.replicas.latest()!!, 0.0)
        assertEquals(200.0, a.connections?.limit!!, 0.0)
        assertEquals(12.0, a.transactions.latest()!!, 0.0)
        assertEquals(3000.0, a.storage?.sizeBytes.latest()!!, 0.0)
        assertEquals(0.3, a.members.single().cpu.latest()!!, 0.0)
        assertNull(a.queries.latest())
    }

    @Test
    fun wholeDecimalsBecomeIntegers() {
        val el = wholeNumbers(PyoJson.parseToJsonElement("""{"a":612.0,"b":245.5,"c":"7.0","d":[3.0,-2.0],"e":1764900000000}"""))
        val o = el.jsonObject
        assertEquals(JsonPrimitive(612L), o["a"])
        assertEquals("245.5", (o["b"] as JsonPrimitive).content)
        assertEquals(JsonPrimitive("7.0"), o["c"])
        assertEquals("[3,-2]", o["d"].toString())
        // A model with whole-number fields reads them after the pass.
        val s = PyoJson.decodeFromJsonElement(
            Service.serializer(),
            wholeNumbers(PyoJson.parseToJsonElement("""{"id":"svc_1","teamId":"t","projectId":"p","replicas":3.0,"runtime":{"readyReplicas":3.0,"restarts":1.0}}""")),
        )
        assertEquals(3, s.replicas)
        assertEquals(3, s.runtime.readyReplicas)
    }
}
