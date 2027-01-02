package pixelstudios.config;

import pixelstudios.util.Log;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2027-01-01, the owner: "warnings in config files … the page and the server read the same wording and limits") The lists
 * the page and the server share, one file per list in {@code configs/lists/<name>.json}, or (2027-01-02) a folder of files
 * {@code configs/lists/<name>/} read as one list in name order, (the studio's) and in an add-on's
 * {@code resources/configs/lists/<name>.json}. An add-on's file of the same name adds its entries to the studio's, so taking
 * its folder out takes them away. The server reads them once, at start (a file that isn't JSON stops the start, like any
 * config); the page gets all of them once, when it opens, from {@code GET /lists.js} ({@code window.LISTS}).
 *
 * <p>What an entry means is up to the class that owns the list (warnings: {@code catalog.WarningList}), which checks it and
 * says which entry is wrong. A config holds data only: nothing in one is ever run as code.
 */
public final class Lists {
    private Lists() {}

    /** The folder of the lists, inside a configs folder. */
    public static final String FOLDER = "lists";
    /** The field an add-on's entry gets: the add-on's folder, under user-additional-features/. */
    public static final String FROM = "from";

    /** One list by name, or an empty one. */
    public static Map<String, Object> get(String name) {
        Map<String, Object> m = Config.lists().get(name);
        return m == null ? Map.of() : m;
    }

    /** Adds one file's lists to what the studio's files (and earlier add-ons') gave. */
    static void merge(Map<String, Object> into, Map<?, ?> file, String from) {
        for (Map.Entry<?, ?> e : file.entrySet()) {
            String k = String.valueOf(e.getKey());
            Object v = e.getValue(), had = into.get(k);
            if (v instanceof List<?> l) {
                List<Object> out = had instanceof List<?> h ? new ArrayList<>(h) : new ArrayList<>();
                for (Object o : l) out.add(from.isEmpty() || !(o instanceof Map<?, ?> m) ? o : marked(m, from));
                into.put(k, out);
            } else if (v instanceof Map<?, ?> m && (had == null || had instanceof Map<?, ?>)) {
                Map<String, Object> out = had instanceof Map<?, ?> h ? copy(h) : new LinkedHashMap<>();
                for (Map.Entry<?, ?> x : m.entrySet()) out.putIfAbsent(String.valueOf(x.getKey()), x.getValue());
                into.put(k, out);
            } else into.putIfAbsent(k, v);
        }
    }

    private static Map<String, Object> marked(Map<?, ?> m, String from) {
        Map<String, Object> out = copy(m);
        out.put(FROM, from);
        return out;
    }

    private static Map<String, Object> copy(Map<?, ?> m) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<?, ?> x : m.entrySet()) out.put(String.valueOf(x.getKey()), x.getValue());
        return out;
    }

    /** The studio's own lists alone, read now (for the unit tests, which don't load the config files). */
    static Map<String, Map<String, Object>> readCore(Path configs) {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        add(out, new JsonConfigSource(configs, List.of(), null).all(ConfigSource.STUDIO, FOLDER), "", false);
        return out;
    }

    /** (2027-01-02) The studio's lists with the add-ons' added, read now, as the studio reads them when it starts (the unit tests,
     *  which don't load the config files, see the same lists as the running studio). Nothing else is loaded or changed. */
    static Map<String, Map<String, Object>> readAll(Path configs) {
        Map<String, Map<String, Object>> out = readCore(configs);
        JsonConfigSource src = new JsonConfigSource(configs, List.of(), AddOnFolders.dir());
        for (Path folder : AddOnFolders.folders()) {
            String owner = Config.owner(folder);
            add(out, src.all(owner, FOLDER), owner, false);
        }
        return out;
    }

    /** (2027-01-02) The list an entry belongs to: the first part of its name after lists/. lists/&lt;name&gt;.json and every file
     *  in lists/&lt;name&gt;/ make up one list, joined in path order (the file first, then the folder's files by name). */
    static String listOf(String entry) {
        String rest = entry.substring(FOLDER.length() + 1);
        int slash = rest.indexOf('/');
        return slash < 0 ? rest : rest.substring(0, slash);
    }

    /** Adds one owner's list entries (under lists/) to the lists. strict: an entry that isn't a JSON object stops the start.
     *  Where a list is a folder (lists/&lt;name&gt;/), a file lists/&lt;name&gt;.json beside it is left out and named in the log:
     *  it is an override from before the list was split (warnings.json, 2027-01-02), and would give every entry twice. */
    static void add(Map<String, Map<String, Object>> lists, List<ConfigEntry> entries, String from, boolean strict) {
        Set<String> folders = new HashSet<>();
        for (ConfigEntry e : entries) if (!e.name().substring(FOLDER.length() + 1).equals(listOf(e.name()))) folders.add(listOf(e.name()));
        for (ConfigEntry e : entries) {
            String name = listOf(e.name());
            if (folders.contains(name) && e.name().equals(FOLDER + "/" + name)) {
                Log.warn(e.from() + " is no longer read: the list \"" + name + "\" is now the files in " + FOLDER + "/" + name
                        + "/. The shipped entries are used; to change one, copy its file from that folder to the same place in your configs folder and edit it there.");
                continue;
            }
            if (!(e.value() instanceof Map<?, ?> m)) {
                if (strict) throw new ConfigException(e.from() + " must be a JSON object of lists.");
                continue;
            }
            merge(lists.computeIfAbsent(name, k -> new LinkedHashMap<>()), m, from);
        }
    }
}
