package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-17, owner) Source tags: where a Catalog picture, sound or video came from, as tags the owner can add and pick.
 * An item can have several ({@code sources: ["wikimedia commons", "background removal"]}); they are kept in general
 * names, so "commons" and "Wikimedia" are both "wikimedia commons" and "background removal: Remove.bg" is
 * "background removal".
 *
 * <p>Older saves have only {@code source} (one text); {@link #of} reads it as that item's one source tag, so nothing is
 * rewritten and the old field keeps working. An edit with {@code source} only (older pages) changes that main tag.</p>
 */
public final class Sources {
    private Sources() {}

    /** At most this many source tags, each at most this many characters. */
    public static final int MAX = 12, MAX_LEN = 40;
    public static final String ERROR = "At most " + MAX + " source tags, each at most " + MAX_LEN + " characters.";

    /** Older or shorter names and the general source name each is kept as. */
    private static final Map<String, String> NAMES = Map.ofEntries(
            Map.entry("commons", "wikimedia commons"), Map.entry("wikimedia", "wikimedia commons"), Map.entry("wikimedia commons", "wikimedia commons"),
            Map.entry("openverse", "openverse"), Map.entry("lottiefiles", "lottiefiles"), Map.entry("lottie", "lottiefiles"),
            Map.entry("upload", "uploaded"), Map.entry("uploaded", "uploaded"), Map.entry("code", "svg code"), Map.entry("svg", "svg code"),
            Map.entry("thumbnail", "kept thumbnail"), Map.entry("3d characters", "3d characters builder"), Map.entry("3d model", "imported 3d model"),
            Map.entry("auto-pilot", "auto-pilot"), Map.entry("autopilot", "auto-pilot"), Map.entry("voice studio", "voice studio"));

    /** One source in its general name: lower case, single spaces, what follows a colon left out ("background removal: X"). */
    public static String canonical(String raw) {
        String t = raw == null ? "" : raw.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
        int colon = t.indexOf(':');
        if (colon > 0 && !t.startsWith("http")) t = t.substring(0, colon).strip();
        return NAMES.getOrDefault(t, t);
    }

    /** An item's source tags: its sources list, or (older saves) its one source. */
    public static List<String> of(Map<String, Object> item) {
        List<String> out = new ArrayList<>();
        Object list = item == null ? null : item.get(CatalogKeys.SOURCES);
        for (Object o : list != null ? Util.list(list) : List.of((Object) Util.str(item, Keys.SOURCE))) {
            String c = canonical(String.valueOf(o));
            if (!c.isEmpty() && !out.contains(c)) out.add(c);
        }
        return out;
    }

    /** Source tags as given (a list, or text with commas), in general names, no repeats; null when too many or too long. */
    public static List<Object> parse(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split(",")) : Util.list(v)) {
            String c = canonical(String.valueOf(o));
            if (c.isEmpty() || out.contains(c)) continue;
            if (c.length() > MAX_LEN || out.size() >= MAX) return null;
            out.add(c);
        }
        return out;
    }

    /** Whether the item has every one of the wanted source tags (none wanted: yes). */
    public static boolean hasAll(Map<String, Object> item, List<String> wanted) {
        if (wanted == null || wanted.isEmpty()) return true;
        List<String> have = of(item);
        for (String w : wanted) if (!have.contains(canonical(w))) return false;
        return true;
    }

    /** An edit's sources (checked with parse first) and its older single source: kept on the item. Nothing is written. */
    static void apply(Map<String, Object> e, Map<String, Object> body) {
        if (body.containsKey(CatalogKeys.SOURCES)) {
            List<Object> s = parse(body.get(CatalogKeys.SOURCES));
            if (s == null || s.isEmpty()) e.put(CatalogKeys.SOURCES, List.of());
            else {
                e.put(CatalogKeys.SOURCES, s);
                if (Util.str(e, Keys.SOURCE).isBlank() || !s.contains(canonical(Util.str(e, Keys.SOURCE)))) e.put(Keys.SOURCE, String.valueOf(s.get(0)));
            }
        } else if (body.containsKey(Keys.SOURCE) && !Util.str(body, Keys.SOURCE).isBlank() && e.get(CatalogKeys.SOURCES) != null) {
            // an older page changed the one source: it becomes the main (first) source tag
            List<Object> s = new ArrayList<>(Util.list(e.get(CatalogKeys.SOURCES)));
            String c = canonical(Util.str(body, Keys.SOURCE));
            if (s.isEmpty()) s.add(c); else s.set(0, c);
            List<Object> kept = parse(new ArrayList<>(new java.util.LinkedHashSet<>(s)));
            if (kept != null) e.put(CatalogKeys.SOURCES, kept);
        }
    }
}
