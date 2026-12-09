# MOODORA

**Every mood has a story.** An open-source entertainment discovery platform that recommends films and
series by how you feel, or how you want to feel. VibeAI is its local, privacy-first recommendation engine.

MOODORA finds stories and points you to authorised services. It never hosts or streams video.

## Repository layout

| Path | What | Stack |
|---|---|---|
| `backend/` | Shared API for every client | Java 25, Spring Boot 4.2, JDBC, Flyway |
| `ai-service/` | VibeAI: mood interpretation, emotional profiles, explanations, speech to text | Python 3.12, FastAPI, Ollama, Whisper.cpp |
| `web/` | Website | React 19, Vite, TypeScript, TanStack Query, Tailwind 4, Motion |
| `android/` | Native Android app | Kotlin, Jetpack Compose, Retrofit, Coil |
| `docker-compose.yml` | PostgreSQL 17 + pgvector, VibeAI, optional backend, Caddy and Cloudflare Tunnel | Docker |
| `deploy/Caddyfile` | Reverse proxy behind Cloudflare Tunnel: only `/api` is public | Caddy |
| `docs/` | [API](docs/api.md), [data sources](docs/data-sources.md), [emotional taxonomy](docs/emotional-taxonomy.md), [deployment](docs/deploy.md), [licence review](docs/licences.md) | |

