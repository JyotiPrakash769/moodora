package app.moodora.vibeai;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * A first emotional reading of a title from its genres and the wording of its synopsis.
 * Coarse by design: it gives every title a usable profile, and the local model refines
 * titles with a synopsis later. Never presented as fact (method = 'rules').
 */
public final class RuleProfiler {
    private RuleProfiler() {}

    /** What each genre typically brings. Attributes not listed stay at the baseline. */
    private static final Map<String, Map<String, Integer>> GENRE = Map.ofEntries(
            Map.entry("romance", Map.of("romance", 8, "warmth", 6, "happiness", 5, "hopefulness", 5)),
            Map.entry("comedy", Map.of("humour", 8, "happiness", 6, "comfort", 6, "warmth", 4, "pacing", 6)),
            Map.entry("drama", Map.of("heaviness", 5, "sadness", 4, "complexity", 5, "intensity", 5, "pacing", 4)),
            Map.entry("action", Map.of("excitement", 8, "intensity", 7, "tension", 5, "pacing", 8)),
            Map.entry("crime", Map.of("suspense", 6, "tension", 6, "heaviness", 5, "complexity", 5)),
            Map.entry("thriller", Map.of("suspense", 8, "tension", 8, "excitement", 6, "intensity", 6, "pacing", 7)),
            Map.entry("animation", Map.of("warmth", 6, "comfort", 6, "happiness", 5, "humour", 4)),
            Map.entry("adventure", Map.of("excitement", 7, "hopefulness", 5, "pacing", 6)),
            Map.entry("sci-fi", Map.of("complexity", 6, "excitement", 5, "suspense", 4)),
            Map.entry("fantasy", Map.of("excitement", 5, "warmth", 4, "hopefulness", 5)),
            Map.entry("mystery", Map.of("suspense", 8, "complexity", 6, "tension", 5)),
            Map.entry("documentary", Map.of("complexity", 5, "inspiration", 4, "pacing", 3)),
            Map.entry("family", Map.of("warmth", 8, "comfort", 7, "happiness", 6, "hopefulness", 6)),
            Map.entry("anime", Map.of("excitement", 5, "intensity", 5)),
            Map.entry("history", Map.of("heaviness", 5, "complexity", 5, "nostalgia", 4, "pacing", 3)),
            Map.entry("horror", Map.of("fear", 9, "tension", 8, "suspense", 7, "intensity", 7)),
            Map.entry("supernatural", Map.of("fear", 5, "suspense", 6, "tension", 5)),
            Map.entry("children", Map.of("warmth", 8, "comfort", 8, "happiness", 7, "humour", 5)),
            Map.entry("war", Map.of("heaviness", 8, "intensity", 8, "sadness", 6, "tension", 7, "fear", 4)),
            Map.entry("music", Map.of("happiness", 6, "inspiration", 5, "warmth", 5)),
            Map.entry("espionage", Map.of("suspense", 8, "tension", 7, "excitement", 6, "complexity", 6)),
            Map.entry("biography", Map.of("inspiration", 6, "complexity", 5, "pacing", 4)),
            Map.entry("medical", Map.of("tension", 5, "heaviness", 5, "warmth", 4)),
            Map.entry("musical", Map.of("happiness", 7, "romance", 5, "warmth", 6)),
            Map.entry("legal", Map.of("tension", 5, "complexity", 6, "suspense", 5)),
            Map.entry("sport", Map.of("inspiration", 8, "excitement", 6, "hopefulness", 6)),
            Map.entry("western", Map.of("tension", 5, "intensity", 5, "nostalgia", 4)),
            Map.entry("nature", Map.of("comfort", 6, "inspiration", 5, "pacing", 2, "warmth", 4)),
            Map.entry("travel", Map.of("comfort", 6, "happiness", 5, "pacing", 3)),
            Map.entry("food", Map.of("comfort", 8, "warmth", 7, "happiness", 6, "pacing", 3)),
            Map.entry("slice-of-life", Map.of("comfort", 8, "warmth", 7, "pacing", 2, "nostalgia", 5)),
            Map.entry("mythology", Map.of("excitement", 5, "complexity", 5, "inspiration", 4)));

