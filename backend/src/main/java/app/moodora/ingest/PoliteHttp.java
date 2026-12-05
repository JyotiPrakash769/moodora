package app.moodora.ingest;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.zip.GZIPInputStream;

/**
 * HTTP client that respects provider limits: a minimum gap between calls, honest
 * User-Agent, gzip, and back-off on 429/503. One instance per provider.
 */
public class PoliteHttp {
    private final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();
    private final String userAgent;
    private final long minGapMillis;
    private long lastCall;

    public PoliteHttp(String userAgent, long minGapMillis) {
        this.userAgent = userAgent;
        this.minGapMillis = minGapMillis;
    }

    /** Returns the body, or null on 404. Throws after repeated throttling or server errors. */
    public synchronized String get(String url, String accept) throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 5; attempt++) {
            long wait = lastCall + minGapMillis - System.currentTimeMillis();
            if (wait > 0) Thread.sleep(wait);
            lastCall = System.currentTimeMillis();

            var req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(90))
                    .header("User-Agent", userAgent)
                    .header("Accept", accept)
                    .header("Accept-Encoding", "gzip")
                    .GET().build();
            HttpResponse<InputStream> res = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
            int s = res.statusCode();
            if (s == 404) { res.body().close(); return null; }
            if (s == 429 || s == 503 || s == 502) {
                res.body().close();
                long retryAfter = res.headers().firstValueAsLong("Retry-After").orElse(0L);
                Thread.sleep(Math.max(retryAfter * 1000, 2000L << attempt));
                continue;
            }
            InputStream in = res.headers().firstValue("Content-Encoding").filter("gzip"::equalsIgnoreCase).isPresent()
                    ? new GZIPInputStream(res.body()) : res.body();
            String body;
            try (in) { body = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
            if (s >= 400) throw new IOException("HTTP " + s + " from " + URI.create(url).getHost() + ": " + abbreviate(body));
            return body;
        }
        throw new IOException("Gave up after repeated throttling: " + URI.create(url).getHost());
    }

    private static String abbreviate(String s) {
        return s.length() > 300 ? s.substring(0, 300) + "…" : s;
    }
}
