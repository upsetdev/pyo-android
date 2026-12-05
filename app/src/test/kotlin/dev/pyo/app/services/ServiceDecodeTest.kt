package dev.pyo.app.services

import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.Service
import dev.pyo.app.ui.databases.Db
import org.junit.Assert.assertEquals
import org.junit.Test

/** Services and databases as Pyo's API writes them: its f64 fields come with decimals. */
class ServiceDecodeTest {
    @Test
    fun serviceWithDecimalRuntimeDecodes() {
        val s = PyoJson.decodeFromString(
            Service.serializer(),
            """{"id":"svc_1","teamId":"team_1","projectId":"prj_1","clusterId":"cl_1","name":"web","description":"","kind":"application",
              "workloadKind":"Deployment","status":"running","replicas":3,"pendingChanges":false,
              "source":{"type":"git","repoUrl":"https://example.com/acme/shop.git","branch":"main"},
              "domains":[{"id":"dom_1","hostname":"shop.example.com","portName":"http","status":"active","tls":"issued","redirectHttps":true}],
              "runtime":{"desired":3,"readyReplicas":3,"cpuMillis":245.5,"memoryMi":612.0,"restarts":0,"replicas":[{"name":"web-1","server":"server-1","ready":true}]}}""",
        )
        assertEquals("web", s.name)
        assertEquals(612.0, s.runtime.memoryMi, 0.0)
        assertEquals(245.5, s.runtime.cpuMillis, 0.0)
    }

    @Test
    fun databaseWithReplicaLagDecodes() {
        val d = PyoJson.decodeFromString(
            Db.serializer(),
            """{"id":"mdb_1","name":"shop-db","engine":"postgres","readReplicas":{"instances":1,"ready":1,"reported":true,
              "members":[{"name":"shop-db-r1","ready":true,"server":"server-2","lagSeconds":0.25}]}}""",
        )
        assertEquals(0.25, d.readReplicas?.members?.single()?.lagSeconds ?: 0.0, 0.0)
    }
}
