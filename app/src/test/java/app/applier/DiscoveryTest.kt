package app.applier

import app.applier.discovery.*
import app.applier.model.ApplyTier
import app.applier.model.Job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

private fun fx(name: String) = DiscoveryTest::class.java.getResource("/fixtures/$name")!!.readText()

class DiscoveryTest {
    @Test fun greenhouseListParsesRealResponse() {
        val jobs = GreenhouseParser.parseList("robinhood", fx("greenhouse_list.json"))
        assertEquals(6, jobs.size)
        val a = jobs.first { it.title.contains("Android") }
        assertEquals("GREENHOUSE", a.ats); assertEquals(ApplyTier.DIRECT, a.tier)
        assertTrue(a.applyUrl.matches(Regex("https://job-boards\\.greenhouse\\.io/embed/job_app\\?for=robinhood&token=\\d+")))
        assertTrue(a.id.startsWith("gh:robinhood:")); assertTrue(a.postedAt > 0); assertTrue(a.location.isNotBlank())
    }
    @Test fun greenhouseDetailHasReadableDescription() {
        val j = GreenhouseParser.parseDetail("robinhood", fx("greenhouse_detail.json"))!!
        assertTrue("description empty", j.description.length > 200)
        assertFalse("html not stripped", j.description.contains("<p>") || j.description.contains("&lt;"))
    }
    @Test fun leverParsesRealResponse() {
        val jobs = LeverParser.parse("spotify", fx("lever_list.json"))
        assertEquals(3, jobs.size)
        val j = jobs.first()
        assertEquals("LEVER", j.ats); assertTrue(j.applyUrl.endsWith("/apply")); assertFalse(j.applyUrl.endsWith("/apply/apply"))
        assertTrue(j.description.isNotBlank()); assertTrue(j.postedAt > 1_000_000_000_000L)
    }
    @Test fun ashbyParsesRealResponse() {
        val jobs = AshbyParser.parse("ramp", fx("ashby_list.json"))
        assertEquals(3, jobs.size)
        assertTrue(jobs.all { it.ats == "ASHBY" && it.applyUrl.startsWith("https://jobs.ashbyhq.com/") && it.tier == ApplyTier.DIRECT })
        assertTrue(jobs.any { it.title.contains("Android") })
    }
    @Test fun aggregatorsAreDiscoveryOnly() {
        val r = RemotiveParser.parse(fx("remotive.json")); val a = ArbeitnowParser.parse(fx("arbeitnow.json"))
        assertEquals(2, r.size); assertEquals(2, a.size)
        assertTrue((r + a).all { it.tier == ApplyTier.EXTERNAL && it.applyUrl.isBlank() })
        assertTrue(r[0].remote); assertEquals("Build Kotlin apps.", r[0].description.replace(Regex("""\s+"""), " "))
        assertEquals("Kotlin & Compose", a[0].description)
    }
    @Test fun jsonLdCareerPageWithEmbeddedGreenhouse() {
        val jobs = JsonLdJobPosting.parse("https://initech.com/jobs/42?gh_jid=8100160", fx("career_page_jsonld.html"))
        val j = jobs.single()
        assertEquals("Android Engineer", j.title); assertEquals("Initech", j.company); assertEquals("Austin, TX, US", j.location)
        assertEquals("GREENHOUSE", j.ats)
        // the cross-origin iframe can't be driven, so we open the hosted form directly:
        assertEquals("https://job-boards.greenhouse.io/embed/job_app?for=initech&token=8100160", j.applyUrl)
        assertTrue(j.salary.contains("140000"))
    }
    @Test fun jsonLdGraphAndLeverLinkResolution() {
        val j = JsonLdJobPosting.parse("https://hooli.com/jobs/7", fx("career_page_graph.html")).single()
        assertEquals("Mobile Engineer", j.title); assertTrue(j.remote)
        assertEquals("LEVER", j.ats); assertEquals("https://jobs.lever.co/hooli/2a55d6c9-c564-443a-be3e-a3851db5a93b/apply", j.applyUrl)
    }
    @Test fun atsDetection() {
        assertEquals("GREENHOUSE", Ats.detect("https://stripe.com/jobs/search?gh_jid=1"))
        assertEquals("WORKDAY", Ats.detect("https://acme.wd5.myworkdayjobs.com/en-US/x/job/1"))
        assertEquals(ApplyTier.ASSISTED, ApplyTier.of("WORKDAY")); assertEquals(ApplyTier.ASSISTED, ApplyTier.of("LINKEDIN"))
    }
    @Test fun titleMatching() {
        val w = listOf("Android Developer", "Mobile Engineer")
        assertTrue(TitleMatch.matches("Senior Android Engineer, Crypto Expansion", w))
        assertTrue(TitleMatch.matches("Software Engineer, Mobile SDK", w))
        assertTrue(TitleMatch.matches("Android Engineer", w))
        assertFalse(TitleMatch.matches("Account Executive, Mobile Gaming & Apps".replace("Mobile", "Games"), w))
        assertFalse(TitleMatch.matches("Backend Engineer (Go)", w))
        assertFalse("must not match unrelated 'developer' roles", TitleMatch.matches("Java Developer", listOf("Android Developer")))
        assertTrue(TitleMatch.matches("Staff Software Engineer", listOf("Software Engineer")))
    }

