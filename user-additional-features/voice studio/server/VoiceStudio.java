package pixelstudios.addons.voicestudio;

import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.voicestudio.voices.MyVoices;
import pixelstudios.addons.voicestudio.voices.VoiceAutotune;
import pixelstudios.store.Store;
import pixelstudios.voices.VoiceEffects;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 🎙 Voice studio (2026-12-02, asked by Ayan; an add-on since 2026-12-03: Pixel Studios/user-additional-features/voice
 * studio, built with the studio when its folder is there, see AddOns): record a voice live in the page (or bring in files and Catalog audio), and
 * shape it with light ffmpeg filters, nothing heavy for an 8 GB Mac: join takes in any order with gaps, trim each, cut
 * silence, remove noise and rumble, a noise gate, de-ess, compress, level the loudness, change the pitch (rubberband) and
 * speed, echo, radio / telephone / robot looks, bass and treble, fades and gain, and sound effects at moments. The page
 * keeps the plan; the server renders it on demand.
 *
 * <ul>
 * <li>{@code POST /api/voice-studio/piece} (a file: a take from the microphone, or one from the Mac) → {id, url, duration}:
 *     kept as 48 kHz mono WAV in user-data/media/audio/files/voice-studio/ (working files; a day's old ones are cleared at
 *     start).</li>
 * <li>{@code POST /api/voice-studio/render {plan}} → {url, duration}: a preview of the plan.</li>
 * <li>{@code POST /api/voice-studio/save {plan, name, tags, reel?, clip?}} → {audio, clip?}: the result into Catalog →
 *     Audios (a voiceover, tagged "user recording" and the tags given), and the scene's voice when reel and clip are
 *     given.</li>
 * </ul>
 * A plan: {pieces: [{piece (a piece id) | audio (a Catalog audio id), from?, to? (seconds), gap? (silence after, s),
 * volume? (%), clean?, voice? (this take's own, else the plan's)}] (1–40), clean: {trim_silence, denoise: off|light|strong, rumble, gate, deess, compress, normalize},
 * voice: {pitch: -12–12 semitones, speed: 0.5–2, echo: none|room|hall|cave, look: none|radio|telephone|robot, bass:
 * -10–10 dB, treble: -10–10 dB}, finish: {fade_in, fade_out: 0–5 s, gain: -12–12 dB}, sfx: [{audio, at: s, volume: %}]
 * (up to 12)}.
 */
public final class VoiceStudio {
    private VoiceStudio() {}

    static final int MAX_PIECES = 40, MAX_SFX = 12;
    static final double MAX_SECONDS = 600;
    public static final int MAX_LYRICS = 4000;

    public static Path dir() { return VoiceEffects.dir(); }   // (in the studio's core: the scene's Upload uses it too)
    /** The takes of saved voices (never cleared: the studio opens a saved voice again with them). */
    static Path keptDir() { return dir().resolve("kept"); }

    /** (2026-12-02) The plan as kept with a saved voice: its studio takes copied to kept/, each with its address. */
    public static Map<String, Object> keep(Map<String, Object> plan) throws IOException, InterruptedException {
        Files.createDirectories(keptDir());
        List<Object> ps = new ArrayList<>();
        Map<String, String> copied = new java.util.HashMap<>();   // a take split in two is kept once
        for (Map<String, Object> x : U.maps(plan.get("pieces"))) {
            Map<String, Object> y = new java.util.LinkedHashMap<>(x);
            // a take, or (2026-12-02) a Catalog audio: kept as a copy, as editing a voice sends the one before to Recently deleted
            String src = U.str(x, "piece").startsWith("piece-") ? U.str(x, "piece") : U.truthy(x, "audio") ? "audio:" + U.str(x, "audio") : "";
            if (!src.isEmpty()) {
                String id = copied.get(src);
                if (id == null) {
                    id = "kept-" + U.hex(6);
                    if (src.startsWith("audio:")) toWav(pieceFile(x), keptDir().resolve(id + ".wav")); else Files.copy(pieceFile(x), keptDir().resolve(id + ".wav"));
                    copied.put(src, id);
                }
                y.remove("audio");
                y.put("piece", id);
            }
            if (U.truthy(y, "piece")) y.put("url", url((U.str(y, "piece").startsWith("kept-") ? keptDir() : dir()).resolve(U.str(y, "piece") + ".wav")));
            if (U.str(y, "name").length() > 40) y.put("name", U.head(U.str(y, "name"), 40));
            ps.add(y);
        }
        Map<String, Object> out = new java.util.LinkedHashMap<>(plan);
        out.put("pieces", ps);
        return out;
    }

