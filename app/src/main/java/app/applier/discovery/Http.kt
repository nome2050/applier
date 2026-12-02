package app.applier.discovery

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

fun interface HttpFetcher { suspend fun get(url: String): String }

class HttpException(val code: Int, url: String) : Exception("HTTP $code for $url")

/** Plain GET with an honest User-Agent, timeouts, and a small per-host delay so we never hammer a job board. */
class UrlFetcher(private val minGapMs: Long = 250) : HttpFetcher {
    private val lock = Mutex()
    private val last = HashMap<String, Long>()

    override suspend fun get(url: String): String {
        val host = URL(url).host
        lock.withLock {                       // serialise requests per host with a minimum gap
            val wait = (last[host] ?: 0L) + minGapMs - System.currentTimeMillis()
            if (wait > 0) delay(wait)
            last[host] = System.currentTimeMillis()
        }
        return withContext(Dispatchers.IO) {
            val c = URL(url).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "Applier/0.1 (personal job-search app)")
            c.setRequestProperty("Accept", "application/json,text/html;q=0.8")
            try {
                if (c.responseCode !in 200..299) throw HttpException(c.responseCode, url)
                c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            } finally { c.disconnect() }
        }
    }
}

/** In-memory TTL cache in front of any fetcher (job boards change slowly; this keeps traffic and battery low). */
class CachingFetcher(private val inner: HttpFetcher, private val ttlMs: Long = 30 * 60_000L, private val now: () -> Long = System::currentTimeMillis) : HttpFetcher {
    private val cache = HashMap<String, Pair<Long, String>>()
    override suspend fun get(url: String): String {
        cache[url]?.let { (t, body) -> if (now() - t < ttlMs) return body }
        return inner.get(url).also { cache[url] = now() to it }
    }
}
