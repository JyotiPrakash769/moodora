package app.moodora.system;

import java.time.Instant;
import java.util.Map;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Lightweight endpoint the clients call to confirm they can reach the backend. */
@RestController
public class MetaController {
    @GetMapping("/api/v1/meta")
    Map<String, Object> meta() {
        return Map.of(
                "name", "MOODORA",
                "tagline", "Every mood has a story.",
                "apiVersion", "v1",
                "serverTime", Instant.now().toString());
    }
}
