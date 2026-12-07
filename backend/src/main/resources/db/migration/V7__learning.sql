-- Phase 8: learning from you.
-- "Start fresh" sets this; anything the person did before it no longer teaches the recommender. Their ratings,
-- lists and watch history themselves are kept: they are the person's own records, not the model's.
ALTER TABLE user_preferences ADD COLUMN learning_reset_at TIMESTAMPTZ;
