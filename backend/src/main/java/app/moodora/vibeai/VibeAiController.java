package app.moodora.vibeai;

import app.moodora.account.AccountRepository;
import app.moodora.account.AuthUser;
import app.moodora.catalog.CatalogRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * VibeAI's public face. Clients never talk to the Python service directly; the backend orchestrates (spec §8.2).
 * Recommendation works signed out too; signing in adds personalisation and, if chosen, mood history.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class VibeAiController {
    private static final String OFFLINE = "VibeAI is offline right now";

    private final VibeAiClient ai;
    private final Recommender recommender;
    private final VibeAiRepository repo;
    private final CatalogRepository catalog;
    private final AccountRepository accounts;
    private final ForegroundGate gate;
    private final CoupleMode couple;

    public VibeAiController(VibeAiClient ai, Recommender recommender, VibeAiRepository repo, CatalogRepository catalog,
                            AccountRepository accounts, ForegroundGate gate, CoupleMode couple) {
        this.gate = gate;
        this.couple = couple;
        this.ai = ai;
        this.recommender = recommender;
        this.repo = repo;
        this.catalog = catalog;
        this.accounts = accounts;
    }

    public record MoodRequest(@NotBlank @Size(max = 2000) String text) {}

    static final int MAX_AUDIO_BYTES = 2_000_000; // 30 s of 16 kHz mono 16-bit is about 1 MB

    public record TranscribeResponse(String text) {}

    /**
     * Voice input (spec §17): a WAV recording up to 30 s becomes text, which the client then sends to
     * {@code /recommend} as usual. The audio is never stored or logged, and is not used to judge anyone's emotions.
     */
    @PostMapping(value = "/transcribe", consumes = {"audio/wav", "audio/x-wav", "audio/wave"})
    TranscribeResponse transcribe(@RequestBody byte[] wav) {
        if (wav.length > MAX_AUDIO_BYTES) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Recordings can be up to 30 seconds");
        if (wav.length < 1_000) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "That was too short to hear");
        try {
            return new TranscribeResponse(gate.run(() -> ai.transcribe(wav)).text());
        } catch (VibeAiClient.UnusableAudio e) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Voice input is unavailable right now");
        }
    }

    @PostMapping("/mood/interpret")
    Map<String, Object> interpret(@Valid @RequestBody MoodRequest req) {
        try {
            return gate.run(() -> ai.interpretRaw(req.text()));
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, OFFLINE);
        }
    }

    public record RecommendRequest(@NotBlank @Size(max = 2000) String text, @Min(1) @Max(24) Integer size) {}

    @PostMapping("/recommend")
    Recommender.Result recommend(@Valid @RequestBody RecommendRequest req, @AuthenticationPrincipal AuthUser user) {
        try {
            return gate.run(() -> recommender.recommend(req.text().strip(), req.size() == null ? 12 : req.size(), user));
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, OFFLINE);
        }
    }

    /** One person in Couple Mode. The name is only used in the explanations sent back; it is not stored. */
    public record Partner(@Size(max = 30) @Pattern(regexp = "[\\p{L}\\p{M}\\p{N} .'-]*") String name,
                          @NotBlank @Size(max = 1000) String text) {}

    public record CoupleRequest(@Valid @NotNull Partner first, @Valid @NotNull Partner second, @Min(1) @Max(24) Integer size) {}

    /** Couple Mode (spec §5.4): picks for two people at once. Never saved to mood history; see {@link CoupleMode}. */
    @PostMapping("/couple")
    CoupleMode.Result couple(@Valid @RequestBody CoupleRequest req, @AuthenticationPrincipal AuthUser user) {
        try {
            return gate.run(() -> couple.recommend(req.first().name(), req.first().text().strip(), req.second().name(),
                    req.second().text().strip(), req.size() == null ? 12 : req.size(), user));
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, OFFLINE);
        }
    }

    public record ExplainRequest(@NotBlank @Size(max = 300) String want, @NotNull @Size(min = 1, max = 8) List<@NotNull UUID> titleIds) {}

    public record ExplainResponse(Map<UUID, String> explanations) {}

    /** Model-written notes for results already shown. Empty when the model is busy or offline; never an error. */
    @PostMapping("/explain")
    ExplainResponse explain(@Valid @RequestBody ExplainRequest req) {
        return new ExplainResponse(gate.run(() -> recommender.explain(req.want(), req.titleIds())));
    }

    public record Feedback(
            @NotNull UUID titleId,
            @NotNull @Pattern(regexp = "like|dislike|not_my_mood|saved|watched|skip") String signal,
            UUID sessionId,
            Boolean undo) {
        boolean isUndo() { return Boolean.TRUE.equals(undo); }
    }

    /**
     * Signed out, or with personalisation off, feedback is acknowledged and not kept.
     * Otherwise likes and dislikes shape later recommendations, and the session (if mood history is on) records it.
     */
    @PostMapping("/feedback")
    ResponseEntity<Void> feedback(@Valid @RequestBody Feedback f, @AuthenticationPrincipal AuthUser user) {
        if (user == null) return ResponseEntity.noContent().build();
        long titleId = catalog.internalId(f.titleId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such title"));
        if (accounts.preferences(user.id()).personalisationEnabled() && List.of("like", "dislike", "not_my_mood").contains(f.signal())) {
            if (f.isUndo()) repo.clearSignal(user.id(), titleId);
            else repo.signal(user.id(), titleId, f.signal());
        }
        if (f.sessionId() != null && !f.isUndo()) {
            repo.sessionId(user.id(), f.sessionId()).ifPresent(s -> repo.sessionFeedback(s, titleId, f.signal()));
        }
        return ResponseEntity.noContent().build();
    }

    public record SimilarResponse(List<Recommender.SimilarItem> items) {}

    @GetMapping("/similar/{titleId}")
    SimilarResponse similar(@PathVariable UUID titleId, @RequestParam(defaultValue = "12") @Min(1) @Max(24) int size) {
        long id = catalog.internalId(titleId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "No such title"));
        var profile = catalog.emotionalProfile(id);
        if (profile.isEmpty()) return new SimilarResponse(List.of());
        return new SimilarResponse(recommender.similar(id, profile.get().scores(), Math.min(size, 24)));
    }

    /** Lesser-known titles; shaped by the person's taste when they're signed in with personalisation on. */
    @GetMapping("/hidden-gems")
    Recommender.Gems hiddenGems(@RequestParam(defaultValue = "12") @Min(1) @Max(24) int size, @AuthenticationPrincipal AuthUser user) {
        return recommender.hiddenGems(user, size);
    }

    /** "Because you enjoyed X": titles that feel like the one the person most recently liked, saved or rated highly. */
    @GetMapping("/feels-like")
    ResponseEntity<Recommender.FeelsLike> feelsLike(@RequestParam(defaultValue = "12") @Min(1) @Max(24) int size,
                                                    @AuthenticationPrincipal AuthUser user) {
        return recommender.feelsLike(user, size).map(ResponseEntity::ok).orElseGet(() -> ResponseEntity.noContent().build());
    }

    /** Saved mood requests: only exists for people who turned on "Save mood history". */
    @GetMapping("/history")
    List<VibeAiRepository.HistoryEntry> history(@AuthenticationPrincipal AuthUser user) {
        return repo.history(user.id(), 20);
    }

    @DeleteMapping("/history/{id}")
    ResponseEntity<Void> forget(@PathVariable UUID id, @AuthenticationPrincipal AuthUser user) {
        if (!repo.deleteSession(user.id(), id)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Not in your history");
        return ResponseEntity.noContent().build();
    }
}
