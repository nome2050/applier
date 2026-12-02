package app.applier.discovery

import app.applier.model.Job
import kotlinx.serialization.json.*
import java.time.Instant

private val json = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun JsonElement?.s(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonElement?.obj(): JsonObject? = this as? JsonObject
internal fun JsonElement?.list(): List<JsonElement> = (this as? JsonArray)?.toList().orEmpty()

internal fun htmlToText(html: String): String = html
    .replace(Regex("(?i)<br\\s*/?>|</p>|</li>|</h\\d>|</div>"), "\n").replace(Regex("<[^>]+>"), " ")
    .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&#39;", "'").replace("&rsquo;", "'")
    .lines().joinToString("\n") { it.trim().replace(Regex("\\s+"), " ") }.replace(Regex("\n{3,}"), "\n\n").trim()

/** Greenhouse content comes HTML-escaped inside JSON ("&lt;p&gt;"), so unescape once, then strip tags. */
internal fun greenhouseText(content: String) = htmlToText(
    content.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\""))

private fun isRemote(vararg parts: String) = parts.any { Regex("\\bremote\\b|work from home|anywhere", RegexOption.IGNORE_CASE).containsMatchIn(it) }
private fun epoch(iso: String) = runCatching { Instant.parse(iso).toEpochMilli() }.getOrElse {
    runCatching { java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrDefault(0L) }

object GreenhouseParser {
    /** https://boards-api.greenhouse.io/v1/boards/{board}/jobs  (optionally ?content=true) */
    fun parseList(board: String, body: String): List<Job> = json.parseToJsonElement(body).obj()?.get("jobs").list().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val id = o["id"].s().ifBlank { return@mapNotNull null }
        val loc = o["location"].obj()?.get("name").s()
        val title = o["title"].s()
        Job(
            id = "gh:$board:$id", title = title, company = o["company_name"].s().ifBlank { board }, location = loc,
            url = o["absolute_url"].s(), description = greenhouseText(o["content"].s()), source = "Greenhouse",
            remote = isRemote(loc, title), applyUrl = Ats.greenhouseApplyUrl(board, id), ats = "GREENHOUSE", board = board,
            postedAt = epoch(o["first_published"].s().ifBlank { o["updated_at"].s() }),
        )
    }
    /** https://boards-api.greenhouse.io/v1/boards/{board}/jobs/{id}  — has the full description */
    fun parseDetail(board: String, body: String): Job? = parseList(board, """{"jobs":[$body]}""").firstOrNull()
}

object LeverParser {
    /** https://api.lever.co/v0/postings/{company}?mode=json */
    fun parse(company: String, body: String): List<Job> = (json.parseToJsonElement(body) as? JsonArray).orEmpty().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val id = o["id"].s().ifBlank { return@mapNotNull null }
        val cats = o["categories"].obj()
        val loc = cats?.get("location").s().ifBlank { o["country"].s() }
        val hosted = o["hostedUrl"].s()
        val desc = o["descriptionPlain"].s().ifBlank { htmlToText(o["description"].s()) } + "\n" +
            o["lists"].list().joinToString("\n") { l -> l.obj()?.get("text").s() + ": " + htmlToText(l.obj()?.get("content").s()) }
        Job(
            id = "lever:$company:$id", title = o["text"].s(), company = company.replaceFirstChar { it.uppercase() }, location = loc,
            url = hosted, description = desc.trim(), source = "Lever",
            remote = o["workplaceType"].s() == "remote" || isRemote(loc), applyUrl = Ats.leverApplyUrl(hosted), ats = "LEVER", board = company,
            postedAt = o["createdAt"].s().toLongOrNull() ?: 0L,
        )
    }
}

object AshbyParser {
    /** https://api.ashbyhq.com/posting-api/job-board/{name}?includeCompensation=true */
    fun parse(board: String, body: String): List<Job> = json.parseToJsonElement(body).obj()?.get("jobs").list().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        if (o["isListed"].s() == "false") return@mapNotNull null
        val id = o["id"].s().ifBlank { return@mapNotNull null }
        val loc = o["location"].s()
        val jobUrl = o["jobUrl"].s()
        Job(
            id = "ashby:$board:$id", title = o["title"].s(), company = board.replaceFirstChar { it.uppercase() }, location = loc,
            url = jobUrl, description = o["descriptionPlain"].s().ifBlank { htmlToText(o["descriptionHtml"].s()) }, source = "Ashby",
            remote = o["isRemote"].s() == "true" || isRemote(loc), salary = o["compensation"].obj()?.get("compensationTierSummary").s(),
            applyUrl = o["applyUrl"].s().ifBlank { Ats.ashbyApplyUrl(jobUrl) }, ats = "ASHBY", board = board,
            postedAt = epoch(o["publishedAt"].s()),
        )
    }
}

