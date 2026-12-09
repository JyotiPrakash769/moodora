package app.moodora.discover;

import java.sql.Array;
import java.sql.SQLException;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Discover's matching, in PostgreSQL. Candidates come from trigram indexes over every name a title has (original,
 * international, aliases) and its people, plus, for descriptions, the words of its synopsis and its embedding. Each
 * candidate is then scored on all of them at once, so "dicaprio dream" finds Inception through the actor and the
 * story together.
 */
@Repository
class DiscoverRepository {
    private final JdbcClient jdbc;

    DiscoverRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The query in the same normalised form as the indexes, and the story words as a tsquery. */
    record Normalised(String q, String qs, String[] words, String[] lexemes, String tsquery) {}

    Normalised normalise(DiscoverQuery dq) {
        return jdbc.sql("""
                SELECT search_norm(:raw) AS q, search_norm(:stripped) AS qs,
                       ARRAY(SELECT DISTINCT search_norm(w) FROM unnest(CAST(:words AS TEXT[])) w
                             WHERE search_norm(w) <> '') AS words,
                       ARRAY(SELECT lexeme FROM unnest(to_tsvector('english', :stripped))) AS lexemes,
                       (SELECT string_agg(quote_literal(lexeme), ' | ') FROM unnest(to_tsvector('english', :stripped))) AS tsq
                """)
                .param("raw", dq.raw()).param("stripped", dq.stripped()).param("words", dq.words().toArray(String[]::new))
                .query((rs, n) -> new Normalised(rs.getString("q"), rs.getString("qs"), strings(rs.getArray("words")),
                        strings(rs.getArray("lexemes")), rs.getString("tsq")))
                .single();
    }

    /** Whether the query is exactly some title's name (any of its names), so a story search can be skipped. */
    boolean isAName(Normalised n) {
        return jdbc.sql("""
                SELECT EXISTS (SELECT 1 FROM titles WHERE search_norm(original_title) = :q OR search_norm(international_title) = :q)
                    OR EXISTS (SELECT 1 FROM title_aliases WHERE search_norm(alias) = :q)
                """).param("q", n.q()).query(Boolean.class).single();
    }

    /** One scored candidate. Component scores are 0..1; [score] is what results are ordered by. */
    record Scored(long titleId, double score, String nameHit, String nameKind, double nameScore,
                  String personHit, String personRole, double personScore, double storyScore) {}

