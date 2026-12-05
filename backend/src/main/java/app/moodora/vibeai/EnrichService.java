package app.moodora.vibeai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Builds the emotional catalogue and the semantic index (spec §12.2, stages 2 and 3).
 * Every job is resumable: it only touches titles that still need work, so it can be stopped and rerun.
 */
@Service
public class EnrichService {
    private static final Logger log = LoggerFactory.getLogger(EnrichService.class);
    static final double MODEL_WEIGHT = 0.6;
    private static final String COLS = String.join(", ", Emotions.ATTRIBUTES);

    private final JdbcClient jdbc;
    private final VibeAiClient ai;
    private final ForegroundGate gate;

    public EnrichService(JdbcClient jdbc, VibeAiClient ai, ForegroundGate gate) {
        this.jdbc = jdbc;
        this.ai = ai;
        this.gate = gate;
    }

    private record Facts(long id, String title, Integer year, String type, List<String> genres, String synopsis) {}

    private static final String FACTS_SELECT = """
            SELECT t.id, COALESCE(t.international_title, t.original_title) AS title, t.release_year, t.content_type, t.synopsis,
                   ARRAY(SELECT g.slug FROM title_genres tg JOIN genres g ON g.id = tg.genre_id WHERE tg.title_id = t.id ORDER BY g.slug) AS genres
            FROM titles t
            """;

    private List<Facts> facts(String where, int limit) {
        return jdbc.sql(FACTS_SELECT + where + " ORDER BY t.popularity DESC, t.id LIMIT :limit")
                .param("limit", limit)
                .query((rs, n) -> new Facts(rs.getLong("id"), rs.getString("title"), rs.getObject("release_year", Integer.class),
                        rs.getString("content_type"), List.of((String[]) rs.getArray("genres").getArray()), rs.getString("synopsis")))
                .list();
    }

    /** Gives every title without a profile a rule-based one. Cheap: runs at every startup. */
    public int ruleProfiles() {
        int done = 0;
        for (List<Facts> batch; !(batch = facts("WHERE NOT EXISTS (SELECT 1 FROM title_emotional_profiles p WHERE p.title_id = t.id)", 500)).isEmpty(); ) {
            for (Facts f : batch) {
                save(f.id(), RuleProfiler.profile(f.genres(), f.synopsis()), "rules");
                done++;
            }
        }
        if (done > 0) log.info("Rule-based emotional profiles created for {} titles", done);
        return done;
    }

    /**
     * Asks the local model to read titles that have a synopsis, most popular first. Replaces rule-based
     * profiles only: hand-written ('manual') and community profiles are never overwritten.
     */
    public int aiProfiles(int limit) {
        var todo = facts("""
                JOIN title_emotional_profiles p ON p.title_id = t.id
                WHERE p.method = 'rules' AND NOT p.verified AND t.synopsis IS NOT NULL AND length(t.synopsis) >= 40""", limit);
        int done = 0, failed = 0;
        for (Facts f : todo) {
            gate.waitForQuiet();
            var rules = RuleProfiler.profile(f.genres(), f.synopsis());
            var result = ai.profile(new VibeAiClient.TitleFacts(String.valueOf(f.id()), f.title(), f.year(), f.type(),
                    f.genres(), f.synopsis(), List.of()));
            if (result.isEmpty()) {
                if (++failed >= 5 && done == 0) {
                    log.warn("The language model isn't answering; stopping AI profiling. Rule-based profiles stay in place.");
                    break;
                }
                continue;
            }
            // A 3B model notices what sets a title apart but rates nearly everything as intense; blending with the
            // genre-based reading keeps the distinctions and pulls the inflation back. Gaps keep the rule value.
            var merged = new LinkedHashMap<String, Integer>();
            rules.forEach((a, r) -> {
                Integer m = result.get().scores().get(a);
                merged.put(a, m == null ? r : (int) Math.round(MODEL_WEIGHT * m + (1 - MODEL_WEIGHT) * r));
            });
            save(f.id(), merged, "ai");
            if (++done % 50 == 0) log.info("AI emotional profiles: {}/{}", done, todo.size());
        }
        log.info("AI emotional profiles: {} written, {} skipped", done, todo.size() - done);
        return done;
    }

