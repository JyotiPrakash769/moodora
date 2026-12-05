package app.moodora.ingest;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Wikidata (CC0). Films by country of origin or original language, most-linked first —
 * sitelink count is a culture-neutral popularity signal that doesn't favour Hollywood.
 * Jobs:
 * <ul>
 *   <li>{@code wikidata:films:country=IN:limit=150}</li>
 *   <li>{@code wikidata:films:lang=or:limit=60} — e.g. Odia-language cinema</li>
 *   <li>{@code wikidata:films:country=US:class=film:limit=400:minSitelinks=45} — for the largest markets, rank
 *       plain films only; a year filter (:from/:to) is supported but slow there</li>
 * </ul>
 * Posters are not imported: Commons files carry individual licences.
 */
@Component
public class WikidataAdapter implements MetadataAdapter {
    private static final String ENDPOINT = "https://query.wikidata.org/sparql?format=json&query=";
    private static final Pattern ISO2 = Pattern.compile("[A-Z]{2}");
    private static final Pattern LANG = Pattern.compile("[a-z]{2,3}");
    private static final Pattern QID = Pattern.compile("Q[0-9]+");
    private static final int DETAIL_BATCH = 50;

    private final PoliteHttp http;
    private final JsonMapper json = JsonMapper.builder().build();

    public WikidataAdapter(IngestProperties props) {
        this.http = new PoliteHttp(props.userAgent(), 2000);
    }

    @Override public String code() { return "wikidata"; }

    @Override
    public void fetch(JobSpec job, Consumer<NormalizedTitle> sink) throws Exception {
        if (!job.kind().equals("films")) throw new IllegalArgumentException("Unknown Wikidata job: " + job.kind());
        // Two small queries instead of one large one: ranking a big market and fetching every film's
        // labels, cast and genres in the same query is what exceeds the service's 60-second limit.
        Map<String, Integer> ranked = new LinkedHashMap<>();
        for (JsonNode row : select(rankQuery(job, countryItem(job)))) {
            String uri = row.path("item").path("value").asString();
            ranked.put(uri.substring(uri.lastIndexOf('/') + 1), row.path("sitelinks").path("value").asInt(0));
        }
        List<Map.Entry<String, Integer>> items = new ArrayList<>(ranked.entrySet());
        for (int i = 0; i < items.size(); i += DETAIL_BATCH) {
            for (JsonNode row : select(detailsQuery(items.subList(i, Math.min(i + DETAIL_BATCH, items.size()))))) {
                NormalizedTitle t = map(row, job.params().get("country"));
                if (t != null) sink.accept(t);
            }
        }
    }

    private JsonNode select(String sparql) throws Exception {
        String body;
        try {
            body = http.get(ENDPOINT + URLEncoder.encode(sparql, StandardCharsets.UTF_8), "application/sparql-results+json");
        } catch (java.io.IOException e) {
            if (e.getMessage() != null && e.getMessage().contains("HTTP 504")) {
                throw new java.io.IOException(e.getMessage() + " — the ranking query was too broad; for very large markets"
                        + " use :class=film and drop :from/:to, or raise :minSitelinks", e);
            }
            throw e;
        }
        return body == null ? json.createArrayNode() : json.readTree(body).path("results").path("bindings");
    }

    /**
     * Resolves an ISO country code to its Wikidata item in a tiny query first. Referencing the item
     * directly keeps the ranking query plan simple, which matters for the largest markets.
     */
    private String countryItem(JobSpec job) throws Exception {
        String country = job.params().get("country");
        if (country == null) return null;
        if (!ISO2.matcher(country).matches()) throw new IllegalArgumentException("country must be ISO alpha-2");
        for (JsonNode row : select("SELECT ?c WHERE { ?c wdt:P297 \"" + country + "\" } LIMIT 1")) {
            String uri = row.path("c").path("value").asString();
            return uri.substring(uri.lastIndexOf('/') + 1);
        }
        throw new IllegalArgumentException("Wikidata has no country with ISO code " + country);
    }

