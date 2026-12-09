package app.moodora.discover;

import app.moodora.discover.DiscoverService.Discovery;
import app.moodora.discover.DiscoverService.Hit;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Discover: search that works out which title was meant. Public, like the rest of the catalogue. */
@RestController
@RequestMapping("/api/v1/discover")
public class DiscoverController {
    private final DiscoverService discover;

    DiscoverController(DiscoverService discover) {
        this.discover = discover;
    }

    @GetMapping
    Discovery search(@RequestParam @Size(min = 1, max = 200) String q,
                     @RequestParam(defaultValue = "24") @Min(1) @Max(50) int limit) {
        return discover.discover(q, limit);
    }

    @GetMapping("/suggest")
    List<Hit> suggest(@RequestParam @Size(min = 1, max = 100) String q,
                      @RequestParam(defaultValue = "8") @Min(1) @Max(12) int limit) {
        return discover.suggest(q, limit);
    }
}
