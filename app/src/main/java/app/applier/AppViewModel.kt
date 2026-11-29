package app.applier

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.applier.ai.*
import app.applier.data.DemoData
import app.applier.data.Snapshot
import app.applier.data.Store
import app.applier.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val profile: Profile = Profile(),
    val prefs: JobPreferences = JobPreferences(),
    val settings: AppSettings = AppSettings(),
    val answerBank: Map<String, String> = emptyMap(),
    val jobs: List<Job> = DemoData.jobs,
    val applications: List<ApplicationRecord> = emptyList(),
) {
    fun matchFor(job: Job) = JobMatcher.score(profile, prefs, job)
    val applied get() = applications.count { it.status == ApplicationStatus.APPLIED }
    val queued get() = applications.count { it.status == ApplicationStatus.QUEUED }
    val needsAttention get() = applications.count { it.status == ApplicationStatus.NEEDS_INPUT || it.status == ApplicationStatus.READY_TO_SUBMIT }
}

class AppViewModel(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    private val parser: ResumeParser = HeuristicResumeParser()
    val mapper: FieldMapper get() = if (_state.value.settings.llmApiKey.isBlank()) HeuristicFieldMapper() else LlmFieldMapper()

    private val _state = MutableStateFlow(store.load().let {
        UiState(it.profile, it.prefs, it.settings, it.answerBank, DemoData.jobs, it.applications)
    })
    val state: StateFlow<UiState> = _state.asStateFlow()

    private fun mutate(block: (UiState) -> UiState) {
        _state.update(block)
        _state.value.let { store.save(Snapshot(it.profile, it.prefs, it.settings, it.answerBank, it.applications)) }
    }

    fun importResume(text: String, fileName: String) = viewModelScope.launch {
        val parsed = parser.parse(text, fileName)
        mutate { it.copy(profile = parsed.copy(
            authorizedToWork = it.profile.authorizedToWork, needsSponsorship = it.profile.needsSponsorship,
            noticePeriod = it.profile.noticePeriod, expectedSalary = it.profile.expectedSalary)) }
    }
    fun loadSampleResume() = importResume(DemoData.sampleResume, "alex_morgan_resume.txt")
    fun updateProfile(p: Profile) = mutate { it.copy(profile = p) }
    fun updateSettings(s: AppSettings) = mutate { it.copy(settings = s) }
    fun updatePrefs(p: JobPreferences) = mutate { it.copy(prefs = p) }
    fun saveAnswer(question: String, answer: String) = mutate { it.copy(answerBank = it.answerBank + (question to answer)) }

    fun queue(job: Job) = mutate { s ->
        if (s.applications.any { it.job.id == job.id }) s
        else s.copy(applications = listOf(ApplicationRecord(job.id, job, ApplicationStatus.QUEUED, s.matchFor(job).score, updatedAt = System.currentTimeMillis())) + s.applications)
    }

    fun record(jobId: String, status: ApplicationStatus, answers: List<SentAnswer> = emptyList(), note: String = "") = mutate { s ->
        s.copy(applications = s.applications.map {
            if (it.job.id == jobId) it.copy(status = status, answers = answers.ifEmpty { it.answers }, note = note, updatedAt = System.currentTimeMillis()) else it
        })
    }
}
