package app.moodora.vibeai;

import static org.assertj.core.api.Assertions.assertThat;

import app.moodora.vibeai.Emotions.Wish;
import app.moodora.vibeai.VibeAiRepository.Candidate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EmotionsTest {

    @Test
    void desiredMoodNotCurrentMoodDrivesTheWishes() {
        // Someone sad who wants to cry gets sad films; someone sad who wants comfort doesn't (spec §4.2).
        assertThat(Emotions.wishes("devastated", null, List.of())).contains(Wish.atLeast("sadness", 6));
        assertThat(Emotions.wishes("comforted", null, List.of())).contains(Wish.atMost("heaviness", 4));
        assertThat(Emotions.wishes(null, null, List.of())).isEmpty();
    }

    @Test
    void avoidancesBecomeCaps() {
        assertThat(Emotions.wishes(null, "low", List.of("depressing", "scary")))
                .contains(Wish.atMost("sadness", 5), Wish.atMost("fear", 3), Wish.atMost("intensity", 5));
    }

    @Test
    void ruleProfilesFollowGenresAndWording() {
        var horror = RuleProfiler.profile(List.of("horror"), "A family moves into a haunted house.");
        assertThat(horror.get("fear")).isGreaterThanOrEqualTo(9);
        assertThat(horror.get("comfort")).isLessThanOrEqualTo(3);

        var romcom = RuleProfiler.profile(List.of("comedy", "romance"), "Two strangers fall in love on a summer trip.");
        assertThat(romcom.get("romance")).isGreaterThanOrEqualTo(8);
        assertThat(romcom.get("humour")).isGreaterThanOrEqualTo(8);
        assertThat(romcom.get("heaviness")).isLessThanOrEqualTo(4);
        assertThat(romcom.keySet()).containsExactlyElementsOf(Emotions.ATTRIBUTES);
        assertThat(romcom.values()).allSatisfy(v -> assertThat(v).isBetween(0, 10));
    }

    private static Candidate titled(String ending, Map<String, Integer> scores) {
        return new Candidate(1, "movie", "KR", "ko", 50, null, List.of(), scores, "manual", true, ending, null, null, 0.5, null);
    }

    @Test
    void knownEndingsDecideUnknownOnesAreEstimated() {
        assertThat(Recommender.endingFit(titled("tragic", Map.of()), "happy")).isNegative();
        assertThat(Recommender.endingFit(titled("happy", Map.of()), "happy")).isEqualTo(1);
        assertThat(Recommender.endingFit(titled("open", Map.of()), "ambiguous")).isEqualTo(1);
        double hopeful = Recommender.endingFit(titled(null, Map.of("hopefulness", 8, "happiness", 7, "sadness", 2)), "happy");
        double bleak = Recommender.endingFit(titled(null, Map.of("hopefulness", 1, "happiness", 1, "sadness", 8)), "happy");
        assertThat(hopeful).isGreaterThan(bleak);
    }

    @Test
    void templateExplanationsUseOnlyTheFeel() {
        var m = new VibeAiClient.Interpretation("lonely", "hopeful", "movie", List.of(), List.of(), List.of(), "low", "happy",
                List.of("depressing"), false, null, "llm");
        var k = new VibeAiRepository.Constraints(List.of(), List.of(), List.of(), List.of(), List.of(), java.util.Set.of(), null, false);
        var c = titled(null, Map.of("warmth", 8, "romance", 9, "hopefulness", 7, "heaviness", 2));
        assertThat(Recommender.templateExplanation(c, m, k))
                .isEqualTo("Romantic, warm and hopeful — suits wanting to feel hopeful, without weighing you down.");
    }

    @Test
    void enjoyedTitlesShapeRankingAndAreCredited() {
        var liked = List.of(new VibeAiRepository.Felt(1, "Liked A", Map.of("warmth", 9, "humour", 8, "heaviness", 1)),
                new VibeAiRepository.Felt(2, "Liked B", Map.of("warmth", 8, "humour", 9, "heaviness", 2)));
        var centroid = Recommender.centroid(liked);
        assertThat(Recommender.alike(Map.of("warmth", 9, "humour", 9, "heaviness", 1), centroid))
                .isGreaterThan(Recommender.alike(Map.of("warmth", 2, "humour", 1, "heaviness", 9), centroid));
        var close = new Candidate(3, "movie", "FR", "fr", 50, "x", List.of(),
                Map.of("warmth", 9, "humour", 8, "heaviness", 1), "ai", false, null, null, 100, 0.4, null);
        assertThat(Recommender.because(close, liked)).isEqualTo("Liked A");
        var far = new Candidate(4, "movie", "FR", "fr", 50, "x", List.of(),
                Map.of("warmth", 1, "humour", 2, "heaviness", 9), "ai", false, null, null, 100, 0.4, null);
        assertThat(Recommender.because(far, liked)).isNull();
    }
}
