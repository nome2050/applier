package app.applier.shots

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.test.core.app.ApplicationProvider
import app.applier.*
import app.applier.ai.HeuristicResumeParser
import app.applier.data.DemoData
import app.applier.model.*
import app.applier.ui.screens.*
import app.applier.ui.theme.Ap
import app.applier.ui.theme.ApplierTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h892dp-night-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val profile = runBlocking { HeuristicResumeParser().parse(DemoData.sampleResume, "alex_morgan_resume.txt") }
        .copy(noticePeriod = "2 weeks", expectedSalary = "150000")
    private val sampleAnswers = listOf(SentAnswer("First name", "Alex", "PROFILE"), SentAnswer("Email", "alex.morgan@example.com", "PROFILE"))
    private val apps = listOf(
        ApplicationRecord("d1", DemoData.jobs[0], ApplicationStatus.READY_TO_SUBMIT, 92, sampleAnswers, "Review and submit"),
        ApplicationRecord("d2", DemoData.jobs[1], ApplicationStatus.NEEDS_INPUT, 88, sampleAnswers, "1 question for you"),
        ApplicationRecord("d5", DemoData.jobs[4], ApplicationStatus.APPLIED, 85, sampleAnswers),
        ApplicationRecord("d3", DemoData.jobs[2], ApplicationStatus.QUEUED, 71),
    )
    private val full = UiState(profile = profile, applications = apps, settings = AppSettings(autoApplyEnabled = true), answerBank = mapOf("q" to "a"))
    private val empty = UiState()
    private val vm by lazy { AppViewModel(ApplicationProvider.getApplicationContext<Application>()) }

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.setContent { ApplierTheme { Box(Modifier.fillMaxSize().padding(0.dp.let { Dp(0f) })) { content() } } }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/shots/$name.png")
    }
    private fun androidx.compose.ui.test.SemanticsNodeInteractionCollection.unused() {}
    private fun ComposeRoot() = Unit

    @Test fun home() = shot("1_home") { HomeScreen(full, vm, Modifier, {}, {}, {}) }
    @Test fun homeOnboarding() = shot("1b_home_empty") { HomeScreen(empty, vm, Modifier, {}, {}, {}) }
    @Test fun jobs() = shot("2_jobs") { JobsScreen(full, vm, Modifier, {}) }
    @Test fun applications() = shot("3_applications") { ApplicationsScreen(full, Modifier, {}) }
    @Test fun profile() = shot("4_profile") { ProfileScreen(full, vm, Modifier) }
    @Test fun settings() = shot("5_settings") { SettingsScreen(full, vm, Modifier) }
}
