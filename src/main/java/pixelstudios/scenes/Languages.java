package pixelstudios.scenes;

import pixelstudios.config.Lists;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The languages a project, a video or a voice sample can be in (2027-01-02, the owner: "render-options.json becomes
 *  languages.json, and the server takes its allowed languages from it"). They are in configs/lists/languages.json, read
 *  once at start with the other lists; a wrong entry is skipped and named in the log. */
public final class Languages {
    private Languages() {}

    /** The list's name: {@code configs/lists/languages.json}. */
    public static final String LIST = "languages";

    private static volatile Object readFrom;
    private static volatile List<String[]> read = List.of();
    private static final Set<String> SAID = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** Each language as [id, name], in the file's order. Worked out again only when the lists were read again. */
    public static List<String[]> all() {
        Object list = Lists.get(LIST).get(LIST);
        if (list != readFrom) { read = of(Util.list(list)); readFrom = list; }
        return read;
    }

    /** The ids the server allows. */
    public static List<String> ids() { return all().stream().map(l -> l[0]).toList(); }

    /** Whether this is one of the languages. */
    public static boolean known(Object id) { return id instanceof String s && ids().contains(s); }

    /** The languages as [[id, name]…], as /api/state's render_options has always had them. */
    public static List<Object> pairs() {
        List<Object> out = new ArrayList<>();
        for (String[] l : all()) out.add(List.of(l[0], l[1]));
        return out;
    }

    /** The error for a language that isn't one of them: "language must be en, hi or hinglish". */
    public static String error() {
        List<String> ids = ids();
        String said = ids.size() < 2 ? String.join("", ids) : String.join(", ", ids.subList(0, ids.size() - 1)) + " or " + ids.get(ids.size() - 1);
        return "language must be " + said;
    }

    static List<String[]> of(List<?> entries) {
        List<String[]> out = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Object o : entries) {
            String bad = problem(o, ids);
            if (bad != null) { if (SAID.add(bad)) Log.warn("Languages (configs/lists/languages.json): " + bad + ": skipped"); continue; }
            Map<String, Object> m = Util.map(o);
            out.add(new String[]{Util.str(m, Keys.ID), Util.str(m, Keys.NAME)});
        }
        return Collections.unmodifiableList(out);
    }

    /** What is wrong with one entry, or null (ids: the ones seen before, which this one's is added to). */
    public static String problem(Object o, Set<String> ids) {
        if (!(o instanceof Map<?, ?> m)) return "an entry that isn't an object";
        String id = m.get(Keys.ID) instanceof String s ? s : "";
        if (!id.matches("[a-z][a-z0-9-]{0,19}")) return "an entry without an id of small letters, numbers and dashes";
        if (!(m.get(Keys.NAME) instanceof String n) || n.isBlank()) return id + ": no name";
        if (!ids.add(id)) return id + " is in the list twice";
        return null;
    }
}
