package app.applier.ai

import app.applier.model.Job
import app.applier.model.JobPreferences
import app.applier.model.Profile

data class MatchResult(val score: Int, val reasons: List<String>)

object JobMatcher {
    private fun tokens(s: String) = s.lowercase().split(Regex("[^a-z0-9+#.]+")).filter { it.length > 1 }.toSet()

    fun score(profile: Profile, prefs: JobPreferences, job: Job): MatchResult {
        val reasons = mutableListOf<String>()
        val text = tokens(job.title + " " + job.description)
        var score = 0.0

        // Skills overlap (max 55)
        val skills = profile.skills.map { it.lowercase() }.filter { it.isNotBlank() }
        if (skills.isNotEmpty()) {
            val hit = skills.filter { s -> s in text || tokens(s).all { it in text } }
            val ratio = (hit.size.coerceAtMost(8)).toDouble() / skills.size.coerceAtMost(8)
            score += 55.0 * ratio
            if (hit.isNotEmpty()) reasons += "Matches ${hit.size} of your skills: ${hit.take(4).joinToString()}"
        }

        // Title match (max 30)
        val titleTokens = tokens(job.title)
        val wanted = (prefs.titles + profile.currentTitle).filter { it.isNotBlank() }
        val bestTitle = wanted.maxOfOrNull { w ->
            val t = tokens(w); if (t.isEmpty()) 0.0 else t.intersect(titleTokens).size.toDouble() / t.size
        } ?: 0.0
        score += 30.0 * bestTitle
        if (bestTitle >= 0.6) reasons += "Title fits \"${wanted.first()}\""

        // Location (max 15)
        val loc = job.location.lowercase()
        val locOk = job.remote || prefs.locations.any { it.isNotBlank() && (loc.contains(it.lowercase()) || it.equals("remote", true) && job.remote) }
        if (locOk) { score += 15; reasons += if (job.remote) "Remote friendly" else "In your preferred location" }
        else if (prefs.remoteOnly) score -= 30

        return MatchResult(score.toInt().coerceIn(0, 100), reasons)
    }
}
