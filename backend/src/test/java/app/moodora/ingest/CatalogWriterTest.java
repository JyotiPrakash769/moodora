package app.moodora.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

/** Runs against the docker-compose Postgres; every test rolls back. */
@SpringBootTest
@Transactional
class CatalogWriterTest {
    @Autowired CatalogWriter writer;
    @Autowired JdbcClient jdbc;

    private static NormalizedTitle title(String provider, String id, String original, String intl, Integer year,
                                         String type, String synopsis, String poster) {
        return new NormalizedTitle(provider, id, "https://example.test/" + id, type, original, intl, List.of(), synopsis,
                year, null, "JP", "ja", 106, null, List.of("romance"),
                List.of(new NormalizedTitle.Credit("Test Director", "director", null)), poster, 50, Map.of());
    }

    @Test
    void mergesAcrossProvidersWithoutOverwriting() {
        writer.write(title("tvmaze", "999100", "試験の映画", null, 2016, "anime_film", "Curated first.", null));
        long before = count();
        var outcome = writer.write(title("wikidata", "Q-test-1", "Shiken no Eiga", "試験の映画", 2017, "anime_film", "Later text.", null));
        assertThat(outcome).isEqualTo(CatalogWriter.Outcome.MERGED);
        assertThat(count()).isEqualTo(before);
        // The earlier synopsis survives; provenance lists both providers.
        assertThat(jdbc.sql("SELECT synopsis FROM titles WHERE original_title = '試験の映画'").query(String.class).single())
                .isEqualTo("Curated first.");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM external_ids x JOIN titles t ON t.id = x.title_id WHERE t.original_title = '試験の映画'""")
                .query(Long.class).single()).isEqualTo(2);
    }

    @Test
    void neverGivesOneTitleTwoIdsFromTheSameProvider() {
        writer.write(title("wikidata", "Q-test-3", "Same Name", null, 2010, "movie", null, null));
        // A different Wikidata item with the same name is a different film (remake, namesake), not a duplicate.
        assertThat(writer.write(title("wikidata", "Q-test-4", "Same Name", null, 2010, "movie", null, null)))
                .isEqualTo(CatalogWriter.Outcome.CREATED);
    }

    @Test
    void sameNameDifferentFormatOrDecadeIsNotMerged() {
        long before = count();
        assertThat(writer.write(title("wikidata", "Q-test-2", "Coco", null, 1975, "movie", null, null)))
                .isEqualTo(CatalogWriter.Outcome.CREATED);
        assertThat(writer.write(title("tvmaze", "999001", "Coco", null, 2017, "series", null, null)))
                .isEqualTo(CatalogWriter.Outcome.CREATED);
        assertThat(count()).isEqualTo(before + 2);
    }

    @Test
    void reimportUpdatesInPlaceAndRecordsPosterSource() {
        writer.write(title("tvmaze", "999002", "Test Show", null, 2020, "series", null, null));
        var outcome = writer.write(title("tvmaze", "999002", "Test Show", null, 2020, "series", "Now with a summary.",
                "https://static.tvmaze.com/x.jpg"));
        assertThat(outcome).isEqualTo(CatalogWriter.Outcome.UPDATED);
        var row = jdbc.sql("SELECT synopsis, poster_source FROM titles WHERE original_title = 'Test Show'")
                .query((rs, n) -> rs.getString(1) + "|" + rs.getString(2)).single();
        assertThat(row).isEqualTo("Now with a summary.|tvmaze");
    }

    private long count() {
        return jdbc.sql("SELECT count(*) FROM titles").query(Long.class).single();
    }
}