    /** Synopsis wording that nudges an attribute up. Matched as word stems, case-insensitive. */
    private static final Map<String, Pattern> WORDS = Map.ofEntries(
            Map.entry("romance", stems("love", "romance", "romantic", "falls for", "wedding", "heart")),
            Map.entry("warmth", stems("family", "friendship", "friends", "together", "kindness", "community")),
            Map.entry("hopefulness", stems("hope", "dream", "second chance", "future", "courage", "new life")),
            Map.entry("inspiration", stems("overcome", "against all odds", "determination", "champion", "true story", "inspir")),
            Map.entry("sadness", stems("grief", "loss", "mourning", "tragedy", "tragic", "dying", "illness", "cancer")),
            Map.entry("heaviness", stems("war", "abuse", "poverty", "trauma", "genocide", "prison", "addiction")),
            Map.entry("suspense", stems("mystery", "secret", "investigat", "disappear", "missing", "conspiracy")),
            Map.entry("fear", stems("haunted", "demon", "ghost", "killer", "monster", "possessed", "curse")),
            Map.entry("tension", stems("hunt", "chase", "escape", "danger", "deadly", "survive", "survival")),
            Map.entry("excitement", stems("battle", "fight", "race", "heist", "mission", "adventure", "quest")),
            Map.entry("humour", stems("comedy", "comic", "hilarious", "funny", "misadventure", "antics")),
            Map.entry("nostalgia", stems("childhood", "memories", "years later", "reunion", "hometown", "1950s", "1960s", "1970s", "1980s")),
            Map.entry("complexity", stems("philosoph", "identity", "moral", "time travel", "reality", "political")));

    private static Pattern stems(String... s) {
        return Pattern.compile("\\b(" + String.join("|", s) + ")", Pattern.CASE_INSENSITIVE);
    }

    public static Map<String, Integer> profile(List<String> genres, String synopsis) {
        var scores = new LinkedHashMap<String, Integer>();
        Emotions.ATTRIBUTES.forEach(a -> scores.put(a, 1));
        scores.put("pacing", 5);
        scores.put("intensity", 3);
        scores.put("complexity", 3);

        int pacingSum = 0, pacingCount = 0;
        for (String g : genres) {
            var priors = GENRE.get(g.toLowerCase(Locale.ROOT));
            if (priors == null) continue;
            for (var e : priors.entrySet()) {
                if (e.getKey().equals("pacing")) { pacingSum += e.getValue(); pacingCount++; }
                else scores.merge(e.getKey(), e.getValue(), Math::max);
            }
        }
        if (pacingCount > 0) scores.put("pacing", Math.round((float) pacingSum / pacingCount));

        if (synopsis != null && !synopsis.isBlank()) {
            WORDS.forEach((attr, p) -> {
                long hits = p.matcher(synopsis).results().count();
                if (hits > 0) scores.merge(attr, (int) Math.min(3, 1 + hits), (a, b) -> Math.min(10, Math.max(a + b, 4)));
            });
        }

        // Comedy, family and romance soften a drama; war and horror rule out comfort.
        int heavy = Math.max(scores.get("heaviness"), scores.get("fear"));
        if (heavy >= 7) scores.computeIfPresent("comfort", (k, v) -> Math.min(v, 3));
        if (scores.get("humour") >= 7 || scores.get("comfort") >= 7) scores.computeIfPresent("heaviness", (k, v) -> Math.min(v, 4));
        scores.put("melancholy", Math.max(scores.get("melancholy"), Math.min(scores.get("sadness"), scores.get("warmth")) - 1));
        return scores;
    }
}
