package app.moodora.ingest;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class IngestService {
    private static final Logger log = LoggerFactory.getLogger(IngestService.class);

    public record RunResult(String job, int fetched, int created, int merged, int updated, int failed, String error) {}

    private final Map<String, MetadataAdapter> adapters;
    private final CatalogWriter writer;
    private final JdbcClient jdbc;

    public IngestService(List<MetadataAdapter> adapters, CatalogWriter writer, JdbcClient jdbc) {
        this.adapters = adapters.stream().collect(Collectors.toMap(MetadataAdapter::code, Function.identity()));
        this.writer = writer;
        this.jdbc = jdbc;
    }

    public RunResult run(String rawJob) {
        JobSpec job = JobSpec.parse(rawJob);
        MetadataAdapter adapter = adapters.get(job.provider());
        if (adapter == null) throw new IllegalArgumentException("No adapter for provider '" + job.provider() + "'");

        long runId = jdbc.sql("INSERT INTO ingestion_runs (provider, job) VALUES (:p, :j) RETURNING id")
                .param("p", job.provider()).param("j", job.raw()).query(Long.class).single();
        var fetched = new AtomicInteger();
        var created = new AtomicInteger();
        var merged = new AtomicInteger();
        var updated = new AtomicInteger();
        var failed = new AtomicInteger();
        String error = null;
        try {
            adapter.fetch(job, t -> {
                fetched.incrementAndGet();
                try {
                    switch (writer.write(t)) {
                        case CREATED -> created.incrementAndGet();
                        case MERGED -> merged.incrementAndGet();
                        case UPDATED -> updated.incrementAndGet();
                    }
                } catch (RuntimeException e) {
                    failed.incrementAndGet();
                    log.warn("Could not write {} {} ({}): {}", t.provider(), t.externalId(), t.originalTitle(), e.getMessage());
                }
            });
        } catch (Exception e) {
            error = e.getClass().getSimpleName() + ": " + e.getMessage();
            log.error("Job {} stopped early: {}", job.raw(), error, e);
        }
        jdbc.sql("""
                UPDATE ingestion_runs SET finished_at = now(), fetched = :f, created = :c, merged = :m, failed = :x, error = :e
                WHERE id = :id""")
                .param("f", fetched.get()).param("c", created.get()).param("m", merged.get() + updated.get())
                .param("x", failed.get()).param("e", error).param("id", runId).update();
        var result = new RunResult(job.raw(), fetched.get(), created.get(), merged.get(), updated.get(), failed.get(), error);
        log.info("Ingest {}", result);
        return result;
    }
}
