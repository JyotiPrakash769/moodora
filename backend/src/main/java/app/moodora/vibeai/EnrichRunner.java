package app.moodora.vibeai;

import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * At startup: gives new titles a rule-based profile (fast), then runs {@code moodora.enrich.jobs} on a
 * background thread so the API is usable meanwhile. Jobs: {@code embeddings}, {@code profiles:ai},
 * each with an optional {@code :limit=N}. Example:
 *
 * <pre>MOODORA_ENRICH_JOBS=embeddings,profiles:ai:limit=500 ./gradlew bootRun</pre>
 */
@Component
@Order(100) // after catalogue ingestion, so freshly imported titles are covered
public class EnrichRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(EnrichRunner.class);

    @ConfigurationProperties(prefix = "moodora.enrich")
    public record Props(List<String> jobs, boolean rulesOnStartup) {
        public Props {
            jobs = jobs == null ? List.of() : jobs.stream().map(String::strip).filter(s -> !s.isEmpty()).toList();
        }
    }

    private final Props props;
    private final EnrichService service;

    public EnrichRunner(Props props, EnrichService service) {
        this.props = props;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (props.rulesOnStartup()) service.ruleProfiles();
        if (props.jobs().isEmpty()) return;
        Thread.ofVirtual().name("vibeai-enrich").start(() -> {
            for (String job : props.jobs()) {
                try {
                    runJob(job);
                } catch (RuntimeException e) {
                    log.error("Enrichment job '{}' failed", job, e);
                }
            }
        });
    }

    void runJob(String job) {
        int limit = Integer.MAX_VALUE;
        String name = job;
        int at = job.indexOf(":limit=");
        if (at >= 0) {
            limit = Integer.parseInt(job.substring(at + 7));
            name = job.substring(0, at);
        }
        switch (name) {
            case "embeddings" -> service.embeddings(limit);
            case "profiles:ai" -> service.aiProfiles(limit);
            case "profiles:rules" -> service.ruleProfiles();
            default -> log.warn("Unknown enrichment job '{}'. Known: embeddings, profiles:ai, profiles:rules", job);
        }
    }
}
