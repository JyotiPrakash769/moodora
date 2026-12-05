package app.moodora.ingest;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * One title as a provider describes it, already mapped to MOODORA's vocabulary.
 * Every adapter produces these; nothing downstream knows which provider it came from
 * except through {@link #provider()} (spec §13: providers must be replaceable).
 */
public record NormalizedTitle(
        String provider,
        String externalId,
        String url,
        String contentType,
        String originalTitle,
        String internationalTitle,
        List<String> aliases,
        String synopsis,
        Integer year,
        LocalDate releaseDate,
        String country,
        String language,
        Integer runtimeMinutes,
        Integer episodeMinutes,
        List<String> genres,
        List<Credit> people,
        String posterUrl,
        double popularity,
        Map<String, String> crossIds) {

    public record Credit(String name, String role, Integer billing) {}

    public boolean isSeries() {
        return contentType.endsWith("series") || contentType.equals("drama");
    }
}