/** Aggregators: discovery only. Their terms ask for attribution and link-back, and the real form lives elsewhere. */
object RemotiveParser {
    fun parse(body: String): List<Job> = json.parseToJsonElement(body).obj()?.get("jobs").list().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val id = o["id"].s().ifBlank { return@mapNotNull null }
        Job(
            id = "remotive:$id", title = o["title"].s(), company = o["company_name"].s(), location = o["candidate_required_location"].s().ifBlank { "Remote" },
            url = o["url"].s(), description = htmlToText(o["description"].s()), source = "Remotive", remote = true, salary = o["salary"].s(),
            applyUrl = "", ats = "OTHER", postedAt = epoch(o["publication_date"].s().let { if (it.endsWith("Z")) it else it + "Z" }),
        )
    }
}

object ArbeitnowParser {
    fun parse(body: String): List<Job> = json.parseToJsonElement(body).obj()?.get("data").list().mapNotNull { e ->
        val o = e.obj() ?: return@mapNotNull null
        val slug = o["slug"].s().ifBlank { return@mapNotNull null }
        Job(
            id = "arbeitnow:$slug", title = o["title"].s(), company = o["company_name"].s(), location = o["location"].s(),
            url = o["url"].s(), description = htmlToText(o["description"].s()), source = "Arbeitnow", remote = o["remote"].s() == "true",
            applyUrl = "", ats = "OTHER", postedAt = (o["created_at"].s().toLongOrNull() ?: 0L) * 1000,
        )
    }
}

/** Any career page: schema.org JobPosting JSON-LD (what Google for Jobs reads). Works for custom company sites. */
object JsonLdJobPosting {
    private val rx = Regex("""<script[^>]*type=["']application/ld\+json["'][^>]*>(.*?)</script>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))

    fun parse(pageUrl: String, html: String): List<Job> = rx.findAll(html).flatMap { m ->
        val root = runCatching { json.parseToJsonElement(m.groupValues[1].trim()) }.getOrNull() ?: return@flatMap emptySequence()
        flatten(root).asSequence()
    }.filter { it["@type"].let { t -> t.s() == "JobPosting" || t.list().any { x -> x.s() == "JobPosting" } } }.mapIndexed { i, o ->
        val org = o["hiringOrganization"].let { it.obj()?.get("name").s().ifBlank { it.s() } }
        val loc = o["jobLocation"].let { l -> (l.list().firstOrNull() ?: l).obj()?.get("address").obj() }
        val place = listOfNotNull(loc?.get("addressLocality").s().ifBlank { null }, loc?.get("addressRegion").s().ifBlank { null }, loc?.get("addressCountry").let { c -> c.obj()?.get("name").s().ifBlank { c.s() } }.ifBlank { null }).joinToString(", ")
        val remote = o["jobLocationType"].s().equals("TELECOMMUTE", true) || isRemote(place)
        val sal = o["baseSalary"].obj()?.get("value").obj()
        val url = o["url"].s().ifBlank { pageUrl }
        Job(
            id = "ld:" + (o["identifier"].obj()?.get("value").s().ifBlank { url.hashCode().toString() + "_$i" }),
            title = o["title"].s(), company = org, location = place.ifBlank { if (remote) "Remote" else "" }, url = url,
            description = htmlToText(o["description"].s()), source = "Career page", remote = remote,
            salary = if (sal != null) "${sal["minValue"].s()}–${sal["maxValue"].s()} ${o["baseSalary"].obj()?.get("currency").s()}".trim() else "",
            applyUrl = Ats.resolveHostedApplyUrl(pageUrl, html).orEmpty(), ats = Ats.detect(Ats.resolveHostedApplyUrl(pageUrl, html) ?: url),
            postedAt = epoch(o["datePosted"].s().let { if (it.length == 10) it + "T00:00:00Z" else it }),
        )
    }.toList()

    private fun flatten(e: JsonElement): List<JsonObject> = when (e) {
        is JsonArray -> e.flatMap { flatten(it) }
        is JsonObject -> if (e["@graph"] != null) flatten(e["@graph"]!!) else listOf(e)
        else -> emptyList()
    }
}
