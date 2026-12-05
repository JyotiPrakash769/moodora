package app.moodora.library;

import app.moodora.catalog.CatalogDtos.TitleSummary;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class LibraryDtos {
    private LibraryDtos() {}

    public record ListInfo(UUID id, String name, boolean isDefault, int count) {}

    public record Item(TitleSummary title, Instant addedAt, boolean watched, Integer rating, String note) {}

    public record ListView(ListInfo list, List<ListInfo> lists, List<Item> items) {}

    /** Where a title sits in the person's library. {@code rating} is 1–10; clients show it as half-stars. */
    public record TitleState(boolean inWatchlist, List<UUID> lists, boolean watched, Instant watchedAt, Integer rating, String note) {}

    public record WatchedItem(TitleSummary title, Instant watchedAt, Integer rating) {}

    public record WatchedPage(List<WatchedItem> items, int page, int size, long total) {}

    public record AddRequest(@NotNull UUID titleId, UUID listId) {}

    public record ListName(@NotBlank @Size(max = 60) String name) {}

    public record Rating(@NotNull @Min(1) @Max(10) Integer rating) {}

    public record Note(@NotBlank @Size(max = 2000) String note) {}
}
