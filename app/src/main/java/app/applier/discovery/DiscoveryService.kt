package app.applier.discovery

import app.applier.model.Job
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

data class Boards(
    val greenhouse: List<String> = emptyList(),
    val lever: List<String> = emptyList(),
    val ashby: List<String> = emptyList(),
    val remotive: Boolean = false,       // aggregators are opt-in: link-out only
    val arbeitnow: Boolean = false,
) {
    companion object {
        /** Company boards verified to respond with live postings. Users can add their own in Settings. */
        val seed = Boards(
            greenhouse = listOf("anthropic", "stripe", "airbnb", "figma", "databricks", "cloudflare", "discord", "robinhood", "coinbase", "reddit", "dropbox", "pinterest", "datadog", "gitlab", "mongodb", "elastic"),
            lever = listOf("spotify", "palantir", "zoox", "voleon", "gopuff", "weride", "hive"),
            ashby = listOf("ashby", "notion", "ramp", "linear", "openai"),
        )
    }
}

data class SearchQuery(val titles: List<String>, val locations: List<String> = emptyList(), val remoteOnly: Boolean = false, val maxPerBoard: Int = 40)

data class SourceStatus(val source: String, val ok: Boolean, val found: Int, val error: String = "")
data class DiscoveryResult(val jobs: List<Job>, val statuses: List<SourceStatus>)

object TitleMatch {
    private val generic = setOf("engineer", "developer", "senior", "staff", "lead", "manager", "software", "sr", "jr", "principal", "junior", "associate", "i", "ii", "iii", "the", "a", "of")
    private fun tokens(s: String) = s.lowercase().split(Regex("[^a-z0-9+#.]+")).filter { it.isNotBlank() }

    /** A job matches when it contains the distinctive words of any wanted title ("android" for "Android Developer"). */
    fun matches(jobTitle: String, wanted: List<String>): Boolean {
        if (wanted.isEmpty()) return true
        val jt = tokens(jobTitle).toSet()
        return wanted.any { w ->
            val t = tokens(w); val key = t.filter { it !in generic }
            if (key.isNotEmpty()) key.all { it in jt || it.trimEnd('s') in jt } else t.all { it in jt }
        }
    }
}

class DiscoveryService(private val http: HttpFetcher, private val concurrency: Int = 4) {

    suspend fun search(query: SearchQuery, boards: Boards = Boards.seed): DiscoveryResult = coroutineScope {
        val gate = Semaphore(concurrency)
        val statuses = mutableListOf<SourceStatus>()
        val jobs = mutableListOf<Job>()
        val lock = Any()

        suspend fun <T> source(name: String, block: suspend () -> List<Job>) = gate.withPermit {
            runCatching { block() }
                .onSuccess { r -> synchronized(lock) { jobs += r; statuses += SourceStatus(name, true, r.size) } }
                .onFailure { e -> synchronized(lock) { statuses += SourceStatus(name, false, 0, e.message.orEmpty().take(80)) } }
        }

        val tasks = buildList {
            boards.greenhouse.forEach { b -> add(async { source<Unit>("Greenhouse/$b") { greenhouse(b, query) } }) }
            boards.lever.forEach { b -> add(async { source<Unit>("Lever/$b") { filter(LeverParser.parse(b, http.get("https://api.lever.co/v0/postings/$b?mode=json")), query) } }) }
            boards.ashby.forEach { b -> add(async { source<Unit>("Ashby/$b") { filter(AshbyParser.parse(b, http.get("https://api.ashbyhq.com/posting-api/job-board/$b?includeCompensation=true")), query) } }) }
            if (boards.remotive) add(async { source<Unit>("Remotive") { filter(RemotiveParser.parse(http.get("https://remotive.com/api/remote-jobs?category=software-dev&limit=50")), query) } })
            if (boards.arbeitnow) add(async { source<Unit>("Arbeitnow") { filter(ArbeitnowParser.parse(http.get("https://www.arbeitnow.com/api/job-board-api")), query) } })
        }
        tasks.awaitAll()
        DiscoveryResult(dedupe(jobs).sortedByDescending { it.postedAt }, statuses.sortedBy { it.source })
    }

    /** Greenhouse list has no description: list first (small), filter by title, then fetch details for the survivors only. */
    private suspend fun greenhouse(board: String, q: SearchQuery): List<Job> = coroutineScope {
        val listed = filter(GreenhouseParser.parseList(board, http.get("https://boards-api.greenhouse.io/v1/boards/$board/jobs")), q)
            .sortedByDescending { it.postedAt }.take(q.maxPerBoard)
        listed.map { j ->
            async {
                runCatching { GreenhouseParser.parseDetail(board, http.get("https://boards-api.greenhouse.io/v1/boards/$board/jobs/${j.id.substringAfterLast(':')}")) }
                    .getOrNull()?.let { d -> j.copy(description = d.description) } ?: j     // keep the listing's identity, take the text only
            }
        }.awaitAll()
    }

    fun filter(jobs: List<Job>, q: SearchQuery): List<Job> = jobs.filter { j ->
        TitleMatch.matches(j.title, q.titles) &&
            (!q.remoteOnly || j.remote) &&
            (q.locations.isEmpty() || j.remote && q.locations.any { it.equals("remote", true) } ||
                q.locations.any { l -> l.isNotBlank() && !l.equals("remote", true) && j.location.contains(l, true) })
    }

    fun dedupe(jobs: List<Job>): List<Job> {
        fun key(j: Job) = (j.company + "|" + j.title + "|" + j.location).lowercase().replace(Regex("\\s+"), " ")
        return jobs.distinctBy { it.url.substringBefore('?').ifBlank { it.id } }.distinctBy(::key)
    }
}
