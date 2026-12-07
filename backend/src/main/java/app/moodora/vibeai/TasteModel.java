package app.moodora.vibeai;

import app.moodora.vibeai.VibeAiRepository.Candidate;
import app.moodora.vibeai.VibeAiRepository.Felt;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Learning from you: what a person's ratings, likes, saves and watches say about their taste.
 *
 * <p>Every title the person reacted to is an example with a weight between −1 and 1 (a rating of 10 is +1, a
 * rating of 1 is −1, a like +1, a dislike −1, a save +0.5, a watch +0.3). Older reactions count for less: a
 * reaction loses half its weight every {@value #HALF_LIFE_DAYS} days, so taste can change. From the examples
 * the model learns
 * <ul>
 *   <li>a <b>feel</b>: for each emotional attribute, how far the person's titles sit above or below the
 *       catalogue's average (weighted, so disliked titles push the other way);</li>
 *   <li><b>affinities</b> for genres, languages and countries between −1 and 1, shrunk towards 0 until there is
 *       enough evidence, so one liked Korean film doesn't make everything Korean;</li>
 *   <li>a <b>vector</b>: the average meaning (embedding) of titles the person enjoyed.</li>
 * </ul>
 * {@link #confidence()} grows with the evidence; the ranker gives the learned taste more say as it grows, but
 * the mood request always counts for more.
 */
public record TasteModel(double evidence, double confidence, Map<String, Double> mean, Map<String, Double> feel,
                         Map<String, Double> genres, Map<String, Double> languages, Map<String, Double> countries,
                         String vector, List<Felt> enjoyed) {

    static final double HALF_LIFE_DAYS = 180;
    /** Pseudo-count that pulls an affinity towards "no opinion" when it rests on little evidence. */
    static final double PRIOR = 2;
    /** Affinity of something the person picked in their settings. */
    static final double FAVOURITE = 0.6;
    /** Evidence at which confidence reaches one half; it is capped so the learned taste never dominates. */
    static final double HALF_CONFIDENT = 6, MAX_CONFIDENCE = 0.85;
    /** A learned feel weaker than this (in points out of 10) is no opinion. */
    static final double FEEL_MIN = 0.4;

    public static final TasteModel NONE = new TasteModel(0, 0, Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), null, List.of());

    /** One title the person reacted to: their combined weight (−1..1) before ageing, and how long ago. */
    public record Example(long id, String title, double weight, double ageDays, Map<String, Integer> scores,
                          List<String> genres, String language, String country) {}

    static double recency(double ageDays) {
        return Math.pow(0.5, Math.max(0, ageDays) / HALF_LIFE_DAYS);
    }

    static TasteModel learn(List<Example> examples, Map<String, Double> mean, List<String> favouriteGenres,
                            List<String> favouriteLanguages, List<String> favouriteCountries, String vector) {
        double evidence = 0, feelWeight = 0;
        var feelSum = new LinkedHashMap<String, Double>();
        var g = new HashMap<String, double[]>();
        var l = new HashMap<String, double[]>();
        var c = new HashMap<String, double[]>();
        var enjoyed = new ArrayList<Felt>();
        for (Example x : examples) {
            double w = x.weight() * recency(x.ageDays());
            if (w == 0) continue;
            evidence += Math.abs(w);
            if (!x.scores().isEmpty()) {
                feelWeight += Math.abs(w);
                for (String a : Emotions.ATTRIBUTES) {
                    feelSum.merge(a, w * (x.scores().getOrDefault(a, 0) - mean.getOrDefault(a, 5.0)), Double::sum);
                }
                if (x.weight() >= 0.5) enjoyed.add(new Felt(x.id(), x.title(), x.scores()));
            }
            for (String genre : x.genres()) add(g, genre, w);
            if (x.language() != null) add(l, x.language(), w);
            if (x.country() != null) add(c, x.country(), w);
        }
        var feel = new LinkedHashMap<String, Double>();
        if (feelWeight > 0) for (var e : feelSum.entrySet()) feel.put(e.getKey(), e.getValue() / feelWeight);
        return new TasteModel(evidence, Math.min(MAX_CONFIDENCE, evidence / (evidence + HALF_CONFIDENT)), mean, feel,
                affinities(g, favouriteGenres), affinities(l, favouriteLanguages), affinities(c, favouriteCountries),
                vector, enjoyed.size() > 40 ? List.copyOf(enjoyed.subList(0, 40)) : List.copyOf(enjoyed));
    }

    private static void add(Map<String, double[]> m, String key, double w) {
        double[] v = m.computeIfAbsent(key, k -> new double[2]);
        v[0] += w;
        v[1] += Math.abs(w);
    }

    private static Map<String, Double> affinities(Map<String, double[]> sums, List<String> favourites) {
        var out = new HashMap<String, Double>();
        sums.forEach((k, v) -> out.put(k, v[0] / (v[1] + PRIOR)));
        for (String f : favourites) out.merge(f, FAVOURITE, Math::max);
        return out;
    }

    /** Whether there is anything to go on. */
    public boolean any() {
        return evidence > 0 || !genres.isEmpty() || !languages.isEmpty() || !countries.isEmpty();
    }

    /** The learned feel is strong enough to rank by. */
    boolean hasFeel() {
        return feel.values().stream().anyMatch(v -> Math.abs(v) >= FEEL_MIN);
    }

    /**
     * 0–1, 0.5 meaning no opinion: how well a title's feel lines up with the learned feel (the cosine between the
     * two, measured from the catalogue average, so "warmer than usual" matches "likes warmer than usual").
     */
    double feelFit(Map<String, Integer> scores) {
        if (scores.isEmpty() || !hasFeel()) return 0.5;
        double dot = 0, a2 = 0, b2 = 0;
        for (var e : feel.entrySet()) {
            double d = scores.getOrDefault(e.getKey(), 0) - mean.getOrDefault(e.getKey(), 5.0);
            dot += e.getValue() * d;
            a2 += e.getValue() * e.getValue();
            b2 += d * d;
        }
        return a2 == 0 || b2 == 0 ? 0.5 : (1 + dot / Math.sqrt(a2 * b2)) / 2;
    }

    /** 0–1, 0.5 meaning no opinion: the learned affinities for the title's genres, language and country. */
    double metaFit(Candidate c) {
        double genre = c.genres().stream().filter(genres::containsKey).mapToDouble(genres::get).average().orElse(0);
        double language = c.language() == null ? 0 : languages.getOrDefault(c.language(), 0.0);
        double country = c.country() == null ? 0 : countries.getOrDefault(c.country(), 0.0);
        return (1 + 0.45 * genre + 0.35 * language + 0.2 * country) / 2;
    }

    // ---------------------------------------------------------------- what the person sees (spec §17: their data, their view)

    /** The attributes the person leans towards (positive) or away from (negative), strongest first. */
    List<String> leanings(boolean towards, int max) {
        return feel.entrySet().stream()
                .filter(e -> towards ? e.getValue() >= 2 * FEEL_MIN : e.getValue() <= -2 * FEEL_MIN)
                .filter(e -> Emotions.word(e.getKey()) != null)
                .sorted(Comparator.comparingDouble(e -> towards ? -e.getValue() : e.getValue()))
                .limit(max).map(e -> Emotions.word(e.getKey())).toList();
    }

    /** Keys with a clear affinity, strongest first. */
    static List<String> strongest(Map<String, Double> affinities, boolean liked, int max) {
        return affinities.entrySet().stream()
                .filter(e -> liked ? e.getValue() >= 0.3 : e.getValue() <= -0.3)
                .sorted(Comparator.comparingDouble(e -> liked ? -e.getValue() : e.getValue()))
                .limit(max).map(Map.Entry::getKey).toList();
    }

    /** Words, not numbers: confidence is an estimate, and showing a percentage would overstate it. */
    String stage() {
        return confidence < 0.2 ? "Just getting started" : confidence < 0.55 ? "Getting to know your taste" : "Knows your taste well";
    }
}
