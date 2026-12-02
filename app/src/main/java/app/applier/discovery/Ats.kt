package app.applier.discovery

/** Recognises which applicant-tracking system a URL belongs to and builds the hosted apply form URL. */
object Ats {
    private val gh = Regex("""(?:job-boards|boards)\.greenhouse\.io/(?:embed/job_app\?(?:[^"'\s]*&)?for=)?([A-Za-z0-9_-]+)(?:/jobs/(\d+))?""")
    private val lever = Regex("""jobs\.(?:eu\.)?lever\.co/([A-Za-z0-9_-]+)/([0-9a-f-]{36})""")
    private val ashby = Regex("""jobs\.ashbyhq\.com/([A-Za-z0-9._%-]+)/([0-9a-f-]{36})""")

    fun detect(url: String): String = when {
        "greenhouse.io" in url || "gh_jid=" in url -> "GREENHOUSE"
        "lever.co" in url -> "LEVER"
        "ashbyhq.com" in url -> "ASHBY"
        "myworkdayjobs.com" in url -> "WORKDAY"
        "smartrecruiters.com" in url -> "SMARTRECRUITERS"
        "linkedin.com" in url -> "LINKEDIN"
        "indeed." in url -> "INDEED"
        else -> "OTHER"
    }

    /**
     * The "embed" form URL renders the application at top level on greenhouse.io. The normal hosted URL
     * (job-boards.greenhouse.io/{board}/jobs/{id}) redirects to the company's own site for many boards (Stripe, Coinbase, ...),
     * where the form sits in a cross-origin iframe that cannot be driven.
     */
    fun greenhouseApplyUrl(board: String, jobId: String) = "https://job-boards.greenhouse.io/embed/job_app?for=$board&token=$jobId"
    fun leverApplyUrl(hostedUrl: String) = hostedUrl.trimEnd('/').removeSuffix("/apply").removeSuffix("/app") + "/apply"
    fun ashbyApplyUrl(jobUrl: String) = jobUrl.trimEnd('/').let { if (it.endsWith("/application")) it else "$it/application" }

    /**
     * Company career pages usually embed an ATS form (often in a cross-origin iframe the helper cannot enter).
     * Find the underlying hosted ATS URL in the page HTML so the agent can open the form directly instead.
     */
    fun resolveHostedApplyUrl(pageUrl: String, html: String): String? {
        ashby.find(html)?.let { return ashbyApplyUrl("https://jobs.ashbyhq.com/${it.groupValues[1]}/${it.groupValues[2]}") }
        lever.find(html)?.let { return leverApplyUrl("https://jobs.lever.co/${it.groupValues[1]}/${it.groupValues[2]}") }
        val jid = Regex("""[?&]gh_jid=(\d+)""").find(pageUrl)?.groupValues?.get(1)
            ?: Regex("""gh_jid=(\d+)""").find(html)?.groupValues?.get(1)
        val board = Regex("""greenhouse\.io/embed/job_app\?(?:[^"'\s]*&)?for=([A-Za-z0-9_-]+)""").find(html)?.groupValues?.get(1)
            ?: Regex("""(?:job-boards|boards)\.greenhouse\.io/([A-Za-z0-9_-]+)/jobs/""").find(html)?.groupValues?.get(1)
        if (jid != null && board != null) return greenhouseApplyUrl(board, jid)
        gh.find(html)?.let { m -> if (m.groupValues[2].isNotEmpty()) return greenhouseApplyUrl(m.groupValues[1], m.groupValues[2]) }
        return null
    }
}
