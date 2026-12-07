package app.moodora.catalog;

import app.moodora.catalog.CatalogDtos.Credit;
import app.moodora.catalog.CatalogDtos.EmotionalProfile;
import app.moodora.catalog.CatalogDtos.Facet;
import app.moodora.catalog.CatalogDtos.Facets;
import app.moodora.catalog.CatalogDtos.Genre;
import app.moodora.catalog.CatalogDtos.Source;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class CatalogRepository {

    /** Emotional attributes in taxonomy order (spec §5.1). Column name == API key. */
    static final List<String> EMOTION_COLUMNS = List.of(
            "comfort", "romance", "nostalgia", "hopefulness", "happiness", "humour", "sadness",
            "heaviness", "suspense", "fear", "excitement", "inspiration", "tension", "warmth",
            "melancholy", "intensity", "pacing", "complexity");

    /** Poster URLs are served only when the provider that supplied them allows display. */
    private static final String SUMMARY_SELECT = """
            SELECT t.id, t.public_id, t.content_type, t.original_title, t.synopsis, t.backdrop_url, t.episode_minutes,
                   COALESCE(t.international_title, t.original_title) AS display_title,
                   t.release_year, t.country_code, t.original_language, t.runtime_minutes,
                   t.episode_count, CASE WHEN ps.display_artwork THEN t.poster_url END AS poster_url, ep.ending_tone,
                   ARRAY(SELECT g.slug FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
                         WHERE tg.title_id = t.id ORDER BY g.slug) AS genres
            FROM titles t
            LEFT JOIN title_emotional_profiles ep ON ep.title_id = t.id
            LEFT JOIN data_sources ps ON ps.code = t.poster_source
            """;

    public enum Sort {
        POPULAR("t.popularity DESC, t.id"),
        NEWEST("t.release_year DESC NULLS LAST, t.popularity DESC, t.id"),
        OLDEST("t.release_year ASC NULLS LAST, t.popularity DESC, t.id");

        final String sql;
        Sort(String sql) { this.sql = sql; }
    }

    public record Filter(String type, String country, String language, String genre, Integer yearFrom, Integer yearTo) {}

    private final JdbcClient jdbc;

    public CatalogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<TitleSummary> list(Filter f, Sort sort, int limit, int offset) {
        var where = where(f);
        var spec = jdbc.sql(SUMMARY_SELECT + where.sql + " ORDER BY " + sort.sql + " LIMIT :limit OFFSET :offset");
        where.params.forEach(spec::param);
        return spec.param("limit", limit).param("offset", offset).query(this::mapSummary).list();
    }

    public long count(Filter f) {
        var where = where(f);
        var spec = jdbc.sql("SELECT count(*) FROM titles t" + where.sql);
        where.params.forEach(spec::param);
        return spec.query(Long.class).single();
    }

    /** Trigram + substring search over titles, aliases and people. Handles misspellings and other scripts. */
    public List<TitleSummary> search(String q, int limit) {
        return jdbc.sql(SUMMARY_SELECT + """
                WHERE t.id IN (
                    SELECT id FROM titles WHERE original_title ILIKE :like OR international_title ILIKE :like
                       OR original_title % :q OR international_title % :q
                    UNION SELECT title_id FROM title_aliases WHERE alias ILIKE :like OR alias % :q
                    UNION SELECT tp.title_id FROM title_people tp JOIN people p ON p.id = tp.person_id
                          WHERE p.name ILIKE :like OR p.name % :q)
                ORDER BY GREATEST(similarity(t.original_title, :q),
                                  similarity(COALESCE(t.international_title, ''), :q),
                                  COALESCE((SELECT max(similarity(a.alias, :q)) FROM title_aliases a WHERE a.title_id = t.id), 0)) DESC,
                         t.popularity DESC
                LIMIT :limit
                """)
                .param("q", q).param("like", "%" + q + "%").param("limit", limit)
                .query(this::mapSummary).list();
    }

    public record Row(long internalId, TitleSummary summary, String synopsis, String backdropUrl, Integer episodeMinutes) {}

    public Optional<Row> findByPublicId(UUID id) {
        return jdbc.sql(SUMMARY_SELECT + " WHERE t.public_id = :id")
                .param("id", id)
                .query((rs, n) -> new Row(rs.getLong("id"), mapSummary(rs, n), rs.getString("synopsis"),
                        rs.getString("backdrop_url"), rs.getObject("episode_minutes", Integer.class)))
                .optional();
    }

    public Optional<Long> internalId(UUID publicId) {
        return jdbc.sql("SELECT id FROM titles WHERE public_id = :id").param("id", publicId).query(Long.class).optional();
    }

    /** Summaries keyed by internal id, for joining onto personal data (lists, ratings). */
    public Map<Long, TitleSummary> byIds(java.util.Collection<Long> ids) {
        var out = new LinkedHashMap<Long, TitleSummary>();
        if (ids.isEmpty()) return out;
        jdbc.sql(SUMMARY_SELECT + " WHERE t.id = ANY(CAST(:ids AS BIGINT[]))").param("ids", ids.toArray(Long[]::new))
                .query((rs, n) -> Map.entry(rs.getLong("id"), mapSummary(rs, n))).list()
                .forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    /** What a person likes: stated preferences first, then patterns in what they save and rate highly. */
    public record Taste(List<String> languages, List<String> countries, List<String> genres, List<String> labels) {
        boolean isEmpty() { return languages.isEmpty() && countries.isEmpty() && genres.isEmpty(); }
    }

    public Taste taste(long userId, List<String> langs, List<String> countries, List<String> genres) {
        String liked = """
                WITH liked AS (
                    SELECT i.title_id FROM watchlist_items i JOIN watchlists w ON w.id = i.watchlist_id WHERE w.user_id = :u
                    UNION SELECT title_id FROM user_ratings WHERE user_id = :u AND rating >= 7)
                """;
        var l = merge(langs, jdbc.sql(liked + """
                SELECT t.original_language FROM liked JOIN titles t ON t.id = liked.title_id
                WHERE t.original_language IS NOT NULL GROUP BY 1 HAVING count(*) >= 2 ORDER BY count(*) DESC LIMIT 3
                """).param("u", userId).query(String.class).list());
        var c = merge(countries.stream().map(x -> x.toUpperCase(java.util.Locale.ROOT)).toList(), jdbc.sql(liked + """
                SELECT t.country_code FROM liked JOIN titles t ON t.id = liked.title_id
                WHERE t.country_code IS NOT NULL GROUP BY 1 HAVING count(*) >= 2 ORDER BY count(*) DESC LIMIT 2
                """).param("u", userId).query(String.class).list());
        var g = merge(genres, jdbc.sql(liked + """
                SELECT g.slug FROM liked JOIN title_genres tg ON tg.title_id = liked.title_id JOIN genres g ON g.id = tg.genre_id
                GROUP BY 1 HAVING count(*) >= 2 ORDER BY count(*) DESC LIMIT 3
                """).param("u", userId).query(String.class).list());
        var labels = new ArrayList<String>();
        labels.addAll(jdbc.sql("SELECT name FROM languages WHERE code = ANY(CAST(:c AS TEXT[]))")
                .param("c", l.toArray(String[]::new)).query(String.class).list());
        labels.addAll(jdbc.sql("SELECT name FROM countries WHERE code::text = ANY(CAST(:c AS TEXT[]))")
                .param("c", c.toArray(String[]::new)).query(String.class).list());
        labels.addAll(jdbc.sql("SELECT name FROM genres WHERE slug = ANY(CAST(:c AS TEXT[]))")
                .param("c", g.toArray(String[]::new)).query(String.class).list());
        return new Taste(l, c, g, labels);
    }

    /** Unseen, unsaved titles ranked by how many tastes they match, then popularity. */
    public List<TitleSummary> forYou(long userId, Taste taste, int limit) {
        String genreHits = "(SELECT count(*) FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
                + " WHERE tg.title_id = t.id AND g.slug = ANY(CAST(:genres AS TEXT[])))";
        String matches = taste.isEmpty() ? "" : """
                 AND (t.original_language = ANY(CAST(:langs AS TEXT[])) OR t.country_code::text = ANY(CAST(:ccs AS TEXT[]))
                      OR %s > 0)""".formatted(genreHits);
        return jdbc.sql(SUMMARY_SELECT + """
                WHERE NOT EXISTS (SELECT 1 FROM watchlist_items i JOIN watchlists w ON w.id = i.watchlist_id
                                  WHERE w.user_id = :u AND i.title_id = t.id)
                  AND NOT EXISTS (SELECT 1 FROM watch_history h WHERE h.user_id = :u AND h.title_id = t.id)
                  AND NOT EXISTS (SELECT 1 FROM user_ratings r WHERE r.user_id = :u AND r.title_id = t.id)
                """ + matches + """

                -- A chosen language or country outweighs fame, so small regional cinemas aren't buried by blockbusters.
                ORDER BY (CASE WHEN t.original_language = ANY(CAST(:langs AS TEXT[])) THEN 60 ELSE 0 END
                        + CASE WHEN t.country_code::text = ANY(CAST(:ccs AS TEXT[])) THEN 40 ELSE 0 END
                        + 15 * %s + 0.5 * t.popularity) DESC, t.id
                LIMIT :limit
                """.formatted(genreHits))
                .param("u", userId).param("langs", taste.languages().toArray(String[]::new))
                .param("ccs", taste.countries().toArray(String[]::new)).param("genres", taste.genres().toArray(String[]::new))
                .param("limit", limit)
                .query(this::mapSummary).list();
    }

    private static List<String> merge(List<String> stated, List<String> learned) {
        var out = new java.util.LinkedHashSet<String>(stated);
        learned.forEach(x -> out.add(x.strip()));
        return List.copyOf(out);
    }

    public List<String> aliases(long titleId) {
        return jdbc.sql("SELECT alias FROM title_aliases WHERE title_id = :id ORDER BY alias")
                .param("id", titleId).query(String.class).list();
    }

    public List<Credit> people(long titleId) {
        return jdbc.sql("""
                SELECT p.name, tp.role FROM title_people tp JOIN people p ON p.id = tp.person_id
                WHERE tp.title_id = :id
                ORDER BY CASE tp.role WHEN 'director' THEN 0 WHEN 'creator' THEN 1 ELSE 2 END, tp.billing NULLS LAST, p.name
                LIMIT 12""")
                .param("id", titleId).query(Credit.class).list();
    }

    public List<Source> sources(long titleId) {
        return jdbc.sql("""
                SELECT ds.name, ds.licence, COALESCE(x.url, ds.homepage) AS url, ds.attribution
                FROM external_ids x JOIN data_sources ds ON ds.code = x.provider
                WHERE x.title_id = :id ORDER BY ds.id""")
                .param("id", titleId).query(Source.class).list();
    }

    public Optional<EmotionalProfile> emotionalProfile(long titleId) {
        return jdbc.sql("SELECT * FROM title_emotional_profiles WHERE title_id = :id")
                .param("id", titleId)
                .query((rs, n) -> {
                    Map<String, Integer> scores = new LinkedHashMap<>();
                    for (String c : EMOTION_COLUMNS) {
                        int v = rs.getInt(c);
                        if (!rs.wasNull()) scores.put(c, v);
                    }
                    return new EmotionalProfile(scores, rs.getString("ending_tone"), rs.getBoolean("verified"),
                            rs.getString("method"), rs.getString("taxonomy_version"));
                })
                .optional();
    }

    public List<Genre> genres() {
        return jdbc.sql("SELECT slug, name FROM genres ORDER BY name").query(Genre.class).list();
    }

    /** Filter options that actually have titles behind them, most common first. */
    public Facets facets() {
        var types = jdbc.sql("SELECT content_type, content_type, count(*) FROM titles GROUP BY 1 ORDER BY 3 DESC")
                .query((rs, n) -> new Facet(rs.getString(1), rs.getString(2), rs.getLong(3))).list();
        var countries = jdbc.sql("""
                SELECT c.code, c.name, count(*) FROM titles t JOIN countries c ON c.code = t.country_code
                GROUP BY 1, 2 ORDER BY 3 DESC, 2""")
                .query((rs, n) -> new Facet(rs.getString(1).strip(), rs.getString(2), rs.getLong(3))).list();
        var languages = jdbc.sql("""
                SELECT l.code, l.name, count(*) FROM titles t JOIN languages l ON l.code = t.original_language
                GROUP BY 1, 2 ORDER BY 3 DESC, 2""")
                .query((rs, n) -> new Facet(rs.getString(1), rs.getString(2), rs.getLong(3))).list();
        var genres = jdbc.sql("""
                SELECT g.slug, g.name, count(*) FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
                GROUP BY 1, 2 ORDER BY 3 DESC, 2""")
                .query((rs, n) -> new Facet(rs.getString(1), rs.getString(2), rs.getLong(3))).list();
        var years = jdbc.sql("SELECT min(release_year), max(release_year) FROM titles")
                .query((rs, n) -> new Integer[] {rs.getObject(1, Integer.class), rs.getObject(2, Integer.class)}).single();
        return new Facets(types, countries, languages, genres, years[0], years[1]);
    }

    // ------------------------------------------------------------------ helpers

    private record Where(String sql, Map<String, Object> params) {}

    private static Where where(Filter f) {
        var clauses = new ArrayList<String>();
        var params = new LinkedHashMap<String, Object>();
        if (f.type() != null) {
            // "anime" is a convenience group over films and series.
            if (f.type().equals("anime")) clauses.add("t.content_type IN ('anime_film','anime_series')");
            else { clauses.add("t.content_type = :type"); params.put("type", f.type()); }
        }
        if (f.country() != null) { clauses.add("t.country_code = :country"); params.put("country", f.country().toUpperCase()); }
        if (f.language() != null) { clauses.add("t.original_language = :language"); params.put("language", f.language()); }
        if (f.genre() != null) {
            clauses.add("EXISTS (SELECT 1 FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
                    + " WHERE tg.title_id = t.id AND g.slug = :genre)");
            params.put("genre", f.genre());
        }
        if (f.yearFrom() != null) { clauses.add("t.release_year >= :yearFrom"); params.put("yearFrom", f.yearFrom()); }
        if (f.yearTo() != null) { clauses.add("t.release_year <= :yearTo"); params.put("yearTo", f.yearTo()); }
        return new Where(clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses), params);
    }

    private TitleSummary mapSummary(ResultSet rs, int rowNum) throws SQLException {
        String country = rs.getString("country_code");
        return new TitleSummary(
                rs.getObject("public_id", UUID.class),
                rs.getString("content_type"),
                rs.getString("display_title"),
                rs.getString("original_title"),
                rs.getObject("release_year", Integer.class),
                country == null ? null : country.strip(),
                rs.getString("original_language"),
                strings(rs.getArray("genres")),
                rs.getObject("runtime_minutes", Integer.class),
                rs.getObject("episode_count", Integer.class),
                rs.getString("poster_url"),
                rs.getString("ending_tone"),
                Posters.thumb(rs.getString("poster_url")));
    }

    private static List<String> strings(Array a) throws SQLException {
        return a == null ? List.of() : List.of((String[]) a.getArray());
    }
}
