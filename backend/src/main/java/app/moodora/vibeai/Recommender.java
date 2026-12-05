package app.moodora.vibeai;

import app.moodora.account.AccountDtos.Preferences;
import app.moodora.account.AccountRepository;
import app.moodora.account.AuthUser;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.catalog.CatalogRepository;
import app.moodora.vibeai.Emotions.Wish;
import app.moodora.vibeai.VibeAiClient.Interpretation;
import app.moodora.vibeai.VibeAiClient.TitleFacts;
import app.moodora.vibeai.VibeAiRepository.Candidate;
import app.moodora.vibeai.VibeAiRepository.Constraints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import tools.jackson.databind.json.JsonMapper;

/** Spec §5.2 steps 3–9 and §12.1: interpret, retrieve, filter, rank, explain. */
@Service
public class Recommender {
    /** How much each signal counts. Components that don't apply to a request drop out of the average. */
    static final double W_MOOD = 0.35, W_SEMANTIC = 0.25, W_GENRE = 0.25, W_ENDING = 0.12, W_TASTE = 0.08, W_POPULAR = 0.07;
    static final int AI_EXPLANATIONS = 4;

    private final VibeAiClient ai;
    private final VibeAiRepository repo;
    private final CatalogRepository catalog;
    private final AccountRepository accounts;
    private final JsonMapper json;

    public Recommender(VibeAiClient ai, VibeAiRepository repo, CatalogRepository catalog, AccountRepository accounts, JsonMapper json) {
        this.ai = ai;
        this.repo = repo;
        this.catalog = catalog;
        this.accounts = accounts;
        this.json = json;
    }

    public record Item(TitleSummary title, String explanation, String explanationSource, List<String> feel,
                       boolean feelVerified, boolean saved) {}

    /** {@code want}: a short description of the request (not the person's words) to pass to {@link #explain}. */
    public record Result(UUID sessionId, Interpretation interpretation, List<Item> items, boolean personalised,
                         boolean semantic, String note, String want) {}

