package app.moodora.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PostersTest {
    @Test
    void tvmazeOriginalsHaveACardSizedRendition() {
        assertThat(Posters.thumb("https://static.tvmaze.com/uploads/images/original_untouched/6/15276.jpg"))
                .isEqualTo("https://static.tvmaze.com/uploads/images/medium_portrait/6/15276.jpg");
        assertThat(Posters.thumb("https://example.org/poster.jpg")).isEqualTo("https://example.org/poster.jpg");
        assertThat(Posters.thumb(null)).isNull();
    }
}
