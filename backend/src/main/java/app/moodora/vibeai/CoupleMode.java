package app.moodora.vibeai;

import app.moodora.account.AccountDtos.Preferences;
import app.moodora.account.AccountRepository;
import app.moodora.account.AuthUser;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.catalog.CatalogRepository;
import app.moodora.vibeai.Emotions.Wish;
import app.moodora.vibeai.Recommender.Person;
import app.moodora.vibeai.VibeAiClient.Interpretation;
import app.moodora.vibeai.VibeAiRepository.Candidate;
import app.moodora.vibeai.VibeAiRepository.Constraints;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * Couple Mode (spec §5.4): two people each say how they feel and what they'd like, and the picks are titles that
 * work for both.
 *
 * <p>Each request is interpreted on its own. Things either person rules out are ruled out for both (an avoided
 * genre, a time limit), unless the other person asked for exactly that genre: then it only counts against the title
 * for the person who said no. A place, language or format only one of them asked for applies to both. Each title is
 * then scored for each person separately, and the pair is ranked mostly by the <em>lower</em> of the two scores, so
 * a title one person would love and the other would sit through unhappily ranks below one they'd both enjoy.
 *
 * <p>The partner's words are theirs: Couple Mode requests are never saved to mood history, even when the signed-in
 * person keeps one. Only the signed-in person's own taste is used.
 */
@Service
public class CoupleMode {
    /** Of a title's score: how much is the pair's fit (the rest is shared: meaning, popularity, time, taste). */
    static final double PAIR = 0.75;
    /** Of the pair's fit: how much is the less happy person (the rest is the average). */
    static final double LEAST = 0.6;
    /** A person who stated no wishes is open to most things. */
    static final double OPEN = 0.7;
    /** Fits closer than this suit both people about equally. */
    static final double EVEN = 0.1;

    private final VibeAiClient ai;
    private final VibeAiRepository repo;
    private final CatalogRepository catalog;
    private final AccountRepository accounts;
    private final Recommender recommender;

    public CoupleMode(VibeAiClient ai, VibeAiRepository repo, CatalogRepository catalog, AccountRepository accounts,
                      Recommender recommender) {
        this.ai = ai;
        this.repo = repo;
        this.catalog = catalog;
        this.accounts = accounts;
        this.recommender = recommender;
    }

    /** {@code suits}: "both", "first" or "second". {@code fitFirst}/{@code fitSecond}: 0–1, for display as a lean only. */
    public record Item(TitleSummary title, String explanation, String explanationSource, List<String> feel,
                       boolean feelVerified, boolean saved, String suits, double fitFirst, double fitSecond, String because) {}

    /** {@code clarificationFor}: "first" or "second" when one request is too vague to use. */
    public record Result(Interpretation first, Interpretation second, List<Item> items, boolean personalised,
                         boolean semantic, String note, String want, String clarification, String clarificationFor) {}

    /** One person's side, ready for scoring. {@code avoided}: genres they said no to. */
    record Side(String name, Interpretation m, List<Wish> wishes, List<String> genres, List<String> avoided) {}

    /** How much a genre one person said no to (but the other asked for) costs that person's fit. */
    static final double SAID_NO = 0.4;

