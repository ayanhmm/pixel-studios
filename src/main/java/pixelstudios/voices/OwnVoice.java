package pixelstudios.voices;

import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.ai.ModelRunner;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Model;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The owner's own recording. */
public final class OwnVoice {
    /** A short signature of a scene's words (narration, lines, emotion and pace): kept with its voice as "said", and
     *  compared by Compile; when they differ the voice is out of date and is made again. */
    /** (2026-12-02) A scene's voice that wasn't made by a model: a file from the Mac (source "upload") or the voice studio
     *  ("recording"). Its words are timed by the project's word-timing model when there is one (the scene's words, spread
     *  over what it heard); it's kept in Catalog → Audios as a voiceover with its tags, and it replaces the scene's voice
     *  (the old one goes to Recently deleted), as a made voice does. wav is moved. */
    public static Resp attachOwn(String rid, String cid, Path wav, String source, String name, List<Object> tags) throws IOException, InterruptedException {
        double dur = Probe.duration(wav);
        if (dur <= 0) return Resp.err(400, "That couldn't be read as audio.");
        String text, lang, pick, saidHash;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(404, "That scene isn't there any more.");
            text = VoiceRetime.spokenText(clip);   // the words it says (said() is only their fingerprint, to tell when they change)
            saidHash = VoiceRetime.said(clip);
            Map<String, Object> eff = Records.effective(Records.project(reel), reel);
            lang = U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            pick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");
        }
        List<Object> words = null, heard = null;
        List<double[]> sp = SpeechAlign.speech(wav, dur);   // where it speaks, from the sound itself
        Map<String, Object> tm = VoiceTiming.timingModel(pick);
        if (tm != null && ModelRunner.ensure(U.str(tm, "id")) == null) {
            HttpResponse<byte[]> r = VoiceTiming.post(tm, "/timings", Files.readAllBytes(wav), "audio/wav", Map.of("X-Language", lang));
            ModelRunner.used(U.str(tm, "id"));
            if (r.statusCode() == 200) heard = SpeechAlign.cleanHeard(U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
        }
        if (!text.isBlank()) words = alignOwn(text, heard == null ? List.of() : heard, dur, sp);
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Resp.err(409, "The scene was deleted meanwhile, so nothing was saved.");
            Map<String, Object> was = Store.AUDIO.get(U.str(U.map(clip.get("voice")), "audio"));
            if (was != null) {   // the voice it had goes to Recently deleted
                Store.AUDIO.remove(U.str(was, "id"));
                Bin.put("audio", U.str(was, "name"), java.util.Arrays.asList(Bin.ud(U.str(was, "file")), Library.audioDir().resolve(U.str(was, "id") + ".json")), U.obj("id", U.str(was, "id")));
                StoreChanges.touch(Library.audioDir().resolve(U.str(was, "id") + ".json"));
            }
            Map<String, Object> a = MediaStore.keepAudio(wav, name, "voice", tags, (source.equals("upload") ? "Uploaded" : "Recorded in the voice studio") + " for “" + U.str(reel, "title") + "”");
            a.put("reel", rid); a.put("clip", cid);
            MediaStore.saveAudio(a);
            Map<String, Object> v = U.obj("audio", U.str(a, "id"), "file", U.str(a, "file"), "duration", U.num(a, "duration"), "style", "plain", "source", source,
                    "model", "", "voice", source.equals("upload") ? "uploaded" : "your recording", "language", lang, "lines", 1L, "made", U.stamp(), "voice_name", name);
            if (words != null && !words.isEmpty()) v.put("words", words);
            v.put("said", saidHash);
            v.put("speech", SpeechAlign.speechOut(sp));
            if (heard != null) {   // (2026-12-02) what the word-timing model heard: kept, so the narration can be made to match it
                v.put("heard_words", heard);
                v.put("heard", SpeechAlign.heardText(heard));
                if (heardCovers(heard, sp) && SpeechAlign.saysOther(text, heard)) v.put("mismatch", true);   // only when it heard most of the voice
                if (!heardCovers(heard, sp)) v.put("heard_partial", true);
            }
            clip.put("voice", v);
            clip.remove("voice_remake");
            if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                double own = U.num(a, "duration");   // (code review 2026-12-08 #3) with its voice pieces (dur + 0.8 when it has none)
                clip.put("length", Math.round((U.maps(clip.get("voice_more")).isEmpty() ? own + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
                clip.put("length_auto", true);
            }
            if (U.truthy(reel, "final")) reel.put("final_stale", true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Resp.ok(U.obj("clip", Model.clipOut(reel, clip), "audio", Library.audioOut(a)));
        }
    }

    /** (2026-12-02) A recorded or uploaded voice's words, timed by its own rhythm: when the model heard as many words as
     *  the narration has, each takes its time; else each narration word takes the stretch of speech at the same share
     *  of the text (by length), so pauses stay pauses and the subtitles keep up with the voice instead of being spread
     *  evenly. With nothing heard: spread over the whole voice. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur) { return alignOwn(text, heard, dur, null); }
    /** (2026-12-02) speech: where the voice speaks ({start, end} stretches, from its silences). When the model heard most
     *  of that speech, its timings are used as above; when it heard little of it (Ayan's clip: whisper stopped after 2 s
     *  of an 8.7 s recording, so every word was squeezed into those 2 s), the words are laid over the speech itself,
     *  by length, so each stretch of talking gets its share and silences stay silent. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur, List<double[]> speech) {
        String[] ws = Voice.PAUSE.matcher(text).replaceAll(" ").strip().split("\\s+");
        if (ws.length == 0 || ws[0].isEmpty()) return new ArrayList<>();
        List<Map<String, Object>> hs = U.maps(heard);
        if (speech != null && !speech.isEmpty() && !heardCovers(heard, speech)) return SpeechAlign.overSpeech(ws, speech);
        if (hs.isEmpty()) return VoiceTiming.align(List.of(new VoiceLines.Piece(text, 1, 0, 100, 0, 0)), List.<double[]>of(new double[] {0, dur}), List.of());
        List<Object> out = new ArrayList<>();
        if (hs.size() == ws.length) {
            for (int k = 0; k < ws.length; k++) out.add(U.obj("word", ws[k], "start", U.round3(U.num(hs.get(k), "start")), "end", U.round3(U.num(hs.get(k), "end"))));
            return out;
        }
        int m = hs.size();
        double[] fs = new double[m], fe = new double[m];
        double tot = 0;
        for (Map<String, Object> h : hs) tot += VoiceTiming.weight(U.str(h, "word"));
        double acc = 0;
        for (int j = 0; j < m; j++) { fs[j] = acc / tot; acc += VoiceTiming.weight(U.str(hs.get(j), "word")); fe[j] = acc / tot; }
        double wt = 0;
        for (String w : ws) wt += VoiceTiming.weight(w);
        double cum = 0;
        for (String w : ws) {
            double p = cum / wt, q = (cum + VoiceTiming.weight(w)) / wt;
            cum += VoiceTiming.weight(w);
            double a = SpeechAlign.timeAt(hs, fs, fe, p, true), b = SpeechAlign.timeAt(hs, fs, fe, q, false);
            if (b < a + 0.05) b = a + 0.05;
            out.add(U.obj("word", w, "start", U.round3(a), "end", U.round3(b)));
        }
        return out;
    }
    /** Did the model hear most of the speech (its words spanning at least three quarters of the talking)? */
    static boolean heardCovers(List<Object> heard, List<double[]> speech) {
        List<Map<String, Object>> hs = U.maps(heard);
        if (speech == null || speech.isEmpty()) return !hs.isEmpty();
        if (hs.isEmpty()) return false;
        double a = U.num(hs.get(0), "start") - 0.4, b = U.num(hs.get(hs.size() - 1), "end") + 0.4, total = 0, in = 0;   // word edges sit a little inside the talking
        for (double[] sp : speech) { total += sp[1] - sp[0]; in += Math.max(0, Math.min(b, sp[1]) - Math.max(a, sp[0])); }
        return total <= 0 || in >= 0.75 * total;
    }
}
