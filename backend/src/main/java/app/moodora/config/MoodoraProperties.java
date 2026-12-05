package app.moodora.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "moodora")
public record MoodoraProperties(Cors cors, AiService aiService) {
    public record Cors(List<String> allowedOrigins) {}
    public record AiService(String baseUrl) {}
}
