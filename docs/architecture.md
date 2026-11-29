# Architecture

```mermaid
flowchart LR
  Owner[Owner] --> Web[React PWA]
  Browser[Browser speech and microphone] --> Web
  Web --> Proxy[Nginx same-origin proxy]
  Proxy --> API[FastAPI and Pydantic]
  API --> Parser[Intent parser and clarification]
  API --> Ledger[Atomic operations and reversals]
  API --> Analytics[Forecasts and business decisions]
  Parser --> Store[(SQLAlchemy and SQLite)]
  Ledger --> Store
  Analytics --> Store
  Web --> Queue[(IndexedDB outbox)]
```

## Recording and confirming

Interpretation creates a UUID session and one typed draft per operation. The server returns missing fields, clarification questions, and any read-only answers. Clarifications patch a specific operation version or use its parent session. A separate confirmation sends selected operation IDs and versions. All writes for a confirmation batch occur in one database transaction. SQLite uses `BEGIN IMMEDIATE` so concurrent confirmations and stock allocations serialize. A duplicate confirmation of the originally reviewed version returns the committed result. A stale edit or unreviewed new version returns a conflict.

Live inventory uses dated batches and allocates saleable stock by earliest expiry. Recorded sale rows retain price and cost snapshots. The audit ledger stores confirmation, edits, cancellation, and reversal events. Reversal marks affected rows and restores allocated quantities where safe. Reversals cannot invalidate a later recovery, repayment, or consumed batch.

Money is integer paise. Business dates and dashboard cutoffs use Asia/Kolkata. Unknown selling price or cost leaves the corresponding estimate absent. Opportunity totals use remaining unrecovered units. Substitution acceptance writes a recorded sale for the alternate and reduces outstanding original demand in the same transaction. A declined alternative preserves the original demand.

## Forecast and decisions

Each of the last 14 completed business days receives a weight from 14 to 1, newest to oldest. Daily demand is the weighted completed-sale count plus the weighted outstanding demand count. A recovered sale contributes once as a sale of its actual substituted product. Forecast quantity uses the smaller of shelf life and supplier lead time plus one day, with an adjustment for projected saleable stock at arrival. Fewer than seven observed days receive a low-data label.

The purchase planner ranks candidate restocks by demand, missed demand, margin and expiry exposure, then allocates whole units without exceeding the paise budget. A voice command can specify a budget and one product quantity cap. The simulator uses a separate read-only calculation limited by forecast demand and, when supplied, by budget. It keeps the original cost basis for existing inventory.

## API map

| Path | Purpose |
| --- | --- |
| `/api/health`, `/api/docs`, `/api/openapi.json` | Readiness and interactive schemas |
| `/api/session`, `/api/session/demo`, `/api/session/onboard` | Browser session and onboarding |
| `/api/session/preferences`, `/api/session/reset-demo`, `/api/session/voice-data` | Locale, appearance, data controls |
| `/api/dashboard`, `/api/demand`, `/api/inventory` | Dashboard, demand, stock and expiry |
| `/api/demand/{id}/alternatives` | Ranked saleable substitutes |
| `/api/ledger`, `/api/credit`, `/api/suppliers` | Ledger, balances, and comparable costs |
| `/api/forecast`, `/api/planner`, `/api/insights`, `/api/briefing` | Explainable decision support |
| `/api/simulator` | Forecast-bounded what-if estimates |
| `/api/voice/interpret`, `/api/voice/pending`, `/api/voice/prepare` | Transcripts, drafts and review queues |
| `/api/voice/capabilities` | Reports availability of an installed local conversation model |
| `/api/voice/operations/{id}`, `/api/voice/confirm`, `/api/voice/cancel` | Versioned edits, atomic confirmation and cancellation |

## Offline and privacy

The service worker handles static assets. API responses use `Cache-Control: no-store` and bypass the worker cache. A pending job includes a server-derived shop namespace. Replays must match the current authenticated browser session. Offline typed drafts wait for interpretation. Offline confirmation queues only the approved operation identifiers and their versions. Transcripts in the IndexedDB queue are cleared from the active browser via Settings or cancellation. Raw microphone data goes to the browser speech subsystem and is never stored by KadaiMind.

## Deployment

Docker Compose builds a Python API container and a static Nginx frontend, exposes port 3000, and waits for the API service to be healthy. Persist `/data` on a named volume. Terminate HTTPS at a trusted proxy before publishing a demo and enable `COOKIE_SECURE=1` behind HTTPS. Deploy on one instance for SQLite. Database URL override is supported via SQLAlchemy. PostgreSQL requires an additional driver such as `psycopg[binary]`, an external database provisioned by the operator, and deployment-specific validation.

## Speech and optional integrations

The browser Speech Recognition and Speech Synthesis APIs provide capture and playback. Voice Studio gives the shopkeeper an editable transcript before sending by default. A local Whisper installation or desktop dictation tool can also enter text in the same field.

For open-ended replies, the server uses the native Ollama chat API on a local endpoint. Compose uses `http://host.docker.internal:11434` by default and prefers `qwen3:4b`, with an existing `qwen3:latest` installation as fallback. Set `KADAI_LOCAL_AI_MODEL` to the exact name of an installed local model or set `KADAI_LOCAL_AI_URL` empty to disable the adapter. The app can start before a model is downloaded. [Ollama chat API](https://docs.ollama.com/api/chat)

Each message goes through the scoped shop parser first. For open-ended questions, Ollama receives only recent conversation turns from the current view and relevant facts from that shop. For novel transaction wording, the adapter validates structured suggestions and checks quoted evidence against the latest message. It sends no execution tools to the model. Ordinary replies and suggestions never save business data, and confirmations still use the versioned confirmation endpoint. Browser transcription may use the browser provider’s speech service.

For optional read-only AI routing, set `KADAI_AI_BASE_URL` (for example, `https://api.openai.com/v1`), `KADAI_AI_MODEL` and a backend-only `KADAI_AI_API_KEY` when required. Restart Compose. This deployer-controlled adapter uses the [Chat Completions API](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create). Use a model that supports JSON-object output. An administrator can also point it to a trusted compatible HTTPS endpoint or a local endpoint at `host.docker.internal` from Docker Desktop.

Voice Studio exposes a one-command consent checkbox when the adapter is configured. Only unrecognized, opted-in typed commands can be transmitted. Voice captures, demo input, pending edits, business records and audio stay on their usual paths. The provider can classify a read-only stock, supplier, forecast plan or briefing query. Backend rules choose products and budgets, validate responses, and calculate results. A service error or invalid result leaves the local interpretation available. Disable the adapter on public demos to keep startup and requests keyless and avoid provider costs.
