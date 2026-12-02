package app.applier.sim

import app.applier.ai.HeuristicFieldMapper
import app.applier.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Accuracy simulation: ~120 question phrasings seen on real application forms (Greenhouse, Lever, Workday, Ashby, custom).
 * Measures the thing that matters most: how often the mapper fills a WRONG value (must be 0), and how often it gets things right.
 */
class MapperCorpusTest {
    private val profile = Profile(
        fullName = "Alex Morgan", email = "alex.morgan@example.com", phone = "+1 512 555 0142", location = "Austin, TX",
        country = "United States", currentTitle = "Senior Android Engineer", currentCompany = "Globex Corp", yearsExperience = 7,
        linkedinUrl = "https://linkedin.com/in/alexmorgan", githubUrl = "https://github.com/alexmorgan", portfolioUrl = "https://alex.dev",
        authorizedToWork = true, needsSponsorship = false, noticePeriod = "2 weeks", expectedSalary = "150000",
        resumeFileName = "cv.pdf", skills = listOf("Kotlin", "Compose"), summary = "Android engineer.",
    )
    private val expected = mapOf(
        "FIRST" to "Alex", "LAST" to "Morgan", "FULL" to "Alex Morgan", "EMAIL" to "alex.morgan@example.com", "PHONE" to "+1 512 555 0142",
        "LOCATION" to "Austin, TX", "CITY" to "Austin", "COUNTRY" to "United States", "LINKEDIN" to "https://linkedin.com/in/alexmorgan",
        "GITHUB" to "https://github.com/alexmorgan", "SITE" to "https://alex.dev", "COMPANY" to "Globex Corp", "TITLE" to "Senior Android Engineer",
        "YEARS" to "7", "SALARY" to "150000", "NOTICE" to "2 weeks", "AUTH" to "Yes", "SPONSOR" to "No",
    )

    private data class C(val label: String, val key: String, val type: FieldType = FieldType.TEXT)
    private val yn = listOf("Yes", "No")

    private val corpus = listOf(
        // identity
        C("First Name", "FIRST"), C("First name *", "FIRST"), C("Given name", "FIRST"), C("Legal first name", "FIRST"),
        C("Last Name", "LAST"), C("Surname", "LAST"), C("Family name", "LAST"), C("Legal last name", "LAST"),
        C("Full name", "FULL"), C("Your name", "FULL"), C("Name", "FULL"), C("Legal name", "FULL"),
        C("Email", "EMAIL", FieldType.EMAIL), C("Email Address", "EMAIL"), C("E-mail", "EMAIL"), C("Work email", "EMAIL"), C("Confirm your email", "EMAIL"),
        C("Phone", "PHONE", FieldType.TEL), C("Phone number", "PHONE"), C("Mobile", "PHONE"), C("Mobile phone number", "PHONE"), C("Contact number", "PHONE"),
        // place
        C("Current location", "LOCATION"), C("Location", "LOCATION"), C("Where are you currently based?", "LOCATION"), C("City", "CITY"), C("City of residence", "CITY"),
        C("Country", "COUNTRY"), C("Country of residence", "COUNTRY"),
        // links
        C("LinkedIn Profile", "LINKEDIN"), C("LinkedIn URL", "LINKEDIN"), C("Link to your LinkedIn", "LINKEDIN"),
        C("GitHub URL", "GITHUB"), C("GitHub profile", "GITHUB"), C("Portfolio URL", "SITE"), C("Personal website", "SITE"), C("Website", "SITE"), C("Blog", "SITE"),
        // work
        C("Current company", "COMPANY"), C("Current employer", "COMPANY"), C("Present employer", "COMPANY"),
        C("Current title", "TITLE"), C("Current job title", "TITLE"), C("Job title", "TITLE"),
        C("Years of professional experience", "YEARS", FieldType.NUMBER), C("Total years of experience", "YEARS"), C("How many years of experience do you have?", "YEARS"),
        C("Years of work experience", "YEARS"),
        C("Expected salary", "SALARY"), C("Salary expectations", "SALARY"), C("Desired compensation", "SALARY"), C("What are your pay expectations?", "SALARY"),
        C("Notice period", "NOTICE"), C("What is your notice period?", "NOTICE"), C("When can you start?", "NOTICE"),
        // legal (choice fields)
        C("Are you legally authorized to work in the United States?", "AUTH", FieldType.RADIO), C("Are you authorized to work in the US?", "AUTH", FieldType.COMBOBOX),
        C("Do you have the legal right to work in this country?", "AUTH", FieldType.SELECT), C("Are you eligible to work in the UK?", "AUTH", FieldType.RADIO),
        C("Do you now or in the future require visa sponsorship?", "SPONSOR", FieldType.RADIO),
        C("Will you now or will you in the future require employment visa sponsorship?", "SPONSOR", FieldType.COMBOBOX),
        C("Do you require sponsorship to work in this country?", "SPONSOR", FieldType.SELECT),
        // ---- must NOT be auto-filled (unknown, personal, skill-specific, or wrong type) ----
        C("What is a project you're proudest of, and why?", "NONE", FieldType.TEXTAREA), C("Why Anthropic?", "NONE", FieldType.TEXTAREA),
        C("Why do you want to work here?", "NONE", FieldType.TEXTAREA), C("Describe a time you resolved a conflict", "NONE", FieldType.TEXTAREA),
        C("Gender", "NONE", FieldType.COMBOBOX), C("Race / Ethnicity", "NONE", FieldType.SELECT), C("Veteran Status", "NONE", FieldType.COMBOBOX),
        C("Disability status", "NONE", FieldType.SELECT), C("Are you Hispanic/Latino?", "NONE", FieldType.COMBOBOX), C("Pronouns", "NONE"),
        C("Have you ever been convicted of a felony?", "NONE", FieldType.RADIO), C("Do you have an active security clearance?", "NONE", FieldType.RADIO),
        C("Are you open to relocation for this role?", "NONE", FieldType.COMBOBOX), C("Are you open to working in-person 25% of the time?", "NONE", FieldType.COMBOBOX),
        C("Have you ever interviewed here before?", "NONE", FieldType.COMBOBOX), C("Were you referred by an employee? If so, who?", "NONE"),
        C("How did you hear about this job?", "NONE"), C("Current salary", "NONE"), C("Current CTC", "NONE"),
        C("How many years of experience do you have with Kotlin?", "NONE", FieldType.NUMBER), C("Years of experience with AWS", "NONE", FieldType.NUMBER),
        C("Years of Python experience", "NONE", FieldType.NUMBER),
        C("Earliest start date", "NONE", FieldType.DATE), C("Date of birth", "NONE", FieldType.DATE),
        C("Please read and accept the arbitration agreement", "NONE", FieldType.CHECKBOX), C("I agree to the privacy policy", "NONE", FieldType.CHECKBOX),
        C("Social security number", "NONE"), C("Driver's license number", "NONE"), C("Mother's maiden name", "NONE"),
        C("Preferred name", "NONE"), C("Postal code", "NONE"), C("State / Province", "NONE"), C("Address line 1", "NONE"),
    )

