package app.moodora;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Accounts, library and privacy against the docker-compose Postgres. Every test rolls back. */
@SpringBootTest(properties = "moodora.rate-limit.enabled=false")
@AutoConfigureMockMvc
@Transactional
class AccountApiTest {
    @Autowired MockMvc mvc;

    private String register(String username) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"correct horse battery\",\"client\":\"web\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.username").value(username))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.token");
    }

    private static MockHttpServletRequestBuilder as(String token, MockHttpServletRequestBuilder req) {
        return req.header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON);
    }

    private String titleId(String country) throws Exception {
        String body = mvc.perform(get("/api/v1/titles").param("country", country).param("size", "1"))
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.items[0].id");
    }

    @Test
    void signInSignOutAndRevocation() throws Exception {
        String first = register("test_mira");
        mvc.perform(as(first, get("/api/v1/users/me"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("test_mira"));

        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"test_mira\",\"password\":\"wrong password\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"nobody_here\",\"password\":\"whatever123\"}"))
                .andExpect(status().isUnauthorized());
        // Usernames are case-insensitive.
        String second = JsonPath.read(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"TEST_Mira\",\"password\":\"correct horse battery\",\"client\":\"android\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(), "$.token");

        mvc.perform(as(second, get("/api/v1/users/me/sessions"))).andExpect(jsonPath("$.length()").value(2));
        mvc.perform(as(first, post("/api/v1/auth/logout"))).andExpect(status().isNoContent());
        mvc.perform(as(first, get("/api/v1/users/me"))).andExpect(status().isUnauthorized());
        mvc.perform(as(second, get("/api/v1/users/me"))).andExpect(status().isOk());

        mvc.perform(as(second, patch("/api/v1/users/me")).content("{\"displayName\":\"Mira\"}"))
                .andExpect(jsonPath("$.displayName").value("Mira"));
        mvc.perform(as(second, post("/api/v1/auth/logout").param("everywhere", "true"))).andExpect(status().isNoContent());
        mvc.perform(as(second, get("/api/v1/users/me"))).andExpect(status().isUnauthorized());
    }

    @Test
    void personalEndpointsNeedATokenButBrowsingDoesNot() throws Exception {
        mvc.perform(get("/api/v1/watchlist")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Sign in to continue."));
        mvc.perform(get("/api/v1/users/me").header("Authorization", "Bearer not-a-real-token")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/titles").header("Authorization", "Bearer not-a-real-token")).andExpect(status().isOk());
    }

    @Test
    void rejectsWeakOrMalformedSignUps() throws Exception {
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"test_ok\",\"password\":\"short\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"no spaces!\",\"password\":\"long enough pass\"}")).andExpect(status().isBadRequest());
    }

    @Test
    void libraryListsRatingsAndNotes() throws Exception {
        String token = register("test_arjun");
        String parasite = titleId("KR");
        mvc.perform(as(token, post("/api/v1/watchlist")).content("{\"titleId\":\"" + parasite + "\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.inWatchlist").value(true));
        mvc.perform(as(token, get("/api/v1/watchlist")))
                .andExpect(jsonPath("$.list.name").value("Watchlist"))
                .andExpect(jsonPath("$.list.count").value(1))
                .andExpect(jsonPath("$.items[0].title.id").value(parasite));

        String weekend = JsonPath.read(mvc.perform(as(token, post("/api/v1/watchlist/lists")).content("{\"name\":\"Weekend\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(as(token, post("/api/v1/watchlist")).content("{\"titleId\":\"" + parasite + "\",\"listId\":\"" + weekend + "\"}"))
                .andExpect(jsonPath("$.lists.length()").value(2));

        mvc.perform(as(token, put("/api/v1/library/titles/" + parasite + "/rating")).content("{\"rating\":9}"))
                .andExpect(jsonPath("$.rating").value(9)).andExpect(jsonPath("$.watched").value(true));
        mvc.perform(as(token, put("/api/v1/library/titles/" + parasite + "/rating")).content("{\"rating\":11}"))
                .andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/api/v1/library/titles/" + parasite + "/note")).content("{\"note\":\"Watch with Dad\"}"))
                .andExpect(jsonPath("$.note").value("Watch with Dad"));
        mvc.perform(as(token, get("/api/v1/watchlist").param("list", weekend)))
                .andExpect(jsonPath("$.items[0].rating").value(9))
                .andExpect(jsonPath("$.items[0].note").value("Watch with Dad"));
        mvc.perform(as(token, get("/api/v1/library/watched"))).andExpect(jsonPath("$.total").value(1));

        // Un-watching drops the rating; removing from the main list keeps it on the other one.
        mvc.perform(as(token, delete("/api/v1/library/titles/" + parasite + "/watched")))
                .andExpect(jsonPath("$.watched").value(false)).andExpect(jsonPath("$.rating").doesNotExist());
        mvc.perform(as(token, delete("/api/v1/watchlist/" + parasite)))
                .andExpect(jsonPath("$.inWatchlist").value(false)).andExpect(jsonPath("$.lists.length()").value(1));

        mvc.perform(as(token, get("/api/v1/watchlist")).param("list", "00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
        String main = JsonPath.read(mvc.perform(as(token, get("/api/v1/watchlist"))).andReturn().getResponse().getContentAsString(), "$.list.id");
        mvc.perform(as(token, delete("/api/v1/watchlist/lists/" + main))).andExpect(status().isBadRequest());
        mvc.perform(as(token, delete("/api/v1/watchlist/lists/" + weekend))).andExpect(status().isNoContent());
    }

    @Test
    void oneAccountCannotReachAnothersLists() throws Exception {
        String a = register("test_alice");
        String b = register("test_bob");
        String aList = JsonPath.read(mvc.perform(as(a, post("/api/v1/watchlist/lists")).content("{\"name\":\"Private\"}"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        mvc.perform(as(b, get("/api/v1/watchlist").param("list", aList))).andExpect(status().isNotFound());
        mvc.perform(as(b, delete("/api/v1/watchlist/lists/" + aList))).andExpect(status().isNotFound());
        mvc.perform(as(a, get("/api/v1/watchlist/lists"))).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void preferencesDriveForYouAndCanTurnItOff() throws Exception {
        String token = register("test_odia_fan");
        String prefs = """
                {"personalisationEnabled":true,"saveMoodHistory":false,"preferredLanguages":["or"],
                 "favouriteCountries":["in"],"favouriteGenres":[],"endingPreference":"happy","region":"in","reducedMotion":false}""";
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content(prefs))
                .andExpect(jsonPath("$.favouriteCountries[0]").value("IN"))
                .andExpect(jsonPath("$.region").value("IN"));
        mvc.perform(as(token, get("/api/v1/users/me/for-you").param("size", "10")))
                .andExpect(jsonPath("$.personalised").value(true))
                .andExpect(jsonPath("$.because", hasItem("Odia")))
                .andExpect(jsonPath("$.items[*].country", everyItem(org.hamcrest.Matchers.is("IN"))));

        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content(prefs.replace("\"endingPreference\":\"happy\"",
                "\"endingPreference\":\"meh\""))).andExpect(status().isBadRequest());
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content(prefs.replace("\"personalisationEnabled\":true",
                "\"personalisationEnabled\":false")));
        mvc.perform(as(token, get("/api/v1/users/me/for-you")))
                .andExpect(jsonPath("$.personalised").value(false)).andExpect(jsonPath("$.items.length()").value(0));
    }

    @Test
    void aChosenLanguageLeadsOverAPopularGenre() throws Exception {
        String token = register("test_malayalam");
        mvc.perform(as(token, put("/api/v1/users/me/preferences")).content("""
                {"personalisationEnabled":true,"saveMoodHistory":false,"preferredLanguages":["ml"],
                 "favouriteCountries":[],"favouriteGenres":["romance"],"endingPreference":null,"region":null,"reducedMotion":false}"""));
        mvc.perform(as(token, get("/api/v1/users/me/for-you").param("size", "5")))
                .andExpect(jsonPath("$.items[*].language", everyItem(org.hamcrest.Matchers.is("ml"))));
    }

    @Test
    void forYouSkipsWhatIsAlreadySaved() throws Exception {
        String token = register("test_saver");
        String kr = titleId("KR");
        mvc.perform(as(token, post("/api/v1/watchlist")).content("{\"titleId\":\"" + kr + "\"}"));
        mvc.perform(as(token, get("/api/v1/users/me/for-you").param("size", "50")))
                .andExpect(jsonPath("$.items[*].id", not(hasItem(kr))));
    }

    @Test
    void exportThenEraseEverything() throws Exception {
        String token = register("test_leaving");
        String title = titleId("JP");
        mvc.perform(as(token, put("/api/v1/library/titles/" + title + "/rating")).content("{\"rating\":8}"));
        mvc.perform(as(token, post("/api/v1/watchlist")).content("{\"titleId\":\"" + title + "\"}"));

        mvc.perform(as(token, get("/api/v1/users/me/export"))).andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("moodora-test_leaving")))
                .andExpect(jsonPath("$.account.username").value("test_leaving"))
                .andExpect(jsonPath("$.ratings[0].value").value("8"))
                .andExpect(jsonPath("$.lists[0].items[0].titleId").value(title))
                .andExpect(jsonPath("$.signedInDevices.length()").value(1));

        mvc.perform(as(token, delete("/api/v1/users/me")).content("{\"password\":\"not my password\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(as(token, delete("/api/v1/users/me")).content("{\"password\":\"correct horse battery\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(as(token, get("/api/v1/users/me"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"test_leaving\",\"password\":\"correct horse battery\"}")).andExpect(status().isUnauthorized());
    }

    @Test
    void changingPasswordSignsOutOtherDevices() throws Exception {
        String phone = register("test_rotator");
        String laptop = JsonPath.read(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"test_rotator\",\"password\":\"correct horse battery\"}"))
                .andReturn().getResponse().getContentAsString(), "$.token");
        mvc.perform(as(laptop, post("/api/v1/users/me/password"))
                .content("{\"currentPassword\":\"correct horse battery\",\"newPassword\":\"a brand new phrase\"}"))
                .andExpect(status().isNoContent());
        mvc.perform(as(laptop, get("/api/v1/users/me"))).andExpect(status().isOk());
        mvc.perform(as(phone, get("/api/v1/users/me"))).andExpect(status().isUnauthorized());
    }

    /** The conflict is the last request here: the failed insert aborts this test's database transaction. */
    @Test
    void usernamesAreUniqueIgnoringCase() throws Exception {
        register("test_taken");
        mvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"Test_Taken\",\"password\":\"long enough pass\"}"))
                .andExpect(status().isConflict());
    }
}
