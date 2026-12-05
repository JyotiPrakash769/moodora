package app.moodora.catalog;

import app.moodora.catalog.CatalogDtos.Genre;
import app.moodora.catalog.CatalogDtos.Page;
import app.moodora.catalog.CatalogDtos.TitleDetail;
import app.moodora.catalog.CatalogDtos.TitleSummary;
import app.moodora.config.ApiExceptionHandler.NotFoundException;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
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
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String genre,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        var filter = new CatalogRepository.Filter(type, country, language, genre);
        return new Page<>(repo.list(filter, size, page * size), page, size, repo.count(filter));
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
        return new TitleDetail(row.summary(), row.synopsis(), repo.aliases(row.internalId()), row.backdropUrl(),
                repo.emotionalProfile(row.internalId()).orElse(null), row.source(), row.sourceLicence());
    }

    @GetMapping("/genres")
    List<Genre> genres() {
        return repo.genres();
    }
}
