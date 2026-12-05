package app.moodora.ingest;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * TVmaze (CC BY-SA 4.0). Jobs:
 * <ul>
 *   <li>{@code tvmaze:index:from=0:to=400:minWeight=90} — walk the show index, keep well-followed shows</li>
 * </ul>
 * Limit is "at least 20 calls every 10 seconds"; we stay well under it.
 */
@Component
public class TvmazeAdapter implements MetadataAdapter {
    private static final String API = "https://api.tvmaze.com";
    /** Scripted series from these markets are catalogued as dramas (K-drama, C-drama, …). */
    private static final Set<String> DRAMA_MARKETS = Set.of("KR", "CN", "TW", "JP", "TH", "TR", "PH", "HK");

    private final PoliteHttp http;
    private final JsonMapper json = JsonMapper.builder().build();

    public TvmazeAdapter(IngestProperties props) {
        this.http = new PoliteHttp(props.userAgent(), 700);
    }

    @Override public String code() { return "tvmaze"; }

    @Override
    public void fetch(JobSpec job, Consumer<NormalizedTitle> sink) throws Exception {
        if (!job.kind().equals("index")) throw new IllegalArgumentException("Unknown TVmaze job: " + job.kind());
        int from = job.getInt("from", 0), to = job.getInt("to", 400), minWeight = job.getInt("minWeight", 90);
        for (int page = from; page <= to; page++) {
            String body = http.get(API + "/shows?page=" + page, "application/json");
            if (body == null) break; // past the last page
            for (JsonNode show : json.readTree(body)) {
                if (show.path("weight").asInt(0) >= minWeight) {
                    NormalizedTitle t = map(show);
                    if (t != null) sink.accept(t);
                }
            }
        }
    }

    /** Package-private for fixture tests. */
    static NormalizedTitle map(JsonNode s) {
        String name = text(s, "name");
        if (name == null) return null;
        String country = firstNonNull(
                text(s.path("network").path("country"), "code"),
                text(s.path("webChannel").path("country"), "code"));
        String language = Languages.codeFor(text(s, "language"));
        String type = text(s, "type");
        List<String> rawGenres = new ArrayList<>();
        s.path("genres").forEach(g -> rawGenres.add(g.asString()));
        if (type != null) rawGenres.add(type);

        String contentType = switch (type == null ? "" : type) {
            case "Animation" -> "ja".equals(language) || rawGenres.contains("Anime") ? "anime_series" : "animated_series";
            case "Documentary" -> "documentary";
            case "Scripted" -> country != null && DRAMA_MARKETS.contains(country) ? "drama" : "series";
            default -> null; // reality, talk shows, news, sports: outside MOODORA's scope
        };
        if (contentType == null) return null;

        LocalDate premiered = parseDate(text(s, "premiered"));
        // Explicit Integers: a mixed int/null ternary would unbox null and throw.
        Integer runtime = null;
        if (s.path("averageRuntime").isNumber()) runtime = s.path("averageRuntime").asInt();
        else if (s.path("runtime").isNumber()) runtime = s.path("runtime").asInt();
        String poster = firstNonNull(text(s.path("image"), "original"), text(s.path("image"), "medium"));
        String imdb = text(s.path("externals"), "imdb");

        return new NormalizedTitle(
                "tvmaze", String.valueOf(s.path("id").asLong()), text(s, "url"), contentType,
                name, null, List.of(), stripHtml(text(s, "summary")),
                premiered == null ? null : premiered.getYear(), premiered,
                country, language, null, runtime,
                GenreMapper.map(rawGenres), List.of(), poster,
                // TVmaze weight (0–100) skews high; scale so a well-followed show ranks with a well-known film.
                s.path("weight").asDouble(0) * 0.85,
                imdb == null ? Map.of() : Map.of("imdb", imdb));
    }

    static String stripHtml(String html) {
        if (html == null) return null;
        String t = html.replaceAll("<[^>]+>", "").replace("&amp;", "&").replace("&quot;", "\"")
                .replace("&#39;", "'").replace("&nbsp;", " ").strip();
        return t.isEmpty() ? null : t;
    }

    private static String text(JsonNode n, String field) {
        JsonNode v = n.path(field);
        return v.isString() && !v.asString().isBlank() ? v.asString() : null;
    }

    private static String firstNonNull(String a, String b) { return a != null ? a : b; }

    private static LocalDate parseDate(String s) {
        try { return s == null ? null : LocalDate.parse(s); } catch (Exception e) { return null; }
    }
}