    public Result recommend(String firstName, String firstText, String secondName, String secondText, int size, AuthUser user) {
        Interpretation a = ai.interpret(firstText);
        if (a.clarification() != null) return new Result(a, null, List.of(), false, false, null, null, a.clarification(), "first");
        Interpretation b = ai.interpret(secondText);
        if (b.clarification() != null) return new Result(a, b, List.of(), false, false, null, null, b.clarification(), "second");

        Preferences prefs = user == null ? null : accounts.preferences(user.id());
        boolean personalised = prefs != null && prefs.personalisationEnabled();
        Person person = personalised ? recommender.person(user.id(), prefs) : Person.NONE;

        var first = new Side(name(firstName, true), a, Emotions.wishes(a.desiredMood(), a.intensity(), a.avoid()),
                repo.genreSlugs(a.genres()), repo.genreSlugs(a.avoid()));
        var second = new Side(name(secondName, false), b, Emotions.wishes(b.desiredMood(), b.intensity(), b.avoid()),
                repo.genreSlugs(b.genres()), repo.genreSlugs(b.avoid()));
        Constraints constraints = together(a, b, first.genres(), second.genres(),
                Stream.concat(first.avoided().stream(), second.avoided().stream()).distinct().toList(), person.excluded());
        var poolWishes = Stream.concat(first.wishes().stream(), second.wishes().stream()).toList();

        // Meaning: the average of both requests' embeddings (cosine distance ignores length, so no need to normalise).
        String vector = null, model = repo.embeddingModel().orElse(null);
        if (model != null) {
            var e = ai.embed(List.of(firstText, secondText));
            if (e.isPresent() && e.get().model().equals(model) && e.get().vectors().size() == 2) {
                var x = e.get().vectors().get(0);
                var y = e.get().vectors().get(1);
                var mean = new ArrayList<Float>(x.size());
                for (int i = 0; i < x.size(); i++) mean.add((x.get(i) + y.get(i)) / 2);
                vector = EnrichService.vector(mean);
            }
        }

        String tv = person.taste().vector();
        var ranked = rank(repo.candidates(constraints, poolWishes, vector, tv, model, 300), first, second, constraints, person, size);
        String loosened = null;
        if (ranked.isEmpty() && !constraints.types().isEmpty()) {
            constraints = constraints.loosen(false);
            ranked = rank(repo.candidates(constraints, poolWishes, vector, tv, model, 300), first, second, constraints, person, size);
            loosened = "Nothing matched that format, so these include others.";
        }
        if (ranked.isEmpty() && (!constraints.countries().isEmpty() || !constraints.languages().isEmpty())) {
            constraints = constraints.loosen(true);
            ranked = rank(repo.candidates(constraints, poolWishes, vector, tv, model, 300), first, second, constraints, person, size);
            loosened = "Nothing from there matched yet, so these come from elsewhere.";
        }

        var summaries = catalog.byIds(ranked.stream().map(r -> r.c().id()).toList());
        var items = new ArrayList<Item>();
        for (Ranked r : ranked) {
            TitleSummary s = summaries.get(r.c().id());
            if (s == null) continue;
            items.add(new Item(s, explanation(r.c(), first, second, r.suits()), "template", Emotions.traits(r.c().scores(), 3),
                    r.c().verified(), person.saved().contains(r.c().id()), r.suits(), round(r.fa()), round(r.fb()),
                    Recommender.because(r.c(), person.taste().enjoyed())));
        }
        long both = items.stream().filter(i -> i.suits().equals("both")).count();
        String note = items.isEmpty() ? "Nothing in the catalogue suits both of you yet. Try fewer conditions."
                : loosened != null ? loosened
                : both == 0 ? "Your moods are far apart, so each pick leans one way. Try meeting in the middle."
                : null;
        return new Result(a, b, items, personalised, vector != null, note, want(first, second), null, null);
    }

    static String name(String given, boolean first) {
        String n = given == null ? "" : given.strip();
        return n.isEmpty() ? (first ? "you" : "your partner") : n;
    }

    /**
     * The pair's hard limits: what either rules out, and what either asked for. A genre one avoids and the other
     * asked for is neither required nor ruled out; {@link #fit} weighs it for each of them.
     */
    static Constraints together(Interpretation a, Interpretation b, List<String> genresA, List<String> genresB,
                                List<String> avoidedGenres, java.util.Set<Long> excluded) {
        Integer max = a.maxMinutes();
        if (max == null || (b.maxMinutes() != null && b.maxMinutes() < max)) max = b.maxMinutes();
        return new Constraints(
                union(Emotions.contentTypes(a.contentType()), Emotions.contentTypes(b.contentType())),
                union(codes(a.countries(), true), codes(b.countries(), true)),
                union(codes(a.languages(), false), codes(b.languages(), false)),
                union(genresA, genresB).stream().filter(g -> !avoidedGenres.contains(g)).toList(),
                avoidedGenres.stream().filter(g -> !genresA.contains(g) && !genresB.contains(g)).toList(),
                excluded, max, a.wantsHiddenGems() || b.wantsHiddenGems());
    }

