package app.applier

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.applier.ai.*
import app.applier.data.DemoData
import app.applier.discovery.*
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
    val discovering: Boolean = false,
    val discoveryNote: String = "Sample jobs shown. Tap Search to load live listings.",
    val sourceStatuses: List<SourceStatus> = emptyList(),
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

    fun importResume(text: String, fileName: String, originalPath: String = "") = viewModelScope.launch {
        val parsed = parser.parse(text, fileName)
        mutate { it.copy(profile = parsed.copy(
            resumePath = originalPath,
            authorizedToWork = it.profile.authorizedToWork, needsSponsorship = it.profile.needsSponsorship,
            noticePeriod = it.profile.noticePeriod, expectedSalary = it.profile.expectedSalary,
            country = it.profile.country, declineSelfIdentification = it.profile.declineSelfIdentification)) }
    }
    fun loadSampleResume() {
        val f = java.io.File(getApplication<Application>().filesDir, "alex_morgan_resume.txt").apply { writeText(DemoData.sampleResume) }
        importResume(DemoData.sampleResume, f.name, f.absolutePath)
    }

    /** Bytes uploaded to application forms: the original file, never extracted text (falls back only if the copy is gone). */
    fun resumeBytes(): ByteArray = runCatching { java.io.File(_state.value.profile.resumePath).readBytes() }
        .getOrElse { _state.value.profile.resumeText.toByteArray() }

    // ---- Job discovery (public ATS job-board APIs; aggregators are opt-in link-outs) ----
    private val discovery = DiscoveryService(CachingFetcher(UrlFetcher()))

    fun discover(remoteOnly: Boolean = _state.value.prefs.remoteOnly) = viewModelScope.launch {
        if (_state.value.discovering) return@launch
        val prefs = _state.value.prefs.copy(remoteOnly = remoteOnly)
        mutate { it.copy(prefs = prefs, discovering = true, discoveryNote = "Searching ${Boards.seed.greenhouse.size + Boards.seed.lever.size + Boards.seed.ashby.size} company job boards…") }
        val result = runCatching { discovery.search(SearchQuery(prefs.titles, prefs.locations, prefs.remoteOnly)) }
        mutate { s ->
            result.fold(
                onSuccess = { r ->
                    val ok = r.statuses.count { it.ok }
                    s.copy(jobs = r.jobs.ifEmpty { s.jobs }, discovering = false, sourceStatuses = r.statuses,
                        discoveryNote = if (r.jobs.isEmpty()) "No matches on $ok boards. Try other role titles." else "${r.jobs.size} jobs from $ok of ${r.statuses.size} boards")
                },
                onFailure = { s.copy(discovering = false, discoveryNote = "Couldn't reach the job boards. Check your connection.") },
            )
        }
    }
    fun updateRoles(roles: List<String>) = mutate { it.copy(prefs = it.prefs.copy(titles = roles)) }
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
