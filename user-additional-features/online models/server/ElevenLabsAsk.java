package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * ElevenLabs (2027-01-01), as elevenlabs.io/docs describes it, with xi-api-key: voices with POST /v1/text-to-speech/{voice id}
 * {text, model_id}, and music with POST /v1/music {prompt, music_length_ms, model_id, force_instrumental}. Its voices are his
 * account's own, read with GET /v1/voices when he connects it, so the voice card offers the ones he has.
 */
final class ElevenLabsAsk {
    private ElevenLabsAsk() {}

    static final int LONGEST = 5000;

    static Answer ask(Asked q) throws InterruptedException {
        Map<String, String> h = Map.of("xi-api-key", q.key(), "Accept", q.role() == ModelRole.MUSIC ? "audio/mpeg" : "audio/mpeg");
        Map<String, Object> ask = q.ask();
        try {
            if (q.role() == ModelRole.VOICE) {
                String text = Util.str(ask, Keys.TEXT).strip(), voice = Util.str(ask, Keys.VOICE);
                if (text.isEmpty()) return Answer.no(400, "Write something to say.");
                if (text.length() > LONGEST) return Answer.no(400, "ElevenLabs says at most " + LONGEST + " characters at a time: split the line.");
                String id = voiceId(q.saved(), voice);
                if (id.isEmpty()) return Answer.no(400, "ElevenLabs has no voice called “" + voice + "” in your account: pick one of yours on the voice card.");
                Net.Res r = Calls.postJson(q.address() + "/v1/text-to-speech/" + id, h, Util.obj(Keys.TEXT, text, "model_id", q.model()), q.timeout());
                return r.status() == 200 ? Answer.made(r.body(), "audio/mpeg") : q.refused(r);
            }
            if (q.role() == ModelRole.MUSIC) {
                double secs = Util.num(ask, "seconds");
                long ms = Math.round(Math.max(3, Math.min(600, secs <= 0 ? 30 : secs)) * 1000);
                String prompt = Util.str(ask, Keys.PROMPT);
                if (prompt.length() > 4100) prompt = prompt.substring(0, 4100);
                Net.Res r = Calls.postJson(q.address() + "/v1/music", h,
                        Util.obj(Keys.PROMPT, prompt, "music_length_ms", ms, "model_id", q.model(), "force_instrumental", Util.truthy(ask, "instrumental")), q.timeout());
                return r.status() == 200 ? Answer.made(r.body(), "audio/mpeg") : q.refused(r);
            }
            return Answer.no(400, q.name() + " can't do that.");
        } catch (Net.PubError e) {
            return q.unreachable(e);
        }
    }

    /** The voice's id by the name shown on the voice card, from the voices saved when he connected it. */
    static String voiceId(Map<String, Object> saved, String name) {
        List<Map<String, Object>> all = Util.maps(saved.get(OnlineModels.ACCOUNT_VOICES));
        for (Map<String, Object> v : all) if (Util.str(v, Keys.NAME).equals(name) || (name.isBlank() && !all.isEmpty())) return Util.str(v, Keys.ID);
        return "";
    }

    /** His account's voices: [{id, name}], or why not. */
    static Object accountVoices(Map<String, Object> def, String key) {
        try {
            Net.Res r = Calls.get(Config.get(Util.str(def, Keys.ADDRESS)).replaceAll("/+$", "") + "/v1/voices", Map.of("xi-api-key", key), 60);
            if (r.status() != 200) return OwnAsk.refused(Util.obj(Keys.NAME, "ElevenLabs"), r, key).error();
            List<Object> out = new ArrayList<>();
            for (Map<String, Object> v : Util.maps(Calls.json(r).get("voices"))) {
                String id = Util.str(v, "voice_id"), name = Util.str(v, Keys.NAME);
                if (id.matches("[A-Za-z0-9]{1,64}") && !name.isBlank()) out.add(new LinkedHashMap<>(Util.obj(Keys.ID, id, Keys.NAME, Util.cut(name, 60))));
            }
            return out.isEmpty() ? "ElevenLabs answered with no voices in your account." : out;
        } catch (Net.PubError e) {
            return "ElevenLabs couldn't be reached. " + e.getMessage().replace(key, "…");
        } catch (RuntimeException e) {
            return "ElevenLabs answered in a way the studio can't read.";
        }
    }
}
