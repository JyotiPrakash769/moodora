# Data sources

MOODORA imports metadata through provider adapters (`backend/src/main/java/app/moodora/ingest`).
Each provider has a row in `data_sources` that records its licence and terms. Every imported title
keeps the provider's id in `external_ids`, so attribution follows the data onto every title page.

Terms were read on 2026-12-05 from each provider's own pages. Check them again before a public
release. This is a record of what the terms say, not legal advice.

| Provider | Used for | Licence | Attribution | Images |
|---|---|---|---|---|
| Wikidata | Films from any country or language: titles in the original script, year, runtime, genres, directors, cast | CC0 1.0 | Not required; credited as a courtesy | Not imported. Commons files have individual licences. |
| TVmaze | Series, dramas, anime and animated series, documentaries: synopsis, genres, episode length | CC BY-SA 4.0 | Link back to TVmaze for each show (title pages link to the show) | Shown. The API docs permit hotlinking and indefinite caching. They don't state image copyright, so posters are credited "Poster via TVmaze". |
| MOODORA seed | Development titles and emotional profiles | CC BY 4.0 | MOODORA contributors | None |

**Share-alike.** TVmaze data is CC BY-SA 4.0. Any export or redistribution of the catalogue that
includes TVmaze-derived fields must keep that licence (`data_sources.share_alike`).

**Artwork.** `data_sources.display_artwork` controls whether a provider's poster URLs reach the
clients at all. It is the single switch to turn a provider's images off.

**Not yet used**

- **AniList.** Its terms and rate-limit pages couldn't be read (HTTP 403) on 2026-12-05. Confirm its
  terms before adding an adapter. Anime currently comes from Wikidata (films) and TVmaze (series).
- **TMDB.** Its terms restrict commercial use. Leave it out unless MOODORA stays non-commercial and
  its attribution rules are met.

## How a title is matched across providers

1. The same provider and external id updates that title in place.
2. Otherwise, a title with the same name within a year is merged, as long as both are films or both
   are series. The name can match the original title, the international title or an alias. A merge
   only fills empty fields: curated or earlier data is never overwritten.
3. Otherwise a new title is created.

Co-productions are credited to a single market. A film listing the US or UK goes to that market.
Otherwise it goes to the market of the job that imported it. A country job skips films credited
elsewhere, and they arrive through their own market's job.

## Running imports

Imports run from the command line, not over HTTP: nothing on the public API can trigger them
until accounts and roles exist (Phase 3).

```powershell
cd backend
./gradlew bootRun --args="--spring.main.web-application-type=none --moodora.ingest.jobs=wikidata:films:country=IN:limit=200,wikidata:films:lang=or:limit=60:minSitelinks=2,tvmaze:index:from=0:to=420:minWeight=88"
```

Set `MOODORA_CONTACT` to a project URL or contact page first. Wikimedia's User-Agent policy asks
automated clients to identify how to reach their operator.

| Job | Meaning |
|---|---|
| `wikidata:films:country=XX[:limit=N][:minSitelinks=N][:from=YYYY][:to=YYYY]` | Most-linked films from country XX (ISO 3166-1 alpha-2). Add `:class=film` to rank plain films only, which the largest markets (US, GB) need to stay under the query service's 60 s limit, e.g. `country=US:class=film:limit=400:minSitelinks=45`. `:from`/`:to` filter by release year but are slow on large markets. |
| `wikidata:films:lang=xx[:limit=N][:minSitelinks=N]` | Films in original language xx (ISO 639), e.g. `or` for Odia |
| `tvmaze:index[:from=P][:to=P][:minWeight=W]` | Walks TVmaze's show index and keeps shows with a follower weight of at least W |

Each run is logged in `ingestion_runs`, with counts of titles fetched, created, merged and failed.
Re-running a job is safe.
