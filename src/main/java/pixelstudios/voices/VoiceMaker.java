package pixelstudios.voices;

import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRunner;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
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
import java.util.Locale;
import java.util.Map;

/** Making a scene's voice. */
public final class VoiceMaker {
    /** One spoken piece, made the same shape as the rest (mono, 24 kHz), with its pitch, volume and reverb. */
    static void shape(Path in, Path out, VoiceLines.Piece pc) throws IOException, InterruptedException {
        List<String> af = new ArrayList<>(List.of("aresample=" + Voice.SR));
        if (Math.abs(pc.pitch()) > 0.01) { double f = Math.pow(2, pc.pitch() / 12); af.add("asetrate=" + Math.round(Voice.SR * f)); af.add("aresample=" + Voice.SR); af.add(String.format(Locale.ROOT, "atempo=%.4f", 1 / f)); }
        if (Math.abs(pc.volume()) > 0.01) af.add(String.format(Locale.ROOT, "volume=%.2fdB", pc.volume()));
        if (pc.reverb() > 0.01) af.add(String.format(Locale.ROOT, "aecho=0.8:0.88:60|110:%.2f|%.2f", 0.35 * pc.reverb(), 0.22 * pc.reverb()));
        VoiceTiming.ffmpeg(List.of("-i", in.toString(), "-af", String.join(",", af), "-ac", "1", "-ar", String.valueOf(Voice.SR), "-c:a", "pcm_s16le", out.toString()));
    }

