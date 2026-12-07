package app.moodora;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.moodora.vibeai.VibeAiClient;
import app.moodora.vibeai.VibeAiClient.Interpretation;
import com.jayway.jsonpath.JsonPath;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;

/**
 * Recommendation against the real catalogue, with the Python service stubbed: the interpretation is fixed per
 * test, so these check retrieval, filtering, ranking, privacy and feedback — not the language model.
 */
@SpringBootTest(properties = "moodora.rate-limit.enabled=false")
@AutoConfigureMockMvc
@Transactional
class VibeAiApiTest {
    @Autowired MockMvc mvc;
    @Autowired JdbcClient jdbc;
    @MockitoBean VibeAiClient ai;

    private static Interpretation wants(String desired, String type, List<String> genres, List<String> countries,
                                        String ending, List<String> avoid) {
        return new Interpretation(null, desired, type, genres, countries, List.of(), null, ending, avoid, false, null, "llm");
    }

    private ResultActions recommend(String token) throws Exception {
        var req = post("/api/v1/ai/recommend").contentType(MediaType.APPLICATION_JSON).content("{\"text\":\"anything\",\"size\":12}");
        return mvc.perform(token == null ? req : req.header("Authorization", "Bearer " + token));
    }

    private String register(String username) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"correct horse battery\",\"client\":\"web\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void hopefulRomanceWithoutHeaviness() throws Exception {
        when(ai.interpret(anyString())).thenReturn(wants("hopeful", "movie", List.of("romantic"), List.of(), "happy", List.of("depressing")));
        String body = recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(12))
                .andExpect(jsonPath("$.items[*].title.type", everyItem(org.hamcrest.Matchers.oneOf("movie", "anime_film", "animated_film"))))
                .andExpect(jsonPath("$.items[*].feel", everyItem(not(hasItem("emotionally heavy")))))
                .andExpect(jsonPath("$.items[0].explanationSource").value("template"))
                .andExpect(jsonPath("$.sessionId").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        List<List<String>> genres = JsonPath.read(body, "$.items[0:6].title.genres");
        assertThat(genres).allSatisfy(g -> assertThat(g).contains("romance"));
        List<String> explanations = JsonPath.read(body, "$.items[*].explanation");
        assertThat(explanations).allSatisfy(e -> assertThat(e).contains("suits wanting to feel hopeful"));
    }

    @Test
    void askedForCountryAndFormatAreHardLimits() throws Exception {
        when(ai.interpret(anyString())).thenReturn(wants("comforted", "drama", List.of(), List.of("KR"), "any", List.of()));
        recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(12))
                .andExpect(jsonPath("$.items[*].title.country", everyItem(org.hamcrest.Matchers.is("KR"))))
                .andExpect(jsonPath("$.items[*].title.type", everyItem(org.hamcrest.Matchers.is("drama"))));
    }

    @Test
    void avoidedGenresAndContradictingEndingsAreLeftOut() throws Exception {
        // Parasite is a South Korean film whose (verified) ending is tragic: wrong for a happy-ending request.
        when(ai.interpret(anyString())).thenReturn(wants("thrilled", "movie", List.of(), List.of("KR"), "happy", List.of("horror")));
        recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].title.title", not(hasItem("Parasite"))))
                .andExpect(jsonPath("$.items[*].title.genres", everyItem(not(hasItem("horror")))));
    }

    @Test
    void impossibleLimitsAreLoosenedAndSaidSo() throws Exception {
        // No titles come from Antarctica: rather than an empty screen, results come from elsewhere, with a note.
        when(ai.interpret(anyString())).thenReturn(wants("comforted", "movie", List.of(), List.of("AQ"), "any", List.of()));
        recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(12))
                .andExpect(jsonPath("$.note").value("Nothing from there matched yet, so these come from elsewhere."));
    }

    @Test
    void clarificationComesBackWithoutResults() throws Exception {
        when(ai.interpret(anyString())).thenReturn(new Interpretation(null, null, "any", List.of(), List.of(), List.of(), null,
                "any", List.of(), false, "How would you like to feel by the end?", "rules"));
        recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.interpretation.clarification").value("How would you like to feel by the end?"))
                .andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void modelNotesFollowAsASecondStep() throws Exception {
        when(ai.interpret(anyString())).thenReturn(wants("amused", "any", List.of("comedy"), List.of(), "any", List.of()));
        String body = recommend(null).andExpect(jsonPath("$.items[0].explanationSource").value("template"))
                .andExpect(jsonPath("$.want").value("to feel amused; comedy"))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$.items[0:6].title.id");
        when(ai.explain(anyString(), anyList())).thenAnswer(inv -> {
            List<VibeAiClient.TitleFacts> facts = inv.getArgument(1);
            assertThat(facts).hasSizeLessThanOrEqualTo(4).allSatisfy(f -> assertThat(f.synopsis()).isNotBlank());
            return Map.of(facts.getFirst().id(), "Breezy and good-humoured, an easy evening's company.");
        });
        String req = "{\"want\":\"to feel amused; comedy\",\"titleIds\":[\"" + String.join("\",\"", ids) + "\"]}";
        String notes = mvc.perform(post("/api/v1/ai/explain").contentType(MediaType.APPLICATION_JSON).content(req))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        Map<String, String> explanations = JsonPath.read(notes, "$.explanations");
        assertThat(explanations).hasSize(1).containsValue("Breezy and good-humoured, an easy evening's company.");
        assertThat(ids).contains(explanations.keySet().iterator().next());
    }

    @Test
    void voiceBecomesTextAndUnusableAudioIsExplained() throws Exception {
        byte[] wav = new byte[4_000];
        when(ai.transcribe(any())).thenReturn(new VibeAiClient.Transcript("something hopeful", "whisper-base"));
        mvc.perform(post("/api/v1/ai/transcribe").contentType("audio/wav").content(wav))
                .andExpect(status().isOk()).andExpect(jsonPath("$.text").value("something hopeful"));

        when(ai.transcribe(any())).thenThrow(new VibeAiClient.UnusableAudio("I couldn't hear anything"));
        mvc.perform(post("/api/v1/ai/transcribe").contentType("audio/wav").content(wav))
                .andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.detail").value("I couldn't hear anything"));

        mvc.perform(post("/api/v1/ai/transcribe").contentType("audio/wav").content(new byte[2_000_001]))
                .andExpect(status().isContentTooLarge());
        mvc.perform(post("/api/v1/ai/transcribe").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType());
    }

    private List<Long> internalIds(String body, String path) {
        List<String> ids = JsonPath.read(body, path);
        return ids.stream().map(id -> jdbc.sql("SELECT id FROM titles WHERE public_id = CAST(:p AS uuid)").param("p", id)
                .query(Long.class).single()).toList();
    }

    @Test
    void timeAwarePicksFitTheTimeAvailable() throws Exception {
        var m = wants("amused", "movie", List.of("comedy"), List.of(), "any", List.of());
        when(ai.interpret(anyString())).thenReturn(new Interpretation(null, m.desiredMood(), "movie", m.genres(), List.of(), List.of(),
                null, "any", List.of(), false, null, "llm", 90, false));
        String body = recommend(null).andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value(org.hamcrest.Matchers.containsString("90 minutes")))
                .andReturn().getResponse().getContentAsString();
        var ids = internalIds(body, "$.items[*].title.id");
        assertThat(ids).isNotEmpty();
        List<Integer> runtimes = jdbc.sql("SELECT COALESCE(runtime_minutes, episode_minutes, 0) FROM titles WHERE id = ANY(CAST(:ids AS BIGINT[]))")
                .param("ids", ids.toArray(Long[]::new)).query(Integer.class).list();
        assertThat(runtimes).allSatisfy(r -> assertThat(r).isLessThanOrEqualTo(100));
    }

    @Test
    void hiddenGemsAreLesserKnownWithinTheirSource() throws Exception {
        var m = wants("hopeful", "any", List.of(), List.of(), "any", List.of());
        when(ai.interpret(anyString())).thenReturn(new Interpretation(null, "hopeful", "any", List.of(), List.of(), List.of(),
                null, "any", List.of(), false, null, "llm", null, true));
        String body = recommend(null).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var ids = internalIds(body, "$.items[*].title.id");
        assertThat(ids).isNotEmpty();
        List<Double> pct = jdbc.sql("SELECT pct FROM title_popularity WHERE id = ANY(CAST(:ids AS BIGINT[]))")
                .param("ids", ids.toArray(Long[]::new)).query(Double.class).list();
        assertThat(pct).allSatisfy(p -> assertThat(p).isBetween(0.08, 0.6));

        String gems = mvc.perform(get("/api/v1/ai/hidden-gems?size=10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.personalised").value(false))
                .andExpect(jsonPath("$.items.length()").value(10)).andReturn().getResponse().getContentAsString();
        List<String> countries = JsonPath.read(gems, "$.items[*].title.country");
        assertThat(countries.stream().collect(java.util.stream.Collectors.groupingBy(c -> String.valueOf(c), java.util.stream.Collectors.counting())).values())
                .allSatisfy(n -> assertThat(n).isLessThanOrEqualTo(2));
        assertThat(jdbc.sql("SELECT pct FROM title_popularity WHERE id = ANY(CAST(:ids AS BIGINT[]))")
                .param("ids", internalIds(gems, "$.items[*].title.id").toArray(Long[]::new)).query(Double.class).list())
                .allSatisfy(p -> assertThat(p).isBetween(0.08, 0.6));
    }

    @Test
    void feelsLikeFollowsWhatThePersonEnjoyed() throws Exception {
        String token = register("test_feels");
        mvc.perform(get("/api/v1/ai/feels-like").header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/ai/feels-like")).andExpect(status().isUnauthorized());

        String coco = jdbc.sql("SELECT public_id::text FROM titles WHERE id = 6").query(String.class).single();
        mvc.perform(as(token, post("/api/v1/ai/feedback")).content("{\"titleId\":\"" + coco + "\",\"signal\":\"like\"}"))
                .andExpect(status().isNoContent());
        String body = mvc.perform(get("/api/v1/ai/feels-like?size=6").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.basedOn.title").value("Coco"))
                .andReturn().getResponse().getContentAsString();
        List<String> ids = JsonPath.read(body, "$.items[*].title.id");
        assertThat(ids).isNotEmpty().doesNotContain(coco);

        // With personalisation off, nothing is drawn from that history.
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content("""
                {"personalisationEnabled":false,"saveMoodHistory":false,"preferredLanguages":[],"favouriteCountries":[],
                 "favouriteGenres":[],"endingPreference":null,"region":null,"reducedMotion":false}"""))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/ai/feels-like").header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
    }

    @Test
    void offlineServiceIs503() throws Exception {
        when(ai.interpret(anyString())).thenThrow(new ResourceAccessException("connection refused"));
        recommend(null).andExpect(status().isServiceUnavailable());
    }

    @Test
    void feedbackShapesLaterRecommendationsOnlyWhenPersonalised() throws Exception {
        when(ai.interpret(anyString())).thenReturn(wants("amused", "any", List.of("comedy"), List.of(), "any", List.of()));
        String token = register("test_vibe");
        String first = JsonPath.read(recommend(token).andExpect(jsonPath("$.personalised").value(true))
                .andReturn().getResponse().getContentAsString(), "$.items[0].title.id");

        String feedback = "{\"titleId\":\"" + first + "\",\"signal\":\"not_my_mood\"}";
        // Signed out, feedback is accepted and dropped.
        mvc.perform(post("/api/v1/ai/feedback").contentType(MediaType.APPLICATION_JSON).content(feedback)).andExpect(status().isNoContent());
        recommend(null).andExpect(jsonPath("$.items[0].title.id").value(first));

        mvc.perform(as(token, post("/api/v1/ai/feedback")).content(feedback)).andExpect(status().isNoContent());
        recommend(token).andExpect(jsonPath("$.items[*].title.id", not(hasItem(first))));

        // Undo brings it back; clearing recommendation history forgets reactions too.
        mvc.perform(as(token, post("/api/v1/ai/feedback")).content(feedback.replace("}", ",\"undo\":true}"))).andExpect(status().isNoContent());
        recommend(token).andExpect(jsonPath("$.items[*].title.id", hasItem(first)));
        mvc.perform(as(token, post("/api/v1/ai/feedback")).content(feedback)).andExpect(status().isNoContent());
        mvc.perform(as(token, delete("/api/v1/users/me/recommendation-history"))).andExpect(status().is2xxSuccessful());
        recommend(token).andExpect(jsonPath("$.items[*].title.id", hasItem(first)));

        mvc.perform(post("/api/v1/ai/feedback").contentType(MediaType.APPLICATION_JSON)
                .content("{\"titleId\":\"" + first + "\",\"signal\":\"hate\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void moodHistoryIsKeptOnlyWhenChosen() throws Exception {
        when(ai.interpret(anyString())).thenReturn(wants("hopeful", "any", List.of(), List.of(), "any", List.of()));
        String token = register("test_diary");
        recommend(token).andExpect(jsonPath("$.sessionId").doesNotExist());
        mvc.perform(as(token, get("/api/v1/ai/history"))).andExpect(jsonPath("$.length()").value(0));
        assertThat(jdbc.sql("SELECT count(*) FROM recommendation_sessions").query(Long.class).single())
                .as("nothing about the request is stored without opting in").isZero();

        String prefs = mvc.perform(as(token, get("/api/v1/users/me/preferences"))).andReturn().getResponse().getContentAsString();
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content(prefs.replace("\"saveMoodHistory\":false", "\"saveMoodHistory\":true")))
                .andExpect(status().isOk());
        String session = JsonPath.read(recommend(token).andReturn().getResponse().getContentAsString(), "$.sessionId");
        mvc.perform(as(token, get("/api/v1/ai/history")))
                .andExpect(jsonPath("$[0].id").value(session))
                .andExpect(jsonPath("$[0].text").value("anything"));
        mvc.perform(get("/api/v1/ai/history")).andExpect(status().isUnauthorized());

        String other = register("test_snoop");
        mvc.perform(as(other, delete("/api/v1/ai/history/" + session))).andExpect(status().isNotFound());
        mvc.perform(as(token, delete("/api/v1/ai/history/" + session))).andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/v1/ai/history"))).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void similarFeelingSkipsTheTitleItself() throws Exception {
        String body = mvc.perform(get("/api/v1/titles/search").param("q", "Spirited Away")).andReturn().getResponse().getContentAsString();
        String id = JsonPath.read(body, "$[0].id");
        mvc.perform(get("/api/v1/ai/similar/" + id).param("size", "8")).andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(8))
                .andExpect(jsonPath("$.items[*].title.id", not(hasItem(id))));
        mvc.perform(get("/api/v1/ai/similar/00000000-0000-0000-0000-000000000000")).andExpect(status().isNotFound());
    }
    private ResultActions couple(String token, String body) throws Exception {
        var req = post("/api/v1/ai/couple").contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(token == null ? req : req.header("Authorization", "Bearer " + token));
    }

    @Test
    void coupleModeFindsPicksForBothAndKeepsNothing() throws Exception {
        when(ai.interpret("a cosy night in")).thenReturn(wants("cosy", "any", List.of(), List.of(), "any", List.of()));
        when(ai.interpret("something to laugh at, no horror")).thenReturn(wants("amused", "any", List.of(), List.of(), "any", List.of("horror")));
        String token = register("test_couple");
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content("""
                {"personalisationEnabled":true,"saveMoodHistory":true,"preferredLanguages":[],"favouriteCountries":[],
                 "favouriteGenres":[],"endingPreference":null,"region":null,"reducedMotion":false}"""))
                .andExpect(status().isOk());

        String body = couple(token, """
                {"first":{"name":"Ana","text":"a cosy night in"},"second":{"name":"Ben","text":"something to laugh at, no horror"},"size":8}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.personalised").value(true))
                .andExpect(jsonPath("$.items.length()").value(8))
                .andExpect(jsonPath("$.items[0].suits").value("both"))
                .andExpect(jsonPath("$.items[0].explanation").value(org.hamcrest.Matchers.containsString("Ana wanting to feel cosy")))
                .andExpect(jsonPath("$.want").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Ana"))))
                .andReturn().getResponse().getContentAsString();
        var ids = internalIds(body, "$.items[*].title.id");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM title_genres tg JOIN genres g ON g.id = tg.genre_id
                WHERE g.slug = 'horror' AND tg.title_id = ANY(CAST(:ids AS BIGINT[]))""")
                .param("ids", ids.toArray(Long[]::new)).query(Long.class).single()).isZero();
        // The partner's words are never kept, even with mood history on.
        assertThat(jdbc.sql("SELECT count(*) FROM recommendation_sessions s JOIN users u ON u.id = s.user_id WHERE u.username = 'test_couple'")
                .query(Long.class).single()).isZero();

        when(ai.interpret("hmm")).thenReturn(new Interpretation(null, null, "any", List.of(), List.of(), List.of(), null, "any",
                List.of(), false, "What kind of evening are you after?", "llm"));
        couple(null, """
                {"first":{"text":"a cosy night in"},"second":{"text":"hmm"}}""")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.clarificationFor").value("second"))
                .andExpect(jsonPath("$.items.length()").value(0));
        couple(null, """
                {"first":{"name":"<b>x</b>","text":"a cosy night in"},"second":{"text":"hmm"}}""").andExpect(status().isBadRequest());
        couple(null, """
                {"first":{"text":"a cosy night in"}}""").andExpect(status().isBadRequest());
    }

    @Test
    void learningCanBeSeenAndStartedAfresh() throws Exception {
        String token = register("test_learning");
        mvc.perform(get("/api/v1/users/me/taste")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/users/me/taste").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.titles").value(0)).andExpect(jsonPath("$.stage").value("Nothing yet"));

        List<String> ids = jdbc.sql("""
                SELECT t.public_id::text FROM titles t JOIN title_emotional_profiles p ON p.title_id = t.id
                ORDER BY p.warmth + p.humour - p.heaviness DESC, t.id LIMIT 4""").query(String.class).list();
        for (String id : ids.subList(0, 3)) {
            mvc.perform(as(token, put("/api/v1/library/titles/" + id + "/rating")).content("{\"rating\":10}")).andExpect(status().is2xxSuccessful());
        }
        mvc.perform(as(token, post("/api/v1/ai/feedback")).content("{\"titleId\":\"" + ids.get(3) + "\",\"signal\":\"like\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me/taste").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.personalisation").value(true))
                .andExpect(jsonPath("$.titles").value(4))
                .andExpect(jsonPath("$.enjoys").isNotEmpty());

        mvc.perform(as(token, delete("/api/v1/users/me/taste"))).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/users/me/taste").header("Authorization", "Bearer " + token)).andExpect(status().isOk())
                .andExpect(jsonPath("$.titles").value(0)).andExpect(jsonPath("$.since").isNotEmpty());
        // Starting fresh keeps the person's own records.
        assertThat(jdbc.sql("SELECT count(*) FROM user_ratings r JOIN users u ON u.id = r.user_id WHERE u.username = 'test_learning'")
                .query(Long.class).single()).isEqualTo(3);
    }
}
