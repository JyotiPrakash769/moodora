package app.moodora.vibeai;

import app.moodora.config.MoodoraProperties;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Duration;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

/**
 * Clients never talk to the Python service directly; the backend orchestrates (spec §8.2).
 * Recommendation ranking (POST /ai/recommend) lands in Phase 4.
 */
@RestController
@RequestMapping("/api/v1/ai")
public class VibeAiController {
    private final RestClient ai;

    public VibeAiController(MoodoraProperties props) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(45));
        this.ai = RestClient.builder().baseUrl(props.aiService().baseUrl()).requestFactory(factory).build();
    }

    public record MoodRequest(@NotBlank @Size(max = 2000) String text) {}

    @PostMapping("/mood/interpret")
    @SuppressWarnings("unchecked")
    Map<String, Object> interpret(@Valid @RequestBody MoodRequest req) {
        try {
            return ai.post().uri("/v1/interpret").body(Map.of("text", req.text())).retrieve().body(Map.class);
        } catch (RestClientException e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "VibeAI is offline right now");
        }
    }
}
