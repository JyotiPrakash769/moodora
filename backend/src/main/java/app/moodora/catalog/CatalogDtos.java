package app.moodora.catalog;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Wire format shared by the website and the Android app. Field names are part of the API contract. */
public final class CatalogDtos {
    private CatalogDtos() {}

    public record TitleSummary(
            UUID id,
            String type,
            String title,
            String originalTitle,
            Integer year,
            String country,
            String language,
            List<String> genres,
            Integer runtimeMinutes,
            Integer episodeCount,
            String posterUrl,
            String endingTone) {}

    public record EmotionalProfile(
            Map<String, Integer> scores,
            String endingTone,
            boolean verified,
            String method,
            String taxonomyVersion) {}

    public record TitleDetail(
            TitleSummary summary,
            String synopsis,
            List<String> aliases,
            String backdropUrl,
            EmotionalProfile emotionalProfile,
            String source,
            String sourceLicence) {}

    public record Page<T>(List<T> items, int page, int size, long total) {}

    public record Genre(String slug, String name) {}
}
