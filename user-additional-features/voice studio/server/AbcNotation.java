package pixelstudios;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 🎼 ABC notation (2026-12-09, asked by Ayan: "Add ABC notation, the standard text format for melodies, for music beds"): the
 * well-known plain-text format for tunes (abcnotation.com, standard 2.1). This is a strict reader of the part of it that
 * music beds use. It only ever reads text into notes and chords: nothing in it runs, and anything it does not know is
 * refused with its line (never guessed at).
 *
 * <p>Understood: the headers {@code X: T: C: N: O: Z: S: R: A: B: D: F: G: H: I: P: w: W:} (kept or ignored), {@code M:} meter (also
 * C and C|), {@code L:} note length, {@code Q:} tempo (1/4=120 or 120), {@code K:} key (required, last header: C, G, Am, Dmix,
 * F#min, Bb… or none) and {@code V:} voices (up to 3, all played by the melody instrument); in the tune: notes A–G a–g with
 * ^ ^^ _ __ = and ' , marks, lengths (2, /2, 3/2, //), rests z and x, bars (| || |] [| |: :| ::), chords [CEG], ties -, broken
 * rhythm {@code > <}, triplets and other tuplets {@code (3 (5…}, slurs and grace notes and decorations (read past), repeats
 * {@code |: … :|} (played twice) and chord symbols in quotes ("Am" "G7" "C/E": they give the music bed its chords).
 * Not understood (refused): key, meter or tempo changes inside the tune, numbered endings, user-defined symbols, macros,
 * more than 3 voices, and more than {@link #MAX_NOTES} notes or {@link #MAX_CHARS} characters.
 */
final class AbcNotation {
    private AbcNotation() {}

    static final int MAX_CHARS = 8000, MAX_NOTES = 2000, MAX_VOICES = 3;
    private static final String IGNORED = "XTCNOZSRABDFGHIPwWs";

    /** One sounding note (or chord): when it starts (in whole notes), how long, and its MIDI pitches (60 = middle C). */
    record Note(double start, double dur, int[] midi) {}
    /** A chord symbol at a time (whole notes): its root pitch class 0–11 (C = 0), its offsets above the root, and the bass note's pitch class or -1. */
    record Chord(double start, int root, int[] tones, int bass, String text) {}
    /** A tune: its notes per voice, its chords, its length (whole notes), its key (tonic pitch class, mode text), meter, and tempo as quarter notes a minute (0: none given). */
    record Tune(String title, List<List<Note>> voices, List<Chord> chords, double length, int tonic, String key, double quarterBpm, int noteCount) {}

    // ------------------------------------------------------------ keys

    private static final String[] NAMES = {"C", "D", "E", "F", "G", "A", "B"};
    private static final int[] PC = {0, 2, 4, 5, 7, 9, 11};
    private static final String SHARP_ORDER = "FCGDAEB", FLAT_ORDER = "BEADGCF";
    private static final Map<String, Integer> MODES = new HashMap<>();
    static {   // a mode's shift along the circle of fifths from its major key
        for (String m : new String[]{"maj", "major", "ion", "ionian", ""}) MODES.put(m, 0);
        for (String m : new String[]{"min", "minor", "aeo", "aeolian", "m"}) MODES.put(m, -3);
        MODES.put("mix", -1); MODES.put("mixolydian", -1); MODES.put("dor", -2); MODES.put("dorian", -2);
        MODES.put("phr", -4); MODES.put("phrygian", -4); MODES.put("lyd", 1); MODES.put("lydian", 1); MODES.put("loc", -5); MODES.put("locrian", -5);
    }

    /** The letters' accidentals (-1 flat, 0, +1 sharp) for a K: value, and the tonic's pitch class; null for "none". */
    private static int[] keyOf(String k, int[] tonicOut, int line) {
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

    // ------------------------------------------------------------ chord symbols

    private static final Pattern CHORD = Pattern.compile("([A-G])([#b]?)(maj7|maj9|maj|M7|m7|min7|min|m9|m6|m|dim7|dim|aug|\\+|sus2|sus4|sus|add9|7sus4|9|7|6|5)?(?:/([A-G])([#b]?))?");
    private static final Map<String, int[]> QUAL = new HashMap<>();
    static {
        QUAL.put("", new int[]{0, 4, 7}); QUAL.put("maj", new int[]{0, 4, 7}); QUAL.put("m", new int[]{0, 3, 7}); QUAL.put("min", new int[]{0, 3, 7});
        QUAL.put("7", new int[]{0, 4, 7, 10}); QUAL.put("9", new int[]{0, 4, 7, 10, 14}); QUAL.put("6", new int[]{0, 4, 7, 9}); QUAL.put("5", new int[]{0, 7});
        QUAL.put("maj7", new int[]{0, 4, 7, 11}); QUAL.put("M7", new int[]{0, 4, 7, 11}); QUAL.put("maj9", new int[]{0, 4, 7, 11, 14});
        QUAL.put("m7", new int[]{0, 3, 7, 10}); QUAL.put("min7", new int[]{0, 3, 7, 10}); QUAL.put("m9", new int[]{0, 3, 7, 10, 14}); QUAL.put("m6", new int[]{0, 3, 7, 9});
        QUAL.put("dim", new int[]{0, 3, 6}); QUAL.put("dim7", new int[]{0, 3, 6, 9}); QUAL.put("aug", new int[]{0, 4, 8}); QUAL.put("+", new int[]{0, 4, 8});
        QUAL.put("sus2", new int[]{0, 2, 7}); QUAL.put("sus4", new int[]{0, 5, 7}); QUAL.put("sus", new int[]{0, 5, 7}); QUAL.put("add9", new int[]{0, 4, 7, 14}); QUAL.put("7sus4", new int[]{0, 5, 7, 10});
    }
    private static int pc(String letter, String acc) { return (PC["CDEFGAB".indexOf(letter.charAt(0))] + (acc.equals("#") ? 1 : acc.equals("b") ? -1 : 0) + 12) % 12; }

    // ------------------------------------------------------------ the reader

    private static final class Fraction {
        long n, d;
        Fraction(long n, long d) { this.n = n; this.d = d; }
        double v() { return (double) n / d; }
    }

    /** The tune read, or IllegalArgumentException naming the line (and what is not understood). */
    static Tune parse(String text) {
        if (text == null || text.isBlank()) throw new IllegalArgumentException("The ABC text is empty.");
        if (text.length() > MAX_CHARS) throw new IllegalArgumentException("ABC text is at most " + MAX_CHARS + " characters.");
        String[] lines = text.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1);
        double unit = 0, meter = 4.0 / 4;
        boolean haveL = false, inBody = false, haveK = false;
        String title = "", keyText = "";
        double bpm = 0;
        int[] tonic = {0}, acc = new int[7];
        List<List<Note>> voices = new ArrayList<>();
        voices.add(new ArrayList<>());
        List<Chord> chords = new ArrayList<>();
        List<String> voiceNames = new ArrayList<>(List.of("1"));
        int cur = 0, notes = 0;
        List<Double> t = new ArrayList<>(List.of(0.0));
        // repeat state per voice: where the |: began (note index, time)
        int[] repIdx = {0};
        double[] repTime = {0};
        boolean[] repeated = {false};
        for (int ln = 1; ln <= lines.length; ln++) {
            String line = lines[ln - 1];
            int pct = line.indexOf('%');   // a comment (a % inside quotes is rare; read as a comment unless in a chord symbol)
            if (pct >= 0 && (line.substring(0, pct).chars().filter(ch -> ch == '"').count() % 2 == 0)) line = line.substring(0, pct);
            if (line.isBlank()) { if (inBody) break; continue;   // a blank line ends the tune: the rest is ignored
            }
            if (!inBody) {
                if (line.length() >= 2 && line.charAt(1) == ':') {
                    char f = line.charAt(0);
                    String val = line.substring(2).strip();
                    if (f == 'K') {
                        keyText = val.isEmpty() ? "C" : val;
                        if (keyText.contains("clef") || keyText.contains("transpose") || keyText.contains("octave")) throw new IllegalArgumentException("line " + ln + ": K: only takes a key (clef, transpose and octave settings aren't used)");
                        acc = keyOf(keyText, tonic, ln);
                        haveK = true; inBody = true;
                        if (!haveL) unit = meter < 0.75 ? 1.0 / 16 : 1.0 / 8;
                        continue;
                    }
                    if (f == 'M') { meter = meter(val, ln); continue; }
                    if (f == 'L') { Fraction fr = fraction(val, ln, "L:"); unit = fr.v(); haveL = true; continue; }
                    if (f == 'Q') { bpm = tempo(val, ln); continue; }
                    if (f == 'T') { if (title.isEmpty()) title = val; continue; }
                    if (f == 'V') continue;
                    if (IGNORED.indexOf(f) >= 0 || f == 'w') continue;
                    throw new IllegalArgumentException("line " + ln + ": the header “" + f + ":” isn't used here (X: T: M: L: Q: K: V: are)");
                }
                throw new IllegalArgumentException("line " + ln + ": a header line looks like “K:C”; the tune starts after K:");
            }
            // ---- the tune's lines
            if (line.length() >= 2 && line.charAt(1) == ':' && Character.isLetter(line.charAt(0)) && !line.startsWith("|")) {
                char f = line.charAt(0);
                String val = line.substring(2).strip();
                if (f == 'V') {
                    String id = val.split("\\s+")[0];
                    int idx = voiceNames.indexOf(id);
                    if (idx < 0) {
                        if (voices.size() >= MAX_VOICES) throw new IllegalArgumentException("line " + ln + ": at most " + MAX_VOICES + " voices");
                        voiceNames.add(id); voices.add(new ArrayList<>()); t.add(0.0); idx = voices.size() - 1;
                    }
                    cur = idx; repIdx[0] = voices.get(cur).size(); repTime[0] = t.get(cur); repeated[0] = false;
                    continue;
                }
                if (f == 'w' || f == 'W' || f == 'N' || f == 'T' || f == 'C' || f == 'O' || f == 'Z' || f == 'S' || f == 'R' || f == 'A' || f == 'B' || f == 'D' || f == 'F' || f == 'G' || f == 'H' || f == 'I' || f == 'P') continue;
                if (f == 'K' || f == 'M' || f == 'L' || f == 'Q') throw new IllegalArgumentException("line " + ln + ": “" + f + ":” changes inside the tune aren't understood (set it once in the header)");
                throw new IllegalArgumentException("line " + ln + ": the field “" + f + ":” isn't understood");
            }
            String s = line.strip();
            boolean cont = s.endsWith("\\");
            if (cont) s = s.substring(0, s.length() - 1);
            // ---- characters
                int tupLeft = 0;
            double tupFactor = 1;
            double broken = 1;   // the next note's factor after a > or <
            int i = 0;
            List<Note> voice = voices.get(cur);
            Map<String, Integer> bar = new HashMap<>();   // accidentals that hold to the end of the bar
            double[] last = {-1};   // the previous note, for ties
            boolean tieNext = false;
            while (i < s.length()) {
                char c = s.charAt(i);
                if (c == ' ' || c == '\t' || c == ' ') { i++; continue; }
                if (c == '"') {   // a chord symbol or an annotation
                    int j = s.indexOf('"', i + 1);
                    if (j < 0) throw new IllegalArgumentException("line " + ln + ": a quote isn't closed");
                    String sym = s.substring(i + 1, j).strip();
                    i = j + 1;
                    if (sym.isEmpty() || "^_<>@".indexOf(sym.charAt(0)) >= 0) continue;   // text on the page: not read
                    Matcher m = CHORD.matcher(sym);
                    if (!m.matches()) throw new IllegalArgumentException("line " + ln + ": “" + sym + "” isn't a chord (like Am, G7, Dmaj7, C/E); text to show on the page starts with ^ _ < > or @");
                    int[] q = QUAL.get(m.group(3) == null ? "" : m.group(3));
                    chords.add(new Chord(t.get(cur), pc(m.group(1), m.group(2)), q, m.group(4) == null ? -1 : pc(m.group(4), m.group(5)), sym));
                    continue;
                }
                if (c == '!' ) { int j = s.indexOf('!', i + 1); if (j < 0) throw new IllegalArgumentException("line " + ln + ": a decoration isn't closed"); i = j + 1; continue; }
                if (c == '+') { int j = s.indexOf('+', i + 1); if (j < 0) throw new IllegalArgumentException("line " + ln + ": a decoration isn't closed"); i = j + 1; continue; }
                if (c == '{') { int j = s.indexOf('}', i + 1); if (j < 0) throw new IllegalArgumentException("line " + ln + ": a grace note group isn't closed"); i = j + 1; continue; }
                if (c == '(' ) {
                    if (i + 1 < s.length() && Character.isDigit(s.charAt(i + 1))) {
                        int p = s.charAt(i + 1) - '0';
                        if (p < 2 || p > 9) throw new IllegalArgumentException("line " + ln + ": a tuplet is (2 to (9");
                        int[] qs = {0, 0, 3, 2, 3, 2, 2, 2, 3, 2};
                        tupLeft = p; tupFactor = (double) qs[p] / p; i += 2;
                        if (i < s.length() && s.charAt(i) == ':') throw new IllegalArgumentException("line " + ln + ": tuplets written (p:q:r aren't understood: use (3 (2 (4…");
                    } else i++;   // a slur
                    continue;
                }
                if (c == ')' || c == '.' || c == '~' || c == 'y') { i++; continue; }   // slur end, staccato, roll, spacer
                if ("HLOPSTuv".indexOf(c) >= 0) { i++; continue; }   // single-letter decorations (trill, fermata, up-bow…): read past
                if (c == '-') { tieNext = true; i++; continue; }
                if (c == '>' || c == '<') {
                    int n = 0; while (i < s.length() && s.charAt(i) == c) { n++; i++; }
                    if (n > 3) throw new IllegalArgumentException("line " + ln + ": broken rhythm is > >> or >>>");
                    double dot = 1 - Math.pow(0.5, n);   // > : the next is shortened by half; the one before lengthened
                    if (voice.isEmpty() || last[0] < 0) throw new IllegalArgumentException("line " + ln + ": a broken rhythm sign needs a note before it");
                    Note prev = voice.get(voice.size() - 1);
                    double total = prev.dur();
                    double lengthen = c == '>' ? 1 + dot : 1 - dot;
                    voice.set(voice.size() - 1, new Note(prev.start(), total * lengthen, prev.midi()));
                    t.set(cur, prev.start() + total * lengthen);
                    broken = c == '>' ? 1 - dot : 1 + dot;
                    continue;
                }
                if (c == '|' || c == ':' || c == '[' && i + 1 < s.length() && (s.charAt(i + 1) == '|' )) {
                    // bar lines and repeats: |  ||  |]  [|  |:  :|  ::  :|:
                    int j = i;
                    while (j < s.length() && "|:[]".indexOf(s.charAt(j)) >= 0) j++;
                    String b = s.substring(i, j);
                    if (j < s.length() && Character.isDigit(s.charAt(j)) && (b.endsWith("|") || b.endsWith("[") )) throw new IllegalArgumentException("line " + ln + ": numbered endings (|1 |2) aren't understood: write the tune out");
                    bar.clear();
                    boolean close = b.startsWith(":"), open = b.endsWith(":");
                    if (close && !repeated[0]) {   // :|  play the section again once
                        double len = t.get(cur) - repTime[0];
                        List<Note> sec = new ArrayList<>(voice.subList(Math.min(repIdx[0], voice.size()), voice.size()));
                        List<Chord> secC = new ArrayList<>();
                        if (cur == 0) for (Chord ch : chords) if (ch.start() >= repTime[0] && ch.start() < t.get(cur)) secC.add(ch);
                        for (Note nn : sec) { notes++; voice.add(new Note(nn.start() + len, nn.dur(), nn.midi())); }
                        for (Chord ch : secC) chords.add(new Chord(ch.start() + len, ch.root(), ch.tones(), ch.bass(), ch.text()));
                        t.set(cur, t.get(cur) + len);
                        if (notes > MAX_NOTES) throw new IllegalArgumentException("line " + ln + ": more than " + MAX_NOTES + " notes");
                        repeated[0] = true;
                    }
                    if (open) { repIdx[0] = voice.size(); repTime[0] = t.get(cur); repeated[0] = false; }
                    i = j;
                    continue;
                }
                if (c == '[' ) {   // a chord of notes [CEG]2 (or an inline field, which isn't understood)
                    if (i + 2 < s.length() && s.charAt(i + 2) == ':' ) throw new IllegalArgumentException("line " + ln + ": inline fields like [K:G] aren't understood");
                    int j = s.indexOf(']', i);
                    if (j < 0) throw new IllegalArgumentException("line " + ln + ": a chord [ ] isn't closed");
                    String inner = s.substring(i + 1, j);
                    List<Integer> ms = new ArrayList<>();
                    Fraction longest = null;
                    int k = 0;
                    while (k < inner.length()) {
                        int[] r = pitch(inner, k, acc, bar, ln);
                        if (r == null) { if (inner.charAt(k) == ' ') { k++; continue; } throw new IllegalArgumentException("line " + ln + ": “" + inner.charAt(k) + "” isn't a note inside [ ]"); }
                        ms.add(r[0]); k = r[1];
                        int[] rl = new int[2];
                        Fraction f = length(inner, k, rl);
                        k = rl[0] == 0 ? k : rl[1];
                    }
                    i = j + 1;
                    int[] rl = new int[2];
                    Fraction f = length(s, i, rl);
                    if (rl[0] != 0) i = rl[1];
                    double dur = unit * f.v() * tupFactor * broken;
                    if (tupLeft > 0 && --tupLeft == 0) tupFactor = 1;
                    broken = 1;
                    if (ms.isEmpty()) throw new IllegalArgumentException("line " + ln + ": an empty chord [ ]");
                    if (++notes > MAX_NOTES) throw new IllegalArgumentException("line " + ln + ": more than " + MAX_NOTES + " notes");
                    voice.add(new Note(t.get(cur), dur, ms.stream().mapToInt(Integer::intValue).toArray()));
                    t.set(cur, t.get(cur) + dur);
                    last[0] = voice.size() - 1;
                    continue;
                }
                if (c == 'z' || c == 'x' || c == 'Z') {
                    i++;
                    int[] rl = new int[2];
                    Fraction f = length(s, i, rl);
                    if (rl[0] != 0) i = rl[1];
                    double dur = (c == 'Z' ? meter : unit * f.v()) * (c == 'Z' ? f.v() : 1) * tupFactor * broken;
                    if (tupLeft > 0 && --tupLeft == 0) tupFactor = 1;
                    broken = 1; last[0] = -1;
                    t.set(cur, t.get(cur) + dur);
                    continue;
                }
                int[] r = pitch(s, i, acc, bar, ln);
                if (r != null) {
                    i = r[1];
                    int[] rl = new int[2];
                    Fraction f = length(s, i, rl);
                    if (rl[0] != 0) i = rl[1];
                    double dur = unit * f.v() * tupFactor * broken;
                    if (tupLeft > 0 && --tupLeft == 0) tupFactor = 1;
                    broken = 1;
                    boolean tied = tieNext && !voice.isEmpty() && last[0] >= 0 && voice.get((int) last[0]).midi().length == 1 && voice.get((int) last[0]).midi()[0] == r[0];
                    if (tied) {
                        Note p = voice.get((int) last[0]);
                        voice.set((int) last[0], new Note(p.start(), p.dur() + dur, p.midi()));
                    } else {
                        if (++notes > MAX_NOTES) throw new IllegalArgumentException("line " + ln + ": more than " + MAX_NOTES + " notes");
                        voice.add(new Note(t.get(cur), dur, new int[]{r[0]}));
                        last[0] = voice.size() - 1;
                    }
                    tieNext = false;
                    t.set(cur, t.get(cur) + dur);
                    continue;
                }
                if (c == '\'' || c == ',') throw new IllegalArgumentException("line " + ln + ": an octave mark ' or , goes right after a note letter");
                throw new IllegalArgumentException("line " + ln + ": “" + c + "” isn't understood in a tune (notes A-G a-g, rests z, bars |, chords [CEG] and \"Am\", ties -, > <, (3)");
            }
        }
        if (!haveK) throw new IllegalArgumentException("A tune needs its key: a line K:C (or K:Am, K:G…) after the other header lines.");
        int total = voices.stream().mapToInt(List::size).sum();
        if (total == 0) throw new IllegalArgumentException("There are no notes in that tune.");
        double len = 0;
        for (double v : t) len = Math.max(len, v);
        chords.sort((a, b) -> Double.compare(a.start(), b.start()));
        double q = 0;
        if (bpm > 0) q = bpm;
        return new Tune(title, voices, chords, len, tonic[0], keyText, q, total);
    }

    // ---- small readers

    private static double meter(String v, int ln) {
        if (v.equals("C")) return 1;
        if (v.equals("C|")) return 1;
        if (v.equalsIgnoreCase("none")) return 1;
        Fraction f = fraction(v, ln, "M:");
        return f.v();
    }
    private static Fraction fraction(String v, int ln, String what) {
        Matcher m = Pattern.compile("(\\d+)\\s*/\\s*(\\d+)").matcher(v.strip());
        if (!m.matches() || Long.parseLong(m.group(2)) == 0 || Long.parseLong(m.group(1)) == 0) throw new IllegalArgumentException("line " + ln + ": " + what + " is a fraction like 1/8 or 4/4");
        return new Fraction(Long.parseLong(m.group(1)), Long.parseLong(m.group(2)));
    }
    /** Q: 1/4=120, 1/8=200, or just 120 (quarter notes a minute); returned as quarter notes a minute. */
    private static double tempo(String v, int ln) {
        String s = v.replaceAll("\"[^\"]*\"", "").strip();
        Matcher m = Pattern.compile("(?:(\\d+)\\s*/\\s*(\\d+)\\s*=\\s*)?(\\d+)").matcher(s);
        if (!m.matches()) throw new IllegalArgumentException("line " + ln + ": Q: is like 1/4=120 or 120");
        double n = Double.parseDouble(m.group(3)), beat = m.group(1) == null ? 0.25 : Double.parseDouble(m.group(1)) / Double.parseDouble(m.group(2));
        if (n <= 0 || beat <= 0) throw new IllegalArgumentException("line " + ln + ": Q: needs a positive tempo");
        return n * beat / 0.25;
    }
    /** A note's length after position i: 2, /2, 3/2, //, as a multiple of the unit; out[0] = 1 when something was read, out[1] its end. */
    private static Fraction length(String s, int i, int[] out) {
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
    private static int[] pitch(String s, int i, int[] keyAcc, Map<String, Integer> bar, int ln) {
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
        int midi = 12 * (octave + 1) + PC[idx] + acc;
        return new int[]{midi, j};
    }
}
