package app.applier.sim

import app.applier.agent.*
import app.applier.ai.HeuristicFieldMapper
import app.applier.model.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Runs the REAL FormAgent + HeuristicFieldMapper + JsBridgeDriver (+ ap_agent.js) against real Chromium via tools/sim/server.js.
 * Start the sidecar first (tools/sim/run.sh does everything).  Skipped when SIM_URL is not set.
 */
class SimulationTest {
    private val base = System.getenv("SIM_URL")
    private val helperJs = File("src/main/assets/ap_agent.js").takeIf { it.exists() }?.readText().orEmpty()
    private val results = mutableListOf<Row>()

    data class Row(val name: String, val expected: String, val actual: String, val filled: Int, val ok: Boolean, val note: String)

    private val profile = Profile(
        fullName = "Alex Morgan", email = "alex.morgan@example.com", phone = "+1 512 555 0142", location = "Austin, TX",
        country = "United States", currentTitle = "Senior Android Engineer", currentCompany = "Globex Corp", yearsExperience = 7,
        linkedinUrl = "https://linkedin.com/in/alexmorgan", githubUrl = "https://github.com/alexmorgan",
        authorizedToWork = true, needsSponsorship = false, noticePeriod = "2 weeks", resumeFileName = "alex_morgan_resume.pdf",
        skills = listOf("Kotlin"),
    )

    private fun request(path: String, method: String, body: String = ""): String {
        val c = URL("$base$path").openConnection() as HttpURLConnection
        c.requestMethod = method; c.connectTimeout = 10_000; c.readTimeout = 60_000
        if (method == "POST") { c.doOutput = true; c.outputStream.use { it.write(body.toByteArray()) } }
        return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
    }
    private fun post(path: String, body: String = "") = request(path, "POST", body)
    private fun state(): JsonObject = Json.parseToJsonElement(request("/state", "GET")).jsonObject

    private fun evalStr(js: String): String = Json.decodeFromString<String>(post("/eval", js))

    private fun scenario(
        name: String, page: String, expected: String, bank: Map<String, String> = emptyMap(), autoSubmit: Boolean = true, who: Profile = profile,
        check: (AgentResult, JsonObject, List<AgentEvent>) -> String? = { _, _, _ -> null },
    ) {
        post("/open?page=$page")
        val driver = JsBridgeDriver({ post("/eval", it) }, helperJs)
        val events = mutableListOf<AgentEvent>()
        val agent = FormAgent(HeuristicFieldMapper(), driver, resumeBytes = { "%PDF-1.4 fake resume".toByteArray() }, pause = {})
        val r = runBlocking { agent.run(ApplicantContext(who, bank), autoSubmit) { events += it } }
        val actual = when (r) {
            is AgentResult.Submitted -> "Submitted"; is AgentResult.ReadyToSubmit -> "ReadyToSubmit"
            is AgentResult.NeedsInput -> "NeedsInput"; is AgentResult.HandOff -> "HandOff:${r.blocker}"; is AgentResult.Stuck -> "Stuck"
        }
        val filled = events.count { it is AgentEvent.Filled }
        val problem = if (actual != expected) "expected $expected" else check(r, state(), events)
        results += Row(name, expected, actual, filled, problem == null,
            problem ?: when (r) {
                is AgentResult.NeedsInput -> "asks: " + r.fields.joinToString { it.label.take(40) }
                is AgentResult.Stuck -> r.reason
                else -> ""
            })
    }

