package app.applier.ai

import app.applier.model.Experience
import app.applier.model.Profile

interface ResumeParser {
    suspend fun parse(text: String, fileName: String): Profile
}

/** On-device, rule based parser. Replaced/augmented by an LLM parser later. */
class HeuristicResumeParser : ResumeParser {
    private val emailRx = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")
    private val phoneRx = Regex("(\\+?\\d[\\d\\s().-]{8,}\\d)")
    private val linkedinRx = Regex("(https?://)?(www\\.)?linkedin\\.com/in/[A-Za-z0-9_%-]+", RegexOption.IGNORE_CASE)
    private val githubRx = Regex("(https?://)?(www\\.)?github\\.com/[A-Za-z0-9_-]+", RegexOption.IGNORE_CASE)
    private val yearsRx = Regex("(\\d{1,2})\\+?\\s*(?:years|yrs)", RegexOption.IGNORE_CASE)

    override suspend fun parse(text: String, fileName: String): Profile {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val name = lines.firstOrNull { l ->
            l.length in 3..40 && !l.contains('@') && l.none { it.isDigit() } && l.split(' ').size in 2..4
        }.orEmpty()
        val nameIdx = lines.indexOf(name)
        val headline = lines.drop(nameIdx + 1).firstOrNull {
            !it.contains('@') && it.none { c -> c.isDigit() } && it.length in 5..80 && !it.startsWith("http")
        }.orEmpty()

        val email = emailRx.find(text)?.value.orEmpty()
        val phone = phoneRx.find(text)?.value?.trim().orEmpty()
        fun url(v: String?) = v?.let { if (it.startsWith("http")) it else "https://$it" }.orEmpty()
        val linkedin = url(linkedinRx.find(text)?.value)
        val github = url(githubRx.find(text)?.value)

        val skills = sectionBody(lines, listOf("skills", "technical skills", "core skills"))
            .flatMap { it.split(',', '|', '•', ';', '·') }
            .map { it.trim().trimStart('-', '*').trim() }
            .filter { it.isNotEmpty() && it.length <= 30 }
            .distinct()

        val years = yearsRx.findAll(text).mapNotNull { it.groupValues[1].toIntOrNull() }.maxOrNull() ?: 0
        val summary = sectionBody(lines, listOf("summary", "profile", "about")).joinToString(" ").take(400)
        val location = lines.firstOrNull { Regex("^[A-Z][A-Za-z .]+,\\s*[A-Z][A-Za-z .]+$").matches(it) && it.length < 40 }.orEmpty()

        val exps = parseExperience(lines)
        return Profile(
            fullName = name, email = email, phone = phone, location = location, headline = headline,
            summary = summary, skills = skills, yearsExperience = years,
            currentTitle = exps.firstOrNull()?.title ?: headline, currentCompany = exps.firstOrNull()?.company.orEmpty(),
            linkedinUrl = linkedin, githubUrl = github, resumeFileName = fileName, resumeText = text, experiences = exps,
        )
    }

    private val headings = setOf("skills", "technical skills", "core skills", "experience", "work experience", "education",
        "summary", "profile", "about", "projects", "certifications", "languages", "employment")

    private fun sectionBody(lines: List<String>, names: List<String>): List<String> {
        val start = lines.indexOfFirst { it.trimEnd(':').lowercase() in names }
        if (start < 0) return emptyList()
        val rest = lines.drop(start + 1)
        val end = rest.indexOfFirst { it.trimEnd(':').lowercase() in headings }
        return if (end < 0) rest else rest.take(end)
    }

    // "Senior Android Engineer — Acme Corp (2021 – Present)"
    private val expRx = Regex("^(.+?)\\s+(?:—|–|-|at|@)\\s+(.+?)\\s*[(|,]\\s*((?:19|20)\\d{2}.*?)\\)?$")

    private fun parseExperience(lines: List<String>): List<Experience> =
        sectionBody(lines, listOf("experience", "work experience", "employment")).mapNotNull { l ->
            expRx.find(l)?.let { Experience(it.groupValues[1].trim(), it.groupValues[2].trim(), it.groupValues[3].trim()) }
        }
}
