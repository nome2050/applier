# Applier

Upload your resume once. Applier finds jobs on company job boards and fills the application forms for you. You stay in charge of CAPTCHAs, logins and the final Submit.

<p align="center">
  <img src="docs/screens/1_home.png" width="23%" alt="Home with guided journey">
  <img src="docs/screens/2_jobs.png" width="23%" alt="Jobs">
  <img src="docs/screens/3_applications.png" width="23%" alt="Applications">
  <img src="docs/screens/4_profile.png" width="23%" alt="Profile">
</p>

## Download

**[Download the latest APK](../../releases/latest)** (Releases page, file named `Applier-x.y.z.apk`).

1. Open the link on your Android phone and download the APK.
2. Tap it. If asked, allow "Install unknown apps" for your browser.
3. Open Applier and follow the six-step journey on the Home screen.

Needs Android 8.0 or newer (built for the latest Android, AMOLED black, One UI style).
Every push to the default branch and every tag like `v0.2.0` builds a new APK automatically (see [Builds](#builds-and-releases)).
You can also grab the APK of any build from the **Actions** tab, under the run's "Applier-apk" artifact.

## How it works (the story)

Open [`docs/story.html`](docs/story.html) for an interactive walkthrough that follows one person from resume to submitted application:
Add resume, choose roles, find jobs, agent fills the form, you press Submit, track everything.

## Updates keep your data

- **Same signature every build.** All APKs are signed with the project key `app/applier.keystore`, so a new APK installs over the old one and Android keeps your data. Never change or delete that keystore, or phones would have to uninstall first.
- **Higher version every build.** CI sets `versionCode` to the run number, so each build counts as an upgrade.
- **Data is in a private file** (`applier.json` plus your resume copy) and is never touched by an update. It is saved atomically with a `.bak` copy, a damaged file is set aside instead of overwritten, and old files always load in new versions (new fields get defaults; real format changes go through numbered migrations in `data/Store.kt`).
- **Phone backup/transfer** is enabled for those files (Google backup and device-to-device transfer).
- The one thing that does erase data is uninstalling the app, as on any Android app.

For a private signing key, set the repository secrets `APPLIER_KEYSTORE`, `APPLIER_STORE_PASSWORD`, `APPLIER_KEY_ALIAS`, `APPLIER_KEY_PASSWORD` and keep that key forever. The committed key is meant for personal sideloading.

## Builds and releases

GitHub Actions (`.github/workflows/android.yml`) runs on every push and pull request:
1. unit tests (resume parser, field mapper, job matcher, agent loop, job discovery, storage, screenshots),
2. a signed release APK,
3. the APK and test reports as downloadable artifacts,
4. on the default branch or a `v*` tag, a GitHub Release with the APK attached.

To ship an update: merge to the default branch (or `git tag v0.2.0 && git push --tags`), wait for the green run, install the new APK over the old one.

## What works today

| Site type | Status |
|---|---|
| Greenhouse | Finds jobs and fills forms, you submit |
| Lever | Finds jobs and fills forms, then hands you the CAPTCHA and Submit |
| Ashby | Finds jobs; filling is not tested yet |
| Company career pages | Partly (standard job listings) |
| LinkedIn, Indeed | You apply; these sites forbid automation |

Not yet done: running on a real phone (only simulated), LLM answers (add your API key in Settings when ready), education and employment-date parsing, PDF resume reading, background queue.
Safety defaults: review before submit, daily cap, polite pacing, CAPTCHA/login/verification handed to you. No bot-detection evasion.

---

Native Android (Kotlin + Jetpack Compose) job-application assistant. Upload a resume once; the in-app agent reads
any application form (via WebView), fills what it is confident about, asks you about the rest, and tracks everything.

- **AMOLED black, One UI-style** design: see `docs/screens/`.
- **Agent**: `FormAgent` loop over a `FormDriver` (real: `WebViewFormDriver` + `assets/ap_agent.js`).
- **AI**: `FieldMapper` / `ResumeParser` run on-device with rules today; `LlmFieldMapper` is the hook for the LLM API key (Settings).
- **Safety**: CAPTCHA / login / verification are handed to the user; default mode is review-before-submit; daily caps and pacing.

## Developing

### Tests
- `gradle :app:testDebugUnitTest` – mapper, parser, matcher, agent loop (simulated form) and Compose screenshot tests (`app/build/shots`).
- `NODE_PATH=$(npm root -g) node tools/test_agent_js.js` – runs `ap_agent.js` against the sample forms in headless Chromium.

## Job discovery (`app/.../discovery`)
Public job-board APIs (Greenhouse, Lever, Ashby), `schema.org/JobPosting` career pages, and opt-in aggregators (Remotive, Arbeitnow: link-out only).
Greenhouse apply URLs use the `embed/job_app` form because many boards redirect their hosted URL to a company site where the form sits in a
cross-origin iframe. See `docs/TEST_REPORT.md` for live results and `tools/sim/` for the simulations (`run.sh`, `run_live.sh`).