    private static List<String> codes(List<String> xs, boolean country) {
        return xs.stream().filter(x -> country ? x.length() == 2 : x.length() <= 3)
                .map(x -> country ? x.toUpperCase(Locale.ROOT) : x.toLowerCase(Locale.ROOT)).toList();
    }

    private static List<String> union(List<String> x, List<String> y) {
        var out = new LinkedHashSet<>(x);
        out.addAll(y);
        return List.copyOf(out);
    }

    /** Happy and tragic can't both be had; when two people ask for those, neither ending rules a title out. */
    static boolean endingsClash(String x, String y) {
        return ("happy".equals(x) && "tragic".equals(y)) || ("tragic".equals(x) && "happy".equals(y));
    }

    // ---------------------------------------------------------------- ranking

    record Ranked(Candidate c, double score, double fa, double fb, String suits) {}

    /**
     * 0–1: how well a title answers one person's request (their wished feel, genres and ending), or −1 when its
     * known ending is one they asked not to have and {@code soft} is false.
     */
    static double fit(Candidate c, Side side, boolean soft) {
        double sum = 0, weights = 0;
        if (!side.wishes().isEmpty() && !c.scores().isEmpty()) {
            double shortfall = side.wishes().stream().mapToDouble(w -> w.shortfall(c.scores().getOrDefault(w.attribute(), 0))).sum();
            sum += Recommender.W_MOOD * Math.max(0, 1 - shortfall / (2.5 * side.wishes().size()));
            weights += Recommender.W_MOOD;
        }
        if (!side.genres().isEmpty()) {
            sum += Recommender.W_GENRE * side.genres().stream().filter(c.genres()::contains).count() / side.genres().size();
            weights += Recommender.W_GENRE;
        }
        if (!"any".equals(side.m().ending())) {
            double e = Recommender.endingFit(c, side.m().ending());
            if (e < 0 && !soft) return -1;
            sum += Recommender.W_ENDING * Math.max(0, e);
            weights += Recommender.W_ENDING;
        }
        double f = weights == 0 ? OPEN : sum / weights;
        return c.genres().stream().anyMatch(side.avoided()::contains) ? f * SAID_NO : f;
    }

    /** The pair's score from each person's fit: mostly the less happy one, so neither is left out. */
    static double pair(double fa, double fb) {
        return LEAST * Math.min(fa, fb) + (1 - LEAST) * (fa + fb) / 2;
    }

    static String suits(double fa, double fb) {
        return Math.abs(fa - fb) < EVEN ? "both" : fa > fb ? "first" : "second";
    }

