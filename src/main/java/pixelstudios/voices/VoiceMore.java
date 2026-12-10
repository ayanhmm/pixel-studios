package pixelstudios.voices;

import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Ranges;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRunner;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** (2026-12-08, Ayan: "clip-level voice: several audios, each with a start"; he chose: a list, each starting after the
 *  previous one with a gap, or at a moment of the scene plus seconds; captions and mouth follow.) A scene's voice stays
 *  {@code voice} (the first piece, as before); the pieces after it are {@code voice_more: [{audio, start: "after" |
 *  <a moment, like a sound's when>, offset?, text?, words?, duration}]}, at most {@value #MAX}. {@code audio} is one of
 *  your audios (Catalog → Audios); {@code text} is what it says (its words are timed once, by the project's word-timing
 *  model when there is one, else spread over where it speaks, and kept as {@code words}, seconds into the piece).
 *  The page works out when each piece starts (only it knows a scene's moments) and tells the studio before a build
 *  ({@code voice_times}, beside the SFX times), which mixes them in. A scene without {@code voice_more} is as before. */
public final class VoiceMore {
    private VoiceMore() {}

    static final int MAX = 5, MAX_TEXT = 600, MAX_WORDS = 400;

    /** What's wrong with a list of pieces as sent ({audio, start, offset?, text?}), or null. */
    public static String error(Object v, boolean imported) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > MAX) return "voice_more is a list of at most " + MAX + " pieces {audio, start, offset?, text?}";
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each voice piece is {audio, start, offset?, text?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "start", "offset", "text", "words", "duration").contains(k) || (!imported && List.of("words", "duration").contains(k)))
                return "a voice piece has audio, start, offset and text" + (imported ? ", words and duration" : " (its words and length are worked out here)");
            if (!Store.AUDIO.containsKey(U.str(x, "audio"))) return "a voice piece's audio is one of your audios (Catalog → Audios): " + U.str(x, "audio") + " isn't";
            String start = U.str(x, "start");
            if (!start.equals("after") && !SoundMoments.SFX_WHEN.matcher(start).matches()) return "a voice piece starts \"after\" the one before, or at a moment of the scene like a sound's (start, word:<n>, in:characters.<n>, action:characters.<n>.<k>…)";
            boolean after = start.equals("after");
            if (x.get("offset") != null && (!(x.get("offset") instanceof Number) || !Ranges.inRange(x.get("offset"), after ? 0 : -5, 30)))
                return after ? "a voice piece's gap after the one before is 0 to 30 s" : "a voice piece's seconds after its moment are -5 to 30";
            if (x.get("text") != null && (!(x.get("text") instanceof String t) || t.length() > MAX_TEXT)) return "a voice piece's text is at most " + MAX_TEXT + " characters";
            if (imported && x.get("words") != null && wordsError(x.get("words")) != null) return wordsError(x.get("words"));
        }
        return null;
    }

    static String wordsError(Object v) {
        if (!(v instanceof List) || U.list(v).size() > MAX_WORDS) return "a voice piece's words are a list of at most " + MAX_WORDS;
        for (Object o : U.list(v)) { Map<String, Object> w = U.map(o);
            if (!(w.get("start") instanceof Number) || !(w.get("end") instanceof Number) || U.num(w, "start") < 0 || U.num(w, "end") < U.num(w, "start") || U.num(w, "end") > 600)
                return "each of a voice piece's words is {word, start, end} (seconds into the piece)"; }
        return null;
    }

    /** One piece as kept: its own fields, its length from its audio, and its words (kept from before when its audio and
     *  text are the same, else timed now). */
    record Ask(Map<String, Object> in, Map<String, Object> before) {}

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice-more {pieces}: the scene's voice pieces after its first (an empty list
     *  takes them all off). Words are timed outside the lock (a timing model can take a while). */
    public static Resp set(String rid, String cid, Map<String, Object> body) throws IOException, InterruptedException {
        Object v = body.get("pieces");
        if (v == null) v = List.of();
        String lang, pick;
        List<Ask> asks = new ArrayList<>();
        synchronized (Store.LOCK) {
            String bad = error(v, false);
            if (bad != null) return Resp.err(400, bad);
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> eff = Records.effective(Records.project(reel), reel);
            lang = U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");
            List<Map<String, Object>> had = U.maps(clip.get("voice_more"));
            for (Object o : U.list(v)) {
                Map<String, Object> x = U.map(o), same = null;
                for (Map<String, Object> h : had) if (U.str(h, "audio").equals(U.str(x, "audio")) && U.str(h, "text").strip().equals(U.str(x, "text").strip())) { same = h; break; }
                asks.add(new Ask(new LinkedHashMap<>(x), same));
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Ask a : asks) {
            Map<String, Object> x = a.in(), au;
            synchronized (Store.LOCK) { au = Store.AUDIO.get(U.str(x, "audio")); }
            if (au == null) return Resp.err(409, "One of its audios was deleted meanwhile, so nothing was saved.");
            Map<String, Object> p = new LinkedHashMap<>();
            p.put("audio", U.str(x, "audio"));
            p.put("start", U.str(x, "start"));
            if (x.get("offset") != null && U.num(x, "offset") != 0) p.put("offset", U.round3(U.num(x, "offset")));
            String text = U.str(x, "text").strip();
            if (!text.isEmpty()) p.put("text", text);
            Path file = Config.UD.resolve(U.str(au, "file"));
            double dur = U.num(au, "duration") > 0 ? U.num(au, "duration") : Probe.duration(file);
            p.put("duration", U.round3(dur));
            if (!text.isEmpty()) {
                if (a.before() != null && a.before().get("words") != null) p.put("words", a.before().get("words"));
                else p.put("words", time(file, dur, text, lang, pick));
            }
            out.add(p);
        }
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(409, "The scene was deleted meanwhile, so nothing was saved.");
            if (out.isEmpty()) { clip.remove("voice_more"); clip.remove("voice_times"); } else { clip.put("voice_more", out); pruneTimes(clip); }
            if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                double end = chainEnd(clip);
                if (end > 0) { clip.put("length", Math.round((end + 0.65) * 10) / 10.0); clip.put("length_auto", true); }   // as the page counts it (sceneSecs): the voice alone is its length + 0.8
            }
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(Model.clipOut(reel, clip));
        }
    }

    /** Where its voice ends, the pieces counted one after another (a piece at a moment counted as following the one
     *  before): what an automatic length grows to. The page counts the same way (sceneSecs). */
    /** (code review 2026-12-08 #22) the page's times of pieces the scene no longer has are dropped: they'd still be mixed in. */
    public static void pruneTimes(Map<String, Object> clip) {
        if (!(clip.get("voice_times") instanceof List)) return;
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> pc : U.maps(clip.get("voice_more"))) have.add(U.str(pc, "audio"));
        List<Object> keep = new ArrayList<>();
        for (Map<String, Object> x : U.maps(clip.get("voice_times"))) if (have.contains(U.str(x, "audio"))) keep.add(x);
        if (keep.isEmpty()) clip.remove("voice_times"); else clip.put("voice_times", keep);
    }

    static double chainEnd(Map<String, Object> clip) {
        Map<String, Object> v = U.map(clip.get("voice"));
        double end = U.num(v, "duration") > 0 ? U.num(v, "duration") + 0.15 : 0;
        for (Map<String, Object> p : U.maps(clip.get("voice_more")))
            end += Math.max(0, U.num(p, "offset")) + U.num(p, "duration");
        return end;
    }

    /** Its words, seconds into the piece: heard by the word-timing model when there is one, laid over where it speaks. */
    public static List<Object> time(Path file, double dur, String text, String lang, String pick) throws IOException, InterruptedException {
        Files.createDirectories(VoiceEffects.dir());
        Path wav = Files.createTempFile(VoiceEffects.dir().toAbsolutePath(), "piece-", ".wav");
        try {
            VoiceEffects.toWav(file, wav);
            List<double[]> sp = SpeechAlign.speech(wav, dur);
            List<Object> heard = null;
            Map<String, Object> tm = VoiceTiming.timingModel(pick);
            if (tm != null && ModelRunner.ensure(U.str(tm, "id")) == null) {
                HttpResponse<byte[]> r = VoiceTiming.post(tm, "/timings", Files.readAllBytes(wav), "audio/wav", Map.of("X-Language", lang));
                ModelRunner.used(U.str(tm, "id"));
                if (r.statusCode() == 200) heard = SpeechAlign.cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
            }
            return OwnVoice.alignOwn(text, heard == null ? List.of() : heard, dur, sp);
        } finally { Files.deleteIfExists(wav); }
    }

    /** (2026-12-08, Ayan: "each of the voices have all 3: ✨ Generate, Upload and Voiceover") POST
     *  /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice-more/speak {text, pick?}: a voice piece's words spoken by a voice model with
     *  one of the video's or project's voices (pick: its id; empty = the scene's own), kept in Catalog → Audios as a
     *  generated voiceover. Returns {audio}: the page then makes it the piece's audio (POST …/voice-more). Outside the lock. */
    public static Resp speak(String rid, String cid, Map<String, Object> body) throws IOException, InterruptedException {
        String text = U.str(body, "text").strip(), lang, voice, model, title, effName;
        double speedX = 1;
        Map<String, Object> effects = null;
        if (text.isEmpty()) return Resp.err(400, "Write what it says first.");
        if (text.length() > MAX_TEXT) return Resp.err(400, "What it says is at most " + MAX_TEXT + " characters.");
        Map<String, Object> reel;
        int index;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            Map<String, Object> clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> eff = Records.effective(Records.project(reel), reel), pv = null;
            String pick = U.str(body, "pick");
            if (!pick.isEmpty()) { for (Map<String, Object> v : ProjectVoices.voicesFor(reel)) if (U.str(v, "id").equals(pick)) pv = v; if (pv == null) return Resp.err(400, "That voice isn't one of this video's or its project's any more."); }
            else pv = ProjectVoices.voiceOf(reel, clip);
            model = pv != null ? U.str(pv, "model") : "";
            voice = pv != null && U.truthy(pv, "voice") ? U.str(pv, "voice") : U.str(eff, "voice");
            lang = pv != null && U.truthy(pv, "language") ? U.str(pv, "language") : U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            if (pv != null && pv.get("speed") instanceof Number n) speedX = n.doubleValue();
            if (pv != null && pv.get("effects") instanceof Map<?, ?> fx && VoiceEffects.any(U.map(fx))) effects = new LinkedHashMap<>(U.map(fx));
            effName = pv == null ? "" : U.str(pv, "name");
            title = U.str(reel, "title");
            index = U.maps(reel.get("clips")).indexOf(clip) + 1;
        }
        Map<String, Object> e = ProjectVoices.modelFor(reel, model);
        if (e == null) return Resp.err(400, "No voice model to speak it: add one in Connections → Audio → Locally hosted (goonj, Kokoro…), or upload or record it.");
        if (voice.isBlank() && !U.list(e.get("voices")).isEmpty()) voice = String.valueOf(U.list(e.get("voices")).get(0));
        String bad = ModelRunner.ensure(U.str(e, "id"));
        if (bad != null) return Resp.err(502, bad);
        byte[] req = Json.write(U.obj("text", text, "language", lang, "voice", voice, "speed", U.round3(speedX))).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = VoiceTiming.post(e, "/speak", req, "application/json", Map.of());
        ModelRunner.used(U.str(e, "id"));
        if (r.statusCode() != 200) return Resp.err(502, U.str(e, "name") + " couldn't speak it: it answered " + r.statusCode() + ".");
        Files.createDirectories(VoiceEffects.dir());
        Path raw = VoiceEffects.dir().resolve("piece-" + U.hex(6) + ".audio"), wav = VoiceEffects.dir().resolve("piece-" + U.hex(6) + ".wav");
        try {
            Files.write(raw, r.body());
            VoiceEffects.toWav(raw, wav);
            AddOns.VoiceEffects studio = AddOns.as("voice-studio", AddOns.VoiceEffects.class);
            if (effects != null && studio != null) { Path fxd = studio.apply(wav, effects); Files.move(fxd, wav, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            if (Probe.duration(wav) <= 0) return Resp.err(502, "The voice it made couldn't be read.");
            synchronized (Store.LOCK) {
                String name = VoiceLines.cut(title, 50) + " · scene " + index + " voice piece";
                Map<String, Object> a = MediaStore.keepAudio(wav, name, "voice", new ArrayList<>(List.of("generated voice")),
                        "Voice piece made by " + U.str(e, "name") + (voice.isBlank() ? "" : " (" + voice + ")") + (effName.isEmpty() ? "" : " as " + effName) + ": “" + VoiceLines.cut(text, 80) + "”");
                a.put("reel", rid); a.put("clip", cid);
                MediaStore.saveAudio(a);
                return Resp.ok(U.obj("audio", Library.audioOut(a)));
            }
        } finally { Files.deleteIfExists(raw); Files.deleteIfExists(wav); }
    }

    /** The page's {voices: {clip id: [{audio, at}]}} beside the SFX times: when each piece starts, seconds into the scene. */
    public static String timesError(Map<String, Object> reel, Object v) {
        for (var e : U.map(v).entrySet()) {
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof List) || U.list(e.getValue()).size() > MAX) return "each scene has a list of at most " + MAX + " voice pieces";
            for (Object o : U.list(e.getValue())) { Map<String, Object> x = U.map(o);
                if (!Store.AUDIO.containsKey(U.str(x, "audio")) || !(x.get("at") instanceof Number) || U.num(x, "at") < 0 || U.num(x, "at") > 600)
                    return "each voice piece's time is {audio: a Catalog → Audios id, at: 0–600 s}"; }
        }
        return null;
    }
}
