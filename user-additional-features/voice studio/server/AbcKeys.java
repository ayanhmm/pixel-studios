package pixelstudios.addons.voicestudio;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
import java.util.Map;
import java.util.HashMap;

/** ABC notation: keys, note names and chord symbols. */
public final class AbcKeys {
    private AbcKeys() {}

    private static final String[] NAMES = {"C", "D", "E", "F", "G", "A", "B"};
    static final int[] PC = {0, 2, 4, 5, 7, 9, 11};
    private static final String SHARP_ORDER = "FCGDAEB";
    private static final String FLAT_ORDER = "BEADGCF";
    static final Map<String, Integer> MODES = new HashMap<>();
    /** The letters' accidentals (-1 flat, 0, +1 sharp) for a K: value, and the tonic's pitch class; null for "none". */
    static int[] keyOf(String k, int[] tonicOut, int line) {
        String s = k.strip();
        if (s.equalsIgnoreCase("none")) { tonicOut[0] = 0; return new int[7]; }
        Matcher m = Pattern.compile("([A-Ga-g])([#b]?)\\s*([A-Za-z]*)").matcher(s);
        if (!m.matches()) throw new IllegalArgumentException("line " + line + ": K: is a key like C, G, Am, Dmix, F#min, Bb or none, not “" + k.strip() + "”");
        String mode = m.group(3).toLowerCase();
        Integer shift = MODES.get(mode);
        if (shift == null && mode.length() >= 3) shift = MODES.get(mode.substring(0, 3));
        if (shift == null) throw new IllegalArgumentException("line " + line + ": the mode “" + m.group(3) + "” isn't understood (major, minor, mix, dor, phr, lyd, loc)");
        int letter = "CDEFGAB".indexOf(Character.toUpperCase(m.group(1).charAt(0)));
        int acc = m.group(2).equals("#") ? 1 : m.group(2).equals("b") ? -1 : 0;
        tonicOut[0] = ((PC[letter] + acc) % 12 + 12) % 12;
        // fifths of the major key whose scale this mode uses: tonic's fifths (C major = 0) + the mode's shift
        int[] fifthsOfLetter = {0, 2, 4, -1, 1, 3, 5};
        int fifths = fifthsOfLetter[letter] + 7 * acc + shift;
        int[] out = new int[7];
        for (int i = 0; i < Math.abs(fifths); i++) {
            char c = fifths > 0 ? SHARP_ORDER.charAt(i % 7) : FLAT_ORDER.charAt(i % 7);
            out["CDEFGAB".indexOf(c)] += fifths > 0 ? 1 : -1;
        }
        return out;
    }
    static final Pattern CHORD = Pattern.compile("([A-G])([#b]?)(maj7|maj9|maj|M7|m7|min7|min|m9|m6|m|dim7|dim|aug|\\+|sus2|sus4|sus|add9|7sus4|9|7|6|5)?(?:/([A-G])([#b]?))?");
    static final Map<String, int[]> QUAL = new HashMap<>();
    static int pc(String letter, String acc) { return (PC["CDEFGAB".indexOf(letter.charAt(0))] + (acc.equals("#") ? 1 : acc.equals("b") ? -1 : 0) + 12) % 12; }

    static {   // a mode's shift along the circle of fifths from its major key
        for (String m : new String[]{"maj", "major", "ion", "ionian", ""}) MODES.put(m, 0);
        for (String m : new String[]{"min", "minor", "aeo", "aeolian", "m"}) MODES.put(m, -3);
        MODES.put(VoiceStudioKeys.MIX, -1); MODES.put(VoiceStudioKeys.MIXOLYDIAN, -1); MODES.put(VoiceStudioKeys.DOR, -2); MODES.put(VoiceStudioKeys.DORIAN, -2);
        MODES.put(VoiceStudioKeys.PHR, -4); MODES.put(VoiceStudioKeys.PHRYGIAN, -4); MODES.put(VoiceStudioKeys.LYD, 1); MODES.put(VoiceStudioKeys.LYDIAN, 1); MODES.put(VoiceStudioKeys.LOC, -5); MODES.put(VoiceStudioKeys.LOCRIAN, -5);
    }

    static {
        QUAL.put("", new int[]{0, 4, 7}); QUAL.put(VoiceStudioKeys.MAJ, new int[]{0, 4, 7}); QUAL.put(VoiceStudioKeys.M, new int[]{0, 3, 7}); QUAL.put(Keys.MIN, new int[]{0, 3, 7});
        QUAL.put("7", new int[]{0, 4, 7, 10}); QUAL.put("9", new int[]{0, 4, 7, 10, 14}); QUAL.put("6", new int[]{0, 4, 7, 9}); QUAL.put("5", new int[]{0, 7});
        QUAL.put(VoiceStudioKeys.MAJ7, new int[]{0, 4, 7, 11}); QUAL.put(VoiceStudioKeys.M7_2, new int[]{0, 4, 7, 11}); QUAL.put(VoiceStudioKeys.MAJ9, new int[]{0, 4, 7, 11, 14});
        QUAL.put(VoiceStudioKeys.M7, new int[]{0, 3, 7, 10}); QUAL.put(VoiceStudioKeys.MIN7, new int[]{0, 3, 7, 10}); QUAL.put(VoiceStudioKeys.M9, new int[]{0, 3, 7, 10, 14}); QUAL.put(VoiceStudioKeys.M6, new int[]{0, 3, 7, 9});
        QUAL.put(Keys.DIM, new int[]{0, 3, 6}); QUAL.put(VoiceStudioKeys.DIM7, new int[]{0, 3, 6, 9}); QUAL.put(VoiceStudioKeys.AUG, new int[]{0, 4, 8}); QUAL.put("+", new int[]{0, 4, 8});
        QUAL.put(VoiceStudioKeys.SUS2, new int[]{0, 2, 7}); QUAL.put(VoiceStudioKeys.SUS4, new int[]{0, 5, 7}); QUAL.put(VoiceStudioKeys.SUS, new int[]{0, 5, 7}); QUAL.put(VoiceStudioKeys.ADD9, new int[]{0, 4, 7, 14}); QUAL.put("7sus4", new int[]{0, 5, 7, 10});
    }
}
