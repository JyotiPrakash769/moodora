package app.moodora.vibeai;

import app.moodora.vibeai.Emotions.Wish;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class VibeAiRepository {
    private final JdbcClient jdbc;

    public VibeAiRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Everything the ranker needs about one title. {@code similarity} is null without a query vector. */
    public record Candidate(long id, String type, String country, String language, double popularity, String synopsis,
                            List<String> genres, Map<String, Integer> scores, String method, boolean verified,
                            String endingTone, Double similarity, Integer minutes, double pct) {}

    /** Hard constraints from the request and the person's own history. Empty lists mean "no constraint". */
    public record Constraints(List<String> types, List<String> countries, List<String> languages,
                              List<String> genres, List<String> excludedGenres, Set<Long> excludedIds,
                              Integer maxMinutes, boolean hiddenGems) {
        /** The same limits with the format, country and language loosened. */
        Constraints loosen(boolean place) {
            return new Constraints(List.of(), place ? List.of() : countries, place ? List.of() : languages, genres,
                    excludedGenres, excludedIds, maxMinutes, hiddenGems);
        }
    }

    /** Lesser-known: within this band of popularity for its source. The very bottom is often thin data. */
    static final double GEM_MIN = 0.08, GEM_MAX = 0.6;

    private static final String GENRES_OF = "ARRAY(SELECT g.slug FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
            + " WHERE tg.title_id = t.id ORDER BY g.slug)";

    /**
     * Three pools, merged: the most popular titles that fit the request, the titles whose emotional profile
     * fits it best, and the titles closest in meaning to the request itself (spec §5.2, steps 5–7).
     */
    public List<Candidate> candidates(Constraints c, List<Wish> wishes, String queryVector, String model, int perPool) {
        var where = new StringBuilder(" WHERE TRUE");
        if (!c.types().isEmpty()) where.append(" AND t.content_type = ANY(CAST(:types AS TEXT[]))");
        if (!c.countries().isEmpty()) where.append(" AND t.country_code::text = ANY(CAST(:ccs AS TEXT[]))");
        if (!c.languages().isEmpty()) where.append(" AND t.original_language = ANY(CAST(:langs AS TEXT[]))");
        if (!c.excludedGenres().isEmpty()) where.append(" AND NOT EXISTS (SELECT 1 FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
                + " WHERE tg.title_id = t.id AND g.slug = ANY(CAST(:xg AS TEXT[])))");
        if (!c.excludedIds().isEmpty()) where.append(" AND t.id <> ALL(CAST(:xid AS BIGINT[]))");
        // A film that runs well past the time someone has is out; series fit episode by episode.
        if (c.maxMinutes() != null) where.append(" AND COALESCE(t.runtime_minutes, t.episode_minutes, 0) <= :maxmin");
        if (c.hiddenGems()) where.append(" AND t.id IN (SELECT id FROM title_popularity WHERE pct BETWEEN " + GEM_MIN + " AND " + GEM_MAX + ")");
        String genreMatch = c.genres().isEmpty() ? "" : " AND EXISTS (SELECT 1 FROM title_genres tg JOIN genres g ON g.id = tg.genre_id"
                + " WHERE tg.title_id = t.id AND g.slug = ANY(CAST(:genres AS TEXT[])))";

        var pools = new ArrayList<String>();
        pools.add("(SELECT t.id FROM titles t" + where + genreMatch + " ORDER BY t.popularity DESC, t.id LIMIT :n)");
        if (!wishes.isEmpty()) {
            pools.add("(SELECT t.id FROM titles t JOIN title_emotional_profiles p ON p.title_id = t.id" + where
                    + " ORDER BY " + shortfallSql(wishes) + " ASC, t.popularity DESC, t.id LIMIT :n)");
        }
        if (queryVector != null) {
            pools.add("(SELECT t.id FROM title_embeddings e JOIN titles t ON t.id = e.title_id" + where
                    + " AND e.model = :model ORDER BY e.embedding <=> CAST(:q AS vector) LIMIT :n)");
        }
        String sim = queryVector == null ? "NULL::float8"
                : "(SELECT 1 - (e.embedding <=> CAST(:q AS vector)) FROM title_embeddings e WHERE e.title_id = t.id AND e.model = :model)";
        var spec = jdbc.sql("WITH pool AS (" + String.join(" UNION ", pools) + ")"
                + " SELECT t.id, t.content_type, t.country_code, t.original_language, t.popularity, t.synopsis, CASE WHEN t.runtime_minutes IS NOT NULL THEN t.runtime_minutes ELSE t.episode_minutes END AS minutes, tp.pct, "
                + GENRES_OF + " AS genres, p.*, " + sim + " AS sim"
                + " FROM pool JOIN titles t ON t.id = pool.id JOIN title_popularity tp ON tp.id = t.id"
                + " LEFT JOIN title_emotional_profiles p ON p.title_id = t.id");
        if (c.maxMinutes() != null) spec = spec.param("maxmin", c.maxMinutes() + 10);
        if (!c.types().isEmpty()) spec = spec.param("types", c.types().toArray(String[]::new));
        if (!c.countries().isEmpty()) spec = spec.param("ccs", c.countries().toArray(String[]::new));
        if (!c.languages().isEmpty()) spec = spec.param("langs", c.languages().toArray(String[]::new));
        if (!c.excludedGenres().isEmpty()) spec = spec.param("xg", c.excludedGenres().toArray(String[]::new));
        if (!c.excludedIds().isEmpty()) spec = spec.param("xid", c.excludedIds().toArray(Long[]::new));
        if (!c.genres().isEmpty()) spec = spec.param("genres", c.genres().toArray(String[]::new));
        if (queryVector != null) spec = spec.param("q", queryVector).param("model", model);
        return spec.param("n", perPool).query(this::candidate).list();
    }

    /** The same facts for given titles, in the order asked. */
    public List<Candidate> candidatesById(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        var rows = jdbc.sql("SELECT t.id, t.content_type, t.country_code, t.original_language, t.popularity, t.synopsis, CASE WHEN t.runtime_minutes IS NOT NULL THEN t.runtime_minutes ELSE t.episode_minutes END AS minutes, tp.pct, "
                        + GENRES_OF + " AS genres, p.*, NULL::float8 AS sim FROM titles t JOIN title_popularity tp ON tp.id = t.id"
                        + " LEFT JOIN title_emotional_profiles p ON p.title_id = t.id WHERE t.id = ANY(CAST(:ids AS BIGINT[]))")
                .param("ids", ids.toArray(Long[]::new)).query(this::candidate).list();
        var byId = new java.util.HashMap<Long, Candidate>();
        rows.forEach(c -> byId.put(c.id(), c));
        return ids.stream().map(byId::get).filter(java.util.Objects::nonNull).toList();
    }

    /** How far a profile falls outside the wished ranges. Attribute names come from the fixed taxonomy. */
    private static String shortfallSql(List<Wish> wishes) {
        return "(" + wishes.stream().map(w -> {
            if (!Emotions.ATTRIBUTES.contains(w.attribute())) throw new IllegalArgumentException(w.attribute());
            String col = "COALESCE(p." + w.attribute() + ", 0)";
            return w.min() != null ? "GREATEST(0, " + w.min() + " - " + col + ")" : "GREATEST(0, " + col + " - " + w.max() + ")";
        }).collect(Collectors.joining(" + ")) + ")";
    }

    private Candidate candidate(ResultSet rs, int n) throws SQLException {
        Map<String, Integer> scores = new LinkedHashMap<>();
        for (String a : Emotions.ATTRIBUTES) {
            int v = rs.getInt(a);
            if (!rs.wasNull()) scores.put(a, v);
        }
        String cc = rs.getString("country_code");
        return new Candidate(rs.getLong("id"), rs.getString("content_type"), cc == null ? null : cc.strip(),
                rs.getString("original_language"), rs.getDouble("popularity"), rs.getString("synopsis"),
                List.of((String[]) rs.getArray("genres").getArray()), scores, rs.getString("method"),
                rs.getBoolean("verified"), rs.getString("ending_tone"), rs.getObject("sim", Double.class),
                rs.getObject("minutes", Integer.class), Optional.ofNullable(rs.getObject("pct", Double.class)).orElse(0.5));
    }

    /** The active embedding model, if the catalogue has been embedded. */
    public Optional<String> embeddingModel() {
        return jdbc.sql("SELECT model FROM title_embeddings GROUP BY model ORDER BY count(*) DESC LIMIT 1").query(String.class).optional();
    }

    /** Maps free words from the interpreter ("romantic", "science fiction") to catalogue genre slugs. */
    public List<String> genreSlugs(List<String> words) {
        if (words.isEmpty()) return List.of();
        var normal = words.stream().map(w -> SYNONYMS.getOrDefault(w.toLowerCase(Locale.ROOT).strip(), w.toLowerCase(Locale.ROOT).strip()))
                .toArray(String[]::new);
        return jdbc.sql("SELECT slug FROM genres WHERE slug = ANY(CAST(:w AS TEXT[])) OR lower(name) = ANY(CAST(:w AS TEXT[]))")
                .param("w", normal).query(String.class).list();
    }

    private static final Map<String, String> SYNONYMS = Map.ofEntries(
            Map.entry("romantic", "romance"), Map.entry("rom-com", "romance"), Map.entry("romcom", "romance"),
            Map.entry("science fiction", "sci-fi"), Map.entry("scifi", "sci-fi"), Map.entry("sci fi", "sci-fi"),
            Map.entry("thrillers", "thriller"), Map.entry("comedies", "comedy"), Map.entry("funny", "comedy"),
            Map.entry("animated", "animation"), Map.entry("cartoon", "animation"), Map.entry("kids", "children"),
            Map.entry("scary", "horror"), Map.entry("detective", "mystery"), Map.entry("spy", "espionage"),
            Map.entry("sports", "sport"), Map.entry("historical", "history"), Map.entry("biopic", "biography"),
            Map.entry("documentaries", "documentary"), Map.entry("musicals", "musical"));

    // ---------------------------------------------------------------- the person's history

    /** Titles not to recommend again: watched, rated, or turned down in an earlier session. */
    public Set<Long> excludedFor(long userId) {
        return Set.copyOf(jdbc.sql("""
                SELECT title_id FROM watch_history WHERE user_id = :u
                UNION SELECT title_id FROM user_ratings WHERE user_id = :u
                UNION SELECT title_id FROM user_title_signals WHERE user_id = :u AND signal IN ('dislike', 'not_my_mood')
                """).param("u", userId).query(Long.class).list());
    }

    public Set<Long> savedBy(long userId) {
        return Set.copyOf(jdbc.sql("SELECT i.title_id FROM watchlist_items i JOIN watchlists w ON w.id = i.watchlist_id WHERE w.user_id = :u")
                .param("u", userId).query(Long.class).list());
    }

    /** A title the person showed they enjoyed, with its emotional profile. */
    public record Felt(long id, String title, Map<String, Integer> scores) {}

    /**
     * Profiles of titles the person enjoyed (liked in Mood AI, saved, or rated 8+) or turned away
     * ("dislike", "not my mood"), most recent first. Used only while personalisation is on.
     */
    public List<Felt> felt(long userId, boolean enjoyed) {
        String ids = enjoyed ? """
                SELECT title_id, created_at FROM user_title_signals WHERE user_id = :u AND signal = 'like'
                UNION ALL SELECT i.title_id, i.added_at FROM watchlist_items i JOIN watchlists w ON w.id = i.watchlist_id WHERE w.user_id = :u
                UNION ALL SELECT title_id, rated_at FROM user_ratings WHERE user_id = :u AND rating >= 8"""
                : "SELECT title_id, created_at FROM user_title_signals WHERE user_id = :u AND signal IN ('dislike', 'not_my_mood')";
        return jdbc.sql("SELECT t.id, COALESCE(t.international_title, t.original_title) AS name, p.* FROM (SELECT title_id, max(created_at) AS at FROM ("
                        + ids + ") x(title_id, created_at) GROUP BY title_id) f"
                        + " JOIN titles t ON t.id = f.title_id JOIN title_emotional_profiles p ON p.title_id = t.id ORDER BY f.at DESC, t.id LIMIT 40")
                .param("u", userId)
                .query((rs, n) -> {
                    Map<String, Integer> scores = new LinkedHashMap<>();
                    for (String a : Emotions.ATTRIBUTES) scores.put(a, rs.getInt(a));
                    return new Felt(rs.getLong("id"), rs.getString("name"), scores);
                }).list();
    }

    /** Genres of titles the person liked in recommendations. */
    public List<String> likedGenres(long userId) {
        return jdbc.sql("""
                SELECT g.slug FROM user_title_signals s JOIN title_genres tg ON tg.title_id = s.title_id JOIN genres g ON g.id = tg.genre_id
                WHERE s.user_id = :u AND s.signal = 'like' GROUP BY 1 ORDER BY count(*) DESC LIMIT 4""")
                .param("u", userId).query(String.class).list();
    }

    public void signal(long userId, long titleId, String signal) {
        jdbc.sql("""
                INSERT INTO user_title_signals (user_id, title_id, signal) VALUES (:u, :t, :s)
                ON CONFLICT (user_id, title_id) DO UPDATE SET signal = EXCLUDED.signal, created_at = now()""")
                .param("u", userId).param("t", titleId).param("s", signal).update();
    }

    public void clearSignal(long userId, long titleId) {
        jdbc.sql("DELETE FROM user_title_signals WHERE user_id = :u AND title_id = :t").param("u", userId).param("t", titleId).update();
    }

    // ---------------------------------------------------------------- mood history (opt-in)

    public UUID saveSession(long userId, String text, String interpretationJson, List<Long> resultIds, String model) {
        return jdbc.sql("""
                INSERT INTO recommendation_sessions (user_id, request_text, interpretation, result_title_ids, model)
                VALUES (:u, :t, CAST(:i AS JSONB), CAST(:r AS BIGINT[]), :m) RETURNING public_id""")
                .param("u", userId).param("t", text).param("i", interpretationJson)
                .param("r", resultIds.toArray(Long[]::new)).param("m", model)
                .query(UUID.class).single();
    }

    public Optional<Long> sessionId(long userId, UUID publicId) {
        return jdbc.sql("SELECT id FROM recommendation_sessions WHERE user_id = :u AND public_id = :p")
                .param("u", userId).param("p", publicId).query(Long.class).optional();
    }

    public void sessionFeedback(long sessionId, long titleId, String signal) {
        jdbc.sql("""
                INSERT INTO recommendation_feedback (session_id, title_id, signal) VALUES (:s, :t, :g)
                ON CONFLICT (session_id, title_id, signal) DO NOTHING""")
                .param("s", sessionId).param("t", titleId).param("g", signal).update();
    }

    public record HistoryEntry(UUID id, String text, OffsetDateTime createdAt, int results) {}

    public List<HistoryEntry> history(long userId, int limit) {
        return jdbc.sql("""
                SELECT public_id, request_text, created_at, cardinality(result_title_ids) FROM recommendation_sessions
                WHERE user_id = :u AND request_text IS NOT NULL ORDER BY created_at DESC LIMIT :n""")
                .param("u", userId).param("n", limit)
                .query((rs, n) -> new HistoryEntry(rs.getObject(1, UUID.class), rs.getString(2),
                        rs.getObject(3, OffsetDateTime.class), rs.getInt(4)))
                .list();
    }

    public boolean deleteSession(long userId, UUID publicId) {
        return jdbc.sql("DELETE FROM recommendation_sessions WHERE user_id = :u AND public_id = :p")
                .param("u", userId).param("p", publicId).update() > 0;
    }

    // ---------------------------------------------------------------- similar feeling

    public record Similar(long id, Map<String, Integer> scores) {}

    /**
     * Titles that feel alike: closeness of emotional profiles first, closeness in meaning second
     * (spec §5.4, "Similar Feeling"). Titles without a vector still compete on feel alone.
     */
    public List<Similar> similar(long titleId, String model, int limit) {
        String dist = Emotions.ATTRIBUTES.stream().map(a -> "(p." + a + " - s." + a + ")^2").collect(Collectors.joining(" + "));
        return jdbc.sql("""
                WITH s AS (SELECT p.*, (SELECT embedding FROM title_embeddings WHERE title_id = :id AND model = :model) AS v
                           FROM title_emotional_profiles p WHERE p.title_id = :id)
                SELECT t.id, p.* FROM s, titles t
                JOIN title_emotional_profiles p ON p.title_id = t.id
                LEFT JOIN title_embeddings e ON e.title_id = t.id AND e.model = :model
                WHERE t.id <> :id
                ORDER BY 0.6 * (1 - sqrt(%s) / 42.43)
                       + 0.4 * COALESCE(1 - (e.embedding <=> s.v), 0.25)
                       + 0.0005 * t.popularity DESC, t.id
                LIMIT :n""".formatted(dist))
                .param("id", titleId).param("model", model == null ? "" : model).param("n", limit)
                .query((rs, n) -> {
                    Map<String, Integer> scores = new LinkedHashMap<>();
                    for (String a : Emotions.ATTRIBUTES) scores.put(a, rs.getInt(a));
                    return new Similar(rs.getLong("id"), scores);
                })
                .list();
    }
}
