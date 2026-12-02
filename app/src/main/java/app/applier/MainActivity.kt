package app.applier

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.BackHandler
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.activity.SystemBarStyle
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.applier.model.Job
import app.applier.ui.screens.*
import app.applier.ui.theme.Ap
import app.applier.ui.theme.ApplierTheme

enum class Tab(val label: String, val on: ImageVector, val off: ImageVector) {
    Home("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    Jobs("Jobs", Icons.Rounded.WorkOutline, Icons.Outlined.WorkOutline),
    Applications("Applications", Icons.Rounded.Checklist, Icons.Outlined.Checklist),
    Profile("Profile", Icons.Rounded.Person, Icons.Outlined.Person),
    Settings("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val black = Ap.Black.toArgb()
        enableEdgeToEdge(SystemBarStyle.dark(black), SystemBarStyle.dark(black))
        setContent {
            ApplierTheme {
                val state by vm.state.collectAsStateWithLifecycle()
                var tab by rememberSaveable { mutableStateOf(Tab.Home) }
                var runJobId by rememberSaveable { mutableStateOf<String?>(null) }
                val runJob: Job? = state.jobs.firstOrNull { it.id == runJobId } ?: state.applications.firstOrNull { it.job.id == runJobId }?.job

                if (runJob != null) {
                    BackHandler { runJobId = null }
                    AgentRunScreen(state, vm, runJob) { runJobId = null }
                } else {
                    Scaffold(
                        containerColor = Ap.Black,
                        bottomBar = {
                            NavigationBar(containerColor = Ap.Black, tonalElevation = androidx.compose.ui.unit.Dp(0f)) {
                                Tab.entries.forEach { t ->
                                    NavigationBarItem(
                                        selected = tab == t, onClick = { tab = t },
                                        icon = { androidx.compose.material3.Icon(if (tab == t) t.on else t.off, t.label) },
                                        label = { Text(t.label, maxLines = 1) },
                                        colors = NavigationBarItemDefaults.colors(
                                            indicatorColor = Ap.BlueSoft, selectedIconColor = Ap.Blue, selectedTextColor = Ap.Text,
                                            unselectedIconColor = Ap.TextDim, unselectedTextColor = Ap.TextDim),
                                    )
                                }
                            }
                        },
                    ) { pad ->
                        val m = Modifier.padding(bottom = pad.calculateBottomPadding())
                        when (tab) {
                            Tab.Home -> HomeScreen(state, vm, m, goJobs = { tab = Tab.Jobs }, goProfile = { tab = Tab.Profile }, run = { runJobId = it.id })
                            Tab.Jobs -> JobsScreen(state, vm, m, run = { runJobId = it.id })
                            Tab.Applications -> ApplicationsScreen(state, m, run = { runJobId = it.job.id })
                            Tab.Profile -> ProfileScreen(state, vm, m)
                            Tab.Settings -> SettingsScreen(state, vm, m)
                        }
                    }
                }
            }
        }
    }
}
