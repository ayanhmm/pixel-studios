package pixelstudios.lipsync;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * (2026-12-11, owner) A spoken word's mouth shapes, in time with the voice. The shapes are the nine of Rhubarb Lip Sync's
 * scheme (MIT licence; only its naming is followed here, none of its code): A lips together (M, B, P), B slightly open
 * with the teeth together (most consonants, EE), C open (EH, AE), D wide open (AA), E slightly round (AO, ER), F puckered
 * (OO, W), G teeth on the lower lip (F, V), H the tongue up (L), X at rest (silence). A word's sounds share its time, a
 * vowel twice as long as a consonant; a vowel that glides (AY, OW…) is two shapes. Each word gets its shapes as
 * {at, shape}, at in seconds from the word's start, so the shapes move with the word wherever it is placed; the pages
 * close the mouth (X) in the pauses between words.
 */
public final class MouthShapes {
    private MouthShapes() {}

    /** The shapes, in Rhubarb's order. */
    public static final List<String> SHAPES = List.of("A", "B", "C", "D", "E", "F", "G", "H", "X");
    /** The shortest a shape is shown; a shorter one is left out (one frame at 30 a second). */
    public static final double SHORTEST = 1.0 / 30;
    /** Bump this when the rules change, so the saved shapes are worked out again. */
    public static final int VERSION = 3;   // 3 (2026-12-15): the shapes end at the voice's last sound
    private static final Set<String> VOWELS = Set.of("AA", "AE", "AH", "AO", "AW", "AY", "EH", "ER", "EY", "IH", "IY", "OW", "OY", "UH", "UW");

    /** The shape (or two, for a vowel that glides) of one sound; "" for one shaped by the sound after it (HH). */
    static String[] shapesOf(String sound) {
        return switch (sound) {
            case "P", "B", "M" -> new String[]{"A"};
            case "F", "V" -> new String[]{"G"};
            case "L" -> new String[]{"H"};
            case "W", "UW", "UH" -> new String[]{"F"};
            case "AO", "ER" -> new String[]{"E"};
            case "OW" -> new String[]{"E", "F"};
            case "OY" -> new String[]{"E", "B"};
            case "AA" -> new String[]{"D"};
            case "AW" -> new String[]{"D", "F"};
            case "AY" -> new String[]{"D", "B"};
            case "AE", "AH", "EH" -> new String[]{"C"};
            case "EY" -> new String[]{"C", "B"};
            case "HH" -> new String[]{""};
            default -> new String[]{"B"};   // IY, IH, Y, R and the other consonants: teeth near together
        };
    }

    /** One word's shapes over its length in seconds: [{at, shape}], at from the word's start. No sounds: open and close. */
    public static List<Map<String, Object>> word(List<String> sounds, double length) {
        List<String> shapes = new ArrayList<>();
        List<Integer> weight = new ArrayList<>();
        List<Boolean> vowel = new ArrayList<>();   // each shape: that of a vowel (or half of a gliding one)?
        for (String s : sounds) {
            String[] sh = shapesOf(s);
            int w = VOWELS.contains(s) ? 2 : 1;
            for (String x : sh) { shapes.add(x); weight.add(sh.length == 2 ? 1 : w); vowel.add(VOWELS.contains(s)); }
        }
        if (shapes.isEmpty()) { shapes.addAll(List.of("C", "B")); weight.addAll(List.of(1, 1)); vowel.addAll(List.of(false, false)); }
        for (int i = shapes.size() - 1; i >= 0; i--)   // an H sound takes the shape of what follows it (or before, at the end)
            if (shapes.get(i).isEmpty()) shapes.set(i, i + 1 < shapes.size() ? shapes.get(i + 1) : i > 0 ? shapes.get(i - 1) : "C");
        int total = weight.stream().mapToInt(Integer::intValue).sum();
        double len = Math.max(0, length), unit = len / Math.max(1, total), t = 0;
        // (review 2026-12-15) a word too quick for every sound's shape to be seen is carried by its vowels' (a consonant's is
        // left out): "pachchees" in 0.12 s was one closed-lips shape for the whole word, its vowels lost
        if (unit < SHORTEST && vowel.contains(true)) {
            for (int i = shapes.size() - 1; i >= 0; i--) if (!vowel.get(i)) { shapes.remove(i); weight.remove(i); vowel.remove(i); }
            total = weight.stream().mapToInt(Integer::intValue).sum();
            unit = len / Math.max(1, total);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < shapes.size(); i++) {
            double dur = unit * weight.get(i);
            String sh = shapes.get(i);
            Map<String, Object> last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && sh.equals(last.get(Keys.SHAPE))) { t += dur; continue; }   // the same shape goes on
            if (last != null && dur < SHORTEST && i < shapes.size() - 1) { t += dur; continue; }   // too short to see (the last one always shows)
            out.add(cue(t, sh));
            t += dur;
        }
        // the last shape too short to see: the one before it goes on instead (a word is never left without a shape)
        if (out.size() > 1 && len - Util.num(out.get(out.size() - 1), Keys.AT) < SHORTEST) out.remove(out.size() - 1);
        return out;
    }

    private static Map<String, Object> cue(double at, String shape) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put(Keys.AT, Math.round(at * 1000) / 1000.0);
        m.put(Keys.SHAPE, shape);
        return m;
    }

    /** Timed words ({word, start, end}) with each one's shapes added under "mouth"; the list itself is left as it was. */
    public static List<Map<String, Object>> words(List<Map<String, Object>> words, String language, Map<String, String[]> dict) {
        return words(words, language, dict, null);
    }

    /** The same, over each word's length of sound (seconds from its start, the audio's last sound) when it is given:
     *  the shapes end there, and the word gets it under "mouth_len". A word with no sound at all gets no shapes. */
    public static List<Map<String, Object>> words(List<Map<String, Object>> words, String language, Map<String, String[]> dict, double[] sound) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i = 0; i < words.size(); i++) {
            Map<String, Object> w = words.get(i), copy = new LinkedHashMap<>(w);
            String said = Util.truthy(w, Keys.WORD) ? Util.str(w, Keys.WORD) : Util.str(w, Keys.TEXT);
            double length = Util.num(w, Keys.END) - Util.num(w, Keys.START);
            if (sound != null) { length = Math.min(length, sound[i]); copy.put(Keys.MOUTH_LEN, Math.round(length * 1000) / 1000.0); }
            copy.put(Keys.MOUTH, length <= 0 ? List.of() : word(Phonemes.of(said, language, dict), length));
            out.add(copy);
        }
        return out;
    }
}
