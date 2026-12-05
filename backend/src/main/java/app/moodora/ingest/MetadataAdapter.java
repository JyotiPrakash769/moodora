package app.moodora.ingest;

import java.util.function.Consumer;

/** A metadata provider. Adding a provider means adding one of these and a data_sources row. */
public interface MetadataAdapter {
    /** Matches data_sources.code. */
    String code();

    /**
     * Runs a provider-specific job (e.g. "films:country=IN:limit=150") and streams results,
     * so large imports never sit in memory.
     */
    void fetch(JobSpec job, Consumer<NormalizedTitle> sink) throws Exception;
}
