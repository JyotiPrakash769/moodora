package app.moodora.account;

import app.moodora.account.AccountDtos.ChangePassword;
import app.moodora.account.AccountDtos.DeleteAccount;
import app.moodora.account.AccountDtos.Me;
import app.moodora.account.AccountDtos.Preferences;
import app.moodora.account.AccountDtos.Session;
import app.moodora.account.AccountDtos.UpdateMe;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.catalog.CatalogRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/users/me")
public class UserController {
    private final AccountRepository accounts;
    private final CatalogRepository catalog;
    private final TokenService tokens;
    private final PasswordEncoder encoder;

    public UserController(AccountRepository accounts, CatalogRepository catalog, TokenService tokens, PasswordEncoder encoder) {
        this.accounts = accounts;
        this.catalog = catalog;
        this.tokens = tokens;
        this.encoder = encoder;
    }

    @GetMapping
    Me me(@AuthenticationPrincipal AuthUser user) {
        return accounts.me(user.id());
    }

    @PatchMapping
    Me update(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody UpdateMe req) {
        accounts.setDisplayName(user.id(), req.displayName());
        return accounts.me(user.id());
    }

    /** Changing the password signs out every other device. */
    @PostMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    void changePassword(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ChangePassword req, HttpServletRequest http) {
        requirePassword(user, req.currentPassword());
        accounts.setPasswordHash(user.id(), encoder.encode(req.newPassword()));
        tokens.revokeAll(user.id(), BearerTokenFilter.bearer(http));
    }

    /** Permanently erases the account and everything attached to it (spec §17). Asks for the password again. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody DeleteAccount req) {
        requirePassword(user, req.password());
        accounts.delete(user.id());
    }

    @GetMapping("/export")
    ResponseEntity<Map<String, Object>> export(@AuthenticationPrincipal AuthUser user) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"moodora-" + user.username() + "-" + LocalDate.now() + ".json\"")
                .body(accounts.export(user.id()));
    }

    @GetMapping("/preferences")
    Preferences preferences(@AuthenticationPrincipal AuthUser user) {
        return accounts.preferences(user.id());
    }

    @PutMapping("/preferences")
    @Transactional
    Preferences savePreferences(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody Preferences req) {
        accounts.savePreferences(user.id(), req);
        return accounts.preferences(user.id());
    }

    @GetMapping("/sessions")
    List<Session> sessions(@AuthenticationPrincipal AuthUser user, HttpServletRequest http) {
        return accounts.sessions(user.id(), TokenService.hash(BearerTokenFilter.bearer(http)));
    }

    /** Clears saved Mood AI sessions (spec §5.3). Watched marks and ratings are managed in the library. */
    @DeleteMapping("/recommendation-history")
    Map<String, Integer> clearHistory(@AuthenticationPrincipal AuthUser user) {
        return Map.of("deleted", accounts.clearRecommendationHistory(user.id()));
    }

    public record ForYou(boolean personalised, List<String> because, List<TitleSummary> items) {}

    /**
     * Titles that fit the person's stated preferences and what they've saved or rated highly, excluding anything
     * already on a list or watched. With personalisation off, it says so and returns nothing.
     */
    @GetMapping("/for-you")
    ForYou forYou(@AuthenticationPrincipal AuthUser user, @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        var prefs = accounts.preferences(user.id());
        if (!prefs.personalisationEnabled()) return new ForYou(false, List.of(), List.of());
        var taste = catalog.taste(user.id(), prefs.preferredLanguages(), prefs.favouriteCountries(), prefs.favouriteGenres());
        return new ForYou(true, taste.labels(), catalog.forYou(user.id(), taste, size));
    }

    private void requirePassword(AuthUser user, String password) {
        if (!encoder.matches(password, accounts.passwordHash(user.id()))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "That password isn't right.");
        }
    }
}
