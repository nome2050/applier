package app.applier.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.agent.*
import app.applier.model.*
import app.applier.ui.*
import app.applier.ui.theme.Ap
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class LogLine(val text: String, val tint: Color)

@SuppressLint("SetJavaScriptEnabled")
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentRunScreen(state: UiState, vm: AppViewModel, job: Job, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val helperJs = remember { ctx.assets.open("ap_agent.js").bufferedReader().use { it.readText() } }
    val log = remember { mutableStateListOf<LogLine>() }
    var result by remember { mutableStateOf<AgentResult?>(null) }
    var running by remember { mutableStateOf(false) }
    val answers = remember { mutableStateMapOf<String, String>() }
    var web by remember { mutableStateOf<WebView?>(null) }
    val listState = rememberLazyListState()
    LaunchedEffect(log.size) { if (log.isNotEmpty()) listState.animateScrollToItem(log.size - 1) }

    fun startAgent() {
        val wv = web ?: return
        val driver = WebViewFormDriver(wv, helperJs)
        val s = state.settings
        val agent = FormAgent(
            mapper = vm.mapper, driver = driver,
            resumeBytes = { state.profile.resumeText.toByteArray() },
            pause = { delay(if (job.url.startsWith("file:")) 500L else s.pacingSeconds * 1000L) },
        )
        running = true; result = null
        vm.record(job.id, ApplicationStatus.IN_PROGRESS)
        scope.launch {
            val r = agent.run(ApplicantContext(state.profile, state.answerBank, job), s.submitMode == SubmitMode.AUTO_SUBMIT) { e ->
                when (e) {
                    is AgentEvent.Page -> log += LogLine("Page ${e.step}: reading ${e.fieldCount} fields", Ap.TextDim)
                    is AgentEvent.Filled -> log += LogLine("✓ ${e.label}: ${e.value.take(40).replace("\n", " ")}", Ap.Green)
                    is AgentEvent.NeedsInput -> log += LogLine("? ${e.label}", Ap.Amber)
                    is AgentEvent.Info -> log += LogLine(e.text, Ap.Blue)
                }
            }
            result = r; running = false
            when (r) {
                is AgentResult.Submitted -> vm.record(job.id, ApplicationStatus.APPLIED, r.answers)
                is AgentResult.ReadyToSubmit -> vm.record(job.id, ApplicationStatus.READY_TO_SUBMIT, r.answers, "Review and submit")
                is AgentResult.NeedsInput -> vm.record(job.id, ApplicationStatus.NEEDS_INPUT, r.answers, "${r.fields.size} question(s) for you")
                is AgentResult.HandOff -> vm.record(job.id, ApplicationStatus.NEEDS_INPUT, r.answers, "${r.blocker.name.lowercase()} check — your turn")
                is AgentResult.Stuck -> vm.record(job.id, ApplicationStatus.FAILED, r.answers, r.reason)
            }
        }
    }

    Scaffold(
        containerColor = Ap.Black,
        topBar = {
            TopAppBar(
                title = { Column { Text(job.title, maxLines = 1); Text(job.company, style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim) } },
                navigationIcon = { IconButton(onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Ap.Black, titleContentColor = Ap.Text, navigationIconContentColor = Ap.Text),
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).padding(horizontal = 16.dp).fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().weight(1.1f).clip(Ap.CardShape).background(Ap.Card)) {
                AndroidView(factory = { c ->
                    WebView(c).apply {
                        setBackgroundColor(android.graphics.Color.BLACK)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        webViewClient = WebViewClient()
                        loadUrl(job.url)
                        web = this
                    }
                }, modifier = Modifier.fillMaxSize(), onRelease = { it.destroy() })
            }

            Column(Modifier.weight(1f)) {
                ApCard(Modifier.weight(1f, fill = true), shape = RoundedCornerShape(24.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Agent", style = MaterialTheme.typography.titleMedium, color = Ap.Text, modifier = Modifier.weight(1f))
                        if (running) CircularProgressIndicator(Modifier.size(18.dp), color = Ap.Blue, strokeWidth = 2.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(Modifier.weight(1f), state = listState) {
                        if (log.isEmpty()) item { Text("Ready. Applier will read each page, fill what it's confident about, and ask you about the rest.", color = Ap.TextDim, style = MaterialTheme.typography.bodyMedium) }
                        items(log) { Text(it.text, color = it.tint, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 2.dp)) }
                    }
                }
                Spacer(Modifier.height(10.dp))

                when (val r = result) {
                    null -> BigButton(if (running) "Working…" else "Start agent", { startAgent() }, enabled = !running && state.profile.isComplete)
                    is AgentResult.ReadyToSubmit -> {
                        Text("Everything is filled in. Check the page above, then submit.", color = Ap.TextDim, style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(8.dp))
                        BigButton("Submit application", {
                            val wv = web ?: return@BigButton
                            running = true
                            scope.launch {
                                val ok = WebViewFormDriver(wv, helperJs).submit()
                                running = false
                                if (ok) { vm.record(job.id, ApplicationStatus.APPLIED, r.answers); log += LogLine("✓ Submitted", Ap.Green); result = AgentResult.Submitted(r.answers) }
                                else log += LogLine("The site didn't confirm the submission.", Ap.Red)
                            }
                        }, container = Ap.Green)
                    }
                    is AgentResult.Submitted -> BigButton("Done — applied", onClose, container = Ap.Green)
                    is AgentResult.NeedsInput -> {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            r.fields.take(2).forEach { f ->
                                OutlinedTextField(
                                    answers[f.label].orEmpty(), { answers[f.label] = it }, label = { Text(f.label, maxLines = 1) },
                                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ap.Blue, unfocusedBorderColor = Ap.Stroke))
                            }
                            BigButton("Save answers & continue", {
                                r.fields.forEach { f -> answers[f.label]?.takeIf { it.isNotBlank() }?.let { vm.saveAnswer(f.label, it) } }
                                result = null; log += LogLine("Saved your answers — resuming", Ap.Blue)
                            }, enabled = r.fields.take(2).all { !answers[it.label].isNullOrBlank() })
                        }
                    }
                    is AgentResult.HandOff -> Text("A ${r.blocker.name.lowercase()} check needs you. Complete it in the page above, then start again.", color = Ap.Amber)
                    is AgentResult.Stuck -> Column {
                        Text(r.reason, color = Ap.Red); Spacer(Modifier.height(8.dp)); BigButton("Try again", { result = null })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}
