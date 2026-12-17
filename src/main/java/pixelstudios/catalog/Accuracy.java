package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * (2026-12-17, owner) One accuracy value for a Catalog item, from its accuracy scores, for filtering the Catalog and Auto-pilot.
 *
 * <p>Each score is put on a 0 to 100 scale first: its own {@code scale} when it gives one ("0-1", "0-10", "0-100", "1-5"),
 * otherwise by size (up to 1 is times 100, up to 10 times 10, up to 100 as it is; more than that is left out). Scores
 * marked {@code invalid} are left out.</p>
 *
 * <p>The value is the average of the scores unless a formula is given. A formula is a small sum, never run as code:
 * numbers, {@code + - * /}, brackets, and these names:
 * {@code avg} (or {@code average}), {@code min} (or {@code lowest}), {@code max} (or {@code highest}), {@code latest},
 * {@code count}, {@code user} (the average of the owner's own scores), {@code scorers} (the average of the other scorers),
 * {@code by("scorer id or name")} (the average of that scorer's scores), {@code either(a, b, …)} (the first that has a
 * value), {@code min(a, b, …)} and {@code max(a, b, …)}. A part with no scores has no value, and a sum with a part that
 * has no value has none either: an item with no value is "unscored". The same rules are in the page's
 * {@code static/js/catalog/accuracy.js}.</p>
 */
public final class Accuracy {
    private Accuracy() {}

    /** The scorer id of the owner's own scores. */
    public static final String USER = "user";

    /** One score on the 0 to 100 scale, or null when it has none or it can't be read. */
    public static Double percent(Map<String, Object> entry) {
        if (entry == null || Util.truthy(entry, CatalogKeys.INVALID) || !(entry.get(Keys.SCORE) instanceof Number n)) return null;
        double s = n.doubleValue();
        if (Double.isNaN(s) || s < 0) return null;
        String scale = Util.str(entry, Keys.SCALE).replace(" ", "").toLowerCase(Locale.ROOT);
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^(-?\\d+(?:\\.\\d+)?)(?:-|to|–|/)(\\d+(?:\\.\\d+)?)$").matcher(scale);
        double v;
        if (m.find()) {
            double lo = Double.parseDouble(m.group(1)), hi = Double.parseDouble(m.group(2));
            if (hi <= lo) return null;
            v = (s - lo) / (hi - lo) * 100;
        } else if (scale.matches("^\\d+(\\.\\d+)?$") && Double.parseDouble(scale) > 0) v = s / Double.parseDouble(scale) * 100;
        else if (s <= 1) v = s * 100;
        else if (s <= 10) v = s * 10;
        else if (s <= 100) v = s;
        else return null;
        return Math.max(0, Math.min(100, Math.round(v * 10) / 10.0));
    }

    /** The item's value with the formula (blank: the average); null when unscored. Throws IllegalArgumentException on a bad formula. */
    public static Double value(Map<String, Object> item, String formula) {
        return new Parser(formula == null || formula.isBlank() ? "avg" : formula, Util.maps(item == null ? null : item.get(Keys.ACCURACY))).run();
    }

    /** Null when the formula reads, otherwise what is wrong with it. */
    public static String check(String formula) {
        try { new Parser(formula == null || formula.isBlank() ? "avg" : formula, List.of()).run(); return null; }
        catch (IllegalArgumentException e) { return e.getMessage(); }
    }

    /** Whether an item passes a minimum (0 to 100; null or 0 keeps everything); unscored items pass unless {@code dropUnscored}. */
    public static boolean passes(Map<String, Object> item, Double min, String formula, boolean dropUnscored) {
        if (min == null || min <= 0) return !dropUnscored || value(item, formula) != null;
        Double v = value(item, formula);
        return v == null ? !dropUnscored : v >= min;
    }

    /** The minimum from a request: a number from 0 to 100 (a percent sign is fine), or null. */
    public static Double min(Object raw) {
        if (raw instanceof Number n) return Math.max(0, Math.min(100, n.doubleValue()));
        String s = raw == null ? "" : String.valueOf(raw).replace("%", "").strip();
        if (s.isEmpty()) return null;
        try { return Math.max(0, Math.min(100, Double.parseDouble(s))); } catch (NumberFormatException e) { throw new IllegalArgumentException("min_accuracy is a number from 0 to 100."); }
    }

    private static final class Parser {
        private final String s;
        private final List<Map<String, Object>> all;
        private int i;

        Parser(String s, List<Map<String, Object>> all) {
            if (s.length() > 300) throw new IllegalArgumentException("The formula is too long (300 characters at most).");
            this.s = s;
            this.all = all;
        }

        Double run() {
            Double v = sum();
            space();
            if (i < s.length()) throw bad("“" + s.substring(i, Math.min(s.length(), i + 12)) + "” isn't understood");
            return v == null ? null : Math.round(v * 10) / 10.0;
        }

        private IllegalArgumentException bad(String why) {
            return new IllegalArgumentException("Formula: " + why + ". Use avg, min, max, latest, count, user, scorers, by(\"scorer\"), either(a, b), numbers, + - * / and brackets.");
        }

        private void space() { while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++; }

        private boolean eat(char c) {
            space();
            if (i < s.length() && s.charAt(i) == c) { i++; return true; }
            return false;
        }

        private Double sum() {
            Double v = product();
            while (true) {
                if (eat('+')) { Double r = product(); v = v == null || r == null ? null : v + r; }
                else if (eat('-')) { Double r = product(); v = v == null || r == null ? null : v - r; }
                else return v;
            }
        }

        private Double product() {
            Double v = unary();
            while (true) {
                if (eat('*')) { Double r = unary(); v = v == null || r == null ? null : v * r; }
                else if (eat('/')) { Double r = unary(); v = v == null || r == null || r == 0 ? null : v / r; }
                else return v;
            }
        }

        private Double unary() {
            if (eat('-')) { Double v = unary(); return v == null ? null : -v; }
            return atom();
        }

        private Double atom() {
            space();
            if (i >= s.length()) throw bad("it ends too soon");
            char c = s.charAt(i);
            if (c == '(') { i++; Double v = sum(); if (!eat(')')) throw bad("a bracket isn't closed"); return v; }
            if (Character.isDigit(c) || c == '.') {
                int a = i;
                while (i < s.length() && (Character.isDigit(s.charAt(i)) || s.charAt(i) == '.')) i++;
                try { return Double.parseDouble(s.substring(a, i)); } catch (NumberFormatException e) { throw bad("“" + s.substring(a, i) + "” isn't a number"); }
            }
            if (!Character.isLetter(c)) throw bad("“" + c + "” isn't understood");
            int a = i;
            while (i < s.length() && (Character.isLetterOrDigit(s.charAt(i)) || s.charAt(i) == '_')) i++;
            String name = s.substring(a, i).toLowerCase(Locale.ROOT);
            if (eat('(')) return call(name);
            return switch (name) {
                case "avg", "average" -> avg(scores(null));
                case "min", "lowest" -> fold(scores(null), true);
                case "max", "highest" -> fold(scores(null), false);
                case "latest" -> { List<Double> l = scores(null); yield l.isEmpty() ? null : l.get(0); }
                case "count" -> (double) scores(null).size();
                case "user" -> avg(scores(USER));
                case "scorers" -> avg(scores("!" + USER));
                default -> throw bad("“" + name + "” isn't a name it knows");
            };
        }

        private Double call(String name) {
            if (name.equals("by")) {
                space();
                if (i >= s.length() || (s.charAt(i) != '"' && s.charAt(i) != '\'')) throw bad("by takes a scorer in quotes, like by(\"Your score\")");
                char q = s.charAt(i++);
                int a = i;
                while (i < s.length() && s.charAt(i) != q) i++;
                if (i >= s.length()) throw bad("a quote isn't closed");
                String who = s.substring(a, i++);
                if (!eat(')')) throw bad("by( isn't closed");
                return avg(scores("=" + who));
            }
            List<Double> args = new ArrayList<>();
            boolean any = false, missing = false;
            if (!eat(')')) {
                do { Double v = sum(); any = true; if (v == null) missing = true; else args.add(v); } while (eat(','));
                if (!eat(')')) throw bad(name + "( isn't closed");
            }
            if (!any) throw bad(name + "() needs at least one value");
            return switch (name) {
                case "either", "first" -> args.isEmpty() ? null : args.get(0);   // the first that has a value (args holds only those)
                case "min", "lowest" -> missing ? null : fold(args, true);
                case "max", "highest" -> missing ? null : fold(args, false);
                case "avg", "average" -> missing ? null : avg(args);
                default -> throw bad("“" + name + "(” isn't a function it knows");
            };
        }

        /** The scores on 0 to 100, newest first: all (null), the owner's ("user"), the others ("!user") or one scorer ("=id or name"). */
        private List<Double> scores(String who) {
            List<Double> out = new ArrayList<>();
            for (Map<String, Object> e : all) {
                Double v = percent(e);
                if (v == null) continue;
                String by = Util.str(e, Keys.BY);
                if (who != null) {
                    if (who.equals(USER) && !by.equals(USER)) continue;
                    if (who.equals("!" + USER) && by.equals(USER)) continue;
                    if (who.startsWith("=")) {
                        String w = who.substring(1).strip();
                        if (!by.equalsIgnoreCase(w) && !Util.str(e, Keys.BY_NAME).equalsIgnoreCase(w)) continue;
                    }
                }
                out.add(v);
            }
            return out;
        }

        private static Double avg(List<Double> l) {
            if (l.isEmpty()) return null;
            double t = 0;
            for (double d : l) t += d;
            return t / l.size();
        }

        private static Double fold(List<Double> l, boolean low) {
            Double r = null;
            for (double d : l) r = r == null ? d : low ? Math.min(r, d) : Math.max(r, d);
            return r;
        }
    }
}
