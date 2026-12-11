package dev.pyo.app

import dev.pyo.app.data.PyoJson
import dev.pyo.app.data.VercelProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VercelTest {
    private fun project(json: String) = PyoJson.decodeFromString(VercelProject.serializer(), json)

    @Test
    fun aProjectReadsWhatItsCardShows() {
        val p = project(
            """
            {
              "id": "prj_1", "name": "acme-blog", "framework": "nextjs", "updatedAt": 1796900000000,
              "link": {"type": "github", "org": "acme", "repo": "blog", "productionBranch": "main"},
              "targets": {"production": {"alias": ["blog.acme.example", "acme-blog.example.net"], "readyState": "READY"}},
              "latestDeployments": [
                {"url": "acme-blog-abc.example.net", "readyState": "BUILDING", "createdAt": 1796901000000,
                 "meta": {"githubCommitMessage": "Fix the RSS feed dates\n\nMore detail"}}
              ]
            }
            """,
        )
        assertEquals("blog.acme.example", p.address)
        assertEquals("BUILDING", p.state)
        assertEquals(1796901000000L, p.deployedAt)
        assertEquals("Fix the RSS feed dates", p.commit)
        assertEquals("github", p.gitHost)
        assertEquals("acme/blog", p.repo)
        assertEquals("main", p.branch)
        assertEquals("Next.js", p.frameworkName)
    }

    @Test
    fun theAddressFallsBackToAnAliasThenTheDeployment() {
        val byAlias = project("""{"alias": [{"domain": "pr.acme.example", "target": "PREVIEW"}, {"domain": "www.acme.example", "target": "PRODUCTION"}]}""")
        assertEquals("www.acme.example", byAlias.address)
        val byDeployment = project("""{"latestDeployments": [{"url": "https://acme-abc.example.net/"}]}""")
        assertEquals("acme-abc.example.net", byDeployment.address)
    }

    @Test
    fun oddShapesLeaveLinesOutInsteadOfFailing() {
        val p = project(
            """
            {"id": "prj_2", "name": "press-room", "framework": null, "link": null, "targets": "value", "alias": "none",
             "latestDeployments": [{"meta": "value", "createdAt": "soon", "readyState": 3}]}
            """,
        )
        assertEquals("press-room", p.name)
        assertNull(p.address)
        assertEquals("", p.state)
        assertEquals(0L, p.deployedAt)
        assertNull(p.commit)
        assertNull(p.repo)
        assertNull(p.branch)
        assertNull(p.frameworkName)
    }

    @Test
    fun frameworksWithoutANameOfTheirOwnReadFromTheSlug() {
        assertEquals("Astro", project("""{"framework": "astro"}""").frameworkName)
        assertEquals("Ionic react", project("""{"framework": "ionic-react"}""").frameworkName)
    }
}
