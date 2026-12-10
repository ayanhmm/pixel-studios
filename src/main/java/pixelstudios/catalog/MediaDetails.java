package pixelstudios.catalog;

import pixelstudios.store.Bin;
import pixelstudios.store.Layout;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tabs, descriptions and edits of media. */
public final class MediaDetails {
    public static Path tabsPath(String kind) { return Layout.dir("images").getParent().resolve(LibraryRigs.TAB_FILES.get(kind)); }
    public static List<Object> mediaTabs(String kind) { return U.list(U.map(StoreFiles.readJson(tabsPath(kind))).get("tabs")); }
    public static String tabsError(Object v, String media) {
        if (!(v instanceof List)) return "tabs must be a list";
        if (U.list(v).size() > 30) return "at most 30 tabs";
        for (Object o : U.list(v)) {
            Map<String, Object> t = U.map(o);
            if (U.str(t, "name").isBlank() || U.str(t, "name").length() > 40) return "each tab needs a name of at most 40 characters";
            for (String k : t.keySet()) if (!List.of("id", "name", "tags", "q", "kind", "any").contains(k)) return "a tab has id, name, tags, q, kind and any";
            if (t.get("tags") != null && (!(t.get("tags") instanceof List) || U.list(t.get("tags")).size() > 12)) return "a tab's tags are a list of at most 12";
            if (U.str(t, "q").length() > 100) return "a tab's search is at most 100 characters";
            if (!U.str(t, "kind").isEmpty() && !LibraryRigs.TAB_KINDS.get(media).contains(U.str(t, "kind"))) return LibraryRigs.TAB_KINDS.get(media).isEmpty() ? "a videos tab has no kind" : "a tab's kind is " + String.join(", ", LibraryRigs.TAB_KINDS.get(media));
        }
        return null;
    }

