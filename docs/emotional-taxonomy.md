# Emotional taxonomy (v1.0)

VibeAI describes how a title *feels* with 18 attributes, each scored 0–10. A profile is an
**interpretation**, not a fact about the title, and never a judgement about the viewer. Clients label
unverified profiles "interpretation".

| Attribute | 0 means | 10 means |
|---|---|---|
| comfort | unsettling | a warm blanket |
| romance | none | love story at the centre |
| nostalgia | none | strongly evokes the past |
| hopefulness | bleak | leaves you hopeful |
| happiness | joyless | joyful throughout |
| humour | none | constantly funny |
| sadness | none | deeply sad |
| heaviness | light | emotionally draining |
| suspense | none | edge of the seat |
| fear | none | frightening |
| excitement | calm | thrilling |
| inspiration | none | motivating, uplifting |
| tension | relaxed | relentlessly tense |
| warmth | cold | tender, kind |
| melancholy | none | wistful, bittersweet |
| intensity | gentle | overwhelming |
| pacing | slow | fast |
| complexity | simple | demanding, layered |

## Where profiles come from

`title_emotional_profiles.method` records the source, in order of trust:

| Method | How | `verified` |
|---|---|---|
| `manual` | Curated by hand (the dev seed) | yes |
| `community` | Reserved for aggregated community input (later phase) | after review |
| `ai` | The local model reads the title's synopsis and genres, blended 60 % model / 40 % rules | no |
| `rules` | Genre priors plus synopsis keywords (`RuleProfiler`) | no |

Rule profiles are created at startup for every title without one, so every title can be ranked.
They are coarse: a genre prior can call a dark comedy "comforting". AI profiles refine them in the
background (see `MOODORA_ENRICH_JOBS` in [api.md](api.md)). Enrichment never overwrites a manual or verified profile.

## How a mood becomes wishes

The interpretation separates **current mood** (how the person feels) from **desired mood** (how they
want to feel); ranking uses the desired mood. Desired moods and things to avoid map to wishes on
attributes, for example:

- *comforting* → comfort ≥ 7, warmth ≥ 6, heaviness ≤ 4, tension ≤ 4
- *hopeful* → hopefulness ≥ 7, inspiration ≥ 4, heaviness ≤ 6
- *motivated* → inspiration ≥ 7, hopefulness ≥ 6
- avoid *depressing* → sadness ≤ 5, heaviness ≤ 5; avoid *scary* → fear ≤ 3
- intensity *low* → intensity ≤ 5, heaviness ≤ 5

The full lists are `DESIRED` and `AVOID` in `backend/.../vibeai/Emotions.java`.

A title's mood score is how far its profile falls short of those ranges.

## Ranking

Hard filters first: format, country and language the person named. If nothing matches, the format is
loosened, then country and language, and the response's `note` says so. Candidates then score:

| Component | Weight |
|---|---|
| Mood fit (shortfall against the wishes) | 0.35 |
| Semantic similarity of the request to the title (embeddings) | 0.25 |
| Requested genres | 0.25 |
| Ending fit | 0.12 |
| Feels like what the person enjoyed (signed in, 2+ enjoyed titles) | 0.12 |
| Fits the time available (when they said how long they have) | 0.10 |
| Personal taste: languages, countries, genres | 0.08 |
| Popularity within its source (reversed for hidden gems) | 0.07 |

A known tragic ending is excluded when a happy one was asked for, and the reverse. Unless a country
was named, at most three titles come from one country. Signed-in users never see titles they
watched, rated, disliked or marked "not my mood".

### Personalisation

While personalisation is on, VibeAI averages the profiles of titles the person enjoyed (liked in Mood AI,
saved, or rated 8 or more) and of titles they turned down ("dislike", "not my mood"). Picks that feel like the
first rise; picks that feel very like the second sink. When a pick's profile is within about one point per
attribute of an enjoyed title, the card says "Because you enjoyed …". Switching personalisation off stops all of
this at once, and clearing recommendation history removes the signals.

### Time-aware picks

"I have 90 minutes", "under 2 hours" or "something short" set `max_minutes`. Films that run more than ten minutes
over are left out; series fit an episode at a time. Titles whose length is known to fit rank above those whose
length is unknown.

### Hidden gems

Providers measure popularity on different scales, so a title is "lesser-known" relative to others from the same
source: between the 8th and 60th percentile (the very bottom is often thin data). Sources with fewer than 200
titles, such as the hand-curated seed, can't be compared within and never count as hidden gems. Asking for
"underrated" or "hidden gems" applies this as a filter and favours the less-known end; the home row also prefers
titles whose profile was written by the model or by hand over coarse rule-based ones.

## Explanations

Each result has an instant note built from its profile ("Romantic, warm and hopeful — suits wanting to
feel hopeful."). `POST /ai/explain` then asks the local model for notes on up to four titles that have a
synopsis. The model sees only the synopsis, genres and traits, and every note is checked before use:
no spoiler words, no health or diagnosis language, 20–200 characters, and it must not name another
title in the list. A rejected note leaves the instant one in place.

## Model choices

- Interpretation, profiles and notes: `qwen3:4b` (Q4, Apache-2.0) through Ollama, with its thinking mode off. It
  fills 4 GB of VRAM, so the embedding model runs on the CPU.
- Embeddings: `paraphrase-multilingual` (768 dimensions, Apache-2.0), so requests and synopses in different
  languages share one space.
