package app.moodora.library;

import app.moodora.library.LibraryDtos.ListInfo;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Every query is scoped by user id: one person can never read or change another's library. */
@Repository
public class LibraryRepository {
    private final JdbcClient jdbc;

    public LibraryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ------------------------------------------------------------------ lists

    private static final String LIST_SELECT = """
            SELECT w.id, w.public_id, w.name, w.is_default,
                   (SELECT count(*) FROM watchlist_items i WHERE i.watchlist_id = w.id) AS n
            FROM watchlists w WHERE w.user_id = :u""";

    public record ListRow(long id, ListInfo info) {}

    public List<ListRow> lists(long userId) {
        return jdbc.sql(LIST_SELECT + " ORDER BY w.is_default DESC, w.created_at, w.id").param("u", userId)
                .query(this::mapList).list();
    }

    public Optional<ListRow> list(long userId, UUID publicId) {
        return jdbc.sql(LIST_SELECT + " AND w.public_id = :p").param("u", userId).param("p", publicId)
                .query(this::mapList).optional();
    }

    public ListRow defaultList(long userId) {
        return jdbc.sql(LIST_SELECT + " AND w.is_default").param("u", userId).query(this::mapList).single();
    }

    public int countLists(long userId) {
        return jdbc.sql("SELECT count(*) FROM watchlists WHERE user_id = :u").param("u", userId).query(Integer.class).single();
    }

    public UUID createList(long userId, String name) {
        return jdbc.sql("INSERT INTO watchlists (user_id, name) VALUES (:u, :n) RETURNING public_id")
                .param("u", userId).param("n", name.strip()).query(UUID.class).single();
    }

    public void renameList(long listId, String name) {
        jdbc.sql("UPDATE watchlists SET name = :n WHERE id = :id").param("n", name.strip()).param("id", listId).update();
    }

    public void deleteList(long listId) {
        jdbc.sql("DELETE FROM watchlists WHERE id = :id AND NOT is_default").param("id", listId).update();
    }

    private ListRow mapList(ResultSet rs, int n) throws SQLException {
        return new ListRow(rs.getLong("id"), new ListInfo(rs.getObject("public_id", UUID.class), rs.getString("name"),
                rs.getBoolean("is_default"), rs.getInt("n")));
    }

    // ------------------------------------------------------------------ items

    public record ItemRow(long titleId, Instant addedAt) {}

    public List<ItemRow> items(long listId) {
        return jdbc.sql("SELECT title_id, added_at FROM watchlist_items WHERE watchlist_id = :l ORDER BY added_at DESC, id DESC")
                .param("l", listId).query((rs, n) -> new ItemRow(rs.getLong(1), instant(rs, 2))).list();
    }

    public void add(long listId, long titleId) {
        jdbc.sql("INSERT INTO watchlist_items (watchlist_id, title_id) VALUES (:l, :t) ON CONFLICT DO NOTHING")
                .param("l", listId).param("t", titleId).update();
    }

    public void remove(long listId, long titleId) {
        jdbc.sql("DELETE FROM watchlist_items WHERE watchlist_id = :l AND title_id = :t").param("l", listId).param("t", titleId).update();
    }

    // ------------------------------------------------------------------ per-title state

    public record State(List<UUID> lists, Instant watchedAt, Integer rating, String note) {}

    public State state(long userId, long titleId) {
        return jdbc.sql("""
                SELECT ARRAY(SELECT w.public_id FROM watchlist_items i JOIN watchlists w ON w.id = i.watchlist_id
                             WHERE w.user_id = :u AND i.title_id = :t ORDER BY w.is_default DESC, w.created_at) AS lists,
                       (SELECT watched_at FROM watch_history WHERE user_id = :u AND title_id = :t) AS watched_at,
                       (SELECT rating FROM user_ratings WHERE user_id = :u AND title_id = :t) AS rating,
                       (SELECT note FROM user_notes WHERE user_id = :u AND title_id = :t) AS note
                """).param("u", userId).param("t", titleId)
                .query((rs, n) -> new State(List.of((UUID[]) rs.getArray("lists").getArray()), instant(rs, 2),
                        rs.getObject("rating", Integer.class), rs.getString("note")))
                .single();
    }

