package app.applier.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.model.Job
import app.applier.ui.*
import app.applier.ui.theme.Ap

@Composable
fun JobsScreen(state: UiState, vm: AppViewModel, modifier: Modifier, run: (Job) -> Unit) {
    var filter by remember { mutableStateOf("Best match") }
    val ranked = state.jobs.map { it to state.matchFor(it) }.let { l ->
        when (filter) {
            "Remote" -> l.filter { it.first.remote }
            "80+" -> l.filter { it.second.score >= 80 }
            else -> l
        }.sortedByDescending { it.second.score }
    }
    ScreenScaffold("Jobs", subtitle = "${ranked.size} matched to your resume", modifier = modifier) {
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf("Best match", "Remote", "80+").size) { i ->
                    val f = listOf("Best match", "Remote", "80+")[i]
                    FilterChip(
                        selected = filter == f, onClick = { filter = f }, label = { Text(f) },
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = Ap.Card, labelColor = Ap.TextDim,
                            selectedContainerColor = Ap.BlueSoft, selectedLabelColor = Ap.Blue),
                        border = null,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        items(ranked.size) { i ->
            val (job, m) = ranked[i]
            val queued = state.applications.any { it.job.id == job.id }
            Column(Modifier.padding(bottom = 12.dp)) {
                ApCard {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(job.title, style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                            Text("${job.company} · ${job.location}", style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                            if (job.salary.isNotBlank()) Text(job.salary, style = MaterialTheme.typography.bodyMedium, color = Ap.Green)
                        }
                        MatchRing(m.score)
                    }
                    if (m.reasons.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Text(m.reasons.first(), style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Pill(job.source, Ap.TextDim, Ap.CardHigh)
                        if (job.remote) Pill("Remote", Ap.Blue, Ap.BlueSoft)
                        Spacer(Modifier.weight(1f))
                        if (queued) Pill("In queue", Ap.Green, Ap.GreenSoft)
                        else SoftButton("Queue", { vm.queue(job) })
                        Button(
                            onClick = { vm.queue(job); run(job) }, enabled = state.profile.isComplete,
                            colors = ButtonDefaults.buttonColors(containerColor = Ap.Blue),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(50),
                            modifier = Modifier.height(48.dp),
                        ) { Text("Apply") }
                    }
                }
            }
        }
    }
}
