package app.moodora.ingest;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Maps provider genre labels ("romantic comedy", "Science-Fiction", "crime thriller film")
 * to MOODORA genre slugs. Unknown labels are dropped rather than invented as new genres.
 */
public final class GenreMapper {
    private GenreMapper() {}

    private record Rule(String keyword, List<String> slugs) {}

    /** Keywords that must match as whole words ("war" not in "software", "music" not in "musical"). */
    private static final Set<String> WHOLE_WORD = Set.of("war", "music");

    // Order matters only for readability; every matching rule contributes.
    private static final List<Rule> RULES = List.of(
            new Rule("romantic comedy", List.of("romance", "comedy")),
            new Rule("comedy-drama", List.of("comedy", "drama")),
            new Rule("comedy drama", List.of("comedy", "drama")),
            new Rule("romance", List.of("romance")),
            new Rule("romantic", List.of("romance")),
            new Rule("comedy", List.of("comedy")),
            new Rule("drama", List.of("drama")),
            new Rule("action", List.of("action")),
            new Rule("adventure", List.of("adventure")),
            new Rule("anime", List.of("animation", "anime")),
            new Rule("animat", List.of("animation")),
            new Rule("crime", List.of("crime")),
            new Rule("gangster", List.of("crime")),
            new Rule("documentary", List.of("documentary")),
            new Rule("family", List.of("family")),
            new Rule("children", List.of("children", "family")),
            new Rule("fantasy", List.of("fantasy")),
            new Rule("horror", List.of("horror")),
            new Rule("zombie", List.of("horror")),
            new Rule("musical", List.of("musical")),
            new Rule("music", List.of("music")),
            new Rule("mystery", List.of("mystery")),
            new Rule("detective", List.of("mystery", "crime")),
            new Rule("science fiction", List.of("sci-fi")),
            new Rule("science-fiction", List.of("sci-fi")),
            new Rule("sci-fi", List.of("sci-fi")),
            new Rule("sport", List.of("sport")),
            new Rule("thriller", List.of("thriller")),
            new Rule("suspense", List.of("thriller")),
            new Rule("biograph", List.of("biography")),
            new Rule("biopic", List.of("biography")),
            new Rule("histor", List.of("history")),
            new Rule("period", List.of("history")),
            new Rule("war", List.of("war")),
            new Rule("western", List.of("western")),
            new Rule("mytholog", List.of("mythology")),
            new Rule("supernatural", List.of("supernatural")),
            new Rule("legal", List.of("legal")),
            new Rule("medical", List.of("medical")),
            new Rule("espionage", List.of("espionage")),
            new Rule("spy", List.of("espionage")),
            new Rule("slice of life", List.of("slice-of-life")),
            new Rule("coming-of-age", List.of("drama")),
            new Rule("food", List.of("food")),
            new Rule("travel", List.of("travel")),
            new Rule("nature", List.of("nature")));

    public static List<String> map(List<String> labels) {
        Set<String> out = new LinkedHashSet<>();
        for (String raw : labels) {
            String label = raw.toLowerCase(Locale.ROOT);
            for (Rule r : RULES) {
                if (WHOLE_WORD.contains(r.keyword) ? label.matches(".*\\b" + r.keyword + "\\b.*") : label.contains(r.keyword)) {
                    out.addAll(r.slugs);
                }
            }
        }
        return List.copyOf(out);
    }
}
