package app.applier.agent

import app.applier.model.FieldType
import app.applier.model.FormField
import kotlinx.coroutines.delay
import kotlinx.serialization.json.*

/**
 * Talks to `window.__ap` (assets/ap_agent.js) through any "evaluate this JavaScript" function.
 * Production: Android WebView.evaluateJavascript. Tests/simulations: headless Chromium over HTTP.
 * Both therefore exercise exactly the same parsing and widget handling.
 */
class JsBridgeDriver(
    private val evalRaw: suspend (String) -> String,
    private val helperJs: String,
    private val settle: suspend (Long) -> Unit = { delay(it) },
) : FormDriver {
    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun call(expr: String): JsonElement {
        val raw = evalRaw("(function(){ $helperJs ; return JSON.stringify($expr); })()")
        val inner = runCatching { json.decodeFromString<String>(raw) }.getOrDefault("null")
        return json.parseToJsonElement(inner)
    }
    private fun q(s: String) = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(s))
    private fun JsonElement.str() = (this as? JsonPrimitive)?.contentOrNull
    private fun JsonElement.bool() = (this as? JsonPrimitive)?.booleanOrNull ?: false

    override suspend fun blocker(): Blocker? =
        call("__ap.blocker()").str()?.let { runCatching { Blocker.valueOf(it) }.getOrNull() }

    override suspend fun readFields(): List<FormField> {
        // Single-page apps render late: give the page a moment before concluding there is no form.
        var arr = call("__ap.readFields()").jsonArray
        var tries = 0
        while (arr.isEmpty() && tries++ < 8) { settle(400); arr = call("__ap.readFields()").jsonArray }
        return arr.map { e ->
            val o = e.jsonObject
            var f = FormField(
                id = o["id"]!!.jsonPrimitive.content,
                label = o["label"]?.jsonPrimitive?.content.orEmpty(),
                type = runCatching { FieldType.valueOf(o["type"]!!.jsonPrimitive.content) }.getOrDefault(FieldType.UNKNOWN),
                required = o["required"]?.jsonPrimitive?.booleanOrNull ?: false,
                options = o["options"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                placeholder = o["placeholder"]?.jsonPrimitive?.content.orEmpty(),
            )
            if (f.type == FieldType.COMBOBOX) f = f.copy(options = comboOptions(f.id))
            f
        }
    }

    /** Custom dropdowns only render their options when opened: open, read, close. */
    private suspend fun comboOptions(id: String): List<String> {
        call("__ap.openCombo(${q(id)})"); settle(150)
        val opts = call("__ap.comboOptions(${q(id)})").jsonArray.map { it.jsonPrimitive.content }
        call("__ap.closeCombo(${q(id)})"); settle(60)
        return opts
    }

    override suspend fun fill(field: FormField, value: String) {
        if (field.type == FieldType.COMBOBOX) {
            call("__ap.openCombo(${q(field.id)})"); settle(150)
            if (!call("__ap.pickCombo(${q(field.id)}, ${q(value)})").bool()) typeAndPick(field.id, value)
            settle(100)
        } else call("__ap.fill(${q(field.id)}, ${q(value)})")
    }

    /** Autocomplete boxes (location, employer...): type, wait for suggestions, take the best match (e.g. "Austin" -> "Austin, TX, USA"). */
    private suspend fun typeAndPick(id: String, value: String) {
        val wanted = listOf(value, value.substringBefore(',').trim()).filter { it.isNotBlank() }.distinct()
        for (text in wanted) {
            call("__ap.typeCombo(${q(id)}, ${q(text)})")
            repeat(5) {
                settle(250)
                val opts = call("__ap.comboOptions(${q(id)})").jsonArray.map { it.jsonPrimitive.content }
                val hit = opts.firstOrNull { it.equals(text, true) } ?: opts.firstOrNull { it.startsWith(text, true) } ?: opts.firstOrNull { it.contains(text, true) }
                if (hit != null && call("__ap.pickCombo(${q(id)}, ${q(hit)})").bool()) return
            }
        }
        call("__ap.closeCombo(${q(id)})")
    }

    override suspend fun attachResume(field: FormField, fileName: String, bytes: ByteArray) {
        val b64 = java.util.Base64.getEncoder().encodeToString(bytes)
        call("__ap.attachFile(${q(field.id)}, ${q(fileName)}, ${q(b64)})")
    }

    override suspend fun advance(): Advance =
        runCatching { Advance.valueOf(call("__ap.advance()").str()!!) }.getOrDefault(Advance.STUCK)

    override suspend fun invalidFields(): List<String> =
        call("__ap.invalidFields()").jsonArray.map { it.jsonPrimitive.content }

    override suspend fun submit(): Boolean {
        if (!call("__ap.submit()").bool()) return false
        repeat(8) { settle(400); if (call("__ap.confirmed()").bool()) return true }
        return false
    }
}
