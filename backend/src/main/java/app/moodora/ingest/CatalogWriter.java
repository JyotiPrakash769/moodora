package app.moodora.ingest;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes normalised titles into the catalogue.
 * <ol>
 *   <li>Same provider + external id → update that title.</li>
 *   <li>Otherwise, same title (original, international or alias) within a year, same film/series family → merge.</li>
 *   <li>Otherwise → new title.</li>
 * </ol>
 * Merging only fills gaps: curated or earlier data is never overwritten by a second provider.
 */
@Component
public class CatalogWriter {
    public enum Outcome { CREATED, MERGED, UPDATED }

    private static final List<String> SERIES_TYPES = List.of("series", "web_series", "drama", "anime_series", "animated_series");
    private final JdbcClient jdbc;

    public CatalogWriter(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional
    public Outcome write(NormalizedTitle t) {
        ensureReference(t);
        Optional<Long> own = jdbc.sql("SELECT title_id FROM external_ids WHERE provider = :p AND external_id = :e")
                .param("p", t.provider()).param("e", t.externalId()).query(Long.class).optional();
        if (own.isPresent()) {
            refreshOwn(own.get(), t);
            attach(own.get(), t);
            return Outcome.UPDATED;
        }
        Optional<Long> match = findDuplicate(t);
        if (match.isPresent()) {
            fillGaps(match.get(), t);
            attach(match.get(), t);
            return Outcome.MERGED;
        }
        long id = insert(t);
        attach(id, t);
        return Outcome.CREATED;
    }

    Optional<Long> findDuplicate(NormalizedTitle t) {
        Set<String> names = new LinkedHashSet<>();
        names.add(norm(t.originalTitle()));
        if (t.internationalTitle() != null) names.add(norm(t.internationalTitle()));
        t.aliases().forEach(a -> names.add(norm(a)));
        String family = t.isSeries() ? "series" : "film";
        return jdbc.sql("""
                SELECT t.id FROM titles t
                WHERE (lower(t.original_title) IN (:names) OR lower(t.international_title) IN (:names)
                       OR EXISTS (SELECT 1 FROM title_aliases a WHERE a.title_id = t.id AND lower(a.alias) IN (:names)))
                  AND (CAST(:year AS INTEGER) IS NULL OR t.release_year IS NULL OR abs(t.release_year - CAST(:year AS INTEGER)) <= 1)
                  AND (CASE WHEN t.content_type IN (:seriesTypes) THEN 'series' ELSE 'film' END) = :family
                  AND NOT EXISTS (SELECT 1 FROM external_ids x WHERE x.title_id = t.id AND x.provider = :provider)
                ORDER BY t.popularity DESC LIMIT 1
                """)
                .param("names", List.copyOf(names))
                .param("year", t.year())
                .param("seriesTypes", SERIES_TYPES)
                .param("family", family)
                .param("provider", t.provider())
                .query(Long.class).optional();
    }

    private long insert(NormalizedTitle t) {
        return jdbc.sql("""
                INSERT INTO titles (content_type, original_title, international_title, synopsis, release_date, release_year,
                                    country_code, original_language, runtime_minutes, episode_minutes, poster_url,
                                    poster_source, popularity, source_id)
                VALUES (:type, :orig, :intl, :syn, :date, :year, :country, :lang, :runtime, :epMin, :poster,
                        :posterSrc, :pop, (SELECT id FROM data_sources WHERE code = :provider))
                RETURNING id
                """)
                .param("type", t.contentType()).param("orig", t.originalTitle()).param("intl", t.internationalTitle())
                .param("syn", t.synopsis()).param("date", t.releaseDate()).param("year", t.year())
                .param("country", t.country()).param("lang", t.language()).param("runtime", t.runtimeMinutes())
                .param("epMin", t.episodeMinutes()).param("poster", t.posterUrl())
                .param("posterSrc", t.posterUrl() == null ? null : t.provider())
                .param("pop", t.popularity()).param("provider", t.provider())
                .query(Long.class).single();
    }

    /** The title's own provider may correct its own facts on re-import. */
    private void refreshOwn(long id, NormalizedTitle t) {
        jdbc.sql("""
                UPDATE titles SET
                  synopsis = COALESCE(:syn, synopsis),
                  runtime_minutes = COALESCE(:runtime, runtime_minutes),
                  episode_minutes = COALESCE(:epMin, episode_minutes),
                  poster_url = CASE WHEN poster_source = :provider OR poster_url IS NULL THEN COALESCE(:poster, poster_url) ELSE poster_url END,
                  poster_source = CASE WHEN poster_source = :provider OR poster_url IS NULL
                                       THEN CASE WHEN CAST(:poster AS TEXT) IS NULL THEN poster_source ELSE :provider END ELSE poster_source END,
                  -- The provider that created the title owns its popularity, so a corrected scale takes effect.
                  popularity = CASE WHEN source_id = (SELECT id FROM data_sources WHERE code = :provider)
                                    THEN :pop ELSE GREATEST(popularity, :pop) END,
                  updated_at = now()
                WHERE id = :id
                """).params(common(id, t)).update();
    }

    private void fillGaps(long id, NormalizedTitle t) {
        jdbc.sql("""
                UPDATE titles SET
                  international_title = COALESCE(international_title,
                      CASE WHEN lower(:orig) <> lower(original_title) THEN :orig ELSE :intl END),
                  synopsis = COALESCE(synopsis, :syn),
                  release_date = COALESCE(release_date, :date),
                  release_year = COALESCE(release_year, :year),
                  country_code = COALESCE(country_code, :country),
                  original_language = COALESCE(original_language, :lang),
                  runtime_minutes = COALESCE(runtime_minutes, :runtime),
                  episode_minutes = COALESCE(episode_minutes, :epMin),
                  poster_source = CASE WHEN poster_url IS NULL AND CAST(:poster AS TEXT) IS NOT NULL THEN :provider ELSE poster_source END,
                  poster_url = COALESCE(poster_url, :poster),
                  popularity = GREATEST(popularity, :pop),
                  updated_at = now()
                WHERE id = :id
                """).params(common(id, t))
                .param("orig", t.originalTitle()).param("intl", t.internationalTitle())
                .param("date", t.releaseDate()).param("year", t.year())
                .param("country", t.country()).param("lang", t.language()).update();
    }

    private static java.util.Map<String, Object> common(long id, NormalizedTitle t) {
        var m = new java.util.HashMap<String, Object>();
        m.put("id", id);
        m.put("syn", t.synopsis());
        m.put("runtime", t.runtimeMinutes());
        m.put("epMin", t.episodeMinutes());
        m.put("poster", t.posterUrl());
        m.put("provider", t.provider());
        m.put("pop", t.popularity());
        return m;
    }

    /** Provenance, genres, aliases and credits — additive and idempotent. */
    private void attach(long id, NormalizedTitle t) {
        jdbc.sql("""
                INSERT INTO external_ids (title_id, provider, external_id, url) VALUES (:id, :p, :e, :u)
                ON CONFLICT (provider, external_id) DO UPDATE SET url = EXCLUDED.url
                """).param("id", id).param("p", t.provider()).param("e", t.externalId()).param("u", t.url()).update();

        for (String slug : t.genres()) {
            jdbc.sql("""
                    INSERT INTO title_genres (title_id, genre_id) SELECT :id, g.id FROM genres g WHERE g.slug = :slug
                    ON CONFLICT DO NOTHING
                    """).param("id", id).param("slug", slug).update();
        }

        Set<String> aliases = new LinkedHashSet<>(t.aliases());
        if (t.internationalTitle() != null) aliases.add(t.internationalTitle());
        aliases.add(t.originalTitle());
        for (String alias : aliases) {
            jdbc.sql("""
                    INSERT INTO title_aliases (title_id, alias)
                    SELECT :id, :alias WHERE NOT EXISTS (
                        SELECT 1 FROM titles WHERE id = :id AND (lower(original_title) = lower(:alias)
                                                                 OR lower(international_title) = lower(:alias)))
                      AND NOT EXISTS (SELECT 1 FROM title_aliases WHERE title_id = :id AND lower(alias) = lower(:alias))
                    """).param("id", id).param("alias", alias).update();
        }

        int billing = 0;
        for (NormalizedTitle.Credit c : t.people()) {
            long personId = jdbc.sql("SELECT id FROM people WHERE name = :n ORDER BY id LIMIT 1")
                    .param("n", c.name()).query(Long.class).optional()
                    .orElseGet(() -> jdbc.sql("""
                            INSERT INTO people (name, source_id) VALUES (:n, (SELECT id FROM data_sources WHERE code = :p))
                            RETURNING id""").param("n", c.name()).param("p", t.provider()).query(Long.class).single());
            jdbc.sql("""
                    INSERT INTO title_people (title_id, person_id, role, billing) VALUES (:t, :p, :r, :b)
                    ON CONFLICT DO NOTHING
                    """).param("t", id).param("p", personId).param("r", c.role())
                    .param("b", c.role().equals("cast") ? ++billing : null).update();
        }
    }

    /** Countries and languages are foreign keys; add any new ones the provider brings. */
    private void ensureReference(NormalizedTitle t) {
        if (t.country() != null) {
            jdbc.sql("INSERT INTO countries (code, name) VALUES (:c, :n) ON CONFLICT DO NOTHING")
                    .param("c", t.country())
                    .param("n", Locale.of("", t.country()).getDisplayCountry(Locale.ENGLISH)).update();
        }
        if (t.language() != null) {
            jdbc.sql("INSERT INTO languages (code, name) VALUES (:c, :n) ON CONFLICT DO NOTHING")
                    .param("c", t.language()).param("n", Languages.englishName(t.language())).update();
        }
    }

    static String norm(String s) {
        return s.strip().toLowerCase(Locale.ROOT);
    }
}
