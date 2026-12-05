-- Phase 4: VibeAI MVP — emotional catalogue, semantic retrieval, feedback.

-- paraphrase-multilingual (50+ languages) produces 768-dim vectors. The table has never held rows,
-- so it is recreated rather than converted.
DROP TABLE title_embeddings;
CREATE TABLE title_embeddings (
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    model       TEXT NOT NULL,
    embedding   vector(768) NOT NULL,
    source_hash TEXT NOT NULL,                  -- hash of the embedded text: re-embed only when it changes
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (title_id, model)
);
CREATE INDEX title_embeddings_hnsw ON title_embeddings USING hnsw (embedding vector_cosine_ops);

-- 'rules' = derived from genres and synopsis wording; 'ai' = local model's reading of the synopsis.
-- Neither is verified: clients present both as an interpretation (spec §4.4).
ALTER TABLE title_emotional_profiles DROP CONSTRAINT IF EXISTS title_emotional_profiles_method_check;
ALTER TABLE title_emotional_profiles
    ADD CONSTRAINT title_emotional_profiles_method_check CHECK (method IN ('manual', 'rules', 'ai', 'community'));
UPDATE title_emotional_profiles SET taxonomy_version = '1.0' WHERE method = 'manual';
CREATE INDEX title_emotional_profiles_method ON title_emotional_profiles (method);

-- A user's latest reaction to a title in recommendations. Kept only while personalisation is on
-- and cleared with "clear recommendation history" (spec §5.3).
CREATE TABLE user_title_signals (
    user_id     BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title_id    BIGINT NOT NULL REFERENCES titles(id) ON DELETE CASCADE,
    signal      TEXT NOT NULL CHECK (signal IN ('like', 'dislike', 'not_my_mood')),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, title_id)
);

-- Sessions are stored only for signed-in users who opted into mood history, so user_id is required.
DELETE FROM recommendation_sessions WHERE user_id IS NULL;
ALTER TABLE recommendation_sessions ALTER COLUMN user_id SET NOT NULL;
CREATE INDEX recommendation_sessions_user ON recommendation_sessions (user_id, created_at DESC);
ALTER TABLE recommendation_feedback
    ADD CONSTRAINT recommendation_feedback_once UNIQUE (session_id, title_id, signal);
