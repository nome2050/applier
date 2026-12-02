package app.applier.data

import app.applier.model.Job

/** Clearly-labelled sample listings so the UI has content before real discovery sources are connected. */
object DemoData {
    val jobs = listOf(
        Job("d1", "Senior Android Engineer", "Acme Corp", "Austin, TX", "file:///android_asset/sample_form.html",
            "Build Kotlin and Jetpack Compose apps. Experience with coroutines, Room, REST APIs and CI/CD. Android SDK expertise required.", "Demo", false, "\$150–180k", ats = "DEMO"),
        Job("d2", "Mobile Engineer (Kotlin)", "Globex", "Remote", "file:///android_asset/sample_form.html",
            "Own our Android client. Kotlin, Compose, Firebase, testing, accessibility. Remote friendly team.", "Demo", true, "\$140–170k", ats = "DEMO"),
        Job("d3", "Android Platform Developer", "Initech", "Seattle, WA", "file:///android_asset/sample_form.html",
            "Work on Android framework, performance, Gradle build tooling, Kotlin multiplatform.", "Demo", false, "\$160–200k", ats = "DEMO"),
        Job("d4", "Backend Engineer (Go)", "Umbrella", "Remote", "file:///android_asset/sample_form.html",
            "Design Go microservices, Postgres, Kubernetes, gRPC. No mobile work.", "Demo", true, "\$140–165k", ats = "DEMO"),
        Job("d5", "Jetpack Compose Developer", "Hooli", "Remote", "file:///android_asset/sample_form.html",
            "Compose UI, Material 3, animations, design systems, Kotlin, Android.", "Demo", true, "\$130–160k", ats = "DEMO"),
    )

    const val sampleResume = """Alex Morgan
Senior Android Engineer
Austin, TX
alex.morgan@example.com | +1 512 555 0142
linkedin.com/in/alexmorgan | github.com/alexmorgan

Summary
Android engineer with 7 years building Kotlin and Jetpack Compose apps used by millions.

Skills
Kotlin, Jetpack Compose, Coroutines, Room, Android SDK, REST APIs, CI/CD, Firebase, Testing

Experience
Senior Android Engineer — Globex Corp (2021 – Present)
Android Developer — Initech (2018 – 2021)

Education
B.S. Computer Science
"""
}