    // ------------------------------------------------------------ details: description, source, aliases
    /** Aliases as given (a list, or text with commas or new lines): trimmed, no repeats (case ignored), at most 30 of at
     *  most 100 characters; null if bad. An alias is another name to find it by (the search it was saved from). */
    static List<Object> aliases(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split("[,\\n]")) : U.list(v)) {
            String t = String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (t.isEmpty() || out.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(t))) continue;
            if (t.length() > 100 || out.size() >= 30) return null;
            out.add(t);
        }
        return out;
    }

    /** Why the details in body (description, source, aliases) can't be kept, or null. */
    static String detailsError(Map<String, Object> body) {
        if (body.containsKey("description") && U.str(body, "description").length() > 2000) return "A description is at most 2000 characters.";
        if (body.containsKey("source") && U.str(body, "source").length() > 120) return "source is at most 120 characters.";
        if (body.containsKey("aliases") && aliases(body.get("aliases")) == null) return "At most 30 aliases, each at most 100 characters.";
        return null;
    }

    static void applyDetails(Map<String, Object> e, Map<String, Object> body) {
        if (body.containsKey("description")) { String d = U.str(body, "description").strip(); if (d.isEmpty()) e.remove("description"); else e.put("description", d); }
        if (body.containsKey("source") && !U.str(body, "source").isBlank()) e.put("source", U.str(body, "source").strip());
        if (body.containsKey("aliases")) { List<Object> a = aliases(body.get("aliases")); if (a == null || a.isEmpty()) e.remove("aliases"); else e.put("aliases", a); }
    }

    /** Adds the words it was found with as an alias (saved from a search). Call under the lock; the caller writes it. */
    public static boolean addAlias(Map<String, Object> e, String words) {
        String w = words == null ? "" : words.strip().replaceAll("\\s+", " ");
        if (w.isEmpty() || w.length() > 100) return false;
        List<Object> a = new ArrayList<>(U.list(e.get("aliases")));
        if (a.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(w)) || w.equalsIgnoreCase(U.str(e, "name"))) return false;
        if (a.size() >= 30) a.remove(0);
        a.add(w);
        e.put("aliases", a);
        return true;
    }

    /** The tags older saves added for where a file came from (now its source field): taken off, once. */
    static final Map<String, String> SOURCE_TAGS = Map.of("commons", "wikimedia commons", "openverse", "openverse", "lottiefiles", "lottiefiles");

    public static void dropSourceTags(Map<String, Map<String, Object>> all, java.util.function.Function<String, Path> path) {
        for (Map<String, Object> e : all.values()) {
            String t = SOURCE_TAGS.get(U.str(e, "source"));
            if (t == null || !U.list(e.get("tags")).contains(t)) continue;
            List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
            tags.remove(t);
            e.put("tags", tags);
            StoreFiles.writeJson(path.apply(U.str(e, "id")), e);
        }
    }

    /** A Catalog image's, audio's or video's name: at most this many characters (as when it's added). */
    static final int MAX_NAME = 80;

    /** ✎ Edit of a Catalog image, audio or video: what's wrong with its details, new name or tags, or null. */
    public static String editError(Map<String, Object> body) {
        String bad = detailsError(body);
        if (bad != null) return bad;
        if (body.containsKey("name") && U.str(body, "name").strip().length() > MAX_NAME) return "Give it a name of at most " + MAX_NAME + " characters.";
        if (body.containsKey("tags") && tags(body.get("tags")) == null) return TAGS_ERROR;
        if (body.get("drawn_facing") != null && !List.of("left", "right", "").contains(U.str(body, "drawn_facing"))) return "drawn_facing is left or right (which way the picture is drawn looking; \"\" = not said: right)";
        return null;
    }

    /** ✎ Edit of a Catalog image, audio or video (checked with editError first): its details, hidden on/off, a new name when
     *  one is sent and isn't blank, and (withTags) its tags. Nothing is written. */
    public static void applyEdit(Map<String, Object> e, Map<String, Object> body, boolean withTags) {
        applyDetails(e, body);
        if (body.containsKey("hidden")) { if (U.truthy(body, "hidden")) e.put("hidden", true); else e.remove("hidden"); }   // left out of lists and pickers
        if (body.containsKey("drawn_facing")) { if (U.truthy(body, "drawn_facing")) e.put("drawn_facing", U.str(body, "drawn_facing")); else e.remove("drawn_facing"); }   // (2026-12-03) which way it's drawn looking
        if (body.containsKey("name") && !U.str(body, "name").isBlank()) e.put("name", U.str(body, "name").strip());
        if (withTags && body.containsKey("tags")) e.put("tags", tags(body.get("tags")));
    }

    /** A Catalog image, audio or video into Recently deleted (to restore or delete for good): off its map, then its files and its .json into the bin. */
    public static void toBin(Map<String, Map<String, Object>> map, String kind, Map<String, Object> e, Path json, Path... files) {
        map.remove(U.str(e, "id"));
        List<Path> paths = new ArrayList<>(java.util.Arrays.asList(files));
        paths.add(json);
        Bin.put(kind, U.str(e, "name"), paths, U.obj("id", U.str(e, "id")));
    }

    /** At most this many tags, each at most MAX_TAG_LEN characters; TAGS_ERROR says so. */
    public static final int MAX_TAGS = 12, MAX_TAG_LEN = 30;
    public static final String TAGS_ERROR = "At most " + MAX_TAGS + " tags, each at most " + MAX_TAG_LEN + " characters.";

    /** Tags as given (a list, or text with commas): lower case, trimmed, at most MAX_TAGS of at most MAX_TAG_LEN characters; null if bad. */
    public static List<Object> tags(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split(",")) : U.list(v)) {
            String t = String.valueOf(o).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (t.isEmpty() || out.contains(t)) continue;
            if (t.length() > MAX_TAG_LEN || out.size() >= MAX_TAGS) return null;
            out.add(t);
        }
        return out;
    }
}
