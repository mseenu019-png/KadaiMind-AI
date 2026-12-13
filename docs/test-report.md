# Verification report

## Native Android preview 1.7.2

- The checked-in Android source built both the app and its instrumentation package. The signed preview APK packaged for distribution is the same file tested for the Tamil voice update.
- Earlier emulator verification of that APK covered the Tamil voice preview, online and offline Tamil voice selection, amount formatting, the AI provider fixtures, multilingual voice commands, and bill approval. Tamil accent quality on individual phones depends on their installed voice or the ElevenLabs voice selected by the shopkeeper.
- The existing website passed all 27 backend tests, four frontend utility tests, and 13 browser tests against a local production build from the publishing checkout.

## Hosted container with PostgreSQL on November 29, 2026

- The single-container Docker image built successfully and served the frontend, app routes, and API on one origin. The API health check queried a disposable PostgreSQL 16 database. An unknown API route returned HTTP 404.
- All 13 Playwright browser tests passed against the hosted image and PostgreSQL. The local backend and frontend utility suites passed 27 and 4 tests respectively.
- The public GitHub repository contains the Render Blueprint. Verification of a public site depends on completing Render account sign-in and deployment.

## Stock follow-ups, voice prices and dashboard on November 29, 2026

- In a fresh local demo, API replies for the stock question, demand follow-up, ambiguous order and Tamil price request took 35–189 ms. One open-ended reply from the installed Ollama model took about 49 seconds in the same check.
- Backend tests replayed the English and Tamil conversation. With ₹28 recorded, adding ₹5 proposed ₹33. The extra ₹27 blocked confirmation. Tests also covered catalog changes between review and confirmation, price reversal, unchanged historical sale revenue, and model replies that claim to have saved a record or cut a sentence short.
- The backend, frontend utilities and production browser suites passed 27, 4 and 13 tests respectively. Chrome verified a Tamil price correction, the dashboard update in a second tab, and voice controls at desktop and mobile sizes.
- The browser microphone used a synthetic stream and simulated recognition. Physical-microphone accuracy and language recognition remain unmeasured.

## Voice Studio and overview update on November 29, 2026

- The updated Compose build ran on port 3000 and connected to the already installed Ollama `qwen3:latest` model. A live open-ended stock-rotation question returned a conversational reply in about 18 seconds. A follow-up resolved the reference and applied it to the shop’s milk in about 20 seconds. Both requests preserved the ledger totals.
- The updated suites passed **24 backend tests**, **4 frontend utility tests**, and **12 browser tests**. Coverage includes transcript editing, natural-language questions, follow-up context, preventing amounts from becoming quantities, requiring explicit confirmation, and preserving every dashboard group.
- Reviewed desktop and mobile screenshots. The phone viewport showed the chat composer and separate draft fields without document-level horizontal overflow. Microphone capture was checked with a synthetic browser stream. Actual recognition accuracy for individual speakers and languages remains unmeasured.
- In a separate browser run with real Ollama enabled, Voice Studio answered an ordinary question about organizing shelves in about 29 seconds and displayed the reply in the conversation without creating a draft.

## Original release on November 28, 2026

Executed on November 28, 2026, using Docker Desktop Engine 29.7.2 and Compose v5.4.0 on Windows. Browser tests targeted the production Nginx container at localhost:3000 in Chromium-based Chrome 158.0.8127.37.

| Check | Result |
| --- | --- |
| Compose configuration and keyless build | `docker compose config --quiet` and the Compose image builds completed. The app returned HTTP 200 at port 3000 without a .env file, and the optional provider was disabled. |
| Normal restart and replay | Confirmed demand on a fresh fictional browser session, restarted the API container, and read the unchanged ₹300 and ₹50 figures after restart. Replaying the reviewed operation returned the original demand ID. |
| Backend tests | **20 passed.** Includes five language inputs, paise and ambiguity validation, concurrent retries, atomic rollback, version checks, reversals, stock expiry, credit settlements, substitutions, budgeting, provider fallback, privacy controls and restart persistence. |
| Frontend utility tests | **4 passed.** Currency, dates, command normalization and operation reconciliation. |
| Production browser tests | **11 passed.** The final run exercised the containerized frontend, including navigation to a cached feature while offline. |
| TypeScript and production assets | `tsc --noEmit` and `vite build` passed. Vite reports the optional interactive API documentation bundle separately as a large chunk. The app's landing page does not load it. |
| Dependency audit | `npm audit --omit=dev` returned zero reported production dependency advisories at test time. |
| Tracked source check | Common credential patterns returned no matches. The repository excludes .env, databases, dependencies, and generated test and build caches. |
| Pitch PDF | All eight pages rendered and were visually reviewed. Selectable text, rupee amounts and the proposed pilot targets were extracted from the final PDF. |
| Demo capture | Actual browser walkthrough, 1440 × 900 H.264, with synthetic English narration and an English subtitle track. Media duration is 155.802 seconds. |

## Browser coverage

- Fresh guided demo and the real interpretation API, three pending actions, quantity confirmation, ₹300 missed revenue, ₹50 missed gross profit, dashboard updates, and adjustable purchase planning.
- Accepted substitution and undo, catalog product creation, stock receipt, local alias parsing, batch damage, supplier purchase, recommendation dismissal, credit repayment, briefing, simulation, and explicit reset confirmation.
- Typed onboarding, Tamil interface, dark-mode persistence, interactive OpenAPI documentation, and image and PWA asset delivery.
- Mobile viewport at 390 × 844. All in-app route headings rendered, with no document-level horizontal overflow. Wide operational tables scroll in their own regions.
- Browser-denied microphone permission with typed recovery. Browser capture and Web Audio analyser with a synthetic microphone stream and a simulated recognizer. The test checked sample-driven waveform changes and that media tracks ended.
- Offline typed drafts waited for interpretation, previously approved records synced on reconnection, and the service worker served a separate feature's UI while operational data stayed uncached.

## Verification limits

The automated text cases cover representative English, Tamil, Hindi, Tanglish and Hinglish phrases. Real-microphone recognition, accent performance, and intelligibility in a busy store were not measured. Browser playback depends on installed voices. The optional provider was tested with mocked success, timeout, invalid output and absent consent. No paid provider, PostgreSQL server, Android SDK, or external hosting service was used. The public repository, YouTube link and hackathon portal submission are publication work in the [submission checklist](submission-checklist.md).
