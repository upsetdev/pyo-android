package dev.pyo.app.databases

import dev.pyo.app.data.PyoJson
import dev.pyo.app.ui.vercel.ImportPlan
import dev.pyo.app.ui.vercel.ImportRun
import dev.pyo.app.ui.vercel.defaultPicks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoveToPyoTest {
    @Test
    fun picksSkipWhatCantOrWasImported() {
        val plan = PyoJson.decodeFromString(
            ImportPlan.serializer(),
            """{"platform":"vercel","host":"vercel.com","warnings":[],"projects":[{"key":"p1","name":"shop","services":[
              {"key":"s1","sourceName":"web","importable":true,"warnings":[],"domains":[],"service":{}},
              {"key":"s2","sourceName":"old","importable":true,"existingId":"svc_1","warnings":[],"domains":[],"service":{}},
              {"key":"s3","sourceName":"edge","importable":false,"warnings":["Edge functions don't carry over"],"domains":[],"service":{}}],
              "stacks":[],"databases":[
              {"key":"d1","sourceName":"pg","name":"pg","engine":"postgres","action":"import","warnings":[]},
              {"key":"d2","sourceName":"blob","name":"blob","engine":"blob","action":"manual","warnings":[]}]}]}""",
        )
        assertEquals(setOf("s1", "d1"), plan.defaultPicks())
    }

    @Test
    fun runIsLiveWhileReadingOrImporting() {
        assertTrue(PyoJson.decodeFromString(ImportRun.serializer(), """{"id":"i1","status":"reading"}""").running)
        assertTrue(PyoJson.decodeFromString(ImportRun.serializer(), """{"id":"i1","status":"importing"}""").running)
        assertFalse(PyoJson.decodeFromString(ImportRun.serializer(), """{"id":"i1","status":"done"}""").running)
    }
}
