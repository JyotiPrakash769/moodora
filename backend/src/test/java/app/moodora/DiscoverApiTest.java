package app.moodora;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

/** Discover against the seed titles (works before and after imports). VibeAI may be offline: names still match. */
@SpringBootTest
@AutoConfigureMockMvc
class DiscoverApiTest {
    @Autowired MockMvc mvc;

    @Test
    void correctsAMisspelling() throws Exception {
        mvc.perform(get("/api/v1/discover").param("q", "intersteller"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.best.title.title").value("Interstellar"))
                .andExpect(jsonPath("$.best.match").value("spelling"))
                .andExpect(jsonPath("$.correction").value("Interstellar"));
    }

    @Test
    void findsATitleByAnotherNameAndScript() throws Exception {
        mvc.perform(get("/api/v1/discover").param("q", "kimi no na wa"))
                .andExpect(jsonPath("$.best.title.title").value("Your Name"))
                .andExpect(jsonPath("$.best.match").value("alias"));
        mvc.perform(get("/api/v1/discover").param("q", "기생충"))
                .andExpect(jsonPath("$.best.title.title").value("Parasite"));
    }

    @Test
    void readsTheYearWithoutRequiringIt() throws Exception {
        mvc.perform(get("/api/v1/discover").param("q", "parasite 2019"))
                .andExpect(jsonPath("$.best.title.title").value("Parasite"))
                .andExpect(jsonPath("$.understood.year").value(2019));
    }

    @Test
    void predictsFromTheStartOfAName() throws Exception {
        mvc.perform(get("/api/v1/discover/suggest").param("q", "interst"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title.title").value("Interstellar"))
                .andExpect(jsonPath("$[0].match").value("title"));
        // Punctuation and accents don't matter.
        mvc.perform(get("/api/v1/discover/suggest").param("q", "3 idiots!"))
                .andExpect(jsonPath("$[0].title.title").value("3 Idiots"));
    }

    @Test
    void rejectsBadInput() throws Exception {
        mvc.perform(get("/api/v1/discover").param("q", "")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/discover").param("q", "x").param("limit", "500")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/discover/suggest").param("q", "a".repeat(101))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/discover/suggest").param("q", "!!!")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }
}
