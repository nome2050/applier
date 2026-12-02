# Test & simulation reports (generated)

## Agent vs real Chromium (tools/sim/run.sh)
| Scenario | Expected | Actual | Fields filled | Result | Notes |
|---|---|---|---|---|---|
| Multi-step form, essay answered | Submitted | Submitted | 14 | PASS |  |
| Multi-step form, essay unknown → asks user | NeedsInput | NeedsInput | 13 | PASS | asks: What is a project you're proudest of, an |
| Multi-step form, review-first mode never submits | ReadyToSubmit | ReadyToSubmit | 14 | PASS |  |
| React-style controlled inputs | Submitted | Submitted | 4 | PASS |  |
| Greenhouse-style dropdowns: required self-ID question → asks (no opt-in) | NeedsInput | NeedsInput | 9 | PASS | asks: Veteran Status |
| Greenhouse-style dropdowns + city autocomplete + resume (self-ID opt-in) | Submitted | Submitted | 11 | PASS |  |
| Form rendered late by JavaScript (SPA) | Submitted | Submitted | 3 | PASS |  |
| Same-origin iframe form | Submitted | Submitted | 2 | PASS |  |
| Web-component (shadow DOM) form | Submitted | Submitted | 2 | PASS |  |
| Phone rejected as +1 512…, repaired to digits | Submitted | Submitted | 3 | PASS |  |
| Legal consent checkbox → asks user, never ticks itself | NeedsInput | NeedsInput | 2 | PASS | asks: I agree to the arbitration agreement and |
| Legal consent previously approved by user | Submitted | Submitted | 3 | PASS |  |
| Login wall → hand off, nothing typed | HandOff:LOGIN | HandOff:LOGIN | 0 | PASS |  |
| CAPTCHA at the end → fill everything, then hand off | HandOff:CAPTCHA | HandOff:CAPTCHA | 3 | PASS |  |
| REAL Lever form (Spotify) — HTML snapshot | HandOff:CAPTCHA | HandOff:CAPTCHA | 10 | PASS |  |
| REAL Greenhouse form (static snapshot, dropdowns can't open) | NeedsInput | NeedsInput | 8 | PASS | asks: Country, Are you open to working in-person in one, AI Policy for Application, Why Anthropic?, Do you require visa sponsorship?, Will you now or will you in the future r, Have you ever interviewed at Anthropic b, Please read the arbitration agreement be, Agreement to Arbitrate |

16/16 passed

## Answer-mapper accuracy corpus
```
Mapper corpus: 95 labels
  answerable fields : 62   correct 62 (100%)   missed 0   WRONG 0
  must-not-fill     : 33   correctly left for the user 33   UNSAFE FILLS 0
```

## Live run: real job boards + real application forms (tools/sim/run_live.sh, read-only, nothing submitted)
## 1. Discovery (live, 16 Greenhouse + 7 Lever + 5 Ashby boards)
Android/mobile jobs found: **42** — by ATS: {GREENHOUSE=30, LEVER=1, ASHBY=11}
Boards OK: 28/28

Newest 8:
- Senior Software Engineer, Native Mobile — Coinbase (Remote - USA) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=coinbase&token=8417630
- Staff Software Engineer, Native Mobile — Coinbase (Remote - USA) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=coinbase&token=8417596
- Senior Staff Software Engineer, Native Mobile — Coinbase (Remote - USA) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=coinbase&token=8417588
- Staff Software Engineer, Mobile Development Productivity — Stripe (na) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=stripe&token=8404115
- Senior Software Engineer, Native Mobile - International — Coinbase (Remote - Singapore) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=coinbase&token=8349028
- Account Executive, Mobile Gaming & Apps — Discord (San Francisco Bay Area, Los An) [GREENHOUSE/Auto-apply] https://job-boards.greenhouse.io/embed/job_app?for=discord&token=8927168002
- Contract Student Worker- Software Engineer Mobile Developer Experience — Zoox (Foster City, CA) [LEVER/Auto-apply] https://jobs.lever.co/zoox/895ed1fe-9547-40d1-aec5-ffed2a2f82e3/apply
- Android Engineer, Growth — Openai (San Francisco) [ASHBY/Auto-apply] https://jobs.ashbyhq.com/openai/57bbaedc-30c1-4f1d-b194-e32a6adf874c/application

## 2. Apply URL reachability (sample 7)
HTTP 200: 4/7 [-1 https://jobs.ashbyhq.com/openai/57bbaedc-30c1-4f1d-b194-e32a6adf874c/a],  [-1 https://jobs.ashbyhq.com/openai/e6e5e4b6-a1d9-4a4e-beef-8d3befef08c0/a],  [-1 https://jobs.ashbyhq.com/notion/d82a0b31-59b8-4699-ae8d-6fb3fe47518c/a]

## 3. Real application forms vs. the agent (static HTML, review-first, nothing submitted)
| Job | ATS | Fields seen | Required | Filled | Outcome | Needs the user for |
|---|---|---|---|---|---|---|
| Senior Software Engineer, Native M — Coinbase | GREENHOUSE | 34 | 28 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Staff Software Engineer, Native Mo — Coinbase | GREENHOUSE | 34 | 28 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Senior Staff Software Engineer, Na — Coinbase | GREENHOUSE | 34 | 28 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Staff Software Engineer, Mobile De — Stripe | GREENHOUSE | 22 | 17 | 10 | NeedsInput | Country; School; Degree; Who is your current or previous ; Please select the country where ; Please select the |
| Senior Software Engineer, Native M — Coinbase | GREENHOUSE | 31 | 28 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Account Executive, Mobile Gaming & — Discord | GREENHOUSE | 25 | 14 | 9 | NeedsInput | Country; Why do you want to work at Disco; Are you currently located in the; Are you currently based in or wi; |
| Staff Software Engineer, Frontend/ — Coinbase | GREENHOUSE | 30 | 27 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Staff Software Engineer, Frontend/ — Coinbase | GREENHOUSE | 34 | 28 | 11 | NeedsInput | Country; Start date month; End date month; End date year; School; Degree; Discipline; Are you at least 18 year |
| Senior Android Engineer, Event Con — Robinhood | GREENHOUSE | 15 | 9 | 9 | NeedsInput | Country; What is your race or ethnicity?; What is your military status?; What is your disability status? |
| Security Engineer - Incident Manag — Spotify | LEVER | 18 | 7 | 12 | HandOff:CAPTCHA |  |
| Senior Machine Learning Engineer,  — Spotify | LEVER | 16 | 5 | 10 | HandOff:CAPTCHA |  |
| Senior/Staff Machine Learning Engi — Zoox | LEVER | 13 | 3 | 8 | HandOff:CAPTCHA |  |
| Senior C++ Engineer - Developer To — Spotify | LEVER | 16 | 5 | 10 | HandOff:CAPTCHA |  |

Outcomes: {NeedsInput=9, HandOff:CAPTCHA=4}
