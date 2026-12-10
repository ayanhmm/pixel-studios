package pixelstudios.addons.voicestudio;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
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
        if (in.get(VoiceStudioKeys.ABC) != null) {   // (2026-12-09) a tune written in ABC notation: it is the melody, its chord symbols the chords
            if (!(in.get(VoiceStudioKeys.ABC) instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
            tune = AbcNotation.parse(a);
            abc = a;
            if (in.get(VoiceStudioKeys.MELODY) != null) melody = String.valueOf(in.get(VoiceStudioKeys.MELODY));
            if (!List.of("flute", "piano").contains(melody)) throw new IllegalArgumentException("melody is flute or piano");
        } else if (in.get(VoiceStudioKeys.MELODY) != null) throw new IllegalArgumentException("melody goes with an abc tune");
        String mood = in.get(VoiceStudioKeys.MOOD) == null ? "calm" : String.valueOf(in.get(VoiceStudioKeys.MOOD));
        Mood m = MOODS.get(mood);
        if (m == null) throw new IllegalArgumentException("mood is " + String.join(", ", MOOD_IDS));
        String key = in.get(Keys.KEY) == null ? KEYS.get(tune != null ? tune.tonic() : m.key()) : String.valueOf(in.get(Keys.KEY));
        if (!KEYS.contains(key)) throw new IllegalArgumentException("key is " + String.join(", ", KEYS));
        double dflt = tune != null && tune.quarterBpm() > 0 ? tune.quarterBpm() : m.tempo();
        if (in.get(VoiceStudioKeys.TEMPO) == null && (dflt < 40 || dflt > 160)) throw new IllegalArgumentException("the tune's Q: tempo is " + Math.round(dflt) + " quarter notes a minute; a music bed is 40 to 160 (change Q:)");
        double tempo = VoiceStudio.num(in, "tempo", 40, 160, dflt);
        double tuneSecs = tune == null ? 0 : tune.length() * 240 / Math.round(tempo);
        double length = VoiceStudio.num(in, "length", MIN_SECONDS, MAX_SECONDS, tune == null ? 30 : Math.max(MIN_SECONDS, Math.min(MAX_SECONDS, Math.ceil(tuneSecs) + 2)));
        List<Object> ins = new ArrayList<>();
        if (in.get(VoiceStudioKeys.INSTRUMENTS) == null) { ins.addAll(m.instruments()); if (tune != null) { ins.remove(VoiceStudioKeys.FLUTE); ins.remove(VoiceStudioKeys.PIANO); } }
        else {
            if (!(in.get(VoiceStudioKeys.INSTRUMENTS) instanceof List<?> l) || (l.isEmpty() && tune == null)) throw new IllegalArgumentException("instruments is a list of at least one of " + String.join(", ", INSTRUMENTS));
            for (Object o : l) { String s = String.valueOf(o); if (!INSTRUMENTS.contains(s)) throw new IllegalArgumentException("an instrument is one of " + String.join(", ", INSTRUMENTS)); if (!ins.contains(s) && !(tune != null && (s.equals("flute") || s.equals("piano")))) ins.add(s); }   // (with an abc tune the melody instrument plays the tune)
        }
        long seed;
        if (in.get(VoiceStudioKeys.SEED) == null) seed = new Random().nextInt(Integer.MAX_VALUE);
        else {
            if (!(in.get(VoiceStudioKeys.SEED) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Integer.MAX_VALUE || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("seed is a whole number, 0 to 2147483647");
            seed = n.longValue();
        }
        Map<String, Object> out = U.obj(VoiceStudioKeys.MOOD, mood, Keys.KEY, key, VoiceStudioKeys.TEMPO, Math.round(tempo), Keys.LENGTH, Math.round(length), VoiceStudioKeys.INSTRUMENTS, ins, VoiceStudioKeys.SEED, seed);
        if (tune != null) { out.put(VoiceStudioKeys.ABC, abc); out.put(VoiceStudioKeys.MELODY, melody); }
        return out;
    }

    // ------------------------------------------------------------ routes

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() != 3 || !p.get(1).equals("music")) return null;
        try {
            if (q.method().equals("GET") && p.get(2).equals("moods")) return Resp.ok(catalog());
            if (!q.method().equals("POST")) return null;
            switch (p.get(2)) {
                case "abc": {   // (2026-12-09) read a tune's ABC text and say what is in it
                    if (!(q.body().get(VoiceStudioKeys.ABC) instanceof String a)) throw new IllegalArgumentException("abc is the tune written as text (ABC notation)");
                    AbcNotation.Tune t = AbcNotation.parse(a);
                    return Resp.ok(U.obj(Keys.TITLE, t.title(), Keys.KEY, t.key(), VoiceStudioKeys.TONIC, KEYS.get(t.tonic()), VoiceStudioKeys.TEMPO, Math.round(t.quarterBpm()), Keys.NOTES, t.noteCount(), Keys.VOICES, t.voices().size(), VoiceStudioKeys.CHORDS, t.chords().size(), VoiceStudioKeys.BEATS, Math.round(t.length() * 4 * 100) / 100.0));
                }
                case "render": {
                    Map<String, Object> s = settings(U.map(q.body().get(Keys.SETTINGS)));
                    Path out = render(s);
                    return Resp.ok(U.obj(Keys.URL, VoiceStudio.url(out), Keys.DURATION, Probe.duration(out), Keys.SETTINGS, s));
                }
                case "save": {
                    String name = U.str(q.body(), Keys.NAME).strip();
                    if (name.isEmpty() || name.length() > 80) return Resp.err(400, "Give it a name of at most 80 characters.");
                    List<Object> tags = MediaDetails.tags(q.body().get(Keys.TAGS));
                    if (tags == null) return Resp.err(400, MediaDetails.TAGS_ERROR);
                    Map<String, Object> s = settings(U.map(q.body().get(Keys.SETTINGS)));
                    List<Object> all = new ArrayList<>(List.of("music bed", String.valueOf(s.get(VoiceStudioKeys.MOOD))));
                    for (Object t : tags) if (!all.contains(t) && all.size() < 12) all.add(t);
                    Path out = render(s);
                    synchronized (Store.LOCK) {
                        Map<String, Object> a = MediaStore.keepAudio(out, name, "music", all, "Made in the voice studio: a " + s.get(VoiceStudioKeys.MOOD) + " music bed in " + s.get(Keys.KEY) + " at " + s.get(VoiceStudioKeys.TEMPO) + " bpm");
                        a.put(VoiceStudioKeys.MUSIC, s);
                        MediaStore.saveAudio(a);
                        return Resp.ok(U.obj(Keys.AUDIO, Library.audioOut(a)));
                    }
                }
                default: return null;
            }
        } catch (IllegalArgumentException e) { return Resp.err(400, e.getMessage()); }
        catch (IOException e) { return Resp.err(502, "The music bed couldn't be made: " + e.getMessage()); }
    }

    static Map<String, Object> catalog() {
        List<Object> moods = new ArrayList<>();
        for (Mood m : MOODS.values()) moods.add(U.obj(Keys.ID, m.id(), Keys.NAME, m.name(), VoiceStudioKeys.ABOUT, m.about(), Keys.KEY, KEYS.get(m.key()), VoiceStudioKeys.TEMPO, m.tempo(), VoiceStudioKeys.INSTRUMENTS, new ArrayList<Object>(m.instruments())));
        return U.obj(VoiceStudioKeys.MOODS, moods, Keys.KEYS, new ArrayList<Object>(KEYS), VoiceStudioKeys.INSTRUMENTS, new ArrayList<Object>(INSTRUMENTS),
                VoiceStudioKeys.LIMITS, U.obj(VoiceStudioKeys.TEMPO, List.of(40, 160), Keys.LENGTH, List.of(MIN_SECONDS, MAX_SECONDS)));
    }

    // ------------------------------------------------------------ the sound












    // ---- a tune written in ABC notation (2026-12-09): its notes are the melody, its chord symbols the pad and the bass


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
        Mood m = MOODS.get(String.valueOf(s.get(VoiceStudioKeys.MOOD)));
        int key = KEYS.indexOf(String.valueOf(s.get(Keys.KEY)));
        double tempo = ((Number) s.get(VoiceStudioKeys.TEMPO)).doubleValue(), secs = ((Number) s.get(Keys.LENGTH)).doubleValue();
        long seed = ((Number) s.get(VoiceStudioKeys.SEED)).longValue();
        List<?> ins = (List<?>) s.get(VoiceStudioKeys.INSTRUMENTS);
        AbcNotation.Tune tune = s.get(VoiceStudioKeys.ABC) == null ? null : AbcNotation.parse(String.valueOf(s.get(VoiceStudioKeys.ABC)));
        float[] mix = new float[(int) Math.round(secs * SR)];
        // each instrument its own random stream, so adding one never changes another's notes
        if (ins.contains("tanpura")) BedInstruments.tanpura(mix, key, tempo, secs, new Random(seed * 31 + 1));
        if (tune != null) {
            BedTunes.abcChords(mix, tune, ins.contains("pad"), ins.contains("bass"), tempo, secs);
            BedTunes.abcMelody(mix, tune, "piano".equals(s.get(VoiceStudioKeys.MELODY)), tempo, secs, new Random(seed * 31 + 3));
        } else {
            if (ins.contains("pad")) BedInstruments.pad(mix, m, key, tempo, secs);
            if (ins.contains("bass")) BedInstruments.bass(mix, m, key, tempo, secs);
            if (ins.contains("piano")) BedInstruments.piano(mix, m, key, tempo, secs, new Random(seed * 31 + 2));
            if (ins.contains("flute")) BedInstruments.flute(mix, m, key, tempo, secs, new Random(seed * 31 + 3));
        }
        if (ins.contains("tabla")) BedInstruments.tabla(mix, m, key, tempo, secs, new Random(seed * 31 + 4));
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
