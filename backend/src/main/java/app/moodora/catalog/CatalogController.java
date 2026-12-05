package app.moodora.catalog;

import app.moodora.catalog.CatalogDtos.Facets;
import app.moodora.catalog.CatalogDtos.Genre;
import app.moodora.catalog.CatalogDtos.Page;
import app.moodora.catalog.CatalogDtos.TitleDetail;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.config.ApiExceptionHandler.NotFoundException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class CatalogController {
    private final CatalogRepository repo;

    public CatalogController(CatalogRepository repo) {
        this.repo = repo;
    }

    @GetMapping("/titles")
    Page<TitleSummary> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) @Pattern(regexp = "[A-Za-z]{2}") String country,
            @RequestParam(required = false) @Pattern(regexp = "[a-z]{2,3}") String language,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) @Min(1880) @Max(2100) Integer yearFrom,
            @RequestParam(required = false) @Min(1880) @Max(2100) Integer yearTo,
            @RequestParam(defaultValue = "popular") @Pattern(regexp = "popular|newest|oldest") String sort,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var filter = new CatalogRepository.Filter(blank(type), blank(country), blank(language), blank(genre), yearFrom, yearTo);
        var order = CatalogRepository.Sort.valueOf(sort.toUpperCase(Locale.ROOT));
        return new Page<>(repo.list(filter, order, size, page * size), page, size, repo.count(filter));
    }

    @GetMapping("/titles/search")
    List<TitleSummary> search(
            @RequestParam @Size(min = 1, max = 200) String q,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int limit) {
        return repo.search(q.strip(), limit);
    }

    @GetMapping("/titles/{id}")
    TitleDetail detail(@PathVariable UUID id) {
        var row = repo.findByPublicId(id).orElseThrow(() -> new NotFoundException("Title not found"));
        long tid = row.internalId();
        return new TitleDetail(row.summary(), row.synopsis(), repo.aliases(tid), row.backdropUrl(), row.episodeMinutes(),
                repo.people(tid), repo.emotionalProfile(tid).orElse(null), repo.sources(tid));
    }

    @GetMapping("/genres")
    List<Genre> genres() {
        return repo.genres();
    }

    @GetMapping("/facets")
    Facets facets() {
        return repo.facets();
    }

    private static String blank(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
