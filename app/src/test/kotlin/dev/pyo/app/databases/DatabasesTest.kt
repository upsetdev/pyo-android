package dev.pyo.app.databases

import dev.pyo.app.data.PyoJson
import dev.pyo.app.ui.databases.Db
import dev.pyo.app.ui.databases.DbLogs
import dev.pyo.app.ui.databases.DbStatus
import dev.pyo.app.ui.databases.DbEndpoints
import dev.pyo.app.ui.databases.Registry
import dev.pyo.app.ui.databases.TeamBackups
import dev.pyo.app.ui.databases.Volume
import dev.pyo.app.ui.databases.bytes
import dev.pyo.app.ui.databases.dbStatusColor
import dev.pyo.app.ui.databases.mibText
import dev.pyo.app.ui.databases.vcpu
import kotlinx.serialization.decodeFromString
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatabasesTest {
    @Test
    fun sizesReadAsText() {
        assertEquals("512 MiB", mibText(512))
        assertEquals("1.5 GiB", mibText(1536))
        assertEquals("0.25 vCPU", vcpu(250))
        assertEquals("1 vCPU", vcpu(1000))
    }

    @Test
    fun bytesReadAsText() {
        assertEquals("900 B", bytes(900))
        assertEquals("1.5 KB", bytes(1500))
        assertEquals("2.0 MB", bytes(2_000_000))
        assertEquals("3.0 GB", bytes(3_000_000_000))
        assertEquals("", bytes(null))
    }

    @Test
    fun statusComesFromTheClusterPhase() {
        assertEquals("running", dbStatusColor(Db(id = "mdb_1", status = DbStatus(phase = "Ready"))))
        assertEquals("failed", dbStatusColor(Db(id = "mdb_2", status = DbStatus(phase = "Failed"))))
        assertEquals("degraded", dbStatusColor(Db(id = "mdb_3", status = DbStatus(phase = "Degraded"))))
        assertEquals("pending", dbStatusColor(Db(id = "mdb_4", status = DbStatus(phase = "Creating"))))
    }

    @Test
    fun databaseDecodesWithMaskedVariablesAndMembers() {
        val json = """
            {
              "id": "mdb_abc",
              "teamId": "tm_1",
              "clusterId": "cl_1",
              "name": "main",
              "engine": "postgres",
              "version": "17",
              "size": "small",
              "cpu": "250m",
              "memory": "512Mi",
              "storageGi": 5,
              "instances": 3,
              "pooler": true,
              "status": {
                "phase": "Ready",
                "readyInstances": 3,
                "primary": "main-1",
                "endpoints": { "primary": "main-primary", "pooler": "main-pooler" }
              },
              "backup": { "enabled": true, "retentionDays": 7, "hour": 3 },
              "members": [ { "name": "main-1", "role": "primary", "ready": true, "server": "server-1" } ],
              "connections": [ { "serviceId": "svc_1", "variables": ["DATABASE_URL"] } ],
              "variables": [ { "key": "DATABASE_URL", "value": "postgres://main:••••••••@main-primary:5432/main" } ]
            }
        """.trimIndent()
        val db = PyoJson.decodeFromString<Db>(json)
        assertEquals("main", db.name)
        assertEquals("Ready", db.phase)
        assertEquals("main-primary", db.status.endpoints?.primary)
        assertEquals(3, db.instances)
        assertEquals("main-1", db.members.first().name)
        assertEquals("svc_1", db.connections.first().serviceId)
        assertEquals("postgres://main:••••••••@main-primary:5432/main", db.variables.first().value)
    }

    @Test
    fun databaseFallsBackWhenTheClusterHasNotReported() {
        val db = PyoJson.decodeFromString<Db>("""{"id":"mdb_1","status":{}}""")
        assertEquals("active", db.phase)
        assertNull(db.status.endpoints?.primary)
    }

    @Test
    fun volumesAndTeamBackupsDecode() {
        val volume = PyoJson.decodeFromString<Volume>(
            """{"id":"vol_1","teamId":"tm_1","name":"data","sizeGi":10,"status":"bound","backup":{"status":"enabled","lastAt":1000}}""",
        )
        assertEquals("data", volume.name)
        assertEquals("enabled", volume.backup?.status)

        val backups = PyoJson.decodeFromString<TeamBackups>(
            """{"teamId":"tm_1","databases":[{"id":"bdb_1","name":"shop","engine":"postgres","enabled":true,"schedule":"daily","hour":3,"keep":7}],"settings":{"enabled":true,"schedule":"daily","hour":3,"keep":7}}""",
        )
        assertEquals("shop", backups.databases.first().name)
        assertEquals("3", backups.settings?.get("hour")?.toString())
    }

    @Test
    fun registryAndLogsDecode() {
        val registry = PyoJson.decodeFromString<Registry>(
            """{"address":"registry.example.com","reachable":true,"usedBytes":2048,"repositories":[{"repository":"team/app","kind":"built","tags":["v1"],"bytes":1024}],"tokens":[{"id":"rgt_1","name":"ci"}]}""",
        )
        assertEquals(1, registry.repositories.size)
        assertEquals("ci", registry.tokens.first().name)

        val logs = PyoJson.decodeFromString<DbLogs>(
            """{"logs":[{"at":1000,"level":"info","source":"main-1","role":"primary","message":"ready for connections"}],"events":[]}""",
        )
        assertEquals("ready for connections", logs.logs.first().message)
    }

    @Test
    fun endpointsAreOptional() {
        val status = PyoJson.decodeFromString<DbStatus>("""{"phase":"Creating"}""")
        assertEquals(DbEndpoints(), status.endpoints)
    }
}
