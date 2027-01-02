package pixelstudios.voices;

import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.Limits;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.voices.ProjectVoices;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Making a scene's voice. */
public final class VoiceMaker {
    /** One spoken piece, made the same shape as the rest (mono, 24 kHz), with its pitch, volume and reverb. */
    /** For a model that acts (2026-12-29): what its host said when it wouldn't speak, such as which model to use instead. */
    static String said(VoiceActing act, HttpResponse<byte[]> r) {
        String s = act == null ? "" : VoiceActing.hostSays(r.body());
        return s.isEmpty() ? "" : " " + s;
    }

    static void shape(Path in, Path out, VoiceLines.Piece pc) throws IOException, InterruptedException { shape(in, out, pc, 1); }

    /** The same, at a tempo (2026-12-29): for a voice model that doesn't take a speed itself, the studio speeds it up or slows it. */
    static void shape(Path in, Path out, VoiceLines.Piece pc, double tempo) throws IOException, InterruptedException {
        List<String> af = new ArrayList<>(List.of("aresample=" + Voice.SR));
        if (Math.abs(tempo - 1) > 0.001) for (double t = Math.max(0.25, Math.min(4, tempo)); Math.abs(t - 1) > 0.001; ) {
            double step = Math.max(0.5, Math.min(2, t));
            af.add(String.format(Locale.ROOT, "atempo=%.4f", step));
            t /= step;
        }
        if (Math.abs(pc.pitch()) > 0.01) { double f = Math.pow(2, pc.pitch() / 12); af.add("asetrate=" + Math.round(Voice.SR * f)); af.add("aresample=" + Voice.SR); af.add(String.format(Locale.ROOT, "atempo=%.4f", 1 / f)); }
        if (Math.abs(pc.volume()) > 0.01) af.add(String.format(Locale.ROOT, "volume=%.2fdB", pc.volume()));
        if (pc.reverb() > 0.01) af.add(echo(pc.reverb()));
        VoiceTiming.ffmpeg(List.of("-i", in.toString(), "-af", String.join(",", af), "-ac", "1", "-ar", String.valueOf(Voice.SR), "-c:a", "pcm_s16le", out.toString()));
    }

    /** The echo of a reverb above 0.01: its two decays as before (two decimals), but with more where two would round a
     *  small one to 0.00, which ffmpeg refuses (2026-12-29: a reverb of 0.02 made the voice fail). */
    static String echo(double reverb) { return "aecho=0.8:0.88:60|110:" + decay(0.35 * reverb) + "|" + decay(0.22 * reverb); }
    static String decay(double d) {
        if (d >= 0.005) return String.format(Locale.ROOT, "%.2f", d);   // what every normal setting gave before: the same sound
        return new java.math.BigDecimal(d).round(new java.math.MathContext(2)).stripTrailingZeros().toPlainString();   // two significant digits, never 0
    }

    /** The header a voice line's work sends: the model says when a limit is reached, and waits for nothing itself. */
    public static final String FROM_QUEUE = "X-Studio-Queue";
    /** The body's mark for work from a voice line (Make all voices): kept lines are used again, and limits are waited for. */
    public static final String QUEUED = "_queued";
    /** With QUEUED, for a scene marked Needs remake: only lines kept since then (ms) are used again (its job's start). */
    public static final String FRESH_SINCE = "_fresh_since";
    /** Said when the daily limit is reached (status 429, with daily: true). */
    public static final String DAILY = "daily";

    public static Response make(String rid, String cid, Map<String, Object> body) { return make(rid, cid, body, () -> false); }

