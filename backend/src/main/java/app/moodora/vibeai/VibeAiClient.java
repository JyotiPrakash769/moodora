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

    public VibeAiClient(MoodoraProperties props) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(60));
        this.ai = RestClient.builder().baseUrl(props.aiService().baseUrl()).requestFactory(factory).build();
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
            String engine) {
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

    record Embedded(String model, int dims, List<List<Float>> vectors) {}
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

    public Optional<Profiled> profile(TitleFacts facts) {
        try {
            return Optional.ofNullable(ai.post().uri("/v1/profile").body(facts).retrieve().body(Profiled.class));
        } catch (RestClientException e) {
            log.debug("Profiling unavailable: {}", e.getMessage());
            return Optional.empty();
        }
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
