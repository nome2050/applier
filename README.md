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
