package app.moodora.ingest;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** English language names ("Korean", "Odia") → ISO 639-1 codes, built from the JDK's locale data. */
public final class Languages {
    private Languages() {}

    private static final Map<String, String> BY_NAME = new HashMap<>();

    static {
        for (String code : Locale.getISOLanguages()) {
            String name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
            if (!name.isBlank()) BY_NAME.putIfAbsent(name.toLowerCase(Locale.ROOT), code);
        }
        // Names providers use that differ from the JDK's.
        BY_NAME.put("oriya", "or");
        BY_NAME.put("odia", "or");
        BY_NAME.put("mandarin", "zh");
        BY_NAME.put("cantonese", "zh");
        BY_NAME.put("chinese", "zh");
        BY_NAME.put("tagalog", "tl");
        BY_NAME.put("filipino", "tl");
        BY_NAME.put("persian", "fa");
        BY_NAME.put("farsi", "fa");
    }

    public static String codeFor(String name) {
        return name == null ? null : BY_NAME.get(name.toLowerCase(Locale.ROOT).strip());
    }

    public static String englishName(String code) {
        return Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH);
    }
}
