package app.applier.ai

import app.applier.model.*

/**
 * Turns "what the form asks" into "what to answer". The default implementation is
 * rule based and runs fully on-device. [LlmFieldMapper] plugs in once an API key is provided.
 */
interface FieldMapper {
    suspend fun map(fields: List<FormField>, ctx: ApplicantContext): List<FieldAnswer>
}

class HeuristicFieldMapper : FieldMapper {

    private data class Rule(val pattern: Regex, val confidence: Float = 0.95f, val value: (ApplicantContext) -> String?)

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    private val rules: List<Rule> = listOf(
        Rule(r("first\\s*name|given\\s*name|forename")) { it.profile.firstName },
        Rule(r("last\\s*name|surname|family\\s*name")) { it.profile.lastName },
        Rule(r("e-?mail")) { it.profile.email },
        Rule(r("phone|mobile|contact\\s*number|telephone")) { it.profile.phone },
        Rule(r("linked\\s*in")) { it.profile.linkedinUrl },
        Rule(r("git\\s*hub")) { it.profile.githubUrl },
        Rule(r("portfolio|personal\\s*(web)?site|website|blog")) { it.profile.portfolioUrl },
        Rule(r("sponsor")) { yesNo(it.profile.needsSponsorship) },
        Rule(r("authori[sz]ed|legally|eligible to work|right to work|work permit")) { yesNo(it.profile.authorizedToWork) },
        Rule(r("notice\\s*period|available to start|start date|when can you start")) { it.profile.noticePeriod.ifBlank { null } },
        Rule(r("salary|compensation|ctc|pay expectation"), 0.85f) { it.profile.expectedSalary.ifBlank { null } },
        Rule(r("years.*experience|experience.*years|how many years"), 0.9f) { it.profile.yearsExperience.takeIf { y -> y > 0 }?.toString() },
        Rule(r("current\\s*(company|employer)|present employer")) { it.profile.currentCompany.ifBlank { null } },
        Rule(r("current\\s*(job\\s*)?title|present title|job title")) { it.profile.currentTitle.ifBlank { null } },
        Rule(r("city|location|where.*(based|live)|address|residence")) { it.profile.location.ifBlank { null } },
        Rule(r("full\\s*name|^name\\b|your\\s*name|legal name")) { it.profile.fullName },
        Rule(r("cover\\s*letter|why.*(this role|us|company)|motivation"), 0.75f) { coverLetter(it) },
        Rule(r("summary|about you|tell us about yourself|introduce"), 0.75f) { it.profile.summary.ifBlank { null } },
    )

    override suspend fun map(fields: List<FormField>, ctx: ApplicantContext): List<FieldAnswer> =
        fields.map { mapOne(it, ctx) }

    private fun mapOne(f: FormField, ctx: ApplicantContext): FieldAnswer {
        if (f.type == FieldType.FILE) {
            val has = ctx.profile.resumeFileName.isNotBlank()
            return FieldAnswer(f.id, if (has) ctx.profile.resumeFileName else null, if (has) 0.95f else 0f, if (has) AnswerSource.RESUME_FILE else AnswerSource.NONE)
        }
        val label = (f.label.ifBlank { f.placeholder.ifBlank { f.name } })

        // The user's own, previously approved answers always win.
        AnswerBank.lookup(label, ctx.answerBank)?.let { banked ->
            return finish(f, banked, 0.97f, AnswerSource.ANSWER_BANK)
        }
        for (rule in rules) {
            if (rule.pattern.containsMatchIn(label) || rule.pattern.containsMatchIn(f.name)) {
                val v = rule.value(ctx) ?: continue
                val src = if (rule.confidence < 0.8f && v.length > 80) AnswerSource.GENERATED else AnswerSource.PROFILE
                return finish(f, v, rule.confidence, src)
            }
        }
        return FieldAnswer(f.id, null, 0f, AnswerSource.NONE)
    }

    /** Make sure value is valid for choice fields; otherwise drop confidence to zero. */
    private fun finish(f: FormField, value: String, conf: Float, src: AnswerSource): FieldAnswer {
        return when (f.type) {
            FieldType.SELECT, FieldType.RADIO -> {
                val opt = pickOption(f.options, value)
                if (opt == null) FieldAnswer(f.id, null, 0f, AnswerSource.NONE) else FieldAnswer(f.id, opt, conf, src)
            }
            FieldType.CHECKBOX -> FieldAnswer(f.id, if (value.equals("yes", true) || value.equals("true", true)) "true" else "false", conf, src)
            else -> FieldAnswer(f.id, value, conf, src)
        }
    }

    companion object {
        fun yesNo(b: Boolean) = if (b) "Yes" else "No"

        fun pickOption(options: List<String>, value: String): String? {
            val v = value.trim().lowercase()
            options.firstOrNull { it.trim().lowercase() == v }?.let { return it }
            options.firstOrNull { it.trim().lowercase().startsWith(v) && v.isNotBlank() }?.let { return it }
            options.firstOrNull { v.length > 2 && it.lowercase().contains(v) }?.let { return it }
            return null
        }

        fun coverLetter(ctx: ApplicantContext): String? {
            val p = ctx.profile
            if (p.fullName.isBlank()) return null
            val role = ctx.job?.title ?: "this role"
            val company = ctx.job?.company?.let { " at $it" } ?: ""
            val skills = p.skills.take(5).joinToString(", ")
            return buildString {
                append("Hello,\n\nI'm applying for $role$company. ")
                if (p.yearsExperience > 0) append("I bring ${p.yearsExperience} years of experience")
                if (p.currentTitle.isNotBlank()) append(" as a ${p.currentTitle}")
                if (skills.isNotBlank()) append(", with hands-on strength in $skills")
                append(".\n\nBest regards,\n${p.fullName}")
            }
        }
    }
}

object AnswerBank {
    private fun tokens(s: String) = s.lowercase().split(Regex("[^a-z0-9]+")).filter { it.length > 2 }.toSet()

    fun lookup(question: String, bank: Map<String, String>): String? {
        val q = tokens(question)
        if (q.isEmpty()) return null
        var best: Pair<Double, String>? = null
        for ((k, v) in bank) {
            val t = tokens(k)
            if (t.isEmpty()) continue
            val j = q.intersect(t).size.toDouble() / q.union(t).size
            if (j >= 0.6 && (best == null || j > best.first)) best = j to v
        }
        return best?.second
    }
}

/** Placeholder for the LLM-backed mapper; wired to the real API once a key is configured. */
class LlmFieldMapper(private val fallback: FieldMapper = HeuristicFieldMapper()) : FieldMapper {
    override suspend fun map(fields: List<FormField>, ctx: ApplicantContext): List<FieldAnswer> =
        fallback.map(fields, ctx)
}
