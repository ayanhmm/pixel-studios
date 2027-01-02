package pixelstudios.addons.autopilot.dao;

import pixelstudios.config.AddOnFolders;
import pixelstudios.config.Config;
import pixelstudios.config.ConfigEntry;
import pixelstudios.util.Computer;
import pixelstudios.util.Log;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * (2027-01-02, the owner: "Auto-pilot's words out of Java") What Auto-pilot says to a model, read from the words files:
 * this add-on's {@code resources/configs/autopilot/words.json} and one in each of its functionality folders (so a folder's words
 * go with it). A file holds text only: its tools' descriptions, the line the chat shows while a route tool runs ("progress"), each
 * parameter's description ("pieces.shape" for a field of a list's items), the groups' names, and longer texts ("parts", a text or
 * a list of lines). A text may name a part as {{name}}. The tools, their ids, parameters, types and every permission stay in the
 * code, which finds its words by the tool's id: nothing in a words file can add a tool, change a type or allow anything.
 *
 * <p>Read once, the first time they are asked for (at start, while the add-ons' tools are made), through the config source
 * (so a file in user-data/configs/addons/… wins). A file that can't be read, or an entry without its id, is named in the log and
 * left out; the tools whose words it held then aren't offered ({@code tools.AutopilotTools#tool}).
 */
public final class AutopilotWords {
    private AutopilotWords() {}

    /** The file in each folder, under its configs. */
    public static final String FILE = "autopilot/words";
    private static final String TOOLS = "tools", PARTS = "parts", GROUPS = "groups", ID = "id";
    private static final Pattern PART = Pattern.compile("\\{\\{([a-z0-9_]+)}}");

    /** What was read: every tool's entry by id, every part, every group's entry by id, and what was wrong. */
    public record Read(Map<String, Map<String, Object>> tools, Map<String, String> parts, Map<String, Map<String, Object>> groups,
                       Map<String, String> from, List<String> problems) {}

    private static volatile Path readFor;
    private static volatile Read read;
    /** Parts the code gives (a text it also uses in a tool's answer, so it is written once, there). */
    private static final Map<String, String> FROM_CODE = new LinkedHashMap<>();

    /** (at start) A part that a text may name and the code writes, because the code uses it too. */
    public static synchronized void fromCode(String name, String text) { FROM_CODE.put(name, text); }

    /** Everything read, once for each add-ons folder (the unit tests may use another). */
    public static Read all() {
        Path dir = AddOnFolders.dir();
        Read r = read;
        if (r != null && dir.equals(readFor)) return r;
        synchronized (AutopilotWords.class) {
            if (read == null || !dir.equals(readFor)) { read = readAll(); readFor = dir; for (String p : read.problems()) Log.warn("Auto-pilot's words: " + p); }
            return read;
        }
    }

    /** (the unit tests) Read the files again the next time they are asked for. The studio reads them once, at start. */
    public static synchronized void reread() { read = null; readFor = null; }

    private static Read readAll() {
        Map<String, Map<String, Object>> tools = new LinkedHashMap<>(), groups = new LinkedHashMap<>();
        Map<String, String> parts = new LinkedHashMap<>(), from = new LinkedHashMap<>();
        List<String> problems = new ArrayList<>();
        for (Path f : AddOnFolders.folders()) {
            String owner = Config.owner(f);
            ConfigEntry e;
            try { e = Config.source().one(owner, FILE).orElse(null); }
            catch (RuntimeException x) { problems.add(x.getMessage()); continue; }
            if (e == null) continue;
            String where = e.from();
            if (!(e.value() instanceof Map<?, ?> m)) { problems.add(where + " isn't an object"); continue; }
            Map<String, Object> file = Util.map(m);
            for (Map.Entry<String, Object> p : Util.map(file.get(PARTS)).entrySet()) {
                String text = joined(p.getValue());
                if (text == null) problems.add(where + " (parts." + p.getKey() + "): not a text or a list of lines");
                else if (parts.putIfAbsent(p.getKey(), text) != null) problems.add(where + " (parts." + p.getKey() + "): a part of that name is in " + from.get("part:" + p.getKey()) + " already");
                else from.put("part:" + p.getKey(), where);
            }
            entries(file.get(TOOLS), where, TOOLS, tools, from, problems);
            entries(file.get(GROUPS), where, GROUPS, groups, from, problems);
        }
        return new Read(Collections.unmodifiableMap(tools), Collections.unmodifiableMap(parts), Collections.unmodifiableMap(groups), Collections.unmodifiableMap(from), List.copyOf(problems));
    }

    private static void entries(Object list, String where, String field, Map<String, Map<String, Object>> into, Map<String, String> from, List<String> problems) {
        if (list == null) return;
        if (!(list instanceof List<?> l)) { problems.add(where + " (" + field + "): not a list"); return; }
        for (Object o : l) {
            String id = o instanceof Map<?, ?> m ? Util.str(Util.map(m), ID) : "";
            if (id.isBlank()) { problems.add(where + " (" + field + "): an entry without an id is left out"); continue; }
            if (into.putIfAbsent(id, Util.map(o)) != null) problems.add(where + " (" + field + "." + id + "): that id is in " + from.get(field + ":" + id) + " already");
            else from.put(field + ":" + id, where);
        }
    }

    /** A text, or a list of lines joined by new lines; null for anything else. */
    private static String joined(Object v) {
        if (v instanceof String s) return s;
        if (!(v instanceof List<?> l)) return null;
        List<String> lines = new ArrayList<>();
        for (Object o : l) { if (!(o instanceof String s)) return null; lines.add(s); }
        return String.join("\n", lines);
    }

    /** A text with its {{parts}} filled in, or null when it names a part there isn't. */
    public static String filled(String text) {
        if (text == null) return null;
        Read r = all();
        for (int round = 0; round < 4 && text.contains("{{"); round++) {
            Matcher m = PART.matcher(text);
            StringBuilder b = new StringBuilder();
            while (m.find()) {
                String part = r.parts().containsKey(m.group(1)) ? r.parts().get(m.group(1)) : FROM_CODE.get(m.group(1));
                if (part == null) return null;
                m.appendReplacement(b, Matcher.quoteReplacement(part));
            }
            m.appendTail(b);
            text = b.toString();
        }
        return text;
    }

    /** One of a tool's texts ("description", "progress"), filled in, or null. */
    public static String tool(String id, String field) {
        Map<String, Object> t = all().tools().get(id);
        return t == null || !(t.get(field) instanceof String s) ? null : filled(s);
    }

    /** What one of a tool's parameters is ("pieces.shape" for a field of its list's items), filled in, or null. */
    public static String parameter(String id, String path) {
        Map<String, Object> t = all().tools().get(id);
        return t == null || !(Util.map(t.get("parameters")).get(path) instanceof String s) ? null : filled(s);
    }

    /** A longer text by its name, filled in; "" (and a line in the log) when it is missing. */
    public static String part(String name) {
        String t = filled("{{" + name + "}}");
        if (t == null) { Log.warn("Auto-pilot's words: no part \"" + name + "\" in any " + FILE + ".json"); return ""; }
        return t;
    }

    /** A group's name or what it lets Auto-pilot do ("name", "what"), or null. */
    public static String group(String id, String field) {
        Map<String, Object> g = all().groups().get(id);
        return g == null || !(g.get(field) instanceof String s) ? null : filled(s);
    }

    /** A group's name as this computer's owner reads it ("this PC" on Windows), or its id when its words are missing. */
    public static String groupName(String id) { String n = group(id, "name"); return n == null ? id : Computer.words(n); }

    /** What a group lets Auto-pilot do, as this computer's owner reads it, or "" when its words are missing. */
    public static String groupWhat(String id) { String w = group(id, "what"); return w == null ? "" : Computer.words(w); }
}
