package pixelstudios.ai;

import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Transparency;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The Test button. */
public final class ModelTests {
    // ------------------------------------------------------------ testing an entry: a tiny sample for its role
    public static Resp test(String id, Map<String, Object> body) {
        synchronized (LocalModels.JOB) { return testNow(id, body); }
    }

    private static Resp testNow(String id, Map<String, Object> body) {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null) return Resp.err(404, "No such entry.");
        String bad = ModelRunner.ensure(id);
        if (bad != null) return Resp.err(502, bad);
        ModelRunner.setStatus(id, "busy", null);
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            Files.createDirectories(LocalModels.testsDir());
            res = switch (U.str(e, Keys.TYPE).equals("page") ? "page" : U.str(e, Keys.ROLE)) {
                case "voice" -> testVoice(e, body);
                case "timing" -> testTiming(e, body);
                case "render" -> testRender(e);
                case "cutout" -> testCutout(e);
                case "embedder" -> Embedders.test(id);
                default -> U.obj(Keys.OK, true, Keys.MESSAGE, "It answers " + (U.str(e, Keys.TYPE).equals("page") ? U.str(e, AiKeys.PAGE_PATH) : U.str(e, AiKeys.HEALTH)) + ".");
            };
        } catch (Exception ex) {
            res = U.obj(Keys.OK, false, Keys.MESSAGE, ex.getMessage() == null ? ex.toString() : ex.getMessage());
        }
        res.put(Keys.MS, System.currentTimeMillis() - t0);
        res.put(Keys.AT, U.stamp());
        LocalModels.LAST_TEST.put(id, res);
        ModelRunner.used(id);
        ModelRunner.setStatus(id, "running", U.truthy(res, Keys.OK) ? null : U.str(res, Keys.MESSAGE));
        return U.truthy(res, Keys.OK) ? Resp.ok(res) : Resp.err(502, "The test didn't work: " + U.str(res, Keys.MESSAGE));
    }

    private static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        return LocalModels.CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /** (2026-12-08) post, broken off (null) as soon as stop says so: the host then stops its work (the renderer kills its job). */
    public static HttpResponse<byte[]> postStoppable(Map<String, Object> e, String path, byte[] data, int timeout, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        var f = LocalModels.CLIENT.sendAsync(rq, HttpResponse.BodyHandlers.ofByteArray());
        while (true) {
            try { return f.get(300, java.util.concurrent.TimeUnit.MILLISECONDS); }
            catch (java.util.concurrent.TimeoutException te) { if (stop.getAsBoolean()) { f.cancel(true); return null; } }
            catch (java.util.concurrent.ExecutionException ee) { throw ee.getCause() instanceof IOException io ? io : new IOException(String.valueOf(ee.getCause())); }
        }
    }

    /** Calls a locally hosted model of a role (started if needed; one heavy job at a time): POST path with data; its answer's
     *  bytes, or an IOException saying why not. Outside the lock. */
    public static byte[] callRole(String id, String role, String path, byte[] data, String type, int timeout) throws IOException, InterruptedException {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null || !role.equals(U.str(e, Keys.ROLE))) throw new IllegalArgumentException("That isn't a locally hosted " + role + " model.");
        synchronized (LocalModels.JOB) {
            String bad = ModelRunner.ensure(id);
            if (bad != null) throw new IOException(bad);
            ModelRunner.setStatus(id, "busy", null);
            try {
                HttpResponse<byte[]> r = post(e, path, data, type, Map.of(), timeout);
                ModelRunner.used(id);
                if (r.statusCode() != 200) throw new IOException(U.str(e, Keys.NAME) + ": " + errorText(r));
                return r.body();
            } finally {
                ModelRunner.setStatus(id, "running", null);
            }
        }
    }

    public static String errorText(HttpResponse<byte[]> r) { String t = new String(r.body(), StandardCharsets.UTF_8); return "it answered " + r.statusCode() + (t.isBlank() ? "" : ": " + t.substring(0, Math.min(300, t.length()))); }

    static Map<String, Object> testVoice(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        List<Object> langs = U.list(e.get(AiKeys.LANGUAGES));
        String lang = U.truthy(body, Keys.LANGUAGE) ? U.str(body, Keys.LANGUAGE) : langs.contains("hinglish") ? "hinglish" : langs.contains("hi") ? "hi" : "en";
        String text = U.truthy(body, Keys.TEXT) ? U.str(body, Keys.TEXT) : switch (lang) {
            case "hi" -> "नमस्ते! यह Pixel Studios की आवाज़ की जाँच है।";
            case "hinglish" -> "नमस्ते! This is Pixel Studios, आवाज़ की जाँच.";
            default -> "Hello! This is a voice test from Pixel Studios.";
        };
        String voice = U.truthy(body, Keys.VOICE) ? U.str(body, Keys.VOICE) : U.list(e.get(Keys.VOICES)).isEmpty() ? "" : String.valueOf(U.list(e.get(Keys.VOICES)).get(0));
        byte[] req = Json.write(U.obj(Keys.TEXT, text, Keys.LANGUAGE, lang, Keys.VOICE, voice, Keys.SPEED, 1.0)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/speak", req, "application/json", Map.of(), 300);
        if (r.statusCode() != 200) return U.obj(Keys.OK, false, Keys.MESSAGE, "/speak: " + errorText(r));
        String ct = r.headers().firstValue("Content-Type").orElse("audio/wav").toLowerCase(Locale.ROOT);
        String ext = ct.contains("mpeg") || ct.contains("mp3") ? ".mp3" : ct.contains("ogg") ? ".ogg" : ".wav";
        Path f = LocalModels.testsDir().resolve(U.str(e, Keys.ID) + "-voice" + ext);
        Files.write(f, r.body());
        double d = Probe.duration(f);
        if (d <= 0) return U.obj(Keys.OK, false, Keys.MESSAGE, "/speak sent something that isn't audio (" + r.body().length + " bytes, " + ct + ").");
        return U.obj(Keys.OK, true, Keys.KIND, "audio", Keys.FILE, UserData.relative(f), Keys.DURATION, U.round3(d), Keys.TEXT, text, Keys.LANGUAGE, lang, Keys.VOICE, voice,
                Keys.MESSAGE, "Spoke " + U.round3(d) + " s of " + lang + (voice.isEmpty() ? "" : " with " + voice) + ".");
    }

    static Map<String, Object> testTiming(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        Path sample = Config.app().resolve("src/main/python/model-hosts/samples").resolve("hello.wav");
        HttpResponse<byte[]> r = post(e, "/timings", Files.readAllBytes(sample), "audio/wav", Map.of("X-Language", "en"), 300);
        if (r.statusCode() != 200) return U.obj(Keys.OK, false, Keys.MESSAGE, "/timings: " + errorText(r));
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        List<Object> words = U.list(U.map(v).get(Keys.WORDS));
        if (words.isEmpty()) return U.obj(Keys.OK, false, Keys.MESSAGE, "/timings answered with no words.");
        for (Object o : words) { Map<String, Object> w = U.map(o); if (!(w.get(Keys.START) instanceof Number) || !(w.get(Keys.END) instanceof Number)) return U.obj(Keys.OK, false, Keys.MESSAGE, "/timings: each word needs start and end in seconds."); }
        return U.obj(Keys.OK, true, Keys.KIND, "words", Keys.WORDS, words.subList(0, Math.min(words.size(), 40)), Keys.TEXT, U.str(U.map(v), Keys.TEXT),
                Keys.MESSAGE, "Found " + words.size() + " words in the sample (\"Hello from Pixel Studios…\").");
    }

    /** A cut-out host's Test: the sample picture (a drawn apple on a soft background) sent to POST /cutout; a PNG with
     *  a see-through background must come back. */
    static Map<String, Object> testCutout(Map<String, Object> e) throws IOException, InterruptedException {
        byte[] pic = Files.readAllBytes(Config.app().resolve("src/main/python/model-hosts/samples").resolve("cutout-sample.jpg"));
        HttpResponse<byte[]> r = post(e, "/cutout", pic, "image/jpeg", Map.of(), 120);
        if (r.statusCode() != 200) return U.obj(Keys.OK, false, Keys.MESSAGE, "/cutout: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(U.str(e, Keys.ID) + "-cutout.png");
        Files.write(f, r.body());
        Boolean bare = Transparency.ofBytes(r.body());
        if (!Boolean.TRUE.equals(bare)) return U.obj(Keys.OK, false, Keys.KIND, "image", Keys.FILE, UserData.relative(f), Keys.MESSAGE, "/cutout answered, but what came back " + (bare == null ? "isn't a picture" : "still has its background") + ".");
        return U.obj(Keys.OK, true, Keys.KIND, "image", Keys.FILE, UserData.relative(f), Keys.MESSAGE, "Cut the sample apple out of its background (a see-through PNG).");
    }

    static Map<String, Object> testRender(Map<String, Object> e) throws IOException, InterruptedException {
        String html = Files.readString(Config.app().resolve("src/main/python/model-hosts/samples").resolve("scene.html"));
        byte[] req = Json.write(U.obj(Keys.HTML, html, Keys.WIDTH, 540L, Keys.HEIGHT, 960L, Keys.FPS, 24L, Keys.DURATION, 2L)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/render", req, "application/json", Map.of(), 600);
        if (r.statusCode() != 200) return U.obj(Keys.OK, false, Keys.MESSAGE, "/render: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(U.str(e, Keys.ID) + "-render.mp4");
        Files.write(f, r.body());
        double d = Probe.duration(f);
        if (d <= 0) return U.obj(Keys.OK, false, Keys.MESSAGE, "/render sent something that isn't a video (" + r.body().length + " bytes).");
        return U.obj(Keys.OK, true, Keys.KIND, "video", Keys.FILE, UserData.relative(f), Keys.DURATION, U.round3(d), Keys.MESSAGE, "Rendered a " + U.round3(d) + " s sample scene.");
    }
}
