package pixelstudios.voices;

import pixelstudios.util.Probe;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.ModelRunner;
import pixelstudios.catalog.Library;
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

/** Timing again, and uploads. */
public final class VoiceRetime {
    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/use-heard {text?}: the scene's narration made what its voice says (the
     *  heard words, or the owner's correction of them), and its words timed again from what was heard. */
    public static Resp useHeard(String rid, String cid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> v = U.map(clip.get("voice"));
            if (!(v.get("heard_words") instanceof List)) return Resp.err(400, "This voice has no heard words (it was made without word timing).");
            String text = (U.truthy(body, "text") ? U.str(body, "text") : U.str(v, "heard")).strip();
            if (text.isEmpty() || text.length() > 3000) return Resp.err(400, "The narration is 1 to 3,000 characters.");
            clip.put("narration", text);
            clip.remove("lines");   // the lines were the old words
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.put("words", OwnVoice.alignOwn(text, U.list(v.get("heard_words")), U.num(v, "duration"), SpeechAlign.speechIn(v.get("speech"))));
            nv.put("said", said(clip));
            nv.remove("mismatch");
            clip.put("voice", nv);
            clip.remove("voice_remake");
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(Model.clipOut(reel, clip));
        }
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/retime (2026-12-02): an uploaded or recorded voice's words timed again by
     *  the project's word-timing model (after its narration changed, or to repair the timings below). */
    public static Resp retime(String rid, String cid) throws IOException, InterruptedException {
        String text, lang, pick;
        Path file;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(404, "That scene isn't there any more.");
            Map<String, Object> v = U.map(clip.get("voice"));
            if (!U.truthy(v, "file")) return Resp.err(400, "This scene has no voice yet.");
            file = Config.UD.resolve(U.str(v, "file"));
            text = spokenText(clip);
            lang = U.str(v, "language").isBlank() ? "hinglish" : U.str(v, "language");
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");
        }
        Map<String, Object> tm = VoiceTiming.timingModel(pick);
        if (tm == null) return Resp.err(400, "There's no word-timing model (add Whisper in Connections → Audio based → Captions, and pick it in the project's Default settings → Captions).");
        String bad = ModelRunner.ensure(U.str(tm, "id"));
        if (bad != null) return Resp.err(502, bad);
        HttpResponse<byte[]> r = VoiceTiming.post(tm, "/timings", Files.readAllBytes(file), "audio/wav", Map.of("X-Language", lang));
        ModelRunner.used(U.str(tm, "id"));
        if (r.statusCode() != 200) return Resp.err(502, "The word-timing model couldn't time it (" + r.statusCode() + ").");
        List<Object> heard = SpeechAlign.cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
        List<double[]> sp = SpeechAlign.speech(file, Probe.duration(file));
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(409, "The scene was deleted meanwhile.");
            Map<String, Object> v = new java.util.LinkedHashMap<>(U.map(clip.get("voice")));
            v.put("words", text.isBlank() ? List.of() : OwnVoice.alignOwn(text, heard, U.num(v, "duration"), sp));
            v.put("heard_words", heard);
            v.put("heard", SpeechAlign.heardText(heard));
            v.put("speech", SpeechAlign.speechOut(sp));
            if (OwnVoice.heardCovers(heard, sp) && SpeechAlign.saysOther(text, heard)) v.put("mismatch", true); else v.remove("mismatch");
            if (OwnVoice.heardCovers(heard, sp)) v.remove("heard_partial"); else v.put("heard_partial", true);
            v.put("said", said(clip));
            v.remove("words_lost");
            clip.put("voice", v);
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(Model.clipOut(reel, clip));
        }
    }

    /** (2026-12-02) Voices uploaded or recorded before this day's fix had their words timed as a fingerprint of the
     *  narration (one word like "b3790309"), so their subtitles read wrong: those timings are dropped (the words are then
     *  spread over the voice) and marked, so the scene's Voice tab offers to time them again. Under the lock; true when
     *  the video changed. */
    public static boolean dropFingerprintWords(Map<String, Object> reel) {
        boolean changed = false;
        for (Map<String, Object> clip : U.maps(reel.get("clips"))) {
            Map<String, Object> v = U.map(clip.get("voice"));
            List<Map<String, Object>> ws = U.maps(v.get("words"));
            if (!List.of("upload", "recording").contains(U.str(v, "source")) || ws.size() != 1 || !U.str(ws.get(0), "word").matches("-?[0-9a-f]{1,8}")
                    || !U.str(ws.get(0), "word").equals(U.str(v, "said"))) continue;
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.remove("words");
            nv.put("said", said(clip));
            nv.put("words_lost", true);
            clip.put("voice", nv);
            StoreSaves.saveClip(reel, clip);
            changed = true;
        }
        return changed;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/voice/upload: a voice from the Mac (any audio file) for the scene. */
    public static Resp upload(String rid, String cid, Req q) throws IOException, InterruptedException {
        Path name = Path.of(q.filename() == null ? "voice" : q.filename()).getFileName();
        if (q.upload() == null || !Library.AUDIO_EXT.contains(FileTypes.ext(name))) return Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        Files.createDirectories(VoiceEffects.dir());
        Path wav = VoiceEffects.dir().resolve("piece-" + U.hex(6) + ".wav");
        VoiceEffects.toWav(q.upload(), wav);
        String title;
        synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(rid); title = reel == null ? "" : U.str(reel, "title"); }
        String n = q.query().getOrDefault("name", "").strip();
        if (n.isEmpty()) n = VoiceLines.cut(title, 50) + " · " + U.stem(name.toString());
        List<Object> tags = new ArrayList<>(List.of("uploaded voice"));
        try { return OwnVoice.attachOwn(rid, cid, wav, "upload", U.head(n, 80), tags); }
        finally { Files.deleteIfExists(wav); }
    }

    /** What a scene says, as words: its narration, else its lines' words. */
    static String spokenText(Map<String, Object> clip) {
        String n = U.str(clip, "narration").strip();
        if (!n.isEmpty()) return n;
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> l : U.maps(clip.get("lines"))) { String t = U.str(l, "text").strip(); if (!t.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(t); }
        return b.toString();
    }

    public static String said(Map<String, Object> clip) {
        Map<String, Object> w = new java.util.LinkedHashMap<>();
        for (String k : List.of("narration", "lines", "emotion", "intensity", "speed", "pause_after", "voice_pick")) w.put(k, clip.get(k));
        return Integer.toHexString(Json.write(w).hashCode());
    }
}