    /** Step 1: the most-linked films in scope — item ids and sitelink counts only. */
    static String rankQuery(JobSpec job, String countryQid) {
        String country = job.params().get("country");
        String lang = job.params().get("lang");
        int limit = Math.min(job.getInt("limit", 150), 500);
        int minLinks = job.getInt("minSitelinks", 5);
        String scope;
        if (country != null) {
            if (!ISO2.matcher(country).matches()) throw new IllegalArgumentException("country must be ISO alpha-2");
            if (countryQid == null || !QID.matcher(countryQid).matches()) throw new IllegalArgumentException("unresolved country");
            scope = "?item wdt:P495 wd:" + countryQid + " .";
        } else if (lang != null) {
            if (!LANG.matcher(lang).matches()) throw new IllegalArgumentException("lang must be ISO 639-1/3");
            scope = "?item wdt:P364 ?l0 . ?l0 wdt:P218 \"" + lang + "\" .";
        } else {
            throw new IllegalArgumentException("films job needs country= or lang=");
        }
        if (job.params().containsKey("from") || job.params().containsKey("to")) {
            int from = job.getInt("from", 1880), to = job.getInt("to", 2100); // getInt rejects non-numbers
            scope += " ?item wdt:P577 ?d0 . FILTER(YEAR(?d0) >= " + from + " && YEAR(?d0) <= " + to + ")";
        }
        // Q11424 film, Q24869 feature film, Q202866 animated film, Q20650540 anime film, Q93204 documentary film.
        // class=film checks one class only, which the query planner handles far faster for the largest markets.
        String classes = switch (job.params().getOrDefault("class", "all")) {
            case "film" -> "wd:Q11424";
            case "all" -> "wd:Q11424 wd:Q24869 wd:Q202866 wd:Q20650540 wd:Q93204";
            default -> throw new IllegalArgumentException("class must be film or all");
        };
        return """
            SELECT DISTINCT ?item ?sitelinks WHERE {
              VALUES ?cls { %s }
              ?item wdt:P31 ?cls .
              %s
              ?item wikibase:sitelinks ?sitelinks .
              FILTER(?sitelinks >= %d)
            } ORDER BY DESC(?sitelinks) LIMIT %d
            """.formatted(classes, scope, minLinks, limit);
    }

    /** Step 2: titles, dates, languages, genres and credits for a batch of ranked items. */
    static String detailsQuery(List<Map.Entry<String, Integer>> items) {
        StringBuilder values = new StringBuilder();
        for (var e : items) {
            if (!QID.matcher(e.getKey()).matches()) throw new IllegalArgumentException("bad item id " + e.getKey());
            values.append("(wd:").append(e.getKey()).append(' ').append(e.getValue()).append(") ");
        }
        return """
            SELECT ?item ?sitelinks (SAMPLE(?ot) AS ?origTitle) (SAMPLE(?en) AS ?enLabel) (MIN(?d) AS ?date)
                   (SAMPLE(?dur) AS ?duration)
                   (GROUP_CONCAT(DISTINCT ?lc; separator="|") AS ?langs) (GROUP_CONCAT(DISTINCT ?cc; separator="|") AS ?countries) (SAMPLE(?imdbId) AS ?imdb)
                   (GROUP_CONCAT(DISTINCT ?genreEn; separator="|") AS ?genres)
                   (GROUP_CONCAT(DISTINCT ?dirName; separator="|") AS ?directors)
                   (GROUP_CONCAT(DISTINCT ?castName; separator="|") AS ?cast)
            WHERE {
              VALUES (?item ?sitelinks) { %s}
              OPTIONAL { ?item wdt:P1476 ?ot }
              OPTIONAL { ?item rdfs:label ?en FILTER(LANG(?en) = "en") }
              OPTIONAL { ?item wdt:P577 ?d }
              OPTIONAL { ?item wdt:P2047 ?dur }
              OPTIONAL { ?item wdt:P364 ?l . ?l wdt:P218 ?lc }
              OPTIONAL { ?item wdt:P495 ?co . ?co wdt:P297 ?cc }
              OPTIONAL { ?item wdt:P345 ?imdbId }
              OPTIONAL { ?item wdt:P136 ?g . ?g rdfs:label ?genreEn FILTER(LANG(?genreEn) = "en") }
              OPTIONAL { ?item wdt:P57 ?dir . ?dir rdfs:label ?dirName FILTER(LANG(?dirName) = "en") }
              OPTIONAL { ?item wdt:P161 ?actor . ?actor rdfs:label ?castName FILTER(LANG(?castName) = "en") }
            }
            GROUP BY ?item ?sitelinks
            ORDER BY DESC(?sitelinks)
            """.formatted(values);
    }

