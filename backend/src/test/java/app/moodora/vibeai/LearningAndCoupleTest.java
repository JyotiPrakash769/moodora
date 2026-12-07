package app.moodora.vibeai;

import static org.assertj.core.api.Assertions.assertThat;

import app.moodora.vibeai.TasteModel.Example;
import app.moodora.vibeai.VibeAiClient.Interpretation;
import app.moodora.vibeai.VibeAiRepository.Candidate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LearningAndCoupleTest {
    private static final Map<String, Double> MEAN = mean();

    private static Map<String, Double> mean() {
        var m = new HashMap<String, Double>();
        Emotions.ATTRIBUTES.forEach(a -> m.put(a, 5.0));
        return m;
    }

    private static Map<String, Integer> feel(int warmth, int humour, int heaviness, int fear) {
        var m = new HashMap<String, Integer>();
        Emotions.ATTRIBUTES.forEach(a -> m.put(a, 5));
        m.put("warmth", warmth);
        m.put("humour", humour);
        m.put("heaviness", heaviness);
        m.put("fear", fear);
        return m;
    }

    private static Example ex(long id, double weight, double age, Map<String, Integer> scores, String genre, String lang) {
        return new Example(id, "T" + id, weight, age, scores, List.of(genre), lang, "KR");
    }

    private static Candidate title(long id, Map<String, Integer> scores, String genre, String lang) {
        return new Candidate(id, "movie", "KR", lang, 50, "x", List.of(genre), scores, "ai", false, null, null, 100, 0.5, null);
    }

    @Test
    void tasteIsLearnedFromLikesAndDislikes() {
        var examples = List.of(
                ex(1, 1, 1, feel(9, 8, 2, 1), "comedy", "ko"),
                ex(2, 0.8, 5, feel(8, 9, 1, 0), "comedy", "ko"),
                ex(3, -1, 2, feel(2, 1, 9, 9), "horror", "en"));
        var t = TasteModel.learn(examples, MEAN, List.of(), List.of(), List.of(), null);

        var warm = title(10, feel(9, 9, 2, 1), "comedy", "ko");
        var bleak = title(11, feel(1, 1, 9, 8), "horror", "en");
        assertThat(t.feelFit(warm.scores())).isGreaterThan(0.8);
        assertThat(t.feelFit(bleak.scores())).isLessThan(0.2);
        assertThat(t.metaFit(warm)).isGreaterThan(0.5);
        assertThat(t.metaFit(bleak)).isLessThan(0.5);
        assertThat(t.leanings(true, 4)).contains("warm", "funny");
        assertThat(t.leanings(false, 3)).contains("frightening", "emotionally heavy");
        assertThat(TasteModel.strongest(t.genres(), false, 3)).containsExactly("horror");
        assertThat(t.enjoyed()).extracting(VibeAiRepository.Felt::title).containsExactly("T1", "T2");
    }

    @Test
    void confidenceGrowsWithEvidenceAndOldReactionsFade() {
        var one = TasteModel.learn(List.of(ex(1, 1, 0, feel(9, 8, 2, 1), "comedy", "ko")), MEAN, List.of(), List.of(), List.of(), null);
        var many = TasteModel.learn(java.util.stream.LongStream.range(1, 30)
                .mapToObj(i -> ex(i, 1, 0, feel(9, 8, 2, 1), "comedy", "ko")).toList(), MEAN, List.of(), List.of(), List.of(), null);
        assertThat(one.confidence()).isLessThan(0.2);
        assertThat(many.confidence()).isGreaterThan(0.75).isLessThanOrEqualTo(TasteModel.MAX_CONFIDENCE);
        assertThat(TasteModel.recency(TasteModel.HALF_LIFE_DAYS)).isEqualTo(0.5);

        // A recent dislike outweighs an old like of the same kind of title.
        var changed = TasteModel.learn(List.of(ex(1, 1, 720, feel(9, 8, 2, 1), "comedy", "ko"),
                ex(2, -1, 1, feel(9, 9, 1, 1), "comedy", "ko")), MEAN, List.of(), List.of(), List.of(), null);
        assertThat(changed.genres().get("comedy")).isNegative();
    }

    @Test
    void oneLikeIsNotATasteButFavouritesCount() {
        var t = TasteModel.learn(List.of(ex(1, 1, 0, feel(5, 5, 5, 5), "drama", "ja")), MEAN, List.of("romance"), List.of(), List.of(), null);
        assertThat(t.languages().get("ja")).isLessThan(0.5);        // shrunk: one title isn't a pattern
        assertThat(t.genres().get("romance")).isEqualTo(TasteModel.FAVOURITE);
        assertThat(TasteModel.NONE.any()).isFalse();
        assertThat(TasteModel.NONE.feelFit(feel(9, 9, 1, 1))).isEqualTo(0.5);
    }

    private static Interpretation wants(String desired, String ending, Integer maxMinutes) {
        return new Interpretation(null, desired, "any", List.of(), List.of(), List.of(), null, ending, List.of(), false, null, "llm",
                maxMinutes, false);
    }

    private static CoupleMode.Side side(String name, Interpretation m) {
        return new CoupleMode.Side(name, m, Emotions.wishes(m.desiredMood(), m.intensity(), m.avoid()), List.of(), m.avoid());
    }

    @Test
    void couplePicksFavourWhatSuitsBoth() {
        var cosy = side("Ana", wants("cosy", "any", null));
        var laugh = side("Ben", wants("amused", "any", null));
        var both = title(1, feel(9, 8, 2, 1), "comedy", "ko");        // warm and funny
        both.scores().put("comfort", 7);
        both.scores().put("happiness", 6);
        both.scores().put("tension", 2);
        var onlyFunny = title(2, feel(2, 9, 3, 1), "comedy", "ko");
        onlyFunny.scores().put("comfort", 2);
        onlyFunny.scores().put("happiness", 8);
        onlyFunny.scores().put("tension", 6);
        var k = CoupleMode.together(cosy.m(), laugh.m(), List.of(), List.of(), List.of(), java.util.Set.of());

        var ranked = CoupleMode.rank(List.of(onlyFunny, both), cosy, laugh, k, Recommender.Person.NONE, 10);
        assertThat(ranked).extracting(r -> r.c().id()).containsExactly(1L, 2L);
        assertThat(ranked.get(0).suits()).isEqualTo("both");
        assertThat(ranked.get(1).suits()).isEqualTo("second");
        assertThat(CoupleMode.explanation(both, cosy, laugh, "both"))
                .isEqualTo("Warm, funny and comforting — suits Ana wanting to feel cosy and Ben wanting to feel amused.");
    }

    @Test
    void eitherPersonsLimitsApplyToBoth() {
        var a = wants("cosy", "happy", 100);
        var b = new Interpretation(null, null, "series", List.of(), List.of("kr"), List.of(), null, "any", List.of("horror"), false,
                null, "llm", 50, false);
        var k = CoupleMode.together(a, b, List.of("romance"), List.of("horror"), List.of("horror"), java.util.Set.of());
        assertThat(k.maxMinutes()).isEqualTo(50);
        assertThat(k.countries()).containsExactly("KR");
        assertThat(k.types()).isNotEmpty();
        assertThat(k.excludedGenres()).isEmpty();             // one avoids horror, but the other asked for it…
        assertThat(k.genres()).containsExactly("romance");   // …so it is neither sought nor ruled out
        var both = CoupleMode.together(a, b, List.of("romance"), List.of(), List.of("horror"), java.util.Set.of());
        assertThat(both.excludedGenres()).containsExactly("horror");

        // The person who said no to it likes a title in that genre less; the other doesn't mind.
        var scared = new CoupleMode.Side("A", wants(null, "any", null), List.of(), List.of(), List.of("horror"));
        var keen = new CoupleMode.Side("B", wants(null, "any", null), List.of(), List.of("horror"), List.of());
        var film = title(5, feel(2, 2, 6, 9), "horror", "en");
        assertThat(CoupleMode.fit(film, scared, false)).isLessThan(CoupleMode.fit(film, keen, false));
        assertThat(CoupleMode.endingsClash("happy", "tragic")).isTrue();
        assertThat(CoupleMode.pair(0.9, 0.3)).isLessThan(CoupleMode.pair(0.6, 0.6));
        assertThat(CoupleMode.name(" ", false)).isEqualTo("your partner");
        assertThat(Emotions.wishPhrase("Laugh")).isEqualTo("to laugh");
        assertThat(Emotions.wishPhrase("to feel hopeful")).isEqualTo("to feel hopeful");
        assertThat(Emotions.wishPhrase("cosy and warm")).isEqualTo("to feel cosy and warm");
    }
}
