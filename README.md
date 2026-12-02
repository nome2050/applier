# Applier

Native Android (Kotlin + Jetpack Compose) job-application assistant. Upload a resume once; the in-app agent reads
any application form (via WebView), fills what it is confident about, asks you about the rest, and tracks everything.

- **AMOLED black, One UI-style** design: see `docs/screens/`.
- **Agent**: `FormAgent` loop over a `FormDriver` (real: `WebViewFormDriver` + `assets/ap_agent.js`).
- **AI**: `FieldMapper` / `ResumeParser` run on-device with rules today; `LlmFieldMapper` is the hook for the LLM API key (Settings).
- **Safety**: CAPTCHA / login / verification are handed to the user; default mode is review-before-submit; daily caps and pacing.

## Tests
- `gradle :app:testDebugUnitTest` – mapper, parser, matcher, agent loop (simulated form) and Compose screenshot tests (`app/build/shots`).
- `NODE_PATH=$(npm root -g) node tools/test_agent_js.js` – runs `ap_agent.js` against the sample forms in headless Chromium.

## Job discovery (`app/.../discovery`)
Public job-board APIs (Greenhouse, Lever, Ashby), `schema.org/JobPosting` career pages, and opt-in aggregators (Remotive, Arbeitnow: link-out only).
Greenhouse apply URLs use the `embed/job_app` form because many boards redirect their hosted URL to a company site where the form sits in a
cross-origin iframe. See `docs/TEST_REPORT.md` for live results and `tools/sim/` for the simulations (`run.sh`, `run_live.sh`).
