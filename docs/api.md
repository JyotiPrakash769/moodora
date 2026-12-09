# MOODORA API v1

Base path: `/api/v1`. `posterUrl` is present only when the supplying provider allows display; `posterThumbUrl` is a card-sized rendition of the same image (or the same URL when the provider offers none), for lists and rows. JSON throughout. Errors use RFC 9457 problem details (`{ "status", "detail" }`).
The website and Android app use exactly these contracts (`web/src/api.ts`, `android/.../data/Models.kt`).

## Implemented

| Method | Path | Notes |
|---|---|---|
| GET | `/meta` | Connectivity check: name, apiVersion, serverTime |
| GET | `/titles?type&country&language&genre&yearFrom&yearTo&sort&page&size` | Paged. `type=anime` groups anime films and series. `sort` is `popular`, `newest` or `oldest`. `size` ≤ 100 |
| GET | `/titles/search?q&limit` | Trigram + substring over original/international titles, aliases, people |
| GET | `/discover?q&limit` | Discover: finds the title someone means (below). `limit` ≤ 50, default 24 |
| GET | `/discover/suggest?q&limit` | As-you-type predictions, names and people only. `limit` ≤ 12, default 8 |
| GET | `/titles/{id}` | `id` is the public UUID. Includes `people`, `sources` (name, licence, link; clients must display these) and `emotionalProfile` (0–10 scores, `verified` flag) |
| GET | `/facets` | Formats, countries, languages and genres that have titles, with counts, plus the year range |
| GET | `/genres` | Slug + name |
| POST | `/ai/mood/interpret` | `{ "text": "..." }` → structured interpretation (below). 503 if VibeAI is offline |

### Discover

`GET /discover?q=…` matches the query against every name a title has (original, international and aliases, ignoring accents, punctuation and a leading "the"), its people, and, for descriptions of three or more words, its synopsis and its embedding when VibeAI is running. A year ("titanic 1997") and a kind ("anime", "k-drama", "series") in the query boost matching titles without being required.

```json
{
  "query": "intersteller",
  "best": { "title": { "id": "…", "title": "Interstellar", "year": 2014, "…": "…" }, "match": "spelling", "why": "Close to “Interstellar”", "score": 0.761 },
  "results": [],
  "people": [],
  "correction": "Interstellar",
  "understood": { "year": null, "types": [], "story": false }
}
```

For "miyazaki", `results` are Hayao Miyazaki's films, each with `"match": "person", "why": "Directed by Hayao Miyazaki"`, and `people` lists `{ "name": "Hayao Miyazaki", "roles": ["director"], "titles": 12, "knownFor": ["Spirited Away", "Princess Mononoke", "My Neighbor Totoro"] }`.