    static List<Ranked> rank(List<Candidate> candidates, Side first, Side second, Constraints k, Person person, int size) {
        boolean soft = endingsClash(first.m().ending(), second.m().ending());
        double minSim = candidates.stream().filter(c -> c.similarity() != null).mapToDouble(Candidate::similarity).min().orElse(0);
        double maxSim = candidates.stream().filter(c -> c.similarity() != null).mapToDouble(Candidate::similarity).max().orElse(1);
        TasteModel taste = person.taste();
        var scored = new ArrayList<Ranked>();
        for (Candidate c : candidates) {
            double fa = fit(c, first, soft), fb = fit(c, second, soft);
            if (fa < 0 || fb < 0) continue;
            double shared = 0, weights = 0;
            if (c.similarity() != null && maxSim > minSim) {
                shared += Recommender.W_SEMANTIC * (c.similarity() - minSim) / (maxSim - minSim);
                weights += Recommender.W_SEMANTIC;
            }
            if (k.maxMinutes() != null) {
                shared += Recommender.W_TIME * (c.minutes() != null && c.minutes() <= k.maxMinutes() + 10 ? 1 : 0.3);
                weights += Recommender.W_TIME;
            }
            if (taste.any()) {
                double w = Recommender.W_TASTE + Recommender.W_TASTE_LEARNED * taste.confidence();
                shared += w * taste.metaFit(c);
                weights += w;
            }
            if (taste.hasFeel() && !c.scores().isEmpty()) {
                double w = Recommender.W_FEEL * taste.confidence();
                shared += w * taste.feelFit(c.scores());
                weights += w;
            }
            shared += Recommender.W_POPULAR * (k.hiddenGems() ? 1 - c.pct() : c.pct());
            weights += Recommender.W_POPULAR;
            double score = PAIR * pair(fa, fb) + (1 - PAIR) * shared / weights;
            scored.add(new Ranked(c, score, fa, fb, suits(fa, fb)));
        }
        scored.sort(Comparator.comparingDouble(Ranked::score).reversed().thenComparingLong(r -> r.c().id()));

        var perCountry = new HashMap<String, Integer>();
        var out = new ArrayList<Ranked>();
        for (Ranked r : scored) {
            String cc = r.c().country() == null ? "?" : r.c().country();
            if (k.countries().isEmpty() && perCountry.merge(cc, 1, Integer::sum) > 3) continue;
            out.add(r);
            if (out.size() == size) break;
        }
        return out;
    }

    // ---------------------------------------------------------------- explanations

    /** From the profile and the two requests only, like {@link Recommender#templateExplanation}: nothing to spoil. */
    static String explanation(Candidate c, Side first, Side second, String suits) {
        var traits = Emotions.traits(c.scores(), 3);
        String lead = traits.isEmpty() ? "" : capitalise(joinAnd(traits)) + " — ";
        String a = wanting(first), b = wanting(second);
        String reason = switch (suits) {
            case "first" -> a != null ? "closest to " + a + ", with something for " + second.name() : "closer to what " + first.name() + " asked for";
            case "second" -> b != null ? "closest to " + b + ", with something for " + first.name() : "closer to what " + second.name() + " asked for";
            default -> a != null && b != null ? "suits " + a + " and " + b
                    : a != null ? "suits " + a + ", and fits what " + second.name() + " described"
                    : b != null ? "suits " + b + ", and fits what " + first.name() + " described"
                    : "fits what you both described";
        };
        return lead.isEmpty() ? capitalise(reason) + "." : lead + reason + ".";
    }

    private static String wanting(Side s) {
        return s.m().desiredMood() == null ? null : s.name() + " wanting " + Emotions.wishPhrase(s.m().desiredMood());
    }

    /** What the pair wants, for the explanation writer. No names, and not either person's own words. */
    static String want(Side first, Side second) {
        String a = Recommender.want(first.m(), side(first)), b = Recommender.want(second.m(), side(second));
        String w = "two people watching together; one wants " + clip(a) + "; the other wants " + clip(b);
        return w.length() > 300 ? w.substring(0, 300) : w;
    }

    private static Constraints side(Side s) {
        return new Constraints(List.of(), List.of(), List.of(), s.genres(), List.of(), java.util.Set.of(), null, false);
    }

    private static String clip(String s) {
        return s.length() > 120 ? s.substring(0, 120) : s;
    }

    private static double round(double v) {
        return Math.round(v * 100) / 100.0;
    }

    private static String joinAnd(List<String> words) {
        if (words.size() == 1) return words.getFirst();
        return String.join(", ", words.subList(0, words.size() - 1)) + " and " + words.getLast();
    }

    private static String capitalise(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
