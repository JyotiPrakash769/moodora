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
            /** Only present when the supplying provider's terms allow display. Full size: for detail pages. */
            String posterUrl,
            String endingTone,
            /** The same artwork at card size (about 210 px wide) where the provider offers one; for rows and grids. */
            String posterThumbUrl) {}

    public record EmotionalProfile(
            Map<String, Integer> scores,
            String endingTone,
            boolean verified,
            String method,
            String taxonomyVersion) {}

    /** Where a title's data came from; clients must show these (attribution, spec §13). */
    public record Source(String name, String licence, String url, String attribution) {}

    public record Credit(String name, String role) {}

    public record TitleDetail(
            TitleSummary summary,
            String synopsis,
            List<String> aliases,
            String backdropUrl,
            Integer episodeMinutes,
            List<Credit> people,
            EmotionalProfile emotionalProfile,
            List<Source> sources) {}

    public record Page<T>(List<T> items, int page, int size, long total) {}

    public record Genre(String slug, String name) {}

    public record Facet(String code, String name, long count) {}

    public record Facets(List<Facet> types, List<Facet> countries, List<Facet> languages, List<Facet> genres,
                         Integer minYear, Integer maxYear) {}
}
