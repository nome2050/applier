package app.applier.model

import kotlinx.serialization.Serializable

@Serializable
data class Experience(
    val title: String = "",
    val company: String = "",
    val period: String = "",
    val summary: String = "",
)

@Serializable
data class Profile(
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val location: String = "",
    val headline: String = "",
    val summary: String = "",
    val skills: List<String> = emptyList(),
    val yearsExperience: Int = 0,
    val currentTitle: String = "",
    val currentCompany: String = "",
    val linkedinUrl: String = "",
    val githubUrl: String = "",
    val portfolioUrl: String = "",
    val authorizedToWork: Boolean = true,
    val needsSponsorship: Boolean = false,
    val noticePeriod: String = "",
    val expectedSalary: String = "",
    val resumeFileName: String = "",
    val resumePath: String = "",       // private copy of the ORIGINAL file (PDF/DOCX/TXT) that is uploaded to sites
    val resumeText: String = "",
    val country: String = "",
    /** Opt-in: answer voluntary self-identification questions (gender, race, veteran, disability...) with "decline to answer". */
    val declineSelfIdentification: Boolean = false,
    val experiences: List<Experience> = emptyList(),
) {
    val firstName: String get() = fullName.trim().substringBefore(' ')
    val lastName: String get() = fullName.trim().substringAfter(' ', "")
    val isComplete: Boolean get() = fullName.isNotBlank() && email.isNotBlank()
}

@Serializable
data class JobPreferences(
    val titles: List<String> = listOf("Android Developer", "Mobile Engineer"),
    val locations: List<String> = listOf("Remote"),
    val remoteOnly: Boolean = false,
    val minMatchScore: Int = 70,
)

@Serializable
data class Job(
    val id: String,
    val title: String,
    val company: String,
    val location: String,
    val url: String,
    val description: String,
    val source: String = "Web",
    val remote: Boolean = false,
    val salary: String = "",
    /** Where the application form lives (hosted ATS form when known), which may differ from the listing [url]. */
    val applyUrl: String = "",
    val ats: String = "OTHER",
    val board: String = "",
    val postedAt: Long = 0L,
) {
    val tier: ApplyTier get() = ApplyTier.of(ats)
    val formUrl: String get() = applyUrl.ifBlank { url }
}

/** How much the agent can do on this job's form. */
enum class ApplyTier(val label: String) {
    DIRECT("Auto-apply"),      // hosted form, no account needed (Greenhouse, Lever, Ashby)
    ASSISTED("Assisted"),      // account/login or heavy widgets: agent pre-fills, you finish
    EXTERNAL("Opens site");    // aggregator listing: link out only
    companion object { fun of(ats: String) = when (ats) { "GREENHOUSE", "LEVER", "ASHBY", "DEMO" -> DIRECT; "OTHER" -> EXTERNAL; else -> ASSISTED } }
}

enum class ApplicationStatus { QUEUED, IN_PROGRESS, NEEDS_INPUT, READY_TO_SUBMIT, APPLIED, FAILED, SKIPPED }

@Serializable
data class SentAnswer(val label: String, val value: String, val source: String)

@Serializable
data class ApplicationRecord(
    val id: String,
    val job: Job,
    val status: ApplicationStatus = ApplicationStatus.QUEUED,
    val matchScore: Int = 0,
    val answers: List<SentAnswer> = emptyList(),
    val note: String = "",
    val updatedAt: Long = 0L,
)

enum class SubmitMode { REVIEW_FIRST, AUTO_SUBMIT }

@Serializable
data class AppSettings(
    val submitMode: SubmitMode = SubmitMode.REVIEW_FIRST,
    val dailyCap: Int = 15,
    val pacingSeconds: Int = 45,
    val llmProvider: String = "On-device rules (no LLM)",
    val llmApiKey: String = "",
    val autoApplyEnabled: Boolean = false,
)

// ---- Form understanding ----
enum class FieldType { TEXT, EMAIL, TEL, URL, NUMBER, TEXTAREA, SELECT, COMBOBOX, RADIO, CHECKBOX, CHECKBOX_GROUP, FILE, DATE, UNKNOWN }

data class FormField(
    val id: String,
    val label: String,
    val type: FieldType,
    val required: Boolean = false,
    val options: List<String> = emptyList(),
    val name: String = "",
    val placeholder: String = "",
)

enum class AnswerSource { PROFILE, ANSWER_BANK, RESUME_FILE, GENERATED, USER, NONE }

data class FieldAnswer(
    val fieldId: String,
    val value: String?,
    val confidence: Float,
    val source: AnswerSource,
)

data class ApplicantContext(
    val profile: Profile,
    val answerBank: Map<String, String> = emptyMap(),
    val job: Job? = null,
)
