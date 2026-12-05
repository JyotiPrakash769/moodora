package app.moodora;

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

/** Runs against the local Postgres from docker-compose (`docker compose up -d db`). */
@SpringBootTest
@AutoConfigureMockMvc
class CatalogApiTest {
    @Autowired MockMvc mvc;

    @Test
    void listsSeededCatalogue() throws Exception {
        mvc.perform(get("/api/v1/titles")).andExpect(status().isOk()).andExpect(jsonPath("$.total").value(13));
    }

    @Test
    void filtersByCountry() throws Exception {
        mvc.perform(get("/api/v1/titles").param("country", "kr"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items.length()").value(3));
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
    void rejectsBadInputWith400() throws Exception {
        mvc.perform(get("/api/v1/titles").param("size", "500")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/titles/search").param("q", "")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/ai/mood/interpret").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownTitleIs404() throws Exception {
        mvc.perform(get("/api/v1/titles/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
    }
}
