package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Library;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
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
            Map<String, Object> v = U.map(clip.get(Keys.VOICE));
            if (!(v.get(Keys.HEARD_WORDS) instanceof List)) return Resp.err(400, "This voice has no heard words (it was made without word timing).");
            String text = (U.truthy(body, Keys.TEXT) ? U.str(body, Keys.TEXT) : U.str(v, Keys.HEARD)).strip();
            if (text.isEmpty() || text.length() > 3000) return Resp.err(400, "The narration is 1 to 3,000 characters.");
            clip.put(Keys.NARRATION, text);
            clip.remove(Keys.LINES);   // the lines were the old words
            Map<String, Object> nv = new java.util.LinkedHashMap<>(v);
            nv.put(Keys.WORDS, OwnVoice.alignOwn(text, U.list(v.get(Keys.HEARD_WORDS)), U.num(v, Keys.DURATION), SpeechAlign.speechIn(v.get(Keys.SPEECH))));
            nv.put(Keys.SAID, said(clip));
            nv.remove(Keys.MISMATCH);
            clip.put(Keys.VOICE, nv);
            clip.remove(Keys.VOICE_REMAKE);
            if (U.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(VoicesNeeds.clips().clipOut(reel, clip));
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
            Map<String, Object> v = U.map(clip.get(Keys.VOICE));
            if (!U.truthy(v, Keys.FILE)) return Resp.err(400, "This scene has no voice yet.");
            file = Config.ud().resolve(U.str(v, Keys.FILE));
            text = spokenText(clip);
            lang = U.str(v, Keys.LANGUAGE).isBlank() ? "hinglish" : U.str(v, Keys.LANGUAGE);
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, Keys.PROJECT), U.obj()), Keys.TIMING_MODEL);
        }
        Map<String, Object> tm = VoiceTiming.timingModel(pick);
        if (tm == null && !Models.installed()) return Resp.err(404, Models.NO_MODELS);   // (2026-12-13) the locally hosted models add-on isn't there
        if (tm == null) return Resp.err(400, "There's no word-timing model (add Whisper in Connections → Audio based → Captions, and pick it in the project's Default settings → Captions).");
        String bad = Models.ensure(U.str(tm, Keys.ID));
        if (bad != null) return Resp.err(502, bad);
        HttpResponse<byte[]> r = VoiceTiming.post(tm, ModelRole.TIMING, Files.readAllBytes(file), "audio/wav", Map.of("X-Language", lang));
        Models.used(U.str(tm, Keys.ID));
        if (r.statusCode() != 200) return Resp.err(502, "The word-timing model couldn't time it (" + r.statusCode() + ").");
        List<Object> heard = SpeechAlign.cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.WORDS)));
        List<double[]> sp = SpeechAlign.speech(file, Probe.duration(file));
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(409, "The scene was deleted meanwhile.");
            Map<String, Object> v = new java.util.LinkedHashMap<>(U.map(clip.get(Keys.VOICE)));
            v.put(Keys.WORDS, text.isBlank() ? List.of() : OwnVoice.alignOwn(text, heard, U.num(v, Keys.DURATION), sp));
            v.put(Keys.HEARD_WORDS, heard);
            v.put(Keys.HEARD, SpeechAlign.heardText(heard));
            v.put(Keys.SPEECH, SpeechAlign.speechOut(sp));
            if (OwnVoice.heardCovers(heard, sp) && SpeechAlign.saysOther(text, heard)) v.put(Keys.MISMATCH, true); else v.remove(Keys.MISMATCH);
            if (OwnVoice.heardCovers(heard, sp)) v.remove(Keys.HEARD_PARTIAL); else v.put(Keys.HEARD_PARTIAL, true);
            v.put(Keys.SAID, said(clip));
            v.remove(Keys.WORDS_LOST);
            clip.put(Keys.VOICE, v);
            if (U.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(VoicesNeeds.clips().clipOut(reel, clip));
        }
    }

    /** (2026-12-02) Voices uploaded or recorded before this day's fix had their words timed as a fingerprint of the
     *  narration (one word like "b3790309"), so their subtitles read wrong: those timings are dropped (the words are then
     *  spread over the voice) and marked, so the scene's Voice tab offers to time them again. Under the lock; true when
     *  the video changed. */
    public static boolean dropFingerprintWords(Map<String, Object> reel) {
        boolean changed = false;
        for (Map<String, Object> clip : U.maps(reel.get(Keys.CLIPS))) {
            Map<String, Object> v = U.map(clip.get(Keys.VOICE));
            List<Map<String, Object>> ws = U.maps(v.get(Keys.WORDS));
            if (!List.of("upload", "recording").contains(U.str(v, Keys.SOURCE)) || ws.size() != 1 || !U.str(ws.get(0), Keys.WORD).matches("-?[0-9a-f]{1,8}")
                    || !U.str(ws.get(0), Keys.WORD).equals(U.str(v, Keys.SAID))) continue;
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
    public static Resp upload(String rid, String cid, Req q) throws IOException, InterruptedException {
        Path name = Path.of(q.filename() == null ? "voice" : q.filename()).getFileName();
        if (q.upload() == null || !Library.AUDIO_EXT.contains(FileTypes.ext(name))) return Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
        Files.createDirectories(VoiceEffects.dir());
        Path wav = VoiceEffects.dir().resolve("piece-" + U.hex(6) + ".wav");
        VoiceEffects.toWav(q.upload(), wav);
        String title;
        synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(rid); title = reel == null ? "" : U.str(reel, Keys.TITLE); }
        String n = q.query().getOrDefault(Keys.NAME, "").strip();
        if (n.isEmpty()) n = VoiceLines.cut(title, 50) + " · " + U.stem(name.toString());
        List<Object> tags = new ArrayList<>(List.of("uploaded voice"));
        try { return OwnVoice.attachOwn(rid, cid, wav, "upload", U.head(n, 80), tags); }
        finally { Files.deleteIfExists(wav); }
    }

    /** What a scene says, as words: its narration, else its lines' words. */
    static String spokenText(Map<String, Object> clip) {
        String n = U.str(clip, Keys.NARRATION).strip();
        if (!n.isEmpty()) return n;
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> l : U.maps(clip.get(Keys.LINES))) { String t = U.str(l, Keys.TEXT).strip(); if (!t.isEmpty()) b.append(b.length() == 0 ? "" : " ").append(t); }
        return b.toString();
    }

    public static String said(Map<String, Object> clip) {
        Map<String, Object> w = new java.util.LinkedHashMap<>();
        for (String k : List.of("narration", "lines", "emotion", "intensity", "speed", "pause_after", "voice_pick")) w.put(k, clip.get(k));
        return Integer.toHexString(Json.write(w).hashCode());
    }
}
