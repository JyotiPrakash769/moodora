package app.moodora.vibeai;

import app.moodora.account.AccountRepository;
import app.moodora.account.AuthUser;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Learning from you, in the open (spec §17): the person can see what their reactions have taught the recommender,
 * in words, and start fresh at any time. Turning personalisation off stops it being used at all.
 */
@RestController
@RequestMapping("/api/v1/users/me/taste")
public class LearningController {
    private final Recommender recommender;
    private final VibeAiRepository repo;
    private final AccountRepository accounts;

    public LearningController(Recommender recommender, VibeAiRepository repo, AccountRepository accounts) {
        this.recommender = recommender;
        this.repo = repo;
        this.accounts = accounts;
    }

    /**
     * {@code titles}: how many titles taught it something. {@code enjoys}/{@code avoids}: feelings the person leans
     * towards or away from. The lists include favourites picked in settings. {@code since}: when they last started fresh.
     */
    public record Summary(boolean personalisation, String stage, int titles, List<String> enjoys, List<String> avoids,
                          List<String> genres, List<String> fewerGenres, List<String> languages, List<String> countries,
                          OffsetDateTime since) {}

    @GetMapping
    Summary summary(@AuthenticationPrincipal AuthUser user) {
        var prefs = accounts.preferences(user.id());
        var since = repo.learningResetAt(user.id()).orElse(null);
        if (!prefs.personalisationEnabled()) {
            return new Summary(false, "Off", 0, List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), since);
        }
        TasteModel t = recommender.taste(user.id(), prefs);
        int titles = repo.examples(user.id()).size();
        return new Summary(true, titles == 0 ? "Nothing yet" : t.stage(), titles, t.leanings(true, 4), t.leanings(false, 3),
                named("genres", TasteModel.strongest(t.genres(), true, 4)),
                named("genres", TasteModel.strongest(t.genres(), false, 3)),
                named("languages", TasteModel.strongest(t.languages(), true, 3)),
                named("countries", TasteModel.strongest(t.countries(), true, 3)), since);
    }

    /** Start fresh: what the person did until now stops shaping their picks. Their lists and ratings stay. */
    @DeleteMapping
    ResponseEntity<Void> reset(@AuthenticationPrincipal AuthUser user) {
        repo.resetLearning(user.id());
        return ResponseEntity.noContent().build();
    }

    private List<String> named(String table, List<String> codes) {
        Map<String, String> names = repo.names(table, codes);
        return codes.stream().map(c -> names.getOrDefault(c, c)).toList();
    }
}
