package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.ai.ModelRole;
import pixelstudios.scenes.script.SceneScript;
import pixelstudios.ai.Models;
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

/** Timing again, and uploads. */
public final class VoiceRetime {
    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/use-heard {text?}: the scene's narration made what its voice says (the
     *  heard words, or the owner's correction of them), and its words timed again from what was heard. */
    public static Response useHeard(String rid, String cid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(404, "That scene isn't there any more.");
            Map<String, Object> v = Util.map(clip.get(Keys.VOICE));
            if (!(v.get(Keys.HEARD_WORDS) instanceof List)) return Response.err(400, "This voice has no heard words (it was made without word timing).");
            String text = (Util.truthy(body, Keys.TEXT) ? Util.str(body, Keys.TEXT) : Util.str(v, Keys.HEARD)).strip();
            if (text.isEmpty() || text.length() > 3000) return Response.err(400, "The narration is 1 to 3,000 characters.");
            SceneScript.Before was = SceneScript.before(reel);
            clip.put(Keys.NARRATION, text);
            clip.remove(Keys.LINES);   // the lines were the old words
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.put(Keys.WORDS, OwnVoice.alignOwn(text, Util.list(v.get(Keys.HEARD_WORDS)), Util.num(v, Keys.DURATION), SpeechAlign.speechIn(v.get(Keys.SPEECH))));
            nv.put(Keys.SAID, said(clip));
            nv.remove(Keys.MISMATCH);
            clip.put(Keys.VOICE, nv);
            clip.remove(Keys.VOICE_REMAKE);
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            SceneScript.follow(reel, was);
            return Response.ok(VoicesNeeds.clips().clipOut(reel, clip));
        }
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/retime (2026-12-02): an uploaded or recorded voice's words timed again by
     *  the project's word-timing model (after its narration changed, or to repair the timings below). */
    public static Response retime(String rid, String cid) throws IOException, InterruptedException {
        String text, lang, pick;
        Path file;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(404, "That scene isn't there any more.");
            Map<String, Object> v = Util.map(clip.get(Keys.VOICE));
            if (!Util.truthy(v, Keys.FILE)) return Response.err(400, "This scene has no voice yet.");
            file = Config.ud().resolve(Util.str(v, Keys.FILE));
            text = spokenText(clip);
            lang = Util.str(v, Keys.LANGUAGE).isBlank() ? "hinglish" : Util.str(v, Keys.LANGUAGE);
            pick = Util.str(Store.PROJECTS.getOrDefault(Util.str(reel, Keys.PROJECT), Util.obj()), Keys.TIMING_MODEL);
        }
        Map<String, Object> tm = VoiceTiming.timingModel(pick);
        if (tm == null && !Models.installed()) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) the locally hosted models add-on isn't there
        if (tm == null) return Response.err(400, "There's no word-timing model (add Whisper in Connections → Audio based → Captions, and pick it in the project's Default settings → Captions).");
        String bad = Models.ensure(Util.str(tm, Keys.ID));
        if (bad != null) return Response.err(502, bad);
        HttpResponse<byte[]> r = VoiceTiming.post(tm, ModelRole.TIMING, Files.readAllBytes(file), "audio/wav", Map.of("X-Language", lang));
        Models.used(Util.str(tm, Keys.ID));
        if (r.statusCode() != 200) return Response.err(502, "The word-timing model couldn't time it (" + r.statusCode() + ").");
        List<Object> heard = SpeechAlign.cleanHeard(Util.list(Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.WORDS)));
        List<double[]> sp = SpeechAlign.speech(file, Probe.duration(file));
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(409, "The scene was deleted meanwhile.");
            Map<String, Object> v = new java.util.LinkedHashMap<>(Util.map(clip.get(Keys.VOICE)));
            v.put(Keys.WORDS, text.isBlank() ? List.of() : OwnVoice.alignOwn(text, heard, Util.num(v, Keys.DURATION), sp));
            v.put(Keys.HEARD_WORDS, heard);
            v.put(Keys.HEARD, SpeechAlign.heardText(heard));
            v.put(Keys.SPEECH, SpeechAlign.speechOut(sp));
            if (OwnVoice.heardCovers(heard, sp) && SpeechAlign.saysOther(text, heard)) v.put(Keys.MISMATCH, true); else v.remove(Keys.MISMATCH);
            if (OwnVoice.heardCovers(heard, sp)) v.remove(Keys.HEARD_PARTIAL); else v.put(Keys.HEARD_PARTIAL, true);
            v.put(Keys.SAID, said(clip));
            v.remove(Keys.WORDS_LOST);
            clip.put(Keys.VOICE, v);
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Response.ok(VoicesNeeds.clips().clipOut(reel, clip));
        }
    }

    /** (2026-12-02) Voices uploaded or recorded before this day's fix had their words timed as a fingerprint of the
     *  narration (one word like "b3790309"), so their subtitles read wrong: those timings are dropped (the words are then
     *  spread over the voice) and marked, so the scene's Voice tab offers to time them again. Under the lock; true when
     *  the video changed. */
    public static boolean dropFingerprintWords(Map<String, Object> reel) {
        boolean changed = false;
        for (Map<String, Object> clip : Util.maps(reel.get(Keys.CLIPS))) {
            Map<String, Object> v = Util.map(clip.get(Keys.VOICE));
            List<Map<String, Object>> ws = Util.maps(v.get(Keys.WORDS));
            if (!List.of("upload", "recording").contains(Util.str(v, Keys.SOURCE)) || ws.size() != 1 || !Util.str(ws.get(0), Keys.WORD).matches("-?[0-9a-f]{1,8}")
                    || !Util.str(ws.get(0), Keys.WORD).equals(Util.str(v, Keys.SAID))) continue;
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.remove(Keys.WORDS);
            nv.put(Keys.SAID, said(clip));
            nv.put(Keys.WORDS_LOST, true);
            clip.put(Keys.VOICE, nv);
            StoreSaves.saveClip(reel, clip);
            changed = true;
        }
        return changed;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/upload: a voice from the Mac (any audio file) for the scene. */
    public static Response upload(String rid, String cid, Request q) throws IOException, InterruptedException {
        Path name = Path.of(q.filename() == null ? "voice" : q.filename()).getFileName();
        if (q.upload() == null || !FileTypes.AUDIO_EXT.contains(FileTypes.ext(name))) return Response.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        Files.createDirectories(VoiceEffects.dir());
        Path wav = VoiceEffects.dir().resolve("piece-" + Util.hex(6) + ".wav");
        VoiceEffects.toWav(q.upload(), wav);
        String title;
        synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(rid); title = reel == null ? "" : Util.str(reel, Keys.TITLE); }
        String n = q.query().getOrDefault(Keys.NAME, "").strip();
        if (n.isEmpty()) n = VoiceLines.cut(title, 50) + " · " + Util.stem(name.toString());
        List<Object> tags = new ArrayList<>(List.of("uploaded voice"));
        try { return OwnVoice.attachOwn(rid, cid, wav, "upload", Util.head(n, 80), tags); }
        finally { Files.deleteIfExists(wav); }
    }

    /** What a scene says, as words: its narration, else its lines' words. */
    static String spokenText(Map<String, Object> clip) {
        String n = Util.str(clip, Keys.NARRATION).strip();
        if (!n.isEmpty()) return n;
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> l : Util.maps(clip.get(Keys.LINES))) { String t = Util.str(l, Keys.TEXT).strip(); if (!t.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(t); }
        return b.toString();
    }

    public static String said(Map<String, Object> clip) {
        Map<String, Object> w = new java.util.LinkedHashMap<>();
        for (String k : List.of("narration", "lines", "emotion", "intensity", "speed", "pause_after", "voice_pick")) w.put(k, clip.get(k));
        if (clip.get(Keys.DIRECTION) != null) w.put(Keys.DIRECTION, clip.get(Keys.DIRECTION));   // (2026-12-29) only when it has one: every voice made before keeps its stamp
        if (clip.get(Keys.EMOTION_SAMPLE) != null) w.put(Keys.EMOTION_SAMPLE, clip.get(Keys.EMOTION_SAMPLE));   // the same (2027-01-01)
        if (clip.get(Keys.EMOTIONS) != null) w.put(Keys.EMOTIONS, clip.get(Keys.EMOTIONS));   // only when it has some: voices made before 2026-12-30 keep their stamp
        return Integer.toHexString(Json.write(w).hashCode());
    }
}