    public static Resp make(String rid, String cid, Map<String, Object> body) {
        body = new LinkedHashMap<>(body == null ? Map.of() : body);   // the scene's project voice is added to it below
        Map<String, Object> reel, clip, project;
        boolean expressive;
        String lang, voice, title, saidThen, timingPick;
        Map<String, Object> effects = null;   // (2026-12-02) its voice card's studio effects
        int index;
        List<VoiceLines.Piece> pcs;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Resp.err(404, "Clip not found");
            project = Records.project(reel);
            timingPick = U.str(Store.PROJECTS.getOrDefault(U.str(reel, "project"), U.obj()), "timing_model");   // the project's word-timing model (2026-12-02)
            Map<String, Object> eff = Records.effective(project, reel);
            Map<String, Object> pv = ProjectVoices.voiceOf(reel, clip);   // the scene's voice (a project voice), if the project has named voices
            if (pv != null) {
                if (!U.truthy(body, "model") && U.truthy(pv, "model")) body.put("model", U.str(pv, "model"));
                if (!U.truthy(body, "voice") && U.truthy(pv, "voice")) body.put("voice", U.str(pv, "voice"));
                if (!U.truthy(body, "style") && U.truthy(pv, "style")) body.put("style", U.str(pv, "style"));
                if (!U.truthy(body, "language") && U.truthy(pv, "language")) body.put("language", U.str(pv, "language"));
                if (pv.get("speed") instanceof Number n && !body.containsKey("speed_x")) body.put("speed_x", n.doubleValue());
                body.put("_voice_name", U.str(pv, "name"));
                if (pv.get("effects") instanceof Map<?, ?> fx && VoiceEffects.any(U.map(fx))) effects = new LinkedHashMap<>(U.map(fx));
            }
            String style = Voice.STYLES.contains(U.str(body, "style")) ? U.str(body, "style") : U.str(eff, "voice_style");
            expressive = style.equals("expressive");
            lang = U.truthy(body, "language") ? U.str(body, "language") : U.str(eff, "language").isBlank() ? "hinglish" : U.str(eff, "language");
            voice = U.truthy(body, "voice") ? U.str(body, "voice") : U.str(eff, "voice");
            title = U.str(reel, "title");
            List<Map<String, Object>> cs = U.maps(reel.get("clips"));
            int at = 0;
            for (int i = 0; i < cs.size(); i++) if (cs.get(i) == clip) at = i + 1;
            index = at;
            // (code review 2026-12-02 #3) the words as they are now, read under the lock: the voice is made of these,
            // so it is stamped with these, even if the scene's words change while it is being made
            pcs = VoiceLines.pieces(clip, project, expressive);
            saidThen = VoiceRetime.said(clip);
        }
        if (pcs.isEmpty()) return Resp.err(400, "This scene has no narration to speak.");
        Map<String, Object> e = ProjectVoices.modelFor(reel, U.str(body, "model"));
        if (e == null) return Resp.err(400, "No voice model to speak it: add one in Connections → Audio → Locally hosted (goonj, Kokoro…), or choose another.");
        if (voice.isBlank() && !U.list(e.get("voices")).isEmpty()) voice = String.valueOf(U.list(e.get("voices")).get(0));
        String bad = ModelRunner.ensure(U.str(e, "id"));
        if (bad != null) return Resp.err(502, bad);
        Path work = null;
        try {
            work = Files.createTempDirectory("pixel-voice-");
            StringBuilder list = new StringBuilder();
            int n = 0;
            List<double[]> spans = new ArrayList<>();   // where each piece is spoken in the joined voice (s)
            double at = 0;
            for (VoiceLines.Piece pc : pcs) {
                double sx = body.get("speed_x") instanceof Number nx ? nx.doubleValue() : 1;   // the project voice's own speed
                byte[] req = Json.write(U.obj("text", pc.text(), "language", lang, "voice", voice, "speed", U.round3(pc.speed() * sx))).getBytes(StandardCharsets.UTF_8);
                HttpResponse<byte[]> r = VoiceTiming.post(e, "/speak", req, "application/json", Map.of());
                ModelRunner.used(U.str(e, "id"));
                if (r.statusCode() != 200) return Resp.err(502, U.str(e, "name") + " couldn't speak “" + VoiceLines.cut(pc.text(), 60) + "”: it answered " + r.statusCode() + ".");
                Path raw = work.resolve("raw-" + n + ".audio"), shaped = work.resolve("p-" + n + ".wav");
                Files.write(raw, r.body());
                shape(raw, shaped, pc);
                list.append("file '").append(shaped).append("'\n");
                double len = Probe.duration(shaped);
                spans.add(new double[]{at, at + len});
                at += len + Math.max(0, pc.pauseAfter());
                if (pc.pauseAfter() > 0.001) {
                    Path sil = work.resolve("s-" + n + ".wav");
                    VoiceTiming.ffmpeg(List.of("-f", "lavfi", "-i", "anullsrc=r=" + Voice.SR + ":cl=mono", "-t", String.format(Locale.ROOT, "%.3f", pc.pauseAfter()), "-c:a", "pcm_s16le", sil.toString()));
                    list.append("file '").append(sil).append("'\n");
                }
                n++;
            }
            Path joined = work.resolve("voice.wav"), listFile = work.resolve("list.txt");
            Files.writeString(listFile, list.toString());
            VoiceTiming.ffmpeg(List.of("-f", "concat", "-safe", "0", "-i", listFile.toString(), "-c:a", "pcm_s16le", joined.toString()));
            double dur = Probe.duration(joined);
            if (dur <= 0) return Resp.err(502, "The joined voice couldn't be read.");
            AddOns.VoiceEffects studio = AddOns.as("voice-studio", AddOns.VoiceEffects.class);
            boolean fxSkipped = effects != null && studio == null;   // (2026-12-03) the voice studio isn't installed: kept on the card, not applied
            if (effects != null && studio != null) {   // its voice card's effects (cleaned, pitched, tuned…), before its words are timed
                Path fxd = studio.apply(joined, effects);
                Files.move(fxd, joined, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                dur = Probe.duration(joined);
            }
            // word timings from Connections' word-timing model, when there is one (the scene's mouth and captions follow them)
            List<Object> words = null;
            Map<String, Object> tm = VoiceTiming.timingModel(timingPick);
            if (tm != null && ModelRunner.ensure(U.str(tm, "id")) == null) {
                HttpResponse<byte[]> r = VoiceTiming.post(tm, "/timings", Files.readAllBytes(joined), "audio/wav", Map.of("X-Language", lang));
                ModelRunner.used(U.str(tm, "id"));
                if (r.statusCode() == 200) words = VoiceTiming.align(pcs, spans, U.list(U.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get("words")));
            }
            synchronized (Store.LOCK) {
                clip = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                if (clip == null) return Resp.err(409, "The scene was deleted while its voice was being made, so nothing was saved.");
                reel = Store.REELS.get(rid);
                Map<String, Object> old = U.map(clip.get("voice"));
                Map<String, Object> was = Store.AUDIO.get(U.str(old, "audio"));
                if (was != null) {   // made again: the old one goes to Recently deleted
                    Store.AUDIO.remove(U.str(was, "id"));
                    Bin.put("audio", U.str(was, "name"), java.util.Arrays.asList(Bin.ud(U.str(was, "file")), Library.audioDir().resolve(U.str(was, "id") + ".json")), U.obj("id", U.str(was, "id")));
                    StoreChanges.touch(Library.audioDir().resolve(U.str(was, "id") + ".json"));
                }
                String name = VoiceLines.cut(title, 50) + " · scene " + index + " voice";
                Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), name, ".wav");
                Files.move(joined, dst);
                Map<String, Object> a = U.obj("id", U.newId("aud"), "name", name, "kind", "voice", "file", UserData.relative(dst), "duration", dur,
                        "created", U.stamp(), "note", (expressive ? "Expressive voice" : "Voice") + " made by " + U.str(e, "name") + (voice.isBlank() ? "" : " (" + voice + ")"),
                        "reel", rid, "clip", cid, "scene", (long) index, "tags", new ArrayList<Object>(List.of("generated voice")));
                Store.AUDIO.put(U.str(a, "id"), a);
                MediaStore.saveAudio(a);
                Map<String, Object> v = U.obj("audio", U.str(a, "id"), "file", UserData.relative(dst), "duration", dur, "style", expressive ? "expressive" : "plain",
                        "model", U.str(e, "id"), "voice", voice, "language", lang, "lines", (long) pcs.size(), "made", U.stamp(), "voice_name", U.str(body, "_voice_name"));
                if (words != null && !words.isEmpty()) v.put("words", words);
                v.put("said", saidThen);   // what it said, so Compile can tell when the scene's words changed since
                if (effects != null && !fxSkipped) v.put("effects", effects);   // the card's studio effects it was made with
                if (fxSkipped) v.put("effects_skipped", true);   // its card has effects, not put on: the voice studio isn't installed
                clip.put("voice", v);
                // (2026-12-01) made again: its Needs remake is done, unless the words changed while it was being made
                if (saidThen.equals(VoiceRetime.said(clip))) clip.remove("voice_remake"); else clip.put("voice_remake", true);
                // the scene lasts as long as its voice (plus a short breath), unless the owner set its length by hand
                if (!clip.containsKey("length") || U.truthy(clip, "length_auto")) {
                    // (code review 2026-12-08 #3) its voice pieces after it count too (the same as dur + 0.8 when it has none)
                    clip.put("length", Math.round((U.maps(clip.get("voice_more")).isEmpty() ? dur + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
                    clip.put("length_auto", true);
                }
                // (2026-12-02) the built video has the old voice mixed in: it's out of date until Compile builds it again
                // (Ayan heard Meera in a built video after making a scene's voice again with another voice)
                if (U.truthy(reel, "final")) reel.put("final_stale", true);
                StoreSaves.saveClip(reel, clip);   // (2026-12-01) the scene's own file too: saved only in the video's, its new voice was lost at a restart
                StoreSaves.saveReel(reel);
                return Resp.ok(VoicesNeeds.clips.clipOut(reel, clip));
            }
        } catch (IOException ex) {
            return Resp.err(502, "Making the voice didn't work: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Resp.err(500, "Interrupted");
        } finally {
            if (work != null) try (var s = Files.walk(work)) { s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) { /* temp */ } }); }
            catch (IOException ignored) { /* temp folder */ }
        }
    }
}
