package pixelstudios.addons.voicestudio.validation;

import java.util.List;
import java.util.Locale;
import java.util.Map;

/** A number within its range, or a word from its list: what is wrong is an IllegalArgumentException. */
public final class Values {
    private Values() {}

    public static double num(Map<String, Object> m, String k, double lo, double hi, double dflt) {
        if (m.get(k) == null) return dflt;
        if (!(m.get(k) instanceof Number n) || n.doubleValue() < lo || n.doubleValue() > hi) throw new IllegalArgumentException(k + " is " + fmt(lo) + " to " + fmt(hi));
        return n.doubleValue();
    }
    public static String pick(Map<String, Object> m, String k, List<String> ok) {
        String v = m.get(k) == null ? ok.get(0) : String.valueOf(m.get(k));
        if (!ok.contains(v)) throw new IllegalArgumentException(k + " is " + String.join(", ", ok));
        return v;
    }
    public static String fmt(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v); }
}
