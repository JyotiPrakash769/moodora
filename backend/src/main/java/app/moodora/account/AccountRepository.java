package app.moodora.account;

import app.moodora.account.AccountDtos.Me;
import app.moodora.account.AccountDtos.Preferences;
import app.moodora.account.AccountDtos.Session;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class AccountRepository {
    private final JdbcClient jdbc;

    public AccountRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Credentials(long id, String passwordHash) {}

    /** Creates the account with default preferences and an empty default watchlist. */
    public long create(String username, String passwordHash, String displayName) {
        long id = jdbc.sql("INSERT INTO users (username, password_hash, display_name) VALUES (:u, :p, :d) RETURNING id")
                .param("u", username).param("p", passwordHash).param("d", blankToNull(displayName))
                .query(Long.class).single();
        jdbc.sql("INSERT INTO user_preferences (user_id) VALUES (:id)").param("id", id).update();
        jdbc.sql("INSERT INTO watchlists (user_id, name, is_default) VALUES (:id, 'Watchlist', TRUE)").param("id", id).update();
        return id;
    }

    public Optional<Credentials> credentials(String username) {
        return jdbc.sql("SELECT id, password_hash FROM users WHERE lower(username) = lower(:u)").param("u", username)
                .query((rs, n) -> new Credentials(rs.getLong(1), rs.getString(2))).optional();
    }

    public String passwordHash(long id) {
        return jdbc.sql("SELECT password_hash FROM users WHERE id = :id").param("id", id).query(String.class).single();
    }

    public void setPasswordHash(long id, String hash) {
        jdbc.sql("UPDATE users SET password_hash = :h WHERE id = :id").param("h", hash).param("id", id).update();
    }

    public Me me(long id) {
        return jdbc.sql("SELECT public_id, username, display_name, created_at FROM users WHERE id = :id").param("id", id)
                .query((rs, n) -> new Me(rs.getObject(1, UUID.class), rs.getString(2), rs.getString(3), instant(rs, 4)))
                .single();
    }

    public void setDisplayName(long id, String name) {
        jdbc.sql("UPDATE users SET display_name = :d WHERE id = :id").param("d", blankToNull(name)).param("id", id).update();
    }

    /** Erases the account. Every personal table cascades from users (lists, ratings, notes, history, sessions, tokens). */
    public void delete(long id) {
        jdbc.sql("DELETE FROM users WHERE id = :id").param("id", id).update();
    }

    public Preferences preferences(long id) {
        return jdbc.sql("""
                SELECT personalisation_enabled, save_mood_history, preferred_languages, favourite_countries,
                       favourite_genres, ending_preference, region, reduced_motion
                FROM user_preferences WHERE user_id = :id""").param("id", id)
                .query((rs, n) -> new Preferences(rs.getBoolean(1), rs.getBoolean(2), strings(rs.getArray(3)),
                        strings(rs.getArray(4)), strings(rs.getArray(5)), rs.getString(6),
                        rs.getString(7) == null ? null : rs.getString(7).strip(), rs.getBoolean(8)))
                .single();
    }

    public void savePreferences(long id, Preferences p) {
        jdbc.sql("""
                UPDATE user_preferences SET personalisation_enabled = :pe, save_mood_history = :smh,
                       preferred_languages = CAST(:langs AS TEXT[]), favourite_countries = CAST(:ccs AS CHAR(2)[]),
                       favourite_genres = CAST(:genres AS TEXT[]), ending_preference = :ending, region = :region,
                       reduced_motion = :rm, updated_at = now()
                WHERE user_id = :id""")
                .param("pe", p.personalisationEnabled()).param("smh", p.saveMoodHistory())
                .param("langs", distinct(p.preferredLanguages(), false))
                .param("ccs", distinct(p.favouriteCountries(), true))
                .param("genres", distinct(p.favouriteGenres(), false))
                .param("ending", p.endingPreference())
                .param("region", p.region() == null ? null : p.region().toUpperCase(Locale.ROOT))
                .param("rm", p.reducedMotion()).param("id", id).update();
        // Turning mood history off also forgets what was kept so far.
        if (!p.saveMoodHistory()) clearRecommendationHistory(id);
    }

    public int clearRecommendationHistory(long id) {
        // Reactions to recommendations are part of that history (spec §5.3).
        jdbc.sql("DELETE FROM user_title_signals WHERE user_id = :id").param("id", id).update();
        return jdbc.sql("DELETE FROM recommendation_sessions WHERE user_id = :id").param("id", id).update();
    }

    public List<Session> sessions(long id, byte[] currentHash) {
        return jdbc.sql("""
                SELECT client, created_at, last_used_at, token_hash = :cur FROM auth_tokens
                WHERE user_id = :id AND expires_at > now() ORDER BY last_used_at DESC""")
                .param("id", id).param("cur", currentHash)
                .query((rs, n) -> new Session(rs.getString(1), instant(rs, 2), instant(rs, 3), rs.getBoolean(4))).list();
    }

    /** Everything MOODORA holds about the person, in one readable document. */
    public Map<String, Object> export(long id) {
        var out = new LinkedHashMap<String, Object>();
        out.put("exportedAt", Instant.now());
        out.put("account", me(id));
        out.put("preferences", preferences(id));
        out.put("lists", jdbc.sql("""
                SELECT w.name, w.is_default, w.created_at,
                       COALESCE(json_agg(json_build_object('title', COALESCE(t.international_title, t.original_title),
                                'year', t.release_year, 'titleId', t.public_id, 'addedAt', i.added_at)
                                ORDER BY i.added_at) FILTER (WHERE i.id IS NOT NULL), '[]') AS items
                FROM watchlists w LEFT JOIN watchlist_items i ON i.watchlist_id = w.id LEFT JOIN titles t ON t.id = i.title_id
                WHERE w.user_id = :id GROUP BY w.id ORDER BY w.is_default DESC, w.created_at""").param("id", id)
                .query((rs, n) -> row("name", rs.getString(1), "default", rs.getBoolean(2), "createdAt", instant(rs, 3),
                        "items", new RawJson(rs.getString(4)))).list());
        out.put("watched", titled(id, "SELECT h.title_id, h.watched_at AS at, NULL AS extra FROM watch_history h WHERE h.user_id = :id"));
        out.put("ratings", titled(id, "SELECT r.title_id, r.rated_at AS at, r.rating::text AS extra FROM user_ratings r WHERE r.user_id = :id"));
        out.put("notes", titled(id, "SELECT n.title_id, n.updated_at AS at, n.note AS extra FROM user_notes n WHERE n.user_id = :id"));
        out.put("recommendationFeedback", jdbc.sql("""
                SELECT t.public_id, COALESCE(t.international_title, t.original_title), s.signal, s.created_at
                FROM user_title_signals s JOIN titles t ON t.id = s.title_id WHERE s.user_id = :id ORDER BY s.created_at""")
                .param("id", id)
                .query((rs, n) -> row("titleId", rs.getObject(1, java.util.UUID.class), "title", rs.getString(2),
                        "signal", rs.getString(3), "at", instant(rs, 4))).list());
        out.put("moodHistory", jdbc.sql("""
                SELECT created_at, request_text, interpretation::text, model FROM recommendation_sessions
                WHERE user_id = :id ORDER BY created_at""").param("id", id)
                .query((rs, n) -> row("at", instant(rs, 1), "request", rs.getString(2),
                        "interpretation", new RawJson(rs.getString(3)), "model", rs.getString(4))).list());
        out.put("signedInDevices", jdbc.sql("SELECT client, created_at, last_used_at FROM auth_tokens WHERE user_id = :id")
                .param("id", id).query((rs, n) -> row("client", rs.getString(1), "since", instant(rs, 2), "lastUsed", instant(rs, 3)))
                .list());
        return out;
    }

    /** Pre-rendered JSON from Postgres, written through as-is by Jackson. */
    public record RawJson(String json) {
        @com.fasterxml.jackson.annotation.JsonValue
        @com.fasterxml.jackson.annotation.JsonRawValue
        public String json() { return json; }
    }

    private List<Map<String, Object>> titled(long id, String inner) {
        return jdbc.sql("SELECT COALESCE(t.international_title, t.original_title), t.release_year, t.public_id, x.at, x.extra FROM ("
                        + inner + ") x JOIN titles t ON t.id = x.title_id ORDER BY x.at").param("id", id)
                .query((rs, n) -> {
                    var m = row("title", rs.getString(1), "year", rs.getObject(2), "titleId", rs.getObject(3), "at", instant(rs, 4));
                    if (rs.getString(5) != null) m.put("value", rs.getString(5));
                    return m;
                }).list();
    }

    private static Map<String, Object> row(Object... kv) {
        var m = new LinkedHashMap<String, Object>();
        for (int i = 0; i < kv.length; i += 2) m.put((String) kv[i], kv[i + 1]);
        return m;
    }

    private static String[] distinct(List<String> values, boolean upper) {
        return values.stream().map(v -> upper ? v.toUpperCase(Locale.ROOT) : v).distinct().toArray(String[]::new);
    }

    static Instant instant(ResultSet rs, int col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }

    private static List<String> strings(Array a) throws SQLException {
        if (a == null) return List.of();
        return java.util.Arrays.stream((String[]) a.getArray()).map(String::strip).toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
