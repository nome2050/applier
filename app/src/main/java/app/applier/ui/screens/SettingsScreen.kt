package app.applier.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.applier.AppViewModel
import app.applier.UiState
import app.applier.model.SubmitMode
import app.applier.ui.*
import app.applier.ui.theme.Ap

@Composable
fun SettingsScreen(state: UiState, vm: AppViewModel, modifier: Modifier) {
    val s = state.settings
    var key by remember(s.llmApiKey) { mutableStateOf(s.llmApiKey) }
    ScreenScaffold("Settings", modifier = modifier) {
        item { SectionLabel("Applying") }
        item {
            GroupRow(0, 2, "Review before submitting", "You tap Submit on the final page", Icons.Rounded.FactCheck,
                trailing = { Switch(s.submitMode == SubmitMode.REVIEW_FIRST, { vm.updateSettings(s.copy(submitMode = if (it) SubmitMode.REVIEW_FIRST else SubmitMode.AUTO_SUBMIT)) }) })
        }
        item {
            Column(Modifier.padding(top = 1.dp)) {
                ApCard(shape = Ap.GroupBottom) {
                    Text("Daily limit: ${s.dailyCap} applications", color = Ap.Text, style = MaterialTheme.typography.titleMedium)
                    Slider(s.dailyCap.toFloat(), { vm.updateSettings(s.copy(dailyCap = it.toInt())) }, valueRange = 1f..40f,
                        colors = SliderDefaults.colors(thumbColor = Ap.Blue, activeTrackColor = Ap.Blue, inactiveTrackColor = Ap.CardHigh))
                    Text("Pause between pages: ${s.pacingSeconds}s", color = Ap.Text, style = MaterialTheme.typography.titleMedium)
                    Slider(s.pacingSeconds.toFloat(), { vm.updateSettings(s.copy(pacingSeconds = it.toInt())) }, valueRange = 5f..120f,
                        colors = SliderDefaults.colors(thumbColor = Ap.Blue, activeTrackColor = Ap.Blue, inactiveTrackColor = Ap.CardHigh))
                    Text("Steady, polite pacing keeps you a good citizen on every site.", style = MaterialTheme.typography.bodyMedium, color = Ap.TextDim)
                }
            }
        }
        item { SectionLabel("AI") }
        item {
            ApCard {
                Text("Provider", style = MaterialTheme.typography.titleMedium, color = Ap.Text)
                Text(if (key.isBlank()) "On-device rules — add an API key to enable the LLM" else "LLM enabled", color = Ap.TextDim, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    key, { key = it }, label = { Text("API key") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    shape = Ap.GroupTop.let { androidx.compose.foundation.shape.RoundedCornerShape(20.dp) },
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Ap.Blue, unfocusedBorderColor = Ap.Stroke),
                )
                Spacer(Modifier.height(12.dp))
                BigButton("Save key", { vm.updateSettings(s.copy(llmApiKey = key.trim())) }, enabled = key.trim() != s.llmApiKey)
            }
        }
        item { SectionLabel("About") }
        item {
            ApCard {
                Text("Applier 0.1.0", color = Ap.Text, style = MaterialTheme.typography.titleMedium)
                Text("Everything stays on your device. CAPTCHAs, logins and verification codes are always handed to you.",
                    color = Ap.TextDim, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
