package app.applier.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.applier.UiState
import app.applier.model.*
import app.applier.ui.*
import app.applier.ui.theme.Ap

@Composable
fun ApplicationsScreen(state: UiState, modifier: Modifier, run: (ApplicationRecord) -> Unit) {
    ScreenScaffold("Applications", subtitle = "${state.applications.size} tracked", modifier = modifier) {
        if (state.applications.isEmpty()) item {
            ApCard {
                Icon(Icons.Rounded.Inbox, null, tint = Ap.TextDim, modifier = Modifier.size(36.dp))
                Spacer(Modifier.height(8.dp))
                Text("Nothing here yet", style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                Text("Queue a job and every answer Applier sends is saved here, so you always know exactly what was submitted.",
                    style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
            }
        }
        val groups = listOf(
            "Needs you" to listOf(ApplicationStatus.NEEDS_INPUT, ApplicationStatus.READY_TO_SUBMIT),
            "In queue" to listOf(ApplicationStatus.QUEUED, ApplicationStatus.IN_PROGRESS),
            "Applied" to listOf(ApplicationStatus.APPLIED),
            "Other" to listOf(ApplicationStatus.FAILED, ApplicationStatus.SKIPPED),
        )
        groups.forEach { (title, statuses) ->
            val rows = state.applications.filter { it.status in statuses }
            if (rows.isNotEmpty()) {
                item { SectionLabel(title) }
                items(rows.size) { i ->
                    val a = rows[i]
                    GroupRow(i, rows.size, a.job.title,
                        "${a.job.company} · ${a.answers.size} answers sent".takeIf { a.answers.isNotEmpty() } ?: "${a.job.company} · ${a.job.location}",
                        trailing = { StatusPill(a.status) }, onClick = { run(a) })
                }
            }
        }
    }
}
