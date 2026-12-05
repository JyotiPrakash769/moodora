-- Phase 2: provider-independent ingestion.
-- Terms checked 2026-12-05 against each provider's own pages; see docs/data-sources.md.

ALTER TABLE data_sources
    ADD COLUMN homepage        TEXT,
    ADD COLUMN display_artwork BOOLEAN NOT NULL DEFAULT FALSE,  -- clients get poster URLs only when TRUE
    ADD COLUMN share_alike     BOOLEAN NOT NULL DEFAULT FALSE;  -- derived data must keep the same licence


INSERT INTO data_sources (code, name, api_or_dataset, licence, attribution, commercial_use, caching_allowed,
                          artwork_rights, update_frequency, homepage, display_artwork, share_alike) VALUES
 ('wikidata', 'Wikidata', 'SPARQL query service', 'CC0 1.0', 'Not required (CC0); credited as a courtesy',
  TRUE, TRUE, 'Not imported: Commons files carry individual licences', 'weekly',
  'https://www.wikidata.org', FALSE, FALSE),
 ('tvmaze', 'TVmaze', 'REST API api.tvmaze.com', 'CC BY-SA 4.0', 'Link back to TVmaze for each show',
  TRUE, TRUE, 'API docs permit hotlinking and indefinite caching of images; image copyright not stated',
  'daily', 'https://www.tvmaze.com', TRUE, TRUE);

-- Attribution follows the data: every external id names the provider that supplied it.
ALTER TABLE external_ids
    ADD COLUMN url TEXT,
    ADD CONSTRAINT external_ids_provider_fk FOREIGN KEY (provider) REFERENCES data_sources(code);
CREATE INDEX external_ids_title ON external_ids (title_id);

-- Seed titles count as a source too, so detail pages can always list where data came from.
INSERT INTO external_ids (title_id, provider, external_id)
SELECT id, 'moodora-seed', id::text FROM titles WHERE source_id = (SELECT id FROM data_sources WHERE code = 'moodora-seed');

-- Fast duplicate detection across providers: normalised title + year.
CREATE INDEX titles_norm_year ON titles (lower(original_title), release_year);

CREATE TABLE ingestion_runs (
    id          BIGSERIAL PRIMARY KEY,
    provider    TEXT NOT NULL REFERENCES data_sources(code),
    job         TEXT NOT NULL,
    started_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at TIMESTAMPTZ,
    fetched     INTEGER NOT NULL DEFAULT 0,
    created     INTEGER NOT NULL DEFAULT 0,
    merged      INTEGER NOT NULL DEFAULT 0,
    failed      INTEGER NOT NULL DEFAULT 0,
    error       TEXT
);

-- More genres seen across providers.
INSERT INTO genres (slug, name) VALUES
 ('history','History'),('war','War'),('western','Western'),('musical','Musical'),('mythology','Mythology'),
 ('supernatural','Supernatural'),('legal','Legal'),('medical','Medical'),('food','Food'),('travel','Travel'),
 ('nature','Nature'),('espionage','Espionage'),('anime','Anime'),('reality','Reality'),('children','Children')
ON CONFLICT (slug) DO NOTHING;

-- More languages for regional cinema.
INSERT INTO languages (code, name, native_name) VALUES
 ('gu','Gujarati','ગુજરાતી'),('as','Assamese','অসমীয়া'),('ur','Urdu','اردو'),('id','Indonesian','Bahasa Indonesia'),
 ('vi','Vietnamese','Tiếng Việt'),('tl','Filipino','Filipino'),('pl','Polish','Polski'),('nl','Dutch','Nederlands'),
 ('sv','Swedish','Svenska'),('da','Danish','Dansk'),('no','Norwegian','Norsk'),('fi','Finnish','Suomi'),
 ('ru','Russian','Русский'),('uk','Ukrainian','Українська'),('he','Hebrew','עברית'),('el','Greek','Ελληνικά'),
 ('cs','Czech','Čeština'),('hu','Hungarian','Magyar'),('ro','Romanian','Română'),('yo','Yoruba','Yorùbá'),
 ('ig','Igbo','Igbo'),('ha','Hausa','Hausa'),('sw','Swahili','Kiswahili'),('am','Amharic','አማርኛ'),
 ('ms','Malay','Bahasa Melayu'),('si','Sinhala','සිංහල'),('ne','Nepali','नेपाली'),('ca','Catalan','Català'),
 ('eu','Basque','Euskara'),('gl','Galician','Galego'),('cy','Welsh','Cymraeg'),('ga','Irish','Gaeilge')
ON CONFLICT (code) DO NOTHING;

INSERT INTO countries (code, name) VALUES
 ('CA','Canada'),('AU','Australia'),('NZ','New Zealand'),('IE','Ireland'),('BE','Belgium'),('NL','Netherlands'),
 ('SE','Sweden'),('DK','Denmark'),('NO','Norway'),('FI','Finland'),('PL','Poland'),('RU','Russia'),('UA','Ukraine'),
 ('IL','Israel'),('GR','Greece'),('CZ','Czechia'),('HU','Hungary'),('RO','Romania'),('AT','Austria'),('CH','Switzerland'),
 ('PT','Portugal'),('CL','Chile'),('CO','Colombia'),('PE','Peru'),('CU','Cuba'),('KE','Kenya'),('GH','Ghana'),
 ('SN','Senegal'),('MA','Morocco'),('TN','Tunisia'),('DZ','Algeria'),('LB','Lebanon'),('SA','Saudi Arabia'),
 ('AE','United Arab Emirates'),('PK','Pakistan'),('BD','Bangladesh'),('LK','Sri Lanka'),('NP','Nepal'),
 ('ID','Indonesia'),('MY','Malaysia'),('SG','Singapore'),('PH','Philippines'),('VN','Vietnam'),('TW','Taiwan'),
 ('HK','Hong Kong'),('ET','Ethiopia')
ON CONFLICT (code) DO NOTHING;

-- Which provider supplied the poster, so artwork is only served when that provider's terms allow it.
ALTER TABLE titles ADD COLUMN poster_source TEXT REFERENCES data_sources(code);
CREATE INDEX titles_language ON titles (original_language);
CREATE INDEX titles_country  ON titles (country_code);
