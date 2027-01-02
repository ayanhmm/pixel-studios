package pixelstudios.catalog;

import pixelstudios.config.Lists;
import pixelstudios.store.AlertLimits;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * (2027-01-01, the owner: "warnings in config files … the page and the server read the same wording and limits") The studio's
 * alerts, as the list {@code configs/lists/warnings/} (and an add-on's of the same name) has them: each one's id, name (the
 * kind that is saved when it's turned off, so it never changes), group, wording with {placeholders}, limits, must fix or only a
 * hint, on or off at first, and the fix its button does. The facts a rule may use are named there too, each with its unit.
 *
 * <p>A warning is either worked out by its code ({@code "check": "code"}, found by its id) or by a rule, a plain condition over
 * the facts: {@code {"fact": f, "more_than" | "less_than" | "is" | "is_not" | "is_missing": value}}, joined with
 * {@code {"all": [...]}} or {@code {"any": [...]}}. A value may name one of the warning's limits: {@code {"limit": "seconds"}}.
 * Nothing in the file is ever run as code. Rules need no drawing, so they run on the server only and the page shows its answer.
 *
 * <p>An entry that is wrong (an unknown fact, a value of the wrong kind) fails the {@code warning_list} test; in the running
 * studio it is skipped, with one line in the log.
 */
public final class WarningList {
    private WarningList() {}

    public static final String LIST = "warnings", CHECK_CODE = "code", WHERE_PAGE = "page";
    private static final Set<String> OPS = Set.of("more_than", "less_than", "is", "is_not", "is_missing");
    private static final Set<String> KINDS = Set.of("yes_no", "number", "text");
    private static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9-]*"), HOLE = Pattern.compile("\\{([a-z_]+)}");
    private static final Set<String> SAID = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /** The whole list as read: {facts, groups, warnings}. */
    public static Map<String, Object> all() { return Lists.get(LIST); }

    /** Every warning entry, in order. */
    public static List<Map<String, Object>> warnings() { return Util.maps(all().get("warnings")); }

    /** The facts by name. */
    public static Map<String, Map<String, Object>> facts() {
        Map<String, Map<String, Object>> out = new LinkedHashMap<>();
        for (Map<String, Object> f : Util.maps(all().get("facts"))) out.put(Util.str(f, Keys.NAME), f);
        return out;
    }

    /** One warning's entry, or null (said once in the log: code naming an id the list hasn't got). */
    public static Map<String, Object> def(String id) {
        for (Map<String, Object> w : warnings()) if (Util.str(w, Keys.ID).equals(id)) return w;
        if (SAID.add("id " + id)) Log.warn("Warnings: no entry \"" + id + "\" in lists/warnings/");
        return null;
    }

    /** Its name (the kind the page shows and a turned-off alert saves). */
    public static String name(String id) { Map<String, Object> d = def(id); return d == null ? id : Util.str(d, Keys.NAME); }
    public static boolean mustFix(String id) { Map<String, Object> d = def(id); return d != null && Util.truthy(d, "must_fix"); }
    /** On at first (an alert that starts off shows only once the owner turns it on). */
    public static boolean on(String id) { Map<String, Object> d = def(id); return d == null || !Boolean.FALSE.equals(d.get(Keys.ON)); }

    /** One of its limits, or the fallback when the list hasn't got it. */
    public static double limit(String id, String name, double fallback) {
        Object v = Util.map(limits(id).get(name)).get("value");
        return v instanceof Number n ? n.doubleValue() : fallback;
    }

    /** (2027-01-02) Its limits as they count now: a value the owner set in Site Settings (user-data) wins over the list's,
     *  when the list lets that limit change (it has a min and a max) and the value is between them. */
    public static Map<String, Object> limits(String id) {
        Map<String, Object> d = def(id);
        Map<String, Object> out = new LinkedHashMap<>();
        if (d == null) return out;
        for (Map.Entry<String, Object> e : Util.map(d.get("limits")).entrySet()) {
            Map<String, Object> l = new LinkedHashMap<>(Util.map(e.getValue()));
            Double own = AlertLimits.get(id, e.getKey());
            if (own != null && limitError(id, e.getKey(), own) == null) l.put("value", own);
            out.put(e.getKey(), l);
        }
        return out;
    }

    /** Why the owner can't give this limit this value; null when it's fine. */
    public static String limitError(String id, String name, Object value) {
        Map<String, Object> l = Util.map(Util.map(Util.map(def(id)).get("limits")).get(name));
        if (!(l.get("min") instanceof Number lo) || !(l.get("max") instanceof Number hi)) return "the alert " + id + " has no limit " + name + " that can be changed";
        if (!(value instanceof Number v) || !Double.isFinite(v.doubleValue()) || v.doubleValue() < lo.doubleValue() || v.doubleValue() > hi.doubleValue())
            return name + " of " + name(id) + " is a number from " + show(lo) + " to " + show(hi);
        return null;
    }

    /** Its wording with the placeholders filled: text(id, vars) for one wording, text(id, form, vars) for one of its forms. */
    public static String text(String id, Map<String, ?> vars) { return text(id, "", vars); }

    public static String text(String id, String form, Map<String, ?> vars) {
        Map<String, Object> d = def(id);
        if (d == null) return "";
        Object t = d.get(Keys.TEXT);
        String raw = t instanceof Map<?, ?> m ? String.valueOf(m.containsKey(form) ? m.get(form) : m.values().iterator().next()) : String.valueOf(t);
        return fill(id, raw, vars, limits(id));
    }

    /** A warning as the alerts lists have it: {kind, text, alert (its id), must_fix}. vars: name, value, name, value… */
    public static Map<String, Object> warn(String id, String form, Object... vars) {
        Map<String, Object> v = new LinkedHashMap<>();
        for (int i = 0; i + 1 < vars.length; i += 2) v.put(String.valueOf(vars[i]), vars[i + 1]);
        return Util.obj(Keys.KIND, name(id), Keys.TEXT, text(id, form, v), "alert", id, "must_fix", mustFix(id));
    }

    static String fill(String id, String raw, Map<String, ?> vars, Map<String, Object> limits) {
        Matcher m = HOLE.matcher(raw);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String k = m.group(1);
            Object v = vars != null && vars.containsKey(k) ? vars.get(k) : limits.containsKey(k) ? Util.map(limits.get(k)).get("value") : null;
            if (v == null && SAID.add(id + "{" + k + "}")) Log.warn("Warnings: " + id + " has nothing for {" + k + "}");
            m.appendReplacement(sb, Matcher.quoteReplacement(v == null ? m.group() : show(v)));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    /** A value as the wording shows it: a whole number without ".0", any other as short as it reads (as the page's String(n)). */
    public static String show(Object v) {
        if (v instanceof Number n) {
            double d = n.doubleValue();
            if (d == Math.rint(d) && Math.abs(d) < 1e15) return Long.toString((long) d);
            return BigDecimal.valueOf(d).round(new java.math.MathContext(12)).stripTrailingZeros().toPlainString();
        }
        return String.valueOf(v);
    }

    /** The ids of the rule-checked warnings of a group that hold for these facts, in the list's order (wrong entries left out). */
    public static List<String> holding(String group, Map<String, ?> facts) {
        List<String> out = new ArrayList<>();
        Map<String, Map<String, Object>> known = facts();
        for (Map<String, Object> w : warnings()) {
            if (w.get("rule") == null || !Util.str(w, "group").equals(group)) continue;
            String id = Util.str(w, Keys.ID);
            List<String> bad = new ArrayList<>();
            checkRule(id, w.get("rule"), known, Util.map(w.get("limits")), bad);
            if (!bad.isEmpty()) { if (SAID.add("bad " + id)) Log.warn("Warnings: " + id + " is skipped: " + bad.get(0)); continue; }
            if (holds(w.get("rule"), facts, Util.map(w.get("limits")))) out.add(id);
        }
        return out;
    }

    /** Whether a rule holds. A fact that isn't given is missing: only is_missing can be true of it. */
    static boolean holds(Object rule, Map<String, ?> facts, Map<String, Object> limits) {
        Map<String, Object> r = Util.map(rule);
        if (r.containsKey("all")) { for (Object o : Util.list(r.get("all"))) if (!holds(o, facts, limits)) return false; return true; }
        if (r.containsKey("any")) { for (Object o : Util.list(r.get("any"))) if (holds(o, facts, limits)) return true; return false; }
        Object have = facts.get(Util.str(r, "fact"));
        for (String op : OPS) {
            if (!r.containsKey(op)) continue;
            Object want = r.get(op) instanceof Map<?, ?> m && m.get("limit") != null ? Util.map(limits.get(String.valueOf(m.get("limit")))).get("value") : r.get(op);
            return switch (op) {
                case "is_missing" -> (have == null) == Boolean.TRUE.equals(want);
                case "more_than" -> have instanceof Number a && want instanceof Number b && a.doubleValue() > b.doubleValue();
                case "less_than" -> have instanceof Number a && want instanceof Number b && a.doubleValue() < b.doubleValue();
                case "is" -> have != null && same(have, want);
                default -> have != null && !same(have, want);
            };
        }
        return false;
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number x && b instanceof Number y) return x.doubleValue() == y.doubleValue();
        return a.equals(b);
    }

    // ------------------------------------------------------------ what is wrong with the list (the warning_list test)

    /** Everything wrong with the list, one line each; empty when it is whole. */
    public static List<String> problems() { return problems(all()); }

    /** The same for a list as read (a test's made-up one too). */
    public static List<String> problems(Map<String, Object> all) {
        List<String> out = new ArrayList<>();
        Map<String, Map<String, Object>> known = new LinkedHashMap<>();
        for (Map<String, Object> f : Util.maps(all.get("facts"))) {
            String n = Util.str(f, Keys.NAME);
            if (!n.matches("[a-z_]+")) out.add("fact \"" + n + "\": a name is small letters and _");
            if (known.put(n, f) != null) out.add("fact \"" + n + "\" is named twice");
            if (!KINDS.contains(Util.str(f, Keys.KIND))) out.add("fact " + n + ": kind is yes_no, number or text");
            if (Util.str(f, "unit").isBlank() || Util.str(f, "about").isBlank()) out.add("fact " + n + " needs a unit and an about");
        }
        Set<String> groups = new LinkedHashSet<>();
        for (Map<String, Object> g : Util.maps(all.get("groups"))) groups.add(Util.str(g, Keys.ID));
        Set<String> ids = new LinkedHashSet<>();
        for (Map<String, Object> w : Util.maps(all.get("warnings"))) {
            String id = Util.str(w, Keys.ID), at = "warning " + id + ": ";
            if (!ID.matcher(id).matches()) out.add(at + "an id is small letters, digits and -");
            if (!ids.add(id)) out.add(at + "the id is used twice");
            if (Util.str(w, Keys.NAME).isBlank()) out.add(at + "it has no name");
            if (!groups.contains(Util.str(w, "group"))) out.add(at + "its group isn't one of the groups");
            if (!(w.get("must_fix") instanceof Boolean) || !(w.get(Keys.ON) instanceof Boolean)) out.add(at + "must_fix and on are true or false");
            Object t = w.get(Keys.TEXT);
            boolean textOk = t instanceof String s ? !s.isBlank() : t instanceof Map<?, ?> m && !m.isEmpty() && m.values().stream().allMatch(v -> v instanceof String s && !s.isBlank());
            if (!textOk) out.add(at + "text is words, or an object of words for each form");
            String where = Util.str(w, "where");
            if (!where.isEmpty() && !where.equals(WHERE_PAGE) && !where.equals("server")) out.add(at + "where is server or page");
            Map<String, Object> limits = Util.map(w.get("limits"));
            for (Map.Entry<String, Object> l : limits.entrySet()) {
                Map<String, Object> x = Util.map(l.getValue());
                if (!(x.get("value") instanceof Number) || Util.str(x, "unit").isBlank() || Util.str(x, "about").isBlank()) out.add(at + "limit " + l.getKey() + " needs a number value, a unit and an about");
                boolean lo = x.containsKey("min"), hi = x.containsKey("max");   // (2027-01-02) one the owner may change in Site Settings, between these
                if (lo != hi || lo && !(x.get("min") instanceof Number a && x.get("max") instanceof Number b && x.get("value") instanceof Number v && a.doubleValue() <= v.doubleValue() && v.doubleValue() <= b.doubleValue()))
                    out.add(at + "limit " + l.getKey() + " has a min and a max together (numbers, with its value between them), or neither");
            }
            boolean code = CHECK_CODE.equals(Util.str(w, "check"));
            if (code == (w.get("rule") != null)) out.add(at + "it has either \"check\": \"code\" or a rule, not both or neither");
            if (w.get("rule") != null) {
                if (WHERE_PAGE.equals(where)) out.add(at + "a rule runs on the server only");
                checkRule(id, w.get("rule"), known, limits, out);
                if (t != null) for (String hole : holes(t)) if (!known.containsKey(hole) && !limits.containsKey(hole)) out.add(at + "{" + hole + "} is neither a fact nor one of its limits");
            }
            if (w.get("fix") != null && !(w.get("fix") instanceof String f && ID.matcher(f).matches())) out.add(at + "fix names the fix by its id");
        }
        return out;
    }

    static Set<String> holes(Object text) {
        Set<String> out = new LinkedHashSet<>();
        List<Object> all = text instanceof Map<?, ?> m ? new ArrayList<>(m.values()) : List.of(text);
        for (Object o : all) { Matcher m = HOLE.matcher(String.valueOf(o)); while (m.find()) out.add(m.group(1)); }
        return out;
    }

    private static void checkRule(String id, Object rule, Map<String, Map<String, Object>> known, Map<String, Object> limits, List<String> out) {
        String at = "warning " + id + ": ";
        if (!(rule instanceof Map<?, ?>)) { out.add(at + "a rule is an object"); return; }
        Map<String, Object> r = Util.map(rule);
        for (String join : List.of("all", "any")) if (r.containsKey(join)) {
            if (r.size() != 1 || !(r.get(join) instanceof List<?> l) || l.isEmpty()) { out.add(at + join + " is a list of rules, alone"); return; }
            for (Object o : l) checkRule(id, o, known, limits, out);
            return;
        }
        String fact = Util.str(r, "fact");
        Map<String, Object> f = known.get(fact);
        if (f == null) { out.add(at + "the fact \"" + fact + "\" isn't one of the facts"); return; }
        List<String> ops = r.keySet().stream().filter(OPS::contains).toList();
        if (ops.size() != 1 || r.size() != 2) { out.add(at + "a rule on " + fact + " has one of more_than, less_than, is, is_not, is_missing"); return; }
        String op = ops.get(0), kind = Util.str(f, Keys.KIND);
        Object v = r.get(op);
        if (v instanceof Map<?, ?> m) {
            if (m.size() != 1 || !(m.get("limit") instanceof String n) || !(Util.map(limits.get(n)).get("value") instanceof Number)) out.add(at + "a value names one of its own limits: {\"limit\": name}");
            else if (!kind.equals("number") || !(op.equals("more_than") || op.equals("less_than"))) out.add(at + "a limit is compared with a number fact (more_than, less_than)");
            return;
        }
        boolean ok = switch (op) {
            case "is_missing" -> v instanceof Boolean;
            case "more_than", "less_than" -> kind.equals("number") && v instanceof Number;
            default -> kind.equals("yes_no") ? v instanceof Boolean : kind.equals("number") ? v instanceof Number : v instanceof String;
        };
        if (!ok) out.add(at + op + " on " + fact + " (" + kind + ") has a value of the wrong kind");
    }
}
