package pixelstudios.addons.onlinemodels;

import pixelstudios.ai.ModelRole;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Net;
import pixelstudios.util.Util;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * An online model that "works like OpenAI" (2027-01-01): the studio's request for a role turned into the one OpenAI's API takes
 * (https://platform.openai.com/docs/api-reference), which many companies copy, and its answer turned back. The key goes as a
 * Bearer token to the typed address only (redirects are never followed).
 */
final class OpenAiLike {
    private OpenAiLike() {}

    static Answer ask(Map<String, Object> own, String key, ModelRole role, byte[] data, Map<String, String> headers, int timeout) throws InterruptedException {
        String base = Util.str(own, Keys.ADDRESS).replaceAll("/+$", ""), model = Util.str(own, Keys.MODEL);
        Map<String, Object> q = role == ModelRole.TIMING ? Map.of() : Util.map(Json.parse(new String(data, StandardCharsets.UTF_8)));
        try {
            return switch (role) {
                case VOICE -> {
                    Map<String, Object> body = Util.obj(Keys.MODEL, model, "input", Util.str(q, Keys.TEXT), Keys.VOICE, Util.str(q, Keys.VOICE), "response_format", "wav");
                    if (!Util.str(q, Keys.DIRECTION).isBlank()) body.put("instructions", Util.str(q, Keys.DIRECTION));
                    Net.Res r = post(base + "/audio/speech", key, "application/json", Json.write(body).getBytes(StandardCharsets.UTF_8), timeout);
                    yield r.status() == 200 ? Answer.made(r.body(), type(r, "audio/wav")) : OwnAsk.refused(own, r, key);
                }
                case TIMING -> {
                    Multipart m = new Multipart().file("file", "voice.wav", "audio/wav", data).field(Keys.MODEL, model)
                            .field("response_format", "verbose_json").field("timestamp_granularities[]", "word");
                    String lang = headers.getOrDefault("X-Language", "");
                    if (lang.matches("[a-z]{2}")) m.field("language", lang);
                    Net.Res r = post(base + "/audio/transcriptions", key, m.type(), m.bytes(), timeout);
                    if (r.status() != 200) yield OwnAsk.refused(own, r, key);
                    Map<String, Object> a = answer(r);
                    if (!(a.get(Keys.WORDS) instanceof List<?>)) yield Answer.no(502, Util.str(own, Keys.NAME) + " answered without word timings: it can't time captions.");
                    yield Answer.json(Util.obj(Keys.WORDS, a.get(Keys.WORDS), Keys.TEXT, Util.str(a, Keys.TEXT)));
                }
                case IMAGE -> {
                    Map<String, Object> body = Util.obj(Keys.MODEL, model, Keys.PROMPT, Util.str(q, Keys.PROMPT), "n", 1, "response_format", "b64_json",
                            "size", (int) Util.num(q, Keys.WIDTH) + "x" + (int) Util.num(q, Keys.HEIGHT));
                    Net.Res r = post(base + "/images/generations", key, "application/json", Json.write(body).getBytes(StandardCharsets.UTF_8), timeout);
                    if (r.status() != 200) yield OwnAsk.refused(own, r, key);
                    List<Object> pics = new ArrayList<>();
                    for (Map<String, Object> d : Util.maps(answer(r).get("data"))) if (!Util.str(d, "b64_json").isEmpty()) pics.add(Util.str(d, "b64_json"));
                    yield pics.isEmpty() ? Answer.no(502, Util.str(own, Keys.NAME) + " answered without a picture.") : Answer.json(Util.obj(Keys.IMAGES, pics));
                }
                case EMBEDDER -> {
                    Net.Res r = post(base + "/embeddings", key, "application/json", Json.write(Util.obj(Keys.MODEL, model, "input", Util.list(q.get("texts")))).getBytes(StandardCharsets.UTF_8), timeout);
                    if (r.status() != 200) yield OwnAsk.refused(own, r, key);
                    List<Object> vectors = new ArrayList<>();
                    for (Map<String, Object> d : Util.maps(answer(r).get("data"))) vectors.add(d.get("embedding"));
                    yield Answer.json(Util.obj("vectors", vectors));
                }
                case SCORE -> {
                    List<Object> parts = new ArrayList<>(List.of(Util.obj(Keys.TYPE, "text", Keys.TEXT, Judge.prompt(q))));
                    String picture = Judge.picture(q);
                    if (!picture.isEmpty()) parts.add(Util.obj(Keys.TYPE, "image_url", "image_url", Util.obj("url", "data:" + Util.str(q, Keys.MIME) + ";base64," + picture)));
                    Map<String, Object> body = Util.obj(Keys.MODEL, model, "messages", List.of(Util.obj(Keys.ROLE, "user", "content", parts)));
                    Net.Res r = post(base + "/chat/completions", key, "application/json", Json.write(body).getBytes(StandardCharsets.UTF_8), timeout);
                    if (r.status() != 200) yield OwnAsk.refused(own, r, key);
                    List<Map<String, Object>> choices = Util.maps(answer(r).get("choices"));
                    String said = choices.isEmpty() ? "" : Util.str(Util.map(choices.get(0).get("message")), "content");
                    yield Judge.score(own, said);
                }
                default -> Answer.no(400, "“Works like OpenAI” has no request for that: pick “Works like a model on this Mac”.");
            };
        } catch (Net.PubError e) {
            return Answer.no(502, Util.str(own, Keys.NAME) + " couldn't be reached. " + e.getMessage().replace(key, "…"));
        } catch (RuntimeException e) {
            return Answer.no(502, Util.str(own, Keys.NAME) + " answered in a way the studio can't read.");
        }
    }

    static Net.Res post(String url, String key, String type, byte[] body, int timeout) throws Net.PubError {
        return Net.request("POST", url, Map.of("Authorization", "Bearer " + key, "Content-Type", type), Net.bytes(body), timeout);
    }

    static Map<String, Object> answer(Net.Res r) { return Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8))); }

    static String type(Net.Res r, String missing) {
        String t = r.header("Content-Type").split(";")[0].strip();
        return t.isEmpty() ? missing : t;
    }

    static String base64(byte[] b) { return Base64.getEncoder().encodeToString(b); }
}
