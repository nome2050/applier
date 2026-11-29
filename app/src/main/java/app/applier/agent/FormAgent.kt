package app.applier.agent

import app.applier.ai.FieldMapper
import app.applier.model.*
import kotlinx.coroutines.delay

enum class Advance { NEXT, REVIEW, SUBMITTED, STUCK, INVALID }
enum class Blocker { CAPTCHA, LOGIN, VERIFICATION }

/** Abstraction over "a page with a form". Implemented by [WebViewFormDriver] and by test fakes. */
interface FormDriver {
    suspend fun blocker(): Blocker?
    suspend fun readFields(): List<FormField>
    suspend fun fill(field: FormField, value: String)
    suspend fun attachResume(field: FormField, fileName: String, bytes: ByteArray)
    suspend fun advance(): Advance
    suspend fun submit(): Boolean
}

sealed interface AgentEvent {
    data class Info(val text: String) : AgentEvent
    data class Filled(val label: String, val value: String, val source: AnswerSource) : AgentEvent
    data class NeedsInput(val label: String) : AgentEvent
    data class Page(val step: Int, val fieldCount: Int) : AgentEvent
}

sealed interface AgentResult {
    /** Reached the final page with everything filled. Waiting for the user (or auto-submit). */
    data class ReadyToSubmit(val answers: List<SentAnswer>) : AgentResult
    data class Submitted(val answers: List<SentAnswer>) : AgentResult
    /** Questions the agent was not confident to answer on its own. */
    data class NeedsInput(val fields: List<FormField>, val answers: List<SentAnswer>) : AgentResult
    /** CAPTCHA / login / verification: handed back to the human. The agent never bypasses these. */
    data class HandOff(val blocker: Blocker, val answers: List<SentAnswer>) : AgentResult
    data class Stuck(val reason: String, val answers: List<SentAnswer>) : AgentResult
}

class FormAgent(
    private val mapper: FieldMapper,
    private val driver: FormDriver,
    private val resumeBytes: () -> ByteArray = { ByteArray(0) },
    private val confidenceThreshold: Float = 0.7f,
    private val maxSteps: Int = 12,
    /** Courtesy pause between pages so we never hammer a site. */
    private val pause: suspend () -> Unit = { delay(600) },
) {
    suspend fun run(
        ctx: ApplicantContext,
        autoSubmit: Boolean,
        onEvent: (AgentEvent) -> Unit = {},
    ): AgentResult {
        val sent = mutableListOf<SentAnswer>()
        val pending = mutableListOf<FormField>()

        repeat(maxSteps) { step ->
            driver.blocker()?.let { onEvent(AgentEvent.Info("Hand-off needed: $it")); return AgentResult.HandOff(it, sent) }

            val fields = driver.readFields()
            onEvent(AgentEvent.Page(step + 1, fields.size))
            val answers = mapper.map(fields, ctx).associateBy { it.fieldId }

            for (f in fields) {
                val a = answers[f.id]
                val v = a?.value
                if (a != null && v != null && a.confidence >= confidenceThreshold) {
                    if (f.type == FieldType.FILE) {
                        driver.attachResume(f, ctx.profile.resumeFileName, resumeBytes())
                    } else {
                        driver.fill(f, v)
                    }
                    sent += SentAnswer(f.label, v, a.source.name)
                    onEvent(AgentEvent.Filled(f.label, v, a.source))
                } else if (f.required) {
                    pending += f
                    onEvent(AgentEvent.NeedsInput(f.label))
                }
            }
            if (pending.isNotEmpty()) return AgentResult.NeedsInput(pending.toList(), sent)

            pause()
            when (driver.advance()) {
                Advance.NEXT -> onEvent(AgentEvent.Info("Next page"))
                Advance.REVIEW -> {
                    if (!autoSubmit) return AgentResult.ReadyToSubmit(sent)
                    return if (driver.submit()) AgentResult.Submitted(sent)
                    else AgentResult.Stuck("Submit was not confirmed by the site", sent)
                }
                Advance.SUBMITTED -> return AgentResult.Submitted(sent)
                Advance.INVALID -> return AgentResult.Stuck("The form rejected one or more answers", sent)
                Advance.STUCK -> return AgentResult.Stuck("Couldn't find a way to continue", sent)
            }
        }
        return AgentResult.Stuck("Too many steps", sent)
    }
}
