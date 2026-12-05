-- Reference data + a small development catalogue so both clients have something
-- to render before the metadata adapters (Phase 2) exist.
-- Synopses are short descriptions written for MOODORA; emotional scores are
-- manual interpretations (verified = false) — not objective facts.

INSERT INTO data_sources (code, name, api_or_dataset, licence, attribution, commercial_use, caching_allowed, artwork_rights, update_frequency) VALUES
 ('moodora-seed', 'MOODORA development seed', 'hand-written', 'CC BY 4.0', 'MOODORA contributors', TRUE, TRUE, 'none (no artwork)', 'manual');

INSERT INTO countries (code, name) VALUES
 ('IN','India'),('KR','South Korea'),('CN','China'),('JP','Japan'),('TH','Thailand'),('TR','Turkey'),
 ('US','United States'),('GB','United Kingdom'),('FR','France'),('DE','Germany'),('ES','Spain'),('IT','Italy'),
 ('BR','Brazil'),('MX','Mexico'),('AR','Argentina'),('NG','Nigeria'),('ZA','South Africa'),('EG','Egypt'),('IR','Iran');

INSERT INTO languages (code, name, native_name) VALUES
 ('en','English','English'),('hi','Hindi','हिन्दी'),('or','Odia','ଓଡ଼ିଆ'),('bn','Bengali','বাংলা'),('ta','Tamil','தமிழ்'),
 ('te','Telugu','తెలుగు'),('ml','Malayalam','മലയാളം'),('kn','Kannada','ಕನ್ನಡ'),('mr','Marathi','मराठी'),('pa','Punjabi','ਪੰਜਾਬੀ'),
 ('ko','Korean','한국어'),('zh','Chinese','中文'),('ja','Japanese','日本語'),('th','Thai','ไทย'),('tr','Turkish','Türkçe'),
 ('fr','French','Français'),('de','German','Deutsch'),('es','Spanish','Español'),('it','Italian','Italiano'),
 ('pt','Portuguese','Português'),('ar','Arabic','العربية'),('fa','Persian','فارسی');

INSERT INTO genres (slug, name) VALUES
 ('action','Action'),('adventure','Adventure'),('animation','Animation'),('comedy','Comedy'),('crime','Crime'),
 ('documentary','Documentary'),('drama','Drama'),('family','Family'),('fantasy','Fantasy'),('horror','Horror'),
 ('music','Music'),('mystery','Mystery'),('romance','Romance'),('sci-fi','Science Fiction'),('sport','Sport'),
 ('thriller','Thriller'),('slice-of-life','Slice of Life'),('biography','Biography');

INSERT INTO titles (id, content_type, original_title, international_title, synopsis, release_year, country_code, original_language, runtime_minutes, episode_count, popularity, source_id) VALUES
 (1,'anime_film','千と千尋の神隠し','Spirited Away','A young girl strays into a hidden world of spirits and must find her courage to bring her family home.',2001,'JP','ja',125,NULL,95,1),
 (2,'movie','기생충','Parasite','A struggling family finds its way into the lives of a wealthy household, and the arrangement grows more fragile by the day.',2019,'KR','ko',132,NULL,92,1),
 (3,'drama','사랑의 불시착','Crash Landing on You','An accident carries a South Korean heiress across the border, where an unlikely bond begins.',2019,'KR','ko',NULL,16,90,1),
 (4,'movie','3 Idiots','3 Idiots','Two friends set out to find a long-lost college companion, recalling the years that changed how they saw success.',2009,'IN','hi',170,NULL,91,1),
 (5,'movie','Le Fabuleux Destin d''Amélie Poulain','Amélie','A shy Parisian café waitress decides to quietly change the lives of the people around her.',2001,'FR','fr',122,NULL,84,1),
 (6,'animated_film','Coco','Coco','A boy who dreams of becoming a musician journeys into a vibrant world connected to his family''s past.',2017,'US','en',105,NULL,93,1),
 (7,'anime_film','君の名は。','Your Name','Two teenagers who have never met find their lives strangely intertwined.',2016,'JP','ja',106,NULL,90,1),
 (8,'movie','Interstellar','Interstellar','A team of explorers travels beyond our galaxy in search of a future for humanity.',2014,'US','en',169,NULL,96,1),
 (9,'movie','Intouchables','The Intouchables','An unexpected friendship grows between a wealthy man and the carer nobody thought suited the job.',2011,'FR','fr',112,NULL,85,1),
 (10,'movie','ฉลาดเกมส์โกง','Bad Genius','A gifted student is drawn into an increasingly ambitious exam-cheating scheme.',2017,'TH','th',130,NULL,78,1),
 (11,'movie','부산행','Train to Busan','Passengers on a high-speed train fight to survive a sudden outbreak.',2016,'KR','ko',118,NULL,88,1),
 (12,'movie','Dangal','Dangal','A former wrestler trains his daughters to compete against all expectations.',2016,'IN','hi',161,NULL,89,1),
 (13,'movie','Cidade de Deus','City of God','Two boys grow up on diverging paths in a Rio de Janeiro neighbourhood shaped by crime.',2002,'BR','pt',130,NULL,86,1);
