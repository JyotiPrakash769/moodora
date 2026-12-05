package app.moodora.account;

import static org.assertj.core.api.Assertions.assertThat;

import app.moodora.config.MoodoraProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class RateLimitFilterTest {
    private final RateLimitFilter filter = new RateLimitFilter(new MoodoraProperties.RateLimit(true, 3, 5));

    private int call(String method, String path, String ip) throws Exception {
        var req = new MockHttpServletRequest(method, path);
        req.setRemoteAddr(ip);
        var res = new MockHttpServletResponse();
        filter.doFilter(req, res, new MockFilterChain());
        return res.getStatus();
    }

    @Test
    void limitsSignInAttemptsPerAddress() throws Exception {
        for (int i = 0; i < 3; i++) assertThat(call("POST", "/api/v1/auth/login", "203.0.113.7")).isEqualTo(200);
        assertThat(call("POST", "/api/v1/auth/login", "203.0.113.7")).isEqualTo(429);
        assertThat(call("POST", "/api/v1/auth/login", "203.0.113.8")).isEqualTo(200); // another client is unaffected
    }

    @Test
    void limitsAiButNotBrowsing() throws Exception {
        for (int i = 0; i < 5; i++) assertThat(call("POST", "/api/v1/ai/mood/interpret", "198.51.100.1")).isEqualTo(200);
        assertThat(call("POST", "/api/v1/ai/mood/interpret", "198.51.100.1")).isEqualTo(429);
        for (int i = 0; i < 50; i++) assertThat(call("GET", "/api/v1/titles", "198.51.100.1")).isEqualTo(200);
    }
}
