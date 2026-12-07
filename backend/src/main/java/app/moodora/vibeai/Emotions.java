package app.moodora.vibeai;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * MOODORA's emotional taxonomy v1.0 (spec §5.1, docs/emotional-taxonomy.md): eighteen 0–10 scores per title,
 * and how a mood request translates into wishes on those scores.
 */
public final class Emotions {
    private Emotions() {}

    public static final String TAXONOMY_VERSION = "1.0";

    public static final List<String> ATTRIBUTES = List.of(
            "comfort", "romance", "nostalgia", "hopefulness", "happiness", "humour", "sadness",
            "heaviness", "suspense", "fear", "excitement", "inspiration", "tension", "warmth",
            "melancholy", "intensity", "pacing", "complexity");

    /** A wish on one attribute: at least {@code min}, at most {@code max}, or close to {@code near}. */
    public record Wish(String attribute, Integer min, Integer max) {
        static Wish atLeast(String a, int v) { return new Wish(a, v, null); }
        static Wish atMost(String a, int v) { return new Wish(a, null, v); }

        /** 0 when satisfied, growing with the distance from the wished range, in points out of 10. */
        double shortfall(int score) {
            if (min != null && score < min) return min - score;
            if (max != null && score > max) return score - max;
            return 0;
        }
    }

    /** What the person wants to feel (or watch), keyed by words the interpreter tends to use. */
    private static final Map<String, List<Wish>> DESIRED = new LinkedHashMap<>();
    static {
        put(List.of("comfort", "cosy", "cozy", "safe", "soothed", "wholesome", "warm"),
                Wish.atLeast("comfort", 7), Wish.atLeast("warmth", 6), Wish.atMost("heaviness", 4), Wish.atMost("tension", 4));
        put(List.of("hope", "uplift", "optimis", "better"),
                Wish.atLeast("hopefulness", 7), Wish.atLeast("inspiration", 4), Wish.atMost("heaviness", 6));
        put(List.of("motivat", "inspir", "empower", "determined"),
                Wish.atLeast("inspiration", 7), Wish.atLeast("hopefulness", 6));
        put(List.of("amus", "laugh", "funny", "cheer", "happy", "joy", "light", "fun"),
                Wish.atLeast("humour", 6), Wish.atLeast("happiness", 6), Wish.atMost("heaviness", 4));
        put(List.of("thrill", "excit", "adrenaline", "edge", "suspense", "gripped", "entertained"),
                Wish.atLeast("suspense", 6), Wish.atLeast("excitement", 6));
        put(List.of("scared", "spooked", "frightened", "terrified", "creep"),
                Wish.atLeast("fear", 7), Wish.atLeast("tension", 6));
        put(List.of("devastat", "cry", "moved", "cathar", "sad", "heartbr", "tearful", "emotional"),
                Wish.atLeast("sadness", 6), Wish.atLeast("intensity", 6));
        put(List.of("nostalg", "childhood", "simpler"),
                Wish.atLeast("nostalgia", 6), Wish.atLeast("warmth", 5));
        put(List.of("romant", "loved", "love", "butterfl", "swoon"),
                Wish.atLeast("romance", 7), Wish.atLeast("warmth", 5));
        put(List.of("relax", "calm", "peace", "unwind", "chill", "rest"),
                Wish.atLeast("comfort", 6), Wish.atMost("tension", 3), Wish.atMost("pacing", 5), Wish.atMost("heaviness", 3));
        put(List.of("think", "curious", "challeng", "intrigu", "stimulat", "mind"),
                Wish.atLeast("complexity", 7));
        put(List.of("bittersweet", "melanchol", "wistful", "reflect"),
                Wish.atLeast("melancholy", 6), Wish.atLeast("warmth", 4));
    }

    private static void put(List<String> keys, Wish... wishes) {
        keys.forEach(k -> DESIRED.put(k, List.of(wishes)));
    }

