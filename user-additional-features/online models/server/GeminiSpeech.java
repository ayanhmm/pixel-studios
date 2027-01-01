package pixelstudios.addons.onlinemodels;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Google Gemini's voices (its Interactions API, as https://aistudio.google.com/docs/speech-generation describes it): the words are
 * the text alone, how to say them is its "style", and the answer holds a WAV in base64. "store": false asks Google not to
 * keep the request for later.
 */
final class GeminiSpeech {
    private GeminiSpeech() {}

    /** A limit "for this minute" is waited out once, when Google says it is this short (seconds). */
    private static final double SHORT_WAIT = 35;
    private static final Pattern RETRY = Pattern.compile("(?i)retry(?: in |Delay\"?\\s*:\\s*\"?)([0-9.]+)\\s*s");

    static Answer say(Map<String, Object> d, String model, String key, String text, String voice, String style, int timeout) throws InterruptedException { return say(d, model, key, text, voice, style, timeout, false); }

    /** queued (2027-01-01): asked from a voice line, which waits for the limit itself: nothing is waited for here, and a
     *  refusal says whether it is Google's limit for the day or for the minute, and how long Google said to wait. */
    static Answer say(Map<String, Object> d, String model, String key, String text, String voice, String style, int timeout, boolean queued) throws InterruptedException {
        Map<String, Object> words = Util.obj(Keys.TYPE, "text", Keys.TEXT, text);
        if (!style.isEmpty()) words.put("annotations", List.of(Util.obj(Keys.TYPE, "speech_metadata", Keys.STYLE, style)));
        byte[] ask = Json.write(Util.obj(Keys.MODEL, model, "store", false,
                "input", List.of(Util.obj(Keys.TYPE, "user_input", "content", List.of(words))),
                "response_format", Util.obj(Keys.TYPE, "audio"),
                "generation_config", Util.obj("speech_config", List.of(Util.obj(Keys.VOICE, voice))))).getBytes(StandardCharsets.UTF_8);
        String url = Config.get(Util.str(d, Keys.ADDRESS)).replaceAll("/+$", "") + "/interactions";
        Map<String, String> headers = Map.of("x-goog-api-key", key, "Content-Type", "application/json");
        try {
            Net.Res r = Net.request("POST", url, headers, Net.bytes(ask), timeout);
            double wait = r.status() == 429 ? wait(r.body()) : 0;
            if (queued && r.status() == 429) return Answer.limited(why(r, key), daily(r.body()) ? "day" : "minute", wait);
            if (wait > 0 && wait <= SHORT_WAIT) {
                Thread.sleep((long) (wait * 1000) + 500);
                r = Net.request("POST", url, headers, Net.bytes(ask), timeout);
            }
            return r.status() == 200 ? sound(r.body()) : Answer.no(r.status(), why(r, key));
        } catch (Net.PubError e) {
            return Answer.no(502, "Google couldn't be reached. " + e.getMessage().replace(key, "…"));
        }
    }

    /** Google names its limit ("…PerDay…", "per_day"): one for the day starts again at its reset, not in a minute. */
    static boolean daily(byte[] body) { return new String(body, StandardCharsets.UTF_8).matches("(?is).*(per[ _-]?day|perday).*"); }

    private static double wait(byte[] body) {
        Matcher m = RETRY.matcher(new String(body, StandardCharsets.UTF_8));
        return m.find() ? Double.parseDouble(m.group(1)) : 0;
    }

    /** The last sound in the answer's steps. */
    private static Answer sound(byte[] body) {
        String data = "";
        try {
            for (Map<String, Object> step : Util.maps(Util.map(Json.parse(new String(body, StandardCharsets.UTF_8))).get("steps")))
                if (Util.str(step, Keys.TYPE).equals("model_output"))
                    for (Map<String, Object> c : Util.maps(step.get("content"))) if (Util.str(c, Keys.TYPE).equals("audio")) data = Util.str(c, "data");
            if (!data.isEmpty()) return Answer.sound(Base64.getDecoder().decode(data));
        } catch (RuntimeException e) { /* said below */ }
        return Answer.no(502, "Google answered without a sound. Try again, or change the words.");
    }

    /** What went wrong, in plain words, with what Google said; never the key. */
    private static String why(Net.Res r, String key) {
        String said = "";
        try {
            Object e = Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))).get(Keys.ERROR);
            if (e instanceof Map<?, ?> m) said = Util.cut(Util.str(Util.map(m), Keys.MESSAGE).replace(key, "…").strip(), 200);
        } catch (RuntimeException e) { /* not JSON: nothing to add */ }
        boolean badKey = r.status() == 401 || r.status() == 403 || said.toLowerCase(java.util.Locale.ROOT).contains("api key");
        String plain = badKey ? "Google didn't accept the key. Check that all of it was pasted, or make a new one."
                : r.status() == 429 ? "Google's limit for this key is reached. Wait a while (daily limits start again at midnight Pacific time), or look at your limits in Google AI Studio."
                : r.status() >= 500 ? "Google had a problem. Try again in a minute." : "Google refused it (" + r.status() + ").";
        return said.isEmpty() ? plain : plain + " It said: " + said;
    }
}
