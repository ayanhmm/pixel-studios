package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Ranges;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** (2026-12-08, owner: "clip-level voice: several audios, each with a start"; he chose: a list, each starting after the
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
        if (!(v instanceof List) || Util.list(v).size() > MAX) return "voice_more is a list of at most " + MAX + " pieces {audio, start, offset?, text?}";
        for (Object o : Util.list(v)) {
            if (!(o instanceof Map)) return "each voice piece is {audio, start, offset?, text?}";
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "start", "offset", "text", "words", "duration").contains(k) || (!imported && List.of("words", "duration").contains(k)))
                return "a voice piece has audio, start, offset and text" + (imported ? ", words and duration" : " (its words and length are worked out here)");
            if (!Store.AUDIO.containsKey(Util.str(x, Keys.AUDIO))) return "a voice piece's audio is one of your audios (Catalog → Audios): " + Util.str(x, Keys.AUDIO) + " isn't";
            String start = Util.str(x, Keys.START);
            if (!start.equals("after") && !SoundMoments.SFX_WHEN.matcher(start).matches()) return "a voice piece starts \"after\" the one before, or at a moment of the scene like a sound's (start, word:<n>, in:characters.<n>, action:characters.<n>.<k>…)";
            boolean after = start.equals("after");
            if (x.get(Keys.OFFSET) != null && (!(x.get(Keys.OFFSET) instanceof Number) || !Ranges.inRange(x.get(Keys.OFFSET), after ? 0 : -5, 30)))
                return after ? "a voice piece's gap after the one before is 0 to 30 s" : "a voice piece's seconds after its moment are -5 to 30";
            if (x.get(Keys.TEXT) != null && (!(x.get(Keys.TEXT) instanceof String t) || t.length() > MAX_TEXT)) return "a voice piece's text is at most " + MAX_TEXT + " characters";
            if (imported && x.get(Keys.WORDS) != null && wordsError(x.get(Keys.WORDS)) != null) return wordsError(x.get(Keys.WORDS));
        }
        return null;
    }

    /** The pieces as kept: a word's lip-sync shapes (mouth, added only to what is sent out) are never saved, so a page
     *  that sends the pieces back as it got them stores them without (owner's review of lip sync). */
    public static List<Object> withoutMouths(List<Object> pieces) {
        List<Object> out = new ArrayList<>();
        for (Object o : pieces) {
            if (!(o instanceof Map<?, ?>)) { out.add(o); continue; }
            Map<String, Object> p = new LinkedHashMap<>(Util.map(o));
            if (p.get(Keys.WORDS) instanceof List<?> ws) {
                List<Object> kept = new ArrayList<>();
                for (Object w : ws) {
                    if (w instanceof Map<?, ?>) { Map<String, Object> c = new LinkedHashMap<>(Util.map(w)); c.remove(Keys.MOUTH); c.remove(Keys.MOUTH_LEN); kept.add(c); } else kept.add(w);
                }
                p.put(Keys.WORDS, kept);
            }
            out.add(p);
        }
        return out;
    }

    static String wordsError(Object v) {
        if (!(v instanceof List) || Util.list(v).size() > MAX_WORDS) return "a voice piece's words are a list of at most " + MAX_WORDS;
        for (Object o : Util.list(v)) { Map<String, Object> w = Util.map(o);
            if (!(w.get(Keys.START) instanceof Number) || !(w.get(Keys.END) instanceof Number) || Util.num(w, Keys.START) < 0 || Util.num(w, Keys.END) < Util.num(w, Keys.START) || Util.num(w, Keys.END) > 600)
                return "each of a voice piece's words is {word, start, end} (seconds into the piece)"; }
        return null;
    }

    /** One piece as kept: its own fields, its length from its audio, and its words (kept from before when its audio and
     *  text are the same, else timed now). */
    record Ask(Map<String, Object> in, Map<String, Object> before) {}

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice-more {pieces}: the scene's voice pieces after its first (an empty list
     *  takes them all off). Words are timed outside the lock (a timing model can take a while). */
    public static Response set(String rid, String cid, Map<String, Object> body) throws IOException, InterruptedException {
        Object v = body.get(Keys.PIECES);
        if (v == null) v = List.of();
        String lang, pick;
        List<Ask> asks = new ArrayList<>();
        synchronized (Store.LOCK) {
            String bad = error(v, false);
            if (bad != null) return Response.err(400, bad);
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(404, "That scene isn't there any more.");
            Map<String, Object> eff = Records.effective(Records.project(reel), reel);
            lang = Util.str(eff, Keys.LANGUAGE).isBlank() ? "hinglish" : Util.str(eff, Keys.LANGUAGE);
            pick = Util.str(Store.PROJECTS.getOrDefault(Util.str(reel, Keys.PROJECT), Util.obj()), Keys.TIMING_MODEL);
            List<Map<String, Object>> had = Util.maps(clip.get(Keys.VOICE_MORE));
            for (Object o : Util.list(v)) {
                Map<String, Object> x = Util.map(o), same = null;
                for (Map<String, Object> h : had) if (Util.str(h, Keys.AUDIO).equals(Util.str(x, Keys.AUDIO)) && Util.str(h, Keys.TEXT).strip().equals(Util.str(x, Keys.TEXT).strip())) { same = h; break; }
                asks.add(new Ask(new LinkedHashMap<>(x), same));
            }
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Ask a : asks) {
            Map<String, Object> x = a.in(), au;
            synchronized (Store.LOCK) { au = Store.AUDIO.get(Util.str(x, Keys.AUDIO)); }
            if (au == null) return Response.err(409, "One of its audios was deleted meanwhile, so nothing was saved.");
            Map<String, Object> p = new LinkedHashMap<>();
            p.put(Keys.AUDIO, Util.str(x, Keys.AUDIO));
            p.put(Keys.START, Util.str(x, Keys.START));
            if (x.get(Keys.OFFSET) != null && Util.num(x, Keys.OFFSET) != 0) p.put(Keys.OFFSET, Util.round3(Util.num(x, Keys.OFFSET)));
            String text = Util.str(x, Keys.TEXT).strip();
            if (!text.isEmpty()) p.put(Keys.TEXT, text);
            Path file = Config.ud().resolve(Util.str(au, Keys.FILE));
            double dur = Util.num(au, Keys.DURATION) > 0 ? Util.num(au, Keys.DURATION) : Probe.duration(file);
            p.put(Keys.DURATION, Util.round3(dur));
            if (!text.isEmpty()) {
                if (a.before() != null && a.before().get(Keys.WORDS) != null) p.put(Keys.WORDS, a.before().get(Keys.WORDS));
                else p.put(Keys.WORDS, time(file, dur, text, lang, pick));
            }
            out.add(p);
        }
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(409, "The scene was deleted meanwhile, so nothing was saved.");
            if (out.isEmpty()) { clip.remove(Keys.VOICE_MORE); clip.remove(Keys.VOICE_TIMES); } else { clip.put(Keys.VOICE_MORE, out); pruneTimes(clip); }
            if (!clip.containsKey(Keys.LENGTH) || Util.truthy(clip, Keys.LENGTH_AUTO)) {
                double end = chainEnd(clip);
                if (end > 0) { clip.put(Keys.LENGTH, Math.round((end + 0.65) * 10) / 10.0); clip.put(Keys.LENGTH_AUTO, true); }   // as the page counts it (sceneSecs): the voice alone is its length + 0.8
            }
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Response.ok(VoicesNeeds.clips().clipOut(reel, clip));
        }
    }

    /* Where its voice ends, the pieces counted one after another (a piece at a moment counted as following the one
     *  before): what an automatic length grows to. The page counts the same way (sceneSecs). */
    /** (code review 2026-12-08 #22) the page's times of pieces the scene no longer has are dropped: they'd still be mixed in. */
    public static void pruneTimes(Map<String, Object> clip) {
        if (!(clip.get(Keys.VOICE_TIMES) instanceof List)) return;
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> pc : Util.maps(clip.get(Keys.VOICE_MORE))) have.add(Util.str(pc, Keys.AUDIO));
        List<Object> keep = new ArrayList<>();
        for (Map<String, Object> x : Util.maps(clip.get(Keys.VOICE_TIMES))) if (have.contains(Util.str(x, Keys.AUDIO))) keep.add(x);
        if (keep.isEmpty()) clip.remove(Keys.VOICE_TIMES); else clip.put(Keys.VOICE_TIMES, keep);
    }

    static double chainEnd(Map<String, Object> clip) {
        Map<String, Object> v = Util.map(clip.get(Keys.VOICE));
        double end = Util.num(v, Keys.DURATION) > 0 ? Util.num(v, Keys.DURATION) + 0.15 : 0;
        for (Map<String, Object> p : Util.maps(clip.get(Keys.VOICE_MORE)))
            end += Math.max(0, Util.num(p, Keys.OFFSET)) + Util.num(p, Keys.DURATION);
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
            if (tm != null && Models.ensure(Util.str(tm, Keys.ID)) == null) {
                HttpResponse<byte[]> r = VoiceTiming.post(tm, ModelRole.TIMING, Files.readAllBytes(wav), "audio/wav", Map.of("X-Language", lang));
                Models.used(Util.str(tm, Keys.ID));
                if (r.statusCode() == 200) heard = SpeechAlign.cleanHeard(Util.list(Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.WORDS)));
            }
            return OwnVoice.alignOwn(text, heard == null ? List.of() : heard, dur, sp);
        } finally { Files.deleteIfExists(wav); }
    }

    /** (2026-12-08, owner: "each of the voices have all 3: ✨ Generate, Upload and Voiceover") POST
     *  /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice-more/speak {text, pick?}: a voice piece's words spoken by a voice model with
     *  one of the video's or project's voices (pick: its id; empty = the scene's own), kept in Catalog → Audios as a
     *  generated voiceover. Returns {audio}: the page then makes it the piece's audio (POST …/voice-more). Outside the lock. */
    public static Response speak(String rid, String cid, Map<String, Object> body) throws IOException, InterruptedException {
        String text = Util.str(body, Keys.TEXT).strip(), lang, voice, model, title, effName;
        double speedX = 1;
        Map<String, Object> effects = null, card = null;   // card: its voice card, for a model that acts (2026-12-29)
        String direction = Util.str(body, Keys.DIRECTION).strip();   // how to say it, for a model that takes directions
        String feeling = Util.str(body, Keys.EMOTION_SAMPLE).strip();   // the recording its feeling is borrowed from, for a model that borrows one (2027-01-01)
        if (text.isEmpty()) return Response.err(400, "Write what it says first.");
        if (direction.length() > VoiceActing.MAX_TEXT) return Response.err(400, "How to say it is at most " + VoiceActing.MAX_TEXT + " characters.");
        if (text.length() > MAX_TEXT) return Response.err(400, "What it says is at most " + MAX_TEXT + " characters.");
        Map<String, Object> reel;
        int index;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            Map<String, Object> clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Response.err(404, "That scene isn't there any more.");
            Map<String, Object> eff = Records.effective(Records.project(reel), reel), pv = null;
            String pick = Util.str(body, Keys.PICK);
            if (!pick.isEmpty()) { for (Map<String, Object> v : ProjectVoices.voicesFor(reel)) if (Util.str(v, Keys.ID).equals(pick)) pv = v; if (pv == null) return Response.err(400, "That voice isn't one of this video's or its project's any more."); }
            else pv = ProjectVoices.voiceOf(reel, clip);
            model = pv != null ? Util.str(pv, Keys.MODEL) : "";
            voice = pv != null && Util.truthy(pv, Keys.VOICE) ? Util.str(pv, Keys.VOICE) : Util.str(eff, Keys.VOICE);
            lang = pv != null && Util.truthy(pv, Keys.LANGUAGE) ? Util.str(pv, Keys.LANGUAGE) : Util.str(eff, Keys.LANGUAGE).isBlank() ? "hinglish" : Util.str(eff, Keys.LANGUAGE);
            if (pv != null && pv.get(Keys.SPEED) instanceof Number n) speedX = n.doubleValue();
            if (pv != null && pv.get(Keys.EFFECTS) instanceof Map<?, ?> fx && VoiceEffects.any(Util.map(fx))) effects = new LinkedHashMap<>(Util.map(fx));
            effName = pv == null ? "" : Util.str(pv, Keys.NAME);
            if (pv != null) card = new LinkedHashMap<>(pv);
            title = Util.str(reel, Keys.TITLE);
            index = Util.maps(reel.get(Keys.CLIPS)).indexOf(clip) + 1;
        }
        Map<String, Object> e = ProjectVoices.modelFor(reel, model);
        if (e == null && !Models.installed()) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) voices are spoken by a model on this Mac: the locally hosted models add-on isn't there
        if (e == null) return Response.err(400, "No voice model to speak it: add one in Connections → Audio → Locally hosted" + Models.offered(ModelRole.VOICE) + ", or upload or record it.");
        if (voice.isBlank() && !Util.list(e.get(Keys.VOICES)).isEmpty()) voice = String.valueOf(Util.list(e.get(Keys.VOICES)).get(0));
        String bad = Models.ensure(Util.str(e, Keys.ID));
        if (bad != null) return Response.err(502, bad);
        VoiceActing act = VoiceActing.of(e, lang);   // null: the request as before
        VoiceLines.Piece pc = new VoiceLines.Piece(text, speedX, 0, 0, 0, 0, "", 1, direction, speedX, "", feeling);
        Map<String, Object> ask = Util.obj(Keys.TEXT, text, Keys.LANGUAGE, lang, Keys.VOICE, voice, Keys.SPEED, Util.round3(speedX));
        if (act != null) { try { act.addTo(ask, pc, card, act.sampleFor(card, "")); } catch (IOException ex) { return Response.err(400, ex.getMessage()); } }
        VoiceEmotions.Felt felt = VoiceEmotions.of(act, e, card, List.of(pc), null);
        if (felt.problem() != null) return felt.problem();
        felt.addTo(ask, 0, pc);
        byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = VoiceTiming.post(e, ModelRole.VOICE, req, "application/json", Map.of());
        Models.used(Util.str(e, Keys.ID));
        if (r.statusCode() != 200) return Response.err(502, Util.str(e, Keys.NAME) + " couldn't speak it: it answered " + r.statusCode() + "." + VoiceMaker.said(act, r));
        Files.createDirectories(VoiceEffects.dir());
        Path raw = VoiceEffects.dir().resolve("piece-" + Util.hex(6) + ".audio"), wav = VoiceEffects.dir().resolve("piece-" + Util.hex(6) + ".wav");
        try {
            Files.write(raw, r.body());
            if (act != null && !act.takesSpeed && Math.abs(speedX - 1) > 0.001) VoiceMaker.shape(raw, wav, pc, speedX);   // a model that takes no speed: the studio's
            else VoiceEffects.toWav(raw, wav);
            AddOns.VoiceEffects studio = AddOns.as("voice-studio", AddOns.VoiceEffects.class);
            if (effects != null && studio != null) { Path fxd = studio.apply(wav, effects); Files.move(fxd, wav, java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
            if (Probe.duration(wav) <= 0) return Response.err(502, "The voice it made couldn't be read.");
            synchronized (Store.LOCK) {
                String name = VoiceLines.cut(title, 50) + " · scene " + index + " voice piece";
                Map<String, Object> a = MediaStore.keepAudio(wav, name, "voice", new ArrayList<>(List.of("generated voice")),
                        "Voice piece made by " + Util.str(e, Keys.NAME) + (voice.isBlank() ? "" : " (" + voice + ")") + (effName.isEmpty() ? "" : " as " + effName) + ": “" + VoiceLines.cut(text, 80) + "”");
                a.put(Keys.REEL, rid); a.put(Keys.CLIP, cid);
                MediaStore.saveAudio(a);
                return Response.ok(Util.obj(Keys.AUDIO, Library.audioOut(a)));
            }
        } finally { Files.deleteIfExists(raw); Files.deleteIfExists(wav); }
    }

    /** The page's {voices: {clip id: [{audio, at}]}} beside the SFX times: when each piece starts, seconds into the scene. */
    public static String timesError(Map<String, Object> reel, Object v) {
        for (var e : Util.map(v).entrySet()) {
            if (Records.findClip(reel, e.getKey()) == null) return "no scene " + e.getKey();
            if (!(e.getValue() instanceof List) || Util.list(e.getValue()).size() > MAX) return "each scene has a list of at most " + MAX + " voice pieces";
            for (Object o : Util.list(e.getValue())) { Map<String, Object> x = Util.map(o);
                if (!Store.AUDIO.containsKey(Util.str(x, Keys.AUDIO)) || !(x.get(Keys.AT) instanceof Number) || Util.num(x, Keys.AT) < 0 || Util.num(x, Keys.AT) > 600)
                    return "each voice piece's time is {audio: a Catalog → Audios id, at: 0–600 s}"; }
        }
        return null;
    }
}
