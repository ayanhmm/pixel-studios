package pixelstudios.addons.voicestudio;

import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Map;

/** ABC notation: reading a metre, a fraction, a tempo, a note's length and pitch. */
public final class AbcValues {
    private AbcValues() {}

    static final class Fraction {
        long n, d;
        Fraction(long n, long d) { this.n = n; this.d = d; }
        double v() { return (double) n / d; }
    }
    static double meter(String v, int ln) {
        if (v.equals("C")) return 1;
        if (v.equals("C|")) return 1;
        if (v.equalsIgnoreCase("none")) return 1;
        Fraction f = fraction(v, ln, "M:");
        return f.v();
    }
    static Fraction fraction(String v, int ln, String what) {
        Matcher m = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)").matcher(v.strip());
        if (!m.matches() || Long.parseLong(m.group(2)) == 0 || Long.parseLong(m.group(1)) == 0) throw new IllegalArgumentException("line " + ln + ": " + what + " is a fraction like 1/8 or 4/4");
        return new Fraction(Long.parseLong(m.group(1)), Long.parseLong(m.group(2)));
    }
    /** Q: 1/4=120, 1/8=200, or just 120 (quarter notes a minute); returned as quarter notes a minute. */
    static double tempo(String v, int ln) {
        String s = v.replaceAll("\"[^\"]*\"", "").strip();
        Matcher m = Pattern.compile("(?:(\\d+)\\s*/\\s*(\\d+)\\s*=\\s*)?(\\d+)").matcher(s);
        if (!m.matches()) throw new IllegalArgumentException("line " + ln + ": Q: is like 1/4=120 or 120");
        double n = Double.parseDouble(m.group(3)), beat = m.group(1) == null ? 0.25 : Double.parseDouble(m.group(1)) / Double.parseDouble(m.group(2));
        if (n <= 0 || beat <= 0) throw new IllegalArgumentException("line " + ln + ": Q: needs a positive tempo");
        return n * beat / 0.25;
    }
    /** A note's length after position i: 2, /2, 3/2, //, as a multiple of the unit; out[0] = 1 when something was read, out[1] its end. */
    static Fraction length(String s, int i, int[] out) {
        int j = i;
        long num = 1, den = 1;
        boolean any = false;
        int d0 = j;
        while (j < s.length() && Character.isDigit(s.charAt(j))) j++;
        if (j > d0) { num = Long.parseLong(s.substring(d0, j)); any = true; }
        int slashes = 0;
        while (j < s.length() && s.charAt(j) == '/') { slashes++; j++; any = true; }
        if (slashes > 0) {
            int d1 = j;
            while (j < s.length() && Character.isDigit(s.charAt(j))) j++;
            den = j > d1 ? Long.parseLong(s.substring(d1, j)) : (long) Math.pow(2, slashes);
            if (j > d1 && slashes > 1) den = (long) Math.pow(2, slashes - 1) * den;
        }
        if (num > 64 || den > 64 || den == 0) throw new IllegalArgumentException("a note length is a small multiple or fraction like 2, /2, 3/2");
        out[0] = any ? 1 : 0; out[1] = j;
        return new Fraction(num, den);
    }
    /** A pitch at position i: accidentals, a letter, octave marks. Returns {midi, endIndex} or null when there is no note here. */
    static int[] pitch(String s, int i, int[] keyAcc, Map<String, Integer> bar, int ln) {
        int j = i, a = 0;
        boolean explicit = false;
        while (j < s.length() && "^_=".indexOf(s.charAt(j)) >= 0) {
            char c = s.charAt(j);
            if (c == '^') a++; else if (c == '_') a--; else a = 0;
            explicit = true; j++;
        }
        if (j >= s.length() || "ABCDEFGabcdefg".indexOf(s.charAt(j)) < 0) { if (explicit) throw new IllegalArgumentException("line " + ln + ": an accidental needs a note after it"); return null; }
        char l = s.charAt(j++);
        int idx = "CDEFGAB".indexOf(Character.toUpperCase(l)), octave = Character.isLowerCase(l) ? 5 : 4;
        while (j < s.length() && (s.charAt(j) == '\'' || s.charAt(j) == ',')) { octave += s.charAt(j) == '\'' ? 1 : -1; j++; }
        String key = idx + ":" + octave;
        int acc;
        if (explicit) { acc = a; bar.put(key, a); } else acc = bar.getOrDefault(key, keyAcc[idx]);
        int midi = 12 * (octave + 1) + AbcKeys.PC[idx] + acc;
        return new int[]{midi, j};
    }
}
