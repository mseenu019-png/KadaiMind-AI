# KadaiMind AI

**Speak. Predict. Protect. Prosper.**

KadaiMind AI is a voice-first business assistant for Indian kirana shops, street vendors, and independent retailers. It records the demand that never made it to the till, estimates its value where prices are known, and helps owners decide what to purchase next.

Built for the Scaler × Wispr Flow Small Business hackathon.

The [Android app](android/README.md) has its own setup and build instructions. It includes billing, on-device shop records, and voice support in English, Tamil, Telugu, and Hindi.

## Run the app

Install and start Docker with Compose, then run this from the project root.

```sh
docker compose up --build
```

Open **[http://localhost:3000](http://localhost:3000)**. The first build uses the internet to fetch images and dependencies. Application startup uses SQLite and requires no keys, account, or .env file. No Node or Python installation is needed on the host when using Docker. The `kadaimind_db` named volume retains shop data after a normal restart or `docker compose down`.

Use `docker compose ps` to check status and `docker compose logs api web` to inspect startup. The same-origin API is documented at [localhost:3000/api/docs](http://localhost:3000/api/docs). The machine-readable spec is at `/api/openapi.json`.

## Hosted demo

The root Dockerfile serves the frontend and FastAPI on one origin. Use the [Render Blueprint](https://render.com/deploy?repo=https%3A%2F%2Fgithub.com%2Fmseenu019-png%2FKadaiMind-AI) to provision the free web service and PostgreSQL together. The web service uses HTTPS session cookies and checks database connectivity at `/api/health`.

The hosted build uses the built-in shop assistant for stock, prices and reviewed updates. Local Docker Compose can use Ollama for general conversation.

## Talk naturally in Voice Studio

Open **Voice Studio**, click **Speak**, talk normally, and stop when you are done. Clear transcripts send automatically. Turn on **Review words before sending** to read and edit each transcript first. If the browser flags an uncertain number, the transcript opens for review. You can also type a message.

Try “Any milk left?” and follow up with “Customer asks for 10.” The shop records panel shows available stock, the selling price, and any shortage. “Raise the milk price by ₹5” prepares a price change based on the catalog. Review proposed changes and choose **Confirm** to save them. Saved voice changes appear on the dashboard.

Open-ended replies use a local Ollama model. If **Local AI ready** is already visible, you can start talking. On a new machine, start Ollama and run `ollama pull qwen3:4b` once. Docker Desktop connects to the Ollama instance on the host. When Ollama is unavailable, the default app still starts with basic shop help, existing data, and the guided demo. [Ollama model and setup](https://ollama.com/library/qwen3)

## Two-minute demo

1. Select **Try interactive demo** for a fictional Sri Lakshmi Stores session. The demo includes 32 days of dated activity.
2. Open **Voice Studio**, open **Guided demo**, and select **Use demo text**. You can also speak or type this same command.

   > Innaiku ten customers milk kettanga, stock illa. Ravi 500 rupees kadan vangirukan. Naalaiku 20 milk packets order pannanum.

3. Review three pending cards. Select **One each** for the milk question. The estimate uses 10 packets × ₹30 selling price and 10 × (₹30 − ₹25) gross margin. Select **Confirm all**.
4. Open **Invisible Revenue**. The **Today** view shows ₹300 estimated missed revenue and ₹50 estimated missed gross profit.
5. Open **Purchase Planner** with ₹2,000 and inspect the quantities, assumptions, and remaining budget.
6. Return to the milk opportunity and select **Find substitutes**. Record two accepted Toned Milk packets. The original estimate drops to ₹240 and recorded sales increase by ₹56.
7. Return to **Overview** and select **Daily briefing**. Playback depends on installed voices. You can also read the briefing on screen.

**Settings → Reset demo data** restores the current fictional shop after confirmation.

## What’s in the prototype

| Module | Function |
| --- | --- |
| Voice Studio | Free-form conversation with local Ollama, editable speech transcripts, contextual follow-ups, reviewed transaction drafts, corrections, cancellation, and audited reversals. A supported browser provides speech recognition and playback. |
| Invisible Revenue | Counts missed demand, estimates revenue and gross profit separately, breaks down categories and reasons, and records the result of substitution offers. |
| Operations | Tracks sales, stock batches, expenses from supplier purchases, customer balances, repayments, and purchase reminders. Catalog products and regional aliases can be added from Inventory. |
| Business intelligence | Uses 14 completed days for weighted demand forecasts, explains decisions, caps purchasing to a budget, and simulates changes in prices, inventory and spend. |
| Mobile and offline | Installable PWA on supported browsers. The service worker caches the application shell and feature code. Typed commands and previously approved actions can queue in IndexedDB and synchronize in the original shop session. Operational reports require a live API. |
| Accessibility | Responsive navigation, light and dark appearance, reduced-motion styles, keyboard review, and translated core interface strings for English, Tamil and Hindi. Tanglish and Hinglish use the Tamil and Hindi interface respectively. |

## Voice, data and limitations

- Chromium-based browsers may provide Web Speech on localhost or HTTPS. Service availability, installed playback voices, accent recognition, and network access vary. The same parser accepts command text from manual entry or OS dictation.
- English, Tamil, Hindi, Tanglish and Hinglish command examples are tested as text. The browser microphone success and real-language recognition coverage are described in the test report. Free-form language and every regional alias are outside the rule engine’s coverage.
- Confirmed credit sales count as sales once. A named credit balance entry without a product is an account entry. Repayments reduce balances.
- Opportunity estimates use catalog pricing captured on confirmation. The forecast and simulator are advisory. You can enter uncatalogued demand without a fabricated financial estimate.
- The web app stores no raw audio. A browser may send speech to its recognition provider. Clear retained transcript text from Settings. KadaiMind has no background orders, messaging, or cloud speech jobs.
- The demo uses an isolated browser cookie as the shop capability. Cross-device accounts, account recovery, tenant administration and production migrations are outside this prototype. Use the public demo only with fictional information.
- The model-free path handles common shop questions and entry drafts. Local Ollama enables the conversational path. An optional OpenAI-compatible adapter remains available for opted-in typed read-only routing when Ollama is unavailable. See [architecture](docs/architecture.md) for configuration and privacy.

## Development

Use Python 3.11+ and Node 22+ if developing outside Docker. In separate shells, from the repository root:

```sh
cd backend
python -m pip install -r requirements-test.txt
python -m uvicorn app.main:app --port 8000
```

```sh
cd frontend
npm ci
npm run dev
```

The Vite dev server proxies the API to port 8000. Run `python -m pytest` in `backend`, then `npm test` and `npm run build` in `frontend`. To run production browser tests with the PWA enabled, start Docker first, run `npx playwright install chromium`, then run `npm run test:e2e` in `frontend`. Set `KADAI_E2E_URL` to change the test origin. Set `KADAI_BROWSER` to use an existing Chromium executable. Mark `KADAI_SCREENSHOTS=1` in the environment to produce selected screenshots.

```text
KadaiMind-AI/
  backend/
    app/        FastAPI routes, models, parser, ledger and analytics
    tests/      API and business invariants
  frontend/
    src/        Landing, dashboard, voice, translations and feature modules
    public/     Local imagery, icons, manifest and service worker
    tests/      Currency utilities and browser workflows
  docs/         Architecture, test evidence, pitch and recording script
  docker-compose.yml
  .env.example
  AGENTS.md
  DEVELOPMENT_STATUS.md
```

## Publish to GitHub

Create an empty public repository, authenticate Git locally, and use the repository's actual URL. A checkout with local commits can skip the first three lines. Source archives require them.

```sh
git init -b main
git add .
git commit -m "Build KadaiMind AI voice-first retail prototype"
git remote add origin https://github.com/YOUR-ACCOUNT/KadaiMind-AI.git
git push -u origin main
```

See the [GitHub publishing guide](https://docs.github.com/en/migrations/importing-source-code/using-the-command-line-to-import-source-code/adding-locally-hosted-code-to-github?platform=windows) and the [submission checklist](docs/submission-checklist.md).

## Submission materials

- [Text-readable eight-slide pitch PDF](docs/KadaiMind-AI-Pitch.pdf)
- [Pitch deck text and market source](docs/pitch-deck.md)
- [Demo video script and recording plan](docs/demo-video-script.md)
- [Test report](docs/test-report.md)
- [Image and font attributions](docs/image-attributions.md)

Licensed under [MIT](LICENSE).
