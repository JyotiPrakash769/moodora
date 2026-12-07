-- A synthetic catalogue for CI, where the database starts with only the seed titles. Applied by
-- .github/workflows/ci.yml after the migrations; never run it against a real database.
-- 480 titles from 12 archetypes (40 each), enough for one source to get popularity percentiles (200+ titles),
-- with the countries, languages, formats, runtimes and emotional profiles the API tests ask for.

INSERT INTO data_sources (code, name, licence, attribution)
VALUES ('ci-sample', 'CI sample catalogue', 'CC0-1.0', 'Synthetic test data')
ON CONFLICT (code) DO NOTHING;

CREATE TEMP TABLE archetype (
    n int, content_type text, country char(2), lang text, genres text[], runtime int, episode int,
    comfort int, romance int, hopefulness int, happiness int, humour int, sadness int, heaviness int,
    suspense int, fear int, tension int, warmth int, melancholy int, intensity int, ending text
);
INSERT INTO archetype VALUES
 (0,  'movie',          'US','en', '{romance,comedy}',  95, NULL, 7,8,8,7,5,2,2, 1,0,2,8,2,4,'happy'),
 (1,  'drama',          'KR','ko', '{romance,drama}', NULL,  60, 8,7,7,6,4,3,3, 2,0,3,8,3,4,'happy'),
 (2,  'movie',          'IN','ml', '{romance,drama}',  140, NULL, 7,8,8,6,3,3,3, 2,0,3,8,3,5,'happy'),
 (3,  'movie',          'FR','fr', '{comedy}',          88, NULL, 6,2,6,7,8,1,1, 1,0,2,6,1,3,'happy'),
 (4,  'movie',          'GB','en', '{comedy,family}',   92, NULL, 7,1,6,7,8,1,1, 1,0,1,7,1,3,'happy'),
 (5,  'anime_series',   'JP','ja', '{animation,comedy}', NULL, 24, 7,2,6,7,7,1,1, 1,0,2,7,2,3,'happy'),
 (6,  'movie',          'DE','de', '{drama}',          120, NULL, 2,2,2,1,1,8,8, 3,1,6,3,7,8,'tragic'),
 (7,  'movie',          'ES','es', '{thriller,crime}', 110, NULL, 1,1,2,2,1,3,6, 8,4,8,2,2,8,'ambiguous'),
 (8,  'series',         'US','en', '{drama,family}',  NULL,  45, 7,3,8,6,4,3,3, 2,0,3,8,3,4,'happy'),
 (9,  'movie',          'BR','pt', '{romance,comedy}',  99, NULL, 7,8,8,7,6,2,2, 1,0,2,8,2,4,'happy'),
 (10, 'movie',          'IT','it', '{drama,romance}',  105, NULL, 6,7,8,6,3,3,3, 2,0,3,7,4,5,'happy'),
 (11, 'drama',          'TH','th', '{romance}',       NULL,  50, 8,8,7,7,5,2,2, 1,0,2,8,2,4,'happy');

INSERT INTO titles (content_type, original_title, synopsis, release_year, country_code, original_language,
                    runtime_minutes, episode_minutes, popularity, source_id)
SELECT a.content_type, format('CI sample %s', i),
       format('A synthetic %s used only by automated tests.', a.content_type),
       1990 + i % 35, a.country, a.lang, a.runtime, a.episode,
       ((i * 37) % 100)::real, (SELECT id FROM data_sources WHERE code = 'ci-sample')
FROM generate_series(1, 480) AS i JOIN archetype a ON a.n = i % 12;

INSERT INTO external_ids (title_id, provider, external_id)
SELECT id, 'ci-sample', original_title FROM titles WHERE source_id = (SELECT id FROM data_sources WHERE code = 'ci-sample');

INSERT INTO title_genres (title_id, genre_id)
SELECT t.id, g.id
FROM titles t
JOIN archetype a ON a.n = (substring(t.original_title FROM '\d+$'))::int % 12
JOIN genres g ON g.slug = ANY (a.genres)
WHERE t.source_id = (SELECT id FROM data_sources WHERE code = 'ci-sample');

INSERT INTO title_emotional_profiles (title_id, comfort, romance, nostalgia, hopefulness, happiness, humour, sadness,
    heaviness, suspense, fear, excitement, inspiration, tension, warmth, melancholy, intensity, pacing, complexity,
    ending_tone, verified, method)
SELECT t.id, a.comfort, a.romance, 2, a.hopefulness, a.happiness, a.humour, a.sadness, a.heaviness, a.suspense,
       a.fear, 3, 3, a.tension, a.warmth, a.melancholy, a.intensity, 5, 4, a.ending, false, 'ai'
FROM titles t
JOIN archetype a ON a.n = (substring(t.original_title FROM '\d+$'))::int % 12
WHERE t.source_id = (SELECT id FROM data_sources WHERE code = 'ci-sample');