    /** The studio's working files older than a day: takes and previews nobody saved. */
    static void tidy() {
        synchronized (Store.LOCK) {   // (2026-12-03) recordings saved before they said where they came from
            for (Map<String, Object> a : Store.AUDIO.values()) if (!U.truthy(a, "source") && U.list(a.get("tags")).contains("user recording")) MyVoices.from(a);
        }
        Path d = dir();
        if (!Files.isDirectory(d)) return;
        long cut = System.currentTimeMillis() - 24L * 3600 * 1000;
        try (var s = Files.list(d)) {
            s.filter(f -> f.getFileName().toString().matches("(piece|render)-[0-9a-f]+\\.wav")).forEach(f -> {
                try { if (Files.getLastModifiedTime(f).toMillis() < cut) Files.deleteIfExists(f); } catch (IOException ignored) { /* next time */ }
            });
        } catch (IOException ignored) { /* nothing to tidy */ }
    }

    static Resp route(Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("voice-studio")) return null;
        if (p.size() >= 2 && p.get(1).equals("voices")) return MyVoices.voices(q, p);   // (2026-12-08) the owner's own voices
        if (p.size() == 3 && p.get(1).equals("music")) return MusicBeds.route(q);   // (2026-12-09) music beds
        if (p.size() == 3 && p.get(1).equals("sfx")) return SoundRecipes.route(q);   // (2026-12-09) sound effects from recipes
        if (p.size() == 3 && p.get(1).equals("sfxr")) return SfxrSounds.route(q);   // (2026-12-09) sounds written as sfxr text
        if (p.size() != 2 || !q.method().equals("POST")) return null;
        try {
            return switch (p.get(1)) {
                case "piece" -> piece(q);
                case "render" -> {
                    VoiceAutotune.Autotune.FOUND.set(new ArrayList<>());
                    try {
                        Path out = VoiceRenderChain.render(q.body());
                        yield Resp.ok(U.obj("url", url(out), "duration", Probe.duration(out), "keys", new ArrayList<Object>(VoiceAutotune.Autotune.FOUND.get())));   // the keys autotune found
                    } finally { VoiceAutotune.Autotune.FOUND.remove(); }
                }
                case "save" -> MyVoices.save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) {
            return Resp.err(400, e.getMessage());
        } catch (IOException e) {
            return Resp.err(502, "The voice studio couldn't do it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Resp.err(500, "Interrupted");
        }
    }

    static String url(Path f) { return "user-data/" + UserData.relative(f); }

    /** A take or a file, made 48 kHz mono WAV. */
    static Resp piece(Req q) throws IOException, InterruptedException {
        if (q.upload() == null) return Resp.err(400, "Send the recording or the audio file.");
        Files.createDirectories(dir());
        Path out = dir().resolve("piece-" + U.hex(6) + ".wav");
        toWav(q.upload(), out);
        double d = Probe.duration(out);
        if (d <= 0) { Files.deleteIfExists(out); return Resp.err(400, "That couldn't be read as audio."); }
        if (d > MAX_SECONDS) { Files.deleteIfExists(out); return Resp.err(400, "A piece is at most 10 minutes."); }
        return Resp.ok(U.obj("id", out.getFileName().toString().replaceFirst("\\.wav$", ""), "url", url(out), "duration", d));
    }

    public static void toWav(Path in, Path out) throws IOException, InterruptedException { VoiceEffects.toWav(in, out); }

    /** The file a plan's piece names: a studio piece, or a Catalog audio. */
    static Path pieceFile(Map<String, Object> x) {
        if (U.truthy(x, "piece")) {
            String id = U.str(x, "piece");
            if (!id.matches("(piece|kept)-[0-9a-f]{12}")) throw new IllegalArgumentException("No such piece: " + id);
            Path f = (id.startsWith("kept-") ? keptDir() : dir()).resolve(id + ".wav");
            if (!Files.isRegularFile(f)) throw new IllegalArgumentException("A take is gone (the studio keeps them a day): record it again.");
            return f;
        }
        Map<String, Object> a;
        synchronized (Store.LOCK) { a = Store.AUDIO.get(U.str(x, "audio")); }
        if (a == null) throw new IllegalArgumentException("There's no audio '" + U.str(x, "audio") + "' in Catalog → Audios.");
        return Config.UD.resolve(U.str(a, "file"));
    }

    static double num(Map<String, Object> m, String k, double lo, double hi, double dflt) {
        if (m.get(k) == null) return dflt;
        if (!(m.get(k) instanceof Number n) || n.doubleValue() < lo || n.doubleValue() > hi) throw new IllegalArgumentException(k + " is " + fmt(lo) + " to " + fmt(hi));
        return n.doubleValue();
    }
    static String pick(Map<String, Object> m, String k, List<String> ok) {
        String v = m.get(k) == null ? ok.get(0) : String.valueOf(m.get(k));
        if (!ok.contains(v)) throw new IllegalArgumentException(k + " is " + String.join(", ", ok));
        return v;
    }
    static String fmt(double v) { return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.3f", v); }
}
