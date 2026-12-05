package app.moodora.ingest;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code moodora.ingest.jobs}: jobs to run at startup, e.g.
 * {@code --moodora.ingest.jobs=tvmaze:index:to=50,wikidata:films:country=IN}.
 * {@code moodora.ingest.contact}: how providers can reach the operator (Wikimedia requires one).
 */
@ConfigurationProperties(prefix = "moodora.ingest")
public record IngestProperties(List<String> jobs, String contact) {
    public IngestProperties {
        jobs = jobs == null ? List.of() : jobs;
    }

    public String userAgent() {
        String who = contact == null || contact.isBlank() ? "self-hosted instance; operator contact not configured" : contact;
        return "MOODORA-ingest-bot/0.2 (" + who + ") java-http-client";
    }
}