`match` is `title`, `alias`, `spelling`, `words` (a description shares words with the title), `person` or `story`; `why` says it in words. `best` is set only when one title clearly stands out, and is not repeated in `results`. `correction` is the title Discover went with when the query looked misspelled. `/discover/suggest` returns a plain list of the same hits.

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
  "max_minutes": 90,
  "hidden_gems": false,
  "clarification": null,
  "engine": "llm"
}
```

`engine` says whether the local model or the rule-based fallback produced the interpretation.
`max_minutes` (the time someone said they have) and `hidden_gems` ("underrated", "lesser-known") come only from
explicit words in the request, never from the model's guesswork.

### VibeAI recommendations

Works signed out. Signed in, results are personalised (unless switched off in preferences) and the request is
kept in mood history only when `saveMoodHistory` is on. See [emotional-taxonomy.md](emotional-taxonomy.md) for how ranking works.

| Method | Path | Notes |
|---|---|---|
| POST | `/ai/recommend` | `{ text (≤ 2000), size? (≤ 24, default 12) }` → `{ sessionId, interpretation, items, personalised, semantic, note, want }`. Each item: `{ title, explanation, explanationSource ("template" \| "ai"), feel, feelVerified, saved, because }`; `because` names a title the person enjoyed that feels much like this one, or is null. If the interpretation asks a `clarification`, `items` is empty. 503 if VibeAI is offline |
| POST | `/ai/explain` | `{ want, titleIds (≤ 8) }` → `{ explanations: { titleId: text } }`. Model-written, spoiler-checked notes for up to four titles that have a synopsis. Pass `want` from the recommend response. Takes 10–20 s; an empty map means keep the instant notes. Never an error |
| POST | `/ai/feedback` | `{ titleId, signal (like \| dislike \| not_my_mood \| saved \| watched \| skip), sessionId?, undo? }` → 204. Signed out, it is acknowledged and dropped. `like`, `dislike` and `not_my_mood` shape later results while personalisation is on |
| GET | `/ai/similar/{titleId}?size` | `{ items: [{ title, sharedFeel }] }`: titles with a similar emotional profile and synopsis, with the traits they share |
| GET | `/ai/history` | Signed in. Stored mood requests: `[{ id, text, createdAt, results }]` |
| DELETE | `/ai/history/{id}` | Signed in. Forgets one request. 204 |
| POST | `/ai/transcribe` | Voice input. Body: a WAV recording (`Content-Type: audio/wav`), 16-bit PCM, 8–48 kHz, up to 30 s and 2 MB → `{ text }`. Send the text to `/ai/recommend` as usual. 422 with a readable `detail` for silence, no words or a bad file; 413 if too large; 503 if speech recognition is offline. The audio is never stored or logged |
| GET | `/ai/hidden-gems?size` | `{ personalised, items: [{ title, feel, feelVerified, because }] }`: lesser-known titles (by popularity within their own source), shaped by taste when signed in. Varies a little each day |
| POST | `/ai/couple` | Couple Mode. `{ first: { name?, text }, second: { name?, text }, size? (≤ 24, default 12) }`. Names ≤ 30 letters, spaces, `.'-`; text ≤ 1000 → `{ first, second, items, personalised, semantic, note, want, clarification, clarificationFor }`. `first`/`second` are the two interpretations. Each item: `{ title, explanation, explanationSource, feel, feelVerified, saved, suits ("both" \| "first" \| "second"), fitFirst, fitSecond, because }`. If either request needs a clarification, `items` is empty and `clarificationFor` says whose. Personalised for the signed-in person; never kept in mood history. 503 if VibeAI is offline |
| GET | `/ai/feels-like?size` | Signed in. `{ basedOn, items: [{ title, sharedFeel }] }`: titles that feel like the one the person most recently liked, saved or rated 8+. 204 when there is nothing to go on or personalisation is off |

`semantic` is false when embeddings were unavailable and ranking used profiles and genres only. `note` explains
any loosened filter ("Nothing from there matched yet, so these come from elsewhere.").

#### Background enrichment

The backend fills in emotional profiles and embeddings in the background, pausing while anyone is using Mood AI.
Set `MOODORA_ENRICH_JOBS` to a comma-separated list: `embeddings`, `profiles:ai` and `profiles:rules`, each with an
optional `:limit=N` (for example `embeddings,profiles:ai:limit=200`). Rule profiles for new titles are made on every
start (`moodora.enrich.rules-on-startup`).

### Accounts

Personal endpoints need `Authorization: Bearer <token>`. Without one they return 401.
`POST /auth/login` and `/auth/register` allow 10 requests a minute per IP, and `POST /ai/**` allows 20. Over the limit the server returns 429 with `Retry-After`.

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
| GET | `/users/me/taste` | What VibeAI has learned: `{ personalisation, stage, titles, enjoys, avoids, genres, fewerGenres, languages, countries, since }`. `stage` is a plain phrase ("Getting to know your taste"), "Off" when personalisation is off, or "Nothing yet"; `since` is the last "Start fresh", or null |
| DELETE | `/users/me/taste` | Start fresh: reactions before now stop shaping picks. Lists, ratings and history are kept. 204 |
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
