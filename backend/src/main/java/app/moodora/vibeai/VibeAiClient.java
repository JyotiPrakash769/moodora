package app.moodora.vibeai;

import app.moodora.config.MoodoraProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * The backend's only door to the Python VibeAI service (spec §8.2). Every call degrades:
 * an empty result means "carry on without it", never a failed request — except interpretation,
 * without which there is nothing to recommend.
 */
@Component
public class VibeAiClient {
    private static final Logger log = LoggerFactory.getLogger(VibeAiClient.class);
    private final RestClient ai;
    /** For calls made while someone waits on a search: give up quickly and search without them. */
    private final RestClient quick;

    public VibeAiClient(MoodoraProperties props) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.ai = RestClient.builder().baseUrl(props.aiService().baseUrl()).requestFactory(factory).build();
        var quickFactory = new SimpleClientHttpRequestFactory();
        quickFactory.setConnectTimeout(Duration.ofSeconds(1));
        quickFactory.setReadTimeout(Duration.ofMillis(2500));
        this.quick = RestClient.builder().baseUrl(props.aiService().baseUrl()).requestFactory(quickFactory).build();
    }

    /** Mirrors the service's MoodInterpretation (snake_case on the wire, like /ai/mood/interpret). */
    public record Interpretation(
            @JsonProperty("current_mood") String currentMood,
            @JsonProperty("desired_mood") String desiredMood,
            @JsonProperty("content_type") String contentType,
            List<String> genres,
            List<String> countries,
            List<String> languages,
            String intensity,
            String ending,
            List<String> avoid,
            boolean spoilers,
            String clarification,
            String engine,
            /** Longest film or episode that fits the time someone said they have; null when they didn't say. */
            @JsonProperty("max_minutes") Integer maxMinutes,
            /** They asked for lesser-known titles. */
            @JsonProperty("hidden_gems") Boolean hiddenGems) {
        public Interpretation(String currentMood, String desiredMood, String contentType, List<String> genres,
                              List<String> countries, List<String> languages, String intensity, String ending,
                              List<String> avoid, boolean spoilers, String clarification, String engine) {
            this(currentMood, desiredMood, contentType, genres, countries, languages, intensity, ending, avoid, spoilers,
                    clarification, engine, null, false);
        }

        public boolean wantsHiddenGems() { return Boolean.TRUE.equals(hiddenGems); }

        public Interpretation {
            genres = genres == null ? List.of() : genres;
            countries = countries == null ? List.of() : countries;
            languages = languages == null ? List.of() : languages;
            avoid = avoid == null ? List.of() : avoid;
            contentType = contentType == null ? "any" : contentType;
            ending = ending == null ? "any" : ending;
        }
    }

    public record TitleFacts(String id, String title, Integer year, String type, List<String> genres,
                             String synopsis, List<String> traits) {}

    public record Embedded(String model, int dims, List<List<Float>> vectors) {}
    record Profiled(Map<String, Integer> scores, String model) {}
    record Explained(Map<String, String> explanations, String model) {}

    /** Throws when the service is unreachable: interpretation is the one step that can't be skipped. */
    public Interpretation interpret(String text) {
        return ai.post().uri("/v1/interpret").body(Map.of("text", text)).retrieve().body(Interpretation.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> interpretRaw(String text) {
        return ai.post().uri("/v1/interpret").body(Map.of("text", text)).retrieve().body(Map.class);
    }

    public Optional<Embedded> embed(List<String> texts) {
        try {
            return Optional.ofNullable(ai.post().uri("/v1/embed").body(Map.of("texts", texts)).retrieve().body(Embedded.class));
        } catch (RestClientException e) {
            log.debug("Embedding unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    /** One text's embedding within about 2.5 s, or empty. */
    public Optional<Embedded> embedQuickly(String text) {
        try {
            return Optional.ofNullable(quick.post().uri("/v1/embed").body(Map.of("texts", List.of(text))).retrieve().body(Embedded.class));
        } catch (RestClientException e) {
            log.debug("Embedding unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public Optional<Profiled> profile(TitleFacts facts) {
        try {
            return Optional.ofNullable(ai.post().uri("/v1/profile").body(facts).retrieve().body(Profiled.class));
        } catch (RestClientException e) {
            log.debug("Profiling unavailable: {}", e.getMessage());
            return Optional.empty();
        }
    }

    public record Transcript(String text, String model) {}

    /** Thrown with a message safe to show when the recording itself can't be used (silence, too long, not WAV). */
    public static class UnusableAudio extends RuntimeException {
        public UnusableAudio(String message) { super(message); }
    }

    /** Speech to text. The audio passes straight through: nothing is stored. Throws when the service is unreachable. */
    public Transcript transcribe(byte[] wav) {
        return ai.post().uri("/v1/transcribe").contentType(org.springframework.http.MediaType.parseMediaType("audio/wav"))
                .body(wav).retrieve()
                .onStatus(s -> s.value() == 422 || s.value() == 413, (req, res) -> {
                    throw new UnusableAudio(detail(new String(res.getBody().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)));
                })
                .body(Transcript.class);
    }

    private static String detail(String json) {
        var m = java.util.regex.Pattern.compile("\"detail\"\\s*:\\s*\"([^\"]{1,200})\"").matcher(json);
        return m.find() ? m.group(1) : "That recording couldn't be used";
    }

    public Map<String, String> explain(String want, List<TitleFacts> items) {
        if (items.isEmpty()) return Map.of();
        try {
            var r = ai.post().uri("/v1/explain").body(Map.of("want", want, "items", items)).retrieve().body(Explained.class);
            return r == null || r.explanations() == null ? Map.of() : r.explanations();
        } catch (RestClientException e) {
            log.debug("Explanations unavailable: {}", e.getMessage());
            return Map.of();
        }
    }
}