    /** Things people ask to avoid, mapped to caps. A genre slug in "avoid" is handled as a genre exclusion. */
    private static final Map<String, List<Wish>> AVOID = Map.of(
            "depress", List.of(Wish.atMost("sadness", 5), Wish.atMost("heaviness", 5)),
            "sad", List.of(Wish.atMost("sadness", 4), Wish.atMost("melancholy", 5)),
            "heavy", List.of(Wish.atMost("heaviness", 4)),
            "violen", List.of(Wish.atMost("intensity", 6), Wish.atMost("fear", 4)),
            "scar", List.of(Wish.atMost("fear", 3)),
            "horror", List.of(Wish.atMost("fear", 3)),
            "slow", List.of(Wish.atLeast("pacing", 5)),
            "stress", List.of(Wish.atMost("tension", 4)),
            "complicated", List.of(Wish.atMost("complexity", 5)));

    /** The wishes implied by an interpretation. Desired mood counts; current mood is only context (spec §4.2). */
    public static List<Wish> wishes(String desiredMood, String intensity, List<String> avoid) {
        var out = new ArrayList<Wish>();
        if (desiredMood != null) {
            String d = desiredMood.toLowerCase(Locale.ROOT);
            DESIRED.entrySet().stream().filter(e -> d.contains(e.getKey())).findFirst()
                    .ifPresent(e -> out.addAll(e.getValue()));
        }
        if ("low".equals(intensity)) {
            out.add(Wish.atMost("intensity", 5));
            out.add(Wish.atMost("heaviness", 5));
        } else if ("high".equals(intensity)) {
            out.add(Wish.atLeast("intensity", 6));
        }
        for (String a : avoid) {
            String x = a.toLowerCase(Locale.ROOT);
            AVOID.entrySet().stream().filter(e -> x.contains(e.getKey())).forEach(e -> out.addAll(e.getValue()));
        }
        return out;
    }

    /** Plain words for a profile's strongest traits, used in explanations. Strongest first. */
    public static List<String> traits(Map<String, Integer> scores, int max) {
        return scores.entrySet().stream()
                .filter(e -> e.getValue() >= 6 && TRAIT_WORDS.containsKey(e.getKey()))
                .sorted((a, b) -> b.getValue() - a.getValue())
                .limit(max)
                .map(e -> TRAIT_WORDS.get(e.getKey()))
                .toList();
    }

    private static final Map<String, String> TRAIT_WORDS = Map.ofEntries(
            Map.entry("comfort", "comforting"), Map.entry("romance", "romantic"), Map.entry("nostalgia", "nostalgic"),
            Map.entry("hopefulness", "hopeful"), Map.entry("happiness", "joyful"), Map.entry("humour", "funny"),
            Map.entry("sadness", "moving"), Map.entry("heaviness", "emotionally heavy"), Map.entry("suspense", "suspenseful"),
            Map.entry("fear", "frightening"), Map.entry("excitement", "exciting"), Map.entry("inspiration", "inspiring"),
            Map.entry("tension", "tense"), Map.entry("warmth", "warm"), Map.entry("melancholy", "wistful"),
            Map.entry("intensity", "intense"), Map.entry("complexity", "thought-provoking"));

    /** Wishes the interpreter names with a verb ("laugh"), which read wrongly after "to feel". */
    private static final java.util.Set<String> VERBS = java.util.Set.of("laugh", "cry", "relax", "unwind", "smile", "think",
            "escape", "switch off", "zone out", "rest", "chill", "swoon", "be scared", "be moved", "be inspired");

    /** "to feel hopeful", or "to laugh" when the wish is an action rather than a feeling. */
    public static String wishPhrase(String desired) {
        String d = desired.strip().toLowerCase(Locale.ROOT);
        if (d.startsWith("to ")) d = d.substring(3);
        if (d.startsWith("feel ")) d = d.substring(5);
        return VERBS.contains(d) ? "to " + d : "to feel " + d;
    }

    /** A plain word for one attribute in "you tend to enjoy …" / "you tend to steer away from …"; null if none. */
    public static String word(String attribute) {
        return switch (attribute) {
            case "sadness" -> "sad";
            case "pacing" -> null;
            default -> TRAIT_WORDS.get(attribute);
        };
    }

    /** Content types in the catalogue that answer an interpreted format. Empty = any. */
    public static List<String> contentTypes(String requested) {
        return switch (requested == null ? "any" : requested) {
            case "movie" -> List.of("movie", "anime_film", "animated_film");
            case "series" -> List.of("series", "animated_series", "anime_series", "drama");
            case "drama" -> List.of("drama");
            case "anime" -> List.of("anime_series", "anime_film");
            case "documentary" -> List.of("documentary");
            default -> List.of();
        };
    }
}
