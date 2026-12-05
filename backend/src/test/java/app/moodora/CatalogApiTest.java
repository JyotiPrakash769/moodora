package app.moodora;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/** Runs against the local Postgres from docker-compose (`docker compose up -d db`). Works before and after imports. */
@SpringBootTest
@AutoConfigureMockMvc
class CatalogApiTest {
    @Autowired MockMvc mvc;

    @Test
    void listsCatalogue() throws Exception {
        mvc.perform(get("/api/v1/titles")).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(greaterThanOrEqualTo(13)));
    }

    @Test
    void filtersByCountryLanguageAndYear() throws Exception {
        mvc.perform(get("/api/v1/titles").param("country", "kr").param("size", "100"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[*].title", hasItem("Parasite")));
        mvc.perform(get("/api/v1/titles").param("language", "hi").param("yearFrom", "2009").param("yearTo", "2009"))
                .andExpect(jsonPath("$.items[*].title", hasItem("3 Idiots")));
    }

    @Test
    void searchesAliasesAndNativeScriptAndTypos() throws Exception {
        mvc.perform(get("/api/v1/titles/search").param("q", "kimi no na"))
                .andExpect(jsonPath("$[0].title").value("Your Name"));
        mvc.perform(get("/api/v1/titles/search").param("q", "기생충"))
                .andExpect(jsonPath("$[0].title").value("Parasite"));
        mvc.perform(get("/api/v1/titles/search").param("q", "intersteller"))
                .andExpect(jsonPath("$[0].title").value("Interstellar"));
    }

    @Test
    void facetsAndSourcesAreExposed() throws Exception {
        mvc.perform(get("/api/v1/facets")).andExpect(status().isOk())
                .andExpect(jsonPath("$.countries[*].code", hasItem("IN")))
                .andExpect(jsonPath("$.languages[*].code", hasItem("ko")));
    }

    @Test
    void rejectsBadInputWith400() throws Exception {
        mvc.perform(get("/api/v1/titles").param("size", "500")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/titles").param("sort", "random")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/titles").param("country", "India")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/titles/search").param("q", "")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ai/mood/interpret").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownTitleIs404() throws Exception {
        mvc.perform(get("/api/v1/titles/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
    }
}
