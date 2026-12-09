-- Discover: a search that finds the title someone means from a fragment, a misspelling, an actor, a year or a
-- description of the story.

CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS fuzzystrmatch;

-- The form names are compared in: lower case, accents removed ("Amélie" = "amelie"), "&" read as "and", and
-- punctuation turned into single spaces ("Spider-Man: No Way Home" = "spider man no way home"). Other scripts pass
-- through unchanged. IMMUTABLE so it can be indexed; the dictionary is named explicitly for the same reason.
CREATE FUNCTION search_norm(text) RETURNS text
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
    RETURN btrim(regexp_replace(
        replace(lower(public.unaccent('public.unaccent'::regdictionary, $1)), '&', ' and '),
        '[][[:space:]!"#$%''()*+,./:;<=>?@\\^_`{|}~·・、。「」『』《》〈〉【】–—―‐‑’‘“”«»¡¿-]+', ' ', 'g'));

-- How alike two spellings are, 0..1, from the number of letters to change ("intersteller" → 0.92). Short words
-- are left to the other tests: one letter out of three is a different word.
CREATE FUNCTION spelling_similarity(a text, b text) RETURNS real
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
    RETURN CASE WHEN length(b) < 4 OR length(a) < 4 THEN 0
                ELSE 1 - public.levenshtein(left(a, 255), left(b, 255))::real / GREATEST(length(left(a, 255)), length(left(b, 255))) END;

-- How well a typed query (both already search_norm'ed) matches one name, 0..1:
--   1        the name itself
--   0.97     without a leading "the/a/an", or with the spaces ignored ("spiderman")
--   0.84+    the start of the name: what people type while searching
--   0.72+    the start of a later word ("knight" in "the dark knight")
--   < 0.72   a near spelling of the name or of its start, or trigram similarity
CREATE FUNCTION name_match(name text, q text) RETURNS real
    LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT
    RETURN CASE
        WHEN q = '' OR name = '' THEN 0
        WHEN name = q THEN 1.0
        WHEN regexp_replace(name, '^(the|a|an) ', '') = q OR replace(name, ' ', '') = replace(q, ' ', '') THEN 0.97
        WHEN name LIKE q || '%' OR regexp_replace(name, '^(the|a|an) ', '') LIKE q || '%'
             OR replace(name, ' ', '') LIKE replace(q, ' ', '') || '%'
            THEN 0.84 + 0.12 * length(q)::real / length(name)
        WHEN ' ' || name LIKE '% ' || q || '%' THEN 0.72 + 0.12 * length(q)::real / length(name)
        ELSE LEAST(0.71, GREATEST(
            0.85 * similarity(name, q),
            0.765 * strict_word_similarity(q, name),
            -- 0.92 alike (one letter in twelve) scores about 0.7; below 0.7 alike it's a different name.
            (0.5 + 0.95 * (spelling_similarity(name, q) - 0.7)) * (spelling_similarity(name, q) >= 0.7)::int,
            0.95 * (0.5 + 0.95 * (spelling_similarity(left(name, length(q)), q) - 0.7))
                 * (spelling_similarity(left(name, length(q)), q) >= 0.7)::int))
    END;

CREATE INDEX titles_original_norm_trgm ON titles USING gin (search_norm(original_title) gin_trgm_ops);
CREATE INDEX titles_intl_norm_trgm     ON titles USING gin (search_norm(international_title) gin_trgm_ops);
CREATE INDEX title_aliases_norm_trgm   ON title_aliases USING gin (search_norm(alias) gin_trgm_ops);
CREATE INDEX people_name_norm_trgm     ON people USING gin (search_norm(name) gin_trgm_ops);

-- Words of the story, for "the one where a man is stranded on Mars" when Mood AI's embeddings are unavailable.
CREATE INDEX titles_synopsis_fts ON titles USING gin (to_tsvector('english', COALESCE(synopsis, '')));
