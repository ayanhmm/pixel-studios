package pixelstudios.voices;

import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.catalog.Deliveries;
import pixelstudios.http.Response;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.voices.api.DeliverySampler;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * POST /deliveries/sample {name, values?, text?, project?, video?} (2026-12-29): a dialogue delivery heard, spoken by the video's,
 * the project's or the first voice model on this Mac. values are what its window holds, saved or not. Nothing is kept:
 * the answer is {audio: "data:audio/wav;base64,…"}. It goes the way a scene's lines go (VoiceLines), so it sounds as a scene would.
 */
public final class DeliverySample implements DeliverySampler {
    private static final String LINE = "I have been waiting for this day for a very long time.";

    @Override public Response speak(Map<String, Object> body) {
        String name = Deliveries.nameOf(body.get(Keys.NAME)), text = Util.str(body, Keys.TEXT).isBlank() ? LINE : Util.str(body, Keys.TEXT).strip(), lang, voice, model = "";
        if (name.isEmpty()) name = Keys.NEUTRAL;
        if (text.length() > 200) return Response.err(400, "A sample line is at most 200 characters.");
        Map<String, Object> values = Util.map(body.get(Keys.VALUES));
        String bad = Deliveries.valuesError(values, name);
        if (bad != null) return Response.err(400, bad);
        double speedX = 1;
        Map<String, Object> card = null;   // its voice card, for a model that acts
        List<VoiceLines.Piece> pcs;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(Util.str(body, Keys.VIDEO));
            Map<String, Object> project = reel != null ? Records.project(reel) : Store.PROJECTS.getOrDefault(Util.str(body, Keys.PROJECT), Util.obj());
            Map<String, Object> eff = reel != null ? Records.effective(project, reel) : project;
            List<Map<String, Object>> cards = reel != null ? ProjectVoices.voicesFor(reel) : Util.maps(project.get(Keys.VOICES));
            for (Map<String, Object> v : cards) if (card == null || Util.truthy(v, Keys.DEFAULT) && !Util.truthy(card, Keys.DEFAULT)) card = v;
            voice = card != null && Util.truthy(card, Keys.VOICE) ? Util.str(card, Keys.VOICE) : Util.str(eff, Keys.VOICE);
            model = card != null && Util.truthy(card, Keys.MODEL) ? Util.str(card, Keys.MODEL) : Util.str(eff, Keys.VOICE_MODEL);
            if (card != null && card.get(Keys.SPEED) instanceof Number n) speedX = n.doubleValue();
            lang = "en";
            Map<String, Object> asked = Util.obj(Keys.EMOTIONS, Util.obj(name, Deliveries.cleanValues(values)));
            pcs = VoiceLines.pieces(Util.obj(Keys.LINES, List.of(Util.obj(Keys.TEXT, text, Keys.EMOTION, name))), Voice.withChosen(project, reel, asked), true);
        }
        Map<String, Object> e = model.isBlank() ? Models.first(ModelRole.VOICE) : Models.entry(model, ModelRole.VOICE);
        if (e == null && !Models.installed()) return Response.err(404, Models.NO_MODELS);
        if (e == null) { e = Models.first(ModelRole.VOICE); voice = ""; }
        if (e == null) return Response.err(400, "No voice model on this Mac to speak a sample: add one in Connections → Audio → Locally hosted.");
        if (voice.isBlank() && !Util.list(e.get(Keys.VOICES)).isEmpty()) voice = String.valueOf(Util.list(e.get(Keys.VOICES)).get(0));
        bad = Models.ensure(Util.str(e, Keys.ID));
        if (bad != null) return Response.err(502, bad);
        Path raw = null, wav = null;
        try {
            VoiceActing act = VoiceActing.of(e, lang);   // (2026-12-30) a model that reads the description is sent it, as a scene's line is
            VoiceLines.Piece asked = pcs.get(0);
            VoiceEmotions.Felt felt = VoiceEmotions.of(act, e, card, pcs, null);
            if (felt.problem() != null) return felt.problem();
            VoiceLines.Piece pc = felt.has(0) ? VoiceActing.bare(asked) : act == null ? asked : act.shaped(asked);
            Map<String, Object> ask = Util.obj(Keys.TEXT, pc.text(), Keys.LANGUAGE, lang, Keys.VOICE, voice, Keys.SPEED, Util.round3(pc.speed() * speedX));
            if (act != null) act.addTo(ask, asked, card, act.sampleFor(card, asked.emotion()));
            felt.addTo(ask, 0, asked);
            byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
            HttpResponse<byte[]> r = VoiceTiming.post(e, ModelRole.VOICE, req, "application/json", Map.of());
            Models.used(Util.str(e, Keys.ID));
            if (r.statusCode() != 200) return Response.err(502, Util.str(e, Keys.NAME) + " couldn't speak the sample: it answered " + r.statusCode() + "." + VoiceMaker.said(act, r));
            raw = Files.createTempFile("pixel-delivery-", ".audio");
            wav = Files.createTempFile("pixel-delivery-", ".wav");
            Files.write(raw, r.body());
            VoiceMaker.shape(raw, wav, pc, act != null && !act.takesSpeed ? pc.speed() * speedX : 1);
            Map<String, Object> out = new LinkedHashMap<>();
            out.put(Keys.AUDIO, "data:audio/wav;base64," + Base64.getEncoder().encodeToString(Files.readAllBytes(wav)));
            out.put(Keys.MODEL, Util.str(e, Keys.NAME));
            return Response.ok(out);
        } catch (IOException ex) {
            return Response.err(502, "The sample didn't work: " + ex.getMessage());
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        } finally {
            for (Path f : new Path[]{raw, wav}) if (f != null) try { Files.deleteIfExists(f); } catch (IOException ignored) { /* a temp file */ }
        }
    }
}
