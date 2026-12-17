package pixelstudios.config;

import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** One JSON object of a config file, read field by field. A wrong value says which file and field. */
final class ConfigObject {
    private final Map<String, Object> map;
    private final String where, prefix;

    private ConfigObject(Map<String, Object> map, String where, String prefix) {
        this.map = map;
        this.where = where;
        this.prefix = prefix;
    }

    /** The file's whole content (or one entry of its list), which must be an object. */
    static ConfigObject of(Object value, String where) { return of(value, where, ""); }

    private static ConfigObject of(Object value, String where, String prefix) {
        if (!(value instanceof Map<?, ?>))
            throw new ConfigException(where + (prefix.isEmpty() ? "" : ": \"" + prefix.substring(0, prefix.length() - 1) + "\"") + " must be a JSON object { … }");
        return new ConfigObject(Util.map(value), where, prefix);
    }

    ConfigException bad(String field, String why) { return new ConfigException(where + ": \"" + prefix + field + "\" " + why); }

    /** Refuses a field it doesn't know, so a misspelt one isn't silently ignored. */
    void only(List<String> fields) {
        for (String k : map.keySet()) if (!fields.contains(k)) throw bad(k, "isn't a field here. The fields: " + String.join(", ", fields));
    }

    Map<String, Object> map() { return map; }

    boolean has(String field) { return map.get(field) != null; }

    /** Text, without spaces around it; "" when the field is missing. */
    String text(String field) {
        Object v = map.get(field);
        if (v == null) return "";
        if (!(v instanceof String s)) throw bad(field, "must be text in \"quotes\"");
        return s.strip();
    }

    String required(String field) {
        String s = text(field);
        if (s.isEmpty()) throw bad(field, "is missing");
        return s;
    }

    /** A whole number; this one when the field is missing. */
    long number(String field, long missing) {
        Object v = map.get(field);
        if (v == null) return missing;
        if (!(v instanceof Long n)) throw bad(field, "must be a whole number");
        return n;
    }

    /** A list of text; empty when the field is missing. */
    List<String> texts(String field) {
        Object v = map.get(field);
        if (v == null) return List.of();
        if (!(v instanceof List<?> l)) throw bad(field, "must be a list [ … ]");
        List<String> out = new ArrayList<>();
        for (Object o : l) {
            if (!(o instanceof String s)) throw bad(field, "must be a list of text in \"quotes\"");
            out.add(s.strip());
        }
        return out;
    }

    /** An object inside this one; null when the field is missing. */
    ConfigObject object(String field) { return has(field) ? of(map.get(field), where, prefix + field + ".") : null; }
}
