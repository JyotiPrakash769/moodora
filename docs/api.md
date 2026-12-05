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

### Accounts

Personal endpoints need `Authorization: Bearer <token>`. Without one they return 401.
`POST /auth/login` and `/auth/register` allow 10 requests a minute per IP, and `/ai/**` allows 20. Over the limit the server returns 429 with `Retry-After`.

| Method | Path | Notes |
|---|---|---|
| POST | `/auth/register` | `{ username, password, displayName?, client }`. Username `[A-Za-z0-9_.-]{3,30}`, unique ignoring case. Password 8–128 characters. Returns 201 `{ token, expiresAt, user }`, or 409 if the username is taken |
| POST | `/auth/login` | `{ username, password, client }` → `{ token, expiresAt, user }`. Returns 401 with the same message whether the username or the password is wrong |
| POST | `/auth/logout?everywhere` | Revokes this token, or with `everywhere=true` every token on the account. Returns 204 |
| GET / PATCH | `/users/me` | `{ id, username, displayName, createdAt }`. PATCH `{ displayName }` |
| POST | `/users/me/password` | `{ currentPassword, newPassword }`. Signs out every other device |
| DELETE | `/users/me` | Body `{ password }`. Permanently erases the account and all its data. Returns 403 if the password is wrong |
| GET | `/users/me/export` | Everything stored about the user, as a JSON download |
| GET / PUT | `/users/me/preferences` | `{ personalisationEnabled, saveMoodHistory, preferredLanguages, favouriteCountries, favouriteGenres, endingPreference, region, reducedMotion }`. Turning off `saveMoodHistory` also deletes the stored history |
| GET | `/users/me/sessions` | Signed-in devices: client, created, last used, and whether it is the current one |
| DELETE | `/users/me/recommendation-history` | Clears stored mood history |
| GET | `/users/me/for-you?size` | `{ personalised, because, items }`. Leaves out titles already saved, watched or rated |

### Library

| Method | Path | Notes |
|---|---|---|
| GET | `/watchlist?list` | The default list, or `list={listId}` → `{ list, lists, items }`. Each item has its title, watched state, rating and note |
| POST | `/watchlist` | `{ titleId, listId? }`. Idempotent |
| DELETE | `/watchlist/{titleId}?list` | Removes the title from that list |
| GET / POST | `/watchlist/lists` | POST `{ name }`. At most 50 lists; returns 409 if the name already exists |
| PATCH / DELETE | `/watchlist/lists/{listId}` | Rename or delete. The default list can't be deleted |
| GET | `/library/titles/{titleId}` | `{ inWatchlist, lists, watched, watchedAt, rating, note }` |
| PUT / DELETE | `/library/titles/{titleId}/watched` | Removing the watched mark also clears the rating |
| PUT / DELETE | `/library/titles/{titleId}/rating` | `{ rating }` from 1 to 10 (half stars). Rating a title also marks it watched |
| PUT / DELETE | `/library/titles/{titleId}/note` | `{ note }` up to 2,000 characters. Only the user can see it |
| GET | `/library/watched?page&size` | Watched history, newest first |

## Planned

| Phase | Endpoints |
|---|---|
| 4 | `POST /ai/recommend`, `POST /ai/feedback`, `GET /ai/similar/{titleId}` |
