package testsupport.helpers.standins;

import testsupport.helpers.JsonValue;

import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Stand-ins for the companies whose online models come with the app (2027-01-01), each at /co/&lt;company&gt;/ on FakeOnline's
 * port, answering as its documentation says and taking one made-up key in that company's own header. Long jobs (fal, Vizard,
 * OpusClip, Shotstack, Creatomate) answer "still working" once, then done, and what they made is downloaded from /co/files/.
 */
public final class FakeCompanies {
    private FakeCompanies() {}

    public static final String KEY = "TEST-company-key";
    /** What was asked: {path, key (the header the company takes), body}. */
    public static final List<JsonValue> SEEN = Collections.synchronizedList(new ArrayList<>());
    /** A company to answer 429 (busy) for the next request, by its folder name. */
    public static volatile String busy = "";
    private static final Map<String, Integer> LOOKS = new ConcurrentHashMap<>();

    public static long seen(String path) { synchronized (SEEN) { return SEEN.stream().filter(s -> s.str("path").startsWith(path)).count(); } }

    public static JsonValue last(String path) {
        synchronized (SEEN) { for (int i = SEEN.size() - 1; i >= 0; i--) if (SEEN.get(i).str("path").startsWith(path)) return SEEN.get(i); }
        return JsonValue.NULL;
    }

