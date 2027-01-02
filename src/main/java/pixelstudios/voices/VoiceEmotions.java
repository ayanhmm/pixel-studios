package pixelstudios.voices;

import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.catalog.VoiceSamples;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * (2027-01-01, the owner: one voice for a character, its emotion from another recording.) What each line's feeling is
 * borrowed from, for a voice model that takes an emotion recording ("emotion_sample" in its acting; IndexTTS):
 * the recording chosen for the line (an actor's, or any sound of the Library); with none, and the line said in some way
 * (How to say it, else its delivery), a voice model on this Mac that takes directions acts the line first and that is borrowed.
 * With neither, the line goes as it is, with the studio's own sound for its delivery.
 * All the lines are acted before the first is spoken, and the acting model is then let go: both don't fit in 8 GB together.
 */
final class VoiceEmotions {
    private VoiceEmotions() {}

    /** Where a scene's acted lines are kept, as its spoken ones are (VoicePieces); used: the names of those this voice needs. */
    record Kept(String rid, String cid, boolean queued, long since, Set<String> used) {}

    /** The recordings, one per line in base64 (null: none), or why it couldn't be done. */
    record Felt(List<String> sounds, Response problem) {
        boolean has(int line) { return line < sounds.size() && sounds.get(line) != null; }

        /** The line's recording, and how much of its feeling is borrowed (the line's strength). */
        void addTo(Map<String, Object> ask, int line, VoiceLines.Piece pc) {
            if (!has(line)) return;
            ask.put(Keys.EMOTION_SAMPLE, sounds.get(line));
            ask.put(Keys.INTENSITY, Util.round3(pc.intensity()));
        }
    }

    private static final Felt NONE = new Felt(List.of(), null);

    /** The models speaking a scene now: one of them isn't let go between its lines. */
    private static final Map<String, Integer> SPEAKING = new ConcurrentHashMap<>();
    static void speaking(String model, int by) { SPEAKING.merge(model, by, (a, b) -> a + b == 0 ? null : a + b); }

    static Felt of(VoiceActing act, Map<String, Object> model, Map<String, Object> card, List<VoiceLines.Piece> pcs, Kept kept) throws InterruptedException {
        if (act == null || !act.borrowsFeeling()) return NONE;
        List<String> out = new ArrayList<>();
        Map<String, Object> actor = null;
        boolean looked = false;
        try {
            for (VoiceLines.Piece pc : pcs) {
                if (!pc.emotionSample().isBlank()) {
                    try { out.add(VoiceActing.wav(VoiceActing.file(pc.emotionSample(), pc.emotion(), "line's emotion "))); }
                    catch (IOException ex) { return new Felt(List.of(), Response.err(400, ex.getMessage())); }
                    continue;
                }
                String how = how(pc);
                if (!how.isBlank() && !looked) {
                    looked = true;
                    actor = actorFor(model);
                    String bad = actor == null ? null : Models.ensure(Util.str(actor, Keys.ID));
                    if (bad != null) return new Felt(List.of(), Response.err(502, bad));
                }
                out.add(how.isBlank() || actor == null ? null : acted(actor, card, pc, how, kept));
            }
            return new Felt(out, null);
        } catch (IOException ex) {
            return new Felt(List.of(), Response.err(502, ex.getMessage()));
        } finally {
            if (actor != null && !SPEAKING.containsKey(Util.str(actor, Keys.ID))) Models.rest(Util.str(actor, Keys.ID));
        }
    }

    /** How the line is to be acted, at full strength (how much of it is borrowed is said to the speaking model); "" when it is said plainly. */
    static String how(VoiceLines.Piece pc) {
        if (!pc.direction().isBlank()) return pc.direction();
        if (pc.emotion().isBlank() || Keys.NEUTRAL.equals(pc.emotion())) return "";
        return pc.described();   // (2027-01-02) its description, or "Say it <name>." (VoiceLines.described)
    }

    /** The first voice model on this Mac that acts a described voice from a direction, in a language the speaking one has; or null. */
    private static Map<String, Object> actorFor(Map<String, Object> model) {
        List<Object> spoken = Util.list(model.get(AiKeys.LANGUAGES));
        for (Map<String, Object> e : Models.all(ModelRole.VOICE)) {
            VoiceActing a = VoiceActing.of(e);
            if (a == null || !a.takesDirections() || !a.usesDescription() || Util.truthy(e, "online") || Util.str(e, Keys.ID).equals(Util.str(model, Keys.ID))) continue;
            List<Object> langs = Util.list(e.get(AiKeys.LANGUAGES));
            if (spoken.isEmpty() || langs.isEmpty() || langs.stream().anyMatch(spoken::contains)) return e;
        }
        return null;
    }

    private static String acted(Map<String, Object> actor, Map<String, Object> card, VoiceLines.Piece pc, String how, Kept kept) throws IOException, InterruptedException {
        String id = Util.str(actor, Keys.ID);
        List<Object> voices = Util.list(actor.get(Keys.VOICES)), langs = Util.list(actor.get(AiKeys.LANGUAGES));
        Map<String, Object> ask = Util.obj(Keys.TEXT, pc.text(), Keys.LANGUAGE, langs.isEmpty() ? "en" : String.valueOf(langs.get(0)),
                Keys.VOICE, voices.isEmpty() ? "" : String.valueOf(voices.get(0)), Keys.SPEED, 1.0, Keys.DIRECTION, how, Keys.SEED, VoiceActing.seedOf(card));
        if (!VoiceSamples.described(card).isBlank()) ask.put(Keys.VOICE_DESCRIPTION, VoiceSamples.described(card));
        byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
        String name = VoicePieces.key(id, req);
        if (kept != null) kept.used().add(name);
        byte[] sound = kept != null && kept.queued() ? VoicePieces.get(kept.rid(), kept.cid(), name, kept.since()) : null;
        if (sound == null) {
            HttpResponse<byte[]> r = VoiceTiming.post(actor, ModelRole.VOICE, req, "application/json", Map.of());
            Models.used(id);
            if (r.statusCode() != 200)
                throw new IOException(Util.str(actor, Keys.NAME) + " couldn't act “" + VoiceLines.cut(pc.text(), 60) + "”: it answered " + r.statusCode() + ". " + VoiceActing.hostSays(r.body()));
            sound = r.body();
            if (kept != null) VoicePieces.put(kept.rid(), kept.cid(), name, sound);
        }
        Path f = Files.createTempFile("pixel-acted-", ".audio");
        try { Files.write(f, sound); return VoiceActing.wav(f); } finally { Files.deleteIfExists(f); }
    }
}
