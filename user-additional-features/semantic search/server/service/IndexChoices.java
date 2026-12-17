package pixelstudios.addons.semantic.service;

import pixelstudios.addons.IndexSource;
import pixelstudios.addons.semantic.api.SemanticKeys;
import pixelstudios.search.SearchSources;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the owner chose for the index to read (2026-12-16, owner: "allow the user to choose whatever he wants indexed - he
 * can choose images, inside images, he can choose tags/names/desc/etc"): which sources ({@link SearchSources}) and, in
 * each, which fields. Saved in settings.json as {@code sources: {<id>: {on, fields?}}}; a source the owner never set keeps
 * its default (the Catalog's pictures, sounds and videos on, everything else off: big features are opt-in), and no
 * {@code fields} means all of them (so a field added later is read too). Settings saved before this read as the default.
 */
public final class IndexChoices {
    /** The sources read when the owner chose nothing: what the index read before sources could be chosen. */
    public static final List<String> DEFAULT_ON = List.of("images", "audio", "videos");

    private record Choice(boolean on, List<String> fields) {}

    private final Map<String, Choice> chosen;

    private IndexChoices(Map<String, Choice> chosen) { this.chosen = chosen; }

    /** From settings.json's {@code sources} (anything else, or nothing: the defaults). */
    public static IndexChoices read(Object saved) {
        Map<String, Choice> out = new LinkedHashMap<>();
        for (Map.Entry<String, Object> e : Util.map(saved).entrySet()) {
            Map<String, Object> c = Util.map(e.getValue());
            List<String> fs = new ArrayList<>();
            if (c.get(SemanticKeys.FIELDS) instanceof List<?> l) for (Object f : l) if (f instanceof String s) fs.add(s);
            out.put(e.getKey(), new Choice(Boolean.TRUE.equals(c.get(SemanticKeys.ON)), List.copyOf(fs)));
        }
        return new IndexChoices(out);
    }

    /** Whether the index reads this source. */
    public boolean on(String source) {
        Choice c = chosen.get(source);
        return c == null ? DEFAULT_ON.contains(source) : c.on();
    }

    /** The fields read of this source, in the source's order: those chosen that it still has, or all of them. */
    public List<String> fields(IndexSource s) {
        Choice c = chosen.get(s.id());
        List<String> all = s.fieldIds();
        if (c == null || c.fields().isEmpty()) return all;
        List<String> out = all.stream().filter(c.fields()::contains).toList();
        return out.isEmpty() ? all : out;
    }

    /** Whether the owner left some of this source's fields out. */
    public boolean someFields(IndexSource s) { return fields(s).size() < s.fieldIds().size(); }

    /** These choices with a request's {@code sources} laid over them (checked first with {@link #error}). */
    public IndexChoices with(Object sources) {
        Map<String, Choice> out = new LinkedHashMap<>(chosen);
        for (Map.Entry<String, Object> e : Util.map(sources).entrySet()) {
            Map<String, Object> c = Util.map(e.getValue());
            Choice had = chosen.get(e.getKey());
            boolean on = c.get(SemanticKeys.ON) instanceof Boolean b ? b : on(e.getKey());
            List<String> fs = had == null ? List.of() : had.fields();
            if (c.get(SemanticKeys.FIELDS) instanceof List<?> l) {
                List<String> picked = new ArrayList<>();
                for (Object f : l) picked.add((String) f);
                IndexSource s = SearchSources.get(e.getKey());
                fs = s != null && picked.containsAll(s.fieldIds()) ? List.of() : List.copyOf(picked);   // every field: saved as "all", so new ones are read too
            }
            out.put(e.getKey(), new Choice(on, fs));
        }
        return new IndexChoices(out);
    }

    /** What settings.json keeps. */
    public Map<String, Object> saved() {
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map.Entry<String, Choice> e : chosen.entrySet()) {
            Map<String, Object> c = Util.obj(SemanticKeys.ON, e.getValue().on());
            if (!e.getValue().fields().isEmpty()) c.put(SemanticKeys.FIELDS, e.getValue().fields());
            out.put(e.getKey(), c);
        }
        return out;
    }

    /** What's wrong with a request's {@code sources: {<id>: {on?, fields?}}}, or null. */
    public static String error(Object sources) {
        if (!(sources instanceof Map<?, ?> m)) return "sources must be an object: {\"<source id>\": {\"on\": true, \"fields\": [\"name\", …]}}.";
        for (Map.Entry<?, ?> e : m.entrySet()) {
            IndexSource s = SearchSources.get(String.valueOf(e.getKey()));
            if (s == null) return "No source " + e.getKey() + ". The sources: " + String.join(", ", SearchSources.all().stream().map(IndexSource::id).toList()) + ".";
            if (!(e.getValue() instanceof Map<?, ?> c)) return "sources." + e.getKey() + " must be an object: {\"on\": true, \"fields\": [\"name\", …]}.";
            for (Object k : c.keySet()) if (!List.of(SemanticKeys.ON, SemanticKeys.FIELDS).contains(k)) return "sources." + e.getKey() + ": unknown setting " + k + ".";
            if (c.containsKey(SemanticKeys.ON) && !(c.get(SemanticKeys.ON) instanceof Boolean)) return "sources." + e.getKey() + ".on must be true or false.";
            if (c.containsKey(SemanticKeys.FIELDS)) {
                if (!(c.get(SemanticKeys.FIELDS) instanceof List<?> l) || l.isEmpty()) return "sources." + e.getKey() + ".fields must list at least one of: " + String.join(", ", s.fieldIds()) + ".";
                for (Object f : l) if (!(f instanceof String fs) || !s.fieldIds().contains(fs)) return "sources." + e.getKey() + " has no field " + f + ". Its fields: " + String.join(", ", s.fieldIds()) + ".";
            }
        }
        return null;
    }
}
