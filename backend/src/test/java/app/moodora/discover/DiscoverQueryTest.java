package app.moodora.discover;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DiscoverQueryTest {

    @Test
    void readsYearAndKindAndKeepsTheRest() {
        var q = DiscoverQuery.parse("  Titanic   1997 movie ");
        assertThat(q.raw()).isEqualTo("Titanic 1997 movie");
        assertThat(q.year()).isEqualTo(1997);
        assertThat(q.types()).contains("movie");
        assertThat(q.stripped()).isEqualTo("titanic");
        assertThat(q.words()).containsExactly("titanic");
    }

    @Test
    void aTitleThatIsOnlyAYearStaysSearchable() {
        var q = DiscoverQuery.parse("1917");
        assertThat(q.year()).isEqualTo(1917);
        assertThat(q.stripped()).isEqualTo("1917");
    }

    @Test
    void readsKDramaAsOneKind() {
        var q = DiscoverQuery.parse("hospital k-drama");
        assertThat(q.types()).containsExactly("drama");
        assertThat(q.stripped()).isEqualTo("hospital");
    }

    @Test
    void descriptionsDropCommonWordsAndKeepOtherScripts() {
        var q = DiscoverQuery.parse("the one where a man is stranded on mars");
        assertThat(q.descriptive()).isTrue();
        assertThat(q.words()).containsExactly("man", "stranded", "mars");
        assertThat(DiscoverQuery.parse("기생충").words()).containsExactly("기생충");
        assertThat(DiscoverQuery.parse("inter").descriptive()).isFalse();
    }
}
