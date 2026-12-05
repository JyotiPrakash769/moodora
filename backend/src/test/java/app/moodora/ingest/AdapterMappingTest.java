package app.moodora.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AdapterMappingTest {
    private final JsonMapper json = JsonMapper.builder().build();

    private String fixture(String name) throws Exception {
        return Files.readString(Path.of("src/test/resources/fixtures", name));
    }

    @Test
    void tvmazeKoreanScriptedShowBecomesDrama() throws Exception {
        var t = TvmazeAdapter.map(json.readTree(fixture("tvmaze-show.json")));
        assertThat(t.contentType()).isEqualTo("drama");
        assertThat(t.country()).isEqualTo("KR");
        assertThat(t.language()).isEqualTo("ko");
        assertThat(t.year()).isEqualTo(2019);
        assertThat(t.episodeMinutes()).isEqualTo(80);
        assertThat(t.genres()).containsExactly("drama", "comedy", "romance");
        assertThat(t.synopsis()).isEqualTo("An accident carries a South Korean heiress across the border & into a new life.");
        assertThat(t.posterUrl()).contains("original_untouched");
    }

    @Test
    void tvmazeShowWithoutAnyRuntimeStillMaps() throws Exception {
        var node = json.readTree(fixture("tvmaze-show.json").replace("\"averageRuntime\":80", "\"averageRuntime\":null"));
        var t = TvmazeAdapter.map(node);
        assertThat(t).isNotNull();
        assertThat(t.episodeMinutes()).isNull();
    }

    @Test
    void tvmazeSkipsOutOfScopeFormats() throws Exception {
        var node = json.readTree(fixture("tvmaze-show.json").replace("\"Scripted\"", "\"Talk Show\""));
        assertThat(TvmazeAdapter.map(node)).isNull();
    }

    @Test
    void wikidataAnimeFilmKeepsNativeTitle() throws Exception {
        var t = WikidataAdapter.map(json.readTree(fixture("wikidata-row.json")), "JP");
        assertThat(t.externalId()).isEqualTo("Q24564738");
        assertThat(t.contentType()).isEqualTo("anime_film");
        assertThat(t.originalTitle()).isEqualTo("君の名は。");
        assertThat(t.internationalTitle()).isEqualTo("Your Name");
        assertThat(t.runtimeMinutes()).isEqualTo(106);
        assertThat(t.genres()).contains("animation", "anime", "romance", "fantasy");
        assertThat(t.people()).extracting(NormalizedTitle.Credit::role).containsExactly("director", "cast", "cast");
        assertThat(t.posterUrl()).isNull();
    }

    @Test
    void wikidataQueryRejectsInjection() {
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> WikidataAdapter.rankQuery(JobSpec.parse("wikidata:films:country=IN\" } DROP"), "Q668"))
                .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> WikidataAdapter.detailsQuery(List.of(java.util.Map.entry("Q1 } DROP", 5))))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(WikidataAdapter.rankQuery(JobSpec.parse("wikidata:films:country=US:class=film"), "Q30"))
                .contains("VALUES ?cls { wd:Q11424 }").doesNotContain("Q202866");
    }

    @Test
    void genreMapperHandlesProviderVocabulary() {
        assertThat(GenreMapper.map(List.of("romantic comedy film", "Science-Fiction", "anti-war film", "masala")))
                .containsExactly("romance", "comedy", "sci-fi", "war");
        assertThat(GenreMapper.map(List.of("software"))).isEmpty(); // "war" must be a whole word
        assertThat(GenreMapper.map(List.of("musical film"))).containsExactly("musical");
        assertThat(GenreMapper.map(List.of("Music"))).containsExactly("music");
    }

    @Test
    void languageNamesIncludeRegionalIndia() {
        assertThat(Languages.codeFor("Odia")).isEqualTo("or");
        assertThat(Languages.codeFor("Malayalam")).isEqualTo("ml");
        assertThat(Languages.codeFor("Korean")).isEqualTo("ko");
    }

    @Test
    void wikidataCreditsCoProductionsToTheirLeadMarket() throws Exception {
        String coProduction = fixture("wikidata-row.json")
                .replace("\"value\":\"JP\"", "\"value\":\"US|DE|IN\"")
                .replace("\"value\":\"ja|en\"", "\"value\":\"en|de|ru\"");
        assertThat(WikidataAdapter.map(json.readTree(coProduction), "IN")).isNull();
        var asUs = WikidataAdapter.map(json.readTree(coProduction), "US");
        assertThat(asUs.country()).isEqualTo("US");
        assertThat(asUs.language()).isEqualTo("en");
    }

    @Test
    void wikidataPrefersLocalLanguageOutsideAnglophoneMarkets() throws Exception {
        String lagaanLike = fixture("wikidata-row.json")
                .replace("\"value\":\"JP\"", "\"value\":\"IN\"")
                .replace("\"value\":\"ja|en\"", "\"value\":\"en|hi\"");
        assertThat(WikidataAdapter.map(json.readTree(lagaanLike), "IN").language()).isEqualTo("hi");
    }
}
