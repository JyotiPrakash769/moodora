package app.moodora.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProductionGuardTest {
    private static MoodoraProperties props(List<String> origins, boolean limits) {
        return new MoodoraProperties(new MoodoraProperties.Cors(origins), new MoodoraProperties.AiService("http://ai:8000"),
                new MoodoraProperties.RateLimit(limits, 10, 20));
    }

    @Test
    void acceptsSafeSettings() {
        assertTrue(ProductionGuard.problems(props(List.of("https://moodora.pages.dev"), true), "x9F2kq7Lm3Pz8Rw1Tb").isEmpty());
    }

    @Test
    void rejectsDevelopmentSettings() {
        List<String> p = ProductionGuard.problems(props(List.of("http://localhost:5173", "*"), false), "moodora");
        assertEquals(4, p.size(), p.toString());
    }
}
