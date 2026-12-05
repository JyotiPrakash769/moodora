-- MOODORA core schema (spec §11). Provider-independent: every imported fact
-- can be traced back to a data_sources row.

CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS vector;

-- ---------------------------------------------------------------- reference

CREATE TABLE data_sources (
    id                  BIGSERIAL PRIMARY KEY,
    code                TEXT NOT NULL UNIQUE,          -- e.g. 'wikidata', 'tvmaze', 'moodora-seed'
    name                TEXT NOT NULL,
    api_or_dataset      TEXT,
    licence             TEXT NOT NULL,
    attribution         TEXT,
    commercial_use      BOOLEAN NOT NULL DEFAULT FALSE,
    caching_allowed     BOOLEAN NOT NULL DEFAULT FALSE,
    artwork_rights      TEXT,
    update_frequency    TEXT,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE countries (
    code    CHAR(2) PRIMARY KEY,                        -- ISO 3166-1 alpha-2
    name    TEXT NOT NULL
);

CREATE TABLE languages (
    code    TEXT PRIMARY KEY,                           -- ISO 639-1 / 639-3 / BCP 47
    name    TEXT NOT NULL,
    native_name TEXT
);

CREATE TABLE genres (
    id      SERIAL PRIMARY KEY,
    slug    TEXT NOT NULL UNIQUE,
    name    TEXT NOT NULL
);

-- ---------------------------------------------------------------- catalogue

CREATE TABLE titles (
    id                  BIGSERIAL PRIMARY KEY,
    public_id           UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    content_type        TEXT NOT NULL CHECK (content_type IN
                           ('movie','series','web_series','drama','anime_series','anime_film',
                            'animated_film','animated_series','documentary','short')),
    original_title      TEXT NOT NULL,
    international_title TEXT,
    synopsis            TEXT,
    release_date        DATE,
    release_year        SMALLINT,
    country_code        CHAR(2) REFERENCES countries(code),
    original_language   TEXT REFERENCES languages(code),
    runtime_minutes     SMALLINT,
    episode_minutes     SMALLINT,
    season_count        SMALLINT,
    episode_count       INTEGER,
    content_rating      TEXT,
    poster_url          TEXT,
    backdrop_url        TEXT,
    trailer_url         TEXT,
    production_info     TEXT,
    popularity          REAL NOT NULL DEFAULT 0,
    source_id           BIGINT REFERENCES data_sources(id),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX titles_original_trgm ON titles USING gin (original_title gin_trgm_ops);
CREATE INDEX titles_intl_trgm     ON titles USING gin (international_title gin_trgm_ops);
CREATE INDEX titles_type_year     ON titles (content_type, release_year);

CREATE TABLE title_aliases (
    id          BIGSERIAL PRIMARY KEY,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    alias       TEXT NOT NULL,
    language    TEXT REFERENCES languages(code),
    region      CHAR(2) REFERENCES countries(code)
);
CREATE INDEX title_aliases_trgm ON title_aliases USING gin (alias gin_trgm_ops);

CREATE TABLE title_genres (
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    genre_id    INTEGER NOT NULL REFERENCES genres(id),
    PRIMARY KEY (title_id, genre_id)
);

CREATE TABLE title_languages (                         -- available audio/subtitle languages
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    language    TEXT NOT NULL REFERENCES languages(code),
    kind        TEXT NOT NULL CHECK (kind IN ('audio','subtitle')),
    PRIMARY KEY (title_id, language, kind)
);

CREATE TABLE people (
    id          BIGSERIAL PRIMARY KEY,
    name        TEXT NOT NULL,
    native_name TEXT,
    source_id   BIGINT REFERENCES data_sources(id)
);
CREATE INDEX people_name_trgm ON people USING gin (name gin_trgm_ops);

CREATE TABLE title_people (
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    person_id   BIGINT NOT NULL REFERENCES people(id),
    role        TEXT NOT NULL CHECK (role IN ('cast','director','creator','writer','producer')),
    character   TEXT,
    billing     SMALLINT,
    PRIMARY KEY (title_id, person_id, role)
);

CREATE TABLE external_ids (
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    provider    TEXT NOT NULL,                          -- 'wikidata', 'tvmaze', 'anilist', 'tmdb', ...
    external_id TEXT NOT NULL,
    PRIMARY KEY (provider, external_id)
);

CREATE TABLE title_ratings (                            -- third-party ratings with attribution
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    source_id   BIGINT NOT NULL REFERENCES data_sources(id),
    score       NUMERIC(4,2) NOT NULL,
    scale_max   NUMERIC(4,2) NOT NULL,
    vote_count  INTEGER,
    fetched_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (title_id, source_id)
);

-- ---------------------------------------------------------------- emotion + vectors

-- Scores 0–10. `verified` = false means AI-generated interpretation, not fact (spec §4.4).
CREATE TABLE title_emotional_profiles (
    title_id        BIGINT PRIMARY KEY REFERENCES titles(id) ON DELETE CASCADE,
    comfort         SMALLINT, romance SMALLINT, nostalgia SMALLINT, hopefulness SMALLINT,
    happiness       SMALLINT, humour SMALLINT, sadness SMALLINT, heaviness SMALLINT,
    suspense        SMALLINT, fear SMALLINT, excitement SMALLINT, inspiration SMALLINT,
    tension         SMALLINT, warmth SMALLINT, melancholy SMALLINT, intensity SMALLINT,
    pacing          SMALLINT, complexity SMALLINT,
    ending_tone     TEXT CHECK (ending_tone IN ('happy','bittersweet','tragic','ambiguous','open')),
    verified        BOOLEAN NOT NULL DEFAULT FALSE,
    method          TEXT NOT NULL DEFAULT 'manual',     -- 'manual' | 'ai' | 'community'
    taxonomy_version TEXT NOT NULL DEFAULT '0.1',
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- 384 dims = all-MiniLM-L6-v2 / multilingual-MiniLM; change with a migration if the model changes.
CREATE TABLE title_embeddings (
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    model       TEXT NOT NULL,
    embedding   vector(384) NOT NULL,
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (title_id, model)
);
CREATE INDEX title_embeddings_hnsw ON title_embeddings USING hnsw (embedding vector_cosine_ops);

-- ---------------------------------------------------------------- where to watch

CREATE TABLE streaming_providers (
    id          SERIAL PRIMARY KEY,
    slug        TEXT NOT NULL UNIQUE,
    name        TEXT NOT NULL,
    homepage    TEXT,
    logo_url    TEXT
);

CREATE TABLE title_availability (
    id          BIGSERIAL PRIMARY KEY,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    provider_id INTEGER NOT NULL REFERENCES streaming_providers(id),
    country     CHAR(2) NOT NULL REFERENCES countries(code),
    offer_type  TEXT NOT NULL CHECK (offer_type IN ('subscription','free','ads','rent','buy')),
    url         TEXT,
    verified    BOOLEAN NOT NULL DEFAULT FALSE,
    source_id   BIGINT REFERENCES data_sources(id),
    checked_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (title_id, provider_id, country, offer_type)
);

-- ---------------------------------------------------------------- users

CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    public_id       UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    email           TEXT UNIQUE,                       -- optional: minimal data by design
    display_name    TEXT,
    password_hash   TEXT,                              -- argon2id / bcrypt, never plain text
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at      TIMESTAMPTZ
);

CREATE TABLE user_preferences (
    user_id                 BIGINT PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    personalisation_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    save_mood_history       BOOLEAN NOT NULL DEFAULT FALSE,
    preferred_languages     TEXT[] NOT NULL DEFAULT '{}',
    favourite_countries     CHAR(2)[] NOT NULL DEFAULT '{}',
    favourite_genres        TEXT[] NOT NULL DEFAULT '{}',
    ending_preference       TEXT,
    region                  CHAR(2),
    reduced_motion          BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE watchlists (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    name        TEXT NOT NULL,
    is_default  BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE watchlist_items (
    id              BIGSERIAL PRIMARY KEY,
    watchlist_id    BIGINT NOT NULL REFERENCES watchlists(id) ON DELETE CASCADE,
    title_id        BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    note            TEXT,
    added_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (watchlist_id, title_id)
);

CREATE TABLE user_ratings (
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    rating      SMALLINT NOT NULL CHECK (rating BETWEEN 1 AND 10),
    rated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, title_id)
);

CREATE TABLE watch_history (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    watched_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- ---------------------------------------------------------------- VibeAI sessions

CREATE TABLE recommendation_sessions (
    id              BIGSERIAL PRIMARY KEY,
    public_id       UUID NOT NULL UNIQUE DEFAULT gen_random_uuid(),
    user_id         BIGINT REFERENCES users(id) ON DELETE CASCADE,  -- null = anonymous
    request_text    TEXT,                                           -- stored only if user opted in
    interpretation  JSONB NOT NULL,
    result_title_ids BIGINT[] NOT NULL DEFAULT '{}',
    model           TEXT,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE recommendation_feedback (
    id          BIGSERIAL PRIMARY KEY,
    session_id  BIGINT NOT NULL REFERENCES recommendation_sessions(id) ON DELETE CASCADE,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    signal      TEXT NOT NULL CHECK (signal IN ('like','dislike','skip','saved','watched','not_my_mood')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