    @Test fun mapperCorpus() = runBlocking {
        val mapper = HeuristicFieldMapper()
        var correct = 0; var missed = 0; var wrong = 0; var unsafe = 0; var safeSkips = 0
        val rows = StringBuilder()
        for (c in corpus) {
            val f = FormField(c.label, c.label, c.type, true, if (c.type in setOf(FieldType.RADIO, FieldType.SELECT, FieldType.COMBOBOX)) yn else emptyList())
            val a = mapper.map(listOf(f), ApplicantContext(profile)).single()
            val filled = a.value != null && a.confidence >= 0.7f
            when {
                c.key == "NONE" && !filled -> safeSkips++
                c.key == "NONE" && filled -> { unsafe++; rows.appendLine("UNSAFE  \"${c.label}\" [${c.type}] -> \"${a.value?.take(30)}\"") }
                !filled -> { missed++; rows.appendLine("MISSED  \"${c.label}\" (wanted ${c.key})") }
                a.value == expected.getValue(c.key) -> correct++
                else -> { wrong++; rows.appendLine("WRONG   \"${c.label}\" -> \"${a.value}\" (wanted ${expected[c.key]})") }
            }
        }
        val answerable = corpus.count { it.key != "NONE" }; val shouldSkip = corpus.count { it.key == "NONE" }
        val report = buildString {
            appendLine("Mapper corpus: ${corpus.size} labels")
            appendLine("  answerable fields : $answerable   correct $correct (${100 * correct / answerable}%)   missed $missed   WRONG $wrong")
            appendLine("  must-not-fill     : $shouldSkip   correctly left for the user $safeSkips   UNSAFE FILLS $unsafe")
            append(rows)
        }
        File("build").mkdirs(); File("build/mapper-corpus-report.txt").writeText(report); println(report)
        assertTrue("wrong or unsafe fills:\n$report", wrong == 0 && unsafe == 0)
        assertTrue("recall too low (${100 * correct / answerable}%):\n$report", correct * 100 / answerable >= 85)
    }
}
