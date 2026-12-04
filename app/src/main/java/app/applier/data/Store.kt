package app.applier.data

import android.content.Context
import app.applier.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Bump [CURRENT_SCHEMA] only when a field changes meaning. Adding fields needs no bump:
 * every field has a default and unknown keys are ignored, so old data loads in new versions.
 */
const val CURRENT_SCHEMA = 1

@Serializable
data class Snapshot(
    val profile: Profile = Profile(),
    val prefs: JobPreferences = JobPreferences(),
    val settings: AppSettings = AppSettings(),
    val answerBank: Map<String, String> = emptyMap(),
    val applications: List<ApplicationRecord> = emptyList(),
    val schema: Int = CURRENT_SCHEMA,
)

/** Migrations applied in order when an older file is loaded. Add one entry per schema bump. */
internal val migrations: Map<Int, (Snapshot) -> Snapshot> = emptyMap()

/**
 * Tiny JSON-file persistence. Everything stays on the device, in app-private storage that survives
 * app updates. Writes are atomic (temp file then rename) and the last good copy is kept as `.bak`,
 * so a crash or a bad update cannot wipe the data. A file that cannot be read is never overwritten
 * blindly: it is moved aside to `.corrupt` first.
 */
class Store(context: Context) {
    private val file = File(context.filesDir, "applier.json")
    private val bak = File(context.filesDir, "applier.json.bak")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun load(): Snapshot {
        read(file)?.let { return migrate(it) }
        if (file.exists()) runCatching { file.copyTo(File(file.path + ".corrupt"), overwrite = true) }
        read(bak)?.let { return migrate(it) }
        return Snapshot()
    }

    fun save(s: Snapshot) {
        runCatching {
            val tmp = File(file.path + ".tmp")
            tmp.writeText(json.encodeToString(s.copy(schema = CURRENT_SCHEMA)))
            if (file.exists() && read(file) != null) file.copyTo(bak, overwrite = true)
            if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        }
    }

    private fun read(f: File): Snapshot? =
        if (!f.exists()) null else runCatching { json.decodeFromString<Snapshot>(f.readText()) }.getOrNull()

    private fun migrate(s: Snapshot): Snapshot {
        var cur = s
        while (cur.schema < CURRENT_SCHEMA) {
            val step = migrations[cur.schema] ?: break
            cur = step(cur).copy(schema = cur.schema + 1)
        }
        return cur
    }
}
