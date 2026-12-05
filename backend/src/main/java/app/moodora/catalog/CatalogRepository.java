package app.moodora.catalog;

import app.moodora.catalog.CatalogDtos.EmotionalProfile;
import app.moodora.catalog.CatalogDtos.Genre;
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

    private static final String SUMMARY_SELECT = """
            SELECT t.id, t.public_id, t.content_type, t.original_title,
                   COALESCE(t.international_title, t.original_title) AS display_title,
                   t.release_year, t.country_code, t.original_language, t.runtime_minutes,
                   t.episode_count, t.poster_url, ep.ending_tone,
                   ARRAY(SELECT g.slug FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
                         WHERE tg.title_id = t.id ORDER BY g.slug) AS genres
            FROM titles t
            LEFT JOIN title_emotional_profiles ep ON ep.title_id = t.id
            """;

    private final JdbcClient jdbc;

    public CatalogRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Filter(String type, String country, String language, String genre) {}

    public List<TitleSummary> list(Filter f, int limit, int offset) {
        var where = where(f);
        var spec = jdbc.sql(SUMMARY_SELECT + where.sql + " ORDER BY t.popularity DESC, t.id LIMIT :limit OFFSET :offset");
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
                                  similarity(COALESCE(t.international_title, ''), :q)) DESC,
                         t.popularity DESC
                LIMIT :limit
                """)
                .param("q", q).param("like", "%" + q + "%").param("limit", limit)
                .query(this::mapSummary).list();
    }

    public Optional<Row> findByPublicId(UUID id) {
        return jdbc.sql(SUMMARY_SELECT.replace("SELECT t.id,", "SELECT t.id, t.synopsis, t.backdrop_url,"
                        + " ds.name AS source_name, ds.licence AS source_licence,")
                        + " LEFT JOIN data_sources ds ON ds.id = t.source_id WHERE t.public_id = :id")
                .param("id", id)
                .query((rs, n) -> new Row(rs.getLong("id"), mapSummary(rs, n), rs.getString("synopsis"),
                        rs.getString("backdrop_url"), rs.getString("source_name"), rs.getString("source_licence")))
                .optional();
    }

    public record Row(long internalId, TitleSummary summary, String synopsis, String backdropUrl,
                      String source, String sourceLicence) {}

    public List<String> aliases(long titleId) {
        return jdbc.sql("SELECT alias FROM title_aliases WHERE title_id = :id ORDER BY alias")
                .param("id", titleId).query(String.class).list();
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

    // ------------------------------------------------------------------ helpers

    private record Where(String sql, Map<String, Object> params) {}

    private static Where where(Filter f) {
        var clauses = new ArrayList<String>();
        var params = new LinkedHashMap<String, Object>();
        if (f.type() != null) { clauses.add("t.content_type = :type"); params.put("type", f.type()); }
        if (f.country() != null) { clauses.add("t.country_code = :country"); params.put("country", f.country().toUpperCase()); }
        if (f.language() != null) { clauses.add("t.original_language = :language"); params.put("language", f.language()); }
        if (f.genre() != null) {
            clauses.add("EXISTS (SELECT 1 FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
                    + " WHERE tg.title_id = t.id AND g.slug = :genre)");
            params.put("genre", f.genre());
        }
        return new Where(clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses), params);
    }

    private TitleSummary mapSummary(ResultSet rs, int rowNum) throws SQLException {
        return new TitleSummary(
                rs.getObject("public_id", UUID.class),
                rs.getString("content_type"),
                rs.getString("display_title"),
                rs.getString("original_title"),
                (Integer) rs.getObject("release_year", Integer.class),
                rs.getString("country_code"),
                rs.getString("original_language"),
                strings(rs.getArray("genres")),
                (Integer) rs.getObject("runtime_minutes", Integer.class),
                (Integer) rs.getObject("episode_count", Integer.class),
                rs.getString("poster_url"),
                rs.getString("ending_tone"));
    }

    private static List<String> strings(Array a) throws SQLException {
        return a == null ? List.of() : List.of((String[]) a.getArray());
    }
}
