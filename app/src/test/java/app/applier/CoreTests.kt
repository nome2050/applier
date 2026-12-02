package app.applier

import app.applier.agent.*
import app.applier.ai.*
import app.applier.data.DemoData
import app.applier.model.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ResumeParserTest {
    @Test fun parsesSampleResume() = runTest {
        val p = HeuristicResumeParser().parse(DemoData.sampleResume, "r.txt")
        assertEquals("Alex Morgan", p.fullName)
        assertEquals("alex.morgan@example.com", p.email)
        assertTrue(p.phone.contains("512"))
        assertEquals("https://linkedin.com/in/alexmorgan", p.linkedinUrl)
        assertEquals("https://github.com/alexmorgan", p.githubUrl)
        assertEquals(7, p.yearsExperience)
        assertTrue("Kotlin" in p.skills && "Jetpack Compose" in p.skills)
        assertEquals("Austin, TX", p.location)
        assertEquals("Senior Android Engineer", p.currentTitle)
        assertEquals("Globex Corp", p.currentCompany)
        assertEquals(2, p.experiences.size)
    }
}

class FieldMapperTest {
    private val profile = Profile(fullName = "Alex Morgan", email = "a@x.com", phone = "555", location = "Austin, TX",
        yearsExperience = 7, authorizedToWork = true, needsSponsorship = false, resumeFileName = "cv.pdf", expectedSalary = "150000")
    private val ctx = ApplicantContext(profile, mapOf("favorite programming language" to "Kotlin"))
    private fun f(label: String, type: FieldType = FieldType.TEXT, opts: List<String> = emptyList()) = FormField(label, label, type, true, opts)

    @Test fun mapsCommonFields() = runTest {
        val m = HeuristicFieldMapper()
        val r = m.map(listOf(f("First name"), f("Last name"), f("Email"), f("Phone number"), f("Years of professional experience")), ctx).associateBy { it.fieldId }
        assertEquals("Alex", r["First name"]!!.value); assertEquals("Morgan", r["Last name"]!!.value)
        assertEquals("a@x.com", r["Email"]!!.value); assertEquals("7", r["Years of professional experience"]!!.value)
    }
    @Test fun choiceFieldsPickMatchingOption() = runTest {
        val m = HeuristicFieldMapper()
        val r = m.map(listOf(
            f("Are you legally authorized to work in the US?", FieldType.RADIO, listOf("Yes", "No")),
            f("Will you require visa sponsorship?", FieldType.SELECT, listOf("Yes", "No"))), ctx)
        assertEquals("Yes", r[0].value); assertEquals("No", r[1].value)
    }
    @Test fun unknownQuestionsStayUnanswered() = runTest {
        val r = HeuristicFieldMapper().map(listOf(f("What is a project you're proudest of, and why?")), ctx).single()
        assertNull(r.value); assertEquals(0f, r.confidence)
    }
    @Test fun answerBankWinsAndFuzzyMatches() = runTest {
        val r = HeuristicFieldMapper().map(listOf(f("Favorite programming language?")), ctx).single()
        assertEquals("Kotlin", r.value); assertEquals(AnswerSource.ANSWER_BANK, r.source)
    }
    @Test fun fileFieldUsesResume() = runTest {
        assertEquals(AnswerSource.RESUME_FILE, HeuristicFieldMapper().map(listOf(f("Resume", FieldType.FILE)), ctx).single().source)
    }
    @Test fun noProfileValueMeansNoGuess() = runTest {
        val r = HeuristicFieldMapper().map(listOf(f("Current company")), ApplicantContext(Profile(fullName = "A B"))).single()
        assertNull(r.value)
    }
}

class MatcherTest {
    @Test fun ranksRelevantJobsAboveIrrelevant() {
        val p = HeuristicResumeParserSync.profile()
        val prefs = JobPreferences(titles = listOf("Android Engineer"), locations = listOf("Austin"))
        val scores = DemoData.jobs.associate { it.id to JobMatcher.score(p, prefs, it).score }
        assertTrue(scores.getValue("d1") > scores.getValue("d4"))
        assertTrue(scores.getValue("d1") >= 70)
        assertTrue(scores.getValue("d4") < 40)
    }
}
object HeuristicResumeParserSync {
    fun profile() = Profile(fullName = "Alex", currentTitle = "Senior Android Engineer",
        skills = listOf("Kotlin", "Jetpack Compose", "Coroutines", "Room", "Android SDK", "REST APIs", "CI/CD", "Firebase"))
}

