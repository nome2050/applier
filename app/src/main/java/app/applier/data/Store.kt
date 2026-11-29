package app.applier.data

import android.content.Context
import app.applier.model.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class Snapshot(
    val profile: Profile = Profile(),
    val prefs: JobPreferences = JobPreferences(),
    val settings: AppSettings = AppSettings(),
    val answerBank: Map<String, String> = emptyMap(),
    val applications: List<ApplicationRecord> = emptyList(),
)

/** Tiny JSON-file persistence. Everything stays on the device. */
class Store(context: Context) {
    private val file = File(context.filesDir, "applier.json")
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true; encodeDefaults = true }

    fun load(): Snapshot = runCatching { json.decodeFromString<Snapshot>(file.readText()) }.getOrDefault(Snapshot())
    fun save(s: Snapshot) { runCatching { file.writeText(json.encodeToString(s)) } }
}
