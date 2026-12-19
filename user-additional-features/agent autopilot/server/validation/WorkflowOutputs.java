package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A step's output checked against its output schema (2026-12-19): the gate a step passes before the next one starts. Also
 * how a condition node reads an output (decide).
 */
public final class WorkflowOutputs {
    private WorkflowOutputs() {}

    static final int MOST = 60_000;

    /** What is wrong with an output, one line per field; empty when it matches. Fields the schema doesn't name are refused too. */
    public static List<String> problems(List<Map<String, Object>> schema, Map<String, Object> out) {
        List<String> bad = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (Map<String, Object> f : schema) names.add(Util.str(f, Keys.NAME));
        for (String k : out.keySet()) if (!names.contains(k)) bad.add(k + ": not a field of this output (its fields: " + String.join(", ", names) + ")");
        for (Map<String, Object> f : schema) {
            String name = Util.str(f, Keys.NAME), type = Util.str(f, Keys.TYPE);
            Object v = out.get(name);
            if (v == null || (v instanceof String s && s.isBlank()) || (v instanceof List<?> l && l.isEmpty())) {
                if (Util.truthy(f, AutopilotKeys.REQUIRED)) bad.add(name + ": missing (required)");
                continue;
            }
            String why = switch (type) {
                case "number" -> v instanceof Number ? null : "a number";
                case "boolean" -> v instanceof Boolean ? null : "true or false";
                case "list" -> v instanceof List<?> ? null : "a list";
                case "id" -> v instanceof String s && s.strip().matches("[a-z][a-z0-9]{0,11}-[a-z0-9]{2,12}") ? null : "a studio id such as img-1a2b3c or r-1a2b3c";
                default -> v instanceof String ? null : "text";
            };
            if (why != null) bad.add(name + ": should be " + why + ", not " + Util.cut(Json.write(v), 60));
        }
        if (Json.write(out).length() > MOST) bad.add("the output is too long (over " + MOST + " characters): hand over ids and short text, not whole documents");
        return bad;
    }

    /** The output with only the schema's fields, text stripped. */
    public static Map<String, Object> keep(List<Map<String, Object>> schema, Map<String, Object> out) {
        Map<String, Object> k = new LinkedHashMap<>();
        for (Map<String, Object> f : schema) {
            Object v = out.get(Util.str(f, Keys.NAME));
            if (v != null) k.put(Util.str(f, Keys.NAME), v instanceof String s ? s.strip() : v);
        }
        return k;
    }

    /** A condition: field of an output compared with a value. A missing field is empty (so is_empty is true). */
    public static boolean decide(Map<String, Object> output, String field, String op, String value) {
        Object v = output == null ? null : output.get(field);
        String s = v == null ? "" : v instanceof String t ? t.strip() : Json.write(v);
        String want = value == null ? "" : value.strip();
        boolean empty = v == null || s.isEmpty() || (v instanceof List<?> l && l.isEmpty());
        return switch (op) {
            case "is_empty" -> empty;
            case "not_empty" -> !empty;
            case "contains" -> v instanceof List<?> l ? l.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(want)) : s.toLowerCase(Locale.ROOT).contains(want.toLowerCase(Locale.ROOT));
            case "more_than" -> number(v) > number(want);
            case "less_than" -> number(v) < number(want);
            case "is_not" -> !same(v, s, want);
            default -> same(v, s, want);
        };
    }

    private static boolean same(Object v, String s, String want) {
        if (v instanceof Boolean b) return b == List.of("true", "yes", "1").contains(want.toLowerCase(Locale.ROOT));
        if (v instanceof Number n) return number(n) == number(want);
        return s.equalsIgnoreCase(want);
    }

    private static double number(Object o) {
        if (o instanceof Number n) return n.doubleValue();
        try { return Double.parseDouble(String.valueOf(o).strip()); } catch (NumberFormatException e) { return Double.NaN; }
    }
}
