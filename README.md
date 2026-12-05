# MOODORA

**Every mood has a story.** An open-source entertainment discovery platform that recommends films and
series by how you feel, or how you want to feel. VibeAI is its local, privacy-first recommendation engine.

MOODORA finds stories and points you to authorised services. It never hosts or streams video.

## Repository layout

| Path | What | Stack |
|---|---|---|
| `backend/` | Shared API for every client | Java 25, Spring Boot 4.2, JDBC, Flyway |
| `ai-service/` | VibeAI: mood interpretation, later embeddings and explanations | Python 3.12, FastAPI, Ollama |
| `web/` | Website | React 19, Vite, TypeScript, TanStack Query, Tailwind 4, Motion |
| `android/` | Native Android app | Kotlin, Jetpack Compose, Retrofit, Coil |
| `docker-compose.yml` | PostgreSQL 17 + pgvector, VibeAI, optional backend + Caddy | Docker |
| `deploy/Caddyfile` | Reverse proxy for Cloudflare Tunnel | Caddy |
| `docs/` | API contract, data sources and import guide | |

## Run it locally

Prerequisites: JDK 25, Node 22+, Docker Desktop, Android SDK (for the app). Ollama is optional:
without it VibeAI falls back to a rule-based interpreter.

```powershell
docker compose up -d db ai          # Postgres + pgvector on :5432, VibeAI on :8000
```
```powershell
cd backend; ./gradlew bootRun       # API on :8080, runs migrations + dev seed
```
```powershell
cd web; npm install; npm run dev    # http://localhost:5173 (proxies /api to :8080)
```
```powershell
cd android; ./gradlew installDebug  # emulator reaches the laptop at 10.0.2.2:8080
```

To use the local model:

```powershell
ollama pull qwen2.5:3b-instruct
```

A 3B Q4 model fits in the RTX 3050 Ti's 4 GB of VRAM. Benchmark before you move to anything larger.

On a physical phone or through the tunnel, build with your API host:
`./gradlew assembleDebug -PmoodoraApi=https://api.your-domain/`.

## Status

**Phase 1 — Foundation (done).** Both clients talk to a shared backend.

**Phase 2 — Catalogue (done).**

- Provider-independent ingestion: Wikidata adapter (films from any country or language) and TVmaze adapter (series, dramas, anime, documentaries).
- Matching across providers: titles are merged, not duplicated, and a merge never overwrites earlier data.
- Every title records its sources, and clients show the attribution.
- Posters are shown only where the provider's terms allow it.
- A catalogue of films and series from 25 countries and ten Indian languages, including Odia. See [docs/data-sources.md](docs/data-sources.md).
- Filters for format, country, language, genre and decade, with sorting and paging. They are built from the real catalogue (`/facets`).

**Phase 3 — Accounts and library (done).**

- Accounts need only a username and password: no email, no real name. Passwords are hashed with bcrypt.
- Sessions use opaque bearer tokens. The server stores only their SHA-256 hash; they slide over 30 days and can be revoked one device at a time or everywhere.
- Watchlists with custom lists, watched history, half-star ratings and private notes, synced between web and Android.
- Preferences (languages, countries, genres, preferred ending, reduced motion) drive a "For you" row. It also learns from saved and highly rated titles, and can be switched off.
- Privacy controls: download everything as JSON, clear mood history, and delete the account. Deletion erases every personal row at once.
- Sign-in and AI endpoints are rate-limited per IP (10 and 20 a minute). Set `MOODORA_RATE_LIMIT=false` to turn this off locally.

**Next**

- **Phase 4:** emotional profiles for imported titles, ranking (`/ai/recommend`), embeddings and spoiler-free explanations.

## Principles

Emotion before popularity. Global by design. Local inference. No piracy. Privacy by design:
raw mood text is not stored unless the user opts in. VibeAI never invents plot details.

## Licences

- Application code: AGPL-3.0.
- Documentation and the mood taxonomy: CC BY 4.0.
- Imported data keeps its source licence, recorded in `data_sources`.
- Check model weights (e.g. Qwen) and voice models separately before you ship them.