/** In-memory model of the 3-step sample form, so the agent loop is tested without a device. */
class FakeDriver(private val blocker: Blocker? = null) : FormDriver {
    val values = mutableMapOf<String, String>()
    var step = 1; var submitted = false; var resumeAttached = false
    private fun fld(l: String, t: FieldType = FieldType.TEXT, req: Boolean = true, o: List<String> = emptyList()) = FormField(l, l, t, req, o)
    private val steps = mapOf(
        1 to listOf(fld("First name"), fld("Last name"), fld("Email", FieldType.EMAIL), fld("Phone", req = false), fld("Current location (city)")),
        2 to listOf(fld("Years of professional experience", FieldType.NUMBER), fld("Resume", FieldType.FILE),
            fld("Are you legally authorized to work in the US?", FieldType.RADIO, o = listOf("Yes", "No")),
            fld("Will you now or in the future require visa sponsorship?", FieldType.SELECT, o = listOf("Yes", "No"))),
        3 to listOf(fld("Cover letter", FieldType.TEXTAREA, req = false), fld("What is a project you're proudest of, and why?", FieldType.TEXTAREA)),
    )
    override suspend fun blocker() = blocker
    override suspend fun readFields() = steps.getValue(step)
    override suspend fun fill(field: FormField, value: String) { values[field.label] = value }
    override suspend fun attachResume(field: FormField, fileName: String, bytes: ByteArray) { resumeAttached = true }
    override suspend fun advance(): Advance {
        val missing = steps.getValue(step).any { it.required && it.type != FieldType.FILE && values[it.label].isNullOrBlank() }
        if (missing) return Advance.INVALID
        if (step < 3) { step++; return Advance.NEXT }
        return Advance.REVIEW
    }
    override suspend fun submit(): Boolean { submitted = true; return true }
}

class FormAgentTest {
    private val profile = Profile(fullName = "Alex Morgan", email = "a@x.com", phone = "555", location = "Austin",
        yearsExperience = 7, resumeFileName = "cv.txt", resumeText = "hi", summary = "Android dev", skills = listOf("Kotlin"))
    private fun agent(d: FakeDriver) = FormAgent(HeuristicFieldMapper(), d, pause = {})

    @Test fun stopsAndAsksForUnknownQuestion() = runTest {
        val d = FakeDriver()
        val r = agent(d).run(ApplicantContext(profile), autoSubmit = false)
        assertTrue(r is AgentResult.NeedsInput)
        val q = (r as AgentResult.NeedsInput).fields.single()
        assertTrue(q.label.startsWith("What is a project"))
        assertEquals("Alex", d.values["First name"]); assertTrue(d.resumeAttached); assertFalse(d.submitted)
    }
    @Test fun reviewFirstNeverSubmits() = runTest {
        val d = FakeDriver()
        val bank = mapOf("What is a project you're proudest of, and why?" to "Offline sync engine")
        val r = agent(d).run(ApplicantContext(profile, bank), autoSubmit = false)
        assertTrue(r is AgentResult.ReadyToSubmit); assertFalse(d.submitted)
        assertEquals("Offline sync engine", d.values["What is a project you're proudest of, and why?"])
    }
    @Test fun autoSubmitSubmitsOnlyWhenEverythingAnswered() = runTest {
        val d = FakeDriver()
        val bank = mapOf("What is a project you're proudest of, and why?" to "Offline sync engine")
        assertTrue(agent(d).run(ApplicantContext(profile, bank), autoSubmit = true) is AgentResult.Submitted)
        assertTrue(d.submitted)
        val d2 = FakeDriver()
        assertTrue(agent(d2).run(ApplicantContext(profile), autoSubmit = true) is AgentResult.NeedsInput)
        assertFalse(d2.submitted)
    }
    @Test fun captchaIsDeferredToTheEndAfterEverythingIsFilled() = runTest {
        val d = FakeDriver(blocker = Blocker.CAPTCHA)
        val bank = mapOf("What is a project you're proudest of, and why?" to "Offline sync engine")
        val r = agent(d).run(ApplicantContext(profile, bank), autoSubmit = true)
        assertEquals(Blocker.CAPTCHA, (r as AgentResult.HandOff).blocker)
        assertEquals("Alex", d.values["First name"]); assertFalse("must not submit past a CAPTCHA", d.submitted)
    }
    @Test fun loginWallStopsImmediatelyWithoutTyping() = runTest {
        val d = FakeDriver(blocker = Blocker.LOGIN)
        val r = agent(d).run(ApplicantContext(profile), autoSubmit = true)
        assertEquals(Blocker.LOGIN, (r as AgentResult.HandOff).blocker)
        assertTrue(d.values.isEmpty())
    }
}
