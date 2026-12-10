package pixelstudios;

import pixelstudios.util.U;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 🎼 Music beds (2026-12-09, asked by Ayan: "Music beds made on the Mac ... and the hard part is taste", added to the voice
 * studio): quiet music under narration, made by code from notes on a fixed seed, so the same settings always give the same
 * track. No samples, no AI model, no outside service, no libraries: sine waves added together, envelopes, a little noise
 * and a small reverb, written straight to a 48 kHz mono WAV. (The sound effects were made the same way, in Python.)
 *
 * <p>Settings: {@code {mood: calm | tense | epic | playful | devotional, key: C…B, tempo: 40–160 bpm, length: 5–120 s,
 * instruments: [tanpura, pad, flute, tabla, bass, piano], seed: 0–2147483647}}: anything left out comes from the mood
 * (its key, tempo, instruments); a seed left out is drawn and given back, to make the same track again.
 *
 * <p>What it is good at: ambient and drone beds (a tanpura and a soft pad over slow chords), and simple rhythmic beds (a
 * tabla-style loop with a bass). What it is not: composed melodies or a rich orchestra: it sounds like a synthesiser.
 *
 * <p>Routes (in the voice studio add-on): {@code GET /api/voice-studio/music/moods} → {moods, keys, instruments, limits};
 * {@code POST /api/voice-studio/music/render {settings}} → {url, duration, settings, rms_db, peak_db} (a preview);
 * {@code POST /api/voice-studio/music/save {settings, name, tags?}} → {audio} (Catalog → Audios, kind "music", tagged
 * "music bed", with its {@code music} settings kept to make it again).
 */
final class MusicBeds {
    private MusicBeds() {}

    static final int SR = 48000, BLOCK = 480, MIN_SECONDS = 5, MAX_SECONDS = 120;
    static final List<String> KEYS = List.of("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B");
    static final List<String> INSTRUMENTS = List.of("tanpura", "pad", "flute", "tabla", "bass", "piano");
    static final List<String> MOOD_IDS = List.of("calm", "tense", "epic", "playful", "devotional");

    /** A mood: its scale (semitones above the key), chords (each a list of semitones; the first is the root), how many bars
     *  a chord lasts, the tabla pattern, the reverb, and what it starts with. */
    record Mood(String id, String name, String about, int[] scale, int[][] chords, int chordBars, String tabla, double reverb, int tempo, int key, List<String> instruments, double pianoDensity) {}