    private void save(long titleId, Map<String, Integer> scores, String method) {
        String values = Emotions.ATTRIBUTES.stream().map(a -> ":" + a).collect(Collectors.joining(", "));
        String updates = Emotions.ATTRIBUTES.stream().map(a -> a + " = EXCLUDED." + a).collect(Collectors.joining(", "));
        var spec = jdbc.sql("""
                INSERT INTO title_emotional_profiles (title_id, %s, verified, method, taxonomy_version)
                VALUES (:id, %s, FALSE, :method, :tv)
                ON CONFLICT (title_id) DO UPDATE SET %s, method = EXCLUDED.method,
                    taxonomy_version = EXCLUDED.taxonomy_version, updated_at = now()
                WHERE title_emotional_profiles.method IN ('rules', 'ai') AND NOT title_emotional_profiles.verified
                """.formatted(COLS, values, updates))
                .param("id", titleId).param("method", method).param("tv", Emotions.TAXONOMY_VERSION);
        for (String a : Emotions.ATTRIBUTES) spec = spec.param(a, scores.getOrDefault(a, 0));
        spec.update();
    }

    // ---------------------------------------------------------------- embeddings

    /** What a title "is about", in words the multilingual model can compare with a mood request. */
    private static final String EMBED_TEXT_SELECT = """
            SELECT t.id, concat_ws('. ',
                       COALESCE(t.international_title, t.original_title),
                       NULLIF(t.original_title, COALESCE(t.international_title, t.original_title)),
                       replace(t.content_type, '_', ' ') || COALESCE(' from ' || c.name, '') || COALESCE(' in ' || l.name, ''),
                       (SELECT string_agg(g.name, ', ' ORDER BY g.name) FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
                        WHERE tg.title_id = t.id),
                       t.synopsis) AS text
            FROM titles t
            LEFT JOIN countries c ON c.code = t.country_code
            LEFT JOIN languages l ON l.code = t.original_language
            """;

    /** Embeds titles that have no vector yet, or whose text changed since. Returns how many were written. */
    public int embeddings(int limit) {
        var rows = jdbc.sql(EMBED_TEXT_SELECT + " ORDER BY t.popularity DESC, t.id")
                .query((rs, n) -> Map.entry(rs.getLong("id"), rs.getString("text"))).list();
        Map<Long, String> existing = new java.util.HashMap<>();
        jdbc.sql("SELECT title_id, source_hash FROM title_embeddings").query((rs, n) -> {
            existing.put(rs.getLong(1), rs.getString(2));
            return null;
        }).list();
        var todo = new ArrayList<Map.Entry<Long, String>>();
        for (var r : rows) {
            if (!sha(r.getValue()).equals(existing.get(r.getKey()))) todo.add(r);
            if (todo.size() >= limit) break;
        }
        if (todo.isEmpty()) return 0;
        log.info("Embedding {} titles", todo.size());
        int done = 0;
        for (int i = 0; i < todo.size(); i += 32) {
            var batch = todo.subList(i, Math.min(i + 32, todo.size()));
            gate.waitForQuiet();
            var texts = batch.stream().map(Map.Entry::getValue).toList();
            var result = ai.embed(texts);
            if (result.isEmpty()) result = ai.embed(texts);   // the first call may only have woken the model
            if (result.isEmpty()) {
                log.warn("The embedding model isn't answering; stopping after {} titles.", done);
                break;
            }
            var r = result.get();
            if (r.dims() != 768) throw new IllegalStateException("Expected 768-dim vectors, got " + r.dims() + " from " + r.model());
            jdbc.sql("DELETE FROM title_embeddings WHERE model <> :m").param("m", r.model()).update();
            for (int j = 0; j < batch.size(); j++) {
                jdbc.sql("""
                        INSERT INTO title_embeddings (title_id, model, embedding, source_hash) VALUES (:id, :m, CAST(:v AS vector), :h)
                        ON CONFLICT (title_id, model) DO UPDATE SET embedding = EXCLUDED.embedding,
                            source_hash = EXCLUDED.source_hash, updated_at = now()""")
                        .param("id", batch.get(j).getKey()).param("m", r.model())
                        .param("v", vector(r.vectors().get(j))).param("h", sha(batch.get(j).getValue())).update();
            }
            done += batch.size();
            if (done % 640 == 0) log.info("Embedded {}/{}", done, todo.size());
        }
        log.info("Embedded {} titles", done);
        return done;
    }

    static String vector(List<Float> v) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(v.get(i));
        }
        return sb.append(']').toString();
    }

    private static String sha(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