    @Test fun simulations() {
        assumeTrue("SIM_URL not set: start tools/sim/server.js (see tools/sim/run.sh)", base != null)
        val essay = mapOf("What is a project you're proudest of, and why?" to "Rebuilt our offline sync engine.")

        scenario("Multi-step form, essay answered", "pages/multistep.html", "Submitted", essay) { _, st, _ ->
            val s = st["submitted"]?.jsonObject
            if (s?.get("first_name")?.jsonPrimitive?.content == "Alex" && s["resume"]?.jsonPrimitive?.content == "file:alex_morgan_resume.pdf" && s["notice"]?.jsonPrimitive?.content == "2 weeks") null else "wrong data submitted: $s"
        }
        scenario("Multi-step form, essay unknown → asks user", "pages/multistep.html", "NeedsInput") { r, st, _ ->
            if (st["submitted"] is JsonNull) null else "submitted without an answer!"
        }
        scenario("Multi-step form, review-first mode never submits", "pages/multistep.html", "ReadyToSubmit", essay, autoSubmit = false) { _, st, _ ->
            if (st["submitted"] is JsonNull) null else "submitted in review-first mode!"
        }
        scenario("React-style controlled inputs", "pages/react_controlled.html", "Submitted") { _, st, _ ->
            if (st["submitted"]?.jsonObject?.get("first")?.jsonPrimitive?.content == "Alex") null else "state not updated"
        }
        // Dropdowns incl. a search-as-you-type city box. Veteran status is required: without opt-in the agent must ask.
        scenario("Greenhouse-style dropdowns: required self-ID question → asks (no opt-in)", "pages/reactselect.html", "NeedsInput") { r, st, _ ->
            val asks = (r as AgentResult.NeedsInput).fields.map { it.label }
            if (asks == listOf("Veteran Status") && st["submitted"] is JsonNull) null else "asked: $asks"
        }
        scenario("Greenhouse-style dropdowns + city autocomplete + resume (self-ID opt-in)", "pages/reactselect.html", "Submitted", who = profile.copy(declineSelfIdentification = true)) { _, st, _ ->
            val s = st["submitted"]?.jsonObject; val sel = s?.get("sel")?.jsonObject
            if (sel?.get("country")?.jsonPrimitive?.content == "United States" && sel["q_visa"]?.jsonPrimitive?.content == "No" &&
                sel["q_auth"]?.jsonPrimitive?.content == "Yes" && sel["location"]?.jsonPrimitive?.content == "Austin, TX, USA" &&
                sel["veteran"]?.jsonPrimitive?.content == "I do not wish to answer" && sel["gender"]?.jsonPrimitive?.content == "Decline to self-identify" &&
                s["resume"]?.jsonPrimitive?.content == "alex_morgan_resume.pdf") null
            else "dropdown answers wrong: $sel"
        }
        scenario("Form rendered late by JavaScript (SPA)", "pages/async_render.html", "Submitted")
        scenario("Same-origin iframe form", "pages/iframe_form.html", "Submitted")
        scenario("Web-component (shadow DOM) form", "pages/shadow_form.html", "Submitted")
        scenario("Phone rejected as +1 512…, repaired to digits", "pages/phone_format.html", "Submitted") { _, st, _ ->
            if (st["submitted"]?.jsonObject?.get("p")?.jsonPrimitive?.content == "15125550142") null else "phone not repaired"
        }
        scenario("Legal consent checkbox → asks user, never ticks itself", "pages/consent_required.html", "NeedsInput") { _, st, _ ->
            if (st["submitted"] is JsonNull) null else "accepted legal terms without the user!"
        }
        scenario("Legal consent previously approved by user", "pages/consent_required.html", "Submitted",
            mapOf("I agree to the arbitration agreement and data processing terms" to "true"))
        scenario("Login wall → hand off, nothing typed", "pages/login_wall.html", "HandOff:LOGIN") { _, _, ev ->
            if (ev.none { it is AgentEvent.Filled }) null else "typed into a login form"
        }
        scenario("CAPTCHA at the end → fill everything, then hand off", "pages/captcha_end.html", "HandOff:CAPTCHA") { _, st, ev ->
            val vals = evalStr("JSON.stringify([n.value,e.value,p.value])")
            if (st["submitted"] !is JsonNull) "submitted past a CAPTCHA!" else if (vals.contains("Alex Morgan") && vals.contains("alex.morgan@example.com")) null else "fields not pre-filled: $vals"
        }
        scenario("REAL Lever form (Spotify) — HTML snapshot", "forms/lever_real.html", "HandOff:CAPTCHA") { _, _, ev ->
            val filled = ev.filterIsInstance<AgentEvent.Filled>().map { it.label }
            val need = listOf("Full name", "Email", "Phone", "Current location", "Current company", "LinkedIn URL", "GitHub URL", "Resume/CV")
            val missing = need.filter { n -> filled.none { it.startsWith(n) } }
            if (missing.isEmpty()) null else "not filled: $missing"
        }
        scenario("REAL Greenhouse form (static snapshot, dropdowns can't open)", "forms/greenhouse_real.html", "NeedsInput") { r, _, ev ->
            val filled = ev.filterIsInstance<AgentEvent.Filled>().map { it.label }
            val need = listOf("First Name", "Last Name", "Email", "Phone", "Resume/CV", "LinkedIn Profile")
            val missing = need.filter { n -> filled.none { it.startsWith(n) } }
            if (missing.isEmpty()) null else "not filled: $missing"
        }

        val md = buildString {
            appendLine("| Scenario | Expected | Actual | Fields filled | Result | Notes |"); appendLine("|---|---|---|---|---|---|")
            results.forEach { appendLine("| ${it.name} | ${it.expected} | ${it.actual} | ${it.filled} | ${if (it.ok) "PASS" else "FAIL"} | ${it.note.replace("|", "/")} |") }
            appendLine(); appendLine("${results.count { it.ok }}/${results.size} passed")
        }
        File("build").mkdirs(); File("build/sim-report.md").writeText(md)
        println(md)
        val failed = results.filter { !it.ok }
        assertTrue("Simulation failures:\n" + failed.joinToString("\n") { "${it.name}: ${it.note} (actual ${it.actual})" }, failed.isEmpty())
    }
}
