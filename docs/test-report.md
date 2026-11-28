# Verification report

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
