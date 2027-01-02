package pixelstudios.catalog;

import java.util.function.Consumer;
import pixelstudios.util.Keys;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.Bin;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Tabs, descriptions and edits of media. */
public final class MediaDetails {
    public static Path tabsPath(String kind) { return CatalogDao.catalogFile(LibraryRigs.TAB_FILES.get(kind)); }
    public static List<Object> mediaTabs(String kind) { return Util.list(Util.map(StoreFiles.readJson(tabsPath(kind))).get(Keys.TABS)); }

    // ------------------------------------------------------------ details: description, source, aliases
    /** Aliases as given (a list, or text with commas or new lines): trimmed, no repeats (case ignored), at most 30 of at
     *  most 100 characters; null if bad. An alias is another name to find it by (the search it was saved from). */
    static List<Object> aliases(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split("[,\\n]")) : Util.list(v)) {
            String t = String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (t.isEmpty() || out.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(t))) continue;
            if (t.length() > 100 || out.size() >= 30) return null;
            out.add(t);
        }
        return out;
    }

    /** Why the details in body (description, source, aliases) can't be kept, or null. */
    static String detailsError(Map<String, Object> body) {
        if (body.containsKey(Keys.DESCRIPTION) && Util.str(body, Keys.DESCRIPTION).length() > 2000) return "A description is at most 2000 characters.";
        if (body.containsKey(Keys.SOURCE) && Util.str(body, Keys.SOURCE).length() > 120) return "source is at most 120 characters.";
        if (body.containsKey(Keys.ALIASES) && aliases(body.get(Keys.ALIASES)) == null) return "At most 30 aliases, each at most 100 characters.";
        if (body.containsKey(CatalogKeys.SOURCES) && Sources.parse(body.get(CatalogKeys.SOURCES)) == null) return Sources.ERROR;
        return null;
    }

    static void applyDetails(Map<String, Object> e, Map<String, Object> body) {
        if (body.containsKey(Keys.DESCRIPTION)) { String d = Util.str(body, Keys.DESCRIPTION).strip(); if (d.isEmpty()) e.remove(Keys.DESCRIPTION); else e.put(Keys.DESCRIPTION, d); }
        Sources.apply(e, body);   // (2026-12-17) source tags; before the one source, which an older page may change
        if (body.containsKey(Keys.SOURCE) && !Util.str(body, Keys.SOURCE).isBlank()) e.put(Keys.SOURCE, Util.str(body, Keys.SOURCE).strip());
        if (body.containsKey(Keys.ALIASES)) { List<Object> a = aliases(body.get(Keys.ALIASES)); if (a == null || a.isEmpty()) e.remove(Keys.ALIASES); else e.put(Keys.ALIASES, a); }
    }

    /** Adds the words it was found with as an alias (saved from a search). Call under the lock; the caller writes it. */
    public static boolean addAlias(Map<String, Object> e, String words) {
        String w = words == null ? "" : words.strip().replaceAll("\\s+", " ");
        if (w.isEmpty() || w.length() > 100) return false;
        List<Object> a = new ArrayList<>(Util.list(e.get(Keys.ALIASES)));
        if (a.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(w)) || w.equalsIgnoreCase(Util.str(e, Keys.NAME))) return false;
        if (a.size() >= 30) a.remove(0);
        a.add(w);
        e.put(Keys.ALIASES, a);
        return true;
    }

    /** The tags older saves added for where a file came from (now its source field): taken off, once. Which libraries did: their
     *  entries in sources.json marked older_saves_tagged (SourceList). */

    public static void dropSourceTags(Map<String, Map<String, Object>> all, java.util.function.Function<String, Path> path) {
        Map<String, String> olderTags = SourceList.olderSaveTags();
        for (Map<String, Object> e : all.values()) {
            String t = olderTags.get(Util.str(e, Keys.SOURCE));
            if (t == null || !Util.list(e.get(Keys.TAGS)).contains(t)) continue;
            List<Object> tags = new ArrayList<>(Util.list(e.get(Keys.TAGS)));
            tags.remove(t);
            e.put(Keys.TAGS, tags);
            StoreFiles.writeJson(path.apply(Util.str(e, Keys.ID)), e);
        }
    }

    /** A Catalog image's, audio's or video's name: at most this many characters (as when it's added). */
    static final int MAX_NAME = 80;

    /** ✎ Edit of a Catalog image, audio or video: what's wrong with its details, new name or tags, or null. */
    public static String editError(Map<String, Object> body) {
        String bad = detailsError(body);
        if (bad != null) return bad;
        if (body.containsKey(Keys.NAME) && Util.str(body, Keys.NAME).strip().length() > MAX_NAME) return "Give it a name of at most " + MAX_NAME + " characters.";
        if (body.containsKey(Keys.TAGS) && tags(body.get(Keys.TAGS)) == null) return TAGS_ERROR;
        String badAlerts = Alerts.error(body.get(Alerts.FIELD));
        if (badAlerts != null) return badAlerts;
        if (body.get(Keys.DRAWN_FACING) != null && !List.of("left", "right", "").contains(Util.str(body, Keys.DRAWN_FACING))) return "drawn_facing is left or right (which way the picture is drawn looking; \"\" = not said: right)";
        return null;
    }

    /** ✎ Edit of a Catalog image, audio or video (checked with editError first): its details, hidden on/off, a new name when
     *  one is sent and isn't blank, and (withTags) its tags. Nothing is written. */
    public static void applyEdit(Map<String, Object> e, Map<String, Object> body, boolean withTags) {
        applyDetails(e, body);
        Alerts.apply(e, body);   // (2026-12-29) which alerts are off, and the owner's own
        if (body.containsKey(Keys.HIDDEN)) { if (Util.truthy(body, Keys.HIDDEN)) e.put(Keys.HIDDEN, true); else e.remove(Keys.HIDDEN); }   // left out of lists and pickers
        if (body.containsKey(Keys.DRAWN_FACING)) { if (Util.truthy(body, Keys.DRAWN_FACING)) e.put(Keys.DRAWN_FACING, Util.str(body, Keys.DRAWN_FACING)); else e.remove(Keys.DRAWN_FACING); }   // (2026-12-03) which way it's drawn looking
        if (body.containsKey(Keys.NAME) && !Util.str(body, Keys.NAME).isBlank()) e.put(Keys.NAME, Util.str(body, Keys.NAME).strip());
        if (withTags && body.containsKey(Keys.TAGS)) e.put(Keys.TAGS, tags(body.get(Keys.TAGS)));
    }

    /** (2026-12-28) The details sent along with a new item (description, aliases, source), to check with editError and keep with applyEdit. */
    public static Map<String, Object> sentWith(Map<String, ?> added) {
        Map<String, Object> out = new java.util.LinkedHashMap<>();
        for (String k : List.of(Keys.DESCRIPTION, Keys.ALIASES, Keys.SOURCE)) if (added.get(k) != null && !String.valueOf(added.get(k)).isBlank()) out.put(k, added.get(k));
        return out;
    }

    /** A Catalog image, audio or video into Recently deleted (to restore or delete for good): off its map, then its files and its .json into the bin. */
    public static void toBin(Consumer<String> remove, String kind, Map<String, Object> e, Path json, Path... files) {
        remove.accept(Util.str(e, Keys.ID));
        List<Path> paths = new ArrayList<>(java.util.Arrays.asList(files));
        paths.add(json);
        Bin.put(kind, Util.str(e, Keys.NAME), paths, Util.obj(Keys.ID, Util.str(e, Keys.ID)));
    }

    /** At most this many tags, each at most MAX_TAG_LEN characters; TAGS_ERROR says so. */
    public static final int MAX_TAGS = pixelstudios.config.Limits.value("tags"), MAX_TAG_LEN = pixelstudios.config.Limits.value("tag-length");   // configs/lists/limits.json
    public static final String TAGS_ERROR = "At most " + MAX_TAGS + " tags, each at most " + MAX_TAG_LEN + " characters.";

    /** Tags as given (a list, or text with commas): lower case, trimmed, at most MAX_TAGS of at most MAX_TAG_LEN characters; null if bad. */
    public static List<Object> tags(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split(",")) : Util.list(v)) {
            String t = String.valueOf(o).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (t.isEmpty() || out.contains(t)) continue;
            if (t.length() > MAX_TAG_LEN || out.size() >= MAX_TAGS) return null;
            out.add(t);
        }
        return out;
    }
}
