package testsupport.helpers.standins;

import testsupport.helpers.JsonValue;
import testsupport.helpers.TestEnvironment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A stand-in for Hugging Face's dataset search over CREMA-D (2026-12-31): two recordings, and a search that can be asleep. */
public final class FakeCremaD extends StandIn {
    public static volatile byte[] SOUND = new byte[0];
    /** How many answers in a row say the search is still waking up (503, as the real one does). */
    public static volatile int asleep = 0;
    /** Every request's address. */
    public static final List<String> SEEN = Collections.synchronizedList(new ArrayList<>());
    public static final String SAD = "1004_IWL_SAD_XX", ANGRY = "1013_TIE_ANG_XX";

    private static JsonValue row(String id, String gender, double angry, double sad, String says) {
        return JsonValue.obj("row_idx", 1, "row", JsonValue.obj("file", id + ".wav", "gender", gender, "transcription", says, "major_emotion", sad > angry ? "sad" : "anger",
                "angry", angry, "sad", sad, "fear", 0.01, "happy", 0.01, "disgust", 0.01, "neutral", 0.01,
                "audio", JsonValue.arr(JsonValue.obj("src", "http://127.0.0.1:" + TestEnvironment.CREMAD_PORT + "/files/" + id + ".wav?Expires=1", "type", "audio/wav"))));
    }

    @Override public void handle(Request r) {
        String p = r.full();
        SEEN.add(java.net.URLDecoder.decode(p, java.nio.charset.StandardCharsets.UTF_8));
        if (p.startsWith("/files/")) { r.bytes(SOUND, "binary/octet-stream"); return; }
        if (!p.startsWith("/filter?")) { r.send(JsonValue.obj("error", "not found"), 404); return; }
        if (asleep > 0) { asleep--; r.send(JsonValue.obj("error", "the dataset index is loading, this may take longer than usual"), 503); return; }
        String asked = SEEN.get(SEEN.size() - 1);
        if (asked.matches(".*&orderby=[^&]*,.*")) { r.send(JsonValue.obj("error", "Parameter 'orderby' contains errors or invalid symbols"), 422); return; }   // the real one sorts by one column only
        JsonValue sad = row(SAD, "Female", 0.01, 0.95, "I would like a new alarm clock."), angry = row(ANGRY, "Male", 0.8, 0.01, "It's eleven o'clock.");
        JsonValue rows = asked.contains("_ZZZ_") ? JsonValue.arr() : asked.contains("\"sad\">=") || asked.contains(SAD) ? JsonValue.arr(sad) : JsonValue.arr(angry);
        r.send(JsonValue.obj("rows", rows, "num_rows_total", asked.contains("\"sad\">=") ? 41 : 1));
    }
}
