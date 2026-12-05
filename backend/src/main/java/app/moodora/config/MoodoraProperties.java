package app.moodora.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "moodora")
public record MoodoraProperties(Cors cors, AiService aiService, RateLimit rateLimit) {
    public record Cors(List<String> allowedOrigins) {}
    public record AiService(String baseUrl) {}
    /** Requests per client IP per minute. */
    public record RateLimit(boolean enabled, int authPerMinute, int aiPerMinute) {}
}
