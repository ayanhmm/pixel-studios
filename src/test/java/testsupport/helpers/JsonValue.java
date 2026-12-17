package testsupport.helpers;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * A JSON value, as the tests read it: {@code s.get("accounts").get("instagram").get(0).str("id")}.
 * get() fails the test when the key is missing; opt() answers null instead.
 */
public final class JsonValue implements Iterable<JsonValue> {
    private final Object v;   // Map<String,Object>, List<Object>, String, Long, Double, Boolean or null

    private JsonValue(Object v) { this.v = v; }

    public static final JsonValue NULL = new JsonValue(null);

    /** Any value (a J, a map, a list, an array, a number…) as a J. */
    public static JsonValue of(Object o) { return new JsonValue(plain(o)); }

    /** A new JSON object: obj("name", "x", "dim", 55). */
    public static JsonValue obj(Object... pairs) {
        Map<String, Object> m = new LinkedHashMap<>();
        for (int i = 0; i < pairs.length; i += 2) m.put((String) pairs[i], plain(pairs[i + 1]));
        return new JsonValue(m);
    }

    public static JsonValue arr(Object... items) { return of(Arrays.asList(items)); }

    public static JsonValue parse(String text) { return new JsonValue(JsonText.parse(text)); }

    /** The Java value inside, with every J turned into plain maps and lists, and every number into Long or Double. */
    public static Object plain(Object o) {
        if (o instanceof JsonValue j) return j.v;
        if (o instanceof java.nio.file.Path p) return p.toString();   // before Iterable: a path is one too, of paths
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, x) -> out.put(String.valueOf(k), plain(x)));
            return out;
        }
        if (o instanceof Iterable<?> it) {
            List<Object> out = new ArrayList<>();
            for (Object x : it) out.add(plain(x));
            return out;
        }
        if (o instanceof Object[] a) return plain(Arrays.asList(a));
        if (o instanceof Integer || o instanceof Short || o instanceof Byte) return ((Number) o).longValue();
        if (o instanceof Float f) return f.doubleValue();
        return o;
    }

    public Object value() { return v; }
    public boolean isNull() { return v == null; }
    public boolean isMap() { return v instanceof Map; }
    public boolean isList() { return v instanceof List; }
    public boolean isString() { return v instanceof String; }

    @SuppressWarnings("unchecked")
    private Map<String, Object> map() {
        if (v instanceof Map) return (Map<String, Object>) v;
        throw new AssertionError("not an object: " + shortText());
    }

    @SuppressWarnings("unchecked")
    private List<Object> items() {
        if (v instanceof List) return (List<Object>) v;
        throw new AssertionError("not a list: " + shortText());
    }

    public boolean has(String key) { return v instanceof Map<?, ?> m && m.containsKey(key); }

    public JsonValue get(String key) {
        if (!map().containsKey(key)) throw new AssertionError("no \"" + key + "\" in " + shortText());
        return new JsonValue(map().get(key));
    }

    /** The value, or NULL when the key (or the object) isn't there. */
    public JsonValue opt(String key) { return has(key) ? new JsonValue(map().get(key)) : NULL; }

    /** An item of a list; -1 is the last one. */
    public JsonValue get(int i) {
        List<Object> l = items();
        int k = i < 0 ? l.size() + i : i;
        if (k < 0 || k >= l.size()) throw new AssertionError("no item " + i + " in " + shortText());
        return new JsonValue(l.get(k));
    }

    public String str() {
        if (v == null) return null;
        if (v instanceof String s) return s;
        throw new AssertionError("not text: " + shortText());
    }

    public String str(String key) { return get(key).str(); }
    public long num() { return number().longValue(); }
    public long num(String key) { return get(key).num(); }
    public int intValue() { return number().intValue(); }
    public double dbl() { return number().doubleValue(); }
    public double dbl(String key) { return get(key).dbl(); }

    private Number number() {
        if (v instanceof Number n) return n;
        throw new AssertionError("not a number: " + shortText());
    }

    /** True the way Python means it: not null, not false, not 0, not "" and not an empty list or object. */
    public boolean truthy() {
        if (v == null) return false;
        if (v instanceof Boolean b) return b;
        if (v instanceof Number n) return n.doubleValue() != 0;
        if (v instanceof String s) return !s.isEmpty();
        if (v instanceof List<?> l) return !l.isEmpty();
        if (v instanceof Map<?, ?> m) return !m.isEmpty();
        return true;
    }

    public boolean truthy(String key) { return opt(key).truthy(); }

    /** The value is exactly true (Python's "is True"). */
    public boolean isTrue() { return Boolean.TRUE.equals(v); }
    public boolean isFalse() { return Boolean.FALSE.equals(v); }

    /** Same value: numbers by size, lists and objects item by item. */
    public boolean is(Object other) { return same(v, plain(other)); }
    public boolean is(String key, Object other) { return get(key).is(other); }

    static boolean same(Object a, Object b) {
        if (a == null || b == null) return a == b;
        if (a instanceof Number x && b instanceof Number y)
            return (a instanceof Long && b instanceof Long) ? x.longValue() == y.longValue() : x.doubleValue() == y.doubleValue();
        if (a instanceof List<?> x && b instanceof List<?> y) {
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) if (!same(x.get(i), y.get(i))) return false;
            return true;
        }
        if (a instanceof Map<?, ?> x && b instanceof Map<?, ?> y) {
            if (!x.keySet().equals(y.keySet())) return false;
            for (Object k : x.keySet()) if (!same(x.get(k), y.get(k))) return false;
            return true;
        }
        return a.equals(b);
    }

    /** Python's "in": an item of a list, a part of a text, or a key of an object. */
    public boolean contains(Object x) {
        Object p = plain(x);
        if (v instanceof String s) return s.contains((String) p);
        if (v instanceof Map<?, ?> m) return m.containsKey(p);
        for (Object item : items()) if (same(item, p)) return true;
        return false;
    }

    public int size() {
        if (v instanceof String s) return s.length();
        if (v instanceof Map<?, ?> m) return m.size();
        return items().size();
    }

    public boolean isEmpty() { return size() == 0; }
    public Set<String> keys() { return map().keySet(); }

    public List<JsonValue> list() {
        List<JsonValue> out = new ArrayList<>();
        for (Object o : items()) out.add(new JsonValue(o));
        return out;
    }

    public List<JsonValue> values() {
        List<JsonValue> out = new ArrayList<>();
        for (Object o : map().values()) out.add(new JsonValue(o));
        return out;
    }

    @Override public Iterator<JsonValue> iterator() {
        if (v instanceof Map) return keys().stream().map(JsonValue::of).toList().iterator();   // as Python: an object gives its keys
        return list().iterator();
    }

    /** The first item that matches; fails when none does (Python's next(...)). */
    public JsonValue find(Predicate<JsonValue> p) {
        for (JsonValue x : list()) if (p.test(x)) return x;
        throw new AssertionError("nothing matches in " + shortText());
    }

    /** The first item that matches, or NULL. */
    public JsonValue findOrNull(Predicate<JsonValue> p) {
        for (JsonValue x : list()) if (p.test(x)) return x;
        return NULL;
    }

    /** The item whose "id" is this. */
    public JsonValue byId(String id) { return find(x -> x.opt("id").is(id)); }

    public List<JsonValue> filter(Predicate<JsonValue> p) { return list().stream().filter(p).toList(); }
    public boolean any(Predicate<JsonValue> p) { return list().stream().anyMatch(p); }
    public boolean all(Predicate<JsonValue> p) { return list().stream().allMatch(p); }
    public <R> List<R> map(Function<JsonValue, R> f) { return list().stream().map(f).toList(); }
    /** This text field of every item. */
    public List<String> strs(String key) { return map(x -> x.get(key).str()); }
    public List<String> strs() { return map(JsonValue::str); }

    /** A copy with these keys set: lay.with("dim", 90). */
    public JsonValue with(Object... pairs) {
        JsonValue c = copy();
        for (int i = 0; i < pairs.length; i += 2) c.put((String) pairs[i], pairs[i + 1]);
        return c;
    }

    public JsonValue without(String... keys) {
        JsonValue c = copy();
        for (String k : keys) c.map().remove(k);
        return c;
    }

    public JsonValue copy() { return new JsonValue(deep(v)); }

    private static Object deep(Object o) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> out = new LinkedHashMap<>();
            m.forEach((k, x) -> out.put((String) k, deep(x)));
            return out;
        }
        if (o instanceof List<?> l) {
            List<Object> out = new ArrayList<>();
            for (Object x : l) out.add(deep(x));
            return out;
        }
        return o;
    }

    public JsonValue put(String key, Object value) { map().put(key, plain(value)); return this; }
    public JsonValue set(int i, Object value) { items().set(i < 0 ? items().size() + i : i, plain(value)); return this; }
    public JsonValue add(Object value) { items().add(plain(value)); return this; }
    public JsonValue remove(String key) { map().remove(key); return this; }

    /** The JSON text. */
    @Override public String toString() { return JsonText.write(v); }

    private String shortText() {
        String s = toString();
        return s.length() > 600 ? s.substring(0, 600) + "…" : s;
    }

    @Override public boolean equals(Object o) { return o instanceof JsonValue j && same(v, j.v); }
    @Override public int hashCode() { return v instanceof Number n ? Double.hashCode(n.doubleValue()) : v == null ? 0 : v.hashCode(); }
}