    static void handle(StandIn.Request r) {
        String path = r.path(), company = path.split("/").length > 2 ? path.split("/")[2] : "";
        String key = switch (company) {
            case "google" -> r.header("x-goog-api-key");
            case "fal" -> r.header("Authorization") == null ? null : r.header("Authorization").replaceFirst("^Key ", "");
            case "sarvam" -> r.header("api-subscription-key");
            case "elevenlabs" -> r.header("xi-api-key");
            case "photoroom" -> r.header("x-api-key");
            case "shotstack" -> r.header("x-api-key");
            case "vizard" -> r.header("VIZARDAI_API_KEY");
            case "sightengine" -> r.bodyText().contains(KEY) ? KEY : null;
            case "files" -> KEY;
            default -> r.header("Authorization") == null ? null : r.header("Authorization").replaceFirst("^Bearer ", "");
        };
        boolean json = String.valueOf(r.header("Content-Type")).startsWith("application/json");
        SEEN.add(JsonValue.obj("path", path, "key", key == null ? "" : key, "body", json ? r.json() : JsonValue.of(r.bodyText().length() > 4000 ? "(big)" : r.bodyText())));
        if (!KEY.equals(key)) { r.error("API key not valid. Please pass a valid API key.", company.equals("google") ? 400 : 401); return; }
        if (company.equals(busy)) { busy = ""; r.error("Too many requests: slow down.", 429); return; }
        String at = "http://127.0.0.1:" + testsupport.helpers.TestEnvironment.ONLINE_PORT;
        String png = Base64.getEncoder().encodeToString(FakeOnline.PNG), wav = Base64.getEncoder().encodeToString(FakeOnline.WAV);
        switch (path) {
            case "/co/google/v1beta/interactions" -> {
                JsonValue b = r.json();
                String format = String.valueOf(b.opt("response_format").opt("type").str());
                JsonValue content;
                if (b.has("generation_config")) content = JsonValue.arr(JsonValue.obj("type", "text", "text", "hello world",
                        "annotations", JsonValue.arr(JsonValue.obj("type", "word_info", "text", "hello", "start_offset", "0.100s", "end_offset", "0.500s"),
                                JsonValue.obj("type", "word_info", "text", "world", "start_offset", "0.600s", "end_offset", "1.000s"))));
                else if (format.equals("image")) content = JsonValue.arr(JsonValue.obj("type", "image", "mime_type", "image/png", "data", png));
                else if (format.equals("audio")) content = JsonValue.arr(JsonValue.obj("type", "audio", "mime_type", "audio/wav", "data", wav));
                else if (format.equals("video")) content = JsonValue.arr(JsonValue.obj("type", "video", "mime_type", "video/mp4", "data", Base64.getEncoder().encodeToString(FakeCommons.VIDEO)));
                else content = JsonValue.arr(JsonValue.obj("type", "text", "text", "77\nIt matches the description."));
                r.send(JsonValue.obj("id", "int-1", "steps", JsonValue.arr(JsonValue.obj("type", "model_output", "content", content))));
            }
            case "/co/google/v1beta/models/gemini-embedding-2:batchEmbedContents" -> {
                List<Object> out = new ArrayList<>();
                for (int i = 0; i < r.json().get("requests").size(); i++) out.add(JsonValue.obj("values", JsonValue.arr(0.1, 0.2, 0.3, 0.4)));
                r.send(JsonValue.obj("embeddings", JsonValue.of(out)));
            }
            case "/co/cloudflare/accounts/0123456789abcdef0123456789abcdef/ai/run/@cf/black-forest-labs/flux-1-schnell" ->
                    r.send(JsonValue.obj("result", JsonValue.obj("image", png), "success", true));
            case "/co/sarvam/text-to-speech" -> r.send(JsonValue.obj("request_id", "r1", "audios", JsonValue.arr(wav)));
            case "/co/elevenlabs/v1/voices" -> r.send(JsonValue.obj("voices", JsonValue.arr(JsonValue.obj("voice_id", "abc123", "name", "Test Narrator"), JsonValue.obj("voice_id", "def456", "name", "Test Friend"))));
            case "/co/elevenlabs/v1/text-to-speech/abc123", "/co/elevenlabs/v1/text-to-speech/def456", "/co/elevenlabs/v1/music" -> r.bytes(FakeOpenverse.SOUND, "audio/mpeg");
            case "/co/groq/openai/v1/audio/transcriptions" -> r.send(JsonValue.obj("text", "hello", "words", JsonValue.arr(JsonValue.obj("word", "hello", "start", 0.1, "end", 0.5))));
            case "/co/voyage/v1/multimodalembeddings" -> {
                List<Object> out = new ArrayList<>();
                for (int i = 0; i < r.json().get("inputs").size(); i++) out.add(JsonValue.obj("embedding", JsonValue.arr(0.5, 0.6)));
                r.send(JsonValue.obj("data", JsonValue.of(out)));
            }
            case "/co/photoroom/v1/segment" -> r.bytes(FakeOnline.PNG, "image/png");
            case "/co/sightengine/1.0/check.json" -> r.send(JsonValue.obj("status", "success", "quality", JsonValue.obj("score", 0.83)));
            case "/co/fal/minimax/h3-max/text-to-video", "/co/fal/minimax/h3-max/image-to-video", "/co/fal/minimax/h3-max-turbo/text-to-video",
                 "/co/fal/veed/video-background-removal/fast", "/co/fal/bria/video/background-removal" ->
                    r.send(JsonValue.obj("request_id", "req1", "status_url", at + "/co/fal/requests/req1/status", "response_url", at + "/co/fal/requests/req1"));
            case "/co/fal/requests/req1/status" -> r.send(JsonValue.obj("status", LOOKS.merge("fal", 1, Integer::sum) % 2 == 1 ? "IN_PROGRESS" : "COMPLETED"));
            case "/co/fal/requests/req1" -> r.send(JsonValue.obj("video", JsonValue.obj("url", at + "/co/files/clip.mp4")));
            case "/co/vizard/project/create" -> r.send(JsonValue.obj("code", 2000, "projectId", 42));
            case "/co/vizard/project/query/42" -> r.send(LOOKS.merge("vizard", 1, Integer::sum) % 2 == 1 ? JsonValue.obj("code", 1000)
                    : JsonValue.obj("code", 2000, "videos", JsonValue.arr(JsonValue.obj("videoUrl", at + "/co/files/clip.mp4", "title", "Best bit", "videoMsDuration", 12000, "viralScore", "8"))));
            case "/co/opusclip/api/clip-projects" -> r.send(JsonValue.obj("id", "P1"));
            case "/co/shotstack/edit/stage/render" -> r.send(JsonValue.obj("success", true, "response", JsonValue.obj("id", "0000aaaa-1111")));
            case "/co/shotstack/edit/stage/render/0000aaaa-1111" -> r.send(JsonValue.obj("response", JsonValue.obj("status", LOOKS.merge("shotstack", 1, Integer::sum) % 2 == 1 ? "rendering" : "done", "url", at + "/co/files/clip.mp4")));
            case "/co/creatomate/v2/renders" -> r.send(JsonValue.arr(JsonValue.obj("id", "bbbb2222-3333", "status", "planned")));
            case "/co/creatomate/v2/renders/bbbb2222-3333" -> r.send(JsonValue.obj("status", "succeeded", "url", at + "/co/files/clip.mp4"));
            case "/co/files/clip.mp4" -> r.bytes(FakeCommons.VIDEO, "video/mp4");
            default -> {
                if (path.equals("/co/opusclip/api/exportable-clips")) r.send(JsonValue.obj("data", JsonValue.arr(JsonValue.obj("uriForExport", at + "/co/files/clip.mp4", "title", "Hook", "durationMs", 9000))));
                else r.error("not found: " + path, 404);
            }
        }
    }
}
