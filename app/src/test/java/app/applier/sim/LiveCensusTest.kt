package app.applier.sim

import app.applier.agent.*
import app.applier.ai.HeuristicFieldMapper
import app.applier.discovery.*
import app.applier.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * LIVE feasibility run (needs internet; run via tools/sim/run_live.sh):
 *  1. search real Greenhouse / Lever / Ashby boards for Android + mobile roles,
 *  2. check the apply URLs exist,
 *  3. fetch the real application forms, load them in Chromium with all external network blocked,
 *     run the real agent in review-first mode, and report what it could do. NOTHING is ever submitted.
 */
class LiveCensusTest {
    private val live = System.getenv("LIVE") == "1"
    private val sim = System.getenv("SIM_URL")
    private val helperJs = File("src/main/assets/ap_agent.js").readText()
    private val profile = Profile(
        fullName = "Alex Morgan", email = "alex.morgan@example.com", phone = "+1 512 555 0142", location = "Austin, TX", country = "United States",
        currentTitle = "Senior Android Engineer", currentCompany = "Globex Corp", yearsExperience = 7, linkedinUrl = "https://linkedin.com/in/alexmorgan",
        githubUrl = "https://github.com/alexmorgan", authorizedToWork = true, needsSponsorship = false, noticePeriod = "2 weeks", resumeFileName = "resume.pdf",
        skills = listOf("Kotlin", "Jetpack Compose", "Coroutines", "Android SDK"))

    private fun post(path: String, body: String): String {
        val c = URL("$sim$path").openConnection() as HttpURLConnection
        c.requestMethod = "POST"; c.doOutput = true; c.readTimeout = 60_000
        c.outputStream.use { it.write(body.toByteArray()) }; return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
    private fun status(url: String): Int = runCatching {
        (URL(url).openConnection() as HttpURLConnection).run { setRequestProperty("User-Agent", "Applier/0.1 (personal job-search app)"); connectTimeout = 15000; readTimeout = 30000; responseCode }
    }.getOrDefault(-1)

    @Test fun liveCensus() = runBlocking {
        assumeTrue("set LIVE=1 (and SIM_URL for the form census)", live)
        val http = UrlFetcher()
        val report = StringBuilder()
        val result = DiscoveryService(CachingFetcher(http)).search(SearchQuery(listOf("Android Developer", "Mobile Engineer")), Boards.seed)

        report.appendLine("## 1. Discovery (live, ${Boards.seed.greenhouse.size} Greenhouse + ${Boards.seed.lever.size} Lever + ${Boards.seed.ashby.size} Ashby boards)")
        report.appendLine("Android/mobile jobs found: **${result.jobs.size}** — by ATS: " + result.jobs.groupingBy { it.ats }.eachCount())
        report.appendLine("Boards OK: ${result.statuses.count { it.ok }}/${result.statuses.size}" + result.statuses.filter { !it.ok }.joinToString { " [FAILED ${it.source}: ${it.error}]" })
        report.appendLine(); report.appendLine("Newest 8:")
        result.jobs.take(8).forEach { report.appendLine("- ${it.title} — ${it.company} (${it.location.take(30)}) [${it.ats}/${it.tier.label}] ${it.applyUrl}") }

        // 2. apply URLs reachable?
        val sample = result.jobs.groupBy { it.ats }.flatMap { (_, l) -> l.take(3) }
        report.appendLine(); report.appendLine("## 2. Apply URL reachability (sample ${sample.size})")
        val codes = sample.map { it to status(it.formUrl) }
        report.appendLine("HTTP 200: ${codes.count { it.second == 200 }}/${codes.size}" + codes.filter { it.second != 200 }.joinToString { " [${it.second} ${it.first.formUrl.take(70)}]" })

        // 3. form census on real static HTML
        if (sim != null) {
            report.appendLine(); report.appendLine("## 3. Real application forms vs. the agent (static HTML, review-first, nothing submitted)")
            report.appendLine("| Job | ATS | Fields seen | Required | Filled | Outcome | Needs the user for |"); report.appendLine("|---|---|---|---|---|---|---|")
            val leverSample = DiscoveryService(CachingFetcher(http)).search(SearchQuery(listOf("Engineer")), Boards(lever = Boards.seed.lever)).jobs.take(4)
            val targets = result.jobs.filter { it.ats == "GREENHOUSE" }.take(9) + leverSample
            var done = 0; val outcomes = mutableListOf<String>()
            for (j in targets) {
                val html = runCatching { http.get(j.applyUrl) }.getOrNull() ?: continue
                post("/openhtml", Regex("<script\\b[^>]*>.*?</script>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).replace(html, ""))
                val driver = JsBridgeDriver({ post("/eval", it) }, helperJs, settle = { })
                val events = mutableListOf<AgentEvent>()
                val r = FormAgent(HeuristicFieldMapper(), driver, resumeBytes = { "%PDF-1.4".toByteArray() }, pause = {}).run(ApplicantContext(profile, job = j), false) { events += it }
                val fields = runCatching { driver.readFields() }.getOrDefault(emptyList())
                val outcome = when (r) { is AgentResult.ReadyToSubmit -> "Ready"; is AgentResult.NeedsInput -> "NeedsInput"; is AgentResult.HandOff -> "HandOff:${r.blocker}"; is AgentResult.Stuck -> "Stuck"; is AgentResult.Submitted -> "Submitted?!" }
                outcomes += outcome
                val asks = (r as? AgentResult.NeedsInput)?.fields?.joinToString("; ") { it.label.take(32) }.orEmpty().take(110)
                report.appendLine("| ${j.title.take(34)} — ${j.company} | ${j.ats} | ${fields.size} | ${fields.count { it.required }} | ${events.count { it is AgentEvent.Filled }} | $outcome | $asks |")
                if (++done >= 13) break
            }
            report.appendLine(); report.appendLine("Outcomes: " + outcomes.groupingBy { it }.eachCount())
        }
        File("build").mkdirs(); File("build/live-report.md").writeText(report.toString()); println(report)
    }
}