Want to help? See [CONTRIBUTING.md](CONTRIBUTING.md). Found a security problem? See [SECURITY.md](SECURITY.md).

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
ollama pull qwen3:4b
```
```powershell
ollama pull paraphrase-multilingual
```

Qwen3 4B (Q4, Apache-2.0) fills the RTX 3050 Ti's 4 GB of VRAM, so the small embedding model runs on the CPU
(set `VIBEAI_EMBED_GPU=1` on a larger GPU). A mood request takes 3–5 s end to end. Benchmark before you move to
anything larger, and check the licence of any replacement: Qwen2.5 3B, used until Phase 7, is licensed for
research and evaluation only.

Voice input uses Whisper.cpp (`base`, multilingual, MIT licence) inside the VibeAI container, on the CPU. The model
(142 MB) downloads into the `whisper-models` volume the first time the service starts. Set `VIBEAI_WHISPER_MODEL`
to `small` for better accuracy in languages other than English, at about three times the time per clip.

To embed the catalogue and write AI profiles in the background (embedding all titles takes a few minutes;
AI profiles take about 5 s each, so all of them take hours and can be run in batches):

```powershell
cd backend; $env:MOODORA_ENRICH_JOBS="embeddings,profiles:ai:limit=200"; ./gradlew bootRun
```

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

**Phase 4 — VibeAI (done).**

- Mood AI separates how you feel from how you want to feel, and understands format, country, language, genres, ending and things to avoid. The local model's reading is checked against your words; a rule-based reader takes over when Ollama is off.
- Every title has an emotional profile on an 18-attribute taxonomy ([docs/emotional-taxonomy.md](docs/emotional-taxonomy.md)): rule-based for all, refined by the local model in the background. Unverified profiles are labelled as VibeAI's interpretation.
- Ranking blends mood fit, multilingual semantic search (pgvector), genres, ending, personal taste and popularity, with hard filters that loosen only when nothing matches, and say so.
- Results arrive in about 6 s. Spoiler-checked notes from the model follow 10–20 s later and replace the instant ones.
- Feedback (more like this, not my mood, save), "similar feeling" titles, opt-in mood history with per-entry forgetting, and an ending-tone reveal instead of an open spoiler.

**Phase 5 — Advanced VibeAI (done).**

- Voice input on web and Android: speech becomes text with Whisper.cpp on MOODORA's own server, about 4 s for a short request. Recordings stay in memory, are never stored or logged, and are never used to judge anyone's emotions. Whisper does not support Odia, so Odia speakers should type.
- Read-aloud of the top picks with the device's own voices (Android TextToSpeech, browser speech synthesis); nothing leaves the device.
- Personalised ranking: picks that feel like titles you enjoyed rise, ones like titles you turned down sink, with a "Because you enjoyed …" credit when the match is close.
- Time-aware picks ("I have 90 minutes"), and hidden gems both on request ("something underrated") and as a home row.
- A "Because you enjoyed …" home row of titles that feel like the one you most recently liked, saved or rated highly.

**Phase 6 — Polish (done).**

- Posters: cards load a card-sized rendition (`posterThumbUrl`), detail pages the full image. Each poster fades in over its placeholder, and a missing or broken image shows the title instead.
- Loading states are skeletons shaped like the content they stand for; error states and an app-wide error page offer a retry or a way home.
- Navigation: sliding transitions between screens on Android, scroll position kept on back and forward on the web, and a bottom bar that fits a 375 px phone.
- Reduced motion: the account setting, the phone's "Remove animations" or the browser's reduced-motion preference turns off transitions, shimmer and hover scaling.
- Accessibility: a skip link, labelled rows and headings, posters described for screen readers, results announced as they arrive, and secondary text raised to WCAG AA contrast.
- Fonts: Manrope and Fraunces (SIL OFL 1.1) are bundled with both apps, so no page asks Google for fonts. The Android licence is in `android/FONTS-OFL.txt`; the web packages carry their own.

**Phase 7 — Release (done).**

- Deployment at no recurring cost ([docs/deploy.md](docs/deploy.md)): the website on Cloudflare Pages, the API through a Cloudflare Tunnel to this laptop. Only `/api` is public; the database, VibeAI and Ollama never are.
- A `prod` profile that refuses to start with a default database password, non-https CORS origins or rate limits off, and hides error details.
- The website ships a content security policy that allows API calls only to its own backend, plus HSTS and long-lived caching for hashed assets.
- Signed, minified Android release builds that refuse a plain-http API address.
- Licence review of every model, data source and dependency ([docs/licences.md](docs/licences.md)). The language model moved from Qwen2.5 3B (research-only licence) to Qwen3 4B (Apache-2.0), which is also faster here: about 3–5 s per mood request instead of 6.
- Contribution guide, code of conduct, security policy, issue forms and CI for all four parts.

**Phase 8 — Couple Mode and learning from you (done).**

- Couple Mode ("Together" in Mood AI): two people each describe their mood, and VibeAI finds titles that suit both. Each pick shows whether it suits you both or leans towards one of you. Names are optional, and neither request is stored, not even with mood history on.
- One person's "no" doesn't silently veto the other's "yes": a genre only one of you avoids counts against the pick for that person instead of ruling it out, and clashing endings (happy and tragic) are weighed, not filtered. Time limits use the shorter of the two.
- VibeAI learns your taste from ratings, likes, "not my mood", saves and watches: the feel of what you enjoy, the genres, languages and countries you lean towards, and the meaning of what you enjoyed (pgvector). It has more say as the evidence grows, and old reactions fade over about six months.
- Your profile shows what MOODORA has learned, in plain words, and "Start fresh" makes earlier reactions stop shaping picks without touching your lists or ratings.
- The model's "things to avoid" are now kept only when you actually said no to them, so "something cosy" no longer rules out half the catalogue.

**Discover.**

- One search box that works out which title you mean: the start of a name, a misspelling ("intersteller"), another name it's known by ("kimi no na wa"), an actor or director ("miyazaki"), a year or kind ("titanic 1997", "hospital k-drama"), or what happens in it ("man stranded on mars").
- Predictions appear as you type, each saying why it matched, and the top one completes inline (Tab or → on the web, "Complete" on Android). A clear winner is shown as the best match, and people get their own cards.
- Recent searches stay on the device. Explore keeps the country, language and genre filters for browsing.

**Later** (spec §5.4 and §19): emotional journeys, more providers and languages, and moving off the laptop when the audience outgrows it.

## Principles

Emotion before popularity. Global by design. Local inference. No piracy. Privacy by design:
raw mood text is not stored unless the user opts in. VibeAI never invents plot details.

## Licences

- Application code: AGPL-3.0.
- Documentation and the mood taxonomy: CC BY 4.0.
- Imported data keeps its source licence, recorded in `data_sources`.
- Model weights have their own licences; the ones in use are listed in [docs/licences.md](docs/licences.md).