    /**
     * @param story also match the synopsis (and [vector], when given): for full searches, not as-you-type.
     */
    List<Scored> search(Normalised n, DiscoverQuery dq, boolean story, String vector, String model, int limit) {
        boolean fts = story && n.tsquery() != null && n.lexemes().length > 0;
        boolean emb = story && vector != null && model != null;
        String storyCandidates = (fts ? """
                    UNION
                    (SELECT id FROM titles WHERE to_tsvector('english', COALESCE(synopsis, '')) @@ CAST(:tsq AS tsquery)
                     ORDER BY ts_rank_cd(to_tsvector('english', COALESCE(synopsis, '')), CAST(:tsq AS tsquery)) DESC, popularity DESC
                     LIMIT 150)
                """ : "") + (emb ? """
                    UNION
                    (SELECT title_id FROM title_embeddings WHERE model = :model
                     ORDER BY embedding <=> CAST(:vec AS vector) LIMIT 60)
                """ : "");
        // Share of the story's words found in the synopsis; and how close the embedding is, rescaled so that an
        // unrelated title (cosine ~0.3) scores 0 and a strong match (~0.7) scores 1.
        // One shared word ("titanic" in a synopsis) says little about the story; it counts fully from three.
        double ftsWeight = Math.min(1, (n.lexemes().length - 1) / 2.0);
        String ftsScore = fts && ftsWeight > 0 ? ftsWeight + """
                 * (SELECT count(*) FROM unnest(CAST(:lex AS TEXT[])) l WHERE l = ANY(tsvector_to_array(hay.tv)))::real
                 / cardinality(CAST(:lex AS TEXT[]))""" : "0";
        String embScore = emb ? """
                COALESCE((SELECT GREATEST(0, LEAST(1, (0.70 - (e.embedding <=> CAST(:vec AS vector))) / 0.40))
                          FROM title_embeddings e WHERE e.title_id = t.id AND e.model = :model), 0)""" : "0";

        String sql = """
                WITH
                -- How famous a title is among those from the same provider: their popularity scales differ
                -- (TVmaze bunches at 75-85, Wikidata spreads from 2 to 86).
                fame AS (SELECT id, percent_rank() OVER (PARTITION BY source_id ORDER BY popularity) AS pr FROM titles),
                names AS (
                    SELECT id AS title_id, original_title AS name FROM titles
                    UNION ALL SELECT id, international_title FROM titles WHERE international_title IS NOT NULL
                    UNION ALL SELECT title_id, alias FROM title_aliases),
                cand AS (
                    (SELECT title_id FROM names
                     WHERE search_norm(name) % :qs OR :qs <% search_norm(name) OR search_norm(name) LIKE :prefix
                        OR search_norm(name) % :q
                     LIMIT 400)
                    UNION
                    (SELECT n.title_id FROM unnest(CAST(:words AS TEXT[])) w JOIN names n ON w <% search_norm(n.name) LIMIT 300)
                    UNION
                    (SELECT tp.title_id
                     FROM unnest(array_append(CAST(:words AS TEXT[]), CAST(:qs AS TEXT))) w
                     CROSS JOIN LATERAL (SELECT id FROM people WHERE w <% search_norm(name)
                                         ORDER BY word_similarity(w, search_norm(name)) DESC LIMIT 12) pe
                     JOIN title_people tp ON tp.person_id = pe.id
                     JOIN titles tt ON tt.id = tp.title_id
                     ORDER BY tt.popularity DESC LIMIT 250)
                    {STORY_CANDIDATES}
                ),
                scored AS (
                    SELECT t.id, t.release_year, t.content_type, t.popularity, fame.pr AS fame,
                           nm.name AS name_hit, nm.kind AS name_kind, COALESCE(nm.s, 0) AS name_score,
                           pp.name AS person_hit, pp.role AS person_role, COALESCE(pp.s, 0) AS person_score,
                           GREATEST({EMB_SCORE}, 0.85 * {FTS_SCORE}) AS story_score,
                           -- Share of the query's words that something about the title explains: a name, a person
                           -- or the synopsis. "dicaprio dream" should explain both words, not just "dream".
                           CASE WHEN cardinality(CAST(:words AS TEXT[])) < 2 THEN 1 ELSE
                               (SELECT count(*) FILTER (WHERE word_similarity(w, hay.names) >= 0.75
                                                           OR word_similarity(w, hay.people) >= 0.8
                                                           OR hay.tv @@ plainto_tsquery('english', w))::real
                                FROM unnest(CAST(:words AS TEXT[])) w) / cardinality(CAST(:words AS TEXT[]))
                           END AS coverage
                    FROM cand c JOIN titles t ON t.id = c.title_id JOIN fame ON fame.id = t.id
                    CROSS JOIN LATERAL (
                        SELECT search_norm(concat_ws(' ', t.original_title, t.international_title,
                                   (SELECT string_agg(alias, ' ') FROM title_aliases WHERE title_id = t.id))) AS names,
                               COALESCE((SELECT search_norm(string_agg(pe.name, ' ')) FROM title_people tp
                                         JOIN people pe ON pe.id = tp.person_id WHERE tp.title_id = t.id), '') AS people,
                               to_tsvector('english', COALESCE(t.synopsis, '')) AS tv) hay
                    LEFT JOIN LATERAL (
                        SELECT y.name, y.kind, GREATEST(name_match(y.nn, :q), name_match(y.nn, :qs)) AS s
                        FROM (SELECT t.original_title AS name, 'title' AS kind, search_norm(t.original_title) AS nn
                              UNION ALL SELECT t.international_title, 'title', search_norm(t.international_title)
                                        WHERE t.international_title IS NOT NULL
                              UNION ALL SELECT a.alias, 'alias', search_norm(a.alias)
                                        FROM title_aliases a WHERE a.title_id = t.id) y
                        ORDER BY s DESC, (y.kind = 'title') DESC LIMIT 1) nm ON true
                    LEFT JOIN LATERAL (
                        SELECT pe.name, tp.role, x.s
                        FROM title_people tp JOIN people pe ON pe.id = tp.person_id
                        CROSS JOIN LATERAL (
                            -- A person matched by one word of a longer query counts for that word's share of it.
                            SELECT max(CASE WHEN word_similarity(w, search_norm(pe.name)) >= 0.7
                                            THEN word_similarity(w, search_norm(pe.name))
                                                 * LEAST(1, length(w)::real / GREATEST(length(CAST(:qs AS TEXT)), 1))
                                            ELSE 0 END) AS s
                            FROM unnest(array_append(CAST(:words AS TEXT[]), CAST(:qs AS TEXT))) w) x
                        WHERE tp.title_id = t.id AND x.s > 0
                        ORDER BY x.s DESC, CASE tp.role WHEN 'director' THEN 0 WHEN 'creator' THEN 1 WHEN 'cast' THEN 2 ELSE 3 END,
                                 tp.billing NULLS LAST
                        LIMIT 1) pp ON true
                )
                SELECT s.*,
                       (name_score + 0.8 * person_score + 0.6 * story_score) * (0.55 + 0.45 * coverage)
                       -- A year someone typed nearly always means that release ("titanic 1997").
                       + CASE WHEN CAST(:year AS INT) IS NULL OR release_year IS NULL THEN 0
                              WHEN release_year = CAST(:year AS INT) THEN 0.2
                              WHEN abs(release_year - CAST(:year AS INT)) = 1 THEN 0.05 ELSE -0.15 END
                       + CASE WHEN content_type = ANY(CAST(:types AS TEXT[])) THEN 0.08 ELSE 0 END
                       -- Fame breaks ties, and matters more while only a letter or two is typed ("in" → Inception).
                       + (0.06 + 0.06 * GREATEST(0, 5 - length(CAST(:qs AS TEXT))))
                         * fame AS score
                FROM scored s
                ORDER BY score DESC, popularity DESC, id
                LIMIT :limit
                """.replace("{STORY_CANDIDATES}", storyCandidates).replace("{EMB_SCORE}", embScore)
                .replace("{FTS_SCORE}", ftsScore);

        var spec = jdbc.sql(sql)
                .param("q", n.q()).param("qs", n.qs()).param("prefix", n.qs() + "%")
                .param("words", n.words())
                .param("year", dq.year()).param("types", dq.types().toArray(String[]::new))
                .param("limit", limit);
        if (fts) spec = spec.param("tsq", n.tsquery()).param("lex", n.lexemes());
        if (emb) spec = spec.param("vec", vector).param("model", model);
        return spec.query((rs, i) -> new Scored(rs.getLong("id"), rs.getDouble("score"),
                        rs.getString("name_hit"), rs.getString("name_kind"), rs.getDouble("name_score"),
                        rs.getString("person_hit"), rs.getString("person_role"), rs.getDouble("person_score"),
                        rs.getDouble("story_score")))
                .list();
    }

