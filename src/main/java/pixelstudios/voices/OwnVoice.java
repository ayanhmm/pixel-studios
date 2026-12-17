package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Response;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
    public static Response attachOwn(String rid, String cid, Path wav, String source, String name, List<Object> tags) throws IOException, InterruptedException {
        double dur = Probe.duration(wav);
        if (dur <= 0) return Response.err(400, "That couldn't be read as audio.");
        String text, lang, pick, saidHash;
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(404, "That scene isn't there any more.");
            text = VoiceRetime.spokenText(clip);   // the words it says (said() is only their fingerprint, to tell when they change)
            saidHash = VoiceRetime.said(clip);
            Map<String, Object> eff = Records.effective(Records.project(reel), reel);
            lang = Util.str(eff, Keys.LANGUAGE).isBlank() ? "hinglish" : Util.str(eff, Keys.LANGUAGE);
            pick = Util.str(Store.PROJECTS.getOrDefault(Util.str(reel, Keys.PROJECT), Util.obj()), Keys.TIMING_MODEL);
        }
        List<Object> words = null, heard = null;
        List<double[]> sp = SpeechAlign.speech(wav, dur);   // where it speaks, from the sound itself
        Map<String, Object> tm = VoiceTiming.timingModel(pick);
        if (tm != null && Models.ensure(Util.str(tm, Keys.ID)) == null) {
            HttpResponse<byte[]> r = VoiceTiming.post(tm, ModelRole.TIMING, Files.readAllBytes(wav), "audio/wav", Map.of("X-Language", lang));
            Models.used(Util.str(tm, Keys.ID));
            if (r.statusCode() == 200) heard = SpeechAlign.cleanHeard(Util.list(Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.WORDS)));
        }
        if (!text.isBlank()) words = alignOwn(text, heard == null ? List.of() : heard, dur, sp);
        synchronized (Store.LOCK) {
            Map<String, Object> clip = Store.sceneNow(rid, cid), reel = Store.REELS.get(rid);
            if (clip == null || reel == null) return Response.err(409, "The scene was deleted meanwhile, so nothing was saved.");
            Map<String, Object> was = Store.AUDIO.get(Util.str(Util.map(clip.get(Keys.VOICE)), Keys.AUDIO));
            if (was != null) {   // the voice it had goes to Recently deleted
                Store.removeAudio(Util.str(was, Keys.ID));
                Bin.put(Keys.AUDIO, Util.str(was, Keys.NAME), java.util.Arrays.asList(Bin.ud(Util.str(was, Keys.FILE)), pixelstudios.lipsync.MouthCache.fileFor(Bin.ud(Util.str(was, Keys.FILE))), Library.audioDir().resolve(Util.str(was, Keys.ID) + ".json")), Util.obj(Keys.ID, Util.str(was, Keys.ID)));
                StoreChanges.touch(Library.audioDir().resolve(Util.str(was, Keys.ID) + ".json"));
            }
            Map<String, Object> a = MediaStore.keepAudio(wav, name, "voice", tags, (source.equals("upload") ? "Uploaded" : "Recorded in the voice studio") + " for “" + Util.str(reel, Keys.TITLE) + "”");
            a.put(Keys.REEL, rid); a.put(Keys.CLIP, cid);
            MediaStore.saveAudio(a);
            Map<String, Object> v = Util.obj(Keys.AUDIO, Util.str(a, Keys.ID), Keys.FILE, Util.str(a, Keys.FILE), Keys.DURATION, Util.num(a, Keys.DURATION), Keys.STYLE, "plain", Keys.SOURCE, source,
                    Keys.MODEL, "", Keys.VOICE, source.equals("upload") ? "uploaded" : "your recording", Keys.LANGUAGE, lang, Keys.LINES, 1L, Keys.MADE, Util.stamp(), Keys.VOICE_NAME, name);
            if (words != null && !words.isEmpty()) v.put(Keys.WORDS, words);
            v.put(Keys.SAID, saidHash);
            v.put(Keys.SPEECH, SpeechAlign.speechOut(sp));
            if (heard != null) {   // (2026-12-02) what the word-timing model heard: kept, so the narration can be made to match it
                v.put(Keys.HEARD_WORDS, heard);
                v.put(Keys.HEARD, SpeechAlign.heardText(heard));
                if (heardCovers(heard, sp) && SpeechAlign.saysOther(text, heard)) v.put(Keys.MISMATCH, true);   // only when it heard most of the voice
                if (!heardCovers(heard, sp)) v.put(Keys.HEARD_PARTIAL, true);
            }
            clip.put(Keys.VOICE, v);
            clip.remove(Keys.VOICE_REMAKE);
            if (!clip.containsKey(Keys.LENGTH) || Util.truthy(clip, Keys.LENGTH_AUTO)) {
                double own = Util.num(a, Keys.DURATION);   // (code review 2026-12-08 #3) with its voice pieces (dur + 0.8 when it has none)
                clip.put(Keys.LENGTH, Math.round((Util.maps(clip.get(Keys.VOICE_MORE)).isEmpty() ? own + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
                clip.put(Keys.LENGTH_AUTO, true);
            }
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            StoreSaves.saveClip(reel, clip);
            StoreSaves.saveReel(reel);
            return Response.ok(Util.obj(Keys.CLIP, VoicesNeeds.clips().clipOut(reel, clip), Keys.AUDIO, Library.audioOut(a)));
        }
    }

    /** (2026-12-02) A recorded or uploaded voice's words, timed by its own rhythm: when the model heard as many words as
     *  the narration has, each takes its time; else each narration word takes the stretch of speech at the same share
     *  of the text (by length), so pauses stay pauses and the subtitles keep up with the voice instead of being spread
     *  evenly. With nothing heard: spread over the whole voice. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur) { return alignOwn(text, heard, dur, null); }
    /** (2026-12-02) speech: where the voice speaks ({start, end} stretches, from its silences). When the model heard most
     *  of that speech, its timings are used as above; when it heard little of it (owner's clip: whisper stopped after 2 s
     *  of an 8.7 s recording, so every word was squeezed into those 2 s), the words are laid over the speech itself,
     *  by length, so each stretch of talking gets its share and silences stay silent. */
    static List<Object> alignOwn(String text, List<Object> heard, double dur, List<double[]> speech) {
        String[] ws = Voice.PAUSE.matcher(text).replaceAll(" ").strip().split("\\s+");
        if (ws.length == 0 || ws[0].isEmpty()) return new ArrayList<>();
        List<Map<String, Object>> hs = Util.maps(heard);
        if (speech != null && !speech.isEmpty() && !heardCovers(heard, speech)) return SpeechAlign.overSpeech(ws, speech);
        if (hs.isEmpty()) return VoiceTiming.align(List.of(new VoiceLines.Piece(text, 1, 0, 100, 0, 0)), List.<double[]>of(new double[] {0, dur}), List.of());
        List<Object> out = new ArrayList<>();
        if (hs.size() == ws.length) {
            for (int k = 0; k < ws.length; k++) out.add(Util.obj(Keys.WORD, ws[k], Keys.START, Util.round3(Util.num(hs.get(k), Keys.START)), Keys.END, Util.round3(Util.num(hs.get(k), Keys.END))));
            return out;
        }
        int m = hs.size();
        double[] fs = new double[m], fe = new double[m];
        double tot = 0;
        for (Map<String, Object> h : hs) tot += VoiceTiming.weight(Util.str(h, Keys.WORD));
        double acc = 0;
        for (int j = 0; j < m; j++) { fs[j] = acc / tot; acc += VoiceTiming.weight(Util.str(hs.get(j), Keys.WORD)); fe[j] = acc / tot; }
        double wt = 0;
        for (String w : ws) wt += VoiceTiming.weight(w);
        double cum = 0;
        for (String w : ws) {
            double p = cum / wt, q = (cum + VoiceTiming.weight(w)) / wt;
            cum += VoiceTiming.weight(w);
            double a = SpeechAlign.timeAt(hs, fs, fe, p, true), b = SpeechAlign.timeAt(hs, fs, fe, q, false);
            if (b < a + 0.05) b = a + 0.05;
            out.add(Util.obj(Keys.WORD, w, Keys.START, Util.round3(a), Keys.END, Util.round3(b)));
        }
        return out;
    }
    /** Did the model hear most of the speech (its words spanning at least three quarters of the talking)? */
    static boolean heardCovers(List<Object> heard, List<double[]> speech) {
        List<Map<String, Object>> hs = Util.maps(heard);
        if (speech == null || speech.isEmpty()) return !hs.isEmpty();
        if (hs.isEmpty()) return false;
        double a = Util.num(hs.get(0), Keys.START) - 0.4, b = Util.num(hs.get(hs.size() - 1), Keys.END) + 0.4, total = 0, in = 0;   // word edges sit a little inside the talking
        for (double[] sp : speech) { total += sp[1] - sp[0]; in += Math.max(0, Math.min(b, sp[1]) - Math.max(a, sp[0])); }
        return total <= 0 || in >= 0.75 * total;
    }
}
