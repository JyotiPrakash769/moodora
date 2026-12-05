package app.moodora.ingest;

import java.util.LinkedHashMap;
import java.util.Map;

/** Parses "provider:kind:key=value:key=value", e.g. "wikidata:films:country=IN:limit=150". */
public record JobSpec(String provider, String kind, Map<String, String> params, String raw) {

    public static JobSpec parse(String raw) {
        String[] parts = raw.strip().split(":");
        if (parts.length < 2) throw new IllegalArgumentException("Job must look like provider:kind[:k=v...]: " + raw);
        var params = new LinkedHashMap<String, String>();
        for (int i = 2; i < parts.length; i++) {
            String[] kv = parts[i].split("=", 2);
            if (kv.length != 2) throw new IllegalArgumentException("Bad job parameter '" + parts[i] + "' in " + raw);
            params.put(kv[0], kv[1]);
        }
        return new JobSpec(parts[0], parts[1], params, raw.strip());
    }

    public String get(String key, String fallback) { return params.getOrDefault(key, fallback); }

    public int getInt(String key, int fallback) {
        return params.containsKey(key) ? Integer.parseInt(params.get(key)) : fallback;
    }
}