    public void markWatched(long userId, long titleId) {
        jdbc.sql("INSERT INTO watch_history (user_id, title_id) VALUES (:u, :t) ON CONFLICT DO NOTHING")
                .param("u", userId).param("t", titleId).update();
    }

    /** Un-watching also drops the rating: a rating means "I've seen it". */
    public void unmarkWatched(long userId, long titleId) {
        jdbc.sql("DELETE FROM watch_history WHERE user_id = :u AND title_id = :t").param("u", userId).param("t", titleId).update();
        clearRating(userId, titleId);
    }

    public void rate(long userId, long titleId, int rating) {
        jdbc.sql("""
                INSERT INTO user_ratings (user_id, title_id, rating) VALUES (:u, :t, :r)
                ON CONFLICT (user_id, title_id) DO UPDATE SET rating = EXCLUDED.rating, rated_at = now()
                """).param("u", userId).param("t", titleId).param("r", rating).update();
        markWatched(userId, titleId);
    }

    public void clearRating(long userId, long titleId) {
        jdbc.sql("DELETE FROM user_ratings WHERE user_id = :u AND title_id = :t").param("u", userId).param("t", titleId).update();
    }

    public void setNote(long userId, long titleId, String note) {
        jdbc.sql("""
                INSERT INTO user_notes (user_id, title_id, note) VALUES (:u, :t, :n)
                ON CONFLICT (user_id, title_id) DO UPDATE SET note = EXCLUDED.note, updated_at = now()
                """).param("u", userId).param("t", titleId).param("n", note).update();
    }

    public void clearNote(long userId, long titleId) {
        jdbc.sql("DELETE FROM user_notes WHERE user_id = :u AND title_id = :t").param("u", userId).param("t", titleId).update();
    }

    public record WatchedRow(long titleId, Instant watchedAt, Integer rating) {}

    public List<WatchedRow> watched(long userId, int limit, int offset) {
        return jdbc.sql("""
                SELECT h.title_id, h.watched_at, r.rating FROM watch_history h
                LEFT JOIN user_ratings r ON r.user_id = h.user_id AND r.title_id = h.title_id
                WHERE h.user_id = :u ORDER BY h.watched_at DESC, h.id DESC LIMIT :l OFFSET :o
                """).param("u", userId).param("l", limit).param("o", offset)
                .query((rs, n) -> new WatchedRow(rs.getLong(1), instant(rs, 2), rs.getObject(3, Integer.class))).list();
    }

    public long countWatched(long userId) {
        return jdbc.sql("SELECT count(*) FROM watch_history WHERE user_id = :u").param("u", userId).query(Long.class).single();
    }

    /** Watched / rating / note for many titles at once, to decorate list items. */
    public record Marks(boolean watched, Integer rating, String note) {}

    public java.util.Map<Long, Marks> marks(long userId, List<Long> titleIds) {
        var out = new java.util.HashMap<Long, Marks>();
        if (titleIds.isEmpty()) return out;
        jdbc.sql("""
                SELECT t.id, h.title_id IS NOT NULL, r.rating, n.note
                FROM unnest(CAST(:ids AS BIGINT[])) AS t(id)
                LEFT JOIN watch_history h ON h.user_id = :u AND h.title_id = t.id
                LEFT JOIN user_ratings r ON r.user_id = :u AND r.title_id = t.id
                LEFT JOIN user_notes n ON n.user_id = :u AND n.title_id = t.id
                """).param("u", userId).param("ids", titleIds.toArray(Long[]::new))
                .query((rs, n) -> java.util.Map.entry(rs.getLong(1),
                        new Marks(rs.getBoolean(2), rs.getObject(3, Integer.class), rs.getString(4))))
                .list().forEach(e -> out.put(e.getKey(), e.getValue()));
        return out;
    }

    private static Instant instant(ResultSet rs, int col) throws SQLException {
        Timestamp t = rs.getTimestamp(col);
        return t == null ? null : t.toInstant();
    }
}