SELECT setval('titles_id_seq', 100);

INSERT INTO title_aliases (title_id, alias, language) VALUES
 (1,'Sen to Chihiro no Kamikakushi','ja'),(2,'Gisaengchung','ko'),(3,'Sarangui Bulsichak','ko'),
 (5,'Amelie','fr'),(7,'Kimi no Na wa','ja'),(10,'Chalard Games Goeng','th'),(11,'Busanhaeng','ko');

INSERT INTO title_genres (title_id, genre_id)
SELECT t.id, g.id FROM (VALUES
 (1,'animation'),(1,'fantasy'),(1,'adventure'),(1,'family'),
 (2,'thriller'),(2,'drama'),(2,'comedy'),
 (3,'romance'),(3,'comedy'),(3,'drama'),
 (4,'comedy'),(4,'drama'),
 (5,'romance'),(5,'comedy'),
 (6,'animation'),(6,'family'),(6,'music'),(6,'fantasy'),
 (7,'animation'),(7,'romance'),(7,'fantasy'),
 (8,'sci-fi'),(8,'drama'),(8,'adventure'),
 (9,'comedy'),(9,'drama'),(9,'biography'),
 (10,'thriller'),(10,'crime'),(10,'drama'),
 (11,'horror'),(11,'action'),(11,'thriller'),
 (12,'sport'),(12,'drama'),(12,'biography'),
 (13,'crime'),(13,'drama')
) AS t(id, slug) JOIN genres g ON g.slug = t.slug;

INSERT INTO title_emotional_profiles
 (title_id, comfort, romance, nostalgia, hopefulness, happiness, humour, sadness, heaviness, suspense, fear, excitement, inspiration, tension, warmth, melancholy, intensity, pacing, complexity, ending_tone) VALUES
 (1,  7,1,7,8,6,3,3,3,5,4,6,6,5,7,4,5,5,6,'happy'),
 (2,  1,0,1,1,2,5,6,8,9,5,7,1,9,1,7,9,6,9,'tragic'),
 (3,  8,9,3,7,7,7,5,3,4,1,5,4,4,9,4,4,4,4,'happy'),
 (4,  8,3,6,8,8,9,4,3,2,0,5,9,3,8,3,4,6,4,'happy'),
 (5,  9,6,5,7,8,7,2,1,1,0,3,5,1,9,3,2,5,4,'happy'),
 (6,  7,1,8,8,7,5,6,4,3,2,6,7,4,10,5,5,6,4,'happy'),
 (7,  6,9,6,7,6,4,6,4,6,1,6,5,6,8,6,6,6,6,'bittersweet'),
 (8,  3,2,3,7,3,1,7,7,8,3,8,8,8,6,7,9,5,9,'bittersweet'),
 (9,  9,1,2,8,8,8,3,2,1,0,4,8,1,10,2,3,5,3,'happy'),
 (10, 2,0,1,4,3,3,3,4,9,2,8,3,9,2,4,7,8,6,'ambiguous'),
 (11, 1,0,0,4,1,1,8,8,9,9,10,4,10,5,7,10,9,4,'bittersweet'),
 (12, 6,0,2,9,7,5,4,4,6,0,8,10,6,7,2,7,6,4,'happy'),
 (13, 1,1,2,3,2,3,6,9,7,6,8,2,8,2,7,9,8,7,'bittersweet');
