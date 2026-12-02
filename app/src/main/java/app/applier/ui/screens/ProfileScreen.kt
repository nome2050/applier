package app.applier.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.data.ResumeReader
import app.applier.ui.*
import app.applier.ui.theme.Ap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ProfileScreen(state: UiState, vm: AppViewModel, modifier: Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
            } ?: "resume"
            val text = withContext(Dispatchers.IO) { ResumeReader.read(ctx, uri, name) }
            if (text.isNullOrBlank()) error = "Couldn't read text from $name yet. TXT, MD and DOCX work now; PDF arrives with the AI parser."
            else {
                error = null
                val path = withContext(Dispatchers.IO) { ResumeReader.copyOriginal(ctx, uri, name) }
                vm.importResume(text, name, path)
            }
        }
    }
    val p = state.profile
    ScreenScaffold("Profile", subtitle = p.headline.ifBlank { "Your resume powers every application" }, modifier = modifier) {
        item {
            ApCard {
                Row {
                    Icon(Icons.Rounded.Description, null, tint = Ap.Blue, modifier = Modifier.size(32.dp))
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(p.resumeFileName.ifBlank { "No resume yet" }, style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                        Text(if (p.resumeFileName.isBlank()) "TXT, MD or DOCX for now" else "${p.skills.size} skills · ${p.yearsExperience} yrs experience read",
                            style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                    }
                }
                Spacer(Modifier.height(16.dp))
                BigButton(if (p.resumeFileName.isBlank()) "Upload resume" else "Replace resume", {
                    picker.launch(arrayOf("text/plain", "text/markdown", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "application/pdf"))
                })
                Spacer(Modifier.height(8.dp))
                SoftButton("Try with a sample resume", { vm.loadSampleResume() }, Modifier.fillMaxWidth())
                error?.let { Text(it, color = Ap.Amber, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp)) }
            }
        }
        if (p.fullName.isNotBlank()) {
            item { SectionLabel("What Applier will use") }
            val rows = listOf(
                Triple("Name", p.fullName, Icons.Rounded.Badge),
                Triple("Email", p.email, Icons.Rounded.Mail),
                Triple("Phone", p.phone.ifBlank { "Not found" }, Icons.Rounded.Call),
                Triple("Location", p.location.ifBlank { "Not found" }, Icons.Rounded.Place),
                Triple("Current role", listOf(p.currentTitle, p.currentCompany).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Not found" }, Icons.Rounded.Work),
                Triple("LinkedIn", p.linkedinUrl.ifBlank { "Not found" }, Icons.Rounded.Link),
            )
            items(rows.size) { i -> GroupRow(i, rows.size, rows[i].second, rows[i].first, rows[i].third) }
            item { SectionLabel("Skills") }
            item {
                ApCard {
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        p.skills.forEach { Pill(it, Ap.Blue, Ap.BlueSoft) }
                    }
                }
            }
            item { SectionLabel("Screening answers") }
            item {
                ApCard {
                    Text("Work authorization: ${if (p.authorizedToWork) "Authorized" else "Not authorized"}", color = Ap.Text)
                    Text("Needs sponsorship: ${if (p.needsSponsorship) "Yes" else "No"}", color = Ap.Text)
                    Text("${state.answerBank.size} saved answers. Questions Applier can't answer are asked once, then remembered.",
                        style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}