    record Person(String name, List<String> roles, long titles, List<String> knownFor) {}

    /** People whose name is what was typed ("shah rukh", "miyazaki"), with what they're best known for. */
    List<Person> people(Normalised n, int limit) {
        if (n.qs().length() < 3) return List.of();
        return jdbc.sql("""
                SELECT pe.name,
                       ARRAY(SELECT DISTINCT role FROM title_people WHERE person_id = pe.id ORDER BY role) AS roles,
                       (SELECT count(DISTINCT title_id) FROM title_people WHERE person_id = pe.id) AS titles,
                       ARRAY(SELECT COALESCE(t.international_title, t.original_title)
                             FROM (SELECT DISTINCT title_id FROM title_people WHERE person_id = pe.id) x
                             JOIN titles t ON t.id = x.title_id ORDER BY t.popularity DESC LIMIT 3) AS known_for
                FROM people pe
                WHERE :qs <% search_norm(pe.name) AND word_similarity(:qs, search_norm(pe.name)) >= 0.8
                  AND EXISTS (SELECT 1 FROM title_people WHERE person_id = pe.id)
                ORDER BY word_similarity(:qs, search_norm(pe.name)) DESC,
                         (SELECT max(t.popularity) FROM title_people tp JOIN titles t ON t.id = tp.title_id
                          WHERE tp.person_id = pe.id) DESC NULLS LAST
                LIMIT :limit
                """)
                .param("qs", n.qs()).param("limit", limit)
                .query((rs, i) -> new Person(rs.getString("name"), List.of(strings(rs.getArray("roles"))),
                        rs.getLong("titles"), List.of(strings(rs.getArray("known_for")))))
                .list();
    }

    private static String[] strings(Array a) throws SQLException {
        return a == null ? new String[0] : (String[]) a.getArray();
    }
}
