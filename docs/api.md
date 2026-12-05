# MOODORA API v1

Base path: `/api/v1`. `posterUrl` is present only when the supplying provider allows display. JSON throughout. Errors use RFC 9457 problem details (`{ "status", "detail" }`).
The website and Android app use exactly these contracts (`web/src/api.ts`, `android/.../data/Models.kt`).

## Implemented

| Method | Path | Notes |
|---|---|---|
| GET | `/meta` | Connectivity check: name, apiVersion, serverTime |
| GET | `/titles?type&country&language&genre&yearFrom&yearTo&sort&page&size` | Paged. `type=anime` groups anime films and series. `sort` is `popular`, `newest` or `oldest`. `size` ≤ 100 |
| GET | `/titles/search?q&limit` | Trigram + substring over original/international titles, aliases, people |
| GET | `/titles/{id}` | `id` is the public UUID. Includes `people`, `sources` (name, licence, link; clients must display these) and `emotionalProfile` (0–10 scores, `verified` flag) |
| GET | `/facets` | Formats, countries, languages and genres that have titles, with counts, plus the year range |
| GET | `/genres` | Slug + name |
| POST | `/ai/mood/interpret` | `{ "text": "..." }` → structured interpretation (below). 503 if VibeAI is offline |

### Mood interpretation

```json
{
  "current_mood": "lonely",
  "desired_mood": "hopeful",
  "content_type": "movie",
  "genres": ["romance"],
  "countries": [],
  "languages": [],
  "intensity": "low",
  "ending": "happy",
  "avoid": ["depressing"],
  "spoilers": false,
  "clarification": null,
  "engine": "llm"
}
```

`engine` says whether the local model or the rule-based fallback produced the interpretation.

## Planned

| Phase | Endpoints |
|---|---|
| 3 | `POST /auth/register`, `/auth/login`, `/auth/logout`; `GET/PATCH /users/me`; `GET /users/me/preferences`; `GET/POST /watchlist`, `DELETE /watchlist/{id}`; `DELETE /users/me` (full data deletion) |
| 4 | `POST /ai/recommend`, `POST /ai/feedback`, `GET /ai/similar/{titleId}` |
