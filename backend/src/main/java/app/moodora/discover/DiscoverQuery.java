package app.moodora.discover;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * What someone typed, taken apart: a year ("titanic 1997"), a kind of title ("anime", "k drama"), and the words
 * left to match against names, people and stories. The year and kind only boost matches, so a film called "1917"
 * or "Anime" is still found by its name.
 */
record DiscoverQuery(String raw, String stripped, List<String> words, Integer year, Set<String> types, boolean descriptive) {

    private static final Pattern YEAR = Pattern.compile("(?<![\\p{L}\\p{N}])(18[89]\\d|19\\d\\d|20\\d\\d)(?![\\p{L}\\p{N}])");
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");

    private static final Set<String> MOVIE = Set.of("movie", "animated_film", "anime_film");
    private static final Set<String> SERIES = Set.of("series", "web_series", "drama", "anime_series", "animated_series");
    private static final Map<String, Set<String>> TYPE_WORDS = Map.ofEntries(
            Map.entry("movie", MOVIE), Map.entry("movies", MOVIE), Map.entry("film", MOVIE), Map.entry("films", MOVIE),
            Map.entry("series", SERIES), Map.entry("show", SERIES), Map.entry("shows", SERIES), Map.entry("tv", SERIES),
            Map.entry("anime", Set.of("anime_series", "anime_film")),
            Map.entry("kdrama", Set.of("drama")), Map.entry("drama", Set.of("drama")), Map.entry("dramas", Set.of("drama")),
            Map.entry("documentary", Set.of("documentary")), Map.entry("docuseries", Set.of("documentary")),
            Map.entry("cartoon", Set.of("animated_film", "animated_series")),
            Map.entry("animated", Set.of("animated_film", "animated_series")));

    /** Words too common to find a title or a person by. */
    private static final Set<String> STOP = Set.of(
            "the", "a", "an", "and", "or", "of", "in", "on", "at", "to", "for", "with", "by", "from", "about", "is", "are",
            "was", "where", "who", "that", "this", "it", "its", "one", "some", "my", "me", "i", "he", "she", "they",
            "his", "her", "their", "k", "starring", "directed");

    static DiscoverQuery parse(String input) {
        String raw = input.strip().replaceAll("\\s+", " ");
        String lower = raw.toLowerCase(Locale.ROOT);

        Integer year = null;
        var y = YEAR.matcher(lower);
        if (y.find()) year = Integer.parseInt(y.group(1));

        var tokens = new ArrayList<String>();
        for (String t : NON_WORD.split(lower)) if (!t.isEmpty()) tokens.add(t);
        // "k drama" / "k-drama" read as one word.
        for (int i = 0; i + 1 < tokens.size(); i++) {
            if (tokens.get(i).equals("k") && tokens.get(i + 1).startsWith("drama")) { tokens.set(i + 1, "kdrama"); tokens.remove(i); }
        }

        var types = new LinkedHashSet<String>();
        var kept = new ArrayList<String>();
        for (String t : tokens) {
            var kind = TYPE_WORDS.get(t);
            if (kind != null) types.addAll(kind);
            else if (year == null || !t.equals(year.toString())) kept.add(t);
        }
        // Only strip the year and kind words when something is left to search for.
        String stripped = kept.isEmpty() ? raw : String.join(" ", kept);

        var words = new ArrayList<String>();
        for (String t : kept) {
            boolean latin = t.chars().allMatch(c -> c < 0x250);
            if (!STOP.contains(t) && (t.length() >= 3 || (!latin && t.length() >= 1)) && !words.contains(t)) words.add(t);
            if (words.size() == 8) break;
        }
        // A description of the story ("man stranded on mars") rather than a name.
        boolean descriptive = tokens.size() >= 3;
        return new DiscoverQuery(raw, stripped, List.copyOf(words), year, Set.copyOf(types), descriptive);
    }
}
