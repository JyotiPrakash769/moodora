package app.moodora.ingest;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Runs {@code moodora.ingest.jobs} at startup. Deliberately not an HTTP endpoint: until
 * accounts and roles exist (Phase 3) nothing on the public API may trigger imports.
 *
 * <pre>./gradlew bootRun --args="--spring.main.web-application-type=none --moodora.ingest.jobs=wikidata:films:country=IN"</pre>
 */
@Component
public class IngestRunner implements ApplicationRunner {
    private final IngestProperties props;
    private final IngestService service;

    public IngestRunner(IngestProperties props, IngestService service) {
        this.props = props;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        props.jobs().forEach(service::run);
    }
}
