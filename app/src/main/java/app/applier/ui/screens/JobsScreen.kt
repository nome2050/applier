package app.applier.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.model.ApplyTier
import app.applier.model.Job
import app.applier.ui.*
import app.applier.ui.theme.Ap

@Composable
fun JobsScreen(state: UiState, vm: AppViewModel, modifier: Modifier, run: (Job) -> Unit) {
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf("Best match") }
    var roles by remember(state.prefs.titles) { mutableStateOf(state.prefs.titles.joinToString(", ")) }
    val ranked = state.jobs.map { it to state.matchFor(it) }.let { l ->
        when (filter) {
            "Auto-apply" -> l.filter { it.first.tier == ApplyTier.DIRECT }
            "Remote" -> l.filter { it.first.remote }
            "80+" -> l.filter { it.second.score >= 80 }
            else -> l
        }.sortedByDescending { it.second.score }
    }
    ScreenScaffold("Jobs", subtitle = state.discoveryNote, modifier = modifier) {
        item {
            ApCard {
                OutlinedTextField(
                    roles, { roles = it }, label = { Text("Roles you want (comma separated)") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ap.Blue, unfocusedBorderColor = Ap.Stroke),
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Remote only", color = Ap.Text, modifier = Modifier.weight(1f))
                    Switch(state.prefs.remoteOnly, { vm.updatePrefs(state.prefs.copy(remoteOnly = it)) })
                }
                Spacer(Modifier.height(12.dp))
                BigButton(
                    if (state.discovering) "Searching…" else "Search company job boards",
                    { vm.updateRoles(roles.split(',').map { it.trim() }.filter { it.isNotEmpty() }); vm.discover() },
                    enabled = !state.discovering,
                )
                val failed = state.sourceStatuses.count { !it.ok }
                if (failed > 0) Text("$failed board(s) didn't respond; the rest loaded.", color = Ap.Amber, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            }
            Spacer(Modifier.height(12.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val chips = listOf("Best match", "Auto-apply", "Remote", "80+")
                items(chips.size) { i ->
                    val f = chips[i]
                    FilterChip(
                        selected = filter == f, onClick = { filter = f }, label = { Text(f) }, shape = RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(containerColor = Ap.Card, labelColor = Ap.TextDim, selectedContainerColor = Ap.BlueSoft, selectedLabelColor = Ap.Blue),
                        border = null,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        items(ranked.size, key = { ranked[it].first.id }) { i ->
            val (job, m) = ranked[i]
            val queued = state.applications.any { it.job.id == job.id }
            Column(Modifier.padding(bottom = 12.dp)) {
                ApCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                            Text("${job.company} · ${job.location.take(40)}", style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                            if (job.salary.isNotBlank()) Text(job.salary, style = MaterialTheme.typography.bodyMedium, color = Ap.Green)
                        }
                        MatchRing(m.score)
                    }
                    if (m.reasons.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(m.reasons.first(), style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                    Spacer(Modifier.height(14.dp))
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill(job.source, Ap.TextDim, Ap.CardHigh)
                        when (job.tier) {
                            ApplyTier.DIRECT -> Pill(job.tier.label, Ap.Green, Ap.GreenSoft)
                            ApplyTier.ASSISTED -> Pill(job.tier.label, Ap.Amber, Ap.AmberSoft)
                            ApplyTier.EXTERNAL -> {}
                        }
                        if (job.remote) Pill("Remote", Ap.Blue, Ap.BlueSoft)
                        if (queued) Pill("In queue", Ap.Green, Ap.GreenSoft)
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                        if (job.tier == ApplyTier.EXTERNAL) {
                            SoftButton("Open", { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(job.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) })
                        } else {
                            if (!queued) SoftButton("Queue", { vm.queue(job) })
                            Button(
                                onClick = { vm.queue(job); run(job) }, enabled = state.profile.isComplete,
                                colors = ButtonDefaults.buttonColors(containerColor = Ap.Blue), shape = RoundedCornerShape(50), modifier = Modifier.height(48.dp),
                            ) { Text("Apply") }
                        }
                    }
                }
            }
        }
    }
}
