package pixelstudios.web.imports;

import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** golden_f2's answers as they are collected: the ids it knows by name, taking out what changes, and comparing. */
final class GoldenF2Answers {
    /** The answers, by name, in the order they were got. */
    final JsonValue got = JsonValue.obj();
    /** Ids of the things the test made, and the name each is written as. */
    final Map<String, String> named = new LinkedHashMap<>();

    private static final Pattern HEX = Pattern.compile("-([0-9a-f]{4}|[0-9a-f]{6}|[0-9a-f]{16})(?![0-9a-z])");
    private static final Pattern TIME = Pattern.compile("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d(?:\\.\\d+)?(?:[+-]\\d\\d:\\d\\d|Z)?");

    void name(JsonValue made, String as) { named.put(made.str("id"), as); }
    void nameNew(JsonValue made, String as) { named.putIfAbsent(made.str("id"), as); }

    void put(String key, JsonValue answer) { got.put(key, norm(answer)); }

    /** [status, body] of a call that may be refused. */
    static JsonValue answer(String method, String path, Object body) {
        Http.Res r = Http.call(method, path, body);
        return JsonValue.arr(r.status(), r.json());
    }

    /**
     * An answer without what changes run to run: ids (named fixtures by name, the rest numbered as they first appear),
     * timestamps, and random hex in file names.
     */
    JsonValue norm(JsonValue obj) {
        Map<String, String> seen = new LinkedHashMap<>(named);
        collect(obj, seen);
        List<String> keys = new ArrayList<>(seen.keySet());
        keys.sort(Comparator.comparingInt(String::length).reversed());
        return walk(obj, seen, keys);
    }

    private void collect(JsonValue o, Map<String, String> seen) {
        if (o.isMap()) {
            for (String k : o.keys()) {
                JsonValue v = o.get(k);
                if (k.equals("id") && v.isString() && HEX.matcher(v.str()).find() && !seen.containsKey(v.str()))
                    seen.put(v.str(), "<id" + (seen.size() - named.size() + 1) + ">");
                collect(v, seen);
            }
        } else if (o.isList()) {
            for (JsonValue v : o.list()) collect(v, seen);
        }
    }

    private static String fix(String text, Map<String, String> seen, List<String> keys) {
        String s = TIME.matcher(text).replaceAll("<time>");
        for (String k : keys)
            if (s.contains(k)) s = s.replace(k, seen.get(k));
        // a random ending: one with a digit, or (2026-12-03) any 6 after a folder's "--", letters only too ("parked--bbcbcc")
        Matcher m = HEX.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String g = m.group(1);
            boolean random = g.chars().anyMatch(Character::isDigit)
                    || (g.length() == 6 && ((m.start() > 0 && s.charAt(m.start() - 1) == '-') || s.startsWith(".", m.end())));   // (or a file's: "twins-daecba.svg")
            m.appendReplacement(out, Matcher.quoteReplacement(random ? "-<hex>" : m.group()));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static JsonValue walk(JsonValue o, Map<String, String> seen, List<String> keys) {
        if (o.isMap()) {
            JsonValue out = JsonValue.obj();
            for (String k : o.keys()) out.put(fix(k, seen, keys), walk(o.get(k), seen, keys));
            return out;
        }
        if (o.isList()) {
            JsonValue out = JsonValue.arr();
            for (JsonValue v : o.list()) out.add(walk(v, seen, keys));
            return out;
        }
        return o.isString() ? JsonValue.of(fix(o.str(), seen, keys)) : o;
    }

    private static String cut(JsonValue j, int n) {
        String s = j.toString();
        return s.length() > n ? s.substring(0, n) : s;
    }

    /** Where two JSON values first differ (key order and the kind of number count), or null. */
    static String diff(JsonValue a, JsonValue b, String path) {
        Object x = a.value(), y = b.value();
        if ((x == null) != (y == null) || (x != null && x.getClass() != y.getClass()))
            return path + ": " + cut(a, 300) + " != " + cut(b, 300);
        if (a.isMap()) {
            List<String> ka = List.copyOf(a.keys()), kb = List.copyOf(b.keys());
            if (!ka.equals(kb)) return path + ": keys " + ka + " != " + kb;
            for (String k : ka) {
                String d = diff(a.get(k), b.get(k), path + "." + k);
                if (d != null) return d;
            }
            return null;
        }
        if (a.isList()) {
            if (a.size() != b.size()) return path + ": " + a.size() + " items != " + b.size() + ": " + cut(a, 600) + " != " + cut(b, 600);
            for (int i = 0; i < a.size(); i++) {
                String d = diff(a.get(i), b.get(i), path + "[" + i + "]");
                if (d != null) return d;
            }
            return null;
        }
        return java.util.Objects.equals(x, y) ? null : path + ": " + cut(a, 300) + " != " + cut(b, 300);
    }
}