    /** Package-private for fixture tests. */
    static NormalizedTitle map(JsonNode row, String jobCountry) {
        String uri = val(row, "item");
        if (uri == null) return null;
        String qid = uri.substring(uri.lastIndexOf('/') + 1);
        String en = val(row, "enLabel");
        String original = val(row, "origTitle");
        if (original == null) original = en;
        if (original == null || original.equals(qid)) return null; // nothing human-readable

        List<String> genreLabels = split(val(row, "genres"));
        List<String> genres = GenreMapper.map(genreLabels);
        String joined = String.join(" ", genreLabels).toLowerCase();
        String type = joined.contains("anime") ? "anime_film"
                : joined.contains("animat") ? "animated_film"
                : joined.contains("documentary") ? "documentary" : "movie";

        LocalDate date = parseDate(val(row, "date"));
        Integer runtime = null;
        String dur = val(row, "duration");
        if (dur != null) {
            try {
                double d = Double.parseDouble(dur);
                if (d > 20 && d < 400) runtime = (int) Math.round(d);
            } catch (NumberFormatException ignored) { }
        }

        var people = new ArrayList<NormalizedTitle.Credit>();
        split(val(row, "directors")).forEach(n -> people.add(new NormalizedTitle.Credit(n, "director", null)));
        List<String> cast = split(val(row, "cast"));
        for (int i = 0; i < Math.min(cast.size(), 10); i++) people.add(new NormalizedTitle.Credit(cast.get(i), "cast", null));

        // Co-productions list several countries; credit the film to one market so a country job
        // doesn't pull in Hollywood co-productions (it will arrive through its own market's job).
        List<String> countries = split(val(row, "countries"));
        String country = countries.contains("US") ? "US" : countries.contains("GB") ? "GB"
                : jobCountry != null && countries.contains(jobCountry) ? jobCountry
                : countries.isEmpty() ? null : countries.get(0);
        if (jobCountry != null && !jobCountry.equals(country)) return null;
        List<String> langs = split(val(row, "langs"));
        boolean anglophone = "US".equals(country) || "GB".equals(country);
        String language = langs.contains("en") && (anglophone || langs.size() == 1) ? "en"
                : langs.stream().filter(l -> !l.equals("en")).findFirst().orElse(langs.isEmpty() ? null : langs.get(0));

        int sitelinks = row.path("sitelinks").path("value").asInt(0);
        String imdb = val(row, "imdb");
        return new NormalizedTitle(
                "wikidata", qid, "https://www.wikidata.org/wiki/" + qid, type,
                original, en != null && !en.equals(original) ? en : null, List.of(), null,
                date == null ? null : date.getYear(), date,
                country, language, runtime, null,
                genres, people, null,
                // Log scale: 10 links ≈ 42, 50 ≈ 68, 100 ≈ 80, 200 ≈ 92, 300+ ≈ 100.
                Math.min(100, 40 * Math.log10(sitelinks + 1)),
                imdb == null ? Map.of() : Map.of("imdb", imdb));
    }

    private static String val(JsonNode row, String key) {
        JsonNode v = row.path(key).path("value");
        return v.isString() && !v.asString().isBlank() ? v.asString() : null;
    }

    private static List<String> split(String s) {
        return s == null ? List.of() : Arrays.stream(s.split("\\|")).filter(x -> !x.isBlank()).toList();
    }

    private static LocalDate parseDate(String s) {
        if (s == null || s.length() < 10 || s.startsWith("-")) return null;
        try { return LocalDate.parse(s.substring(0, 10)); } catch (Exception e) { return null; }
    }
}
