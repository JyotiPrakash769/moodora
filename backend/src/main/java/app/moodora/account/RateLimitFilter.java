package app.moodora.account;

import app.moodora.config.MoodoraProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Fixed one-minute windows per client IP (spec §17: rate-limit AI endpoints; also slows password guessing).
 * In-memory is enough for a single self-hosted instance.
 */
public class RateLimitFilter extends OncePerRequestFilter {
    private record Window(long minute, AtomicInteger count) {}

    private final MoodoraProperties.RateLimit limits;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public RateLimitFilter(MoodoraProperties.RateLimit limits) {
        this.limits = limits;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String path = req.getRequestURI();
        int limit;
        String group;
        if ("POST".equals(req.getMethod()) && (path.equals("/api/v1/auth/login") || path.equals("/api/v1/auth/register"))) {
            group = "auth"; limit = limits.authPerMinute();
        } else if (path.startsWith("/api/v1/ai/") && "POST".equals(req.getMethod())) {
            // Only the model-backed calls are limited; reading history or similar titles is cheap.
            group = "ai"; limit = limits.aiPerMinute();
        } else {
            chain.doFilter(req, res);
            return;
        }
        if (limits.enabled() && !allow(group + "|" + req.getRemoteAddr(), limit)) {
            res.setStatus(429);
            res.setHeader("Retry-After", String.valueOf(60 - (System.currentTimeMillis() / 1000) % 60));
            res.setContentType("application/problem+json");
            res.getWriter().write("{\"title\":\"Too Many Requests\",\"status\":429,"
                    + "\"detail\":\"Too many requests. Please wait a minute and try again.\"}");
            return;
        }
        chain.doFilter(req, res);
    }

    boolean allow(String key, int limit) {
        long minute = System.currentTimeMillis() / 60_000;
        if (windows.size() > 50_000) windows.values().removeIf(w -> w.minute() < minute);
        Window w = windows.compute(key, (k, old) -> old == null || old.minute() != minute
                ? new Window(minute, new AtomicInteger()) : old);
        return w.count().incrementAndGet() <= limit;
    }
}
