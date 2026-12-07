package app.moodora.catalog;

/**
 * Right-sized artwork. Providers publish fixed renditions; rows of cards need only the small one, which is
 * about 30 KB instead of 300 KB–2 MB for an original.
 */
public final class Posters {
    private Posters() {}

    private static final String TVMAZE = "https://static.tvmaze.com/uploads/images/";

    /** A card-sized rendition when the provider offers one, else the URL as it is. */
    public static String thumb(String url) {
        if (url == null) return null;
        if (url.startsWith(TVMAZE + "original_untouched/")) {
            return TVMAZE + "medium_portrait/" + url.substring((TVMAZE + "original_untouched/").length());
        }
        return url;
    }
}