    static final Map<String, Mood> MOODS = new LinkedHashMap<>();
    static {
        add(new Mood("calm", "Calm", "A soft tanpura and a warm pad over slow chords: for narration that needs to breathe.", new int[]{0, 2, 4, 7, 9},
                new int[][]{{0, 4, 7, 11}, {9, 0, 4, 7}, {5, 9, 0, 4}, {7, 11, 2, 5}}, 2, "D...n...", 0.34, 60, 0, List.of("tanpura", "pad"), 0.18));
        add(new Mood("tense", "Tense", "A low drone and a dark pad that never settles, a soft pulse underneath: suspense, danger, a secret.", new int[]{0, 1, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7, 10}, {1, 5, 8}, {0, 3, 7, 10}, {8, 0, 3}}, 2, "g..g..k.", 0.30, 72, 9, List.of("tanpura", "pad", "tabla"), 0.3));
        add(new Mood("epic", "Epic", "A big slow pad, a deep bass and drum hits: battles, arrivals, turning points. A synthesiser, not an orchestra.", new int[]{0, 2, 3, 5, 7, 8, 10},
                new int[][]{{0, 3, 7, 10}, {8, 0, 3}, {3, 7, 10}, {10, 2, 5}}, 1, "DgDgnDtn", 0.38, 84, 2, List.of("pad", "bass", "tabla", "piano"), 0.55));
        add(new Mood("playful", "Playful", "A bouncy piano, a light flute and a tabla loop: comedy, animals, a happy errand.", new int[]{0, 2, 4, 7, 9},
                new int[][]{{0, 4, 7}, {7, 11, 2}, {9, 0, 4}, {5, 9, 0}}, 1, "DgntnkDn", 0.22, 112, 7, List.of("piano", "flute", "tabla", "bass"), 0.7));
        add(new Mood("devotional", "Devotional", "A tanpura on Sa and Pa, a drone pad, a gentle flute and a slow tabla: prayer, temples, stories of the old days.", new int[]{0, 1, 4, 5, 7, 8, 11},
                new int[][]{{0, 7, 12}, {0, 5, 7}, {0, 7, 12}, {0, 4, 7}}, 2, "D.n.g.n.", 0.36, 66, 5, List.of("tanpura", "pad", "flute", "tabla"), 0.2));
    }
    private static void add(Mood m) { MOODS.put(m.id(), m); }

    // ------------------------------------------------------------ settings

    /** The settings checked and filled in from the mood; a seed left out is drawn. IllegalArgumentException says what is wrong. */
    static Map<String, Object> settings(Map<String, Object> in) {
        for (String k : in.keySet()) if (!List.of("mood", "key", "tempo", "length", "instruments", "seed", "abc", "melody").contains(k)) throw new IllegalArgumentException("A music bed has mood, key, tempo, length, instruments, seed, abc and melody, not “" + k + "”.");
        AbcNotation.Tune tune = null;
        String abc = null, melody = "flute";
        if (in.get("abc") != null) {   // (2026-12-09) a tune written in ABC notation: it is the melody, its chord symbols the chords
            if (!(in.get("abc") instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
            tune = AbcNotation.parse(a);
            abc = a;
            if (in.get("melody") != null) melody = String.valueOf(in.get("melody"));
            if (!List.of("flute", "piano").contains(melody)) throw new IllegalArgumentException("melody is flute or piano");
        } else if (in.get("melody") != null) throw new IllegalArgumentException("melody goes with an abc tune");
        String mood = in.get("mood") == null ? "calm" : String.valueOf(in.get("mood"));
        Mood m = MOODS.get(mood);
        if (m == null) throw new IllegalArgumentException("mood is " + String.join(", ", MOOD_IDS));
        String key = in.get("key") == null ? KEYS.get(tune != null ? tune.tonic() : m.key()) : String.valueOf(in.get("key"));
        if (!KEYS.contains(key)) throw new IllegalArgumentException("key is " + String.join(", ", KEYS));
        double dflt = tune != null && tune.quarterBpm() > 0 ? tune.quarterBpm() : m.tempo();
        if (in.get("tempo") == null && (dflt < 40 || dflt > 160)) throw new IllegalArgumentException("the tune's Q: tempo is " + Math.round(dflt) + " quarter notes a minute; a music bed is 40 to 160 (change Q:)");
        double tempo = VoiceStudio.num(in, "tempo", 40, 160, dflt);
        double tuneSecs = tune == null ? 0 : tune.length() * 240 / Math.round(tempo);
        double length = VoiceStudio.num(in, "length", MIN_SECONDS, MAX_SECONDS, tune == null ? 30 : Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, Math.ceil(tuneSecs) + 2)));
        List<Object> ins = new ArrayList<>();
        if (in.get("instruments") == null) { ins.addAll(m.instruments()); if (tune != null) { ins.remove("flute"); ins.remove("piano"); } }
        else {
            if (!(in.get("instruments") instanceof List<?> l) || (l.isEmpty() && tune == null)) throw new IllegalArgumentException("instruments is a list of at least one of " + String.join(", ", INSTRUMENTS));
            for (Object o : l) { String s = String.valueOf(o); if (!INSTRUMENTS.contains(s)) throw new IllegalArgumentException("an instrument is one of " + String.join(", ", INSTRUMENTS)); if (!ins.contains(s) && !(tune != null && (s.equals("flute") || s.equals("piano")))) ins.add(s); }   // (with an abc tune the melody instrument plays the tune)
        }
        long seed;
        if (in.get("seed") == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get("seed") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        Map<String, Object> out = U.obj("mood", mood, "key", key, "tempo", Math.round(tempo), "length", Math.round(length), "instruments", ins, "seed", seed);
        if (tune != null) { out.put("abc", abc); out.put("melody", melody); }
        return out;
    }

    // ------------------------------------------------------------ routes

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("music")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("moods")) return Api.Resp.ok(catalog());
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "abc": {   // (2026-12-09) read a tune's ABC text and say what is in it
                    if (!(q.body().get("abc") instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
                    AbcNotation.Tune t = AbcNotation.parse(a);
                    return Api.Resp.ok(U.obj("title", t.title(), "key", t.key(), "tonic", KEYS.get(t.tonic()), "tempo", Math.round(t.quarterBpm()), "notes", t.noteCount(), "voices", t.voices().size(), "chords", t.chords().size(), "beats", Math.round(t.length() * 4 * 100) / 100.0));
                }
                case "render": {
                    Map<String, Object> s = settings(U.map(q.body().get("settings")));
                    Path out = render(s);
                    return Api.Resp.ok(U.obj("url", VoiceStudio.url(out), "duration", Media.duration(out), "settings", s));
                }
                case "save": {
                    String name = U.str(q.body(), "name").strip();
                    if (name.isEmpty() || name.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get("tags"));
                    if (tags == null) return Api.Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> s = settings(U.map(q.body().get("settings")));
                    List<Object> all = new ArrayList<>(List.of("music bed", String.valueOf(s.get("mood"))));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(s);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "music", all, "Made in the voice studio: a " + s.get("mood") + " music bed in " + s.get("key") + " at " + s.get("tempo") + " bpm");
                        a.put("music", s);
                        MediaStore.saveAudio(a);
                        return Api.Resp.ok(U.obj("audio", Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Api.Resp.err(502, "The music bed couldn't be made: " + e.getMessage()); }
    }

    static Map<String, Object> catalog() {
        List<Object> moods = new ArrayList<>();
        for (Mood m : MOODS.values()) moods.add(U.obj("id", m.id(), "name", m.name(), "about", m.about(), "key", KEYS.get(m.key()), "tempo", m.tempo(), "instruments", new ArrayList<Object>(m.instruments())));
        return U.obj("moods", moods, "keys", new ArrayList<Object>(KEYS), "instruments", new ArrayList<Object>(INSTRUMENTS),
                "limits", U.obj("tempo", List.of(40, 160), "length", List.of(MIN_SECONDS, MAX_SECONDS)));
    }

    // ------------------------------------------------------------ the sound

    /** One sine period in 8192 steps, made with StrictMath so that every machine draws the same wave. */
    private static final float[] SINE = new float[8193];
    static { for (int i = 0; i <= 8192; i++) SINE[i] = (float) StrictMath.sin(2 * StrictMath.PI * i / 8192); }
    private static float sin(double cycles) {
        double x = (cycles - Math.floor(cycles)) * 8192;
        int i = (int) x;
        float f = (float) (x - i);
        return SINE[i] + (SINE[i + 1] - SINE[i]) * f;
    }

    /** How loud harmonic h is at t seconds into a note (0 and up). */
    private interface Amp { double at(int h, double t); }

    /** A note: harmonics 1..n of freq added into mix from start (s) for dur (s), at gain, its loudness by amp, its pitch moved by vib
     *  (a factor at t; null = none). Controls change every BLOCK samples, in between they glide (no clicks). */
    private static void note(float[] mix, double start, double dur, double freq, int n, double gain, Amp amp, Amp vib) {
        int s0 = (int) Math.round(start * SR), len = (int) Math.round(dur * SR);
        if (s0 < 0 || s0 >= mix.length || len <= 0) return;
        len = Math.min(len, mix.length - s0);
        double[] ph = new double[n + 1], prev = new double[n + 1], next = new double[n + 1];
        for (int h = 1; h <= n; h++) prev[h] = h * freq < SR * 0.45 ? amp.at(h, 0) * gain : 0;
        double f0 = vib == null ? 1 : vib.at(0, 0);
        for (int b = 0; b * BLOCK < len; b++) {
            int from = b * BLOCK, to = Math.min(len, from + BLOCK);
            double tn = to / (double) SR, fn = vib == null ? 1 : vib.at(0, tn);
            for (int h = 1; h <= n; h++) next[h] = h * freq < SR * 0.45 ? amp.at(h, tn) * gain : 0;
            for (int h = 1; h <= n; h++) {
                if (prev[h] == 0 && next[h] == 0) { ph[h] += h * freq * (to - from) * (f0 + fn) / 2 / SR; continue; }
                double inc0 = h * freq * f0 / SR, inc1 = h * freq * fn / SR, p = ph[h];
                int m = to - from;
                for (int i = 0; i < m; i++) {
                    double u = (double) i / m;
                    mix[s0 + from + i] += (float) ((prev[h] + (next[h] - prev[h]) * u) * sin(p));
                    p += inc0 + (inc1 - inc0) * u;
                }
                ph[h] = p;
            }
            double[] t = prev; prev = next; next = t;
            f0 = fn;
        }
    }

    private static double hz(int key, int semis, int octave) { return 440.0 * Math.pow(2, (key + semis + (octave - 4) * 12 - 9) / 12.0); }
    private static double sw(double t, double dur, double a, double r) { return Math.min(1, t / a) * Math.min(1, Math.max(0, (dur - t) / r)); }   // attack and release, linear

    /** The tanpura: four strings (Pa, Sa, Sa, low Sa) plucked in turn, each with the buzzing overtones that bloom after the pluck. */
    private static void tanpura(float[] mix, int key, double tempo, double secs, Random rnd) {
        double gap = 60 / tempo, cycle = gap * 4.4;
        int[] semis = {-5, 0, 0, -12};   // Pa below, Sa, Sa, Sa an octave below
        for (int c = 0; c * cycle < secs; c++)
            for (int s = 0; s < 4; s++) {
                double at = Math.max(0, c * cycle + s * gap + (rnd.nextDouble() - 0.5) * 0.03);   // (a little off the beat, never before the start)
                if (at >= secs) break;
                double f = hz(key, semis[s], 3), soft = 0.85 + 0.3 * rnd.nextDouble();
                double tau = 2.6, bloom = 0.35 + 0.03 * s;
                note(mix, at, 6, f, 18, 0.05 * soft, (h, t) -> {
                    double base = Math.pow(h, -0.9) * Math.exp(-t / (tau / Math.sqrt(h)));
                    double buzz = h < 4 ? 1 : 0.35 + 2.2 * Math.exp(-Math.pow(t - bloom - 0.025 * h, 2) / (2 * 0.22 * 0.22));
                    return base * buzz * Math.min(1, t / 0.006);
                }, null);
            }
    }

    private static void pad(float[] mix, Mood m, int key, double tempo, double secs) {
        double bar = 4 * 60 / tempo, len = bar * m.chordBars();
        double[] hv = {1, 0.42, 0.18, 0.07};
        for (int c = 0; c * len < secs; c++) {
            int[] chord = m.chords()[c % m.chords().length];
            double at = c * len, dur = len + 2.2;
            for (int k = 0; k < chord.length; k++) {
                double f = hz(key, chord[k], k == 0 ? 3 : 4);
                for (int d = 0; d < 2; d++) {
                    final int dd = d;
                    double detune = d == 0 ? 1.0035 : 0.9965, lfo = 0.09 + 0.03 * k;
                    note(mix, at, dur, f * detune, 4, 0.035, (h, t) -> hv[h - 1] * sw(t, dur, 1.8, 2.2) * (0.9 + 0.1 * sin(lfo * t + 0.2 * dd)), null);
                }
            }
        }
    }

    private static void bass(float[] mix, Mood m, int key, double tempo, double secs) {
        double beat = 60 / tempo, bar = 4 * beat, len = bar * m.chordBars();
        for (int c = 0; c * len < secs; c++) {
            int[] chord = m.chords()[c % m.chords().length];
            for (int b = 0; b < m.chordBars() * 2; b++) {
                double at = c * len + b * 2 * beat;
                if (at >= secs) break;
                int semi = b % 2 == 0 ? chord[0] : (chord.length > 2 ? chord[2] : chord[0]);
                double dur = 2 * beat * 0.95;
                note(mix, at, dur, hz(key, semi, 2), 3, 0.09, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.35 : 0.1) * sw(t, dur, 0.015, 0.25) * Math.exp(-t / 1.4), null);
            }
        }
    }

    private static void flute(float[] mix, Mood m, int key, double tempo, double secs, Random rnd) {
        double beat = 60 / tempo, t0 = 8 * beat, len = beat * 4 * m.chordBars();
        int idx = m.scale().length / 2;
        double at = t0;
        while (at < secs - 1) {
            double dur = beat * (rnd.nextInt(3) + 2);
            if (rnd.nextDouble() < 0.28) { at += dur; continue; }   // a rest
            int[] chord = m.chords()[(int) (at / len) % m.chords().length];
            int step = rnd.nextInt(5) - 2;
            idx = Math.max(0, Math.min(m.scale().length - 1, idx + step));
            int semi = m.scale()[idx];
            if (rnd.nextDouble() < 0.5) {   // lean on the chord: the nearest chord tone
                int bestDelta = 99;
                for (int cs : chord) { int d = ((cs - semi) % 12 + 12) % 12; if (d > 6) d -= 12; if (Math.abs(d) < Math.abs(bestDelta)) bestDelta = d; }
                semi += bestDelta;
            }
            double f = hz(key, semi, 5), d2 = Math.min(dur, secs - at), vibStart = 0.3 + rnd.nextDouble() * 0.2, vrate = 5 + rnd.nextDouble() * 0.6;
            note(mix, at, d2, f, 3, 0.07, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.22 : 0.06) * sw(t, d2, 0.14, 0.3), (h, t) -> 1 + 0.004 * Math.min(1, Math.max(0, (t - vibStart) / 0.5)) * sin(vrate * t));
            breath(mix, at, d2, 0.012, rnd);
            at += dur;
        }
    }

    /** Air in a flute note: noise passed through a gentle low-pass, as loud as the note. */
    private static void breath(float[] mix, double start, double dur, double gain, Random rnd) {
        int s0 = (int) Math.round(start * SR), len = Math.min((int) Math.round(dur * SR), mix.length - s0);
        double lp = 0;
        for (int i = 0; i < len; i++) {
            lp += 0.22 * (rnd.nextDouble() * 2 - 1 - lp);
            mix[s0 + i] += (float) (lp * gain * sw(i / (double) SR, dur, 0.14, 0.3));
        }
    }

    /** Tuned drum hits: D both drums, g the left (deep, falling), n the right (ringing), t the right's short tap, k a soft left. */
    private static void tabla(float[] mix, Mood m, int key, double tempo, double secs, Random rnd) {
        double step = 60 / tempo / 2, fb = hz(key, 0, 2), fd = hz(key, 0, 4);
        while (fb < 70) fb *= 2;
        while (fb > 110) fb /= 2;
        while (fd < 250) fd *= 2;
        while (fd > 500) fd /= 2;
        String pat = m.tabla();
        double loud = m.id().equals("epic") ? 1.5 : m.id().equals("playful") ? 1.1 : 0.8;
        for (int i = 0; i * step < secs; i++) {
            char c = pat.charAt(i % pat.length());
            if (c == '.') continue;
            double at = i * step, v = (0.85 + 0.3 * rnd.nextDouble()) * loud * (i % pat.length() == 0 ? 1.15 : 1);
            if (c == 'D' || c == 'g') left(mix, at, fb, 0.17 * v);
            if (c == 'k') left(mix, at, fb * 1.1, 0.08 * v);
            if (c == 'D' || c == 'n') right(mix, at, fd, 0.11 * v, 0.28);
            if (c == 't') right(mix, at, fd * 1.5, 0.07 * v, 0.07);
        }
    }
    private static void left(float[] mix, double at, double f, double g) {
        int s0 = (int) Math.round(at * SR), len = (int) (0.5 * SR);
        double ph = 0;
        for (int i = 0; i < len && s0 + i < mix.length; i++) {
            double t = i / (double) SR, fr = f * (1 + 0.7 * Math.exp(-t / 0.05));
            ph += fr / SR;
            mix[s0 + i] += (float) (g * Math.exp(-t / 0.16) * Math.min(1, t / 0.002) * (sin(ph) + 0.25 * sin(2 * ph)));
        }
    }
    private static void right(float[] mix, double at, double f, double g, double tau) {
        int s0 = (int) Math.round(at * SR), len = (int) ((tau * 5 + 0.05) * SR);
        double[] ratio = {1, 2.0, 2.97, 4.1};
        double[] lev = {1, 0.5, 0.28, 0.14};
        double[] ph = new double[4];
        for (int i = 0; i < len && s0 + i < mix.length; i++) {
            double t = i / (double) SR, e = Math.exp(-t / tau), s = 0;
            for (int k = 0; k < 4; k++) { ph[k] += f * ratio[k] / SR; s += lev[k] * sin(ph[k]) * Math.exp(-t * k * 6); }
            mix[s0 + i] += (float) (g * e * Math.min(1, t / 0.0015) * s * 0.55);
        }
    }

    private static void piano(float[] mix, Mood m, int key, double tempo, double secs, Random rnd) {
        double beat = 60 / tempo, half = beat / 2, len = beat * 4 * m.chordBars();
        int last = -1;
        for (int i = 0; i * half < secs - 0.5; i++) {
            double at = i * half;
            boolean bar = i % 8 == 0;
            if (!bar && rnd.nextDouble() > m.pianoDensity()) continue;
            int[] chord = m.chords()[(int) (at / len) % m.chords().length];
            int k = bar ? 0 : rnd.nextInt(chord.length);
            if (k == last && chord.length > 1) k = (k + 1) % chord.length;
            last = k;
            int octave = bar && m.id().equals("epic") ? 3 : 4 + (rnd.nextInt(5) == 0 ? 1 : 0);
            double f = hz(key, chord[k], octave), g = (bar ? 0.075 : 0.05) * (0.8 + 0.4 * rnd.nextDouble());
            note(mix, at, 4, f, 8, g, (h, t) -> Math.pow(h, -1.15) * Math.exp(-t / (1.9 / Math.pow(h, 0.55))) * Math.min(1, t / 0.003), null);
        }
    }

    // ---- a tune written in ABC notation (2026-12-09): its notes are the melody, its chord symbols the pad and the bass

    private static double midiHz(int m) { return 440 * Math.pow(2, (m - 69) / 12.0); }
    /** Calls f with the start time (s) of each play of the tune, repeating it to fill secs. */
    private static void eachLoop(AbcNotation.Tune tune, double tempo, double secs, java.util.function.DoubleConsumer f) {
        double len = Math.max(0.5, tune.length() * 240 / tempo);
        for (double off = 0; off < secs; off += len) f.accept(off);
    }
    private static void abcMelody(float[] mix, AbcNotation.Tune tune, boolean piano, double tempo, double secs, Random rnd) {
        double w = 240 / tempo;
        eachLoop(tune, tempo, secs, (off) -> {
            for (List<AbcNotation.Note> v : tune.voices())
                for (AbcNotation.Note n : v) {
                    double at = off + n.start() * w, dur = n.dur() * w;
                    if (at >= secs) continue;
                    double g = 1 / Math.sqrt(n.midi().length);
                    for (int midi : n.midi()) {
                        double f = midiHz(midi);
                        if (f < 30 || f > 4500) continue;
                        if (piano) {
                            double nd = Math.max(dur, 0.15), total = nd + 0.7;
                            note(mix, at, total, f, 8, 0.06 * g, (h, t) -> Math.pow(h, -1.15) * Math.exp(-t / (1.9 / Math.pow(h, 0.55))) * Math.min(1, t / 0.003) * (t > nd ? Math.exp(-(t - nd) / 0.15) : 1), null);
                        } else {
                            double d = Math.max(dur * 0.98, 0.12), vibStart = 0.3 + rnd.nextDouble() * 0.2, vrate = 5 + rnd.nextDouble() * 0.6;
                            note(mix, at, d, f, 3, 0.07 * g, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.22 : 0.06) * sw(t, d, 0.06, 0.12), (h, t) -> 1 + 0.004 * Math.min(1, Math.max(0, (t - vibStart) / 0.5)) * sin(vrate * t));
                            breath(mix, at, Math.min(d, secs - at), 0.012 * g, rnd);
                        }
                    }
                }
        });
    }
    /** The pad and the bass follow the tune's chord symbols; with none, they hold its key note and the fifth over it. */
    private static void abcChords(float[] mix, AbcNotation.Tune tune, boolean pad, boolean bass, double tempo, double secs) {
        double w = 240 / tempo, total = tune.length() * w;
        List<AbcNotation.Chord> cs = tune.chords();
        eachLoop(tune, tempo, secs, (off) -> {
            if (cs.isEmpty()) { chordSpan(mix, tune.tonic(), new int[]{0, 7}, -1, off, total, pad, bass, secs); return; }
            for (int i = 0; i < cs.size(); i++) {
                AbcNotation.Chord c = cs.get(i);
                double at = off + c.start() * w, end = i + 1 < cs.size() ? off + cs.get(i + 1).start() * w : off + total;
                if (at >= secs) break;
                if (end > at) chordSpan(mix, c.root(), c.tones(), c.bass(), at, end - at, pad, bass, secs);
            }
        });
    }
    private static void chordSpan(float[] mix, int root, int[] tones, int bassPc, double at, double dur, boolean pad, boolean bass, double secs) {
        if (pad) {
            double[] hv = {1, 0.42, 0.18, 0.07};
            double d = dur + 1.2;
            for (int k = 0; k < tones.length; k++) {
                double f = hz(root, tones[k], k == 0 ? 3 : 4);
                for (int x = 0; x < 2; x++) {
                    final int xx = x;
                    double detune = x == 0 ? 1.0035 : 0.9965, lfo = 0.09 + 0.03 * k;
                    note(mix, at, d, f * detune, 4, 0.035, (h, t) -> hv[h - 1] * sw(t, d, 0.7, 1.0) * (0.9 + 0.1 * sin(lfo * t + 0.2 * xx)), null);
                }
            }
        }
        if (bass) {
            double d = Math.min(dur * 0.95, 3);
            note(mix, at, d, hz(bassPc >= 0 ? bassPc : root, 0, 2), 3, 0.09, (h, t) -> (h == 1 ? 1 : h == 2 ? 0.35 : 0.1) * sw(t, d, 0.015, 0.25) * Math.exp(-t / 1.4), null);
        }
    }

    /** A small hall: four combs side by side and two allpasses, mixed in at wet (0–1). */
    static void reverb(float[] x, double wet) {
        int[] cd = {2381, 2851, 3217, 3539};
        double[] cf = {0.82, 0.8, 0.79, 0.77};
        float[][] cb = new float[4][];
        for (int i = 0; i < 4; i++) cb[i] = new float[cd[i]];
        int[] ci = new int[4];
        double[] damp = new double[4];
        int[] ad = {241, 83};
        float[][] ab = {new float[ad[0]], new float[ad[1]]};
        int[] ai = new int[2];
        for (int n = 0; n < x.length; n++) {
            double in = x[n], sum = 0;
            for (int i = 0; i < 4; i++) {
                double y = cb[i][ci[i]];
                damp[i] += 0.55 * (y - damp[i]);
                cb[i][ci[i]] = (float) (in * 0.25 + damp[i] * cf[i]);
                if (++ci[i] == cd[i]) ci[i] = 0;
                sum += y;
            }
            for (int i = 0; i < 2; i++) {   // allpass: smears the echoes
                double v = ab[i][ai[i]], y = -sum * 0.5 + v;
                ab[i][ai[i]] = (float) (sum + v * 0.5);
                sum = y;
                if (++ai[i] == ad[i]) ai[i] = 0;
            }
            x[n] = (float) (in * (1 - wet * 0.5) + sum * wet);
        }
    }

    // ------------------------------------------------------------ the track

    /** The settings rendered into a new 48 kHz mono WAV in the studio's working folder (16 bit, its peak at -3 dB). */
    static Path render(Map<String, Object> s) throws IOException {
        Mood m = MOODS.get(String.valueOf(s.get("mood")));
        int key = KEYS.indexOf(String.valueOf(s.get("key")));
        double tempo = ((Number) s.get("tempo")).doubleValue(), secs = ((Number) s.get("length")).doubleValue();
        long seed = ((Number) s.get("seed")).longValue();
        List<?> ins = (List<?>) s.get("instruments");
        AbcNotation.Tune tune = s.get("abc") == null ? null : AbcNotation.parse(String.valueOf(s.get("abc")));
        float[] mix = new float[(int) Math.round(secs * SR)];
        // each instrument its own random stream, so adding one never changes another's notes
        if (ins.contains("tanpura")) tanpura(mix, key, tempo, secs, new Random(seed * 31 + 1));
        if (tune != null) {
            abcChords(mix, tune, ins.contains("pad"), ins.contains("bass"), tempo, secs);
            abcMelody(mix, tune, "piano".equals(s.get("melody")), tempo, secs, new Random(seed * 31 + 3));
        } else {
            if (ins.contains("pad")) pad(mix, m, key, tempo, secs);
            if (ins.contains("bass")) bass(mix, m, key, tempo, secs);
            if (ins.contains("piano")) piano(mix, m, key, tempo, secs, new Random(seed * 31 + 2));
            if (ins.contains("flute")) flute(mix, m, key, tempo, secs, new Random(seed * 31 + 3));
        }
        if (ins.contains("tabla")) tabla(mix, m, key, tempo, secs, new Random(seed * 31 + 4));
        reverb(mix, m.reverb());
        // soft limit, fades, then the peak to -3 dB
        double peak = 0;
        for (int i = 0; i < mix.length; i++) { mix[i] = (float) Math.tanh(mix[i] * 1.2); peak = Math.max(peak, Math.abs(mix[i])); }
        double k = peak > 0 ? 0.708 / peak : 1, fin = Math.min(2, secs * 0.1) * SR, fout = Math.min(4, secs * 0.15) * SR;
        ByteBuffer bb = ByteBuffer.allocate(44 + mix.length * 2).order(ByteOrder.LITTLE_ENDIAN);
        bb.put("RIFF".getBytes()).putInt(36 + mix.length * 2).put("WAVEfmt ".getBytes()).putInt(16).putShort((short) 1).putShort((short) 1).putInt(SR).putInt(SR * 2).putShort((short) 2).putShort((short) 16)
                .put("data".getBytes()).putInt(mix.length * 2);
        for (int i = 0; i < mix.length; i++) {
            double g = Math.min(1, i / fin) * Math.min(1, (mix.length - i) / fout);
            bb.putShort((short) Math.round(Math.max(-1, Math.min(1, mix[i] * k * g)) * 32767));
        }
        Files.createDirectories(VoiceStudio.dir());
        Path out = VoiceStudio.dir().resolve("render-" + U.hex(6) + ".wav");
        Files.write(out, bb.array());
        return out;
    }
}
