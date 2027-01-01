package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;

/**
 * Sarvam's text to speech (2027-01-01), as docs.sarvam.ai describes it: POST /text-to-speech with api-subscription-key,
 * {text, target_language_code, speaker, model "bulbul:v3"} → {audios: [a WAV in base64]}.
 */
final class SarvamAsk {
    private SarvamAsk() {}

    static final int LONGEST = 2500;

    static Answer ask(Asked q) throws InterruptedException {
        if (q.role() != ModelRole.VOICE) return Answer.no(400, q.name() + " can't do that.");
        Map<String, Object> ask = q.ask();
        String text = Util.str(ask, Keys.TEXT).strip(), voice = Util.str(ask, Keys.VOICE);
        if (text.isEmpty()) return Answer.no(400, "Write something to say.");
        if (text.length() > LONGEST) return Answer.no(400, "Sarvam says at most " + LONGEST + " characters at a time: split the line.");
        List<Object> voices = Util.list(q.def().get(Keys.VOICES));
        if (voice.isBlank() && !voices.isEmpty()) voice = String.valueOf(voices.get(0));
        if (!voices.contains(voice)) return Answer.no(400, "Sarvam has no voice called “" + voice + "”: pick one of its own on the voice card.");
        String lang = Util.str(ask, Keys.LANGUAGE);
        lang = lang.matches("[a-z]{2}-IN") ? lang : lang.equals("en") ? "en-IN" : "hi-IN";
        try {
            Net.Res r = Calls.postJson(q.address() + "/text-to-speech", Map.of("api-subscription-key", q.key()),
                    Util.obj(Keys.TEXT, text, "target_language_code", lang, "speaker", voice.toLowerCase(java.util.Locale.ROOT), Keys.MODEL, q.model()), q.timeout());
            if (r.status() != 200) return q.refused(r);
            List<Object> audios = Util.list(Calls.json(r).get("audios"));
            return audios.isEmpty() ? Answer.no(502, "Sarvam answered without a sound.") : Answer.sound(Calls.unb64(String.valueOf(audios.get(0))));
        } catch (Net.PubError e) {
            return q.unreachable(e);
        } catch (RuntimeException e) {
            return Answer.no(502, "Sarvam answered in a way the studio can't read.");
        }
    }
}
