package app.applier.agent

import android.annotation.SuppressLint
import android.util.Base64
import android.webkit.WebView
import app.applier.model.FieldType
import app.applier.model.FormField
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.*
import kotlin.coroutines.resume

/** Drives a real page inside an in-app WebView through the injected `window.__ap` helper (see assets/ap_agent.js). */
@SuppressLint("SetJavaScriptEnabled")
class WebViewFormDriver(private val webView: WebView, private val helperJs: String) : FormDriver {
    private val json = Json { ignoreUnknownKeys = true }

    private suspend fun eval(script: String): String = suspendCancellableCoroutine { c ->
        webView.post {
            webView.evaluateJavascript(script) { raw -> if (c.isActive) c.resume(raw ?: "null") }
        }
    }

    /** Calls a helper function and unwraps the JSON string it returns. */
    private suspend fun call(expr: String): JsonElement {
        val raw = eval("(function(){ $helperJs ; return JSON.stringify($expr); })()")
        val inner = runCatching { json.decodeFromString<String>(raw) }.getOrDefault("null")
        return json.parseToJsonElement(inner)
    }

    private fun q(s: String) = Json.encodeToString(JsonPrimitive.serializer(), JsonPrimitive(s))

    override suspend fun blocker(): Blocker? =
        (call("__ap.blocker()") as? JsonPrimitive)?.contentOrNull?.let { runCatching { Blocker.valueOf(it) }.getOrNull() }

    override suspend fun readFields(): List<FormField> =
        call("__ap.readFields()").jsonArray.map { e ->
            val o = e.jsonObject
            FormField(
                id = o["id"]!!.jsonPrimitive.content,
                label = o["label"]?.jsonPrimitive?.content.orEmpty(),
                type = runCatching { FieldType.valueOf(o["type"]!!.jsonPrimitive.content) }.getOrDefault(FieldType.UNKNOWN),
                required = o["required"]?.jsonPrimitive?.booleanOrNull ?: false,
                options = o["options"]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty(),
                name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                placeholder = o["placeholder"]?.jsonPrimitive?.content.orEmpty(),
            )
        }

    override suspend fun fill(field: FormField, value: String) {
        call("__ap.fill(${q(field.id)}, ${q(value)})")
    }

    override suspend fun attachResume(field: FormField, fileName: String, bytes: ByteArray) {
        val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
        call("__ap.attachFile(${q(field.id)}, ${q(fileName)}, ${q(b64)})")
    }

    override suspend fun advance(): Advance =
        runCatching { Advance.valueOf((call("__ap.advance()") as JsonPrimitive).content) }.getOrDefault(Advance.STUCK)

    override suspend fun submit(): Boolean {
        val clicked = (call("__ap.submit()") as? JsonPrimitive)?.booleanOrNull ?: false
        if (!clicked) return false
        repeat(6) {                         // give the site a moment, then require a visible confirmation
            kotlinx.coroutines.delay(500)
            if ((call("__ap.confirmed()") as? JsonPrimitive)?.booleanOrNull == true) return true
        }
        return false
    }
}
