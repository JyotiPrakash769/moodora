package app.moodora.library;

import app.moodora.account.AuthUser;
import app.moodora.catalog.CatalogRepository;
import app.moodora.config.ApiExceptionHandler.NotFoundException;
import app.moodora.library.LibraryDtos.AddRequest;
import app.moodora.library.LibraryDtos.Item;
import app.moodora.library.LibraryDtos.ListInfo;
import app.moodora.library.LibraryDtos.ListName;
import app.moodora.library.LibraryDtos.ListView;
import app.moodora.library.LibraryDtos.Note;
import app.moodora.library.LibraryDtos.Rating;
import app.moodora.library.LibraryDtos.TitleState;
import app.moodora.library.LibraryDtos.WatchedItem;
import app.moodora.library.LibraryDtos.WatchedPage;
import app.moodora.library.LibraryRepository.ListRow;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * The personal library: lists ("Watchlist" plus any the person creates), watched marks, ratings and notes.
 * All of it lives on the server, so web and Android always show the same thing.
 */
@RestController
public class LibraryController {
    static final int MAX_LISTS = 50;
    private final LibraryRepository library;
    private final CatalogRepository catalog;

    public LibraryController(LibraryRepository library, CatalogRepository catalog) {
        this.library = library;
        this.catalog = catalog;
    }

    // ------------------------------------------------------------------ watchlist & lists

    /** The default list, or {@code ?list=<id>}. Includes every list for the switcher. */
    @GetMapping("/api/v1/watchlist")
    ListView watchlist(@AuthenticationPrincipal AuthUser user, @RequestParam(required = false) UUID list) {
        ListRow row = resolveList(user, list);
        var items = library.items(row.id());
        var ids = items.stream().map(LibraryRepository.ItemRow::titleId).toList();
        var titles = catalog.byIds(ids);
        var marks = library.marks(user.id(), ids);
        List<Item> out = items.stream().filter(i -> titles.containsKey(i.titleId())).map(i -> {
            var m = marks.get(i.titleId());
            return new Item(titles.get(i.titleId()), i.addedAt(), m != null && m.watched(),
                    m == null ? null : m.rating(), m == null ? null : m.note());
        }).toList();
        return new ListView(row.info(), lists(user), out);
    }

    @PostMapping("/api/v1/watchlist")
    @Transactional
    TitleState add(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody AddRequest req) {
        long title = titleId(req.titleId());
        library.add(resolveList(user, req.listId()).id(), title);
        return state(user, title);
    }

    /** Removes a title from the default list, or from {@code ?list=<id>}. */
    @DeleteMapping("/api/v1/watchlist/{titleId}")
    @Transactional
    TitleState remove(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId,
                      @RequestParam(required = false) UUID list) {
        long title = titleId(titleId);
        library.remove(resolveList(user, list).id(), title);
        return state(user, title);
    }

    @GetMapping("/api/v1/watchlist/lists")
    List<ListInfo> lists(@AuthenticationPrincipal AuthUser user) {
        return library.lists(user.id()).stream().map(ListRow::info).toList();
    }

    @PostMapping("/api/v1/watchlist/lists")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    ListInfo createList(@AuthenticationPrincipal AuthUser user, @Valid @RequestBody ListName req) {
        if (library.countLists(user.id()) >= MAX_LISTS) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT, "You can have up to " + MAX_LISTS + " lists.");
        }
        try {
            return library.list(user.id(), library.createList(user.id(), req.name())).orElseThrow().info();
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a list with that name.");
        }
    }

    @PatchMapping("/api/v1/watchlist/lists/{id}")
    ListInfo renameList(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id, @Valid @RequestBody ListName req) {
        ListRow row = resolveList(user, id);
        try {
            library.renameList(row.id(), req.name());
        } catch (DuplicateKeyException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "You already have a list with that name.");
        }
        return library.list(user.id(), id).orElseThrow().info();
    }

    @DeleteMapping("/api/v1/watchlist/lists/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteList(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        ListRow row = resolveList(user, id);
        if (row.info().isDefault()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "The main watchlist can't be deleted.");
        library.deleteList(row.id());
    }

    // ------------------------------------------------------------------ per-title state

    @GetMapping("/api/v1/library/titles/{titleId}")
    TitleState title(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId) {
        return state(user, titleId(titleId));
    }

    @PutMapping("/api/v1/library/titles/{titleId}/watched")
    @Transactional
    TitleState watched(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId) {
        long t = titleId(titleId);
        library.markWatched(user.id(), t);
        return state(user, t);
    }

    @DeleteMapping("/api/v1/library/titles/{titleId}/watched")
    @Transactional
    TitleState unwatched(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId) {
        long t = titleId(titleId);
        library.unmarkWatched(user.id(), t);
        return state(user, t);
    }

    /** Rating a title marks it watched. */
    @PutMapping("/api/v1/library/titles/{titleId}/rating")
    @Transactional
    TitleState rate(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId, @Valid @RequestBody Rating req) {
        long t = titleId(titleId);
        library.rate(user.id(), t, req.rating());
        return state(user, t);
    }

    @DeleteMapping("/api/v1/library/titles/{titleId}/rating")
    @Transactional
    TitleState unrate(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId) {
        long t = titleId(titleId);
        library.clearRating(user.id(), t);
        return state(user, t);
    }

    @PutMapping("/api/v1/library/titles/{titleId}/note")
    @Transactional
    TitleState note(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId, @Valid @RequestBody Note req) {
        long t = titleId(titleId);
        library.setNote(user.id(), t, req.note().strip());
        return state(user, t);
    }

    @DeleteMapping("/api/v1/library/titles/{titleId}/note")
    @Transactional
    TitleState clearNote(@AuthenticationPrincipal AuthUser user, @PathVariable UUID titleId) {
        long t = titleId(titleId);
        library.clearNote(user.id(), t);
        return state(user, t);
    }

    @GetMapping("/api/v1/library/watched")
    WatchedPage watchedTitles(@AuthenticationPrincipal AuthUser user,
                              @RequestParam(defaultValue = "1") @Min(1) @Max(10000) int page,
                              @RequestParam(defaultValue = "30") @Min(1) @Max(100) int size) {
        var rows = library.watched(user.id(), size, (page - 1) * size);
        var titles = catalog.byIds(rows.stream().map(LibraryRepository.WatchedRow::titleId).toList());
        var items = rows.stream().filter(r -> titles.containsKey(r.titleId()))
                .map(r -> new WatchedItem(titles.get(r.titleId()), r.watchedAt(), r.rating())).toList();
        return new WatchedPage(items, page, size, library.countWatched(user.id()));
    }

    // ------------------------------------------------------------------ helpers

    private ListRow resolveList(AuthUser user, UUID list) {
        if (list == null) return library.defaultList(user.id());
        return library.list(user.id(), list).orElseThrow(() -> new NotFoundException("No such list"));
    }

    private long titleId(UUID publicId) {
        return catalog.internalId(publicId).orElseThrow(() -> new NotFoundException("No title with id " + publicId));
    }

    private TitleState state(AuthUser user, long titleId) {
        var s = library.state(user.id(), titleId);
        UUID defaultList = library.defaultList(user.id()).info().id();
        return new TitleState(s.lists().contains(defaultList), s.lists(), s.watchedAt() != null, s.watchedAt(),
                s.rating(), s.note());
    }
}
