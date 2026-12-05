-- Phase 3: accounts, sessions, lists, notes.
-- Data minimisation (spec §17): a username and a password are all an account needs. Email stays optional
-- and unused until a feature genuinely requires it (e.g. password recovery).

ALTER TABLE users ADD COLUMN username TEXT NOT NULL;
CREATE UNIQUE INDEX users_username_key ON users (lower(username));
ALTER TABLE users DROP COLUMN deleted_at; -- accounts are erased, not soft-deleted

-- Opaque bearer tokens. Only a SHA-256 hash is stored, so a database leak does not leak live sessions.
CREATE TABLE auth_tokens (
    id            BIGSERIAL PRIMARY KEY,
    user_id       BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash    BYTEA NOT NULL UNIQUE,
    client        TEXT,                                    -- "web" / "android", for the sessions list
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_used_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    expires_at    TIMESTAMPTZ NOT NULL
);
CREATE INDEX auth_tokens_user ON auth_tokens (user_id);

ALTER TABLE watchlists ADD COLUMN public_id UUID NOT NULL UNIQUE DEFAULT gen_random_uuid();
CREATE UNIQUE INDEX watchlists_one_default ON watchlists (user_id) WHERE is_default;
CREATE UNIQUE INDEX watchlists_user_name ON watchlists (user_id, lower(name));
CREATE INDEX watchlist_items_title ON watchlist_items (title_id);

-- A note belongs to the person and the title, not to whichever list the title sits in.
ALTER TABLE watchlist_items DROP COLUMN note;
CREATE TABLE user_notes (
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    note        TEXT NOT NULL CHECK (length(note) <= 2000),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, title_id)
);

-- One "watched" mark per title; re-watches can be modelled later without changing the API.
CREATE UNIQUE INDEX watch_history_user_title ON watch_history (user_id, title_id);

ALTER TABLE user_preferences
    ADD CONSTRAINT user_preferences_ending CHECK (ending_preference IN ('happy', 'bittersweet', 'tragic', 'ambiguous'));
