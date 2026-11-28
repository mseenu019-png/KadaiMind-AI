# KadaiMind AI development

- Keep the keyless workflow usable with `docker compose up --build` at port 3000. No .env file is required.
- Keep browser requests same-origin. Persist SQLite under /data and keep shops scoped to the active browser session.
- Money is integer paise. Business dates use Asia/Kolkata. Preserve the historical unit price and cost on ledger entries.
- Parse speech into structured drafts and require explicit confirmation before mutations. Keep ledger reversals and request identifiers durable.
- Keep sample commands on the production API path. Clearly label forecasts, estimates, simulations, and demo data.
- Treat the shop ledger and transcripts as private. Store no raw audio. Keep all artwork and essential assets local.
- Run `python -m pytest` from backend after installing requirements-test.txt. Run `npm test`, `npm run build`, and `npm run test:e2e` from frontend. Browser tests expect the app on port 3000.
- Record actual verification and any environment blockers in docs/test-report.md and DEVELOPMENT_STATUS.md.
