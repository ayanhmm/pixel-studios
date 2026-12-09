package pixelstudios;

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
final class VoiceStudio {
    private VoiceStudio() {}

    static final int MAX_PIECES = 40, MAX_SFX = 12;
    static final double MAX_SECONDS = 600;
    static final int MAX_LYRICS = 4000;

    static Path dir() { return VoiceEffects.dir(); }   // (in the studio's core: the scene's Upload uses it too)
    /** The takes of saved voices (never cleared: the studio opens a saved voice again with them). */
    static Path keptDir() { return dir().resolve("kept"); }

    /** (2026-12-02) The plan as kept with a saved voice: its studio takes copied to kept/, each with its address. */
    static Map<String, Object> keep(Map<String, Object> plan) throws IOException, InterruptedException {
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
            for (Map<String, Object> a : Store.AUDIO.values()) if (!U.truthy(a, "source") && U.list(a.get("tags")).contains("user recording")) from(a);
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

    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("voice-studio")) return null;
        if (p.size() >= 2 && p.get(1).equals("voices")) return voices(q, p);   // (2026-12-08) the owner's own voices
        if (p.size() == 3 && p.get(1).equals("music")) return MusicBeds.route(q);   // (2026-12-09) music beds
        if (p.size() == 3 && p.get(1).equals("sfx")) return SoundRecipes.route(q);   // (2026-12-09) sound effects from recipes
        if (p.size() == 3 && p.get(1).equals("sfxr")) return SfxrSounds.route(q);   // (2026-12-09) sounds written as sfxr text
        if (p.size() != 2 || !q.method().equals("POST")) return null;
        try {
            return switch (p.get(1)) {
                case "piece" -> piece(q);
                case "render" -> {
                    Autotune.FOUND.set(new ArrayList<>());
                    try {
                        Path out = render(q.body());
                        yield Api.Resp.ok(U.obj("url", url(out), "duration", Media.duration(out), "keys", new ArrayList<Object>(Autotune.FOUND.get())));   // the keys autotune found
                    } finally { Autotune.FOUND.remove(); }
                }
                case "save" -> save(q.body());
                default -> null;
            };
        } catch (IllegalArgumentException e) {
            return Api.Resp.err(400, e.getMessage());
        } catch (IOException e) {
            return Api.Resp.err(502, "The voice studio couldn't do it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        }
    }

    static String url(Path f) { return "user-data/" + Store.udRel(f); }

    /** A take or a file, made 48 kHz mono WAV. */
    static Api.Resp piece(Api.Req q) throws IOException, InterruptedException {
        if (q.upload() == null) return Api.Resp.err(400, "Send the recording or the audio file.");
        Files.createDirectories(dir());
        Path out = dir().resolve("piece-" + U.hex(6) + ".wav");
        toWav(q.upload(), out);
        double d = Media.duration(out);
        if (d <= 0) { Files.deleteIfExists(out); return Api.Resp.err(400, "That couldn't be read as audio."); }
        if (d > MAX_SECONDS) { Files.deleteIfExists(out); return Api.Resp.err(400, "A piece is at most 10 minutes."); }
        return Api.Resp.ok(U.obj("id", out.getFileName().toString().replaceFirst("\\.wav$", ""), "url", url(out), "duration", d));
    }

    static void toWav(Path in, Path out) throws IOException, InterruptedException { VoiceEffects.toWav(in, out); }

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

    /** The plan rendered into a new WAV (48 kHz mono, peaks at -1 dB at most). */
    static Path render(Map<String, Object> plan) throws IOException, InterruptedException {
        List<Map<String, Object>> pieces = U.maps(plan.get("pieces"));
        if (pieces.isEmpty() || pieces.size() > MAX_PIECES) throw new IllegalArgumentException("A voice needs 1 to " + MAX_PIECES + " pieces.");
        Map<String, Object> clean0 = U.map(plan.get("clean")), voice0 = U.map(plan.get("voice")), fin = U.map(plan.get("finish"));
        List<Map<String, Object>> sfx = U.maps(plan.get("sfx"));
        if (sfx.size() > MAX_SFX) throw new IllegalArgumentException("At most " + MAX_SFX + " sound effects.");
        Files.createDirectories(dir());
        // 1: the pieces joined, each trimmed, at its volume, with its gap after
        List<Path> temps = new ArrayList<>();   // autotuned takes, gone once the voice is made
        try {
        List<String> args = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        int i = 0;
        for (Map<String, Object> x : pieces) {
            Path file = pieceFile(x);
            double from = num(x, "from", 0, MAX_SECONDS, 0), to = num(x, "to", 0, MAX_SECONDS, 0), gap = num(x, "gap", 0, 10, 0), vol = num(x, "volume", 0, 300, 100);
            if (to > 0 && to <= from) throw new IllegalArgumentException("A piece ends before it starts.");
            Map<String, Object> cl = x.get("clean") instanceof Map ? U.map(x.get("clean")) : clean0, vo = x.get("voice") instanceof Map ? U.map(x.get("voice")) : voice0;
            String tune = pick(vo, "autotune", VoiceEffects.AUTOTUNE);
            if (!tune.equals("off")) {   // (2026-12-02) autotuned: trimmed and cleaned first, tuned, then the rest of its voice
                Path tuned = Autotune.tune(file, String.format(Locale.ROOT, "aformat=sample_rates=48000:channel_layouts=mono,atrim=start=%s%s,asetpts=PTS-STARTPTS,volume=%s%s",
                        fmt(from), to > 0 ? ":end=" + fmt(to) : "", fmt(vol / 100), cleanFirst(cl).isEmpty() ? "" : "," + String.join(",", cleanFirst(cl))),
                        tune.equals("hard"), pick(vo, "key", VoiceEffects.KEYS), pick(vo, "scale", VoiceEffects.SCALE), U.str(x, "name"));
                temps.add(tuned);
                List<String> rest = character(cl, vo);
                args.addAll(List.of("-i", tuned.toString()));
                f.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono%s%s[p%d];", i, rest.isEmpty() ? "" : "," + String.join(",", rest), gap > 0 ? ",apad=pad_dur=" + fmt(gap) : "", i));
                i++;
                continue;
            }
            args.addAll(List.of("-i", file.toString()));
            List<String> own = chain(cl, vo);
            f.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono,atrim=start=%s%s,asetpts=PTS-STARTPTS,volume=%s%s%s[p%d];",
                    i, fmt(from), to > 0 ? ":end=" + fmt(to) : "", fmt(vol / 100), own.isEmpty() ? "" : "," + String.join(",", own), gap > 0 ? ",apad=pad_dur=" + fmt(gap) : "", i));
            i++;
        }
        for (int k = 0; k < i; k++) f.append("[p").append(k).append("]");
        f.append("concat=n=").append(i).append(":v=0:a=1[j]");
        double gain = num(fin, "gain", -12, 12, 0);
        f.append(";[j]").append(gain == 0 ? "anull" : "volume=" + fmt(gain) + "dB").append("[v]");
        Path voiced = dir().resolve("render-" + U.hex(6) + ".wav");
        List<String> a1 = new ArrayList<>(args);
        a1.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", voiced.toString()));
        ffmpeg(a1);
        return finish(voiced, fin, sfx);
        } finally {
            for (Path t : temps) Files.deleteIfExists(t);
        }
    }

    /** One take's cleaning, then its voice's character, as ffmpeg filters (empty: as recorded). */
    static List<String> chain(Map<String, Object> clean, Map<String, Object> voice) {
        List<String> chain = new ArrayList<>(cleanFirst(clean));
        chain.addAll(character(clean, voice));
        return chain;
    }

    /** The cleaning that comes before any change to the voice: silence, rumble, noise, gate, de-ess. */
    static List<String> cleanFirst(Map<String, Object> clean) {
        List<String> chain = new ArrayList<>();
        if (U.truthy(clean, "trim_silence")) chain.add("silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.15,areverse,silenceremove=start_periods=1:start_threshold=-45dB:start_silence=0.25,areverse");
        if (U.truthy(clean, "rumble")) chain.add("highpass=f=80");
        switch (pick(clean, "denoise", VoiceEffects.DENOISE)) {
            case "light" -> chain.add("afftdn=nr=12:nf=-40");
            case "strong" -> chain.add("afftdn=nr=24:nf=-35");
            default -> { }
        }
        if (U.truthy(clean, "gate")) chain.add("agate=threshold=0.015:ratio=3:attack=5:release=150");
        if (U.truthy(clean, "deess")) chain.add("deesser=i=0.5");
        return chain;
    }

    /** The voice's character (pitch, speed, tone, look, evenness, echo, level), after the cleaning and any autotune. */
    static List<String> character(Map<String, Object> clean, Map<String, Object> voice) {
        List<String> chain = new ArrayList<>();
        double pitch = num(voice, "pitch", VoiceEffects.PITCH.lo(), VoiceEffects.PITCH.hi(), 0), speed = num(voice, "speed", VoiceEffects.SPEED.lo(), VoiceEffects.SPEED.hi(), 1);
        if (pitch != 0 || speed != 1) chain.add(String.format(Locale.ROOT, "rubberband=pitch=%.5f:tempo=%.4f:formant=preserved", Math.pow(2, pitch / 12), speed));
        double bass = num(voice, "bass", VoiceEffects.BASS.lo(), VoiceEffects.BASS.hi(), 0), treble = num(voice, "treble", VoiceEffects.TREBLE.lo(), VoiceEffects.TREBLE.hi(), 0);
        if (bass != 0) chain.add("bass=g=" + fmt(bass) + ":f=120");
        if (treble != 0) chain.add("treble=g=" + fmt(treble) + ":f=4000");
        switch (pick(voice, "look", VoiceEffects.LOOK)) {
            case "radio" -> chain.add("highpass=f=250,lowpass=f=4000,acompressor=threshold=-20dB:ratio=4:makeup=3");
            case "telephone" -> chain.add("highpass=f=500,lowpass=f=2800,acompressor=threshold=-22dB:ratio=6:makeup=4");
            case "robot" -> chain.add("afftfilt=real='hypot(re,im)*sin(0)':imag='hypot(re,im)*cos(0)':win_size=512:overlap=0.75");
            default -> { }
        }
        if (U.truthy(clean, "compress")) chain.add("acompressor=threshold=-18dB:ratio=3:attack=10:release=150:makeup=2");
        switch (pick(voice, "echo", VoiceEffects.ECHO)) {
            case "room" -> chain.add("aecho=0.8:0.6:40:0.25");
            case "hall" -> chain.add("aecho=0.8:0.7:90|180:0.3|0.2");
            case "cave" -> chain.add("aecho=0.8:0.8:300|600:0.35|0.25");
            default -> { }
        }
        if (U.truthy(clean, "normalize")) chain.add("loudnorm=I=-16:TP=-1.5:LRA=11,aresample=48000");
        return chain;
    }

    /** Fades (they need its length), sound effects at their moments, and a limiter at -1 dB. */
    static Path finish(Path voiced, Map<String, Object> fin, List<Map<String, Object>> sfx) throws IOException, InterruptedException {
        double dur = Media.duration(voiced);
        if (dur <= 0) { Files.deleteIfExists(voiced); throw new IOException("the voice came out empty (all of it trimmed or cut as silence?)"); }
        // 3: fades (they need its length), sound effects at their moments, and a limiter at -1 dB
        double fi = num(fin, "fade_in", 0, 5, 0), fo = num(fin, "fade_out", 0, 5, 0);
        List<String> a2 = new ArrayList<>(List.of("-i", voiced.toString()));
        StringBuilder g = new StringBuilder("[0:a]anull");
        if (fi > 0) g.append(",afade=t=in:d=").append(fmt(Math.min(fi, dur)));
        if (fo > 0) g.append(String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%s", Math.max(0, dur - fo), fmt(Math.min(fo, dur))));
        g.append("[m0];");
        int k = 1;
        for (Map<String, Object> s : sfx) {
            Path file = pieceFile(U.obj("audio", U.str(s, "audio")));
            double at = num(s, "at", 0, MAX_SECONDS, 0), vol = num(s, "volume", 0, 300, 100);
            a2.addAll(List.of("-i", file.toString()));
            long ms = Math.round(at * 1000);
            g.append(String.format(Locale.ROOT, "[%d:a]aformat=sample_rates=48000:channel_layouts=mono,volume=%s,adelay=%d:all=1[s%d];", k, fmt(vol / 100), ms, k));
            k++;
        }
        for (int n = 0; n < k; n++) g.append(n == 0 ? "[m0]" : "[s" + n + "]");
        g.append(k > 1 ? "amix=inputs=" + k + ":duration=first:normalize=0," : "").append("alimiter=limit=0.891:level=false[out]");
        Path out = dir().resolve("render-" + U.hex(6) + ".wav");
        a2.addAll(List.of("-filter_complex", g.toString(), "-map", "[out]", "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
        try { ffmpeg(a2); } finally { Files.deleteIfExists(voiced); }
        return out;
    }

    // ---- (2026-12-08, Ayan: "allow user to add/rename custom voices with his own sliding settings") the owner's own
    // voices: named settings of the Voice and Clean tabs, listed with the ready-made ones in the Voice tab's dropdown.
    // Picking one copies its settings onto the take (or a voice card's effects): changing or deleting it later changes
    // nothing already set. Kept in user-data/settings/voice-studio-voices.json (on its own: this folder's user-data/).
    static final int MAX_VOICES = 60, MAX_NAME = 40;
    static Path voicesFile() { return Layout.dir("settings.json").getParent().resolve("voice-studio-voices.json"); }
    static List<Map<String, Object>> voiceList() { return U.maps(Store.readJson(voicesFile(), U.obj("voices", List.of())).get("voices")); }

    /** GET voice-studio/voices; POST voice-studio/voices {id?, name, clean?, voice?} (a new one, or one renamed or
     *  changed: what isn't sent stays); DELETE voice-studio/voices/&lt;id&gt;. Each answers {voices}. */
    static Api.Resp voices(Api.Req q, List<String> p) {
        synchronized (Store.LOCK) {
            List<Map<String, Object>> all = new ArrayList<>(voiceList());
            String m = q.method();
            if (m.equals("GET") && p.size() == 2) return Api.Resp.ok(U.obj("voices", all));
            if (m.equals("DELETE") && p.size() == 3) {
                Map<String, Object> gone = all.stream().filter(v -> U.str(v, "id").equals(p.get(2))).findFirst().orElse(null);
                if (gone == null) return Api.Resp.err(404, "There's no voice " + p.get(2) + ".");
                all.remove(gone);
                Store.writeJson(voicesFile(), U.obj("voices", all));
                Bin.put("voice-preset", U.str(gone, "name"), List.of(), U.obj("voice", gone));   // (code review 2026-12-08 #7) to Recently deleted
                return Api.Resp.ok(U.obj("voices", all));
            }
            if (!m.equals("POST") || p.size() != 2) return null;
            Map<String, Object> b = q.body();
            for (String k : b.keySet()) if (!List.of("id", "name", "clean", "voice").contains(k)) return Api.Resp.err(400, "A voice has id, name, clean and voice, not " + k);
            String id = U.str(b, "id");
            Map<String, Object> was = id.isEmpty() ? null : all.stream().filter(v -> U.str(v, "id").equals(id)).findFirst().orElse(null);
            if (!id.isEmpty() && was == null) return Api.Resp.err(404, "There's no voice " + id + ".");
            String name = b.containsKey("name") ? U.str(b, "name").strip() : U.str(was, "name");
            if (name.isEmpty() || name.length() > MAX_NAME) return Api.Resp.err(400, "Give the voice a name of 1 to " + MAX_NAME + " characters.");
            if (all.stream().anyMatch(v -> v != was && U.str(v, "name").equalsIgnoreCase(name))) return Api.Resp.err(409, "You already have a voice called “" + name + "”.");
            Map<String, Object> clean = b.containsKey("clean") ? U.map(b.get("clean")) : U.map(was == null ? null : was.get("clean")),
                    voice = b.containsKey("voice") ? U.map(b.get("voice")) : U.map(was == null ? null : was.get("voice"));
            String bad = VoiceEffects.error(U.obj("clean", clean, "voice", voice));
            if (bad != null) return Api.Resp.err(400, bad.replace("effects", "the voice's settings"));
            if (was == null && all.size() >= MAX_VOICES) return Api.Resp.err(400, "You can keep at most " + MAX_VOICES + " voices: delete one first.");
            Map<String, Object> v = new java.util.LinkedHashMap<>();
            v.put("id", was == null ? "vv-" + U.hex(3) : id);
            v.put("name", name);
            v.put("clean", new java.util.LinkedHashMap<>(clean));
            v.put("voice", new java.util.LinkedHashMap<>(voice));
            if (was == null) all.add(v); else all.set(all.indexOf(was), v);
            Store.writeJson(voicesFile(), U.obj("voices", all));
            return Api.Resp.ok(U.obj("voice", v, "voices", all));
        }
    }

    /** A voice made here says so (Source: where it came from). Under the lock. */
    private static void from(Map<String, Object> a) {
        if (a == null) return;
        a.put("source", "voice studio");
        Library.saveAudio(a);
    }

    /** The plan rendered and kept: in Catalog → Audios as a voiceover, and as a scene's voice when one is named. */
    static Api.Resp save(Map<String, Object> body) throws IOException, InterruptedException {
        String name = U.str(body, "name").strip();
        if (name.isEmpty() || name.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
        List<Object> tags = Library.tags(body.get("tags"));
        if (tags == null) return Api.Resp.err(400, Library.TAGS_ERROR);
        if (!tags.contains("user recording")) { tags = new ArrayList<>(tags); tags.add(0, "user recording"); }
        boolean scene = U.truthy(body, "reel") || U.truthy(body, "clip");
        if (scene) {
            synchronized (Store.LOCK) { if (Store.sceneNow(U.str(body, "reel"), U.str(body, "clip")) == null) return Api.Resp.err(404, "That scene isn't there any more."); }
        }
        Map<String, Object> plan = U.map(body.get("plan"));
        // (2026-12-08, Ayan: lyrics on the studio on its own, "kept and timed") a voice not for a scene may carry the
        // words it says: kept on the audio (lyrics) with each word's time (words, seconds into it), timed like a voice
        // piece's (the word-timing model when there is one, else laid over where it speaks); the studio opens it with them
        String lyrics = scene ? "" : U.str(body, "lyrics").strip();
        if (lyrics.length() > MAX_LYRICS) return Api.Resp.err(400, "The words are at most " + MAX_LYRICS + " characters.");
        Path out = render(plan);
        Map<String, Object> studio = keep(plan);   // its takes and settings, to open it again as it was
        List<Object> words = null;
        if (!lyrics.isEmpty()) {
            studio.put("lyrics", lyrics);
            String lang = Scenes.LANGUAGES.contains(U.str(body, "language")) ? U.str(body, "language") : "hinglish";   // (as a scene's, when not said)
            words = VoiceMore.time(out, Media.duration(out), lyrics, lang, "");
        }
        if (scene) {
            Api.Resp r = Voice.attachOwn(U.str(body, "reel"), U.str(body, "clip"), out, "recording", name, tags);
            if (r.status() == 200) synchronized (Store.LOCK) { String id = U.str(U.map(U.map(r.body()).get("audio")), "id"); keepPlan(id, studio); from(Store.AUDIO.get(id)); }
            return r;
        }
        synchronized (Store.LOCK) {
            Map<String, Object> a = Library.keepAudio(out, name, "voice", tags, "Recorded in the voice studio");
            if (!lyrics.isEmpty()) { a.put("lyrics", lyrics); a.put("words", words); }
            keepPlan(U.str(a, "id"), studio);
            from(a);
            return Api.Resp.ok(U.obj("audio", Library.audioOut(a)));
        }
    }

    /** (2026-12-02) A voice card's effects: checked in the core (VoiceEffects), kept even when the studio isn't installed. */
    static String effectsError(Object v) { return VoiceEffects.error(v); }
    static boolean hasEffects(Map<String, Object> fx) { return VoiceEffects.any(fx); }
    /** A made voice with a voice card's effects on it (cleaned, pitched, tuned…), as the studio would: a new WAV. */
    static Path applyEffects(Path wav, Map<String, Object> fx) throws IOException, InterruptedException {
        Files.createDirectories(dir());
        Path piece = dir().resolve("piece-" + U.hex(6) + ".wav");
        toWav(wav, piece);
        try {
            return render(U.obj("pieces", List.of(U.obj("piece", piece.getFileName().toString().replaceFirst("\\.wav$", ""), "clean", U.map(fx.get("clean")), "voice", U.map(fx.get("voice"))))));
        } finally { Files.deleteIfExists(piece); }
    }

    /** The studio plan kept on the saved audio (Catalog → Audios), under the lock. */
    static void keepPlan(String audioId, Map<String, Object> studio) {
        Map<String, Object> a = Store.AUDIO.get(audioId);
        if (a == null) return;
        a.put("studio", studio);
        Library.saveAudio(a);
    }

    /**
     * (2026-12-02, asked by Ayan) Autotune, kept light: the take's pitch is found every 20 ms (YIN, on a 16 kHz copy, in
     * Java), each moment is moved to the nearest note of the key and scale, and ffmpeg's rubberband changes the pitch at
     * those moments (timed commands), keeping the voice's own formants. Soft glides toward the note and corrects most of
     * the way (natural); hard snaps at once (the robotic sound). Quiet or unpitched moments are left as they are.
     */
    static final class Autotune {
        private Autotune() {}
        static final List<String> KEYS = VoiceEffects.KEYS.subList(0, 12);   // the notes (without "auto")
        /** The keys found while rendering (for the page to say which), per request. */
        static final ThreadLocal<List<String>> FOUND = new ThreadLocal<>();
        static final int RATE = 16000, WIN = 1024, HOP = 320;

        static Path tune(Path in, String pre, boolean hard, String key, String scale, String name) throws IOException, InterruptedException {
            Path cut = dir().resolve("render-" + U.hex(6) + ".wav"), cmds = dir().resolve("render-" + U.hex(6) + ".txt"), out = dir().resolve("render-" + U.hex(6) + ".wav");
            try {
                ffmpeg(List.of("-i", in.toString(), "-af", pre, "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", cut.toString()));
                float[] x = pcm16k(cut);
                double[] f0 = pitches(x);
                int k0 = KEYS.indexOf(key);
                String sc = scale;
                if (!sc.equals("chromatic") && (k0 < 0 || sc.equals("auto"))) {   // (2026-12-02) the key, and major or minor, found from the take itself
                    int[] found = detect(f0, k0, sc);
                    if (found == null) sc = "chromatic";   // too little singing to tell: every note
                    else { k0 = found[0]; sc = found[1] == 0 ? "major" : "minor"; }
                    if (FOUND.get() != null) FOUND.get().add((name.isBlank() ? "A take" : name) + ": " + (found == null ? "no clear key (every note)" : KEYS.get(k0) + " " + sc));
                }
                double[] ratio = ratios(f0, hard, Math.max(0, k0), sc);
                StringBuilder c = new StringBuilder("0.000 rubberband pitch 1.00000;\n");
                double last = 1;
                for (int k = 0; k < ratio.length; k++) {
                    if (Math.abs(ratio[k] - last) < 0.002) continue;
                    c.append(String.format(Locale.ROOT, "%.3f rubberband pitch %.5f;\n", k * (double) HOP / RATE, ratio[k]));
                    last = ratio[k];
                }
                Files.writeString(cmds, c.toString());
                ffmpeg(List.of("-i", cut.toString(), "-af", "asendcmd=f='" + cmds.toString().replace("'", "") + "',rubberband=pitch=1:formant=preserved:transients=smooth",
                        "-ac", "1", "-ar", "48000", "-c:a", "pcm_s16le", out.toString()));
                return out;
            } finally {
                Files.deleteIfExists(cut);
                Files.deleteIfExists(cmds);
            }
        }

        /** The take as 16 kHz mono samples (for finding its pitch). */
        static float[] pcm16k(Path wav) throws IOException, InterruptedException {
            Process p = new ProcessBuilder("ffmpeg", "-v", "error", "-nostdin", "-i", wav.toString(), "-f", "s16le", "-ac", "1", "-ar", String.valueOf(RATE), "-").start();
            byte[] b = p.getInputStream().readAllBytes();
            p.getErrorStream().readAllBytes();
            if (p.waitFor() != 0) throw new IOException("its pitch couldn't be read");
            float[] x = new float[b.length / 2];
            for (int i = 0; i < x.length; i++) x[i] = (short) ((b[2 * i] & 0xff) | (b[2 * i + 1] << 8)) / 32768f;
            return x;
        }

        /** The pitch (Hz) every 20 ms, 0 where it's quiet or has no clear pitch. */
        static double[] pitches(float[] x) {
            int n = Math.max(0, (x.length - WIN) / HOP + 1);
            double[] f = new double[n];
            for (int k = 0; k < n; k++) f[k] = yin(x, k * HOP);
            return f;
        }

        // Krumhansl–Kessler key profiles: how much each note of a key is heard in music in that key (from the tonic up)
        static final double[] MAJOR = {6.35, 2.23, 3.48, 2.33, 4.38, 4.09, 2.52, 5.19, 2.39, 3.66, 2.29, 2.88};
        static final double[] MINOR = {6.33, 2.68, 3.52, 5.38, 2.60, 3.53, 2.54, 4.75, 3.98, 2.69, 3.34, 3.17};

        /** The take's key {tonic 0–11, 0 major | 1 minor}: the notes it sings most (time on each) matched against every key's
         *  profile, the best correlation winning. A key or a mode already given stays. Null with under a second of pitch. */
        static int[] detect(double[] f0, int key, String scale) {
            double[] hist = new double[12];
            int voiced = 0;
            for (double f : f0) {
                if (f <= 0) continue;
                double midi = 69 + 12 * Math.log(f / 440) / Math.log(2);
                hist[Math.floorMod((int) Math.round(midi), 12)]++;
                voiced++;
            }
            if (voiced < 50) return null;
            int[] best = null;
            double top = -2;
            for (int mode = 0; mode < 2; mode++) {
                if ((scale.equals("major") && mode == 1) || (scale.equals("minor") && mode == 0)) continue;
                for (int k = 0; k < 12; k++) {
                    if (key >= 0 && k != key) continue;
                    double[] prof = new double[12];
                    for (int i = 0; i < 12; i++) prof[(i + k) % 12] = (mode == 0 ? MAJOR : MINOR)[i];
                    double r = corr(hist, prof);
                    if (r > top) { top = r; best = new int[] {k, mode}; }
                }
            }
            return best;
        }
        static double corr(double[] a, double[] b) {
            double ma = 0, mb = 0;
            for (int i = 0; i < 12; i++) { ma += a[i] / 12; mb += b[i] / 12; }
            double num = 0, da = 0, db = 0;
            for (int i = 0; i < 12; i++) { num += (a[i] - ma) * (b[i] - mb); da += (a[i] - ma) * (a[i] - ma); db += (b[i] - mb) * (b[i] - mb); }
            return da == 0 || db == 0 ? 0 : num / Math.sqrt(da * db);
        }

        /** For each 20 ms: how much to move the pitch (1 = leave it). */
        static double[] ratios(double[] f0s, boolean hard, int key, String scale) {
            int n = f0s.length;
            double[] out = new double[n];
            int[] steps = scale.equals("major") ? new int[] {0, 2, 4, 5, 7, 9, 11} : scale.equals("minor") ? new int[] {0, 2, 3, 5, 7, 8, 10} : new int[] {0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11};
            double cur = 1;
            for (int k = 0; k < n; k++) {
                double f0 = f0s[k], want = 1;
                if (f0 > 0) {
                    double midi = 69 + 12 * Math.log(f0 / 440) / Math.log(2), best = midi, gap = 99;
                    for (int o = -1; o <= 11; o++) for (int s : steps) {
                        double note = 12 * o + key + s;   // a note of the scale (MIDI numbers, octaves around the voice)
                        if (Math.abs(note - midi) < gap) { gap = Math.abs(note - midi); best = note; }
                    }
                    want = Math.pow(2, (best - midi) / 12 * (hard ? 1 : 0.75));
                    want = Math.max(0.75, Math.min(1.33, want));
                }
                cur = hard ? want : cur + (want - cur) * 0.35;   // soft: a glide, not a jump
                out[k] = cur;
            }
            return out;
        }

        /** The pitch (Hz) of one window (YIN), or 0 when it's quiet or has no clear pitch. */
        static double yin(float[] x, int at) {
            int half = WIN / 2, minLag = RATE / 600, maxLag = Math.min(half - 1, RATE / 70);
            double e = 0;
            for (int i = 0; i < WIN; i++) e += x[at + i] * x[at + i];
            if (Math.sqrt(e / WIN) < 0.01) return 0;   // quieter than about -40 dB
            double[] d = new double[maxLag + 1];
            for (int lag = 1; lag <= maxLag; lag++) {
                double s = 0;
                for (int i = 0; i < half; i++) { double v = x[at + i] - x[at + i + lag]; s += v * v; }
                d[lag] = s;
            }
            double run = 0;
            for (int lag = 1; lag <= maxLag; lag++) {
                run += d[lag];
                double cm = run == 0 ? 1 : d[lag] * lag / run;
                if (lag >= minLag && cm < 0.15) {
                    while (lag + 1 <= maxLag && d[lag + 1] * (lag + 1) / (run + d[lag + 1]) < cm) { lag++; run += d[lag]; cm = d[lag] * lag / run; }
                    return (double) RATE / lag;
                }
            }
            return 0;
        }
    }

    private static void ffmpeg(List<String> args) throws IOException, InterruptedException {
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-nostdin"));
        cmd.addAll(args);
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String log = new String(p.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        if (p.waitFor() != 0) throw new IOException("ffmpeg: " + U.head(log.strip(), 400));
    }

}
