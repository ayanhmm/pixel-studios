package testsupport.helpers.standins;

import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/** A stand-in for Google Gemini's voices (2027-01-01): one made-up key it takes, a limit that can be reached, a WAV in base64. */
public final class FakeGemini extends StandIn {
    public static final String KEY = "TEST-gemini-key-1", OTHER_KEY = "TEST-gemini-key-2";
    public static volatile byte[] WAV = new byte[0];
    /** Said for every request until emptied: what Google answers at its limit. */
    public static volatile String limit = "";
    /** Like limit, for one request only. */
    public static volatile String once = "";
    /** An answer with no sound in it. */
    public static volatile boolean silent = false;
    public static final List<JsonValue> SEEN = Collections.synchronizedList(new ArrayList<>());

    public static JsonValue last() { return SEEN.get(SEEN.size() - 1); }

    @Override public void handle(Request r) {
        String key = r.header("x-goog-api-key");
        if (!r.path().equals("/v1beta/interactions")) { r.error("not found", 404); return; }
        if (!KEY.equals(key) && !OTHER_KEY.equals(key)) { r.error("API key not valid: " + key, 400); return; }
        SEEN.add(r.json());
        String said = once.isEmpty() ? limit : once;
        once = "";
        if (!said.isEmpty()) { r.error(said, 429); return; }
        JsonValue sound = JsonValue.obj("type", "audio", "mime_type", "audio/wav", "data", Base64.getEncoder().encodeToString(WAV));
        r.send(JsonValue.obj("id", "x", "steps", JsonValue.arr(JsonValue.obj("type", "user_input", "content", JsonValue.arr()),
                JsonValue.obj("type", "model_output", "content", silent ? JsonValue.arr() : JsonValue.arr(sound)))));
    }
}
