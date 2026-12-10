package pixelstudios.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A small JSON reader/writer (the JDK has none). Objects become LinkedHashMap, arrays ArrayList,
 *  numbers Long (no fraction or exponent) or Double, plus String, Boolean and null. */
public final class Json {
    private Json() {}

    // ------------------------------------------------------------ reading
    public static Object parse(String s) {
        Parser p = new Parser(s);
        p.ws();
        Object v = p.value();
        p.ws();
        if (p.i != s.length()) throw new IllegalArgumentException("Extra text after JSON at " + p.i);
        return v;
    }

    public static Map<String, Object> parseObject(String s) {
        Object v = parse(s);
        if (!(v instanceof Map)) throw new IllegalArgumentException("Expected a JSON object");
        return U.map(v);
    }

    private static final class Parser {
        final String s;
        int i;

        Parser(String s) { this.s = s; }

        void ws() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        IllegalArgumentException err(String m) { return new IllegalArgumentException(m + " at " + i); }

        /** (code review 2026-12-02 #33) how deep the lists and objects go: a very deep one would overflow the stack. */
        int depth;
        static final int MAX_DEPTH = 200;

        Object value() {
            if (i >= s.length()) throw err("Unexpected end");
            char c0 = s.charAt(i);
            if (c0 == '{' || c0 == '[') {
                if (++depth > MAX_DEPTH) throw err("Nested too deeply");
                try { return c0 == '{' ? object() : array(); } finally { depth--; }
            }
            return switch (c0) {
                case '"' -> string();
                case 't' -> { expect("true"); yield Boolean.TRUE; }
                case 'f' -> { expect("false"); yield Boolean.FALSE; }
                case 'n' -> { expect("null"); yield null; }
                default -> number();
            };
        }

        void expect(String w) {
            if (!s.startsWith(w, i)) throw err("Expected " + w);
            i += w.length();
        }

        Map<String, Object> object() {
            Map<String, Object> m = new LinkedHashMap<>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == '}') { i++; return m; }
            while (true) {
                ws();
                if (i >= s.length() || s.charAt(i) != '"') throw err("Expected key");
                String k = string();
                ws();
                if (i >= s.length() || s.charAt(i) != ':') throw err("Expected :");
                i++;
                ws();
                m.put(k, value());
                ws();
                if (i >= s.length()) throw err("Unexpected end");
                char c = s.charAt(i++);
                if (c == '}') return m;
                if (c != ',') throw err("Expected , or }");
            }
        }

        List<Object> array() {
            List<Object> a = new ArrayList<>();
            i++;
            ws();
            if (i < s.length() && s.charAt(i) == ']') { i++; return a; }
            while (true) {
                ws();
                a.add(value());
                ws();
                if (i >= s.length()) throw err("Unexpected end");
                char c = s.charAt(i++);
                if (c == ']') return a;
                if (c != ',') throw err("Expected , or ]");
            }
        }

        String string() {
            StringBuilder b = new StringBuilder();
            i++;
            while (true) {
                if (i >= s.length()) throw err("Unterminated string");
                char c = s.charAt(i++);
                if (c == '"') return b.toString();
                if (c != '\\') { b.append(c); continue; }
                if (i >= s.length()) throw err("Unterminated string");
                char e = s.charAt(i++);
                switch (e) {
                    case '"' -> b.append('"');
                    case '\\' -> b.append('\\');
                    case '/' -> b.append('/');
                    case 'b' -> b.append('\b');
                    case 'f' -> b.append('\f');
                    case 'n' -> b.append('\n');
                    case 'r' -> b.append('\r');
                    case 't' -> b.append('\t');
                    case 'u' -> {
                        if (i + 4 > s.length()) throw err("Bad \\u escape");
                        b.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                        i += 4;
                    }
                    default -> throw err("Bad escape");
                }
            }
        }

        Object number() {
            int start = i;
            if (i < s.length() && s.charAt(i) == '-') i++;
            boolean frac = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (Character.isDigit(c)) i++;
                else if (c == '.' || c == 'e' || c == 'E' || ((c == '-' || c == '+') && frac)) { frac = true; i++; }
                else break;
            }
            String t = s.substring(start, i);
            if (t.isEmpty() || t.equals("-")) throw err("Bad value");
            if (!frac) {
                try { return Long.parseLong(t); } catch (NumberFormatException ignored) { /* too big: use a double */ }
            }
            try { return Double.parseDouble(t); } catch (NumberFormatException e) { throw err("Bad number"); }
        }
    }

    // ------------------------------------------------------------ writing
    /** A deep copy (maps, lists and values), through its text. */
    public static Map<String, Object> copy(Map<String, Object> v) {
        return v == null ? null : parse(write(v)) instanceof Map<?, ?> m ? U.map(m) : null;
    }

    public static String write(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v, -1, 0);
        return b.toString();
    }

    /** Form used for files: two-space indent, non-ASCII kept as is. */
    public static String pretty(Object v) {
        StringBuilder b = new StringBuilder();
        write(b, v, 2, 0);
        return b.append('\n').toString();
    }

    private static void write(StringBuilder b, Object v, int indent, int depth) {
        if (v == null) b.append("null");
        else if (v instanceof String s) str(b, s);
        else if (v instanceof Boolean || v instanceof Integer || v instanceof Long) b.append(v);
        else if (v instanceof Double d) b.append(d.isNaN() || d.isInfinite() ? "null" : d.toString());
        else if (v instanceof Number n) b.append(n);
        else if (v instanceof Map<?, ?> m) {
            if (m.isEmpty()) { b.append("{}"); return; }
            b.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> e : m.entrySet()) {
                if (!first) b.append(',');
                first = false;
                nl(b, indent, depth + 1);
                str(b, String.valueOf(e.getKey()));
                b.append(indent >= 0 ? ": " : ":");
                write(b, e.getValue(), indent, depth + 1);
            }
            nl(b, indent, depth);
            b.append('}');
        } else if (v instanceof Iterable<?> it) {
            if (!it.iterator().hasNext()) { b.append("[]"); return; }
            b.append('[');
            boolean first = true;
            for (Object o : it) {
                if (!first) b.append(',');
                first = false;
                nl(b, indent, depth + 1);
                write(b, o, indent, depth + 1);
            }
            nl(b, indent, depth);
            b.append(']');
        } else str(b, v.toString());
    }

    private static void nl(StringBuilder b, int indent, int depth) {
        if (indent < 0) return;
        b.append('\n').append(" ".repeat(indent * depth));
    }

    private static void str(StringBuilder b, String s) {
        b.append('"');
        for (int k = 0; k < s.length(); k++) {
            char c = s.charAt(k);
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                case '\b' -> b.append("\\b");
                case '\f' -> b.append("\\f");
                default -> {
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
                }
            }
        }
        b.append('"');
    }
}