    /** What the ranker knows about the person, when they're signed in and personalisation is on. */
    record Person(Set<Long> excluded, Set<Long> saved, Set<String> languages, Set<String> countries, Set<String> genres,
                  String endingPreference) {
        static final Person NONE = new Person(Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), null);
    }

    public Result recommend(String text, int size, AuthUser user) {
        Interpretation m = ai.interpret(text);
        if (m.clarification() != null) return new Result(null, m, List.of(), false, false, null, null);

        Preferences prefs = user == null ? null : accounts.preferences(user.id());
        boolean personalised = prefs != null && prefs.personalisationEnabled();
        Person person = personalised ? person(user.id(), prefs) : Person.NONE;

        Constraints constraints = new Constraints(
                Emotions.contentTypes(m.contentType()),
                m.countries().stream().filter(c -> c.length() == 2).map(c -> c.toUpperCase(Locale.ROOT)).toList(),
                m.languages().stream().filter(l -> l.length() <= 3).map(l -> l.toLowerCase(Locale.ROOT)).toList(),
                repo.genreSlugs(m.genres()),
                repo.genreSlugs(m.avoid()),
                person.excluded());
        List<Wish> wishes = Emotions.wishes(m.desiredMood(), m.intensity(), m.avoid());

        // Semantic retrieval uses the request's own words; they go only to the local model and are not stored here.
        String vector = null, model = repo.embeddingModel().orElse(null);
        if (model != null) {
            var e = ai.embed(List.of(text));
            if (e.isPresent() && e.get().model().equals(model)) vector = EnrichService.vector(e.get().vectors().getFirst());
        }

        var ranked = rank(repo.candidates(constraints, wishes, vector, model, 300), m, constraints, wishes, person, size);
        // Nothing fits every hard limit: loosen the format first, then place and language, and say so.
        String loosened = null;
        if (ranked.isEmpty() && !constraints.types().isEmpty()) {
            constraints = new Constraints(List.of(), constraints.countries(), constraints.languages(), constraints.genres(),
                    constraints.excludedGenres(), constraints.excludedIds());
            ranked = rank(repo.candidates(constraints, wishes, vector, model, 300), m, constraints, wishes, person, size);
            loosened = "Nothing matched that format, so these include others.";
        }
        if (ranked.isEmpty() && (!constraints.countries().isEmpty() || !constraints.languages().isEmpty())) {
            constraints = new Constraints(List.of(), List.of(), List.of(), constraints.genres(),
                    constraints.excludedGenres(), constraints.excludedIds());
            ranked = rank(repo.candidates(constraints, wishes, vector, model, 300), m, constraints, wishes, person, size);
            loosened = "Nothing from there matched yet, so these come from elsewhere.";
        }

        var summaries = catalog.byIds(ranked.stream().map(Candidate::id).toList());
        var items = new ArrayList<Item>();
        for (Candidate c : ranked) {
            TitleSummary s = summaries.get(c.id());
            if (s == null) continue;
            items.add(new Item(s, templateExplanation(c, m, constraints), "template", Emotions.traits(c.scores(), 3),
                    c.verified(), person.saved().contains(c.id())));
        }

        UUID session = null;
        if (prefs != null && prefs.saveMoodHistory()) {
            session = repo.saveSession(user.id(), text, json.writeValueAsString(m),
                    ranked.stream().map(Candidate::id).toList(), m.engine());
        }
        String note = items.isEmpty() ? "Nothing in the catalogue matches all of that yet. Try fewer conditions."
                : loosened != null ? loosened
                : items.size() < Math.min(size, 6) ? "Only a few titles match all of that. Loosen a condition to see more." : null;
        return new Result(session, m, items, personalised, vector != null, note, want(m, constraints));
    }

    private Person person(long userId, Preferences p) {
        var genres = new LinkedHashSet<>(p.favouriteGenres());
        genres.addAll(repo.likedGenres(userId));
        var taste = catalog.taste(userId, p.preferredLanguages(), p.favouriteCountries(), List.copyOf(genres));
        return new Person(repo.excludedFor(userId), repo.savedBy(userId), Set.copyOf(taste.languages()),
                Set.copyOf(taste.countries()), Set.copyOf(taste.genres()), p.endingPreference());
    }

    // ---------------------------------------------------------------- ranking (spec §12.1, step 4)

    record Scored(Candidate c, double score) {}

    static List<Candidate> rank(List<Candidate> candidates, Interpretation m, Constraints constraints, List<Wish> wishes,
                                Person person, int size) {
        double minSim = candidates.stream().filter(c -> c.similarity() != null).mapToDouble(Candidate::similarity).min().orElse(0);
        double maxSim = candidates.stream().filter(c -> c.similarity() != null).mapToDouble(Candidate::similarity).max().orElse(1);
        String ending = !"any".equals(m.ending()) ? m.ending() : person.endingPreference();
        double endingWeight = !"any".equals(m.ending()) ? W_ENDING : W_ENDING / 3;   // a stated wish beats a stored one

        var scored = new ArrayList<Scored>();
        for (Candidate c : candidates) {
            double sum = 0, weights = 0;
            if (!wishes.isEmpty() && !c.scores().isEmpty()) {
                double shortfall = wishes.stream().mapToDouble(w -> w.shortfall(c.scores().getOrDefault(w.attribute(), 0))).sum();
                sum += W_MOOD * Math.max(0, 1 - shortfall / (2.5 * wishes.size()));
                weights += W_MOOD;
            }
            if (c.similarity() != null && maxSim > minSim) {
                sum += W_SEMANTIC * (c.similarity() - minSim) / (maxSim - minSim);
                weights += W_SEMANTIC;
            }
            if (!constraints.genres().isEmpty()) {
                long hit = constraints.genres().stream().filter(c.genres()::contains).count();
                sum += W_GENRE * hit / constraints.genres().size();
                weights += W_GENRE;
            }
            if (ending != null) {
                double fit = endingFit(c, ending);
                if (fit < 0) continue;                 // a known ending the person asked not to have
                sum += endingWeight * fit;
                weights += endingWeight;
            }
            if (!person.languages().isEmpty() || !person.countries().isEmpty() || !person.genres().isEmpty()) {
                double t = (person.languages().contains(c.language()) ? 0.5 : 0) + (person.countries().contains(c.country()) ? 0.3 : 0)
                        + (c.genres().stream().anyMatch(person.genres()::contains) ? 0.2 : 0);
                sum += W_TASTE * t;
                weights += W_TASTE;
            }
            sum += W_POPULAR * Math.min(1, c.popularity() / 100);
            weights += W_POPULAR;
            scored.add(new Scored(c, sum / weights));
        }
        scored.sort(Comparator.comparingDouble(Scored::score).reversed().thenComparingLong(s -> s.c().id()));

        // Variety: unless a country was asked for, no more than three picks from one country.
        var perCountry = new HashMap<String, Integer>();
        var out = new ArrayList<Candidate>();
        for (Scored s : scored) {
            String cc = s.c().country() == null ? "?" : s.c().country();
            if (constraints.countries().isEmpty() && perCountry.merge(cc, 1, Integer::sum) > 3) continue;
            out.add(s.c());
            if (out.size() == size) break;
        }
        return out;
    }

    /** 0–1, or −1 when the title's known ending contradicts the wish. Unknown endings are estimated from the feel. */
    static double endingFit(Candidate c, String wanted) {
        String tone = "open".equals(c.endingTone()) ? "ambiguous" : c.endingTone();
        if (tone != null) {
            if (tone.equals(wanted)) return 1;
            boolean clash = (wanted.equals("happy") && tone.equals("tragic")) || (wanted.equals("tragic") && tone.equals("happy"));
            return clash ? -1 : 0.3;
        }
        var s = c.scores();
        int hope = s.getOrDefault("hopefulness", 0), joy = s.getOrDefault("happiness", 0), sad = s.getOrDefault("sadness", 0);
        return switch (wanted) {
            case "happy" -> clamp((hope + joy) / 20.0 - sad / 20.0 + 0.25);
            case "tragic" -> clamp(sad / 10.0);
            case "bittersweet" -> clamp(Math.min(sad, s.getOrDefault("warmth", 0)) / 8.0);
            case "ambiguous" -> clamp(s.getOrDefault("complexity", 0) / 10.0);
            default -> 0.5;
        };
    }

    private static double clamp(double v) {
        return Math.max(0, Math.min(1, v));
    }

    // ---------------------------------------------------------------- explanations (spec §4.4)

    /**
     * Built only from the profile and the request, so it cannot spoil or invent anything.
     * Used as is when the model is offline, and as the fallback for any sentence the spoiler guard rejects.
     */
    static String templateExplanation(Candidate c, Interpretation m, Constraints k) {
        var traits = Emotions.traits(c.scores(), 3);
        String reason;
        if (m.desiredMood() != null) reason = "suits wanting to feel " + m.desiredMood().toLowerCase(Locale.ROOT);
        else if (!k.genres().isEmpty() && c.genres().stream().anyMatch(k.genres()::contains)) {
            reason = "the " + String.join(" and ", c.genres().stream().filter(k.genres()::contains).limit(2).toList()) + " you asked for";
        } else reason = "close to what you described";
        String extra = m.avoid().stream().anyMatch(a -> a.toLowerCase(Locale.ROOT).contains("depress") || a.toLowerCase(Locale.ROOT).contains("sad"))
                && c.scores().getOrDefault("heaviness", 10) <= 4 ? ", without weighing you down" : "";
        if (traits.isEmpty()) return capitalise(reason) + extra + ".";
        return capitalise(joinAnd(traits)) + " — " + reason + extra + ".";
    }

    /** A short description of the wish for the explanation writer. Not the person's own words. */
    static String want(Interpretation m, Constraints k) {
        var parts = new ArrayList<String>();
        if (m.desiredMood() != null) parts.add("to feel " + m.desiredMood());
        if (!k.genres().isEmpty()) parts.add(String.join(", ", k.genres()));
        if (!"any".equals(m.contentType()) && !k.genres().contains(m.contentType())) parts.add(m.contentType());
        if (!"any".equals(m.ending())) parts.add(m.ending() + " tone");
        if (!m.avoid().isEmpty()) parts.add("nothing " + String.join(" or ", m.avoid()));
        String w = parts.isEmpty() ? "something good to watch" : String.join("; ", parts);
        return w.length() > 300 ? w.substring(0, 300) : w;
    }

    private static String joinAnd(List<String> words) {
        if (words.size() == 1) return words.getFirst();
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /**
     * Notes written by the local model for the first few results that have a synopsis (it may only work from
     * facts it is given). Separate from {@link #recommend} so results appear first and notes follow.
     */
    public Map<UUID, String> explain(String want, List<UUID> titleIds) {
        var ids = new java.util.LinkedHashMap<Long, UUID>();
        for (UUID u : titleIds) catalog.internalId(u).ifPresent(id -> ids.put(id, u));
        var summaries = catalog.byIds(ids.keySet());
        var facts = new ArrayList<TitleFacts>();
        for (Candidate c : repo.candidatesById(List.copyOf(ids.keySet()))) {
            TitleSummary s = summaries.get(c.id());
            if (s == null || c.synopsis() == null || facts.size() >= AI_EXPLANATIONS) continue;
            facts.add(new TitleFacts(s.id().toString(), s.title(), s.year(), s.type(), s.genres(), c.synopsis(),
                    Emotions.traits(c.scores(), 3)));
        }
        var out = new java.util.LinkedHashMap<UUID, String>();
        ai.explain(want, facts).forEach((k, v) -> out.put(UUID.fromString(k), v));
        return out;
    }

    // ---------------------------------------------------------------- similar feeling

    public record SimilarItem(TitleSummary title, List<String> sharedFeel) {}

    public List<SimilarItem> similar(long titleId, Map<String, Integer> sourceScores, int size) {
        var source = new HashSet<>(Emotions.traits(sourceScores, 5));
        var rows = repo.similar(titleId, repo.embeddingModel().orElse(null), size);
        var summaries = catalog.byIds(rows.stream().map(VibeAiRepository.Similar::id).toList());
        return rows.stream().filter(r -> summaries.containsKey(r.id()))
                .map(r -> new SimilarItem(summaries.get(r.id()),
                        Emotions.traits(r.scores(), 5).stream().filter(source::contains).limit(2).toList()))
                .toList();
    }
}