    /** The same; stop() ends a wait for the connection's limit (the line's job was skipped). */
    public static Response make(String rid, String cid, Map<String, Object> body, java.util.function.BooleanSupplier stop) {
        boolean queued = body != null && Util.truthy(body, QUEUED);
        body = new LinkedHashMap<>(body == null ? Map.of() : body);   // the scene's project voice is added to it below
        Map<String, Object> reel, clip, project;
        boolean expressive;
        String lang, voice, title, saidThen, timingPick;
        long freshSince = 0;
        Map<String, Object> effects = null;   // (2026-12-02) its voice card's studio effects
        Map<String, Object> card = null;   // (2026-12-29) its voice card, for a model that acts (description, sample, seed)
        int index;
        List<VoiceLines.Piece> pcs;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Response.err(404, "Clip not found");
            project = Records.project(reel);
            timingPick = Util.str(Store.PROJECTS.getOrDefault(Util.str(reel, Keys.PROJECT), Util.obj()), Keys.TIMING_MODEL);   // the project's word-timing model (2026-12-02)
            Map<String, Object> eff = Records.effective(project, reel);
            Map<String, Object> pv = ProjectVoices.voiceOf(reel, clip);   // the scene's voice (a project voice), if the project has named voices
            if (pv != null) {
                if (!Util.truthy(body, Keys.MODEL) && Util.truthy(pv, Keys.MODEL)) body.put(Keys.MODEL, Util.str(pv, Keys.MODEL));
                if (!Util.truthy(body, Keys.VOICE) && Util.truthy(pv, Keys.VOICE)) body.put(Keys.VOICE, Util.str(pv, Keys.VOICE));
                if (!Util.truthy(body, Keys.STYLE) && Util.truthy(pv, Keys.STYLE)) body.put(Keys.STYLE, Util.str(pv, Keys.STYLE));
                if (!Util.truthy(body, Keys.LANGUAGE) && Util.truthy(pv, Keys.LANGUAGE)) body.put(Keys.LANGUAGE, Util.str(pv, Keys.LANGUAGE));
                if (pv.get(Keys.SPEED) instanceof Number n && !body.containsKey(Keys.SPEED_X)) body.put(Keys.SPEED_X, n.doubleValue());
                body.put(Keys._VOICE_NAME, Util.str(pv, Keys.NAME));
                card = new LinkedHashMap<>(pv);
                if (pv.get(Keys.EFFECTS) instanceof Map<?, ?> fx && VoiceEffects.any(Util.map(fx))) effects = new LinkedHashMap<>(Util.map(fx));
            }
            String style = Voice.STYLES.contains(Util.str(body, Keys.STYLE)) ? Util.str(body, Keys.STYLE) : Util.str(eff, Keys.VOICE_STYLE);
            expressive = style.equals("expressive");
            lang = Util.truthy(body, Keys.LANGUAGE) ? Util.str(body, Keys.LANGUAGE) : Util.str(eff, Keys.LANGUAGE).isBlank() ? "hinglish" : Util.str(eff, Keys.LANGUAGE);
            voice = Util.truthy(body, Keys.VOICE) ? Util.str(body, Keys.VOICE) : Util.str(eff, Keys.VOICE);
            title = Util.str(reel, Keys.TITLE);
            List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
            int at = 0;
            for (int i = 0; i < cs.size(); i++) if (cs.get(i) == clip) at = i + 1;
            index = at;
            // (code review 2026-12-02 #3) the words as they are now, read under the lock: the voice is made of these,
            // so it is stamped with these, even if the scene's words change while it is being made
            pcs = VoiceLines.pieces(clip, Voice.withChosen(project, reel, clip), expressive)   /* the scene's own deliveries over its video's, over its project's */;
            saidThen = VoiceRetime.said(clip);
            if (Util.truthy(clip, Keys.VOICE_REMAKE)) freshSince = Math.max(1, (long) Util.num(body, FRESH_SINCE));   // new takes, not the old ones
        }
        if (pcs.isEmpty()) return Response.err(400, "This scene has no narration to speak.");
        Map<String, Object> e = ProjectVoices.modelFor(reel, Util.str(body, Keys.MODEL));
        if (e == null && !Models.installed()) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) voices are spoken by a model on this Mac: the locally hosted models add-on isn't there
        if (e == null) return Response.err(400, "No voice model to speak it: add one in Connections → Audio → Locally hosted" + Models.offered(ModelRole.VOICE) + ", or choose another.");
        if (voice.isBlank() && !Util.list(e.get(Keys.VOICES)).isEmpty()) voice = String.valueOf(Util.list(e.get(Keys.VOICES)).get(0));
        String bad = Models.ensure(Util.str(e, Keys.ID));
        if (bad != null) return Response.err(502, bad);
        VoiceActing act = VoiceActing.of(e, lang);   // null for a model that declares no acting: the request and sound as before
        Path work = null;
        java.util.Set<String> used = new java.util.HashSet<>();   // (2027-01-01) the kept lines this voice is made of
        String conn = Util.str(e, Keys.ID);
        VoiceEmotions.speaking(conn, 1);
        try {
            Map<String, String> samples;   // by delivery: a voice sample can have a recording for each
            try { samples = act == null ? Map.of() : act.samplesFor(card, pcs); } catch (IOException ex) { return Response.err(400, ex.getMessage()); }
            VoiceEmotions.Felt felt = VoiceEmotions.of(act, e, card, pcs, new VoiceEmotions.Kept(rid, cid, queued, freshSince, used));   // the recordings its lines' feelings come from
            if (felt.problem() != null) return felt.problem();
            work = Files.createTempDirectory("pixel-voice-");
            StringBuilder list = new StringBuilder();
            int n = 0;
            List<double[]> spans = new ArrayList<>();   // where each piece is spoken in the joined voice (s)
            double at = 0;
            for (VoiceLines.Piece pc : pcs) {
                double sx = body.get(Keys.SPEED_X) instanceof Number nx ? nx.doubleValue() : 1;   // the project voice's own speed
                VoiceLines.Piece sp = felt.has(n) ? VoiceActing.bare(pc) : act == null ? pc : act.shaped(pc);   // an acted piece: no emotion sound from the studio
                Map<String, Object> ask = Util.obj(Keys.TEXT, pc.text(), Keys.LANGUAGE, lang, Keys.VOICE, voice, Keys.SPEED, Util.round3(sp.speed() * sx));
                if (act != null) act.addTo(ask, pc, card, samples.get(pc.emotion()));
                felt.addTo(ask, n, pc);
                byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
                String piece = VoicePieces.key(conn, req);
                used.add(piece);
                byte[] sound = queued ? VoicePieces.get(rid, cid, piece, freshSince) : null;   // made before and nothing sent for it changed
                if (sound == null) {
                    HttpResponse<byte[]> r = null;
                    for (int tries = 0; tries < 8; tries++) {
                        if (!queued) Limits.sent(conn, e);
                        else if (!Limits.before(conn, e, stop)) return Response.err(409, "Skipped while it waited for " + Util.str(e, Keys.NAME) + "'s limit.");
                        r = VoiceTiming.post(e, ModelRole.VOICE, req, "application/json", queued ? Map.of(FROM_QUEUE, "1") : Map.of());
                        Models.used(conn);
                        Limits.Refusal f = queued ? Limits.refusal(r) : null;
                        if (f == null) break;
                        if (f.daily()) return new Response(429, Util.obj(Keys.ERROR, Util.str(e, Keys.NAME) + "'s daily limit is reached." + (f.said().isBlank() ? "" : " It said: " + VoiceLines.cut(f.said(), 200)), DAILY, true));
                        Limits.refusedForMinute(conn, e, f);   // waited out, and asked again; a lower number is suggested beside his
                    }
                    if (r.statusCode() != 200) return Response.err(502, Util.str(e, Keys.NAME) + " couldn't speak “" + VoiceLines.cut(pc.text(), 60) + "”: it answered " + r.statusCode() + "." + said(act, r));
                    sound = r.body();
                    VoicePieces.put(rid, cid, piece, sound);   // kept at once: a stop, a restart or a limit doesn't lose it
                }
                Path raw = work.resolve("raw-" + n + ".audio"), shaped = work.resolve("p-" + n + ".wav");
                Files.write(raw, sound);
                shape(raw, shaped, sp, act != null && !act.takesSpeed ? sp.speed() * sx : 1);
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
            if (dur <= 0) return Response.err(502, "The joined voice couldn't be read.");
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
            if (tm != null && Models.ensure(Util.str(tm, Keys.ID)) == null) {
                HttpResponse<byte[]> r = VoiceTiming.post(tm, ModelRole.TIMING, Files.readAllBytes(joined), "audio/wav", Map.of("X-Language", lang));
                Models.used(Util.str(tm, Keys.ID));
                if (r.statusCode() == 200) words = VoiceTiming.align(pcs, spans, Util.list(Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.WORDS)), SpeechAlign.speech(joined, dur));
            }
            synchronized (Store.LOCK) {
                clip = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                if (clip == null) return Response.err(409, "The scene was deleted while its voice was being made, so nothing was saved.");
                reel = Store.REELS.get(rid);
                Map<String, Object> old = Util.map(clip.get(Keys.VOICE));
                Map<String, Object> was = Store.AUDIO.get(Util.str(old, Keys.AUDIO));
                if (was != null) {   // made again: the old one goes to Recently deleted
                    Store.removeAudio(Util.str(was, Keys.ID));
                    Bin.put(Keys.AUDIO, Util.str(was, Keys.NAME), java.util.Arrays.asList(Bin.ud(Util.str(was, Keys.FILE)), pixelstudios.lipsync.MouthCache.fileFor(Bin.ud(Util.str(was, Keys.FILE))), Library.audioDir().resolve(Util.str(was, Keys.ID) + ".json")), Util.obj(Keys.ID, Util.str(was, Keys.ID)));
                    StoreChanges.touch(Library.audioDir().resolve(Util.str(was, Keys.ID) + ".json"));
                }
                String name = VoiceLines.cut(title, 50) + " · scene " + index + " voice";
                Path dst = MediaStore.freeFile(Library.audioDir().resolve("files"), name, ".wav");
                Files.move(joined, dst);
                Map<String, Object> a = Util.obj(Keys.ID, Util.newId("aud"), Keys.NAME, name, Keys.KIND, "voice", Keys.FILE, UserData.relative(dst), Keys.DURATION, dur,
                        Keys.CREATED, Util.stamp(), Keys.NOTE, (expressive ? "Expressive voice" : "Voice") + " made by " + Util.str(e, Keys.NAME) + (voice.isBlank() ? "" : " (" + voice + ")"),
                        Keys.REEL, rid, Keys.CLIP, cid, Keys.SCENE, (long) index, Keys.TAGS, new ArrayList<Object>(List.of("generated voice")));
                Store.putAudio(Util.str(a, Keys.ID), a);
                MediaStore.saveAudio(a);
                Map<String, Object> v = Util.obj(Keys.AUDIO, Util.str(a, Keys.ID), Keys.FILE, UserData.relative(dst), Keys.DURATION, dur, Keys.STYLE, expressive ? "expressive" : "plain",
                        Keys.MODEL, Util.str(e, Keys.ID), Keys.VOICE, voice, Keys.LANGUAGE, lang, Keys.LINES, (long) pcs.size(), Keys.MADE, Util.stamp(), Keys.VOICE_NAME, Util.str(body, Keys._VOICE_NAME));
                if (words != null && !words.isEmpty()) v.put(Keys.WORDS, words);
                v.put(Keys.SAID, saidThen);   // what it said, so Compile can tell when the scene's words changed since
                if (effects != null && !fxSkipped) v.put(Keys.EFFECTS, effects);   // the card's studio effects it was made with
                if (fxSkipped) v.put(Keys.EFFECTS_SKIPPED, true);   // its card has effects, not put on: the voice studio isn't installed
                clip.put(Keys.VOICE, v);
                // (2026-12-01) made again: its Needs remake is done, unless the words changed while it was being made
                if (saidThen.equals(VoiceRetime.said(clip))) clip.remove(Keys.VOICE_REMAKE); else clip.put(Keys.VOICE_REMAKE, true);
                // the scene lasts as long as its voice (plus a short breath), unless the owner set its length by hand
                if (!clip.containsKey(Keys.LENGTH) || Util.truthy(clip, Keys.LENGTH_AUTO)) {
                    // (code review 2026-12-08 #3) its voice pieces after it count too (the same as dur + 0.8 when it has none)
                    clip.put(Keys.LENGTH, Math.round((Util.maps(clip.get(Keys.VOICE_MORE)).isEmpty() ? dur + 0.8 : VoiceMore.chainEnd(clip) + 0.65) * 10) / 10.0);
                    clip.put(Keys.LENGTH_AUTO, true);
                }
                // (2026-12-02) the built video has the old voice mixed in: it's out of date until Compile builds it again
                // (owner heard Meera in a built video after making a scene's voice again with another voice)
                if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
                StoreSaves.saveClip(reel, clip);   // (2026-12-01) the scene's own file too: saved only in the video's, its new voice was lost at a restart
                StoreSaves.saveReel(reel);
                VoicePieces.keepOnly(rid, cid, used);   // (2027-01-01) the lines it didn't use aren't needed any more
                return Response.ok(VoicesNeeds.clips().clipOut(reel, clip));
            }
        } catch (IOException ex) {
            return Response.err(502, "Making the voice didn't work: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        } finally {
            VoiceEmotions.speaking(conn, -1);
            if (work != null) try (var s = Files.walk(work)) { s.sorted(java.util.Comparator.reverseOrder()).forEach(f -> { try { Files.deleteIfExists(f); } catch (IOException ignored) { /* temp */ } }); }
            catch (IOException ignored) { /* temp folder */ }
        }
    }
}