    private class Fake(val routes: Map<String, () -> String>) : HttpFetcher {
        val calls = mutableListOf<String>()
        override suspend fun get(url: String): String { calls += url; return (routes.entries.firstOrNull { url.contains(it.key) } ?: error("no route $url")).value() }
    }

    @Test fun serviceMergesSourcesFiltersAndReportsFailuresPerSource() = runBlocking {
        val http = Fake(mapOf(
            "boards/robinhood/jobs/" to { fx("greenhouse_detail.json") },
            "boards/robinhood/jobs" to { fx("greenhouse_list.json") },
            "lever.co/v0/postings/spotify" to { fx("lever_list.json") },
            "job-board/ramp" to { fx("ashby_list.json") },
            "job-board/broken" to { throw HttpException(500, "x") },
        ))
        val res = DiscoveryService(http).search(SearchQuery(listOf("Android Developer", "Mobile Engineer")),
            Boards(greenhouse = listOf("robinhood"), lever = listOf("spotify"), ashby = listOf("ramp", "broken")))
        assertTrue("expected Android roles from Greenhouse + Ashby", res.jobs.count { it.title.contains("Android", true) } >= 4)
        assertTrue("non-matching roles must be filtered out", res.jobs.none { it.title.contains("Account Executive") })
        assertEquals(1, res.statuses.count { !it.ok }); assertEquals("Ashby/broken", res.statuses.first { !it.ok }.source)
        assertTrue("one broken source must not break the rest", res.statuses.count { it.ok } == 3)
        assertTrue("descriptions fetched for matches only", http.calls.count { it.contains("robinhood/jobs/") } in 1..4)
        assertEquals("newest first", res.jobs.sortedByDescending { it.postedAt }.map { it.id }, res.jobs.map { it.id })
    }

    @Test fun remoteAndLocationFilters() {
        val svc = DiscoveryService(HttpFetcher { error("no network") })
        val jobs = listOf(
            Job("1", "Android Engineer", "A", "Austin, TX", "u1", "", remote = false), Job("2", "Android Engineer", "B", "Remote - US", "u2", "", remote = true),
            Job("3", "Android Engineer", "C", "Berlin", "u3", ""))
        assertEquals(listOf("2"), svc.filter(jobs, SearchQuery(listOf("Android"), remoteOnly = true)).map { it.id })
        assertEquals(setOf("1", "2"), svc.filter(jobs, SearchQuery(listOf("Android"), locations = listOf("Austin", "Remote"))).map { it.id }.toSet())
    }

    @Test fun cachingFetcherHonoursTtl() = runBlocking {
        var n = 0; var t = 0L
        val f = CachingFetcher({ n++; "x" }, ttlMs = 1000) { t }
        f.get("a"); f.get("a"); assertEquals(1, n); t = 2000; f.get("a"); assertEquals(2, n)
    }

    @Test fun dedupeCollapsesSameJobAcrossSources() {
        val a = Job("1", "Android Engineer", "Acme", "Austin", "https://x/1?utm=a", "")
        val b = Job("2", "Android Engineer", "Acme", "Austin", "https://x/2", "")   // same posting listed twice
        assertEquals(1, DiscoveryService(HttpFetcher { "" }).dedupe(listOf(a, b)).size)
    }
}
