package testsupport.helpers.standins;

import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;

/**
 * A stand-in for online models a person adds himself (2027-01-01): under /v1 it answers as OpenAI's API documents
 * (/audio/speech, /audio/transcriptions, /images/generations, /embeddings, /chat/completions); under /studio it answers as a
 * model on this Mac would (/speak, /cutout, /score). It takes one made-up key, as a Bearer token; /moved sends the request on.
 */
public final class FakeOnline extends StandIn {
    public static final String KEY = "TEST-own-key-1", OTHER_KEY = "TEST-own-key-2";
    public static volatile byte[] WAV = new byte[0], PNG = new byte[0];
    /** Transcriptions answer without word timings. */
    public static volatile boolean noWords = false;
    /** What was asked: {path, auth, body (JSON, or the multipart text)}. */
    public static final List<JsonValue> SEEN = Collections.synchronizedList(new ArrayList<>());

    public static JsonValue last() { return SEEN.get(SEEN.size() - 1); }

    public static long seen(String path) { synchronized (SEEN) { return SEEN.stream().filter(s -> s.is("path", path)).count(); } }

    @Override public void handle(Request r) {
        String path = r.path(), auth = r.header("Authorization");
        if (path.startsWith("/co/")) { FakeCompanies.handle(r); return; }   // the companies whose models come with the app
        boolean json = String.valueOf(r.header("Content-Type")).startsWith("application/json");
        SEEN.add(JsonValue.obj("path", path, "auth", auth == null ? "" : auth, "body", json ? r.json() : JsonValue.of(r.bodyText())));
        if (path.startsWith("/moved/")) { r.redirect("/v1/" + path.substring("/moved/".length())); return; }
        if (!("Bearer " + KEY).equals(auth) && !("Bearer " + OTHER_KEY).equals(auth)) { r.error("Incorrect API key provided: " + auth, 401); return; }
        switch (path) {
            case "/v1/audio/speech", "/studio/speak" -> r.bytes(WAV, "audio/wav");
            case "/v1/audio/transcriptions" -> r.send(noWords ? JsonValue.obj("text", "hello") : JsonValue.obj("text", "hello", "words", JsonValue.arr(JsonValue.obj("word", "hello", "start", 0.1, "end", 0.5))));
            case "/v1/images/generations" -> r.send(JsonValue.obj("data", JsonValue.arr(JsonValue.obj("b64_json", Base64.getEncoder().encodeToString(PNG)))));
            case "/v1/embeddings" -> {
                List<Object> out = new ArrayList<>();
                for (int i = 0; i < r.json().get("input").size(); i++) out.add(JsonValue.obj("index", i, "embedding", JsonValue.arr(0.1, 0.2, 0.3)));
                r.send(JsonValue.obj("data", JsonValue.of(out)));
            }
            case "/v1/chat/completions" -> r.send(JsonValue.obj("choices", JsonValue.arr(JsonValue.obj("message", JsonValue.obj("role", "assistant", "content", "82\nIt fits what it should be.")))));
            case "/studio/cutout" -> r.bytes(PNG, "image/png");
            case "/studio/score" -> r.send(JsonValue.obj("score", 70));
            default -> r.error("not found", 404);
        }
    }
}
