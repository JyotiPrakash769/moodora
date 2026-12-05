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
| `docs/` | API contract and architecture notes | |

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

Phase 1 (Foundation) is done: both clients talk to the backend. Also done:

- Full core schema (spec §11), with provenance on every imported fact (`data_sources`).
- Catalogue API: list and filter, multilingual trigram search across titles, aliases and people, and title detail with its emotional profile.
- A development seed of 13 titles from 8 countries. Synopses are original; emotional scores are marked *unverified interpretation*.
- VibeAI `/interpret` (Ollama, with a rule-based fallback), proxied by the backend.
- Web and Android: Home, Explore, Mood AI orb (idle/listening/processing/responding), title detail, floating pill nav that hides on scroll, reduced-motion support, and haptics on Android.

Next, from the spec roadmap:

- **Phase 2:** Wikidata, TVmaze and AniList adapters, plus licensed artwork.
- **Phase 3:** auth, watchlists, preferences and data deletion. Spring Security is added here.
- **Phase 4:** emotional ranking (`/ai/recommend`), embeddings in pgvector, and spoiler-free explanations.

## Principles

Emotion before popularity. Global by design. Local inference. No piracy. Privacy by design:
raw mood text is not stored unless the user opts in. VibeAI never invents plot details.

## Licences

- Application code: AGPL-3.0.
- Documentation and the mood taxonomy: CC BY 4.0.
- Imported data keeps its source licence, recorded in `data_sources`.
- Check model weights (e.g. Qwen) and voice models separately before you ship them.
