package app.moodora.discover;

import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.catalog.CatalogRepository;
import app.moodora.vibeai.VibeAiClient;
import app.moodora.vibeai.VibeAiRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Finds the title someone means, and says why each result matched. */
@Service
public class DiscoverService {

    /** Why a result matched: its name, another name it's known by, a near spelling, words its title shares with a
     *  description, a person, or its story. */
    public record Hit(TitleSummary title, String match, String why, double score) {}

    public record Person(String name, List<String> roles, long titles, List<String> knownFor) {}

    /** What was read from the query besides its words. */
    public record Understood(Integer year, List<String> types, boolean story) {}

    /**
     * @param best        the title Discover is confident was meant, when one stands out; not repeated in [results]
     * @param correction  the spelling Discover went with, when the query looked misspelled
     */
    public record Discovery(String query, Hit best, List<Hit> results, List<Person> people, String correction,
                            Understood understood) {}

    private static final double MIN_SCORE = 0.3;

    private final DiscoverRepository repo;
    private final CatalogRepository catalog;
    private final VibeAiClient ai;
    private final VibeAiRepository vibes;

    DiscoverService(DiscoverRepository repo, CatalogRepository catalog, VibeAiClient ai, VibeAiRepository vibes) {
        this.repo = repo;
        this.catalog = catalog;
        this.ai = ai;
        this.vibes = vibes;
    }

    /** As-you-type predictions: names and people only, fast enough for every keystroke. */
    public List<Hit> suggest(String q, int limit) {
        var dq = DiscoverQuery.parse(q);
        var n = repo.normalise(dq);
        if (n.qs().isEmpty()) return List.of();
        return hits(repo.search(n, dq, false, null, null, limit), dq.descriptive());
    }

    /** A full search: also matches descriptions of the story, using Mood AI's embeddings when they're available. */
    public Discovery discover(String q, int limit) {
        var dq = DiscoverQuery.parse(q);
        var n = repo.normalise(dq);
        var understood = new Understood(dq.year(), dq.types().stream().sorted().toList(), dq.descriptive());
        if (n.qs().isEmpty()) return new Discovery(dq.raw(), null, List.of(), List.of(), null, understood);

        String vector = null, model = null;
        // A description is matched by meaning too, unless it is simply a title ("the dark knight").
        if (dq.descriptive() && !repo.isAName(n)) {
            model = vibes.embeddingModel().orElse(null);
            if (model != null) {
                var e = ai.embedQuickly(dq.stripped());
                if (e.isPresent() && model.equals(e.get().model()) && !e.get().vectors().isEmpty()) {
                    vector = vector(e.get().vectors().getFirst());
                }
            }
        }
        var hits = hits(repo.search(n, dq, true, vector, model, limit + 1), dq.descriptive());
        var people = repo.people(n, 4).stream()
                .map(p -> new Person(p.name(), p.roles(), p.titles(), p.knownFor())).toList();

        Hit best = null;
        if (!hits.isEmpty()) {
            var top = hits.getFirst();
            double gap = hits.size() > 1 ? top.score() - hits.get(1).score() : 1;
            boolean exact = top.match().equals("title") && top.score() >= 0.97 && gap >= 0.03;
            // A clear winner: a strong match ahead of the rest, or a correction far ahead of anything else.
            if (exact || (top.score() >= 0.8 && gap >= 0.08) || (top.score() >= 0.6 && gap >= 0.25)) best = top;
        }
        // A description that only shares words with a title isn't a misspelling of it (see why()).
        String correction = !hits.isEmpty() && hits.getFirst().match().equals("spelling")
                ? hits.getFirst().title().title() : null;
        var rest = best == null ? hits : hits.subList(1, hits.size());
        int room = best == null ? limit : limit - 1;
        return new Discovery(dq.raw(), best, List.copyOf(rest.subList(0, Math.min(room, rest.size()))), people, correction,
                understood);
    }

    private List<Hit> hits(List<DiscoverRepository.Scored> scored, boolean descriptive) {
        // Far below the best result is noise ("How to Get Away with Murder" under "spirited away").
        double floor = Math.max(MIN_SCORE, scored.isEmpty() ? 0 : 0.36 * scored.getFirst().score());
        var kept = scored.stream().filter(s -> s.score() >= floor).toList();
        Map<Long, TitleSummary> titles = catalog.byIds(kept.stream().map(DiscoverRepository.Scored::titleId).toList());
        var out = new ArrayList<Hit>();
        for (var s : kept) {
            var t = titles.get(s.titleId());
            if (t == null) continue;
            String[] why = why(s, t, descriptive);
            out.add(new Hit(t, why[0], why[1], Math.round(s.score() * 1000) / 1000.0));
        }
        return out;
    }

    /** The strongest reason a title matched, as {kind, sentence}. */
    static String[] why(DiscoverRepository.Scored s, TitleSummary t, boolean descriptive) {
        double name = s.nameScore(), person = 0.8 * s.personScore(), story = 0.6 * s.storyScore();
        if (name >= person && name >= story && name >= 0.25) {
            boolean otherName = s.nameHit() != null && !s.nameHit().equalsIgnoreCase(t.title())
                    && !s.nameHit().equalsIgnoreCase(t.originalTitle());
            if (s.nameScore() < 0.72) {
                return descriptive && s.nameScore() < 0.6 ? new String[] {"words", "Its title shares words with your search"}
                        : new String[] {"spelling", "Close to “" + s.nameHit() + "”"};
            }
            if ("alias".equals(s.nameKind()) && otherName) return new String[] {"alias", "Also known as “" + s.nameHit() + "”"};
            if (otherName) return new String[] {"title", "Original title “" + s.nameHit() + "”"};
            return new String[] {"title", "Title match"};
        }
        if (person >= story && s.personHit() != null) {
            String role = switch (s.personRole() == null ? "" : s.personRole()) {
                case "director" -> "Directed by ";
                case "creator" -> "Created by ";
                case "writer" -> "Written by ";
                case "producer" -> "Produced by ";
                default -> "With ";
            };
            return new String[] {"person", role + s.personHit()};
        }
        return new String[] {"story", "The story matches what you described"};
    }

    private static String vector(List<Float> v) {
        var sb = new StringBuilder("[");
        for (int i = 0; i < v.size(); i++) {
            if (i > 0) sb.append(',');
            sb.append(v.get(i));
        }
        return sb.append(']').toString();
    }
}
