package app.applier.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.model.*
import app.applier.ui.*
import app.applier.ui.theme.Ap

@Composable
fun HomeScreen(
    state: UiState, vm: AppViewModel, modifier: Modifier,
    goJobs: () -> Unit, goProfile: () -> Unit, run: (Job) -> Unit,
) {
    val p = state.profile
    val ready = p.isComplete
    ScreenScaffold(
        title = if (p.fullName.isBlank()) "Applier" else "Hi, ${p.firstName}",
        subtitle = if (ready) "Your search at a glance" else "Add your resume to get started",
        modifier = modifier,
    ) {
        if (!ready) item {
            ApCard(color = Ap.BlueSoft, onClick = goProfile) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.UploadFile, null, tint = Ap.Blue, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Upload your resume", style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                        Text("One resume is all it takes. Applier reads it and fills every application for you.",
                            style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }

        item {
            ApCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Auto-apply", style = MaterialTheme.typography.titleLarge, color = Ap.Text)
                        Text(
                            if (state.settings.autoApplyEnabled) "Working through your queue at a steady pace"
                            else "Paused — nothing is sent while off",
                            style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                    Switch(
                        checked = state.settings.autoApplyEnabled && ready,
                        enabled = ready,
                        onCheckedChange = { vm.updateSettings(state.settings.copy(autoApplyEnabled = it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = Ap.Blue, uncheckedTrackColor = Ap.CardHigh, uncheckedBorderColor = Ap.Stroke),
                    )
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Pill(if (state.settings.submitMode == SubmitMode.REVIEW_FIRST) "Review before submit" else "Auto-submit", Ap.Blue, Ap.BlueSoft)
                    Pill("Max ${state.settings.dailyCap}/day", Ap.TextDim, Ap.CardHigh)
                }
            }
        }

        item {
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatTile("${state.applied}", "Applied", Ap.Green, Modifier.weight(1f))
                StatTile("${state.queued}", "In queue", Ap.Blue, Modifier.weight(1f))
                StatTile("${state.needsAttention}", "Need you", Ap.Amber, Modifier.weight(1f))
            }
        }

        val attention = state.applications.filter { it.status == ApplicationStatus.NEEDS_INPUT || it.status == ApplicationStatus.READY_TO_SUBMIT }
        if (attention.isNotEmpty()) {
            item { SectionLabel("Needs your attention") }
            items(attention.size) { i ->
                val a = attention[i]
                GroupRow(i, attention.size, a.job.title, "${a.job.company} · ${a.note.ifBlank { "Tap to continue" }}",
                    Icons.Rounded.PriorityHigh, Ap.Amber, trailing = { StatusPill(a.status) }, onClick = { run(a.job) })
            }
        }

        val top = state.jobs.map { it to state.matchFor(it) }.sortedByDescending { it.second.score }.take(3)
        item { SectionLabel("Best matches today") }
        items(top.size) { i ->
            val (job, m) = top[i]
            GroupRow(i, top.size, job.title, "${job.company} · ${job.location}", trailing = { MatchRing(m.score, 44) }, onClick = { run(job) })
        }
        item {
            Spacer(Modifier.height(12.dp))
            SoftButton("See all jobs", goJobs, Modifier.fillMaxWidth())
        }
    }
}
